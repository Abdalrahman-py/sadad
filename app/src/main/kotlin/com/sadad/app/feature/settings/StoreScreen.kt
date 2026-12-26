package com.sadad.app.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sadad.app.BuildConfig
import com.sadad.app.R
import com.sadad.app.SadadApplication
import com.sadad.app.data.sync.SyncScheduler
import com.sadad.app.feature.lock.AppLock
import com.sadad.app.feature.lock.rememberActivityBiometric
import com.sadad.app.feature.notifications.DueReminders
import com.sadad.app.feature.photo.PhotoEditor
import com.sadad.app.feature.photo.PhotoKind
import com.sadad.app.feature.trash.TrashHidden
import com.sadad.app.feature.updates.UpdateCenter
import com.sadad.app.requireGraph
import com.sadad.app.ui.ShowSnackbar
import java.time.Clock
import kotlinx.coroutines.delay

/** Stable handles the store tab's tests find its list and its rows by. */
object SettingsTags {
  const val LIST = "settings:list"
  const val PHOTO = "settings:photo"
  const val PROFILE = "settings:profile"
  const val SWITCHER = "settings:switcher"
  const val ADD_STORE = "settings:add-store"
  const val SYNC_NOW = "settings:sync-now"
  const val RECOVERY = "settings:recovery"
  const val TRASH = "settings:trash"
  const val THEME = "settings:theme"
  const val PALETTE = "settings:palette"
  const val SUPPLIERS = "settings:suppliers"
  const val NOTIFICATIONS = "settings:notifications"
  const val SUPPORT = "settings:support"
  const val SIGN_OUT = "settings:sign-out"
  const val REMOVE = "settings:remove"
  const val VERSION = "settings:version"
  const val MOVE_START = "settings:move:start"
  const val MOVE_PLAY = "settings:move:play"
  const val MOVE_FINISH = "settings:move:finish"
  const val MOVE_CANCEL = "settings:move:cancel"
  const val UPDATE = "settings:update"
}

/**
 * Where the rows lead. The routes belong to the shell (`ui/SadadApp.kt`), so each is a callback; a
 * screen opened without them just does nothing on those rows.
 */
internal data class SettingsNavigation(
    val onOpenTrash: () -> Unit = {},
    val onOpenRecovery: () -> Unit = {},
    /** The password-change route, used voluntarily here. */
    val onChangePassword: () -> Unit = {},
    /** «مزامنة الآن»: the screen starts the sync and tells how it ended. */
    val onSyncNow: () -> Unit = {},
    /** The Login route, to add another store. */
    val onAddStore: () -> Unit = {},
    /** No store is open any more: signed out, removed, or the other store has no session. */
    val onNeedsLogin: () -> Unit = {},
)

/**
 * The المتجر tab, as `boards/Store.dc.html` draws it: the store card with its switcher, then
 * devices and sync, security, data, appearance, support and the version. Every section reads the
 * state the [SettingsViewModel] already exposes; the screen owns only what is drawn.
 */
