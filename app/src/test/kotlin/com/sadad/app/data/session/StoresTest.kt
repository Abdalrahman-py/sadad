package com.sadad.app.data.session

import android.content.Context
import android.provider.Settings
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.data.db.Events
import com.sadad.app.data.db.LedgerDatabase
import com.sadad.app.data.ledger.OutboxState
import com.sadad.app.data.ledger.contactCommand
import com.sadad.app.feature.notifications.DueReminders
import com.sadad.app.feature.notifications.Reminder
import com.sadad.app.feature.notifications.seedRefusedPayment
import com.sadad.app.feature.trash.TrashHidden
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.STORE_B
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.Home
import com.sadad.app.ui.Login
import com.sadad.ledger.Cents
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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
class StoresTest {

  @Test
  fun switchingAtoBtoAkeepsEachStoreToItself() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      fixture.seed { addContact("سامي", null, null, null, null) }
      val aRow = fixture.graph.current.value!!.outbox.snapshot().single()

      fixture.signIn(STORE_B)
      fixture.activate(STORE_B)
      val b = fixture.graph.current.value!!
      assertTrue(b.personLedger.wholeView().contacts.isEmpty())
      assertTrue(b.outbox.snapshot().isEmpty())

      fixture.graph.sessions.switchTo(STORE_A)

