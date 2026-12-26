package com.sadad.app.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.inspector.WindowInspector
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.AppGraph
import com.sadad.app.R
import com.sadad.app.SadadApplication
import com.sadad.app.data.db.Events
import com.sadad.app.data.ledger.FirstDebt
import com.sadad.app.feature.contacts.ContactsTag
import com.sadad.app.feature.contacts.contactId
import com.sadad.app.feature.contacts.seedCommands
import com.sadad.app.feature.history.HistoryTags
import com.sadad.app.feature.home.HomeTags
import com.sadad.app.feature.notifications.DueReminders
import com.sadad.app.feature.notifications.Reminder
import com.sadad.app.feature.notifications.refuseQueued
import com.sadad.app.feature.people.PeopleTags
import com.sadad.app.feature.photo.PhotoKind
import com.sadad.app.feature.photo.PhotoStore
import com.sadad.app.feature.quickadd.FrequentItems
import com.sadad.app.feature.quickadd.QuickAddTags
import com.sadad.app.feature.settings.SettingsTags
import com.sadad.app.feature.settings.ThemePreference
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.STORE_B
import com.sadad.app.testing.TestGraph
import com.sadad.app.testing.seedContactPayment
import com.sadad.app.testing.seedDebt
import com.sadad.app.ui.AwaitingApproval
import com.sadad.app.ui.BELL_TAG
import com.sadad.app.ui.ContactDetail
import com.sadad.app.ui.ContactForm
import com.sadad.app.ui.Home
import com.sadad.app.ui.Login
import com.sadad.app.ui.Notifications
import com.sadad.app.ui.PasswordChange
import com.sadad.app.ui.QuickAdd
import com.sadad.app.ui.SadadApp
import com.sadad.app.ui.ScreenTag
import com.sadad.app.ui.Store
import com.sadad.app.ui.Trash
import com.sadad.app.ui.theme.LocalPaletteChoice
import com.sadad.app.ui.theme.PaletteChoice
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.ContactKind
import com.sadad.ledger.Direction
import com.sadad.ledger.PaymentMethod
import java.io.File
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real app, its graph handed in: [SadadApp] builds every screen's ViewModel from it. */
class ShotApplication : SadadApplication() {
  // The real onCreate arms StrictMode, WorkManager and the update check; screenshots need none.
  override fun onCreate() {}

  override fun createGraph(): AppGraph = checkNotNull(supplied)

  companion object {
    @Volatile var supplied: AppGraph? = null
  }
}

private const val OWNER_PHONE = "w393dp-h873dp-440dpi"

