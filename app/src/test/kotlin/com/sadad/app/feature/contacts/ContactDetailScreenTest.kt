package com.sadad.app.feature.contacts

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.R
import com.sadad.app.data.db.Events
import com.sadad.app.data.ledger.ContactRecords
import com.sadad.app.data.session.StoredInstallation
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.lock.AppLock
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.WithAppSnackbar
import com.sadad.app.ui.components.HERO_FIGURE_TAG
import com.sadad.app.ui.components.HERO_LABEL_TAG
import com.sadad.app.ui.components.WithTopBarActions
import com.sadad.app.ui.components.formatDayMonthAndOtherYear
import com.sadad.app.ui.components.formatShekels
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
import com.sadad.ledger.ContactKind
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerCommand
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.ZoneId
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class ContactDetailScreenTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun theHeroShowsTheNetAndItsBalanceWord() {
    val person = contact("سامي", contactId(1), minute = 0)
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(listOf(person, debt(person.entityId, 7_000, minute = 1)))
      }
    }
    fixture.use {
      val model = model(fixture, person.entityId)
      compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
      compose.waitUntil(10_000) { model.state.value.movements.size == 1 }
      compose.onNodeWithTag(HERO_LABEL_TAG).assertTextEquals("دين")
      compose.onNodeWithTag(HERO_FIGURE_TAG).assertTextEquals("₪ 70")
    }
  }

  @Test
  fun theButtonGroupOpensQuickAddAsDebtOrPaymentInRtlOrder() {
    val person = contact("سامي", contactId(1))
    val fixture = runBlocking { TestGraph.signedIn().also { it.seedCommands(listOf(person)) } }
    fixture.use {
      val model = model(fixture, person.entityId)
      val opened = mutableListOf<String>()
      compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          SadadTheme {
            ContactDetailScreen(model, {}, { opened += "debt" }, { opened += "payment" }, {})
          }
        }
      }
      compose.waitUntil(10_000) { model.state.value.loaded }
      val debt = compose.onNodeWithText("دين جديد")
      val payment = compose.onNodeWithText("استلام دفعة")
      // «دين» sits at the start, which is the right in Arabic.
      assertTrue(debt.getUnclippedBoundsInRoot().left > payment.getUnclippedBoundsInRoot().left)
      debt.performClick()
      payment.performClick()
      assertEquals(listOf("debt", "payment"), opened)
    }
  }

  @Test
  fun theCallButtonDialsTheContact() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    var launched: Intent? = null
    val context =
        object : ContextWrapper(base) {
          override fun startActivity(intent: Intent) {
            launched = intent
          }
        }
    val person = contact("سامي", contactId(1), phone = "0599123456")
    val fixture = runBlocking { TestGraph.signedIn().also { it.seedCommands(listOf(person)) } }
    fixture.use {
      val model = model(fixture, person.entityId, context)
      compose.setContent {
        CompositionLocalProvider(LocalContext provides context) {
          SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) }
        }
      }
      compose.waitUntil(10_000) { model.state.value.loaded }
      compose.onNodeWithText("اتصال").performClick()
      assertEquals(Intent.ACTION_DIAL, launched?.action)
      assertEquals("tel:0599123456", launched?.dataString)
    }
  }

  @Test
  fun deletingAMovementConfirmsInOneDialogThenOffersUndo() {
    val person = contact("سامي", contactId(1), minute = 0)
    val old = debt(person.entityId, 7_000, id = contactId(11), minute = 1)
    val mistake = debt(person.entityId, 3_000, id = contactId(12), minute = 2)
    val fixture = runBlocking {
      TestGraph.signedIn().also { it.seedCommands(listOf(person, old, mistake)) }
    }
    fixture.use {
      // The window is real time off the test clock: a slow runner can end it before «تراجع».
      val model =
          ContactDetailViewModel(
                  fixture.graph.contactDetailSource(),
                  person.entityId,
                  context,
                  undoWindowMs = 60_000,
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      compose.setContent {
        SadadTheme { WithAppSnackbar { ContactDetailScreen(model, {}, {}, {}, {}) } }
      }
      compose.waitUntil(10_000) { model.state.value.movements.size == 2 }
      val amount = formatShekels(Cents(3_000))
      compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(hasText(amount))
      compose
          .onNode(hasText(amount) and hasAnyAncestor(hasTestTag(ContactsTag.MOVEMENTS)))
          .performTouchInput { longClick(durationMillis = 2_100) }
      compose.onNodeWithText("حذف الدين").performClick()
      // The dialog can take a frame or two to be placed after the click.
      compose.waitUntil(5_000) {
        runCatching { compose.onNodeWithText("حذف الدين؟").assertIsDisplayed() }.isSuccess
      }
      compose.onNodeWithText("حذف").performClick()
      // The offer follows the state off the test dispatcher, so idling alone does not wait for it.
      compose.waitUntil(5_000) {
        compose.onAllNodesWithText("تراجع").fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithText("تراجع").performClick()
      compose.waitUntil(5_000) { model.state.value.undoMovement == null }
      assertTrue(
          runBlocking { checkNotNull(fixture.graph.current.value).outbox.snapshot() }.isEmpty()
      )
    }
  }

  @Test
  fun aPartlyPaidDebtSaysWhatIsLeft() {
    val person = contact("سامي", contactId(1), minute = 0)
    val owed = debt(person.entityId, 12_000, minute = 1)
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(listOf(person, owed, payment(owed.entityId, 4_000, minute = 2)))
      }
    }
    fixture.use {
      val model = model(fixture, person.entityId)
      compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
      compose.waitUntil(10_000) { model.state.value.movements.size == 2 }
      compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(hasText("باقي 80 من 120"))
      compose.onNodeWithText("باقي 80 من 120").assertIsDisplayed()
      // The Payment's row and the Debt's both keep the balance they left behind.
      compose.onNodeWithContentDescription("120 شيكل").assertExists()
    }
  }

  @Test
  fun theBalanceAfterKeepsItsSymbolSignAndDigitsInOrderOnTheArabicPage() {
    val person = contact("سامي", contactId(1), minute = 0)
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(listOf(person, debt(person.entityId, 110_000, minute = 1)))
      }
    }
    fixture.use {
      val model = model(fixture, person.entityId)
      compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) }
        }
      }
      compose.waitUntil(10_000) { model.state.value.movements.size == 1 }
      val after = hasContentDescription("1,100 شيكل")
      compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(after)
      val layouts = mutableListOf<TextLayoutResult>()
      compose.onNode(after, useUnmergedTree = true).performSemanticsAction(
          SemanticsActions.GetTextLayoutResult
      ) {
        it(layouts)
      }
      val layout = layouts.single()
      assertEquals("₪ 1,100", layout.layoutInput.text.text)
      // What MoneyText sets; Robolectric lays the unfixed text out in order too, so no glyph check.
      assertEquals(LayoutDirection.Rtl, layout.layoutInput.layoutDirection)
      assertEquals(TextDirection.Ltr, layout.layoutInput.style.textDirection)
    }
  }

  @Test
  fun theBarMenuAppearsWhenThePageLoadsInTheFrameThatFirstDrawsTheBar() {
    var state by mutableStateOf(ContactDetailState())
    compose.mainClock.autoAdvance = false
    compose.setContent {
      SadadTheme {
        WithTopBarActions {
          ContactBarActions(state, onEdit = {}, onShare = {}, onCode = {}, onArchive = {})
        }
      }
    }
    state = ContactDetailState(loaded = true)
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()
    compose.onNodeWithTag(ContactsTag.MENU).assertExists()
  }

  private fun model(fixture: TestGraph, id: String, context: Context = this.context) =
      ContactDetailViewModel(fixture.graph.contactDetailSource(), id, context).also {
        fixture.closeWithStore(it.viewModelScope)
      }

  @Test
  fun holdingADebtRevealsDeleteAndPreviewsTheRemainingBalance() {
    val person = contact("سامي", contactId(1), minute = 0)
    val old = debt(person.entityId, 7_000, id = contactId(11), minute = 1)
    val mistake = debt(person.entityId, 3_000, id = contactId(12), minute = 2)
    runBlocking { TestGraph.signedIn() }
        .use { fixture ->
          runBlocking { fixture.seedCommands(listOf(person, old, mistake)) }
          val model =
              ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
                  .also { fixture.closeWithStore(it.viewModelScope) }
          compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
          compose.waitUntil(5_000) { model.state.value.movements.size == 2 }
          compose.onNodeWithText("حذف الدين").assertDoesNotExist()
          val amount = formatShekels(Cents(3_000))
          compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(hasText(amount))
          compose.onNodeWithText(amount).performTouchInput {
            down(center)
            advanceEventTime(1_000)
            up()
          }
          compose.onNodeWithText("حذف الدين").assertDoesNotExist()
          compose.onNodeWithText(amount).performTouchInput { longClick(durationMillis = 2_100) }
          compose.onNodeWithText("حذف الدين").performClick()
          compose.waitUntil(5_000) { model.state.value.deleting?.id == mistake.entityId }
          compose.onNodeWithText("بعد الحذف: دين 70 شيكل", substring = true).assertIsDisplayed()
        }
  }

  @Test
  fun refusedContactShowsItsSavedInputsAndReasonInsteadOfMissingOrSettled() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val store = checkNotNull(fixture.graph.current.value)
      val id = runBlocking {
        val id =
            store.repository
                .addContact(
                    "إبراهيم",
                    null,
                    "عميل",
                    "ملاحظة محفوظة",
                    com.sadad.app.data.ledger.FirstDebt(com.sadad.ledger.Cents(25_800)),
                )
                .getOrThrow()
        store.outbox.settle(
            store.outbox.snapshot().map {
              com.sadad.app.data.ledger.receiptOf(
                  it.command,
                  com.sadad.ledger.ReceiptStatus.REJECTED,
                  if (it.type == com.sadad.ledger.CommandType.CONTACT_CREATE)
                      "contact_limit_reached"
                  else "dependency_rejected",
              )
            }
        )
        id
      }
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), id, context).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      compose.setContent {
        SadadTheme { WithTopBarActions { ContactDetailScreen(model, {}, {}, {}, {}) } }
      }
      compose.waitUntil(5_000) { model.state.value.syncFailure != null }
      val draft = context.getString(com.sadad.app.R.string.contacts_saved_draft)
      val reason =
          context.getString(
              com.sadad.app.R.string.contacts_sync_failed,
              "وصل المتجر إلى حد عدد الأشخاص.",
          )
      // Both notices sit in the movements list; scroll each into view before asserting it shows.
      compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(hasText(draft))
      compose.onNodeWithText(draft).assertIsDisplayed()
      compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(hasText(reason))
      compose.onNodeWithText(reason).assertIsDisplayed()
      compose.onNodeWithTag(ContactsTag.MENU).assertDoesNotExist()
      compose
          .onNodeWithText(context.getString(com.sadad.app.R.string.contacts_record_debt))
          .assertDoesNotExist()
      compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(hasText("258 ₪"))
      compose.onNodeWithText("258 ₪").assertIsDisplayed()
    }
  }

  @Test
  fun restrictedPaymentAndDeletePermissionsReplaceTheButtons() {
    val person = contact("سامي", contactId(1), minute = 0)
    runBlocking {
      TestGraph.signedIn().also { fixture ->
        fixture.seed { applyPage(pageOf(listOf(person))) }
        fixture.graph.accounts.update(STORE_A) {
          it.copy(
              installation =
                  StoredInstallation(
                      status = "active",
                      generation = 1,
                      permissions = mapOf("registerPayments" to false, "deleteContacts" to false),
                  )
          )
        }
      }
    }
        .use { fixture ->
          val model =
              ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
                  .also {
                    fixture.closeWithStore(it.viewModelScope)
                  }
          compose.setContent {
            SadadTheme {
              WithTopBarActions {
                ContactDetailScreen(
                    viewModel = model,
                    onBack = {},
                    onRecordDebt = {},
                    onRecordPayment = {},
                    onEdit = {},
                )
              }
            }
          }
          compose.waitUntil(10_000) {
            model.state.value.loaded &&
                !model.state.value.canRegisterPayments &&
                !model.state.value.canDeleteContacts
          }

          compose.onNodeWithText("اطلب من صاحب المتجر تفعيل الدفعات").assertIsDisplayed()
          compose.onNodeWithText("استلام دفعة").assertDoesNotExist()
          // Edit and the statement stay; only the delete goes with the permission.
          openMenu()
          compose.onNodeWithText("تعديل").assertIsDisplayed()
          compose.onNodeWithText("مشاركة الكشف PDF").assertIsDisplayed()
          compose.onNodeWithText("حذف").assertDoesNotExist()
        }
  }

  @Test
  fun theSettleFirstDialogDoesNotOfferRestrictedPayments() {
    val person = contact("سامي", contactId(1))
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(listOf(person, debt(person.entityId, 1000)))
        it.graph.accounts.update(STORE_A) { account ->
          account.copy(
              installation =
                  StoredInstallation(
                      "active",
                      generation = 1,
                      permissions = mapOf("registerPayments" to false),
                  )
          )
        }
      }
    }
    fixture.use {
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      compose.setContent {
        SadadTheme { WithTopBarActions { ContactDetailScreen(model, {}, {}, {}, {}) } }
      }
      compose.waitUntil(10_000) {
        model.state.value.loaded &&
            !model.state.value.canRegisterPayments &&
            model.state.value.canDeleteContacts
      }
      // Bar actions go to the holder from a SideEffect, which runs after the frame that drew them,
      // so the row needs one more recomposition before the menu exists.
      compose.waitForIdle()
      compose.waitUntil(10_000) {
        compose.onAllNodesWithTag(ContactsTag.MENU).fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithTag(ContactsTag.MENU).performClick()
      compose.onNodeWithText("حذف").performClick()
      // The bar row follows the action slot by a recomposition, and the click's state comes back a
      // frame later: without an idle wait both find the tree from before the state the test read.
      compose.waitForIdle()
      compose.waitUntil(10_000) { model.state.value.settleFirst != null }
      compose.waitForIdle()
      compose.onNodeWithText("لا يمكن حذف السجل").assertIsDisplayed()
      compose.onNodeWithText("استلام دفعة").assertDoesNotExist()
    }
  }

  @Test fun aFailedWhatsAppLaunchDoesNotSuppressTheNextLock() = failedExternalAction(share = false)

  @Test fun aFailedPdfDoesNotSuppressTheNextLock() = failedExternalAction(share = true)

  @Test
  fun aFullPaymentAcrossTwoDebtsShowsOneAmountAndSettledBalance() {
    val person = contact("سامي", contactId(1))
    val first = debt(person.entityId, 10000, minute = 1)
    val second = debt(person.entityId, 5000, minute = 2)
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(
            listOf(
                person,
                first,
                second,
                payment(first.entityId, 10000, minute = 3),
                payment(second.entityId, 5000, minute = 3),
            )
        )
      }
    }
    fixture.use {
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
      compose.waitUntil(10000) { model.state.value.loaded && model.state.value.movements.size == 3 }
      openSettled()
      timelineRow("نقدي").assertIsDisplayed()
      // One Payment row holds the whole 150; a Debt's balance after it may read the same.
      val whole = hasText("₪ 150") and hasContentDescription("دفعة +")
      compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(whole)
      compose.onNode(whole).assertIsDisplayed()
      // The hero says «مسدد» too; exact text also keeps the «المسددة» header out.
      val settledRow = hasText("مسدد") and !hasTestTag(HERO_LABEL_TAG)
      compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(settledRow)
      compose
          .onAllNodes(settledRow and hasAnyAncestor(hasTestTag(ContactsTag.MOVEMENTS)))[0]
          .assertIsDisplayed()
    }
  }

  @Test
  fun movementRowsOnAContactPageSpeakTheKindAndSign() {
    val person = contact("سامي", contactId(1), minute = 0)
    val owed = debt(person.entityId, 5_000, minute = 1)
    val paid = payment(owed.entityId, 2_000, minute = 2)
    val fixture = runBlocking {
      TestGraph.signedIn().also { it.seedCommands(listOf(person, owed, paid)) }
    }
    fixture.use {
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also { fixture.closeWithStore(it.viewModelScope) }
      compose.setContent {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
        ) {
          SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) }
        }
      }
      compose.waitUntil(10_000) { model.state.value.movements.size == 2 }
      fun assertRowHasNoDot(description: String) {
        val node = compose.onNodeWithContentDescription(description).fetchSemanticsNode()
        val texts = node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
        assertTrue("row $description text $texts", texts.none { it.contains("·") })
      }
      compose
          .onNodeWithTag(ContactsTag.MOVEMENTS)
          .performScrollToNode(hasContentDescription("دين −"))
      compose.onNodeWithContentDescription("دين −").assertIsDisplayed()
      assertRowHasNoDot("دين −")
      compose
          .onNodeWithTag(ContactsTag.MOVEMENTS)
          .performScrollToNode(hasContentDescription("دفعة +"))
      compose.onNodeWithContentDescription("دفعة +").assertIsDisplayed()
      assertRowHasNoDot("دفعة +")
      // Without a note a Debt says «بدون بيان», so «دين» is only the balance after it.
      for ((circle, title) in listOf("دين −" to "بدون بيان", "دفعة +" to "دفعة")) {
        compose
            .onNodeWithTag(ContactsTag.MOVEMENTS)
            .performScrollToNode(hasContentDescription(circle))
        compose
            .onNodeWithContentDescription(circle)
            .assertTextContains(title)
            .assertTextContains("دين")
      }
    }
  }

  @Test
  fun aSuppliersRowsSignLikeACustomersAndSpeakTheirKind() {
    val person = contact("مورد", contactId(1))
    val owing = debt(person.entityId, 2000, direction = Direction.PAYABLE, minute = 1)
    val paid = payment(owing.entityId, 1000, minute = 2)
    val fixture = runBlocking {
      TestGraph.signedIn().also { it.seedCommands(listOf(person, owing, paid)) }
    }
    fixture.use {
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
      compose.waitUntil(10_000) { model.state.value.movements.size == 2 }
      // What the store holds for them is «رصيد», and keeps its «+».
      compose.onNodeWithTag(HERO_LABEL_TAG).assertTextEquals("رصيد")
      compose.onNodeWithTag(HERO_FIGURE_TAG).assertTextEquals("₪ +10")
      // A supplier's Debt is − and a payment to them is +, as for a customer, under the plain type
      // word.
      compose
          .onNodeWithTag(ContactsTag.MOVEMENTS)
          .performScrollToNode(hasContentDescription("دين −"))
      compose.onNodeWithContentDescription("دين −").assertIsDisplayed()
      compose
          .onNodeWithTag(ContactsTag.MOVEMENTS)
          .performScrollToNode(hasContentDescription("دفعة +"))
      compose.onNodeWithContentDescription("دفعة +").assertIsDisplayed()
      for (word in listOf("دفع للمورد", "بضاعة بالدين")) {
        compose
            .onAllNodes(hasText(word) and hasAnyAncestor(hasTestTag(ContactsTag.MOVEMENTS)))
            .assertCountEquals(0)
      }
    }
  }

  @Test
  fun aSuccessfulWhatsAppLaunchSkipsExactlyOneLock() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    var launched: Intent? = null
    val context =
        object : ContextWrapper(base) {
          override fun startActivity(intent: Intent) {
            launched = intent
          }
        }
    // 972 was chosen on purpose, so the reminder asks nothing.
    val person = contact("سامي", contactId(1), phone = "0599123456", whatsappCode = "972")
    val fixture = runBlocking { TestGraph.signedIn().also { it.seedCommands(listOf(person)) } }
    fixture.use {
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val lock = AppLock.get(base)
      lock.appStarted()
      lock.markUnlocked()
      compose.setContent {
        CompositionLocalProvider(LocalContext provides context) {
          SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) }
        }
      }
      compose.waitUntil(10_000) { model.state.value.loaded }
      compose.onNodeWithText("تذكير واتساب").performClick()
      assertEquals("https://wa.me/972599123456", launched?.dataString)
      leaveAndReturn(lock)
      assertFalse(lock.locked.value)
      leaveAndReturn(lock)
      assertTrue(lock.locked.value)
    }
  }

  @Test
  fun theSettledSectionStartsClosedAndATapOpensAndClosesIt() {
    val person = contact("سامي", contactId(1), minute = 0)
    val paidOff = debt(person.entityId, 7_000, id = contactId(11), minute = 1)
    val paid = payment(paidOff.entityId, 7_000, id = contactId(12), minute = 2)
    // The same month as the settled rows: both lists then draw that month's header.
    val open = debt(person.entityId, 3_000, id = contactId(13), minute = 3)
    val fixture = runBlocking {
      TestGraph.signedIn().also { it.seedCommands(listOf(person, paidOff, paid, open)) }
    }
    fixture.use {
      val model = model(fixture, person.entityId)
      compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
      compose.waitUntil(10_000) { model.state.value.settledCount == 2 }
      compose
          .onNodeWithTag(ContactsTag.MOVEMENTS)
          .performScrollToNode(hasTestTag(ContactsTag.SETTLED))
      val head = compose.onNodeWithTag(ContactsTag.SETTLED)
      head.assertTextContains("المسددة (2)")
      head.assert(hasStateDescription("مغلقة"))
      compose.onAllNodes(hasStateDescription("ضمن المسددة")).assertCountEquals(0)

      head.performClick()
      compose.waitForIdle()
      head.assert(hasStateDescription("مفتوحة"))
      compose
          .onNodeWithTag(ContactsTag.MOVEMENTS)
          .performScrollToNode(hasStateDescription("ضمن المسددة"))
      compose.onAllNodes(hasStateDescription("ضمن المسددة"))[0].assertIsDisplayed()

      compose
          .onNodeWithTag(ContactsTag.MOVEMENTS)
          .performScrollToNode(hasTestTag(ContactsTag.SETTLED))
      head.performClick()
      compose.waitForIdle()
      head.assert(hasStateDescription("مغلقة"))
      compose.onAllNodes(hasStateDescription("ضمن المسددة")).assertCountEquals(0)
    }
  }

  @Test
  fun aPageWithOnlySettledItemsSaysNothingIsOpen() {
    val person = contact("سامي", contactId(1), minute = 0)
    val paidOff = debt(person.entityId, 7_000, minute = 1)
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(listOf(person, paidOff, payment(paidOff.entityId, 7_000, minute = 2)))
      }
    }
    fixture.use {
      val model = model(fixture, person.entityId)
      compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
      compose.waitUntil(10_000) { model.state.value.settledCount == 2 }
      compose.onNodeWithTag(HERO_LABEL_TAG).assertTextEquals("مسدد")
      compose
          .onNodeWithTag(ContactsTag.MOVEMENTS)
          .performScrollToNode(hasTestTag(ContactsTag.SETTLED))
      compose.onNodeWithText("لا يوجد شيء مفتوح.").assertIsDisplayed()
      compose.onNodeWithText("لا توجد حركات لهذا الشخص").assertDoesNotExist()
    }
  }

  @Test
  fun theHeaderShowsThePhoneOnceAndTheNoteAndNeverCallsACustomerOne() {
    val person = contact("سامي", contactId(1), phone = "0599123456", note = "جار المحل")
    showPage(person) {
      compose.onAllNodes(hasText("0599123456")).assertCountEquals(1)
      compose.onNodeWithText("جار المحل").assertIsDisplayed()
      compose.onNodeWithText("اتصال").assertIsDisplayed()
      compose.onNodeWithText("تذكير واتساب").assertIsDisplayed()
      compose.onNodeWithText("زبون", substring = true).assertDoesNotExist()
      compose.onNodeWithText("مورد").assertDoesNotExist()
      compose.onNodeWithText("التصنيف").assertDoesNotExist()
    }
  }

  @Test
  fun aSupplierWithoutPhoneOrNoteShowsTheirKindAndNoCallButton() {
    val person = contact("مخبز", contactId(1), kind = ContactKind.SUPPLIER)
    showPage(person) {
      compose.onNodeWithText("مورد").assertIsDisplayed()
      compose.onNodeWithText("اتصال").assertDoesNotExist()
      compose.onNodeWithText("تذكير واتساب").assertIsDisplayed()
      compose.onNodeWithText("ملاحظات", substring = true).assertDoesNotExist()
      compose.onNodeWithText("لم يُضف", substring = true).assertDoesNotExist()
    }
  }

  @Test
  fun theMenuHoldsEditShareAndDeleteAndTheListHasNoSortControl() {
    var edited = false
    showPage(contact("سامي", contactId(1)), onEdit = { edited = true }) {
      compose.onNodeWithText("الحركات").assertExists()
      compose.onNodeWithText("الأحدث أولًا").assertDoesNotExist()
      compose.onNodeWithText("الرصيد بعد كل حركة").assertDoesNotExist()
      compose.onNodeWithContentDescription("تعديل").assertDoesNotExist()
      openMenu()
      compose.onNodeWithText("مشاركة الكشف PDF").assertIsDisplayed()
      compose.onNodeWithText("حذف").assertIsDisplayed()
      compose.onNodeWithText("رمز واتساب: 970").assertIsDisplayed()
      compose.onNodeWithText("تعديل").performClick()
      assertTrue(edited)
    }
  }

  @Test
  fun theFirstReminderAsksWhichCodeThenOpensWhatsApp() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    var launched: Intent? = null
    val context =
        object : ContextWrapper(base) {
          override fun startActivity(intent: Intent) {
            launched = intent
          }
        }
    val person = contact("سامي", contactId(1), phone = "0599123456")
    val fixture = runBlocking { TestGraph.signedIn().also { it.seedCommands(listOf(person)) } }
    fixture.use {
      val model = model(fixture, person.entityId)
      compose.setContent {
        CompositionLocalProvider(LocalContext provides context) {
          SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) }
        }
      }
      compose.waitUntil(10_000) { model.state.value.loaded }
      compose.onNodeWithText("تذكير واتساب").performClick()
      compose.waitUntil(10_000) { model.state.value.codeQuestion != null }
      assertNull(launched)

      compose.onNodeWithText("970", substring = true).performClick()
      compose.waitUntil(10_000) { launched != null }
      assertEquals("https://wa.me/970599123456", launched?.dataString)
    }
  }

  @Test
  fun aReminderSaysWhatThePersonOwes() {
    val person = contact("سامي", contactId(1), phone = "0599123456", whatsappCode = "972")
    val launched = reminderFor(listOf(person, debt(person.entityId, 7_000, minute = 1)))
    assertEquals("https://wa.me/972599123456", launched.dataString?.substringBefore('?'))
    val text = launched.data?.getQueryParameter("text").orEmpty()
    assertTrue(text, text.startsWith("مرحبًا سامي، معك "))
    assertTrue(text, text.endsWith(". تذكير ودّي: عليك دين ₪ 70."))
  }

  @Test
  fun aReminderThatFirstAsksForTheCodeSaysTheSame() {
    val person = contact("هدى", contactId(1), phone = "0599123456")
    val launched = reminderFor(listOf(person, debt(person.entityId, 7_000, minute = 1)))
    assertEquals("https://wa.me/970599123456", launched.dataString?.substringBefore('?'))
    val text = launched.data?.getQueryParameter("text").orEmpty()
    assertTrue(text, text.endsWith(". تذكير ودّي: عليك دين ₪ 70."))
  }

  @Test
  fun aPersonInCreditGetsNoReminderText() {
    val person = contact("سامي", contactId(1), phone = "0599123456", whatsappCode = "972")
    val launched = reminderFor(listOf(person, creditDebt(person.entityId, 2_000, minute = 1)))
    assertEquals("https://wa.me/972599123456", launched.dataString)
  }

  /** Taps «تذكير واتساب» for the first of [commands], answering 970 when it asks for a code. */
  private fun reminderFor(commands: List<LedgerCommand>): Intent {
    var launched: Intent? = null
    val context =
        object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
          override fun startActivity(intent: Intent) {
            launched = intent
          }
        }
    val fixture = runBlocking { TestGraph.signedIn().also { it.seedCommands(commands) } }
    fixture.use {
      val model = model(fixture, commands.first().entityId)
      compose.setContent {
        CompositionLocalProvider(LocalContext provides context) {
          SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) }
        }
      }
      compose.waitUntil(10_000) {
        with(model.state.value) { balance > Cents.ZERO || payable > Cents.ZERO }
      }
      compose.onNodeWithText("تذكير واتساب").performClick()
      compose.waitUntil(10_000) { launched != null || model.state.value.codeQuestion != null }
      if (launched == null) {
        compose.onNodeWithText("970", substring = true).performClick()
        compose.waitUntil(10_000) { launched != null }
      }
    }
    return checkNotNull(launched)
  }

  @Test
  fun aDaysHeadingStandsBetweenTheMovementsTitleAndItsRows() {
    val person = contact("سامي", contactId(1), minute = 0)
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(listOf(person, debt(person.entityId, 7_000, minute = 1)))
      }
    }
    fixture.use {
      val model = model(fixture, person.entityId)
      compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
      compose.waitUntil(10_000) { model.state.value.movements.size == 1 }
      val day = formatDayMonthAndOtherYear(model.state.value.timeline.single().day)
      compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(hasText(day))
      val title = compose.onNodeWithText("الحركات").getUnclippedBoundsInRoot()
      val heading = compose.onNodeWithText(day).getUnclippedBoundsInRoot()
      assertTrue("$title $heading", heading.top >= title.bottom)
    }
  }

  @Test
  fun todayAndYesterdayAreNamedByTheClocksDay() {
    val person = contact("سامي", contactId(1), minute = 0)
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(
            listOf(
                person,
                debt(person.entityId, 7_000, id = contactId(11), minute = 1),
                debt(person.entityId, 2_000, id = contactId(12), minute = 1_441),
            )
        )
      }
    }
    fixture.use {
      val model =
          ContactDetailViewModel(
                  fixture.graph.contactDetailSource(),
                  person.entityId,
                  context,
                  clock = Clock.fixed(Events.at(1_441), ZoneId.systemDefault()),
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
      compose.waitUntil(10_000) { model.state.value.movements.size == 2 }
      for (title in listOf("اليوم", "أمس")) {
        compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(hasText(title))
        compose.onNodeWithText(title).assertIsDisplayed()
      }
    }
  }

  @Test
  fun aPageStillLoadingShowsNoBalanceAndNeverSaysThereAreNoMovements() {
    runBlocking { TestGraph.signedIn() }
        .use { fixture ->
          val real = fixture.graph.contactDetailSource()
          val never =
              object : ContactDetailSource by real {
                override fun records(contactId: String) = emptyFlow<ContactRecords?>()
              }
          val model =
              ContactDetailViewModel(never, contactId(1), context).also {
                fixture.closeWithStore(it.viewModelScope)
              }
          compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
          compose.waitForIdle()
          compose.onAllNodesWithTag(ContactsTag.MOVEMENTS).assertCountEquals(0)
          compose.onAllNodesWithText("لا توجد حركات لهذا الشخص").assertCountEquals(0)
        }
  }

  @Test
  fun aPaidDebtSaysWhyItStaysOnlyOnceItsDeleteIsTried() {
    val person = contact("سامي", contactId(1), minute = 0)
    val owed = debt(person.entityId, 12_000, minute = 1)
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(listOf(person, owed, payment(owed.entityId, 4_000, minute = 2)))
      }
    }
    fixture.use {
      val model = model(fixture, person.entityId)
      compose.setContent { SadadTheme { ContactDetailScreen(model, {}, {}, {}, {}) } }
      compose.waitUntil(10_000) { model.state.value.movements.size == 2 }
      val reason = context.getString(R.string.contacts_delete_debt_paid)
      compose.onNodeWithTag(ContactsTag.MOVEMENTS).performScrollToNode(hasText("باقي 80 من 120"))
      compose.onNodeWithText(reason).assertDoesNotExist()
      // A tap does nothing here, so the row offers only the hold.
      compose
          .onNodeWithText("باقي 80 من 120")
          .assertHasNoClickAction()
          .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
      compose.onNodeWithText("باقي 80 من 120").performTouchInput {
        longClick(durationMillis = 2_100)
      }
      compose.onNodeWithText("حذف الدين").performClick()
      compose.waitUntil(5_000) { model.state.value.error == reason }
      assertEquals(null, model.state.value.deleting)
    }
  }

  private fun showPage(person: LedgerCommand, onEdit: () -> Unit = {}, check: () -> Unit) {
    val fixture = runBlocking { TestGraph.signedIn().also { it.seedCommands(listOf(person)) } }
    fixture.use {
      val model = model(fixture, person.entityId)
      compose.setContent {
        SadadTheme { WithTopBarActions { ContactDetailScreen(model, {}, {}, {}, onEdit) } }
      }
      compose.waitUntil(10_000) { model.state.value.loaded }
      check()
    }
  }

  /** The bar draws its actions a recomposition after the page loads. */
  private fun openMenu() {
    compose.waitForIdle()
    compose.waitUntil(10_000) {
      compose.onAllNodesWithTag(ContactsTag.MENU).fetchSemanticsNodes().isNotEmpty()
    }
    compose.onNodeWithTag(ContactsTag.MENU).performClick()
    compose.waitForIdle()
  }

  private fun openSettled() {
    compose
        .onNodeWithTag(ContactsTag.MOVEMENTS)
        .performScrollToNode(hasTestTag(ContactsTag.SETTLED))
    compose.onNodeWithTag(ContactsTag.SETTLED).performClick()
    compose.waitForIdle()
  }

  /** A row of the timeline whose text holds [text], scrolled into view. */
  private fun timelineRow(text: String) =
      compose
          .onNodeWithTag(ContactsTag.MOVEMENTS)
          .performScrollToNode(hasText(text, substring = true))
          .let {
            compose.onNode(
                hasText(text, substring = true) and
                    hasAnyAncestor(hasTestTag(ContactsTag.MOVEMENTS)) and
                    !hasTestTag(HERO_LABEL_TAG)
            )
          }

  private fun leaveAndReturn(lock: AppLock) {
    lock.appStopped()
    ShadowSystemClock.advanceBy(Duration.ofSeconds(61))
    lock.appStarted()
  }

  private fun failedExternalAction(share: Boolean) {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val blockedCache = File.createTempFile("blocked-exports-", ".tmp", base.cacheDir)
    val context =
        object : ContextWrapper(base) {
          override fun getCacheDir(): File = blockedCache

          override fun startActivity(intent: Intent) {
            throw ActivityNotFoundException("No external app")
          }
        }
    // 972 was chosen on purpose, so the reminder asks nothing.
    val person = contact("سامي", contactId(1), phone = "0599123456", whatsappCode = "972")
    val fixture = runBlocking { TestGraph.signedIn().also { it.seedCommands(listOf(person)) } }
    fixture.use {
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val lock = AppLock.get(base)
      lock.appStarted()
      lock.markUnlocked()
      compose.setContent {
        CompositionLocalProvider(LocalContext provides context) {
          SadadTheme { WithTopBarActions { ContactDetailScreen(model, {}, {}, {}, {}) } }
        }
      }
      compose.waitUntil(10_000) { model.state.value.loaded }
      if (share) {
        openMenu()
        compose.onNodeWithText("مشاركة الكشف PDF").performClick()
      } else {
        compose.onNodeWithText("تذكير واتساب").performClick()
      }
      compose.waitUntil(10_000) { model.state.value.error != null }
      lock.appStopped()
      ShadowSystemClock.advanceBy(Duration.ofSeconds(61))
      lock.appStarted()
      assertTrue("A failed external action must not bypass the next PIN", lock.locked.value)
    }
    blockedCache.delete()
  }
}
