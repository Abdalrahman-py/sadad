package com.sadad.app

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
import com.sadad.app.data.crypto.DataKey
import com.sadad.app.data.db.LedgerDatabase
import com.sadad.app.data.db.LedgerStore
import com.sadad.app.data.ledger.Outbox
import com.sadad.app.data.ledger.OutboxRow
import com.sadad.app.data.ledger.OutboxState
import com.sadad.app.data.ledger.isRefusedEntry
import com.sadad.app.data.ledger.toContactView
import com.sadad.app.data.net.ApiHttpClient
import com.sadad.app.data.net.AuthApi
import com.sadad.app.data.net.ErrorMessages
import com.sadad.app.data.net.LeaseVerifier
import com.sadad.app.data.net.LedgerApi
import com.sadad.app.data.session.Account
import com.sadad.app.data.session.Accounts
import com.sadad.app.data.session.Installations
import com.sadad.app.data.session.KeystoreInstallations
import com.sadad.app.data.session.MoveState
import com.sadad.app.data.session.SessionHost
import com.sadad.app.data.session.Sessions
import com.sadad.app.data.session.StoreScope
import com.sadad.app.data.session.deviceName
import com.sadad.app.data.sync.AutomaticSync
import com.sadad.app.data.sync.LeaseStore
import com.sadad.app.data.sync.SyncEngine
import com.sadad.app.data.sync.SyncScheduler
import com.sadad.app.data.sync.SyncScheduling
import com.sadad.app.data.sync.SyncStatus
import com.sadad.app.data.sync.connectivity
import com.sadad.app.data.sync.internetAvailable
import com.sadad.app.export.StatementExport
import com.sadad.app.feature.contactpicker.SadadPeople
import com.sadad.app.feature.notifications.DueReminders
import com.sadad.app.feature.notifications.RefusedEntries
import com.sadad.app.feature.photo.PhotoKind
import com.sadad.app.feature.photo.PhotoStore
import com.sadad.app.feature.quickadd.PendingEntries
import com.sadad.app.feature.trash.TrashHidden
import com.sadad.app.ui.AwaitingApproval
import com.sadad.app.ui.Home
import com.sadad.app.ui.Login
import com.sadad.app.ui.PasswordChange
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * The app's one manual DI container. It owns the shared clients and the currently open store, and
 * answers which screen the app starts on. One store is open at a time; its scope is never shared.
 */
