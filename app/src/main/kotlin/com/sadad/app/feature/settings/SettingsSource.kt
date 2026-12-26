package com.sadad.app.feature.settings

import com.sadad.app.AppGraph
import com.sadad.app.data.session.Accounts
import com.sadad.app.data.session.StoreScope
import kotlinx.coroutines.flow.StateFlow

/**
 * What the settings modules use from the app: the open store, the accounts and the session calls.
 */
interface SettingsSource {
  val current: StateFlow<StoreScope?>
  val accounts: Accounts

  /** The com.sadad.app build: only it offers the move. */
  val oldApp: Boolean

  /** False while the open store [storeUserId] still has something unsent. */
  suspend fun finishMove(storeUserId: String): Boolean

  suspend fun switchStore(storeUserId: String)

  suspend fun unsentCount(storeUserId: String): Int

  /** How many entries removing the store would lose: unsent, or refused and not dismissed. */
  suspend fun lostOnRemoval(storeUserId: String): Int

  suspend fun signOut()

  /** Removes a store from this phone; false when [lostOnRemoval] needs a second confirmation. */
  suspend fun removeStore(storeUserId: String, confirmedTwice: Boolean): Boolean

  /** The Arabic sentence for an `errors.json` [code]. */
  fun errorText(code: String): String
}

fun AppGraph.settingsSource(): SettingsSource {
  val graph = this
  return object : SettingsSource {
    override val current = graph.current
    override val accounts = graph.accounts
    override val oldApp = graph.oldApp

    override suspend fun finishMove(storeUserId: String) = graph.finishMove(storeUserId)

    override suspend fun switchStore(storeUserId: String) {
      graph.switchStore(storeUserId)
    }

    override suspend fun unsentCount(storeUserId: String) = graph.unsentCount(storeUserId)

    override suspend fun lostOnRemoval(storeUserId: String) = graph.lostOnRemoval(storeUserId)

    override suspend fun signOut() = graph.sessions.signOut()

    override suspend fun removeStore(storeUserId: String, confirmedTwice: Boolean) =
        graph.removeStore(storeUserId, confirmedTwice)

    override fun errorText(code: String) = graph.errorMessages.text(code)
  }
}
