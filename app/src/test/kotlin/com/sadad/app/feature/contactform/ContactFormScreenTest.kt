package com.sadad.app.feature.contactform

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.speech.RecognizerIntent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.R
import com.sadad.app.data.ledger.LedgerRepository
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.contactpicker.PickedContact
import com.sadad.app.feature.lock.AppLock
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.CommandType
import com.sadad.ledger.ContactCreate
import com.sadad.ledger.ContactKind
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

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
  fun addModeShowsNameAndPhoneAndBothSavesWithTheRestBehindMoreDetails() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model = fixture.model()
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose.waitForIdle()
      compose
          .onNodeWithText(context.getString(R.string.contactform_name))
          .performScrollTo()
          .assertIsDisplayed()
      compose
          .onNodeWithText(context.getString(R.string.contactform_phone))
          .performScrollTo()
          .assertIsDisplayed()
      compose
          .onNodeWithText(context.getString(R.string.contactform_save_record))
          .assertIsDisplayed()
      compose.onNodeWithText(context.getString(R.string.contactform_save_only)).assertIsDisplayed()
      assertDetailsShown(false)
      compose
          .onNodeWithText(context.getString(R.string.contactform_more_details))
          .performScrollTo()
          .performClick()
      compose.waitForIdle()
      assertDetailsShown(true)
    }
  }

  private fun assertDetailsShown(shown: Boolean) {
    listOf(
            R.string.contactform_kind_customer,
            R.string.contactform_kind_supplier,
            R.string.contactform_category,
            R.string.contactform_note,
        )
        .forEach {
          val node = compose.onNodeWithText(context.getString(it))
          if (shown) node.performScrollTo().assertIsDisplayed() else node.assertDoesNotExist()
        }
  }

  @Test
  fun editingAPersonWithANoteOpensWithTheDetailsExpanded() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var existing: String? = null
      runBlocking {
        fixture.seed {
          existing = addContact("نمر", null, null, "يدفع آخر الشهر", null).getOrThrow()
        }
        fixture.settleAll()
      }

      val model = fixture.model(contactId = existing)
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.note.isNotBlank() }
      compose.waitForIdle()
      assertDetailsShown(true)
      compose.onNodeWithText("يدفع آخر الشهر").performScrollTo().assertIsDisplayed()
      compose.onNodeWithText(context.getString(R.string.contactform_save_edit)).assertIsDisplayed()
      compose.onNodeWithText(context.getString(R.string.contactform_save_only)).assertDoesNotExist()
      compose
          .onNodeWithText(context.getString(R.string.contactform_save_record))
          .assertDoesNotExist()
    }
  }

  @Test
  fun editingAPersonWithoutDetailsOpensCollapsed() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var existing: String? = null
      runBlocking {
        fixture.seed { existing = addContact("نمر", null, null, null, null).getOrThrow() }
        fixture.settleAll()
      }

      val model = fixture.model(contactId = existing)
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.name == "نمر" }
      compose.waitForIdle()
      assertDetailsShown(false)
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
      assertEquals(generalCategories(ContactKind.CUSTOMER, context).first(), create.category)
    }
  }

  @Test
  fun editingASupplierOpensWithTheDetailsExpanded() {
    assertEditOpensExpanded { addContact("نمر", null, null, null, null, ContactKind.SUPPLIER) }
  }

  @Test
  fun editingAPersonWithAChosenCategoryOpensWithTheDetailsExpanded() {
    assertEditOpensExpanded {
      addContact("نمر", null, generalCategories(ContactKind.CUSTOMER, context)[2], null, null)
    }
  }

  private fun assertEditOpensExpanded(add: suspend LedgerRepository.() -> Result<String>) {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var existing: String? = null
      runBlocking {
        fixture.seed { existing = add().getOrThrow() }
        fixture.settleAll()
      }
      val model = fixture.model(contactId = existing)
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.name == "نمر" }
      compose.waitForIdle()
      // «مورد» is both a kind segment and a supplier chip, so the note label stands in.
      compose
          .onNodeWithText(context.getString(R.string.contactform_note))
          .performScrollTo()
          .assertIsDisplayed()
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
          .performSemanticsAction(SemanticsActions.OnClick) { it() }
      compose
          .onNodeWithText(context.getString(R.string.contactform_prefix_972))
          .performSemanticsAction(SemanticsActions.OnClick) { it() }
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
  fun cancellingAMicrophonePressDoesNotSkipTheNextLock() {
    withVoiceForm { lock ->
      compose
          .onNodeWithContentDescription(context.getString(R.string.voice_draft))
          .performTouchInput {
            down(center)
            cancel()
          }

      leaveAndReturn(lock)

      assertTrue(lock.locked.value)
    }
  }

  @Test
  fun accessibilityVoiceLaunchSkipsExactlyOneLock() {
    withVoiceForm { lock ->
      compose
          .onNodeWithContentDescription(context.getString(R.string.voice_draft))
          .performSemanticsAction(SemanticsActions.OnClick) { it() }

      leaveAndReturn(lock)
      assertFalse(lock.locked.value)

      leaveAndReturn(lock)
      assertTrue(lock.locked.value)
    }
  }

  /** The voice button lives under «تفاصيل أكثر», next to the note it fills. */
  private fun withVoiceForm(check: (AppLock) -> Unit) {
    val recognizer =
        ResolveInfo().apply {
          activityInfo =
              ActivityInfo().apply {
                packageName = "test.speech"
                name = "test.speech.Recognizer"
              }
        }
    shadowOf(context.packageManager)
        .addResolveInfoForIntent(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH),
            recognizer,
        )
    val lock = AppLock.get(context)
    lock.appStarted()
    lock.markUnlocked()
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      var existing: String? = null
      runBlocking {
        fixture.seed { existing = addContact("سامي", null, null, null, null).getOrThrow() }
        fixture.settleAll()
      }
      val model = fixture.model(contactId = existing)
      compose.setContent { SadadTheme { ContactFormScreen(model) } }
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.name == "سامي" }
      compose
          .onNodeWithText(context.getString(R.string.contactform_more_details))
          .performScrollTo()
          .performClick()
      compose.waitUntil(timeoutMillis = 10_000) {
        compose
            .onAllNodesWithContentDescription(context.getString(R.string.voice_draft))
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      check(lock)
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

  private fun leaveAndReturn(lock: AppLock) {
    lock.appStopped()
    ShadowSystemClock.advanceBy(Duration.ofSeconds(61))
    lock.appStarted()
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