/**
 * Not a check: PNGs of every screen for a person to look at, light and dark, written to the folder
 * the `sadadScreenshots` Gradle property names. Without that property every test is skipped.
 * ui-screenshots.yml runs it and uploads the folder.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = ShotApplication::class, qualifiers = "w411dp-h891dp-xhdpi")
open class ScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private var fixture: TestGraph? = null
  private val outDir: File? = System.getProperty("sadad.screenshots")?.let(::File)

  @Before fun needsFolder() = assumeTrue("no sadadScreenshots folder given", outDir != null)

  @After
  fun tearDown() {
    fixture?.close()
    ShotApplication.supplied = null
  }

  @Test
  fun signIn() = both { dark ->
    unsigned()
    app(Login, dark)
    shot("01-login", dark)
  }

  @Test
  fun passwordChange() = both { dark ->
    empty()
    app(PasswordChange, dark)
    shot("02-password-change", dark)
  }

  @Test
  fun awaitingApproval() = both { dark ->
    fixture = awaiting { TestGraph.unsigned().also { it.signIn() } }
    app(AwaitingApproval, dark)
    shot("03-awaiting-approval", dark)
  }

  @Test
  fun awaitingOwnerApproval() = both { dark ->
    fixture = awaiting {
      TestGraph.unsigned().also {
        it.signIn()
        it.graph.accounts.update(STORE_A) { account ->
          account.copy(staffName = "هاتف الكاشير", label = "هاتف الكاشير")
        }
      }
    }
    app(AwaitingApproval, dark)
    shot("03b-awaiting-approval-waiting", dark)
  }

  @Test
  fun firstTimeEmptyStore() = both { dark ->
    empty()
    app(Home, dark)
    shot("10-empty-home", dark)
    tab(ScreenTag.NAV_PEOPLE)
    shot("11-empty-people", dark)
    tab(ScreenTag.NAV_ACTIVITY)
    shot("12-empty-history", dark)
    tab(ScreenTag.NAV_RECORD)
    shot("13-empty-record", dark)
  }

  // 10–13 are the four empty states; 71–73 are a picker and searches that found nobody.

  @Test
  fun emptyPaymentPicker() = both { dark ->
    empty()
    app(QuickAdd(payment = true), dark)
    shot("71-empty-payment-picker", dark)
  }

  @Test
  fun pickerNoMatch() = both { dark ->
    seeded()
    app(QuickAdd(), dark)
    compose.onNode(hasTestTag(QuickAddTags.SEARCH)).performTextInput("زياد")
    settle()
    shot("72-picker-no-match", dark)
  }

  @Test
  fun statementNoMatch() = both { dark ->
    seeded()
    app(Home, dark)
    tab(ScreenTag.NAV_ACTIVITY)
    compose.onNode(hasTestTag(HistoryTags.SEARCH) and hasSetTextAction()).performTextInput("زياد")
    settle()
    shot("73-statement-no-match", dark)
  }

  @Test
  fun storeWithPeople() = both { dark ->
    val people = seeded()
    app(Home, dark)
    shot("20-home", dark)
    scrollDown()
    shot("21-home-scrolled", dark)
    tab(ScreenTag.NAV_PEOPLE)
    shot("22-people", dark)
    tab(ScreenTag.NAV_ACTIVITY)
    shot("23-history", dark)
    tab(ScreenTag.NAV_STORE)
    shot("24-settings", dark)
    scrollDown()
    shot("25-settings-scrolled", dark)
    scrollDown()
    shot("26-settings-bottom", dark)
    tab(ScreenTag.NAV_RECORD)
    shot("27-record-pick-person", dark)
    check(people.isNotEmpty())
  }

  @Test
  fun suppliersSwitch() = both { dark ->
    val people = seeded()
    saveSuppliers(false)
    app(Store, dark)
    compose
        .onNode(hasTestTag(SettingsTags.LIST))
        .performScrollToNode(hasTestTag(SettingsTags.SUPPLIERS))
    settle()
    shot("54-settings-suppliers-off", dark)
    compose.onNode(hasTestTag(SettingsTags.SUPPLIERS)).performClick()
    settle()
    shot("55-settings-suppliers-on", dark)
    tab(ScreenTag.NAV_PEOPLE)
    compose.onNode(hasTestTag(PeopleTags.FILTER)).performClick()
    settle()
    shot("56-people-filter-suppliers-on", dark)
    // The preference is one per process: leave it as a new phone has it.
    saveSuppliers(false)
    check(people.isNotEmpty())
  }

  @Test
  fun bottomBar() = both { dark ->
    seeded()
    app(Home, dark)
    shot("57-bottom-bar-home", dark)
    tab(ScreenTag.NAV_PEOPLE)
    shot("58-bottom-bar-people", dark)
  }

  @Test
  fun homeToday() = both { dark ->
    seeded()
    app(Home, dark)
    shot("67-home-today", dark)
    compose.onNode(hasTestTag(HomeTags.SHOW_ALL)).performClick()
    settle()
    scrollDown()
    shot("68-home-today-expanded", dark)
  }

  /** A Debt still inside its undo window: on today's list with the pending badge. */
  @Test
  fun homeWithAHeldEntry() = both { dark ->
    val people = seeded()
    awaiting {
      val scope = checkNotNull(checkNotNull(fixture).graph.current.value)
      scope.outbox.hold(
          listOf(
              Commands.debtCreate(
                  checkNotNull(scope.origin()),
                  Instant.now(),
                  people.first(),
                  Direction.RECEIVABLE,
                  Cents(4_500),
              )
          )
      )
    }
    app(Home, dark)
    shot("93-home-held-entry", dark)
  }

  @Test
  fun homeQuietDay() = both { dark ->
    quietDay()
    app(Home, dark)
    shot("69-home-quiet-day", dark)
  }

  @Test
  @Config(qualifiers = "w360dp-h640dp-xhdpi")
  fun homeTodayOnAShortPhone() = both { dark ->
    seeded()
    app(Home, dark)
    shot("70-home-today-short-phone", dark)
  }

  // Home beside the approved design: the owner's phone size, then seven digits at the largest font.

  @Test
  @Config(qualifiers = OWNER_PHONE)
  fun homeOnTheOwnersPhone() = both { dark ->
    seeded()
    app(Home, dark)
    shot("66-home-owner-phone", dark)
  }

  @Test
  @Config(qualifiers = OWNER_PHONE)
  fun homeLongTotalsAtTheLargestFont() = both { dark ->
    longTotals()
    RuntimeEnvironment.setFontScale(2f)
    app(Home, dark)
    shot("65-home-long-totals-largest-font", dark)
  }

  @Test
  @Config(qualifiers = "w320dp-h640dp-xhdpi")
  fun bottomBarAtTheLargestFont() = both { dark ->
    seeded()
    RuntimeEnvironment.setFontScale(2f)
    app(Home, dark)
    shot("64-bottom-bar-320dp-largest-font", dark)
  }

  @Test
  fun contactPage() = both { dark ->
    val people = seeded()
    app(ContactDetail(people.first()), dark)
    shot("30-contact", dark)
    scrollDown()
    shot("31-contact-scrolled", dark)
  }

  /** What the store owes: the blue «+» balance. Red is 30-contact, «مسدد» is 76. */
  @Test
  fun contactPageHeld() = both { dark ->
    val people = seeded()
    app(ContactDetail(people.last()), dark)
    shot("32-contact-held", dark)
  }

  @Test
  fun contactPageSupplierWithNote() = both { dark ->
    seeded()
    val id = awaiting {
      val graph = checkNotNull(fixture)
      val scope = checkNotNull(graph.graph.current.value)
      scope.repository
          .addContact("مطحنة السلام", null, null, "التوريد كل أحد", null, ContactKind.SUPPLIER)
          .getOrThrow()
          .also { graph.settleAll() }
    }
    app(ContactDetail(id), dark)
    shot("76-contact-supplier-note-no-phone", dark)
  }

  @Test
  fun contactMenu() = both { dark ->
    val people = seeded()
    app(ContactDetail(people.first()), dark)
    compose.onNode(hasTestTag(ContactsTag.MENU)).performClick()
    settle()
    shot("77-contact-menu", dark, popup = true)
  }

  @Test
  fun contactCodeChoice() = both { dark ->
    val people = seeded()
    app(ContactDetail(people.first()), dark)
    compose.onNode(hasTestTag(ContactsTag.MENU)).performClick()
    settle()
    compose.onNode(hasText("رمز واتساب: 970")).performClick()
    settle()
    shot("78-contact-code-choice", dark, popup = true)
  }

  @Test
  fun contactFirstReminderAsksTheCode() = both { dark ->
    val people = seeded()
    app(ContactDetail(people.first()), dark)
    compose.onNode(hasText("تذكير واتساب")).performClick()
    settle()
    shot("79-contact-first-reminder", dark, popup = true)
  }

  @Test
  fun statementMovementRows() = both { dark ->
    seeded()
    app(Home, dark)
    tab(ScreenTag.NAV_ACTIVITY)
    shot("59-statement-rows", dark)
  }

  @Test
  fun statementSearchAndFilter() = both { dark ->
    seeded()
    app(Home, dark)
    tab(ScreenTag.NAV_ACTIVITY)
    shot("63-statement-search", dark)
    compose.onNode(hasTestTag(HistoryTags.FILTER)).performClick()
    settle()
    shot("64-statement-filter-sheet", dark)
    compose.onNode(hasTestTag(HistoryTags.PERIOD_WEEK)).performClick()
    settle()
    val search = compose.onNode(hasTestTag(HistoryTags.SEARCH) and hasSetTextAction())
    search.performTextInput("مريم")
    settle()
    shot("65-statement-filtered", dark)
  }

  /** Collected more than was lent this month: the net has its minus. */
  @Test
  fun statementMonthMinusNet() = both { dark ->
    awaiting {
      val graph = TestGraph.signedIn().also { fixture = it }
      val now = Instant.now()
      val before = now.minus(Duration.ofDays(40))
      val person = Commands.contactCreate(Events.origin, before, name = "مريم حسن")
      val debt =
          Commands.debtCreate(
              Events.origin,
              before,
              contactId = person.entityId,
              direction = Direction.RECEIVABLE,
              amount = Cents(112_000),
          )
      val paid =
          Commands.paymentCreate(
              Events.origin,
              now,
              debtId = debt.entityId,
              amount = Cents(30_000),
              method = PaymentMethod.CASH,
          )
      graph.seedCommands(listOf(person, debt, paid))
    }
    app(Home, dark)
    tab(ScreenTag.NAV_ACTIVITY)
    compose.onNode(hasTestTag(HistoryTags.FILTER)).performClick()
    settle()
    compose.onNode(hasTestTag(HistoryTags.PERIOD_MONTH)).performClick()
    settle()
    shot("83-statement-month-minus-net", dark)
  }

  @Test
  fun statementMonthTotals() = both { dark ->
    seeded()
    app(Home, dark)
    tab(ScreenTag.NAV_ACTIVITY)
    compose.onNode(hasTestTag(HistoryTags.FILTER)).performClick()
    settle()
    compose.onNode(hasTestTag(HistoryTags.PERIOD_MONTH)).performClick()
    settle()
    shot("66-statement-month-totals", dark)
  }

  @Test
  fun contactMovementRows() = both { dark ->
    val people = seeded()
    app(ContactDetail(people.first()), dark)
    scrollDown()
    scrollDown()
    shot("60-contact-rows", dark)
    check(people.isNotEmpty())
  }

  @Test
  fun contactSettledSection() = both { dark ->
    val people = seeded()
    // ليلى عمر: one Debt paid off with its Payment, one still open.
    app(ContactDetail(people[3]), dark)
    val list = compose.onNode(hasTestTag(ContactsTag.MOVEMENTS))
    list.performScrollToNode(hasTestTag(ContactsTag.SETTLED))
    settle()
    shot("74-contact-settled-closed", dark)
    compose.onNode(hasTestTag(ContactsTag.SETTLED)).performClick()
    settle()
    scrollDown()
    shot("75-contact-settled-open", dark)
  }

  @Test
  fun addPerson() = both { dark ->
    seeded()
    app(ContactForm(), dark)
    shot("32-add-person", dark)
    val name = compose.onNode(hasText("اسم الشخص") and hasSetTextAction())
    name.performClick()
    name.performTextInput("سامي حسن")
    val phone = compose.onNode(hasText("رقم الواتساب") and hasSetTextAction())
    phone.performClick()
    phone.performTextInput("0599123456")
    settle()
    shot("33-add-person-filled", dark)
  }

  @Test
  fun editPersonSupplier() = both { dark ->
    val people = seeded()
    app(ContactForm(people.last()), dark)
    compose.waitUntil(10_000) {
      compose.onAllNodes(hasText("مخبز الأمل")).fetchSemanticsNodes().isNotEmpty()
    }
    settle()
    shot("34-edit-person-supplier", dark)
  }

  @Test
  fun editPersonWithAnOpenDebt() = both { dark ->
    saveSuppliers(true)
    val people = seeded()
    app(ContactForm(people.first()), dark)
    compose.waitUntil(10_000) {
      compose.onAllNodes(hasText("مريم حسن")).fetchSemanticsNodes().isNotEmpty()
    }
    settle()
    shot("82-edit-person-kind-locked", dark)
  }

  @Test
  fun recordDebtAndItsSnackbar() = both { dark ->
    val people = seeded()
    app(QuickAdd(people.first()), dark)
    shot("40-debt-empty", dark)
    type("250")
    shot("41-debt-typed", dark)
    compose.onNode(hasTestTag(QuickAddTags.NOTE_NONE)).performClick()
    settle()
    saveAndCatchSnackbar("42-debt-saved-snackbar", dark)
  }

  @Test
  fun pickerAfterSave() = both { dark ->
    val people = seeded()
    app(QuickAdd(), dark)
    val chosen = people.last()
    compose.waitUntil(5_000) {
      compose.onAllNodes(hasTestTag(QuickAddTags.person(chosen))).fetchSemanticsNodes().isNotEmpty()
    }
    compose.onNode(hasTestTag(QuickAddTags.person(chosen))).performClick()
    compose.waitUntil(5_000) {
      compose.onAllNodes(hasTestTag(QuickAddTags.key("2"))).fetchSemanticsNodes().isNotEmpty()
    }
    type("75")
    compose.onNode(hasTestTag(QuickAddTags.NOTE_NONE)).performClick()
    settle()
    saveAndCatchSnackbar("49-picker-after-save", dark)
  }

  @Test
  fun longPersonRows() = both { dark ->
    val people = longRows()
    app(Home, dark)
    tab(ScreenTag.NAV_PEOPLE)
    shot("61-people-long-rows", dark)
    tab(ScreenTag.NAV_RECORD)
    compose.waitUntil(5_000) {
      compose
          .onAllNodes(hasTestTag(QuickAddTags.person(people.first())))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    settle()
    shot("62-picker-long-rows", dark)
  }

  @Test
  fun recordPaymentAndItsSnackbar() = both { dark ->
    val people = seeded()
    app(QuickAdd(people.first(), payment = true), dark)
    shot("43-payment-empty", dark)
    type("50")
    shot("44-payment-typed", dark)
    saveAndCatchSnackbar("45-payment-saved-snackbar", dark)
  }

  @Test
  fun debtNoteChipsWithANote() = both { dark ->
    val people = seeded()
    app(QuickAdd(people.first()), dark)
    type("250")
    compose.waitUntil(5_000) {
      compose.onAllNodes(hasText("كولا")).fetchSemanticsNodes().isNotEmpty()
    }
    compose.onNode(hasText("كولا")).performClick()
    settle()
    compose.onNode(hasText("اندومي")).performClick()
    settle()
    shot("47-debt-note-chips", dark)
  }

  @Test
  fun debtWithoutANoteChosen() = both { dark ->
    val people = seeded()
    app(QuickAdd(people.first()), dark)
    type("250")
    compose.onNode(hasTestTag(QuickAddTags.NOTE_NONE)).performClick()
    settle()
    shot("48-debt-no-note", dark)
  }

  @Test
  fun notifications() = both { dark ->
    seeded()
    app(Notifications, dark)
    shot("50-notifications", dark)
  }

  /** #461: refused entries above a reminder, the bell's count and the red dot on «المتجر». */
  @Test
  fun notificationsRefused() = both { dark ->
    val people = seeded()
    val reminders = DueReminders.get(ApplicationProvider.getApplicationContext())
    awaiting {
      val graph = checkNotNull(fixture)
      val scope = checkNotNull(graph.graph.current.value)
      scope.seedContactPayment(people[1], Cents(6_000))
      graph.refuseQueued("overpayment")
      scope.repository
          .addContact("سعاد ناصر", null, null, null, FirstDebt(Cents(4_000)))
          .getOrThrow()
      graph.refuseQueued("contact_limit_reached")
      reminders.record(
          Reminder(
              STORE_A,
              "debt",
              people[0],
              "مريم حسن",
              "متجري",
              Cents(112_000),
              "2026-12-24",
              "today",
              1,
          )
      )
    }
    try {
      app(Home, dark)
      shot("90-home-refused-bell-and-dot", dark)
      compose.onNode(hasTestTag(BELL_TAG)).performClick()
      settle()
      shot("91-notifications-refused", dark)
      compose.onAllNodes(hasText("تجاهل"))[0].performClick()
      settle()
      shot("92-notifications-refused-undo", dark)
    } finally {
      awaiting { reminders.forget(STORE_A) }
    }
  }

  @Test
  fun notificationsFilled() = both { dark ->
    seeded()
    // One inbox per process: forgotten after, or the empty shot above would show it.
    val reminders = DueReminders.get(ApplicationProvider.getApplicationContext<SadadApplication>())
    fun reminder(id: String, name: String, cents: Long, stage: String, at: Long) =
        Reminder(STORE_A, id, id, name, "المتجر", Cents(cents), "2026-12-25", stage, at)
    awaiting {
      reminders.record(reminder("d1", "مريم حسن", 112_000, "tomorrow", 1))
      reminders.record(reminder("d2", "أحمد سالم", 25_050, "today", 2))
    }
    try {
      app(Notifications, dark)
      shot("84-notifications-filled", dark)
    } finally {
      awaiting { reminders.forget(STORE_A) }
    }
  }

  @Test
  @Config(qualifiers = "w360dp-h800dp-xhdpi")
  fun debtWithTheLongestNote() = both { dark -> longestNote("85-debt-longest-note", dark) }

  @Test
  @Config(qualifiers = "w360dp-h800dp-xhdpi")
  fun debtWithTheLongestNoteAtTheLargestFont() = both { dark ->
    RuntimeEnvironment.setFontScale(2f)
    longestNote("86-debt-longest-note-font-2", dark)
  }

  @Test
  @Config(qualifiers = "w360dp-h800dp-xhdpi")
  fun debtWithAShortNoteOnASmallPhone() = both { dark ->
    val people = seeded()
    app(QuickAdd(people.first()), dark)
    type("250")
    compose.onNode(hasTestTag(QuickAddTags.NOTE_NONE)).performClick()
    settle()
    shot("87-debt-small-phone", dark)
  }

  private fun longestNote(name: String, dark: Boolean) {
    val people = seeded()
    app(QuickAdd(people.first()), dark)
    type("4999")
    // The frequent items add up to a long note; a text field in a dialog never goes idle
    // in this suite.
    val items = FrequentItems.get(ApplicationProvider.getApplicationContext())
    val seed = runBlocking { items.items.first() }
    val words = List(9) { "خبز وحليب وسكر رقم ${it + 1}" }
    runBlocking { items.save(words).join() }
    settle()
    for (word in words) {
      compose.onNode(hasTestTag(QuickAddTags.noteItem(word))).performScrollTo().performClick()
    }
    settle()
    shot(name, dark)
    runBlocking { items.save(seed).join() }
  }

  @Test
  fun trash() = both { dark ->
    empty()
    app(Trash, dark)
    shot("51-trash-empty", dark)
  }

  @Test
  fun storeSettingsEmpty() = both { dark ->
    empty()
    app(Store, dark)
    shot("52-settings-new-store", dark)
  }

  // Today's heading and the period chip, the store tab and the trash; again on a narrow phone at
  // the largest font.

  @Test fun movementsPeriods() = both { dark -> movements("90", dark) }

  @Test fun homeDayRowOpened() = both { dark -> dayRow("91", dark) }

  @Test
  @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 2f)
  fun homeDayRowOpenedLargeFont() = both { dark -> dayRow("91-large", dark) }

  private fun dayRow(name: String, dark: Boolean) {
    seeded()
    app(Home, dark)
    compose.onNode(hasTestTag(HomeTags.DEBTS)).performScrollTo().performClick()
    settle()
    shot("$name-today-debts", dark)
  }

  @Test
  @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 2f)
  fun movementsPeriodsLargeFont() = both { dark -> movements("90-large", dark) }

  // No profile dialog shot: with it open Robolectric never goes idle. SettingsScreenTest covers it.
  @Test fun storeCard() = both { dark -> store("92", dark, two = true) }

  @Test fun storeCardOneStore() = both { dark -> store("92-one", dark, two = false) }

  @Test
  @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 2f)
  fun storeCardLargeFont() = both { dark -> store("92-large", dark, two = true) }

  @Test fun trashWithItems() = both { dark -> trashItems("94", dark) }

  @Test
  @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 2f)
  fun trashWithItemsLargeFont() = both { dark -> trashItems("94-large", dark) }

  private fun movements(name: String, dark: Boolean) {
    seeded()
    app(Home, dark)
    tab(ScreenTag.NAV_ACTIVITY)
    shot("$name-movements-today", dark)
    compose.onNode(hasTestTag(HistoryTags.FILTER)).performClick()
    settle()
    compose.onNode(hasTestTag(HistoryTags.PERIOD_WEEK)).performClick()
    settle()
    shot("$name-movements-week", dark)
  }

  /** The open store has a photo; [two] adds a second store, so the switch row is there too. */
  private fun store(name: String, dark: Boolean, two: Boolean) {
    awaiting {
      val graph = TestGraph.signedIn().also { fixture = it }
      graph.graph.accounts.update(STORE_A) { it.copy(storeName = "بقالة الأمل") }
      if (two) {
        graph.signIn(STORE_B)
        graph.activate(STORE_B)
        graph.graph.accounts.update(STORE_B) {
          it.copy(storeName = "مخبز وملحمة أبو محمد الشامي", ownerName = "أبو محمد")
        }
      }
      val photo = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
      photo.eraseColor(0xFF8D6E63.toInt())
      PhotoStore.get(ApplicationProvider.getApplicationContext<SadadApplication>())
          .save(if (two) STORE_B else STORE_A, PhotoKind.STORE, photo)
    }
    app(Store, dark)
    shot("$name-store", dark)
    if (two) {
      compose.onNode(hasTestTag(SettingsTags.SWITCHER)).performClick()
      settle()
      shot("$name-store-switcher", dark)
    }
  }

  private fun trashItems(name: String, dark: Boolean) {
    awaiting {
      val graph = TestGraph.signedIn().also { fixture = it }
      val repository = checkNotNull(graph.graph.current.value).repository
      for (person in listOf("مريم حسن", "عبد الرحمن محمد عبد الله الصالح")) {
        val id = repository.addContact(person, "0599123456", null, null, null).getOrThrow()
        graph.settleAll()
        repository.archiveContact(id, "حذف الزبون من التطبيق").getOrThrow()
        graph.settleAll()
      }
    }
    app(Trash, dark)
    shot("$name-trash", dark)
  }

  // Wide windows: a phone on its side, a 7" and a 10" tablet.

  @Test
  @Config(qualifiers = "w891dp-h411dp-xhdpi")
  fun widePhoneLandscape() = both { dark -> wide("80-landscape", dark) }

  @Test
  @Config(qualifiers = "w600dp-h960dp-xhdpi")
  fun wideSmallTablet() = both { dark -> wide("81-tablet7", dark) }

  @Test
  @Config(qualifiers = "w1280dp-h800dp-xhdpi")
  fun wideTablet() = both { dark -> wide("82-tablet10", dark) }

  private fun wide(name: String, dark: Boolean) {
    val people = seeded()
    app(Home, dark)
    shot("$name-a-home", dark)
    tab(ScreenTag.NAV_PEOPLE)
    shot("$name-b-people", dark)
    compose.onNode(hasTestTag(PeopleTags.row(people.first()))).performClick()
    settle()
    shot("$name-c-person", dark)
    tab(ScreenTag.NAV_RECORD)
    shot("$name-d-record", dark)
  }

  @Test
  fun classicPalette() = both { dark ->
    seeded()
    savePalette(PaletteChoice.CLASSIC)
    try {
      app(Home, dark, PaletteChoice.CLASSIC)
      shot("80-classic-home", dark)
      tab(ScreenTag.NAV_STORE)
      compose
          .onNode(hasTestTag(SettingsTags.LIST))
          .performScrollToNode(hasTestTag(SettingsTags.SUPPLIERS))
      settle()
      shot("81-classic-settings", dark)
    } finally {
      savePalette(PaletteChoice.DEFAULT)
    }
  }

  // --- fixtures ---

  private fun savePalette(choice: PaletteChoice) = runBlocking {
    ThemePreference.get(ApplicationProvider.getApplicationContext<SadadApplication>())
        .setPalette(choice)
  }

  private fun saveSuppliers(on: Boolean) = runBlocking {
    ThemePreference.get(ApplicationProvider.getApplicationContext<SadadApplication>())
        .setSuppliers(on)
  }

  private fun unsigned() {
    fixture = TestGraph.unsigned()
  }

  private fun empty() {
    fixture = awaiting { TestGraph.signedIn() }
  }

  /** Five people with debts and part payments, one of them a supplier the store owes. */
  private fun seeded(): List<String> = awaiting {
    val graph = TestGraph.signedIn().also { fixture = it }
    val scope = checkNotNull(graph.graph.current.value)
    val ids =
        listOf(
                Triple("مريم حسن", "0599123456", ContactKind.CUSTOMER),
                Triple("أحمد سالم", "0598765432", ContactKind.CUSTOMER),
                Triple("خالد يوسف", null, ContactKind.CUSTOMER),
                Triple("ليلى عمر", "0597111222", ContactKind.CUSTOMER),
                Triple("مخبز الأمل", "0592333444", ContactKind.SUPPLIER),
            )
            .map { (name, phone, kind) ->
              scope.repository.addContact(name, phone, null, null, null, kind).getOrThrow()
            }
    graph.settleAll()
    val amounts = listOf(112_000L, 25_000L, 7_500L, 48_000L, 90_000L)
    ids.zip(amounts).forEachIndexed { index, (id, amount) ->
      val kind = if (index == 4) ContactKind.SUPPLIER else ContactKind.CUSTOMER
      scope.seedDebt(id, kind.debtDirection, Cents(amount), note = "خبز وحليب")
      graph.settleAll()
      scope.seedDebt(id, kind.debtDirection, Cents(amount / 4))
      graph.settleAll()
    }
    scope.seedContactPayment(ids[0], Cents(30_000))
    scope.seedContactPayment(ids[3], Cents(48_000))
    graph.settleAll()
    ids
  }

  /** Two people whose Debts are all from yesterday: a quiet day, not a new store. */
  private fun quietDay() = awaiting {
    val graph = TestGraph.signedIn().also { fixture = it }
    val yesterday = Instant.now().minus(Duration.ofDays(1))
    val (a, b) = contactId(1) to contactId(2)
    graph.seedCommands(
        listOf(
            Commands.contactCreate(Events.origin, yesterday, name = "مريم حسن", entityId = a),
            Commands.contactCreate(Events.origin, yesterday, name = "أحمد سالم", entityId = b),
            Commands.debtCreate(
                Events.origin,
                yesterday,
                contactId = a,
                direction = Direction.RECEIVABLE,
                amount = Cents(112_000),
            ),
            Commands.debtCreate(
                Events.origin,
                yesterday,
                contactId = b,
                direction = Direction.RECEIVABLE,
                amount = Cents(25_000),
            ),
        )
    )
  }

  /** Three people with long names and full phones, for the row's two-line wrap and full number. */
  private fun longRows(): List<String> = awaiting {
    val graph = TestGraph.signedIn().also { fixture = it }
    val scope = checkNotNull(graph.graph.current.value)
    val ids =
        listOf(
                "عبد الرحمن محمد عبد الله الصالح" to "0599123456",
                "مخبز وملحمة أبو محمد الشامي" to "0598765432",
                "أحمد سالم" to "0592333444",
            )
            .map { (name, phone) ->
              scope.repository.addContact(name, phone, null, null, null).getOrThrow()
            }
    graph.settleAll()
    scope.seedDebt(ids[0], ContactKind.CUSTOMER.debtDirection, Cents(112_000))
    graph.settleAll()
    scope.seedDebt(ids[1], ContactKind.CUSTOMER.debtDirection, Cents(25_000))
    graph.settleAll()
    ids
  }

  /** Both totals in seven digits, one with decimals. */
  private fun longTotals() {
    val people = seeded()
    awaiting {
      val graph = checkNotNull(fixture)
      val scope = checkNotNull(graph.graph.current.value)
      scope.seedDebt(people[1], ContactKind.CUSTOMER.debtDirection, Cents(591_163_500))
      scope.seedDebt(people[4], ContactKind.SUPPLIER.debtDirection, Cents(787_776_400))
      graph.settleAll()
    }
  }

  // --- driving the app ---

  private fun app(start: Any, dark: Boolean, palette: PaletteChoice = PaletteChoice.DEFAULT) {
    ShotApplication.supplied = checkNotNull(fixture).graph
    compose.setContent {
      CompositionLocalProvider(LocalPaletteChoice provides palette) {
        SadadApp(startDestination = start, dark = dark)
      }
    }
    settle()
  }

  private fun tab(tag: String) {
    compose.onNode(hasTestTag(tag)).performClick()
    settle()
  }

  private fun type(digits: String) {
    digits.forEach { compose.onNode(hasTestTag(QuickAddTags.key(it.toString()))).performClick() }
    settle()
  }

  private fun scrollDown() {
    runCatching { compose.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() } }
    settle()
  }

  /** The undo snackbar lives for its undo window; the clock is held so it is still up. */
  private fun saveAndCatchSnackbar(name: String, dark: Boolean) {
    val undo =
        ApplicationProvider.getApplicationContext<SadadApplication>()
            .getString(R.string.quickadd_undo)
    compose.mainClock.autoAdvance = false
    compose.onNode(hasTestTag(QuickAddTags.SAVE)).performClick()
    repeat(100) {
      if (compose.onAllNodes(hasText(undo)).fetchSemanticsNodes().isNotEmpty()) return@repeat
      compose.mainClock.advanceTimeBy(100)
      Thread.sleep(50)
    }
    // Let the snackbar's enter animation finish and the page behind it load from Room, which
    // runs on real threads: 2 s of the 8 s undo window, in small steps with real time between.
    repeat(20) {
      compose.mainClock.advanceTimeBy(100)
      compose.waitForIdle()
      Thread.sleep(150)
    }
    shot(name, dark)
    compose.mainClock.autoAdvance = true
  }

  /** Screens load from Room off main; a few idle rounds let them land. */
  private fun settle() {
    repeat(8) {
      compose.waitForIdle()
      Thread.sleep(150)
    }
  }

  private fun shot(name: String, dark: Boolean, popup: Boolean = false) {
    if (compose.mainClock.autoAdvance) settle()
    var bitmap = compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
    if (popup) bitmap = withTopWindow(bitmap)
    val file = File(checkNotNull(outDir), "$name-${if (dark) "dark" else "light"}.png")
    file.parentFile?.mkdirs()
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  /** A menu is its own window, which a root capture leaves out: draw that window over [page]. */
  private fun withTopWindow(page: Bitmap): Bitmap {
    val drawn = page.copy(Bitmap.Config.ARGB_8888, true)
    compose.runOnUiThread {
      val window = WindowInspector.getGlobalWindowViews().last()
      val at = IntArray(2).also(window::getLocationOnScreen)
      val canvas = Canvas(drawn)
      canvas.translate(at[0].toFloat(), at[1].toFloat())
      window.draw(canvas)
    }
    return drawn
  }

  /** A rule sets its content once, so light and dark are two classes: this one and the dark one. */
  private fun both(body: (Boolean) -> Unit) = body(this is DarkScreenshotTest)

  private fun <T> awaiting(block: suspend () -> T): T = runBlocking {
    withTimeout(20_000) { block() }
  }
}

/** Every screen again in the dark theme. */
class DarkScreenshotTest : ScreenshotTest()
