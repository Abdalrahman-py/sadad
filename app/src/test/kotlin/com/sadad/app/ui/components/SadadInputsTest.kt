package com.sadad.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Fields, the choice field and chips are stock M3 parts and keep their accessibility. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class SadadInputsTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun aFieldWithAnErrorIsOneNodeWithLabelValueAndError() {
    compose.setContent {
      SadadTheme {
        SadadField(
            label = "رقم الجوال",
            value = "123",
            onValueChange = {},
            isError = true,
            supportingText = "الرقم قصير",
        )
      }
    }
    val node = compose.onNode(hasSetTextAction()).fetchSemanticsNode()
    val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    assertTrue(texts.toString(), "رقم الجوال" in texts)
    assertTrue(texts.toString(), "الرقم قصير" in texts)
    assertEquals("123", node.config.getOrNull(SemanticsProperties.EditableText)?.text)
    assertEquals("الرقم قصير", node.config.getOrNull(SemanticsProperties.Error))
    // The label is the field's label, not a description that hides the typed value.
    assertEquals(null, node.config.getOrNull(SemanticsProperties.ContentDescription))
  }

  @Test
  fun theChoiceFieldOpensItsMenuAndChoosingClosesIt() {
    var chosen = ""
    compose.setContent {
      SadadTheme {
        var selected by remember { mutableStateOf("970") }
        SadadChoiceField(
            label = "المقدمة",
            options = listOf("970" to "+970", "972" to "+972"),
            selected = selected,
            onSelect = {
              selected = it
              chosen = it
            },
            modifier = Modifier.testTag("choice"),
        )
      }
    }
    compose
        .onNodeWithTag("choice")
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))
        .performClick()
    compose.onNodeWithText("+972").performClick()
    compose.waitForIdle()
    assertEquals("972", chosen)
    assertEquals(0, compose.onAllNodes(hasText("+970")).fetchSemanticsNodes().size)
    compose.onNode(hasText("+972") and hasSetTextAction()).fetchSemanticsNode()
  }

  @Test
  fun aDisabledChoiceFieldDoesNotOpen() {
    compose.setContent {
      SadadTheme {
        SadadChoiceField(
            label = "المقدمة",
            options = listOf("970" to "+970", "972" to "+972"),
            selected = "970",
            onSelect = {},
            modifier = Modifier.testTag("choice"),
            enabled = false,
        )
      }
    }
    compose.onNodeWithTag("choice").performClick()
    assertEquals(0, compose.onAllNodes(hasText("+972")).fetchSemanticsNodes().size)
  }

  @Test
  fun theSelectedChipShowsACheckAndTheGroupIsOneChoice() {
    compose.setContent {
      SadadTheme {
        Column {
          var selected by remember { mutableStateOf(1) }
          ChipRow(
              chips = listOf(Chip(1, "الكل", 3), Chip(2, "متأخرون")),
              selected = selected,
              onSelect = { selected = it },
              tagFor = { "chip$it" },
          )
        }
      }
    }
    val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    compose.onNodeWithTag("chip1").assert(radio).assertIsSelected()
    compose.onNodeWithTag("chip2").assert(radio).assertIsNotSelected()
    assertEquals(
        1,
        compose
            .onAllNodesWithTag(CHIP_CHECK_TAG, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .size,
    )
    compose.onNodeWithTag("chip2").performClick()
    compose.onNodeWithTag("chip2").assertIsSelected()
    compose.onNodeWithTag("chip1").assertIsNotSelected()
    assertEquals(
        1,
        compose
            .onAllNodesWithTag(CHIP_CHECK_TAG, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .size,
    )
  }
}
