package com.sadad.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.R
import com.sadad.app.SadadApplication
import com.sadad.app.feature.contacts.ContactsTag
import com.sadad.app.feature.people.PeopleTags
import com.sadad.app.screenshots.ShotApplication
import com.sadad.app.testing.TestGraph
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The shell by width: rail or bar, People's list beside the person, and a readable column. */
@RunWith(RobolectricTestRunner::class)
@Config(application = ShotApplication::class, qualifiers = "w1000dp-h800dp")
class AdaptiveTest {
  @get:Rule val compose = createComposeRule()
  private var fixture: TestGraph? = null
  private var width by mutableStateOf(1000.dp)

  @After
  fun tearDown() {
    fixture?.close()
    ShotApplication.supplied = null
  }

  private val tabs =
      listOf(
          ScreenTag.NAV_HOME,
          ScreenTag.NAV_PEOPLE,
          ScreenTag.NAV_ACTIVITY,
          ScreenTag.NAV_STORE,
      )

  @Test
  @Config(qualifiers = "w411dp-h891dp")
  fun `a phone keeps the bottom bar`() {
    app(Home, 411.dp)
    compose.onNodeWithTag(ScreenTag.NAV_BAR).assertExists()
    compose.onNodeWithTag(ScreenTag.NAV_RAIL).assertDoesNotExist()
  }

  @Test
  @Config(qualifiers = "w700dp-h900dp")
  fun `a medium window has the rail instead of the bar`() {
    app(Home, 700.dp)
    assertRail()
  }

  @Test
  fun `an expanded window has the rail, the record button above the same tabs`() {
    app(Home)
    assertRail()
  }

  private fun assertRail() {
    compose.onNodeWithTag(ScreenTag.NAV_RAIL).assertExists()
    compose.onNodeWithTag(ScreenTag.NAV_BAR).assertDoesNotExist()
    val tops = (listOf(ScreenTag.NAV_RECORD) + tabs).map { bounds(it).top }
    assertEquals(tops.sortedBy { it.value }, tops)
  }

  @Test
  fun `the rail speaks the bar's labels`() {
    app(Home)
    val rail = tabs.map(::spoken)
    resize(411.dp)
    assertEquals(rail, tabs.map(::spoken))
  }

  @Test
  @Config(qualifiers = "w640dp-h360dp")
  fun `a short landscape window still reaches the last tab`() {
    app(Home, 640.dp)
    compose.onNodeWithTag(ScreenTag.NAV_STORE).performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `a chosen person opens beside the list and back closes them first`() {
    val ids = seed(2)
    app(Home)
    tap(ScreenTag.NAV_PEOPLE)
    compose.onNodeWithTag(ScreenTag.NO_PERSON).assertIsDisplayed()

    tap(PeopleTags.row(ids[0]))
    tap(PeopleTags.row(ids[1]))
    compose.onNodeWithTag(PeopleTags.LIST).assertIsDisplayed()
    compose.onNodeWithTag(ContactsTag.TITLE).assertIsDisplayed()

    back()
    compose.onNodeWithTag(ScreenTag.NO_PERSON).assertIsDisplayed()
    compose.onNodeWithTag(PeopleTags.LIST).assertIsDisplayed()
    compose.onNodeWithTag(ContactsTag.TITLE).assertDoesNotExist()
  }

  @Test
  fun `the chosen person stays on top when narrowed and beside the list when widened`() {
    val ids = seed(1)
    app(Home)
    tap(ScreenTag.NAV_PEOPLE)
    tap(PeopleTags.row(ids[0]))

    resize(411.dp)
    compose.onNodeWithTag(ContactsTag.TITLE).assertIsDisplayed()
    compose.onNodeWithTag(PeopleTags.LIST).assertDoesNotExist()

    resize(1000.dp)
    compose.onNodeWithTag(ContactsTag.TITLE).assertIsDisplayed()
    compose.onNodeWithTag(PeopleTags.LIST).assertIsDisplayed()
  }

  @Test
  fun `the list keeps its place across a resize`() {
    val ids = seed(30)
    app(Home)
    tap(ScreenTag.NAV_PEOPLE)
    // Equal balances, so the order is the list's own; scroll to whoever is off screen.
    val far = ids.last { !exists(PeopleTags.row(it)) }
    compose.onNodeWithTag(PeopleTags.LIST).performScrollToNode(hasTestTag(PeopleTags.row(far)))
    settle()

    resize(411.dp)
    compose.onNodeWithTag(PeopleTags.row(far)).assertIsDisplayed()
    resize(1000.dp)
    compose.onNodeWithTag(PeopleTags.row(far)).assertIsDisplayed()
  }

  @Test
  fun `a person opened from outside People has no list beside them`() {
    val ids = seed(1)
    app(ContactDetail(ids[0]))
    compose.onNodeWithTag(ContactsTag.TITLE).assertIsDisplayed()
    compose.onNodeWithTag(PeopleTags.LIST).assertDoesNotExist()
  }

  @Test
  fun `the contact form keeps to a readable width`() {
    seed(0)
    app(ContactForm())
    val fields = compose.onAllNodes(hasSetTextAction())
    val widths = fields.fetchSemanticsNodes().indices.map { fields[it].getBoundsInRoot().width }
    assertTrue(widths.toString(), widths.isNotEmpty() && widths.all { it <= 640.dp })
  }

  private fun seed(people: Int): List<String> = runBlocking {
    val graph = TestGraph.signedIn().also { fixture = it }
    val scope = checkNotNull(graph.graph.current.value)
    val ids =
        (1..people).map {
          scope.repository.addContact("شخص $it", null, null, null, null).getOrThrow()
        }
    graph.settleAll()
    ids
  }

  private fun app(start: Any, at: Dp = 1000.dp) {
    if (fixture == null) seed(0)
    width = at
    ShotApplication.supplied = checkNotNull(fixture).graph
    compose.setContent {
      Box(Modifier.width(width)) { SadadApp(startDestination = start, dark = false) }
    }
    settle()
  }

  private fun resize(to: Dp) {
    width = to
    settle()
  }

  private fun tap(tag: String) {
    compose.onNodeWithTag(tag).performClick()
    settle()
  }

  private fun back() {
    val label =
        ApplicationProvider.getApplicationContext<SadadApplication>()
            .getString(R.string.common_back)
    compose.onNodeWithContentDescription(label).performClick()
    settle()
  }

  private fun exists(tag: String) =
      compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

  private fun bounds(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot()

  private fun spoken(tag: String) =
      compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.ContentDescription]

  /** Screens load from Room off main; a few idle rounds let them land. */
  private fun settle() {
    repeat(8) {
      compose.waitForIdle()
      Thread.sleep(100)
    }
  }
}
