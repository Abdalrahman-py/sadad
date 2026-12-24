package com.sadad.app.feature.auth

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.Home
import com.sadad.app.ui.Login
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PasswordChangeViewModelTest {
  @get:Rule val main = MainDispatcherRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  private fun viewModel(fixture: TestGraph) =
      PasswordChangeViewModel(fixture.graph.authSource(), context)

  @Test
  fun aNewPasswordOfSevenCharactersIsRefusedWithoutARequest() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, forcePasswordChange = true)
      val requests = fixture.server.requestCount
      val model = viewModel(fixture)
      model.onCurrentChange("old-password-long")
      model.onNewChange("1234567")
      model.onConfirmChange("1234567")

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertEquals("استخدم 8 أحرف على الأقل لكلمة المرور.", state.error)
      assertEquals(requests, fixture.server.requestCount)
      assertNull(state.destination)
    }
  }

  @Test
  fun aMismatchWithTheConfirmationIsRefusedWithoutARequest() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, forcePasswordChange = true)
      val requests = fixture.server.requestCount
      val model = viewModel(fixture)
      model.onCurrentChange("old-password-long")
      model.onNewChange("new-password-long")
      model.onConfirmChange("different-password")

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertEquals("كلمتا المرور غير متطابقتين.", state.error)
      assertEquals(requests, fixture.server.requestCount)
    }
  }

  @Test
  fun theSamePasswordIsRefusedWithoutARequest() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, forcePasswordChange = true)
      val requests = fixture.server.requestCount
      val model = viewModel(fixture)
      model.onCurrentChange("same-password-long")
      model.onNewChange("same-password-long")
      model.onConfirmChange("same-password-long")

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertEquals("كلمة المرور الجديدة مطابقة للحالية.", state.error)
      assertEquals(requests, fixture.server.requestCount)
    }
  }

  @Test
  fun anIncorrectCurrentPasswordShowsItsArabicText() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, forcePasswordChange = true)
      fixture.server.enqueue(
          MockResponse.Builder().code(403).body("""{"code":"current_password_incorrect"}""").build()
      )
      val model = viewModel(fixture)
      model.onCurrentChange("wrong-password")
      model.onNewChange("new-password-long")
      model.onConfirmChange("new-password-long")

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertEquals("كلمة المرور الحالية غير صحيحة.", state.error)
      assertNull(state.destination)
    }
  }

  @Test
  fun successRefreshesTheSessionAndGoesHome() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, forcePasswordChange = true)
      fixture.activate(STORE_A)
      fixture.server.enqueue(
          MockResponse.Builder().body("""{"ok":true,"forcePasswordChange":false}""").build()
      )
      fixture.enqueueSession(STORE_A, forcePasswordChange = false, refreshToken = "clean")
      val model = viewModel(fixture)
      model.onCurrentChange("temporary-password")
      model.onNewChange("new-password-long")
      model.onConfirmChange("new-password-long")

      model.change()

      val state = model.state.first { !it.busy && it.destination != null }
      assertEquals(Home, state.destination)
      assertEquals("clean", fixture.graph.accounts.refreshToken(STORE_A))
    }
  }

  @Test
  fun afterAForcedSignInTheTemporaryPasswordIsSentWithoutBeingAskedFor() = runTest {
    TestGraph.unsigned().use { fixture ->
      val model = afterForcedSignIn(fixture)
      fixture.activate(STORE_A)
      fixture.server.enqueue(MockResponse.Builder().body("""{"ok":true}""").build())
      fixture.enqueueSession(STORE_A)
      assertFalse(model.state.value.asksCurrent)
      model.onNewChange("new-password-long")
      model.onConfirmChange("new-password-long")

      model.change()

      val state = model.state.first { !it.busy && it.destination != null }
      assertEquals(Home, state.destination)
      fixture.server.takeRequest()
      assertEquals(
          """{"currentPassword":"$TEMPORARY","newPassword":"new-password-long"}""",
          fixture.server.takeRequest().body!!.utf8(),
      )
      assertNull(fixture.graph.sessions.temporaryPassword)
      assertEquals(listOf("", "", ""), listOf(state.current, state.new, state.confirm))
    }
  }

  @Test
  fun openedFromSettingsTheCurrentPasswordIsRequired() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      val requests = fixture.server.requestCount
      val model = viewModel(fixture)
      assertTrue(model.state.value.asksCurrent)
      model.onNewChange("new-password-long")
      model.onConfirmChange("new-password-long")

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertEquals("اكتب كلمة المرور الحالية.", state.error)
      assertEquals(requests, fixture.server.requestCount)
    }
  }

  @Test
  fun aNewPasswordEqualToTheHeldTemporaryOneIsRefused() = runTest {
    TestGraph.unsigned().use { fixture ->
      val model = afterForcedSignIn(fixture)
      val requests = fixture.server.requestCount
      model.onNewChange(TEMPORARY)
      model.onConfirmChange(TEMPORARY)

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertEquals("كلمة المرور الجديدة مطابقة للحالية.", state.error)
      assertFalse(state.asksCurrent)
      assertEquals(requests, fixture.server.requestCount)
    }
  }

  @Test
  fun aRefusedTemporaryPasswordBringsTheFieldBackEmpty() = runTest {
    TestGraph.unsigned().use { fixture ->
      val model = afterForcedSignIn(fixture)
      assertFalse(model.state.value.asksCurrent)
      fixture.server.enqueue(
          MockResponse.Builder().code(403).body("""{"code":"current_password_incorrect"}""").build()
      )
      model.onNewChange("new-password-long")
      model.onConfirmChange("new-password-long")

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertEquals("كلمة المرور الحالية غير صحيحة.", state.error)
      assertTrue(state.asksCurrent)
      assertEquals("", state.current)
      assertEquals("new-password-long", state.new)
    }
  }

  @Test
  fun anOfflineForcedChangeKeepsTheTemporaryPasswordForARetry() = runTest {
    TestGraph.unsigned().use { fixture ->
      val model = afterForcedSignIn(fixture)
      fixture.server.close()
      model.onNewChange("new-password-long")
      model.onConfirmChange("new-password-long")

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertFalse(state.asksCurrent)
      assertEquals(TEMPORARY, state.current)
      assertEquals(TEMPORARY, fixture.graph.sessions.temporaryPassword)
    }
  }

  @Test
  fun aRefusedRefreshDuringTheChangeGoesToLogin() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, expiresInSeconds = 30)
      fixture.activate(STORE_A)
      val model = fromSettings(fixture)
      fixture.server.enqueue(
          MockResponse.Builder().code(400).body("""{"code":"invalid_grant"}""").build()
      )

      model.change()

      val state = model.state.first { !it.busy && it.destination != null }
      assertEquals(Login, state.destination)
      assertEquals(listOf("", "", ""), listOf(state.current, state.new, state.confirm))
    }
  }

  @Test
  fun aSessionSyncDroppedWhileTheScreenIsOpenGoesToLogin() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      val model = fromSettings(fixture)
      fixture.graph.sessions.invalidateForSync(STORE_A)

      model.change()

      val state = model.state.first { !it.busy && it.destination != null }
      assertEquals(Login, state.destination)
    }
  }

  @Test
  fun aChangeAfterAnOfflineColdStartShowsTheOfflineTextAndKeepsTheSession() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      // What a new process has: the sealed refresh token, and no access token in memory.
      fixture.graph.sessions.leave(STORE_A)
      fixture.server.close()
      val model = fromSettings(fixture)

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertEquals("تعذر إتمام الطلب. احتفظ بالإدخال وحاول مجددًا.", state.error)
      assertNull(state.destination)
      assertEquals("refresh-$STORE_A", fixture.graph.accounts.refreshToken(STORE_A))
    }
  }

  @Test
  fun aChangeWhoseNewSignInFailsAsksForThePasswordJustChosen() = runTest {
    TestGraph.unsigned().use { fixture ->
      val model = afterForcedSignIn(fixture)
      fixture.server.enqueue(MockResponse.Builder().body("""{"ok":true}""").build())
      fixture.server.enqueue(MockResponse.Builder().code(500).body("{}").build())
      model.onNewChange("new-password-long")
      model.onConfirmChange("new-password-long")

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertTrue(state.asksCurrent)
      assertEquals("", state.current)
    }
  }

  @Test
  fun aChangeWhoseNewSignInLosesTheNetworkAsksForThePasswordJustChosen() = runTest {
    TestGraph.unsigned().use { fixture ->
      afterForcedSignIn(fixture)
      val real = fixture.graph.authSource()
      val source =
          object : AuthSource by real {
            override suspend fun changePassword(current: String, new: String) {
              // Sessions has dropped the held password by the time the new sign-in fails.
              fixture.graph.sessions.leave(STORE_A)
              throw IOException("offline")
            }
          }
      val model = PasswordChangeViewModel(source, context)
      model.onNewChange("new-password-long")
      model.onConfirmChange("new-password-long")

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertTrue(state.asksCurrent)
      assertEquals("", state.current)
    }
  }

  private fun fromSettings(fixture: TestGraph) =
      viewModel(fixture).apply {
        onCurrentChange("old-password-long")
        onNewChange("new-password-long")
        onConfirmChange("new-password-long")
      }

  @Test
  fun theStateNeverPrintsAPassword() {
    val state = PasswordChangeState(current = TEMPORARY, new = "new-secret", confirm = "confirm-x")

    for (secret in listOf(TEMPORARY, "new-secret", "confirm-x")) {
      assertFalse(state.toString().contains(secret))
    }
  }

  /** The real path: Login with a temporary password, then the change screen's own ViewModel. */
  private suspend fun afterForcedSignIn(fixture: TestGraph): PasswordChangeViewModel {
    fixture.enqueueSession(STORE_A, forcePasswordChange = true)
    val login = LoginViewModel(fixture.graph.authSource(), SavedStateHandle(), context)
    login.onUsernameChange("store-a")
    login.onPasswordChange(TEMPORARY)
    login.signIn()
    login.state.first { !it.busy && it.destination != null }
    return viewModel(fixture)
  }

  @Test
  fun aNewPhoneEnrollsBeforeTheRouteIsRead() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, forcePasswordChange = true)
      fixture.server.enqueue(
          MockResponse.Builder().body("""{"ok":true,"forcePasswordChange":false}""").build()
      )
      fixture.enqueueSession(STORE_A, forcePasswordChange = false)
      val steps = mutableListOf<String>()
      val real = fixture.graph.authSource()
      val source =
          object : AuthSource by real {
            override suspend fun enrollAfterPasswordChange() {
              steps += "enroll"
            }

            override suspend fun startRoute(): Any {
              steps += "route"
              return Home
            }
          }
      val model = PasswordChangeViewModel(source, context)
      model.onCurrentChange("12345678")
      model.onNewChange("new-password-long")
      model.onConfirmChange("new-password-long")

      model.change()

      assertEquals(Home, model.state.first { it.destination != null }.destination)
      assertEquals(listOf("enroll", "route"), steps)
    }
  }

  @Test
  fun anOfflineChangeKeepsTheUserOnTheScreenWithTheFallbackText() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, forcePasswordChange = true)
      fixture.server.close()
      val model = viewModel(fixture)
      model.onCurrentChange("temporary-password")
      model.onNewChange("new-password-long")
      model.onConfirmChange("new-password-long")

      model.change()

      val state = model.state.first { !it.busy && it.error != null }
      assertEquals("تعذر إتمام الطلب. احتفظ بالإدخال وحاول مجددًا.", state.error)
      assertNull(state.destination)
    }
  }

  private companion object {
    // Longer than a real 6-character code, so the length rule does not answer first.
    const val TEMPORARY = "K7M2QXK7M2QX"
  }
}
