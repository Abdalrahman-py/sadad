package com.sadad.app.feature.quickadd

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.testing.TestGraph
import com.sadad.app.testing.seedDebt
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
import com.sadad.ledger.ContactKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * People and the Quick Add picker draw the same shared person row, without initials, and the picker
 * offers the phone's contacts as a row of the same kind, with people or without.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class QuickAddPickerRowTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()

  @Test
  fun thePickerRowShowsTheSameContentAsPeopleWithoutInitials() {
    val fixture = runBlocking {
      TestGraph.signedIn().also { fixture ->
        val id =
            checkNotNull(fixture.graph.current.value)
                .repository
                .addContact("سامي", "0599123456", null, null, null)
                .getOrThrow()
        fixture.settleAll()
        checkNotNull(fixture.graph.current.value).seedDebt(id, amount = Cents(12_500))
        fixture.settleAll()
      }
    }
    fixture.use {
      val model =
          QuickAddViewModel(fixture.graph.quickAddSource(), null, false, SavedStateHandle()).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      compose.setContent {
        SadadTheme {
          QuickAddScreen(
              contactId = null,
              payment = false,
              onOpenContact = {},
              onOpenTrash = {},
              viewModel = model,
          )
        }
      }
      compose.waitUntil(10_000) { model.state.value.loaded && model.state.value.people.size == 1 }
      val person = model.state.value.people.single()

      compose.onNodeWithTag(QuickAddTags.person(person.id)).assertIsDisplayed()
      compose.onNodeWithText("سامي").assertIsDisplayed()
      compose.onNodeWithText("0599123456").assertIsDisplayed()
      compose.onNodeWithText("…456").assertDoesNotExist()
      compose.onNodeWithText("الأحدث والأكثر تعاملًا").assertDoesNotExist()
      compose.onNodeWithText("اختر من جهات الاتصال").assertDoesNotExist()
      // The contacts entry is a row of its own, title only, above the people.
      compose
          .onNodeWithTag(QuickAddNewPersonTags.FROM_CONTACTS)
          .assertIsDisplayed()
          .assertTextEquals("من جهات الاتصال")
      compose.onNodeWithTag(QuickAddNewPersonTags.NEW_PERSON).assertDoesNotExist()
      compose.onNodeWithText("سا").assertDoesNotExist()
      compose.onNodeWithContentDescription("دين 125 شيكل").assertIsDisplayed()

      // The amount step's header says the same balance in the same words.
      compose.onNodeWithTag(QuickAddTags.person(person.id)).performClick()
      compose.waitUntil(10_000) { model.state.value.selected != null }
      compose.onNodeWithTag(QuickAddTags.AMOUNT).assertIsDisplayed()
      compose.onNodeWithContentDescription("دين 125 شيكل").assertIsDisplayed()
    }
  }

  @Test
  fun theEmptyPickerOffersPhoneContactsAndANewPersonInTheMiddle() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model =
          QuickAddViewModel(fixture.graph.quickAddSource(), null, false, SavedStateHandle()).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      compose.setContent {
        SadadTheme {
          QuickAddScreen(
              contactId = null,
              payment = false,
              onOpenContact = {},
              onOpenTrash = {},
              viewModel = model,
          )
        }
      }
      compose.waitUntil(10_000) { model.state.value.loaded }

      compose.onNodeWithText("الأحدث والأكثر تعاملًا").assertDoesNotExist()
      val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
      val block = compose.onNodeWithTag(QuickAddTags.EMPTY).fetchSemanticsNode().boundsInRoot
      assertTrue(
          "the block is centred below the title, not at the top: $block in $screen",
          block.center.y > screen.height * 0.35f,
      )
      compose
          .onNodeWithTag(QuickAddNewPersonTags.FROM_CONTACTS)
          .assertIsDisplayed()
          .assertTextEquals("من جهات الاتصال")
      compose
          .onNodeWithTag(QuickAddNewPersonTags.NEW_PERSON)
          .assertIsDisplayed()
          .assertTextEquals("شخص جديد")
          .performClick()
      compose.waitUntil(5_000) { model.state.value.step == QuickAddStep.NEW_PERSON }
      // «الموردون» is off on a new phone: no customer/supplier choice, so the person is a customer.
      compose.onNodeWithText("مورد").assertDoesNotExist()
      compose.onNodeWithText("زبون").assertDoesNotExist()
      assertEquals(ContactKind.CUSTOMER, model.state.value.newPerson?.kind)
    }
  }
}
