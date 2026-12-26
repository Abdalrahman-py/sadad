package com.sadad.app.data.session

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.data.crypto.InstallationSigner
import com.sadad.app.data.crypto.SoftwareSigner
import com.sadad.app.data.crypto.ecP256KeyPair
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.STORE_B
import com.sadad.app.testing.TestGraph
import com.sadad.app.testing.testAccount
import com.sadad.app.ui.AwaitingApproval
import com.sadad.app.ui.Login
import com.sadad.app.ui.PasswordChange
import java.io.IOException
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SessionsTest {

  @Test
  fun anAccessTokenThirtySecondsFromExpiryRefreshesOnceBeforeUse() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, expiresInSeconds = 30, refreshToken = "refresh-a")
      fixture.enqueueSession(STORE_A, expiresInSeconds = 3_600, refreshToken = "refresh-b")

      val first = fixture.graph.sessions.accessToken()
      val second = fixture.graph.sessions.accessToken()

      assertNotNull(first)
      assertEquals(first, second)
      assertEquals(2, fixture.server.requestCount)
      assertEquals("refresh-b", fixture.graph.accounts.refreshToken(STORE_A))
    }
  }

  @Test
  fun aReinstallTakesAFreshInstallationId() = runTest {
    // No device value survives an uninstall as proof: every signed-in key is a new installation.
    hardwareId("device-android-id-1")

    val first = TestGraph.unsigned()
    val firstId =
        try {
          first.signIn(STORE_A)
          checkNotNull(first.graph.accounts.account(STORE_A)).installationId
        } finally {
          first.close()
        }

    val second = TestGraph.unsigned()
    val secondId =
        try {
          second.signIn(STORE_A)
          checkNotNull(second.graph.accounts.account(STORE_A)).installationId
        } finally {
          second.close()
        }

    assertNotEquals(
        "a reinstalled phone must present a new installation for approval",
        firstId,
        secondId,
    )
  }

  @Test
  fun removingAStoreThenSigningInAgainTakesAFreshInstallationId() = runTest {
    hardwareId("device-android-id-1")

    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A)
      val firstId = checkNotNull(fixture.graph.accounts.account(STORE_A)).installationId
      assertTrue(fixture.graph.removeStore(STORE_A))

      fixture.signIn(STORE_A)
      val secondId = checkNotNull(fixture.graph.accounts.account(STORE_A)).installationId

      assertNotEquals(firstId, secondId)
    }
  }

  @Test
  fun aRefusedRefreshClearsTheTokenAndGoesToLogin() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, expiresInSeconds = 30)
      fixture.server.enqueue(
          MockResponse.Builder().code(400).body("""{"code":"invalid_grant"}""").build()
      )

      assertNull(fixture.graph.sessions.accessToken())
      assertNull(fixture.graph.accounts.refreshToken(STORE_A))
      assertNotNull(fixture.graph.accounts.account(STORE_A))
      assertEquals(Login, fixture.graph.startRoute())
    }
  }

  @Test
  fun anOfflineRefreshKeepsTheToken() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.enqueueSession(STORE_A, expiresInSeconds = 30)
      val session = fixture.graph.sessions.signIn("store-a", "password")
      fixture.server.close()

      assertEquals(session.accessToken, fixture.graph.sessions.accessToken())
      assertNotNull(fixture.graph.accounts.refreshToken(STORE_A))
    }
  }

  @Test
  fun aForcedPasswordChangeComesBeforeApproval() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A, forcePasswordChange = true)
      assertEquals(PasswordChange, fixture.graph.startRoute())

      fixture.server.enqueue(MockResponse.Builder().body("""{"ok":true}""").build())
      fixture.enqueueSession(STORE_A, forcePasswordChange = false, refreshToken = "clean")
      fixture.graph.sessions.changePassword("old-password", "new-password-long")

      assertEquals(AwaitingApproval, fixture.graph.startRoute())
    }
  }

  @Test
  fun signingOutKeepsTheAccountAndItsDatabaseButNotTheToken() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      fixture.seed { addContact("سامي", null, null, null, null) }
      fixture.server.enqueue(MockResponse.Builder().code(204).build())

      fixture.graph.sessions.signOut()

      assertNotNull(fixture.graph.accounts.account(STORE_A))
      assertTrue(fixture.databaseFile(STORE_A).exists())
      assertEquals(1, fixture.graph.sessions.unsentCount())
      assertNull(fixture.graph.accounts.refreshToken(STORE_A))
      assertEquals(Login, fixture.graph.startRoute())
    }
  }

  @Test
  fun signInReturnsOnTheTokenWithoutOpeningTheStore() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.enqueueSession(STORE_A)
      val host = RecordingHost()

      sessions(fixture, host).signIn("store-a", "password-store-a")

      assertEquals(0, host.opens)
      assertEquals("refresh-$STORE_A", fixture.graph.accounts.refreshToken(STORE_A))
      assertEquals(STORE_A, fixture.graph.accounts.file().activeStoreUserId)
    }
  }

  @Test
  fun aFailedStepLeavesNoStoreSessionBehind() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.enqueueSession(STORE_A)
      val sessions = sessions(fixture, RecordingHost(closeFails = true))

      val failure = runCatching { sessions.signIn("store-a", "password-store-a") }.exceptionOrNull()

      assertTrue(failure is IOException)

      assertNull(fixture.graph.accounts.refreshToken(STORE_A))
      assertNull(sessions.inMemorySession(STORE_A))
    }
  }

  @Test
  fun theTemporaryPasswordStaysInMemoryThroughARefreshThatStillForcesTheChange() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.holdTemporary(expiresInSeconds = 30)
      fixture.enqueueSession(STORE_A, forcePasswordChange = true, refreshToken = "refresh-b")

      fixture.graph.sessions.accessToken()

      assertEquals("refresh-b", fixture.graph.accounts.refreshToken(STORE_A))
      assertEquals(TEMPORARY, fixture.graph.sessions.temporaryPassword)
      val stored = String(fixture.accountsFile.readBytes(), Charsets.ISO_8859_1)
      assertFalse(stored.contains(TEMPORARY))
    }
  }

  @Test
  fun aSessionThatForcesNoChangeHoldsNoPassword() = runTest {
    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A)

      fixture.graph.sessions.holdTemporaryPassword(TEMPORARY)

      assertNull(fixture.graph.sessions.temporaryPassword)
    }
  }

  @Test
  fun aSuccessfulChangeForgetsTheTemporaryPassword() = forgets { fixture ->
    fixture.server.enqueue(MockResponse.Builder().body("""{"ok":true}""").build())
    fixture.enqueueSession(STORE_A)
    fixture.graph.sessions.changePassword(TEMPORARY, "new-password-long")
  }

  @Test
  fun aChangeWhoseNewSignInFailsStillForgetsTheTemporaryPassword() = forgets { fixture ->
    fixture.server.enqueue(MockResponse.Builder().body("""{"ok":true}""").build())
    fixture.server.enqueue(MockResponse.Builder().code(500).body("{}").build())
    val change = runCatching {
      fixture.graph.sessions.changePassword(TEMPORARY, "new-password-long")
    }
    assertTrue(change.isFailure)
  }

  @Test
  fun aRefusedTemporaryPasswordIsForgotten() = forgets { fixture ->
    fixture.server.enqueue(
        MockResponse.Builder().code(403).body("""{"code":"current_password_incorrect"}""").build()
    )
    val change = runCatching {
      fixture.graph.sessions.changePassword(TEMPORARY, "new-password-long")
    }
    assertTrue(change.isFailure)
  }

  @Test
  fun signingOutForgetsTheTemporaryPassword() = forgets { fixture ->
    fixture.server.enqueue(MockResponse.Builder().code(204).build())
    fixture.graph.sessions.signOut()
  }

  @Test
  fun signingOutOfflineForgetsTheTemporaryPassword() = forgets { fixture ->
    fixture.server.close()
    fixture.graph.sessions.signOut()
  }

  @Test
  fun anotherAccountsSignInForgetsTheTemporaryPassword() = forgets { fixture ->
    fixture.signIn(STORE_B, forcePasswordChange = true)
  }

  @Test
  fun switchingStoresForgetsTheTemporaryPassword() = forgets { fixture ->
    fixture.graph.accounts.add(testAccount(STORE_B))
    fixture.graph.switchStore(STORE_B)
  }

  @Test
  fun removingTheStoreForgetsTheTemporaryPassword() = forgets { fixture ->
    assertTrue(fixture.graph.removeStore(STORE_A))
  }

  @Test
  fun aSessionSyncDropsForgetsTheTemporaryPassword() = forgets { fixture ->
    fixture.graph.sessions.invalidateForSync(STORE_A)
  }

  @Test
  fun aRefusedRefreshForgetsTheTemporaryPassword() =
      forgets(expiresInSeconds = 30) { fixture ->
        fixture.server.enqueue(
            MockResponse.Builder().code(400).body("""{"code":"invalid_grant"}""").build()
        )
        assertNull(fixture.graph.sessions.accessToken())
      }

  @Test
  fun aSyncRefreshThatNoLongerForcesTheChangeForgetsTheTemporaryPassword() = forgets { fixture ->
    // The change was made on another phone: the held password is no longer the current one.
    fixture.enqueueSession(STORE_A)
    fixture.graph.sessions.syncSession(STORE_A, forceRefresh = true)
  }

  private fun forgets(expiresInSeconds: Long = 3_600, block: suspend (TestGraph) -> Unit) =
      runTest {
        TestGraph.unsigned().use { fixture ->
          fixture.holdTemporary(expiresInSeconds)

          block(fixture)

          assertNull(fixture.graph.sessions.temporaryPassword)
        }
      }

  private suspend fun TestGraph.holdTemporary(expiresInSeconds: Long) {
    signIn(STORE_A, expiresInSeconds = expiresInSeconds, forcePasswordChange = true)
    graph.sessions.holdTemporaryPassword(TEMPORARY)
    assertEquals(TEMPORARY, graph.sessions.temporaryPassword)
  }

  /** The old seed source, set so a test catches any code that starts reading it again. */
  private fun hardwareId(value: String) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    Settings.Secure.putString(context.contentResolver, Settings.Secure.ANDROID_ID, value)
  }

  private fun sessions(fixture: TestGraph, host: SessionHost) =
      Sessions(
          fixture.graph.accounts,
          fixture.graph.authApi,
          SoftwareKeys(),
          host,
          deviceLabel = "Test Device",
      )

  private class RecordingHost(private val closeFails: Boolean = false) : SessionHost {
    var opens = 0

    override suspend fun open(account: Account) {
      opens++
    }

    override suspend fun close() {
      if (closeFails) throw IOException("close failed")
    }

    override suspend fun unsentCount(storeUserId: String) = 0
  }

  private class SoftwareKeys : Installations {
    override fun create(keyAlias: String, installationId: String): InstallationSigner =
        SoftwareSigner(installationId, ecP256KeyPair())

    override fun load(keyAlias: String, installationId: String): InstallationSigner? = null

    override fun delete(keyAlias: String) = Unit
  }

  private companion object {
    const val TEMPORARY = "K7M2QX"
  }
}
