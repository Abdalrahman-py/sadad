package com.sadad.app.a11y

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.R
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.contactform.ContactFormScreen
import com.sadad.app.feature.contactform.ContactFormViewModel
import com.sadad.app.feature.history.HistoryContent
import com.sadad.app.feature.history.HistoryUiState
import com.sadad.app.feature.people.PeopleContent
import com.sadad.app.feature.people.PeopleState
import com.sadad.app.feature.quickadd.FrequentItems
import com.sadad.app.feature.quickadd.FrequentItemsTags
import com.sadad.app.feature.quickadd.PendingEntries
import com.sadad.app.feature.quickadd.QuickAddScreen
import com.sadad.app.feature.quickadd.QuickAddTags
import com.sadad.app.feature.quickadd.QuickAddViewModel
import com.sadad.app.feature.quickadd.quickAddSource
import com.sadad.app.feature.settings.SettingsDialogTags
import com.sadad.app.feature.settings.SettingsKit
import com.sadad.app.feature.settings.SettingsTags
import com.sadad.app.feature.settings.StoreScreen
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.WithAppSnackbar
import com.sadad.app.ui.components.SadadFieldHint
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every text field on the app's form, search and dialog screens shows an example inside it while
 * empty. Each screen is driven the way the owner reaches it; one field without a hint fails.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class FieldHintsTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()
  @get:Rule val temporary = TemporaryFolder()
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @After
  fun close() {
    runBlocking { scope.coroutineContext[Job]?.cancelAndJoin() }
  }

  @Test
  fun contactFormFieldsHaveHints() = compose.withStore { fixture ->
    val store = checkNotNull(fixture.graph.current.value)
    val model =
        ContactFormViewModel(
            store.repository,
            store.personLedger,
            STORE_A,
            context,
            SavedStateHandle(),
            null,
        )
    compose.showAt(NORMAL_FONT) { ContactFormScreen(model) }
    assertEquals(2, assertEveryFieldShowsAHint())
  }

  @Test
  fun peopleSearchFieldHasAHint() {
    compose.showAt(NORMAL_FONT) { PeopleContent(PeopleState()) }
    assertEquals(1, assertEveryFieldShowsAHint())
    assertTheSearchFieldHasItsOwnName()
  }

  @Test
  fun statementSearchFieldHasAHint() {
    compose.showAt(NORMAL_FONT) {
      WithAppSnackbar {
        HistoryContent(
            state = HistoryUiState(loaded = true),
            onNewestFirst = {},
            onPresetSelected = {},
            onCustomRange = { _, _ -> },
            onOpenContact = {},
            onSaveStatement = {},
        )
      }
    }
    assertEquals(1, assertEveryFieldShowsAHint())
    assertTheSearchFieldHasItsOwnName()
  }

  @Test
  fun quickAddPickerAndNewPersonFieldsHaveHints() = compose.withStore { fixture ->
    awaiting {
      checkNotNull(fixture.graph.current.value)
          .repository
          .addContact("خالد يوسف", "0599123482", null, null, null)
          .getOrThrow()
      fixture.settleAll()
    }
    val items =
        FrequentItems.create(scope, File(temporary.root, FrequentItems.FILE_NAME), listOf("خبز"))
    val model =
        QuickAddViewModel(
                fixture.graph.quickAddSource(),
                null,
                false,
                SavedStateHandle(),
                PendingEntries(),
            )
            .also { fixture.closeWithStore(it.viewModelScope) }
    awaiting { model.state.first { it.loaded && it.people.isNotEmpty() } }
    compose.showAt(NORMAL_FONT) {
      QuickAddScreen(
          contactId = null,
          payment = false,
          onOpenTrash = {},
          viewModel = model,
          frequentItems = items,
      )
    }
    assertEquals(1, assertEveryFieldShowsAHint())
    assertTheSearchFieldHasItsOwnName()

    compose.runOnIdle {
      model.onQueryChange("منى")
      model.addNewPerson()
    }
    compose.waitForIdle()
    assertEquals(2, assertEveryFieldShowsAHint())
  }

  @Test
  fun quickAddNoteDialogAndItemsEditorFieldsHaveHints() = compose.withStore { fixture ->
    val contact = awaiting {
      checkNotNull(fixture.graph.current.value)
          .repository
          .addContact("خالد", null, null, null, null)
          .getOrThrow()
          .also { fixture.settleAll() }
    }
    val items =
        FrequentItems.create(scope, File(temporary.root, FrequentItems.FILE_NAME), listOf("خبز"))
    val model =
        QuickAddViewModel(
                fixture.graph.quickAddSource(),
                contact,
                false,
                SavedStateHandle(),
                PendingEntries(),
            )
            .also { fixture.closeWithStore(it.viewModelScope) }
    compose.showAt(NORMAL_FONT) {
      QuickAddScreen(
          contactId = contact,
          payment = false,
          onOpenTrash = {},
          viewModel = model,
          frequentItems = items,
      )
    }
    compose.waitUntil(5_000) {
      compose.onAllNodesWithTag(QuickAddTags.NOTE_CHIP).fetchSemanticsNodes().isNotEmpty()
    }
    compose.onNodeWithTag(QuickAddTags.NOTE_CHIP).performClick()
    compose.waitUntil(5_000) {
      compose.onAllNodesWithTag(QuickAddTags.NOTE_DIALOG).fetchSemanticsNodes().isNotEmpty()
    }
    compose.waitUntil(5_000) {
      compose.onAllNodes(hasText("خبز")).fetchSemanticsNodes().isNotEmpty()
    }
    assertEquals(1, assertEveryFieldShowsAHint())

    compose.onNodeWithTag(QuickAddTags.NOTE_EDIT_ITEMS).performClick()
    compose.waitUntil(5_000) {
      compose.onAllNodesWithTag(FrequentItemsTags.FIELD).fetchSemanticsNodes().isNotEmpty()
    }
    assertEquals(1, assertEveryFieldShowsAHint())
  }

  @Test
  fun settingsDialogsHaveHintsOnEveryField() = runBlocking {
    TestGraph.signedIn()
  }
      .use { fixture ->
        SettingsKit(fixture).use { kit ->
          val model = kit.viewModel()
          runBlocking { withTimeout(10_000) { model.state.first { it.loaded } } }
          compose.showAt(NORMAL_FONT) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
              WithAppSnackbar {
                StoreScreen(settingsViewModel = model, selfUpdate = false)
              }
            }
          }
          compose.waitForIdle()
          compose.onNodeWithTag(SettingsTags.PROFILE).performClick()
          compose.waitUntil(10_000) {
            compose
                .onAllNodesWithTag(SettingsDialogTags.PROFILE_STORE)
                .fetchSemanticsNodes()
                .isNotEmpty()
          }
          assertEquals(2, assertEveryFieldShowsAHint())
          compose.onNodeWithText(context.getString(R.string.settings_cancel)).performClick()
          compose.waitUntil(10_000) {
            compose
                .onAllNodesWithTag(SettingsDialogTags.PROFILE_STORE)
                .fetchSemanticsNodes()
                .isEmpty()
          }

          compose.onNodeWithTag(SettingsTags.LIST).performScrollToNode(hasText("إنشاء رمز قفل"))
          compose.onNodeWithText("إنشاء رمز قفل").performClick()
          compose.waitUntil(10_000) {
            compose
                .onAllNodesWithTag(SettingsDialogTags.PIN_FIRST)
                .fetchSemanticsNodes()
                .isNotEmpty()
          }
          assertEquals(2, assertEveryFieldShowsAHint())
        }
      }

  /** TalkBack names the search; the example inside it is only the hint. */
  private fun assertTheSearchFieldHasItsOwnName() {
    compose.onNode(hasSetTextAction()).assertContentDescriptionEquals("البحث عن شخص")
  }

  /** Each text field node must carry a non-blank example hint; returns how many fields it saw. */
  private fun assertEveryFieldShowsAHint(): Int {
    compose.waitForIdle()
    val fields =
        compose.onAllNodes(hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNodes()
    assertTrue("No text fields were found on screen", fields.isNotEmpty())
    val missing = fields.mapIndexedNotNull { index, field ->
      val hint = field.config.getOrNull(SadadFieldHint)
      if (hint.isNullOrBlank()) {
        val label =
            field.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
        "field $index «$label»"
      } else {
        null
      }
    }
    assertTrue("Text fields without an example hint: ${missing.joinToString()}", missing.isEmpty())
    return fields.size
  }
}