@Composable
fun StoreScreen(
    onOpenTrash: () -> Unit = {},
    onOpenRecovery: () -> Unit = {},
    onChangePassword: () -> Unit = {},
    onAddStore: () -> Unit = {},
    onNeedsLogin: () -> Unit = {},
    onOpenUpdates: () -> Unit = {},
    settingsViewModel: SettingsViewModel = storeViewModel(),
    /** False on the Play build: no update row, and the updater is never created. */
    selfUpdate: Boolean = BuildConfig.SELF_UPDATE,
) {
  val state by settingsViewModel.state.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val update =
      if (selfUpdate) {
        val updates = remember(context) { UpdateCenter.get(context.applicationContext) }
        updates.state.collectAsStateWithLifecycle().value
      } else {
        null
      }
  var storesOpen by rememberSaveable { mutableStateOf(false) }
  var showStorePhoto by rememberSaveable { mutableStateOf(false) }
  val openStore = state.store.accounts.firstOrNull { it.active }?.storeUserId
  // «مزامنة الآن» says it started, then how it ended: sent, offline, or what refused.
  var syncAsked by rememberSaveable { mutableStateOf(false) }
  var toast by remember { mutableStateOf<String?>(null) }
  val syncStarted = stringResource(R.string.settings_sync_started)
  val syncDone = stringResource(R.string.settings_sync_done)
  val phrase = statusPhrase(state.devices.sync)
  LaunchedEffect(state.devices.sync) {
    if (!syncAsked) return@LaunchedEffect
    when (state.devices.sync) {
      SyncLine.Running -> Unit
      SyncLine.Idle -> {
        toast = syncDone
        syncAsked = false
      }
      else -> {
        toast = phrase ?: syncDone
        syncAsked = false
      }
    }
  }
  // A sync that finds nothing to do never leaves «Idle»: say so rather than stay silent.
  LaunchedEffect(syncAsked) {
    if (syncAsked) {
      delay(6_000)
      if (syncAsked && state.devices.sync == SyncLine.Idle) {
        toast = syncDone
        syncAsked = false
      }
    }
  }
  // Re-read on resume: a fingerprint enrolled in the system settings shows its switch on return.
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    settingsViewModel.security.refreshBiometricSensor()
  }
  LaunchedEffect(state.outcome) {
    if (state.outcome == SettingsOutcome.NEEDS_LOGIN) {
      settingsViewModel.ui.consumeOutcome()
      onNeedsLogin()
    }
  }
  val navigation =
      SettingsNavigation(
          onOpenTrash = onOpenTrash,
          onOpenRecovery = onOpenRecovery,
          onChangePassword = onChangePassword,
          onAddStore = onAddStore,
          onNeedsLogin = onNeedsLogin,
          onSyncNow = {
            syncAsked = true
            toast = syncStarted
            settingsViewModel.devices.downloadLatest()
          },
      )
  ShowSnackbar(message = toast, onShown = { toast = null })
  Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
      LazyColumn(
          modifier = Modifier.fillMaxSize().testTag(SettingsTags.LIST),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        storeCard(
            store = state.store,
            commands = settingsViewModel.store,
            storesOpen = storesOpen,
            onToggleStores = { storesOpen = !storesOpen },
            onAddStore = onAddStore,
            onPickStore = { storesOpen = false },
        )
        state.move?.let { moveSection(it, settingsViewModel.move, state.error, context) }
        dataSection(state.data, navigation)
        devicesSection(state.devices, navigation)
        securitySection(state.security, settingsViewModel.security, navigation)
        appearanceSection(
            state.theme,
            state.palette,
            state.suppliers,
            settingsViewModel.appearance,
            context,
        )
        accountSection(settingsViewModel.account, state.busy, state.error)
        supportItem(context)
        if (update != null) updateItem(update, onOpenUpdates)
        versionItem()
      }
    }
  }
  SettingsDialogs(
      state,
      settingsViewModel.store,
      settingsViewModel.security,
      settingsViewModel.account,
      settingsViewModel.move,
      settingsViewModel.ui,
      openStore = openStore,
      onOpenPhoto = { showStorePhoto = true },
  )
  // After the dialogs: opened from the profile dialog, its window goes on top.
  if (showStorePhoto && openStore != null) {
    PhotoEditor(openStore, PhotoKind.STORE, { showStorePhoto = false }) {
      settingsViewModel.state.value.store.accounts.firstOrNull { it.active }?.storeUserId
    }
  }
}

@Composable
private fun storeViewModel(): SettingsViewModel {
  val app = LocalContext.current.applicationContext as SadadApplication
  val graph = requireGraph()
  val biometric = rememberActivityBiometric()
  return viewModel(
      factory =
          viewModelFactory {
            initializer {
              SettingsViewModel(
                  source = graph.settingsSource(),
                  saved = createSavedStateHandle(),
                  preferences = ThemePreference.get(app),
                  lock = AppLock.get(app),
                  scheduler = SyncScheduler(app),
                  clock = Clock.systemDefaultZone(),
                  biometricAvailable = biometric::available,
                  syncStatus = graph::syncStatus,
                  reminders = DueReminders.get(app)::dismissed,
                  hiddenTrash = { storeUserId -> TrashHidden.get(app, storeUserId).ids },
              )
            }
          }
  )
}
