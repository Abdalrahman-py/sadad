package com.sadad.app.feature.auth

import android.content.Context
import android.provider.Settings
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.R
import com.sadad.app.data.sync.SyncStatus
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class AuthScreensTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun theLoginButtonIsDisabledWhileBusy() {
    TestGraph.unsigned().use { fixture ->
      fixture.server.enqueue(
          MockResponse.Builder()
              .body(
                  """{"access_token":"e30.eyJhcHBfbWV0YWRhdGEiOnt9fQ.signature","refresh_token":"refresh-a","expires_at":${java.time.Instant.now().epochSecond + 3_600},"user":{"id":"${com.sadad.app.testing.STORE_A}"}}"""
              )
              .headersDelay(3, TimeUnit.SECONDS)
              .build()
      )
      var navigated: Any? = null
      val model = LoginViewModel(fixture.graph.authSource(), SavedStateHandle(), context)
      compose.setContent {
        LoginScreen(viewModel = model, onNavigate = { navigated = it })
      }
      compose.onNodeWithTag(AuthTags.USERNAME).performTextInput("store-a")
      compose.onNodeWithTag(AuthTags.PASSWORD).performTextInput("password-store-a")

      // The restyled card is taller than the default test viewport, so the button starts below the
      // fold and a click there never lands: scroll to it the way a user would.
      compose.onNodeWithTag(AuthTags.LOGIN_BUTTON).performScrollTo()
      compose.onNodeWithTag(AuthTags.LOGIN_BUTTON).performClick()
      compose.waitForIdle()

      compose.onNodeWithTag(AuthTags.LOGIN_BUTTON).assertIsNotEnabled()
      assertNull(navigated)
    }
  }

  @Test
  fun loginDropsTheSloganAndShowsSupportOnOneRow() {
    TestGraph.unsigned().use { fixture ->
      val model = LoginViewModel(fixture.graph.authSource(), SavedStateHandle(), context)
      compose.setContent { LoginScreen(viewModel = model, onNavigate = {}) }

      compose.onNodeWithText(context.getString(R.string.brand_tagline)).assertDoesNotExist()
      compose.onNodeWithText("أدخل حساب المتجر الذي أنشأه الأدمن").assertDoesNotExist()
      compose.onNodeWithText("ليس لديك حساب؟").assertExists()
      compose.onNodeWithText("تواصل معنا").assertExists()
    }
  }

  @Test
  fun passwordChangeDropsTheExplanationAndKeepsTheFields() {
    TestGraph.unsigned().use { fixture ->
      val model = PasswordChangeViewModel(fixture.graph.authSource(), context)
      compose.setContent { PasswordChangeScreen(viewModel = model, onNavigate = {}) }

      compose.onNodeWithText("مؤقتة من الأدمن", substring = true).assertDoesNotExist()
      compose.onNodeWithTag(AuthTags.PASSWORD_CURRENT).assertExists()
      compose.onNodeWithTag(AuthTags.PASSWORD_NEW).assertExists()
      compose.onNodeWithTag(AuthTags.PASSWORD_CONFIRM).assertExists()
    }
  }

  @Test
  fun theForcedPasswordChangeShowsOnlyTheNewPasswordAndItsConfirmation() {
    TestGraph.unsigned().use { fixture ->
      runBlocking {
        fixture.signIn(STORE_A, forcePasswordChange = true)
        fixture.graph.sessions.holdTemporaryPassword("K7M2QX")
      }
      val model = PasswordChangeViewModel(fixture.graph.authSource(), context)
      compose.setContent { PasswordChangeScreen(viewModel = model, onNavigate = {}) }

      compose.onNodeWithTag(AuthTags.PASSWORD_CURRENT).assertDoesNotExist()
      compose.onAllNodes(hasSetTextAction()).assertCountEquals(2)
    }
  }

  @Test
  fun approvalShowsOneFieldPrefilledWithTheDeviceNameAndSavesItAsBothValues() {
    Settings.Global.putString(
        context.contentResolver,
        Settings.Global.DEVICE_NAME,
        "Mike's S22 Ultra",
    )
    TestGraph.unsigned().use { fixture ->
      runBlocking { fixture.signIn(STORE_A) }
      val model =
          AwaitingApprovalViewModel(
              fixture.graph.authSource(),
              context,
              statusFor = { MutableStateFlow(SyncStatus.AwaitingApproval) },
              sync = {},
          )
      compose.setContent { AwaitingApprovalScreen(viewModel = model, onNavigate = {}) }
      compose.waitUntil(5_000) {
        compose.onAllNodes(hasTestTag(AuthTags.DEVICE_NAME)).fetchSemanticsNodes().isNotEmpty()
      }

      compose.onAllNodes(hasSetTextAction()).assertCountEquals(1)
      compose
          .onNodeWithTag(AuthTags.DEVICE_NAME)
          .assertTextEquals(
              context.getString(R.string.approval_device_name),
              "Mike's S22 Ultra",
              includeEditableText = true,
          )
      compose.onNodeWithText("من يستخدم هذا الجهاز؟").assertDoesNotExist()
      compose.onNodeWithText("لحماية الدفتر", substring = true).assertDoesNotExist()
      compose.onNodeWithText("يظهر هذا الاسم لصاحب المتجر", substring = true).assertDoesNotExist()

      compose.onNodeWithTag(AuthTags.DEVICE_NAME).performTextReplacement("هاتف الكاشير")
      compose.onNodeWithTag(AuthTags.APPROVAL_SAVE).performClick()
      compose.waitUntil(5_000) {
        runBlocking {
          val account = fixture.graph.accounts.account(STORE_A)
          account?.staffName == "هاتف الكاشير" && account.label == "هاتف الكاشير"
        }
      }

      val account = runBlocking { fixture.graph.accounts.account(STORE_A)!! }
      org.junit.Assert.assertEquals("هاتف الكاشير", account.staffName)
      org.junit.Assert.assertEquals("هاتف الكاشير", account.label)
    }
  }
}
