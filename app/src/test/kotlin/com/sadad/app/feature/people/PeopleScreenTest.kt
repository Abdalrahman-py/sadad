package com.sadad.app.feature.people

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.contacts.ContactDetailScreen
import com.sadad.app.feature.contacts.ContactDetailViewModel
import com.sadad.app.feature.contacts.ContactsTag
import com.sadad.app.feature.contacts.contact
import com.sadad.app.feature.contacts.contactDetailSource
import com.sadad.app.feature.contacts.contactId
import com.sadad.app.feature.contacts.debt
import com.sadad.app.feature.contacts.pageOf
import com.sadad.app.feature.contacts.seedCommands
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.ContactDetail
import com.sadad.app.ui.People
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The الأشخاص tab on a real store: the list's length, a row's parts, and the tap that opens one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class PeopleScreenTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun confirmedPeopleAndIncompleteInputsHaveSeparateCounts() {
    compose.setContent {
      SadadTheme { PeopleContent(PeopleState(registered = 13, incomplete = 6)) }
    }
    // The tab names no head count: «الأشخاص» is the bar's title and the list is the page.
    compose.onNodeWithText("13").assertDoesNotExist()
    compose.onNodeWithText("6 إضافات محفوظة لم تكتمل مزامنتها").assertIsDisplayed()
  }

  @Test
  fun addingAndChoosingAFilterLiveTogetherBelowSearch() {
    var added = 0
    var chosen = PeopleFilter.ALL
    compose.setContent {
      var state by remember {
        mutableStateOf(
            PeopleState(
                suppliers = true,
                counts = PeopleFilter.entries.associateWith { 4 },
            )
        )
      }
      SadadTheme {
        PeopleContent(
            state,
            onAdd = { added++ },
            onFilter = {
              chosen = it
              state = state.copy(filterChoice = it)
            },
        )
      }
    }
    compose.onNodeWithTag("people:sort").assertDoesNotExist()
    compose.onNodeWithText("آخر حركة").assertDoesNotExist()
    val search = compose.onNodeWithTag(PeopleTags.SEARCH).fetchSemanticsNode().boundsInRoot
    val add = compose.onNodeWithTag(PeopleTags.ADD).fetchSemanticsNode().boundsInRoot
    val filter = compose.onNodeWithTag("people:filter").fetchSemanticsNode().boundsInRoot
    // The filter is the search bar's trailing icon; the add button floats at the bottom.
    assertTrue(filter.top >= search.top && filter.bottom <= search.bottom)
    assertTrue(add.top >= search.bottom)
    compose.onNodeWithContentDescription("إضافة شخص").assertIsDisplayed()
    compose.onNodeWithTag(PeopleTags.ADD).performClick()
    assertEquals(1, added)

    val labels = listOf("الكل", "عليهم", "لهم", "متأخرون", "موردون")
    PeopleFilter.entries.zip(labels).forEach { (value, label) ->
      compose.onNodeWithTag("people:filter").performClick()
      labels.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
      compose.onNodeWithText(label).performClick()
      assertEquals(value, chosen)
      compose.onNodeWithTag("people:filter").performClick()
      compose.onNodeWithText(label).assertIsSelected()
      compose.onNodeWithText(label).performClick()
    }
  }

  @Test
  fun anActiveFilterShowsADotAndARemovableChip() {
    var chosen = PeopleFilter.LATE
    compose.setContent {
      var state by remember { mutableStateOf(PeopleState(filterChoice = PeopleFilter.LATE)) }
      SadadTheme {
        PeopleContent(
            state,
            onFilter = {
              chosen = it
              state = state.copy(filterChoice = it)
            },
        )
      }
    }
    compose.onNodeWithContentDescription("تصفية: متأخرون").assertIsDisplayed()
    compose.onNodeWithTag(PeopleTags.FILTER_CHIP).assertIsDisplayed().performClick()
    assertEquals(PeopleFilter.ALL, chosen)
    compose.onNodeWithTag(PeopleTags.FILTER_CHIP).assertDoesNotExist()
  }

  @Test
  fun theListScrollsToTheLastOfFiveThousandRows() {
    runBlocking {
      TestGraph.signedIn().also { fixture ->
        fixture.seed {
          applyPage(pageOf((0 until 5000).map { contact("شخص $it", contactId(it), minute = it) }))
        }
      }
    }
        .use { fixture ->
          val model =
              PeopleViewModel(fixture.graph.peopleSource(), SavedStateHandle()).also {
                fixture.closeWithStore(it.viewModelScope)
              }
          compose.setContent {
            SadadTheme { PeopleScreen(onOpenContact = {}, viewModel = model) }
          }
          compose.waitUntil(30_000) { model.state.value.registered == 5000 }
          val last = model.state.value.rows[4999]

          compose.onNodeWithTag(PeopleTags.LIST).performScrollToIndex(4999)

          compose.onNodeWithText(last.name).assertIsDisplayed()
        }
  }

  @Test
  fun aRowSaysTheNameThePhoneAndTheBalance() {
    val phone = "0599123456"
    val person = contact("سامي", contactId(1), phone = phone)
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(listOf(person, debt(person.entityId, amount = 12_500, minute = 1)))
      }
    }
    fixture.use {
      val model =
          PeopleViewModel(fixture.graph.peopleSource(), SavedStateHandle()).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      compose.setContent { SadadTheme { PeopleScreen(onOpenContact = {}, viewModel = model) } }
      compose.waitUntil(10_000) { model.state.value.loaded && model.state.value.rows.size == 1 }

      compose.onNodeWithText("سامي").assertIsDisplayed()
      // The shared person row shows the whole phone number, never a tail with «…» or initials.
      compose.onNodeWithText(phone).assertIsDisplayed()
      compose.onAllNodesWithText("…", substring = true).assertCountEquals(0)
      compose.onNodeWithText("س").assertDoesNotExist()
      // The balance speaks the Contact page's words, so the row reads «دين 125 شيكل» aloud.
      compose.onNodeWithContentDescription("دين 125 شيكل").assertIsDisplayed()
    }
  }

  @Test fun aTenDigitPhoneIsFullyReadableAtNormalFont() = phoneIsFullyReadable(1.0f)

  @Test fun aTenDigitPhoneIsFullyReadableAtLargeFont() = phoneIsFullyReadable(1.3f)

  private fun phoneIsFullyReadable(fontScale: Float) {
    val phone = "0599123456"
    val person = row("1", "عبد الرحمن محمد الصالح", supplier = false).copy(phone = phone)
    compose.setContent {
      val base = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides Density(base.density, fontScale),
          LocalLayoutDirection provides LayoutDirection.Rtl,
      ) {
        SadadTheme { PeopleContent(PeopleState(loaded = true, rows = listOf(person))) }
      }
    }
    compose.onNodeWithText(phone).assertIsDisplayed()
    compose.onAllNodesWithText("…", substring = true).assertCountEquals(0)
    val layouts = mutableListOf<TextLayoutResult>()
    compose
        .onNodeWithText(phone, useUnmergedTree = true)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(layouts)
    val result = layouts.single()
    // Width overflow is not usable here: Robolectric's synthetic text metrics report a 10-digit
    // phone as ~11 px wide, so didOverflowWidth fires on a row that renders it whole on a device.
    // The phone node is displayed with its full text and no «…» above; guard the height and the
    // ellipsis, which are the two ways the row can cut the number.
    assertFalse(
        "the phone must not be cut vertically: lines=${result.lineCount} overflowH=${result.didOverflowHeight} size=${result.size} maxW=${result.layoutInput.constraints.maxWidth} maxH=${result.layoutInput.constraints.maxHeight}",
        result.didOverflowHeight,
    )
    assertFalse(
        "the phone must not be ellipsized",
        result.isLineEllipsized(result.lineCount - 1),
    )
  }

  @Test
  fun typingInTheSearchBarNarrowsTheRows() {
    val fixture = runBlocking {
      TestGraph.signedIn().also {
        it.seedCommands(listOf(contact("سامي", contactId(1)), contact("خالد", contactId(2))))
      }
    }
    fixture.use {
      val model =
          PeopleViewModel(fixture.graph.peopleSource(), SavedStateHandle()).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      compose.setContent { SadadTheme { PeopleScreen(onOpenContact = {}, viewModel = model) } }
      compose.waitUntil(10_000) { model.state.value.rows.size == 2 }

      compose.onNodeWithTag(PeopleTags.SEARCH).performTextInput("خالد")

      compose.waitUntil(10_000) { model.state.value.rows.size == 1 }
      compose.onNodeWithTag(PeopleTags.row(contactId(2))).assertIsDisplayed()
      compose.onNodeWithTag(PeopleTags.row(contactId(1))).assertDoesNotExist()
    }
  }

  @Test
  fun aSupplierRowCarriesTheBadge() {
    val supplier = row("1", "أبو رامي", supplier = true)
    val customer = row("2", "سامي", supplier = false)
    compose.setContent {
      SadadTheme { PeopleContent(PeopleState(loaded = true, rows = listOf(supplier, customer))) }
    }
    compose.onAllNodesWithText("مورد").assertCountEquals(1)
    compose
        .onNode(
            hasText("مورد") and hasAnyAncestor(hasTestTag(PeopleTags.row("1"))),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
  }

  @Test
  fun aSearchThatFindsNobodySaysSo() {
    compose.setContent {
      SadadTheme { PeopleContent(PeopleState(loaded = true, queryInput = "زياد", query = "زياد")) }
    }
    compose.onNodeWithText("لا توجد نتائج").assertIsDisplayed()
    compose
        .onNodeWithText("جرّب اسمًا أو رقمًا آخر، أو أضف الشخص من زر «إضافة شخص».")
        .assertIsDisplayed()
  }

  @Test
  fun aStoreWithNobodyOffersTheFirstPersonInTheMiddleAndNoFloatingButton() {
    var added = 0
    compose.setContent {
      SadadTheme { PeopleContent(PeopleState(loaded = true), onAdd = { added++ }) }
    }

    compose.onNodeWithTag(PeopleTags.ADD).assertDoesNotExist()
    compose.onNodeWithTag(PeopleTags.SEARCH).assertDoesNotExist()
    compose.onNodeWithText("لا توجد نتائج").assertDoesNotExist()
    val screen = compose.onNodeWithTag(PeopleTags.SCREEN).fetchSemanticsNode().boundsInRoot
    val block = compose.onNodeWithTag(PeopleTags.EMPTY).fetchSemanticsNode().boundsInRoot
    assertTrue(
        "the block sits in the middle, not at the top: $block in $screen",
        Math.abs(block.center.y - screen.center.y) < screen.height * 0.05f,
    )
    compose.onNodeWithText("أضف أول شخص").assertIsDisplayed().performClick()
    assertEquals(1, added)
  }

  @Test
  fun withSuppliersOffTheMenuHasNoSupplierFilterAndASupplierStaysLabelled() {
    val supplier = row("1", "مخبز الأمل", supplier = true)
    compose.setContent {
      SadadTheme { PeopleContent(PeopleState(loaded = true, rows = listOf(supplier))) }
    }
    compose.onNodeWithText("مورد").assertIsDisplayed()
    compose.onNodeWithTag(PeopleTags.FILTER).performClick()
    compose.onNodeWithText("متأخرون").assertIsDisplayed()
    compose.onNodeWithText("موردون").assertDoesNotExist()
  }

  @Test
  fun aSavedSupplierFilterWithSuppliersOffShowsEveryone() {
    val fixture = runBlocking {
      TestGraph.signedIn().also { it.seedCommands(listOf(contact("سامي", contactId(1)))) }
    }
    fixture.use {
      val saved = SavedStateHandle(mapOf("filter" to "suppliers"))
      val model =
          PeopleViewModel(fixture.graph.peopleSource(), saved).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      compose.setContent { SadadTheme { PeopleScreen(onOpenContact = {}, viewModel = model) } }
      compose.waitUntil(10_000) { model.state.value.loaded }

      compose.onNodeWithText("سامي").assertIsDisplayed()
      assertEquals(PeopleFilter.ALL, model.state.value.filterChoice)
    }
  }

  @Test
  fun switchingSuppliersOffAndOnAgainDoesNotBringTheSupplierFilterBack() {
    val fixture = runBlocking {
      TestGraph.signedIn().also { it.seedCommands(listOf(contact("سامي", contactId(1)))) }
    }
    fixture.use {
      val suppliers = MutableStateFlow(true)
      val model =
          PeopleViewModel(
                  fixture.graph.peopleSource(),
                  SavedStateHandle(mapOf("filter" to "suppliers")),
                  suppliers = suppliers,
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      compose.setContent { SadadTheme { PeopleScreen(onOpenContact = {}, viewModel = model) } }
      compose.waitUntil(10_000) { model.state.value.loaded && model.state.value.suppliers }

      suppliers.value = false
      compose.waitUntil(10_000) { !model.state.value.suppliers }
      suppliers.value = true
      compose.waitUntil(10_000) { model.state.value.suppliers }

      compose.onNodeWithText("سامي").assertIsDisplayed()
      assertEquals(PeopleFilter.ALL, model.state.value.filter)
      assertEquals(PeopleFilter.ALL, model.state.value.filterChoice)
    }
  }

  private fun row(
      id: String,
      name: String,
      supplier: Boolean,
      net: Cents = Cents.ZERO,
      phone: String = "",
  ) =
      PeopleRow(
          id = id,
          name = name,
          phone = phone,
          supplier = supplier,
          net = net,
          lastActiveAt = Instant.EPOCH,
          activity = "أمس",
          lateDays = null,
      )

  @Test
  fun tappingAContactOpensItsRealDetailScreen() {
    val person = contact("سامي", contactId(1))
    val fixture = runBlocking { TestGraph.signedIn().also { it.seedCommands(listOf(person)) } }
    fixture.use {
      val list =
          PeopleViewModel(fixture.graph.peopleSource(), SavedStateHandle()).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      val detail =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      compose.setContent {
        val nav = rememberNavController()
        SadadTheme {
          NavHost(navController = nav, startDestination = People()) {
            composable<People> {
              PeopleScreen(onOpenContact = { nav.navigate(ContactDetail(it)) }, viewModel = list)
            }
            composable<ContactDetail> {
              ContactDetailScreen(detail, { nav.popBackStack() }, {}, {}, {})
            }
          }
        }
      }
      compose.waitUntil(10_000) { list.state.value.loaded && detail.state.value.loaded }
      compose.onNodeWithTag(PeopleTags.row(person.entityId)).performClick()
      compose.onNodeWithTag(ContactsTag.TITLE).assertIsDisplayed()
      compose.onNodeWithText("سامي").assertIsDisplayed()
      compose.onNodeWithText("استلام دفعة").assertIsDisplayed()
    }
  }
}
