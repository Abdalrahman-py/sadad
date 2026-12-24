package com.sadad.app.feature.contactform

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.R
import com.sadad.app.data.ledger.FirstDebt
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.contactpicker.PickedContact
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
import com.sadad.ledger.CommandType
import com.sadad.ledger.ContactCreate
import com.sadad.ledger.ContactKind
import com.sadad.ledger.ContactUpdate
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

@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class ContactFormScreenTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun savingAtTheBottomBringsTheInvalidPhoneAndItsMessageIntoView() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model = fixture.model()
      model.onNameChange("إبراهيم")
      model.onPhoneChange("123")
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      repeat(2) {
        compose.onNodeWithText(context.getString(R.string.contactform_save_only)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(checkNotNull(model.state.value.phoneError)).assertIsDisplayed()
        compose.onNodeWithText("123").assertIsDisplayed()
        compose
            .onNode(hasText(context.getString(R.string.contactform_phone)) and hasSetTextAction())
            .assertIsFocused()
      }
    }
  }

  @Test
  fun savingAtTheBottomRevealsTheMissingName() {
    assertSaveReveals(
        configure = { it.onNameChange("") },
        fieldLabel = R.string.contactform_name,
        error = { it.nameError },
    )
  }

  private fun assertSaveReveals(
      configure: (ContactFormViewModel) -> Unit,
      fieldLabel: Int,
      error: (ContactFormState) -> String?,
  ) {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model = fixture.model()
      model.onNameChange("إبراهيم")
      configure(model)
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose.onNodeWithText(context.getString(R.string.contactform_save_only)).performClick()
      compose.waitForIdle()
      compose.onNodeWithText(checkNotNull(error(model.state.value))).assertIsDisplayed()
      compose
          .onNode(hasText(context.getString(fieldLabel)) and hasSetTextAction())
          .assertIsFocused()
      runBlocking {
        assertTrue(checkNotNull(fixture.graph.current.value).outbox.snapshot().isEmpty())
      }
    }
  }

  @Test
  fun dismissingTheDuplicateDialogReturnsToThePhoneAndItsError() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      runBlocking {
        checkNotNull(fixture.graph.current.value)
            .repository
            .addContact("شخص موجود", "0599123456", null, null, null)
            .getOrThrow()
      }
      val model = fixture.model()
      model.onNameChange("إبراهيم")
      model.onPhoneChange("0599123456")
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose.waitForIdle()
      compose.onNodeWithText(context.getString(R.string.contactform_save_only)).performClick()
      compose.waitUntil(5_000) { model.state.value.duplicate != null }
      compose
          .onNodeWithText(context.getString(R.string.contactform_back_to_edit))
          .performSemanticsAction(SemanticsActions.OnClick) { it() }
      compose.waitForIdle()
      compose.onNodeWithText(checkNotNull(model.state.value.phoneError)).assertIsDisplayed()
      compose
          .onNode(hasText(context.getString(R.string.contactform_phone)) and hasSetTextAction())
          .assertIsFocused()
    }
  }

  private fun TestGraph.model(contactId: String? = null): ContactFormViewModel {
    val scope = checkNotNull(graph.current.value) { "the fixture has no open store" }
    return ContactFormViewModel(
        scope.repository,
        scope.personLedger,
        STORE_A,
        context,
        SavedStateHandle(),
        contactId,
    )
  }

  @Test
  fun addModeShowsTheContactsCardTheFormCardAndBothSavesWithNoKindOrDetails() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model = fixture.model()
      compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          SadadTheme { ContactFormScreen(model) }
        }
      }
      compose.waitForIdle()
      compose
          .onNodeWithText(context.getString(R.string.contactform_pick_contacts))
          .assertIsDisplayed()
      compose.onNodeWithText("الاسم ورقم الهاتف يساعدان على وضوح الكشوفات").assertDoesNotExist()
      compose
          .onNodeWithText(context.getString(R.string.contactform_name))
          .performScrollTo()
          .assertIsDisplayed()
      compose
          .onNodeWithText(context.getString(R.string.contactform_phone))
          .performScrollTo()
          .assertIsDisplayed()
      compose.onNodeWithText(context.getString(R.string.contactform_save_only)).assertIsDisplayed()
      compose
          .onNodeWithText(context.getString(R.string.contactform_save_record))
          .assertIsDisplayed()
      // In RTL the filled «حفظ» sits on the right, the secondary «حفظ وتسجيل دين» on its left.
      val save = compose.onNodeWithText(context.getString(R.string.contactform_save_only))
      val record = compose.onNodeWithText(context.getString(R.string.contactform_save_record))
      assertTrue(
          save.fetchSemanticsNode().boundsInRoot.left >
              record.fetchSemanticsNode().boundsInRoot.left
      )
      assertDetailsAbsent()
    }
  }

  @Test
  fun addModeFocusesTheNameField() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model = fixture.model()
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose.waitForIdle()
      compose
          .onNode(hasText(context.getString(R.string.contactform_name)) and hasSetTextAction())
          .assertIsFocused()
    }
  }

  @Test
  fun theCountryCodeSitsPhysicallyLeftInsideThePhoneField() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model = fixture.model()
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose.waitForIdle()
      val prefix =
          compose
              .onNodeWithContentDescription(
                  "${context.getString(R.string.contactform_prefix)} +970"
              )
              .fetchSemanticsNode()
              .boundsInRoot
      val field =
          compose
              .onNode(hasText(context.getString(R.string.contactform_phone)) and hasSetTextAction())
              .fetchSemanticsNode()
              .boundsInRoot
      assertTrue(prefix.left >= field.left && prefix.right <= field.right)
      assertTrue(prefix.center.x < field.center.x)
    }
  }

  @Test
  fun onlyTheEditFormShowsTheSupplierSwitchAndSavingKeepsHiddenDetails() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val customCategory = "جار"
      val hiddenNote = "يدفع آخر الشهر"
      var existing: String? = null
      runBlocking {
        fixture.seed {
          existing = addContact("نمر", null, customCategory, hiddenNote, null).getOrThrow()
        }
        fixture.settleAll()
      }

      val model = fixture.model(contactId = existing)
      compose.setContent { WithSuppliers(true) { ContactFormScreen(model) } }
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.name == "نمر" }
      compose.waitForIdle()
      compose.onNodeWithText("تفاصيل أكثر").assertDoesNotExist()
      compose
          .onNodeWithText(context.getString(R.string.contactform_kind_customer))
          .assertDoesNotExist()
      compose.onNodeWithText(hiddenNote).assertDoesNotExist()
      compose
          .onNodeWithText(context.getString(R.string.contactform_kind_supplier))
          .assertIsDisplayed()
          .performClick()
      compose.waitForIdle()
      assertEquals(ContactKind.SUPPLIER, model.state.value.kind)
      compose.onNodeWithText(context.getString(R.string.contactform_save_edit)).performClick()
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.savedContactId != null }
      val update = runBlocking {
        checkNotNull(fixture.graph.current.value)
            .outbox
            .snapshot()
            .single { it.type == CommandType.CONTACT_UPDATE }
            .command
            .payload() as ContactUpdate
      }
      assertEquals(customCategory, update.category)
      assertEquals(hiddenNote, update.note)
      assertEquals(ContactKind.SUPPLIER, update.kind)
    }
  }

  @Test
  fun withSuppliersOffASupplierHasNoSwitchAndSavingKeepsTheKind() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var existing: String? = null
      runBlocking {
        fixture.seed {
          existing = addContact("نمر", null, null, null, null, ContactKind.SUPPLIER).getOrThrow()
        }
        fixture.settleAll()
      }

      val model = fixture.model(contactId = existing)
      compose.setContent { WithSuppliers(false) { ContactFormScreen(model) } }
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.name == "نمر" }
      compose
          .onNodeWithText(context.getString(R.string.contactform_kind_supplier))
          .assertDoesNotExist()
      compose.onNodeWithText(context.getString(R.string.contactform_save_edit)).performClick()
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.savedContactId != null }
      val update = runBlocking {
        checkNotNull(fixture.graph.current.value)
            .outbox
            .snapshot()
            .single { it.type == CommandType.CONTACT_UPDATE }
            .command
            .payload() as ContactUpdate
      }
      assertEquals(ContactKind.SUPPLIER, update.kind)
    }
  }

  @Composable
  private fun WithSuppliers(on: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSuppliers provides on) { SadadTheme { content() } }
  }

  private fun assertDetailsAbsent() {
    listOf("تفاصيل أكثر", "زبون", "مورد", "التصنيف", "ملاحظات").forEach {
      compose.onNodeWithText(it).assertDoesNotExist()
    }
  }

  @Test
  fun savingWithOnlyANameStillSaves() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var opened: String? = null
      val model = fixture.model()
      model.onNameChange("سامي")
      compose.setContent {
        SadadTheme { ContactFormScreen(model, onOpenContact = { opened = it }) }
      }
      compose.waitForIdle()
      compose.onNodeWithText(context.getString(R.string.contactform_save_only)).performClick()
      compose.waitUntil(timeoutMillis = 10_000) { opened != null }
      val create = runBlocking {
        checkNotNull(fixture.graph.current.value)
            .outbox
            .snapshot()
            .single { it.type == CommandType.CONTACT_CREATE }
            .command
            .payload() as ContactCreate
      }
      assertTrue(create.phone.isNullOrBlank())
      assertEquals(ContactKind.CUSTOMER, create.kind)
      assertEquals("عميل", create.category)
    }
  }

  @Test
  fun aPersonWithAnOpenDebtHasTheSwitchOffLimitsAndSaysWhy() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var existing: String? = null
      runBlocking {
        fixture.seed {
          existing = addContact("نمر", null, null, null, FirstDebt(Cents(4_000))).getOrThrow()
        }
        fixture.settleAll()
      }
      val model = fixture.model(contactId = existing)
      compose.setContent { WithSuppliers(true) { ContactFormScreen(model) } }
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.kindLocked }
      compose.waitForIdle()

      compose
          .onNodeWithText("لا يتغير النوع حتى يصبح الحساب مسددًا.")
          .performScrollTo()
          .assertIsDisplayed()
      compose.onNode(isToggleable()).assertIsNotEnabled().assertIsOff()
    }
  }

  @Test
  fun editingASupplierShowsTheSwitchOn() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var existing: String? = null
      runBlocking {
        fixture.seed {
          existing = addContact("نمر", null, null, null, null, ContactKind.SUPPLIER).getOrThrow()
        }
        fixture.settleAll()
      }
      val model = fixture.model(contactId = existing)
      compose.setContent { WithSuppliers(true) { ContactFormScreen(model) } }
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.name == "نمر" }
      compose.waitForIdle()
      compose
          .onNodeWithText(context.getString(R.string.contactform_kind_supplier))
          .assertIsDisplayed()
      assertEquals(ContactKind.SUPPLIER, model.state.value.kind)
      compose.onNodeWithText(context.getString(R.string.contactform_kind_supplier)).performClick()
      compose.waitForIdle()
      assertEquals(ContactKind.CUSTOMER, model.state.value.kind)
    }
  }

  @Test
  fun theChosenPrefixComesFromTheMenuInsideThePhoneField() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model = fixture.model()
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose
          .onNodeWithContentDescription("${context.getString(R.string.contactform_prefix)} +970")
          .performScrollTo()
          .performClick()
      compose.onNodeWithText(context.getString(R.string.contactform_prefix_972)).performClick()
      compose.waitForIdle()
      assertEquals("972", model.state.value.prefix)
    }
  }

  @Test
  fun savingAndRecordingEndsOnTheQuickAddInsteadOfThePersonsPage() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var recorded: String? = null
      var opened = 0
      val model = fixture.model()
      model.onNameChange("سامي")
      model.onPhoneChange("0599123456")
      compose.setContent {
        SadadTheme {
          ContactFormScreen(
              model,
              onOpenContact = { opened += 1 },
              onRecord = { recorded = it },
          )
        }
      }
      compose.waitForIdle()
      compose.onNodeWithText(context.getString(R.string.contactform_save_record)).performClick()
      compose.waitUntil(timeoutMillis = 10_000) { recorded != null }
      assertEquals(0, opened)
      assertTrue(model.state.value.record)
    }
  }

  @Test
  fun savingOnlyEndsOnThePersonsPage() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var opened: String? = null
      var recorded = 0
      val model = fixture.model()
      model.onNameChange("سامي")
      model.onPhoneChange("0599123456")
      compose.setContent {
        SadadTheme {
          ContactFormScreen(
              model,
              onOpenContact = { opened = it },
              onRecord = { recorded += 1 },
          )
        }
      }
      compose.waitForIdle()
      compose.onNodeWithText(context.getString(R.string.contactform_save_only)).performClick()
      compose.waitUntil(timeoutMillis = 10_000) { opened != null }
      assertEquals(0, recorded)
    }
  }

  @Test
  fun aPickedExistingPersonOpensItsPage() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var opened: String? = null
      var trashed = false
      var delivered = 0
      compose.setContent {
        SadadTheme {
          ContactFormScreen(
              fixture.model(),
              picked = PickedContact.Existing("p5"),
              onPickDelivered = { delivered += 1 },
              onOpenContact = { opened = it },
              onOpenTrash = { trashed = true },
          )
        }
      }
      compose.waitUntil(timeoutMillis = 10_000) { opened != null && delivered == 1 }
      assertEquals("p5", opened)
      assertFalse(trashed)
    }
  }

  @Test
  fun aPickedArchivedPersonOpensTheTrash() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var opened: String? = null
      var trashed = false
      compose.setContent {
        SadadTheme {
          ContactFormScreen(
              fixture.model(),
              picked = PickedContact.Archived("p9"),
              onPickDelivered = {},
              onOpenContact = { opened = it },
              onOpenTrash = { trashed = true },
          )
        }
      }
      compose.waitUntil(timeoutMillis = 10_000) { trashed }
      assertTrue(trashed)
      assertNull(opened)
    }
  }

  @Test
  fun theContactsButtonShowsOnAdd() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model = fixture.model()
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose
          .onNodeWithText(context.getString(R.string.contactform_pick_contacts))
          .assertIsDisplayed()
    }
  }

  @Test
  fun theContactsButtonIsAbsentOnEdit() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var existing: String? = null
      runBlocking {
        fixture.seed { existing = addContact("نمر", null, null, null, null).getOrThrow() }
        fixture.settleAll()
      }

      val model = fixture.model(contactId = existing)
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose
          .onNodeWithText(context.getString(R.string.contactform_pick_contacts))
          .assertDoesNotExist()
    }
  }
}
