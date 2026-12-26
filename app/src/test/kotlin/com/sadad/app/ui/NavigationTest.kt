package com.sadad.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.sadad.app.export.MovementKind
import com.sadad.app.feature.auth.navigateAuth
import com.sadad.app.feature.history.HistoryScreen
import com.sadad.app.feature.history.HistoryTags
import com.sadad.app.feature.history.HistoryViewModel
import com.sadad.app.feature.history.Latest
import com.sadad.app.feature.history.PeriodBounds
import com.sadad.app.feature.history.StatementSource
import com.sadad.app.feature.quickadd.QUICK_ADD_TYPED
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.LedgerView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The shell and its bottom bar, rendered under `UiTestApplication` with stub destinations: every
 * real screen builds its ViewModel from `SadadApplication`'s graph, which Compose tests do not
 * have, so the real screens are each feature screen test's job, with a `TestGraph`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class NavigationTest {
  @get:Rule val compose = createComposeRule()
  private lateinit var nav: NavHostController

  private fun showShell() {
    compose.setContent {
      SadadTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          nav = rememberNavController()
          SadadShell(navController = nav, startDestination = Home, syncDot = SyncDot.NONE) {
            composable<Home> { Text("stub-home") }
            composable<People> { Text("stub-people") }
            composable<Activity> { entry ->
              Text("stub-activity")
              // The real Statement, with no store: its period lives in the entry's saved state.
              val history = viewModel {
                val kind = entry.toRoute<Activity>().kind?.let(MovementKind::valueOf)
                HistoryViewModel(NoStatement, createSavedStateHandle(), initialKind = kind)
              }
              HistoryScreen(historyViewModel = history)
            }
            composable<Store> { Text("stub-store") }
            composable<QuickAdd> { Text("stub-quick-add") }
            composable<ContactForm> { Text("stub-contact-form") }
            composable<ContactDetail> { Text("stub-contact") }
            composable<Notifications> { Text("stub-notifications") }
            composable<Trash> { Text("stub-trash") }
            composable<Recovery> { Text("stub-recovery") }
            composable<AppUpdate> { Text("stub-update") }
            composable<Login> { Text("stub-login") }
            composable<PasswordChange> { Text("stub-password") }
            composable<AwaitingApproval> { Text("stub-approval") }
          }
        }
      }
    }
  }

  @Test
  fun theBarShowsFiveItemsInRightToLeftOrder() {
    showShell()
    val items =
        listOf(
            ScreenTag.NAV_HOME to "الرئيسية",
            ScreenTag.NAV_PEOPLE to "الأشخاص",
            ScreenTag.NAV_RECORD to "تسجيل دين أو دفعة",
            ScreenTag.NAV_ACTIVITY to "الحركات",
            ScreenTag.NAV_STORE to "المتجر",
        )
    val order = items.map { (tag, spoken) ->
      compose
          .onNodeWithTag(tag)
          .assertIsDisplayed()
          .assertContentDescriptionEquals(spoken)
          .getBoundsInRoot()
          .left
    }
    // Right to left: each item starts left of the one before it.
    assertEquals(order.sortedDescending(), order)
    // The visible labels; Home's title in the top bar is not one of them. «تسجيل» is a «+» only.
    listOf("الرئيسية", "الأشخاص", "الحركات", "المتجر").forEach {
      compose.onNode(hasText(it) and !hasAnyAncestor(hasTestTag(TOP_BAR_TAG))).assertIsDisplayed()
    }
    compose.onNodeWithText("تسجيل").assertDoesNotExist()
  }

  @Test
  fun tappingEachTabSelectsIt() {
    showShell()
    compose.onNodeWithText("stub-home").assertIsDisplayed()
    compose.onNodeWithTag(ScreenTag.NAV_HOME).assertIsSelected()
    for ((tag, stub) in
        listOf(
            ScreenTag.NAV_PEOPLE to "stub-people",
            ScreenTag.NAV_ACTIVITY to "stub-activity",
            ScreenTag.NAV_STORE to "stub-store",
            ScreenTag.NAV_HOME to "stub-home",
        )) {
      compose.onNodeWithTag(tag).performClick()
      compose.onNodeWithText(stub).assertIsDisplayed()
      compose.onNodeWithTag(tag).assertIsSelected()
    }
  }

  @Test
  fun recordOpensQuickAddAndKeepsTheBar() {
    showShell()
    compose.onNodeWithTag(ScreenTag.NAV_RECORD).performClick()
    compose.onNodeWithText("stub-quick-add").assertIsDisplayed()
    compose.onNodeWithTag(ScreenTag.NAV_HOME).assertIsDisplayed()
  }

  @Test
  fun theRecordButtonHasNoTextAndLooksTheSameWhenQuickAddIsOpen() {
    showShell()
    val spoken = "تسجيل دين أو دفعة"
    val record = compose.onNodeWithTag(ScreenTag.NAV_RECORD)
    record.assertIsDisplayed().assertContentDescriptionEquals(spoken)
    assertTrue(
        "the centre button must have no visible text",
        record.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text).isNullOrEmpty(),
    )
    val barTop = compose.onNodeWithTag(ScreenTag.NAV_HOME).getBoundsInRoot().top
    assertTrue("the centre button must rise above the bar", record.getBoundsInRoot().top < barTop)
    val before = record.getBoundsInRoot()

    record.performClick()
    compose.onNodeWithText("stub-quick-add").assertIsDisplayed()
    val open = compose.onNodeWithTag(ScreenTag.NAV_RECORD)
    open.assertIsDisplayed().assertContentDescriptionEquals(spoken)
    assertTrue(
        "the centre button must have no visible text while open",
        open.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text).isNullOrEmpty(),
    )
    assertEquals(before, open.getBoundsInRoot())
  }

  @Test
  fun theBarStaysOnTheContactForm() {
    showShell()
    compose.runOnIdle { nav.navigate(ContactForm("c1")) }
    compose.onNodeWithText("stub-contact-form").assertIsDisplayed()
    compose.onNodeWithTag(ScreenTag.NAV_HOME).assertIsDisplayed()
  }

  @Test
  fun everyStorePageKeepsAllFiveNavigationActionsWorking() {
    showShell()
    for (route in
        listOf(
            ContactDetail("c1"),
            ContactForm(),
            QuickAdd(),
            Notifications,
            Trash,
            Recovery,
            AppUpdate,
        )) {
      compose.runOnIdle { nav.navigate(route) }
      for (tag in
          listOf(
              ScreenTag.NAV_HOME,
              ScreenTag.NAV_PEOPLE,
              ScreenTag.NAV_RECORD,
              ScreenTag.NAV_ACTIVITY,
              ScreenTag.NAV_STORE,
          )) {
        compose.onNodeWithTag(tag).assertIsDisplayed()
      }
      compose.onNodeWithTag(ScreenTag.NAV_HOME).performClick()
      compose.onNodeWithText("stub-home").assertIsDisplayed()
    }
  }

  @Test
  fun authGatesDoNotOfferNavigationBeforeEntry() {
    showShell()
    for (route in listOf(Login, PasswordChange, AwaitingApproval)) {
      compose.runOnIdle { nav.navigateAuth(route) }
      compose.onNodeWithTag(ScreenTag.NAV_HOME).assertDoesNotExist()
    }
  }

  @Test
  fun accountPagesOpenedFromStoreKeepTheBar() {
    showShell()
    for (route in listOf(Login, PasswordChange)) {
      compose.onNodeWithTag(ScreenTag.NAV_STORE).performClick()
      compose.runOnIdle { nav.navigate(route) }
      compose.onNodeWithTag(ScreenTag.NAV_STORE).assertIsDisplayed().assertIsSelected()
    }
  }

  @Test
  fun repeatedRecordTapsDoNotStackTheSameForm() {
    showShell()
    repeat(3) { compose.onNodeWithTag(ScreenTag.NAV_RECORD).performClick() }
    compose.runOnIdle { nav.popBackStack() }
    compose.onNodeWithText("stub-home").assertIsDisplayed()
  }

  @Test
  fun theSelectedSectionReturnsFromItsSubpageToItsRoot() {
    showShell()
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()
    compose.runOnIdle { nav.navigate(ContactDetail("c1")) }
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).assertIsSelected().performClick()
    compose.onNodeWithText("stub-people").assertIsDisplayed()
    compose.onNodeWithTag(ScreenTag.NAV_STORE).performClick()
    compose.runOnIdle { nav.navigate(AppUpdate) }
    compose.onNodeWithTag(ScreenTag.NAV_STORE).assertIsSelected().performClick()
    compose.onNodeWithText("stub-store").assertIsDisplayed()
  }

  @Test
  fun switchingAwayAndBackRestoresTheSectionsSubpage() {
    showShell()
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()
    compose.runOnIdle { nav.navigate(ContactDetail("c1")) }
    compose.onNodeWithTag(ScreenTag.NAV_ACTIVITY).performClick()
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()
    compose.onNodeWithText("stub-contact").assertIsDisplayed()
  }

  @Test
  fun theStatementKeepsItsPeriodAcrossTabSwitches() {
    showShell()
    compose.onNodeWithTag(ScreenTag.NAV_ACTIVITY).performClick()
    compose.onNodeWithTag(HistoryTags.PERIOD).assertDoesNotExist()
    compose.onNodeWithTag(HistoryTags.FILTER).performClick()
    compose.onNodeWithTag(HistoryTags.PERIOD_MONTH).performClick()
    compose
        .onNodeWithTag(HistoryTags.PERIOD)
        .assertContentDescriptionContains("هذا الشهر", substring = true)
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()
    compose.onNodeWithText("stub-people").assertIsDisplayed()
    compose.onNodeWithTag(ScreenTag.NAV_ACTIVITY).performClick()
    compose
        .onNodeWithTag(HistoryTags.PERIOD)
        .assertContentDescriptionContains("هذا الشهر", substring = true)
  }

  /** «عرض الأمس» is a visit: from any page after it, «الحركات» is today's Statement again. */
  @Test
  fun theStatementTabOpensTodayAfterAVisitToYesterday() {
    showShell()
    fun tapStatement() {
      compose.onNodeWithTag(ScreenTag.NAV_ACTIVITY).performClick()
      compose.runOnIdle { assertEquals(Activity(), nav.currentBackStackEntry?.toRoute<Activity>()) }
    }
    fun openYesterdayFromHome() {
      compose.onNodeWithTag(ScreenTag.NAV_HOME).performClick()
      compose.runOnIdle { nav.openYesterday() }
      compose.runOnIdle {
        assertEquals("yesterday", nav.currentBackStackEntry?.toRoute<Activity>()?.period)
      }
    }

    // While yesterday is on screen.
    openYesterdayFromHome()
    tapStatement()
    // After another tab.
    openYesterdayFromHome()
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()
    tapStatement()
    // After a Contact opened from yesterday's list, then another tab.
    openYesterdayFromHome()
    compose.runOnIdle { nav.navigate(ContactDetail("c1")) }
    compose.onNodeWithTag(ScreenTag.NAV_STORE).performClick()
    tapStatement()
    // After «+» from yesterday's list.
    openYesterdayFromHome()
    compose.runOnIdle { nav.navigate(QuickAdd()) }
    tapStatement()
    // A Home day row is a visit too: the tab afterwards shows every type.
    compose.onNodeWithTag(ScreenTag.NAV_HOME).performClick()
    compose.runOnIdle { nav.openToday(MovementKind.DEBT) }
    compose.onNodeWithTag(HistoryTags.KIND).assertIsDisplayed()
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()
    tapStatement()
    compose.onNodeWithTag(HistoryTags.KIND).assertDoesNotExist()
    // Both day rows tapped during one transition: neither visit is kept.
    compose.onNodeWithTag(ScreenTag.NAV_HOME).performClick()
    compose.runOnIdle {
      nav.openToday(MovementKind.DEBT)
      nav.openToday(MovementKind.PAYMENT)
    }
    compose.onNodeWithTag(ScreenTag.NAV_HOME).performClick()
    tapStatement()
    compose.onNodeWithTag(HistoryTags.KIND).assertDoesNotExist()
  }

  /** The typed amount lives in Quick Add's own entry, so the same entry must come back with «+». */
  @Test
  fun anEntryTypedOverYesterdaysStatementIsStillThereAfterATabSwitch() {
    showShell()
    fun typeOverYesterday(amount: String) {
      compose.onNodeWithTag(ScreenTag.NAV_HOME).performClick()
      compose.runOnIdle { nav.openYesterday() }
      compose.runOnIdle { nav.navigate(QuickAdd("c1")) }
      compose.runOnIdle { nav.currentBackStackEntry?.savedStateHandle?.set("typed", amount) }
    }
    fun assertRecordBringsBack(amount: String) {
      compose.onNodeWithTag(ScreenTag.NAV_RECORD).performClick()
      compose.onNodeWithText("stub-quick-add").assertIsDisplayed()
      compose.runOnIdle {
        assertEquals(amount, nav.currentBackStackEntry?.savedStateHandle?.get<String>("typed"))
      }
    }

    typeOverYesterday("30")
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()
    compose.onNodeWithTag(ScreenTag.NAV_ACTIVITY).performClick()
    compose.onNodeWithText("stub-activity").assertIsDisplayed()
    // Today's Statement: no chip names another period.
    compose.onNodeWithTag(HistoryTags.PERIOD).assertDoesNotExist()
    assertRecordBringsBack("30")

    // Two left behind one after the other: the last one typed comes back.
    typeOverYesterday("40")
    compose.onNodeWithTag(ScreenTag.NAV_STORE).performClick()
    typeOverYesterday("50")
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()
    assertRecordBringsBack("50")
  }

  /** One unfinished entry: «+» finds it from any page, and the tab it was typed over does not. */
  @Test
  fun recordBringsBackTheEntryTypedOverAnotherTab() {
    showShell()
    for ((amount, tab, stub) in
        listOf(
            Triple("30", ScreenTag.NAV_PEOPLE, "stub-people"),
            Triple("40", ScreenTag.NAV_ACTIVITY, "stub-activity"),
        )) {
      compose.onNodeWithTag(tab).performClick()
      compose.runOnIdle { nav.navigate(QuickAdd("c1")) }
      compose.runOnIdle { nav.currentBackStackEntry?.savedStateHandle?.set("typed", amount) }

      compose.onNodeWithTag(ScreenTag.NAV_STORE).performClick()
      compose.onNodeWithTag(ScreenTag.NAV_RECORD).performClick()
      compose.onNodeWithText("stub-quick-add").assertIsDisplayed()
      compose.runOnIdle {
        assertEquals(amount, nav.currentBackStackEntry?.savedStateHandle?.get<String>("typed"))
      }

      compose.onNodeWithTag(tab).performClick()
      compose.onNodeWithText(stub).assertIsDisplayed()
      compose.onNodeWithTag(ScreenTag.NAV_RECORD).performClick()
      compose.runOnIdle {
        assertEquals(amount, nav.currentBackStackEntry?.savedStateHandle?.get<String>("typed"))
      }
    }
  }

  @Test
  fun aBlankQuickAddNeverReplacesAParkedTypedOne() {
    showShell()
    fun handle() = nav.currentBackStackEntry?.savedStateHandle
    compose.onNodeWithTag(ScreenTag.NAV_RECORD).performClick()
    compose.runOnIdle { handle()?.set("typed", "50") }
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()

    // «تسجيل» on a Contact, then away again with nothing typed.
    compose.runOnIdle { nav.navigate(QuickAdd("c1")) }
    compose.runOnIdle { handle()?.set(QUICK_ADD_TYPED, false) }
    compose.onNodeWithTag(ScreenTag.NAV_STORE).performClick()

    compose.onNodeWithTag(ScreenTag.NAV_RECORD).performClick()
    compose.runOnIdle { assertEquals("50", handle()?.get<String>("typed")) }
  }

  @Test
  fun aQuickAddFromAContactLeavesBackToThatContactNotASecondCopy() {
    showShell()
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()
    compose.runOnIdle {
      nav.navigate(ContactDetail("c1"))
      nav.navigate(QuickAdd("c1", payment = true))
    }
    compose.onNodeWithText("stub-quick-add").assertIsDisplayed()

    compose.runOnIdle { nav.navigateUp() }
    compose.onNodeWithText("stub-contact").assertIsDisplayed()
    compose.runOnIdle {
      assertEquals(ContactDetail("c1"), nav.currentBackStackEntry?.toRoute<ContactDetail>())
      nav.popBackStack()
    }
    compose.onNodeWithText("stub-people").assertIsDisplayed()
  }

  @Test
  fun aFirstDebtQuickAddLeavesBackToThePeopleList() {
    showShell()
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()
    compose.runOnIdle {
      nav.navigate(ContactForm())
      nav.openFirstDebtRecording("c2")
    }
    compose.onNodeWithText("stub-quick-add").assertIsDisplayed()

    compose.runOnIdle { nav.navigateUp() }
    compose.onNodeWithText("stub-people").assertIsDisplayed()
  }

  @Test
  fun aSnackbarShownOnOneScreenStaysAfterNavigatingToAnother() {
    compose.setContent {
      SadadTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          nav = rememberNavController()
          SadadShell(navController = nav, startDestination = Home, syncDot = SyncDot.NONE) {
            composable<Home> {
              val snackbar = LocalAppSnackbar.current
              Text("stub-home", Modifier.clickable { snackbar?.show("تم الحفظ") })
            }
            composable<People> { Text("stub-people") }
          }
        }
      }
    }
    compose.onNodeWithText("stub-home").performClick()
    compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()

    compose.onNodeWithText("stub-people").assertIsDisplayed()
    compose.onNodeWithText("تم الحفظ").assertIsDisplayed()
  }
}

private object NoStatement : StatementSource {
  override fun view(bounds: PeriodBounds): Flow<LedgerView?> = flowOf(null)

  override suspend fun latest(): Latest? = null
}