class AppGraph
internal constructor(
    private val context: Context,
    val client: OkHttpClient,
    val dataKey: DataKey,
    val accounts: Accounts,
    val authApi: AuthApi,
    val ledgerApi: LedgerApi,
    private val installations: Installations,
    private val openDatabase: (String) -> LedgerDatabase,
    private val deleteDatabase: (String) -> Unit,
    private val online: () -> Boolean,
    private val deviceLabel: String,
    private val scope: CoroutineScope,
    private val syncScheduler: SyncScheduling? = null,
    leaseDirectory: File? = null,
    private val leaseVerifier: LeaseVerifier =
        LeaseVerifier(BuildConfig.LEASE_PUBLIC_KEY_X, BuildConfig.LEASE_PUBLIC_KEY_Y),
    private val bootCount: () -> Int = {
      Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    },
    /** The wall clock offline leases are checked against; a test moves it. */
    private val now: () -> Long = System::currentTimeMillis,
    /** The com.sadad.app build, which offers the move to the Play app. */
    val oldApp: Boolean = BuildConfig.OLD_APP,
) : SessionHost {
  val errorMessages: ErrorMessages by lazy { ErrorMessages(context) }

  /** Quick Add's saved entry in its undo window; a trim request queues it, as ON_STOP does. */
  val pendingEntries: PendingEntries by lazy {
    PendingEntries { PendingEntries.windowFor(context) }
        .also { pending ->
          context.applicationContext.registerComponentCallbacks(
              object : ComponentCallbacks2 {
                override fun onTrimMemory(level: Int) = pending.commitAll()

                override fun onConfigurationChanged(newConfig: Configuration) {}

                @Deprecated("Deprecated in Java") override fun onLowMemory() = pending.commitAll()
              }
          )
        }
  }

  val refusedEntries: RefusedEntries by lazy { RefusedEntries(current) { errorMessages.text(it) } }

  val sessions: Sessions by lazy {
    Sessions(accounts, authApi, installations, this, deviceLabel)
  }

  private val mutableCurrent = MutableStateFlow<StoreScope?>(null)
  private val storeMutex = Mutex()
  private val stores = mutableMapOf<String, StoreScope>()
  private val syncUsers = mutableMapOf<StoreScope, Int>()
  private val leaseDirectory = leaseDirectory ?: File(context.cacheDir, "sync-${UUID.randomUUID()}")
  private val leases = ConcurrentHashMap<String, LeaseStore>()
  internal val syncEngine by lazy { SyncEngine(accounts, sessions, ledgerApi, ::leaseFor) }
  private val automaticSync by lazy {
    AutomaticSync(scope, online, { syncStatus(it).value }, { syncEngine.aborted(it) }) {
      syncStore(it)
    }
  }

  suspend fun syncWhileVisible(connection: Flow<Boolean> = connectivity(context)) {
    automaticSync.whileVisible(current.map { it?.account?.storeUserId }, connection)
  }

  /** The pull to refresh on Home starts one pass for this store; it no-ops while offline. */
  fun refresh(storeUserId: String) = automaticSync.request(storeUserId)

  fun syncStatus(storeUserId: String): StateFlow<SyncStatus> = syncEngine.status(storeUserId)

  /**
   * When the offline lease of [account] ends, in epoch millis, or `null` when there is none. Read-
   * only: Home names the time the store may keep recording without a connection.
   */
  fun offlineUntil(account: Account): Long? = leaseFor(account.storeUserId).expiresAt(account)

  internal fun leaseFor(storeUserId: String): LeaseStore =
      leases.computeIfAbsent(storeUserId) {
        LeaseStore(
            File(leaseDirectory, "lease-$it.preferences_pb"),
            scope,
            leaseVerifier,
            bootCount,
            now,
        )
      }

  /**
   * Runs a pass for [storeUserId]. Opening a store reads no ledger rows (ticket 168), so the pass
   * needs no wait for a load: it starts as soon as the store is open.
   */
  suspend fun syncStore(storeUserId: String): SyncStatus =
      withContext(Dispatchers.IO) {
        val opened = storeMutex.withLock {
          val account = accounts.account(storeUserId) ?: return@withContext SyncStatus.SignedOut
          (stores[storeUserId] ?: createStore(account).also { stores[storeUserId] = it }).also {
            syncUsers[it] = (syncUsers[it] ?: 0) + 1
          }
        }
        try {
          syncEngine.pass(opened).also { result ->
            if (result == SyncStatus.Idle) {
              accounts.update(storeUserId) { it.copy(lastSyncAt = now()) }
            }
          }
        } finally {
          withContext(NonCancellable) {
            storeMutex.withLock {
              val remaining = (syncUsers[opened] ?: 1) - 1
              if (remaining == 0) syncUsers.remove(opened) else syncUsers[opened] = remaining
              if (
                  remaining == 0 &&
                      mutableCurrent.value !== opened &&
                      stores[storeUserId] === opened
              ) {
                stores.remove(storeUserId)
                opened.close()
              }
            }
          }
        }
      }

  val current: StateFlow<StoreScope?> = mutableCurrent.asStateFlow()

  /**
   * The first screen: Login without a store or a session, then the password change the server asked
   * for, then approval, then Home.
   */
  suspend fun startRoute(): Any {
    val file = accounts.file()
    if (file.accounts.isEmpty()) return Login
    val activeId = file.activeStoreUserId ?: file.accounts.first().storeUserId
    val account = file.accounts.firstOrNull { it.storeUserId == activeId } ?: return Login
    val session = sessions.inMemorySession(activeId)
    if (session == null && account.sealedRefreshToken == null) return Login
    if (session?.forcePasswordChange == true) return PasswordChange
    if (account.installation?.status != "active") return AwaitingApproval
    // Home reads its rows behind the lock screen: the PIN pad must not wait for the ledger.
    if (mutableCurrent.value?.account?.storeUserId != account.storeUserId) {
      openStore(account, awaitRows = false)
    }
    return Home
  }

  /**
   * Closes the open store, then opens [account]'s database, outbox and repository. Opening reads no
   * ledger rows (ticket 168): it returns after the epoch is set, leaving the one-time summary fill
   * (`repository.load`) running in the background, so Home shows its loading state until
   * `summaryReady`. With [awaitRows] false it does not wait even for the epoch.
   */
  suspend fun openStore(account: Account, awaitRows: Boolean = true): StoreScope =
      withContext(Dispatchers.IO) {
        storeMutex.withLock {
          closeCurrent()
          val opened =
              stores[account.storeUserId]
                  ?: createStore(account, awaitRows).also { stores[account.storeUserId] = it }
          mutableCurrent.value = opened
          opened
        }
      }

  private suspend fun createStore(account: Account, awaitRows: Boolean = true): StoreScope {
    val signer =
        checkNotNull(installations.load(account.keyAlias, account.installationId)) {
          "the installation key for store ${account.storeUserId} is missing"
        }
    val lease = leaseFor(account.storeUserId)
    lease.load(account)
    val database = openDatabase(account.storeUserId)
    val store = LedgerStore(database)
    val outbox = Outbox(database.outboxDao(), dataKey.key)
    val storeJobs =
        CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))
    val storeScope =
        StoreScope(account, database, store, outbox, signer, accounts, online, storeJobs, lease) {
          syncScheduler?.syncNow(account.storeUserId)
          if (syncScheduler != null) automaticSync.request(account.storeUserId)
        }
    if (!awaitRows) {
      // A failed read still ends the app loudly, as it did on the splash, not as a Home that never
      // fills.
      storeJobs.launch { loadRows(storeScope) }
      return storeScope
    }
    try {
      loadRows(storeScope)
      return storeScope
    } catch (error: Throwable) {
      withContext(NonCancellable) { storeScope.close() }
      throw error
    }
  }

  /** The epoch goes in first, so a sync pass starting right after opening has one to send. */
  private suspend fun loadRows(storeScope: StoreScope) {
    storeScope.setEpoch(storeScope.database.metaDao().get()?.epoch)
    // Quick add holds an entry for its undo window; the app died inside one, and the screen had
    // already said the entry was recorded.
    if (storeScope.outbox.releaseAllHeld() > 0) storeScope.onQueued()
    // The one-time fill when the summary table is empty; answers with one count per table else.
    storeScope.repository.load()
    syncScheduler?.schedulePeriodic(storeScope.account.storeUserId)
  }

  suspend fun closeStore() = storeMutex.withLock {
    closeCurrent()
    // The statements of the store that just closed hold its balances; sign-out and a switch land
    // here, so they leave no exports behind.
    StatementExport.clearExports(context)
  }

  private suspend fun closeCurrent() {
    val open = mutableCurrent.value ?: return
    mutableCurrent.value = null
    stores.remove(open.account.storeUserId)
    open.close()
  }

  suspend fun switchStore(storeUserId: String) = sessions.switchTo(storeUserId)

  /** False while anything is unsent, or when [storeUserId] is not the open store. */
  suspend fun finishMove(storeUserId: String): Boolean {
    val open = current.value?.takeIf { it.account.storeUserId == storeUserId } ?: return false
    return open.repository.finishMove {
      accounts.update(storeUserId) { it.copy(move = MoveState.FINISHED) }
    }
  }

  suspend fun unsentCount(): Int = sessions.unsentCount()

  /**
   * Removes a store from this phone: its key, database file and account. Refused while
   * [lostOnRemoval] counts anything, unless the caller has confirmed twice.
   */
  suspend fun removeStore(storeUserId: String, confirmedTwice: Boolean = false): Boolean =
      withContext(Dispatchers.IO) {
        storeMutex.withLock {
          val account = accounts.account(storeUserId) ?: return@withContext true
          if (countRows(storeUserId, ::isLostOnRemoval) > 0 && !confirmedTwice)
              return@withContext false
          syncScheduler?.cancel(storeUserId)
          automaticSync.cancel(storeUserId)
          leases[storeUserId]?.clear()
          val open = stores.remove(storeUserId)
          if (mutableCurrent.value?.account?.storeUserId == storeUserId) {
            sessions.leave(storeUserId)
            mutableCurrent.value = null
          }
          open?.close()
          installations.delete(account.keyAlias)
          deleteDatabase(storeUserId)
          accounts.remove(storeUserId)
          // Everything the app kept for this store goes with it: a store added again under the
          // same id must not inherit an old photo, hidden ids or reminders.
          val photos = PhotoStore(context)
          PhotoKind.entries.forEach { kind -> runCatching { photos.delete(storeUserId, kind) } }
          TrashHidden.forget(context, storeUserId)
          DueReminders.get(context).forget(storeUserId)
          StatementExport.clearExports(context)
          true
        }
      }

  override suspend fun open(account: Account) {
    openStore(account)
  }

  override suspend fun close() {
    closeStore()
  }

  override suspend fun unsentCount(storeUserId: String): Int = storeMutex.withLock {
    countRows(storeUserId) { it.state == OutboxState.QUEUED }
  }

  /** The entries only this phone holds: queued, still in their undo window, or refused. */
  suspend fun lostOnRemoval(storeUserId: String): Int = storeMutex.withLock {
    countRows(storeUserId, ::isLostOnRemoval)
  }

  private fun isLostOnRemoval(row: OutboxRow): Boolean =
      row.state == OutboxState.QUEUED || row.state == OutboxState.HELD || row.isRefusedEntry

  private suspend fun countRows(storeUserId: String, matches: (OutboxRow) -> Boolean): Int =
      withDatabaseLocked(storeUserId) { database ->
        Outbox(database.outboxDao(), dataKey.key).snapshot().count(matches)
      }

  /**
   * Runs [block] on [storeUserId]'s one database for a background read. A second connection to an
   * open store's file must never exist: its long transaction holds the write lock, and the open
   * database's invalidation tracker then dies with an uncaught SQLITE_BUSY.
   */
  suspend fun <T> withDatabase(storeUserId: String, block: suspend (LedgerDatabase) -> T): T =
      storeMutex.withLock {
        withDatabaseLocked(storeUserId, block)
      }

  private suspend fun <T> withDatabaseLocked(
      storeUserId: String,
      block: suspend (LedgerDatabase) -> T,
  ): T {
    stores[storeUserId]?.let {
      return block(it.database)
    }
    val database = openDatabase(storeUserId)
    return try {
      block(database)
    } finally {
      withContext(Dispatchers.IO) { database.close() }
    }
  }

  companion object {
    fun create(context: Context): AppGraph {
      val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
      val dataKey = DataKey.get(context)
      val client = ApiHttpClient.client
      val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
      return AppGraph(
          context = context,
          client = client,
          dataKey = dataKey,
          accounts =
              Accounts.create(scope, File(context.filesDir, Accounts.FILE_NAME), dataKey.key),
          authApi = AuthApi(client, BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY),
          ledgerApi =
              LedgerApi(client, BuildConfig.API_BASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY),
          installations = KeystoreInstallations,
          openDatabase = { LedgerDatabase.open(context, it) },
          deleteDatabase = { context.deleteDatabase("ledger-$it.db") },
          online = { internetAvailable(context) },
          deviceLabel = deviceName(context),
          scope = scope,
          syncScheduler = SyncScheduler(context),
          leaseDirectory = context.filesDir,
          bootCount = { boot },
      )
    }
  }
}

/**
 * The open store's people a pick is compared against; Room is the only copy (ticket 168), so the
 * picker reads the stored summaries and the trash, not a ledger view.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun AppGraph.contactPeople(): Flow<SadadPeople?> = current.flatMapLatest { scope ->
  if (scope == null) {
    flowOf(null)
  } else {
    combine(
        scope.database.contactSummaryDao().observe(),
        scope.personLedger.archivedContacts(),
    ) { rows, archived ->
      SadadPeople(rows.map { it.toContactView() }, archived)
    }
  }
}

/** The open installation's permissions by name; empty while no store is open. */
@OptIn(ExperimentalCoroutinesApi::class)
fun AppGraph.permissions(): Flow<Map<String, Boolean>> = current.flatMapLatest { scope ->
  val storeUserId = scope?.account?.storeUserId
  accounts.accounts.map { accounts ->
    accounts.firstOrNull { it.storeUserId == storeUserId }?.installation?.permissions.orEmpty()
  }
}
