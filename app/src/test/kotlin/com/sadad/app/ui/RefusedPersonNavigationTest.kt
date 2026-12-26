package com.sadad.app.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sadad.app.data.ledger.FirstDebt
import com.sadad.app.feature.notifications.refuseQueued
import com.sadad.app.screenshots.ShotApplication
import com.sadad.app.testing.TestGraph
import com.sadad.ledger.Cents
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** From «الإشعارات» to the repair screen of a person the server refused, in the real app. */
@RunWith(RobolectricTestRunner::class)
@Config(application = ShotApplication::class)
class RefusedPersonNavigationTest {
  @get:Rule val compose = createComposeRule()
  private var fixture: TestGraph? = null

  @After
  fun tearDown() {
    fixture?.close()
    ShotApplication.supplied = null
  }

  @Test
  fun aRefusedPersonsRefusedDebtOpensTheirRepairScreen() {
    val graph = runBlocking {
      withTimeout(10_000) {
        TestGraph.signedIn().also {
          fixture = it
          it.seed { addContact("منى", null, null, null, FirstDebt(Cents(4_000))).getOrThrow() }
          it.refuseQueued("contact_limit_reached")
        }
      }
    }
    ShotApplication.supplied = graph.graph
    compose.setContent { SadadApp(startDestination = Notifications, dark = false) }
    waitFor("منى")

    compose.onNodeWithText("منى").performClick()

    waitFor("إضافة محفوظة — لم تكتمل")
  }

  private fun waitFor(text: String) =
      compose.waitUntil(10_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
      }
}
