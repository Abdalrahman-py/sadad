package com.sadad.app.feature.quickadd

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sadad.app.a11y.PHONE_QUALIFIERS
import com.sadad.app.a11y.awaiting
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The picker opens the phone's keyboard; the amount step has its own keypad and never shows it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class, qualifiers = PHONE_QUALIFIERS)
class QuickAddKeyboardTest {
  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
  @get:Rule val main = MainDispatcherRule()

  /** Robolectric has no keyboard: the calls are recorded, and its insets are sent by hand. */
  private val calls = mutableListOf<String>()
  private val keyboard =
      object : SoftwareKeyboardController {
        override fun show() {
          calls += "show"
        }

        override fun hide() {
          calls += "hide"
        }
      }

  @Test
  fun aKeyboardThatOpensAfterThePersonIsChosenIsClosed() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val person = awaiting {
        checkNotNull(fixture.graph.current.value)
            .repository
            .addContact("خالد", null, null, null, null)
            .getOrThrow()
            .also { fixture.settleAll() }
      }
      val model =
          QuickAddViewModel(
                  fixture.graph.quickAddSource(),
                  null,
                  false,
                  SavedStateHandle(),
                  PendingEntries(100),
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      awaiting { model.state.first { it.loaded && it.people.isNotEmpty() } }
      compose.setContent {
        SadadTheme {
          CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
            QuickAddScreen(null, payment = false, onOpenTrash = {}, viewModel = model)
          }
        }
      }
      compose.waitForIdle()
      keyboardIsUp()
      assertEquals("the picker opens the keyboard and keeps it", listOf("show"), calls)

      keyboardIsDown()
      compose.onNodeWithTag(QuickAddTags.person(person)).performClick()
      compose.onNodeWithTag(QuickAddTags.KEYPAD).assertExists()
      calls.clear()
      keyboardIsUp()
      assertEquals("the late keyboard is closed", listOf("hide"), calls)
    }
  }

  private fun keyboardIsUp() = keyboard(up = true)

  private fun keyboardIsDown() = keyboard(up = false)

  private fun keyboard(up: Boolean) {
    compose.runOnUiThread {
      val ime = WindowInsetsCompat.Type.ime()
      ViewCompat.dispatchApplyWindowInsets(
          compose.activity.findViewById<View>(android.R.id.content),
          WindowInsetsCompat.Builder()
              .setInsets(ime, Insets.of(0, 0, 0, if (up) 600 else 0))
              .setVisible(ime, up)
              .build(),
      )
    }
    compose.waitForIdle()
  }
}
