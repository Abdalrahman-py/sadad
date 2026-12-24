package com.sadad.app.feature.auth

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sadad.app.R
import com.sadad.app.data.net.ApiException
import com.sadad.app.data.session.deviceName
import com.sadad.app.data.sync.SyncStatus
import com.sadad.app.ui.Login
import com.sadad.app.ui.PasswordChange
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginState(
    val username: String = "",
    val password: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    val destination: Any? = null,
) {
  // The generated one would print the password.
  override fun toString(): String = "LoginState(redacted)"
}

class LoginViewModel(
    private val source: AuthSource,
    private val saved: SavedStateHandle,
    private val context: Context,
) : ViewModel() {
  private val mutable =
      MutableStateFlow(LoginState(username = saved.get<String>(USERNAME).orEmpty()))
  val state: StateFlow<LoginState> = mutable.asStateFlow()

  fun onUsernameChange(value: String) {
    saved[USERNAME] = value
    mutable.update { it.copy(username = value, error = null) }
  }

  fun onPasswordChange(value: String) {
    mutable.update { it.copy(password = value, error = null) }
  }

  fun signIn() {
    if (mutable.value.busy) return
    val current = mutable.value
    viewModelScope.launch {
      mutable.update { it.copy(busy = true, error = null) }
      try {
        // A pasted or autocorrected space at either end is never part of the credential.
        source.signIn(current.username.trim(), current.password.trim())
        // Only the route that shows the ledger (Home) opens the store here; approval and the
        // password change navigate on the token alone.
        val destination = source.startRoute()
        if (destination == PasswordChange) source.holdTemporaryPassword(current.password.trim())
        mutable.update { it.copy(busy = false, destination = destination) }
      } catch (refused: ApiException) {
        val text =
            if (refused.code == "invalid_credentials") {
              context.getString(R.string.error_invalid_credentials)
            } else {
              source.errorText(refused.code)
            }
        mutable.update { it.copy(busy = false, error = text) }
      } catch (_: IOException) {
        mutable.update {
          it.copy(busy = false, error = source.errorText("temporary_service_failure"))
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        // The session is stored and only opening the store failed: signing in again retries.
        mutable.update {
          it.copy(busy = false, error = source.errorText("temporary_service_failure"))
        }
      }
    }
  }

  private companion object {
    const val USERNAME = "username"
  }
}

data class PasswordChangeState(
    val current: String = "",
    /** False while the temporary password from sign-in is held: the screen hides its field. */
    val asksCurrent: Boolean = true,
    val new: String = "",
    val confirm: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    val destination: Any? = null,
) {
  // The generated one would print the passwords.
  override fun toString(): String = "PasswordChangeState(redacted)"
}

class PasswordChangeViewModel(
    private val source: AuthSource,
    private val context: Context,
) : ViewModel() {
  private val mutable =
      MutableStateFlow(
          source.temporaryPassword().let {
            PasswordChangeState(current = it.orEmpty(), asksCurrent = it == null)
          }
      )
  val state: StateFlow<PasswordChangeState> = mutable.asStateFlow()

  fun onCurrentChange(value: String) = mutable.update { it.copy(current = value, error = null) }

  fun onNewChange(value: String) = mutable.update { it.copy(new = value, error = null) }

  fun onConfirmChange(value: String) = mutable.update { it.copy(confirm = value, error = null) }

  fun change() {
    if (mutable.value.busy) return
    val current = mutable.value
    val invalid =
        when {
          current.current.isEmpty() -> context.getString(R.string.error_password_current_required)
          current.new.length !in PASSWORD_MIN..PASSWORD_MAX ->
              context.getString(R.string.error_password_length)
          current.new != current.confirm -> context.getString(R.string.error_password_mismatch)
          current.new == current.current -> context.getString(R.string.error_password_same)
          else -> null
        }
    if (invalid != null) {
      mutable.update { it.copy(error = invalid) }
      return
    }
    viewModelScope.launch {
      mutable.update { it.copy(busy = true, error = null) }
      try {
        source.changePassword(current.current, current.new)
        source.enrollAfterPasswordChange()
        // A fresh state: no password stays behind once it is changed.
        mutable.value = PasswordChangeState(destination = source.startRoute())
      } catch (refused: ApiException) {
        // The session ended while this screen was open: no retry here can succeed.
        if (refused.code == "authorization_required" && source.startRoute() == Login) {
          mutable.value = PasswordChangeState(destination = Login)
        } else {
          failed(refused.code)
        }
      } catch (_: IOException) {
        failed("temporary_service_failure")
      }
    }
  }

  private fun failed(code: String) {
    val error = source.errorText(code)
    // Refused, or changed before the new sign-in failed: the owner has to type the current one.
    val heldIsGone = source.temporaryPassword() == null
    mutable.update {
      if (!it.asksCurrent && heldIsGone) {
        it.copy(current = "", asksCurrent = true, busy = false, error = error)
      } else {
        it.copy(busy = false, error = error)
      }
    }
  }

  // Internal so the screen's live checklist reads the same limits the save checks.
  internal companion object {
    const val PASSWORD_MIN = 8
    const val PASSWORD_MAX = 128
  }
}

data class AwaitingApprovalState(
    val loading: Boolean = true,
    val needsDetails: Boolean = false,
    val deviceName: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    val status: SyncStatus? = null,
    val statusText: String? = null,
    val destination: Any? = null,
)

class AwaitingApprovalViewModel(
    private val source: AuthSource,
    private val context: Context,
    private val statusFor: (String) -> StateFlow<SyncStatus> = source::syncStatus,
    private val sync: suspend (String) -> Unit = { source.syncStore(it) },
    private val phoneDeviceName: () -> String = { deviceName(context) },
) : ViewModel() {
  private val mutable = MutableStateFlow(AwaitingApprovalState())
  val state: StateFlow<AwaitingApprovalState> = mutable.asStateFlow()
  private var storeUserId: String? = null

  init {
    viewModelScope.launch {
      val id =
          source.openStoreUserId()
              ?: source.accounts.file().activeStoreUserId
              ?: run {
                mutable.update { it.copy(loading = false) }
                return@launch
              }
      storeUserId = id
      val account = source.accounts.account(id)
      val needsDetails = account == null || account.staffName.isBlank()
      mutable.update {
        it.copy(
            loading = false,
            needsDetails = needsDetails,
            deviceName = if (needsDetails) phoneDeviceName() else account?.staffName.orEmpty(),
        )
      }
      if (account == null) return@launch
      statusFor(id).collect(::onStatus)
    }
  }

  fun onDeviceNameChange(value: String) = mutable.update {
    it.copy(deviceName = value, error = null)
  }

  fun save() {
    if (mutable.value.busy) return
    val name = mutable.value.deviceName.trim()
    val invalid =
        when {
          name.isEmpty() -> context.getString(R.string.error_device_name_required)
          name.length > DEVICE_NAME_MAX -> context.getString(R.string.error_device_name_long)
          else -> null
        }
    if (invalid != null) {
      mutable.update { it.copy(error = invalid) }
      return
    }
    val id = storeUserId ?: return
    viewModelScope.launch {
      mutable.update { it.copy(busy = true, error = null) }
      source.accounts.update(id) { it.copy(staffName = name, label = name) }
      val synced = runSync(id)
      mutable.update { it.copy(busy = false, needsDetails = !synced) }
    }
  }

  fun checkAgain() {
    if (mutable.value.busy) return
    val id = storeUserId ?: return
    viewModelScope.launch {
      mutable.update { it.copy(busy = true, error = null) }
      runSync(id)
      mutable.update { it.copy(busy = false) }
    }
  }

  private suspend fun runSync(id: String): Boolean =
      try {
        sync(id)
        true
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        mutable.update { it.copy(error = source.errorText("temporary_service_failure")) }
        false
      }

  private suspend fun onStatus(status: SyncStatus) {
    mutable.update { it.copy(status = status, statusText = statusMessage(status)) }
    if (status != SyncStatus.Idle || mutable.value.destination != null) return
    val id = storeUserId ?: return
    if (source.accounts.account(id)?.installation?.status == "active") {
      mutable.update { it.copy(destination = source.startRoute()) }
    }
  }

  private fun statusMessage(status: SyncStatus): String? =
      when (status) {
        SyncStatus.Idle -> null
        SyncStatus.Running -> context.getString(R.string.approval_running)
        SyncStatus.AwaitingApproval -> context.getString(R.string.approval_awaiting)
        SyncStatus.Offline -> context.getString(R.string.approval_offline)
        SyncStatus.Retry -> context.getString(R.string.approval_retry)
        SyncStatus.Revoked -> source.errorText("installation_or_session_revoked")
        SyncStatus.Suspended -> source.errorText("store_suspended")
        SyncStatus.SignedOut -> source.errorText("authorization_required")
        SyncStatus.PasswordChangeRequired -> source.errorText("password_change_required")
        is SyncStatus.Failed -> source.errorText(status.code)
      }

  private companion object {
    const val DEVICE_NAME_MAX = 80
  }
}
