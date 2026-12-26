package com.sadad.app.a11y

import android.content.Context
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.data.sync.SyncStatus
import com.sadad.app.feature.auth.AuthTags
import com.sadad.app.feature.auth.AwaitingApprovalScreen
import com.sadad.app.feature.auth.AwaitingApprovalViewModel
import com.sadad.app.feature.auth.LoginScreen
import com.sadad.app.feature.auth.LoginViewModel
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.auth.PasswordChangeScreen
import com.sadad.app.feature.auth.PasswordChangeViewModel
import com.sadad.app.feature.auth.authSource
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The auth screens at both font sizes (ticket 76). */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class, qualifiers = PHONE_QUALIFIERS)
class AuthA11yTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test fun login() = login(NORMAL_FONT)

  @Test fun loginAtLargestFont() = login(LARGEST_FONT)

  private fun login(fontScale: Float) {
    TestGraph.unsigned().use { fixture ->
      val model = LoginViewModel(fixture.graph.authSource(), SavedStateHandle(), context)
      compose.showAt(fontScale) { LoginScreen(viewModel = model, onNavigate = {}) }
      compose.assertAccessible(
          hasTestTag(AuthTags.USERNAME),
          hasTestTag(AuthTags.PASSWORD),
          hasTestTag(AuthTags.LOGIN_BUTTON),
      )
    }
  }

  @Test fun passwordChange() = passwordChange(NORMAL_FONT)

  @Test fun passwordChangeAtLargestFont() = passwordChange(LARGEST_FONT)

  private fun passwordChange(fontScale: Float) {
    TestGraph.unsigned().use { fixture ->
      val model = PasswordChangeViewModel(fixture.graph.authSource(), context)
      compose.showAt(fontScale) { PasswordChangeScreen(viewModel = model, onNavigate = {}) }
      compose.assertAccessible(
          hasTestTag(AuthTags.PASSWORD_CURRENT),
          hasTestTag(AuthTags.PASSWORD_NEW),
          hasTestTag(AuthTags.PASSWORD_CONFIRM),
          hasTestTag(AuthTags.PASSWORD_SAVE),
      )
    }
  }

  @Test fun approval() = approval(NORMAL_FONT)

  @Test fun approvalAtLargestFont() = approval(LARGEST_FONT)

  private fun approval(fontScale: Float) {
    TestGraph.unsigned().use { fixture ->
      awaiting { fixture.signIn(STORE_A) }
      val model =
          AwaitingApprovalViewModel(
              fixture.graph.authSource(),
              context,
              statusFor = { MutableStateFlow(SyncStatus.AwaitingApproval) },
              sync = {},
          )
      compose.showAt(fontScale) { AwaitingApprovalScreen(viewModel = model, onNavigate = {}) }
      compose.waitUntil(5_000) {
        compose.onAllNodes(hasTestTag(AuthTags.DEVICE_NAME)).fetchSemanticsNodes().isNotEmpty()
      }
      compose.assertAccessible(
          hasTestTag(AuthTags.DEVICE_NAME),
          hasTestTag(AuthTags.APPROVAL_SAVE),
      )
    }
  }
}
