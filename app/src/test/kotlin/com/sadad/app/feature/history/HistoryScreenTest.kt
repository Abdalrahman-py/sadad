package com.sadad.app.feature.history

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.export.MovementKind
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.testing.TestGraph
import com.sadad.app.testing.seedContactPayment
import com.sadad.app.testing.seedDebt
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.WithAppSnackbar
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
import com.sadad.ledger.Direction
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class HistoryScreenTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()

  @Test
  fun anEmptyStatementShowsOneLineAndNoAction() {
    show(seed = false) {
      compose.onNodeWithText("السجل فارغ").assertIsDisplayed()
      compose.onNodeWithText("ستظهر الديون والدفعات هنا بعد تسجيلها.").assertDoesNotExist()
    }
  }

  @Test
  fun theStatementHasASearchFieldAndAFilterSheetForPeriodAndSort() {
    show(seed = true) { history ->
      // The title is the shared bar's, so the screen draws no second header.
      compose.onNodeWithText("آخر الحركات").assertDoesNotExist()
      compose.onNodeWithText("عمليات الدفتر").assertDoesNotExist()
      compose.onNodeWithTag(HistoryTags.SEARCH).assertIsDisplayed()
      compose.onNodeWithTag(HistoryTags.FILTER).assertIsDisplayed().performClick()
      compose.onNodeWithTag(HistoryTags.PERIOD_DAY).assertIsDisplayed()
      compose.onNodeWithTag(HistoryTags.PERIOD_WEEK).assertIsDisplayed()
      compose.onNodeWithTag(HistoryTags.PERIOD_YEAR).assertDoesNotExist()
      compose.onNodeWithTag(HistoryTags.PERIOD_MONTH).performClick()
      compose.waitUntil(10000) { history.state.value.period is Period.Month }
      assertChip("هذا الشهر")
      compose.onNodeWithTag(HistoryTags.FILTER).performClick()
      compose.onNodeWithTag(HistoryTags.PERIOD_MONTH).assertIsSelected()
      compose.onNodeWithTag(HistoryTags.SORT_OLDEST).performClick()
      compose.waitUntil(10000) { !history.state.value.newestFirst }
      compose.onNodeWithTag(HistoryTags.FILTER).performClick()
      compose.onNodeWithTag(HistoryTags.SORT_OLDEST).assertIsSelected()
    }
  }

  @Test
  fun theChipShowsOnlyForAnotherPeriodAndClearsBackToToday() {
    val today = LocalDate.now()
    val state = mutableStateOf(HistoryUiState(period = Period.Day(today), loaded = true))
    var cleared: PeriodPreset? = null
    showContent(state = { state.value }, onPreset = { cleared = it })
    compose.onNodeWithTag(HistoryTags.PERIOD).assertDoesNotExist()
    compose.onNodeWithTag(HistoryTags.FILTER).assertIsDisplayed()

    // A day that is not today, as «عرض الأمس» opens: the chip names its date.
    state.value = state.value.copy(period = Period.Day(today.minusDays(1)))
    assertChip(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US).format(today.minusDays(1)))
    state.value = state.value.copy(period = Period.All)
    assertChip("كل المدة")
    compose.onNodeWithTag(HistoryTags.PERIOD).performClick()
    assertEquals(PeriodPreset.DAY, cleared)
  }

  @Test
  fun todaysHeadingSaysTodayWithItsDateEvenWithNoMovements() {
    val today = LocalDate.now()
    showContent(state = { HistoryUiState(period = Period.Day(today), loaded = true) })
    val date =
        DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ar-u-nu-latn")).format(today)
    compose.onNodeWithTag("history:day:$today").assertTextEquals("اليوم · $date")
  }

  @Test
  fun aVisitFromHomeShowsOneTypeUntilItsChipIsCleared() {
    show(seed = true, kind = MovementKind.PAYMENT) { history ->
      assertEquals(listOf(MovementKind.PAYMENT), history.state.value.movements.map { it.kind })
      compose
          .onNodeWithTag(HistoryTags.KIND)
          .assertContentDescriptionContains("دفعات", substring = true)
          .performClick()
      compose.waitUntil(10000) { history.state.value.movements.size == 3 }
      compose.onNodeWithTag(HistoryTags.KIND).assertDoesNotExist()
    }
  }

  @Test
  fun anEmptyTypeSaysWhichTypeIsMissing() {
    show(seed = false, kind = MovementKind.DEBT) {
      compose.onNodeWithText("لا ديون").assertExists()
    }
  }

  @Test
  fun aOneDayRangeNamesThatOneDay() {
    val day = LocalDate.of(2026, 10, 16)

    assertEquals(
        "16/10/2026",
        periodLabel(ApplicationProvider.getApplicationContext(), Period.Custom(day, day)),
    )
  }

  @Test
  fun aSearchThatMissesDoesNotSayTheTypeIsMissing() {
    show(seed = false, kind = MovementKind.DEBT) { history ->
      history.setQuery("زيد")
      compose.waitUntil(10_000) {
        compose.onAllNodesWithText("السجل فارغ").fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithText("لا ديون").assertDoesNotExist()
    }
  }

  private fun showContent(state: () -> HistoryUiState, onPreset: (PeriodPreset) -> Unit = {}) {
    compose.setContent {
      SadadTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          WithAppSnackbar {
            HistoryContent(
                state = state(),
                onNewestFirst = {},
                onPresetSelected = onPreset,
                onCustomRange = { _, _ -> },
                onOpenContact = {},
                onSaveStatement = {},
            )
          }
        }
      }
    }
  }

  private fun assertChip(name: String) {
    compose
        .onNodeWithTag(HistoryTags.PERIOD)
        .assertContentDescriptionContains(name, substring = true)
  }

  @Test
  fun typingANameNarrowsTheListAndTheOldHeadingLineIsGone() {
    show(seed = true) { history ->
      compose.onNodeWithText("3 حركة · كل المدة").assertDoesNotExist()
      compose.onAllNodesWithText("₪ 150").assertCountEquals(1)
      compose.onNodeWithTag(HistoryTags.SEARCH).performTextInput("ليلى")
      compose.waitUntil(10000) { history.state.value.movements.isEmpty() }
      compose.onNodeWithText("₪ 150").assertDoesNotExist()
      compose.onNodeWithTag(HistoryTags.SEARCH).performTextClearance()
      compose.onNodeWithTag(HistoryTags.SEARCH).performTextInput("سامي")
      compose.waitUntil(10000) { history.state.value.movements.size == 3 }
    }
  }

  @Test
  fun aMonthShowsItsTotalsAndOtherPeriodsDoNot() {
    show(seed = true) { history ->
      compose.onNodeWithTag(HistoryTags.TOTALS).assertDoesNotExist()
      history.selectPreset(PeriodPreset.MONTH)
      compose.waitUntil(10000) { history.state.value.totals != null }
      compose.onNodeWithTag(HistoryTags.TOTALS).assertIsDisplayed()
      compose.onNodeWithText("ديون").assertIsDisplayed()
      compose.onNodeWithText("تحصيل").assertIsDisplayed()
      compose.onNodeWithText("الصافي").assertIsDisplayed()
    }
  }

  @Test
  fun aSavedPaymentShowsItsTotalAndOpensThePersonsRecord() {
    var opened: String? = null
    show(seed = true, onOpen = { opened = it }) { history ->
      val row = history.state.value.movements.first()
      compose.onNodeWithText("₪ 150").assertIsDisplayed()
      compose.onNodeWithContentDescription("دفعة +").assertIsDisplayed()
      compose.onNodeWithTag("history:movement:${row.id}").performClick()
      assertEquals(row.contactId, opened)
      val search = compose.onNodeWithTag(HistoryTags.SEARCH).fetchSemanticsNode().boundsInRoot
      val period = compose.onNodeWithTag(HistoryTags.PERIOD).fetchSemanticsNode().boundsInRoot
      assertTrue(period.top >= search.bottom - 1f)
    }
  }

  @Test
  fun theCustomRangeRequiresDatesAndCanConfirmAPreselectedRange() {
    show(seed = true) { history ->
      compose.onNodeWithTag(HistoryTags.FILTER).performClick()
      compose.onNodeWithTag(HistoryTags.PERIOD_CUSTOM).performClick()
      compose.onNodeWithText("تم").assertIsNotEnabled()
      compose.onNodeWithText("إلغاء").performClick()
      assertEquals(Period.All, history.state.value.period)
      val range = Period.Custom(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31))
      history.selectCustom(range.from, range.to)
      compose.waitUntil(10000) { history.state.value.period == range }
      compose.onNodeWithTag(HistoryTags.FILTER).performClick()
      compose.onNodeWithTag(HistoryTags.PERIOD_CUSTOM).performClick()
      compose.onNodeWithText("تم").assertIsEnabled().performClick()
      compose.onNodeWithTag(HistoryTags.PERIOD).assertIsDisplayed()
      assertEquals(range, history.state.value.period)
    }
  }

  @Test
  fun movementsGroupUnderDayHeadersAndTheExportFabStays() {
    fun at(day: Int, hour: Int) =
        LocalDate.of(2026, 10, day).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant()
    fun movement(id: String, day: Int, hour: Int, kind: MovementKind) =
        HistoryMovement(
            id,
            "c-$id",
            "سامي",
            kind,
            Direction.RECEIVABLE,
            Cents(1_000),
            at(day, hour),
            false,
        )
    val movements =
        listOf(
            movement("a", 17, 15, MovementKind.PAYMENT),
            movement("b", 17, 9, MovementKind.DEBT),
            movement("c", 16, 10, MovementKind.DEBT),
        )
    compose.setContent {
      SadadTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          WithAppSnackbar {
            HistoryContent(
                state = HistoryUiState(period = Period.All, movements = movements, loaded = true),
                onNewestFirst = {},
                onPresetSelected = {},
                onCustomRange = { _, _ -> },
                onOpenContact = {},
                onSaveStatement = {},
            )
          }
        }
      }
    }
    fun top(tag: String) =
        compose.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
    val order =
        listOf(
            "history:day:2026-10-17",
            "history:movement:a",
            "history:movement:b",
            "history:day:2026-10-16",
            "history:movement:c",
        )
    val tops = order.map(::top)
    assertEquals(tops.sorted(), tops)
    compose.onNodeWithTag("history:day:2026-10-15").assertDoesNotExist()
    compose.onNodeWithTag(HistoryTags.EXPORT).assertIsDisplayed()
  }

  @Test
  fun movementRowsShowTheTimeAloneAndSpeakTheKindAndSign() {
    val at = LocalDate.of(2026, 10, 17).atTime(14, 5).atZone(ZoneId.systemDefault()).toInstant()
    val rows =
        listOf(
            HistoryMovement(
                "d",
                "c-d",
                "سامي",
                MovementKind.DEBT,
                Direction.RECEIVABLE,
                Cents(2_500),
                at,
                false,
            ),
            HistoryMovement(
                "p",
                "c-p",
                "ليلى",
                MovementKind.PAYMENT,
                Direction.RECEIVABLE,
                Cents(1_000),
                at.plusSeconds(60),
                false,
            ),
        )
    compose.setContent {
      SadadTheme {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
        ) {
          WithAppSnackbar {
            HistoryContent(
                state = HistoryUiState(period = Period.All, movements = rows, loaded = true),
                onNewestFirst = {},
                onPresetSelected = {},
                onCustomRange = { _, _ -> },
                onOpenContact = {},
                onSaveStatement = {},
            )
          }
        }
      }
    }
    compose.onNodeWithContentDescription("دين −").assertIsDisplayed()
    compose.onNodeWithContentDescription("دفعة +").assertIsDisplayed()
    // The type word is spoken, not drawn, and the time stands alone.
    compose.onAllNodesWithText("دين").assertCountEquals(0)
    compose.onAllNodesWithText("دفعة").assertCountEquals(0)
    compose.onNodeWithText("2:05 م").assertIsDisplayed()
    compose.onNodeWithText("2:06 م").assertIsDisplayed()
    for (id in listOf("d", "p")) {
      val node = compose.onNodeWithTag("history:movement:$id").fetchSemanticsNode()
      val texts = node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
      assertTrue("row $id text $texts", texts.none { it.contains("·") })
    }
  }

  @Test
  fun aMonthThatCollectedMoreThanItLentShowsAMinusNet() {
    compose.setContent {
      SadadTheme {
        WithAppSnackbar {
          HistoryContent(
              state =
                  HistoryUiState(
                      period = Period.Month(java.time.YearMonth.of(2026, 10)),
                      totals = MonthTotals(debts = Cents(1_000), collected = Cents(4_000)),
                      loaded = true,
                  ),
              onNewestFirst = {},
              onPresetSelected = {},
              onCustomRange = { _, _ -> },
              onOpenContact = {},
              onSaveStatement = {},
          )
        }
      }
    }
    // The shared signed form: the sign touches the digits.
    val net = hasText("₪ −30") and hasAnyAncestor(hasTestTag(HistoryTags.TOTALS))
    compose.onNode(net, useUnmergedTree = true).assertExists()
  }

  /** Asserts inside the fixture's lifetime: closing the store empties every state flow. */
  @Test
  fun aSavedStatementShowsOnTheSharedSnackbar() {
    var dismissed = 0
    compose.setContent {
      SadadTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          WithAppSnackbar {
            HistoryContent(
                state = HistoryUiState(loaded = true, saved = true),
                onNewestFirst = {},
                onPresetSelected = {},
                onCustomRange = { _, _ -> },
                onOpenContact = {},
                onSaveStatement = {},
                onDismissExportResult = { dismissed++ },
            )
          }
        }
      }
    }

    compose.onNodeWithText("تم حفظ الكشف بنجاح.").assertIsDisplayed()
    assertEquals(1, dismissed)
  }

  private fun show(
      seed: Boolean,
      onOpen: (String) -> Unit = {},
      kind: MovementKind? = null,
      check: (HistoryViewModel) -> Unit,
  ) {
    runBlocking { TestGraph.signedIn() }
        .use { fixture ->
          if (seed) {
            runBlocking {
              val scope = checkNotNull(fixture.graph.current.value)
              val repository = scope.repository
              val contactId = repository.addContact("سامي", null, null, null, null).getOrThrow()
              scope.seedDebt(contactId, amount = Cents(10_000))
              scope.seedDebt(contactId, amount = Cents(5_000))
              scope.seedContactPayment(contactId, Cents(15_000))
              fixture.settleAll()
            }
          }
          val history =
              HistoryViewModel(
                  fixture.graph.statementSource(),
                  SavedStateHandle(),
                  clock,
                  Period.All,
                  kind,
              )
          fixture.closeWithStore(history.viewModelScope)
          runBlocking {
            val rows = if (kind == null) 3 else 1
            history.state.first { it.loaded && (!seed || it.movements.size == rows) }
          }

          compose.setContent {
            SadadTheme {
              CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HistoryScreen(historyViewModel = history, onOpenContact = onOpen)
              }
            }
          }
          compose.waitForIdle()
          check(history)
        }
  }

  private val clock: Clock =
      Clock.fixed(
          LocalDate.of(2026, 10, 17).atTime(12, 0).atZone(ZoneId.of("Asia/Gaza")).toInstant(),
          ZoneId.of("Asia/Gaza"),
      )
}
