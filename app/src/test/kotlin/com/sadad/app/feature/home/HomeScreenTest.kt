package com.sadad.app.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.sadad.app.export.MovementKind
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.history.HistoryMovement
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
import com.sadad.ledger.Direction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What a shop does from Home: read what is unpaid and today's figures, open a Movement's person,
 * open the whole day in place and close it again, and on a quiet day go to yesterday. A new store
 * starts its first entry instead.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class HomeScreenTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()

  private var openedContact: String? = null
  private var recorded = 0
  private var openedYesterday = 0
  private val openedToday = mutableListOf<MovementKind>()
  private var refreshed = 0

  private val monday = LocalDate.of(2026, 12, 14)

  private val state =
      HomeUiState(
          today = monday,
          debts = Cents(240_625),
          collected = Cents(78_000),
          owedToStore = Cents(1_043_050),
          storeOwes = Cents(12_000),
          movements = (1..7).map { movement(it) },
      )

  @Test
  fun theHeroSaysWhatPeopleOweAndWhatTheStoreOwes() {
    show(state)

    compose.onNodeWithTag(HomeTags.OWED).assertTextEquals("لك عند الناس", "₪ 10,430.5")
    compose.onNodeWithTag(HomeTags.OWES).assertTextEquals("عليك للناس", "₪ 120")
    compose.onNodeWithTag(HomeTags.DATE).assertTextEquals("الاثنين 14 ديسمبر")
  }

  @Test
  fun onlyWhatPeopleOweIsInTheGreenCard() {
    show(state)

    compose
        .onNode(hasTestTag(HomeTags.OWED) and hasAnyAncestor(hasTestTag(HomeTags.HERO)), true)
        .assertExists()
    compose
        .onNode(hasTestTag(HomeTags.OWES) and hasAnyAncestor(hasTestTag(HomeTags.HERO)), true)
        .assertDoesNotExist()
    compose.onNodeWithTag(HomeTags.OWES).assertIsDisplayed()
  }

  @Test
  fun theTwoDayRowsAreAWordAndTodaysAmount() {
    show(state)

    compose.onNodeWithTag(HomeTags.DEBTS).assertTextEquals("ديون", "₪ 2,406.25")
    compose.onNodeWithTag(HomeTags.COLLECTED).assertTextEquals("دفعات", "₪ 780")
  }

  @Test
  fun eachDayRowOpensTodaysMovementsOfItsType() {
    show(state)

    compose.onNodeWithTag(HomeTags.DEBTS).assertHasClickAction().performClick()
    compose.onNodeWithTag(HomeTags.COLLECTED).assertHasClickAction().performClick()

    assertEquals(listOf(MovementKind.DEBT, MovementKind.PAYMENT), openedToday)
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xhdpi")
  // Real font metrics: the legacy shadow does not measure glyph widths.
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun longAmountsStayWholeOnOneLine() = longAmountsFit(fontScale = 1f)

  @Test
  @Config(qualifiers = "w320dp-h640dp-xhdpi")
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun longAmountsStayWholeOnANarrowPhoneAtTheLargestFont() = longAmountsFit(fontScale = 2f)

  private fun longAmountsFit(fontScale: Float) {
    val long = Cents(123_456_725)
    compose.setContent {
      val density = LocalDensity.current
      CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
        Rtl {
          HomeContent(
              state.copy(debts = long, collected = long, owedToStore = long, storeOwes = long)
          )
        }
      }
    }

    for (tag in listOf(HomeTags.OWED, HomeTags.OWES, HomeTags.DEBTS, HomeTags.COLLECTED)) {
      val layouts = mutableListOf<TextLayoutResult>()
      compose
          .onNode(
              hasAnyAncestor(hasTestTag(tag)) and hasText("₪ 1,234,567.25"),
              useUnmergedTree = true,
          )
          .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
      val layout = layouts.single()
      assertEquals("$tag: ₪ beside the number", 1, layout.lineCount)
      // The glyphs, not the paragraph box: with softWrap off the box is the whole allowed width.
      val drawn = layout.getLineRight(0) - layout.getLineLeft(0)
      assertTrue(
          "$tag: nothing cut off, glyphs $drawn px in ${layout.size.width} px",
          drawn <= layout.size.width + 0.5f,
      )
    }
  }

  @Test
  fun fiveRowsThenShowAllOpensTheWholeDayInPlaceAndClosesIt() {
    compose.setContent {
      var current by remember { mutableStateOf(state) }
      Rtl {
        HomeContent(
            state = current,
            onOpenContact = { openedContact = it },
            onToggleExpanded = { current = current.copy(expanded = !current.expanded) },
        )
      }
    }

    assertEquals(5, rowCount())
    compose.onNodeWithTag(HomeTags.SHOW_ALL).assertTextEquals("عرض الكل (7)")

    compose.onNodeWithTag(HomeTags.SHOW_ALL).performScrollTo().performClick()
    compose.onNodeWithTag(HomeTags.movement("m7")).performScrollTo().assertIsDisplayed()
    assertEquals(7, rowCount())
    assertEquals("the list opened on Home, nothing was opened", null, openedContact)

    compose.onNodeWithTag(HomeTags.SHOW_ALL).performScrollTo().performClick()
    assertEquals(5, rowCount())
  }

  @Test
  fun fiveOrFewerHaveNoShowAll() {
    show(state.copy(movements = state.movements.take(5)))

    compose.onNodeWithText("آخر حركات اليوم").performScrollTo().assertIsDisplayed()
    assertTrue(absent(HomeTags.SHOW_ALL))
  }

  @Test
  fun aMovementOpensItsPerson() {
    show(state)

    compose.onNodeWithTag(HomeTags.movement("m2")).performScrollTo().performClick()

    assertEquals("c2", openedContact)
  }

  @Test
  fun aQuietDaySaysSoAndOffersYesterday() {
    show(state.copy(debts = Cents.ZERO, collected = Cents.ZERO, movements = emptyList()))

    compose.onNodeWithTag(HomeTags.DEBTS).assertTextEquals("ديون", "₪ 0")
    compose.onNodeWithText("لا حركات اليوم").performScrollTo().assertIsDisplayed()
    assertTrue("no title over nothing", absentText("آخر حركات اليوم"))
    compose
        .onNodeWithTag(HomeTags.YESTERDAY)
        .performScrollTo()
        .assertTextEquals("عرض الأمس")
        .performClick()

    assertEquals(1, openedYesterday)
  }

  @Test
  fun theEmptyStoreOffersTheFirstEntryInTheMiddleOfTheScreen() {
    show(HomeUiState(today = monday, empty = true))

    compose.onNodeWithText("دفترك جاهز").assertIsDisplayed()
    val screen = compose.onNodeWithTag(HomeTags.SCREEN).fetchSemanticsNode().boundsInRoot
    val block = compose.onNodeWithTag(HomeTags.EMPTY).fetchSemanticsNode().boundsInRoot
    assertTrue(
        "the block sits in the middle, not at the top: $block in $screen",
        abs(block.center.y - screen.center.y) < screen.height * 0.05f,
    )
    compose.onNodeWithTag(HomeTags.EMPTY_CTA).assertTextEquals("سجّل أول دين").performClick()

    assertEquals(1, recorded)
    assertTrue("the hero is not drawn for a new store", absent(HomeTags.HERO))
  }

  @Test
  fun beforeTheLedgerIsReadHomeShowsLoadingNotZeros() {
    show(HomeUiState(today = monday, empty = true, loaded = false))

    compose.onNodeWithContentDescription("جارٍ تحميل الحسابات").assertIsDisplayed()
    assertTrue("no amount yet", absent(HomeTags.HERO))
    assertTrue("no empty-store card yet", absent(HomeTags.EMPTY_CTA))
  }

  @Test
  fun theOfflineBannerCountsWhatWaits() {
    show(
        state.copy(
            offline = HomeOffline(queued = 3, leaseEndsAt = Instant.parse("2026-10-25T17:00:00Z"))
        )
    )

    compose.onNodeWithTag(HomeTags.OFFLINE).assertIsDisplayed()
    compose.onNodeWithText("لا يوجد اتصال · 3 إدخالات بانتظار الإرسال").assertIsDisplayed()
  }

  @Test
  fun aSwipeDownOnHomeStartsARefresh() {
    show(state)

    compose.onNodeWithTag(HomeTags.HERO).performTouchInput {
      down(center)
      moveBy(Offset(0f, 300f))
      up()
    }

    assertEquals(1, refreshed)
  }

  private fun movement(n: Int) =
      HistoryMovement(
          id = "m$n",
          contactId = "c$n",
          name = "زبون $n",
          kind = if (n % 2 == 0) MovementKind.PAYMENT else MovementKind.DEBT,
          direction = Direction.RECEIVABLE,
          amount = Cents(1_000L * n),
          createdAt = monday.atTime(18 - n, 0).atZone(ZoneId.systemDefault()).toInstant(),
          pending = false,
      )

  private fun rowCount(): Int =
      compose
          .onAllNodes(
              SemanticsMatcher("a Movement row") { node ->
                node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("home:movement-") ==
                    true
              }
          )
          .fetchSemanticsNodes()
          .size

  private fun show(state: HomeUiState) {
    compose.setContent {
      Rtl {
        HomeContent(
            state = state,
            onOpenContact = { openedContact = it },
            onRecord = { recorded++ },
            onOpenYesterday = { openedYesterday++ },
            onOpenToday = { openedToday += it },
            onRefresh = { refreshed++ },
        )
      }
    }
  }

  @Composable
  private fun Rtl(content: @Composable () -> Unit) {
    SadadTheme {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }
  }

  private fun absent(tag: String): Boolean =
      compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty()

  private fun absentText(text: String): Boolean =
      compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty()
}
