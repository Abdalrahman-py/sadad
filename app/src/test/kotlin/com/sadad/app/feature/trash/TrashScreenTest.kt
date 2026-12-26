package com.sadad.app.feature.trash

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.notifications.DueReminders
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.WithAppSnackbar
import com.sadad.app.ui.theme.SadadTheme
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** «استعادة» and «حذف» stay apart on a narrow phone at the largest font. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class, qualifiers = "w320dp-h800dp-xxhdpi")
class TrashScreenTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()
  @get:Rule val temporary = TemporaryFolder()
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @After fun close() = scope.cancel()

  @Test fun apart() = check(1f)

  @Test fun apartAtLargestFont() = check(2f)

  private fun check(fontScale: Float) {
    runBlocking { TestGraph.signedIn() }
        .use { fixture ->
          val store = checkNotNull(fixture.graph.current.value)
          runBlocking {
            val id = store.repository.addContact("سامي", null, null, null, null).getOrThrow()
            fixture.settleAll()
            store.repository.archiveContact(id, "حذف الزبون من التطبيق").getOrThrow()
            fixture.settleAll()
          }
          val model =
              TrashViewModel(
                      store.repository,
                      store.personLedger.archivedContacts(),
                      store.outbox,
                      DueReminders(File(temporary.root, "reminders.preferences_pb"), scope),
                      TrashHidden(File(temporary.root, "trash.preferences_pb"), scope),
                      STORE_A,
                      context,
                  )
                  .also { fixture.closeWithStore(it.viewModelScope) }
          runBlocking { withTimeout(10_000) { model.state.first { it.items.isNotEmpty() } } }
          compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(
                LocalDensity provides Density(density, fontScale),
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
              SadadTheme { WithAppSnackbar { TrashScreen(model) } }
            }
          }

          val restore = compose.onNodeWithText("استعادة").fetchSemanticsNode().touchBoundsInRoot
          val delete = compose.onNodeWithText("حذف نهائي").fetchSemanticsNode().touchBoundsInRoot
          val across = max(restore.left - delete.right, delete.left - restore.right)
          val down = max(restore.top - delete.bottom, delete.top - restore.bottom)
          val gap = with(compose.density) { 8.dp.toPx() }
          assertTrue("$restore and $delete are too close", max(across, down) >= gap)
          // A near miss, between the two, deletes nothing.
          val between =
              androidx.compose.ui.geometry.Offset(
                  (restore.center.x + delete.center.x) / 2,
                  (restore.center.y + delete.center.y) / 2,
              )
          compose.onRoot().performTouchInput {
            down(between)
            up()
          }
          compose.waitForIdle()
          assertNull(model.state.value.confirm)
        }
  }
}
