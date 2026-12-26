package com.sadad.app.feature.quickadd

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.settings.ThemePreference
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.ContactKind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The new person's kind against the phone's «الموردون» switch, read from the real setting. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class QuickAddNewPersonKindTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()
  private val setting = ThemePreference.get(ApplicationProvider.getApplicationContext<Context>())

  @After fun switchOff() = runBlocking { setting.setSuppliers(false) }

  /** Re-entry and rotation compose the step again, before the setting has been read. */
  @Test
  fun aNewSupplierStaysASupplierWhenTheStepIsComposedAgain() {
    runBlocking { setting.setSuppliers(true) }
    withStep { model ->
      compose.waitUntil(5_000) {
        compose.onAllNodesWithText("مورد").fetchSemanticsNodes().isNotEmpty()
      }
      compose.runOnIdle {
        assertEquals(ContactKind.SUPPLIER, model.state.value.newPerson?.kind)
      }
    }
  }

  @Test
  fun aSupplierDraftBecomesACustomerOnceTheSettingIsKnownToBeOff() {
    runBlocking { setting.setSuppliers(false) }
    withStep { model ->
      compose.waitUntil(5_000) { model.state.value.newPerson?.kind == ContactKind.CUSTOMER }
    }
  }

  private fun withStep(check: (QuickAddViewModel) -> Unit) {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model =
          QuickAddViewModel(fixture.graph.quickAddSource(), null, false, SavedStateHandle()).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      compose.waitUntil(10_000) { model.state.value.loaded }
      model.onQueryChange("مخبز الأمل")
      model.addNewPerson()
      model.onNewPersonKind(ContactKind.SUPPLIER)
      compose.setContent {
        val state by model.state.collectAsState()
        SadadTheme { NewPersonStep(state, model) }
      }
      check(model)
    }
  }
}