      val a = fixture.graph.current.first { it?.account?.storeUserId == STORE_A }!!
      // No resident view: poll Room's whole projection until the queued person is visible.
      val view =
          withContext(Dispatchers.Default) {
            withTimeout(5_000) {
              var view = a.personLedger.wholeView()
              while (view.contacts.none { c -> c.name == "سامي" }) {
                delay(10)
                view = a.personLedger.wholeView()
              }
              view
            }
          }
      assertTrue(view.contacts.single().pending)
      val rowNow = a.outbox.snapshot().single()
      assertEquals(aRow.operationId, rowNow.operationId)
      assertEquals(OutboxState.QUEUED, rowNow.state)
    }
  }

  @Test
  fun twoStoresUseDifferentDatabaseFilesAndInstallations() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    Settings.Secure.putString(
        context.contentResolver,
        Settings.Secure.ANDROID_ID,
        "device-android-id-1",
    )

    TestGraph.unsigned().use { fixture ->
      fixture.signIn(STORE_A)
      val a = fixture.activate(STORE_A)
      fixture.signIn(STORE_B)
      val b = fixture.activate(STORE_B)

      assertNotEquals(a.account.installationId, b.account.installationId)
      val aFile = fixture.databaseFile(STORE_A)
      val bFile = fixture.databaseFile(STORE_B)
      assertTrue(aFile.exists())
      assertTrue(bFile.exists())
      assertNotEquals(aFile.absolutePath, bFile.absolutePath)
    }
  }

  @Test
  fun aStoredSessionStartsHomeWithItsStoreOpen() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      fixture.graph.closeStore()

      assertEquals(Home, fixture.graph.startRoute())

      assertNotNull(fixture.graph.current.value)
    }
  }

  @Test
  fun startRouteAnswersHomeBeforeTheLedgerRowsAreRead() = runTest {
    val gate = OpenGate()
    TestGraph.signedIn(STORE_A, database = gate::open).use { fixture ->
      fixture.graph.closeStore()
      gate.hold()
      try {
        withContext(Dispatchers.Default) {
          withTimeout(5_000) {
            // The database cannot be read yet, so a start route that waited for the rows hangs
            // here.
            assertEquals(Home, fixture.graph.startRoute())
            val scope = checkNotNull(fixture.graph.current.value)
            // Opening reads no ledger rows: the fill has not started while the gate holds.
            assertFalse(scope.repository.summaryReady.value)

            gate.release()
            scope.repository.summaryReady.first { it }
          }
        }
      } finally {
        gate.release()
      }
    }
  }

  @Test
  fun anInstallationSavedAfterOpeningReachesTheOpenStoresOrigin() = runTest {
    TestGraph.unsigned().use { fixture ->
      val scope = fixture.signIn(STORE_A)
      scope.setEpoch(Events.EPOCH)
      assertNull(scope.origin())

      fixture.graph.accounts.update(STORE_A) {
        it.copy(installation = StoredInstallation("active", generation = 2))
      }

      val origin =
          withContext(Dispatchers.Default) {
            withTimeout(5_000) {
              var origin = scope.origin()
              while (origin == null) {
                delay(10)
                origin = scope.origin()
              }
              origin
            }
          }
      assertEquals(2, origin.generation)
    }
  }

  @Test
  fun switchingToAStoreWithoutATokenGoesToLogin() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      fixture.graph.accounts.clearRefreshToken(STORE_A)
      fixture.signIn(STORE_B)
      fixture.activate(STORE_B)

      fixture.graph.sessions.switchTo(STORE_A)

      assertEquals(Login, fixture.graph.startRoute())
    }
  }

  @Test
  fun removingAStoreRemovesItsPhotoItsHiddenTrashAndItsReminders() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      val context = fixture.context
      val photos = File(context.filesDir, "photos").apply { mkdirs() }
      val storePhoto = File(photos, "$STORE_A-store.png").apply { writeBytes(byteArrayOf(1)) }
      val accountPhoto = File(photos, "$STORE_A-account.png").apply { writeBytes(byteArrayOf(1)) }
      TrashHidden.get(context, STORE_A).hide("contact-1")
      DueReminders.get(context)
          .record(
              Reminder(
                  STORE_A,
                  "debt-1",
                  "contact-1",
                  "سامي",
                  "متجري",
                  Cents(1000),
                  "2026-11-01",
                  "today",
                  0L,
              )
          )
      assertEquals(1, DueReminders.get(context).inbox(STORE_A).first().size)

      assertTrue(fixture.graph.removeStore(STORE_A))

      assertFalse("the store photo must go with the store", storePhoto.exists())
      assertFalse(accountPhoto.exists())
      assertFalse(File(context.filesDir, "trash-$STORE_A.preferences_pb").exists())
      assertTrue(TrashHidden.get(context, STORE_A).ids.first().isEmpty())
      assertTrue(
          "the store's reminders must go with the store",
          DueReminders.get(context).inbox(STORE_A).first().isEmpty(),
      )
    }
  }

  @Test
  fun aRemovedStoreAndAClosedStoreLeaveNoExportsBehind() = runTest {
    fun exportsDir(context: Context): File =
        File(context.cacheDir, "exports").apply {
          mkdirs()
          File(this, "statement-old.pdf").writeBytes(byteArrayOf(1))
        }

    TestGraph.signedIn(STORE_A).use { fixture ->
      val dir = exportsDir(fixture.context)
      assertTrue(fixture.graph.removeStore(STORE_A))
      assertTrue("the store's exports must go with the store", dir.listFiles()!!.isEmpty())
    }

    TestGraph.signedIn(STORE_A).use { fixture ->
      val dir = exportsDir(fixture.context)
      fixture.graph.closeStore()
      assertTrue("closing the open store must clear its exports", dir.listFiles()!!.isEmpty())
    }
  }

  @Test
  fun removingAStoreWithQueuedRowsNeedsTwoConfirmations() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      fixture.seed { addContact("سامي", null, null, null, null) }
      val file = fixture.databaseFile(STORE_A)

      assertFalse(fixture.graph.removeStore(STORE_A))
      assertNotNull(fixture.graph.accounts.account(STORE_A))
      assertTrue(file.exists())

      assertTrue(fixture.graph.removeStore(STORE_A, confirmedTwice = true))

      assertNull(fixture.graph.accounts.account(STORE_A))
      assertFalse(file.exists())
    }
  }

  @Test
  fun removingAStoreWithOnlyARefusedPaymentNeedsTwoConfirmations() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      fixture.seedRefusedPayment()

      assertFalse(fixture.graph.removeStore(STORE_A))
      assertNotNull(fixture.graph.accounts.account(STORE_A))
      // Sign-out deletes nothing, so its warning still counts only what waits to be sent.
      assertEquals(0, fixture.graph.unsentCount(STORE_A))

      assertTrue(fixture.graph.removeStore(STORE_A, confirmedTwice = true))
      assertNull(fixture.graph.accounts.account(STORE_A))
    }
  }

  @Test
  fun removingAStoreWithOnlyAnEntryInItsUndoWindowNeedsTwoConfirmations() = runTest {
    TestGraph.signedIn(STORE_A).use { fixture ->
      checkNotNull(fixture.graph.current.value).outbox.hold(listOf(contactCommand()))

      assertFalse(fixture.graph.removeStore(STORE_A))
      assertNotNull(fixture.graph.accounts.account(STORE_A))

      assertTrue(fixture.graph.removeStore(STORE_A, confirmedTwice = true))
      assertNull(fixture.graph.accounts.account(STORE_A))
    }
  }
}

/** A database whose first read waits until [release], so a test can stop the rows from loading. */
private class OpenGate {
  @Volatile private var latch = CountDownLatch(0)

  fun hold() {
    latch = CountDownLatch(1)
  }

  fun release() = latch.countDown()

  fun open(context: Context, storeUserId: String): LedgerDatabase =
      Room.databaseBuilder(context, LedgerDatabase::class.java, "ledger-$storeUserId.db")
          .addCallback(
              object : RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                  check(latch.await(10, TimeUnit.SECONDS)) { "the test never released the gate" }
                }
              }
          )
          .build()
}
