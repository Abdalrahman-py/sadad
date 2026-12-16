package com.sadad.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.sadad.app.export.MovementKind
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
import com.sadad.ledger.Direction
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The shared Movement row: tinted −/+ circle, title-size name, time alone, no type word. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class MovementRowTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun aCustomerDebtAndPaymentSpeakTheirSignAndKindInBothSettings() {
    var sign by mutableStateOf(SignChoice.DEFAULT)
    compose.setContent {
      SadadTheme {
        CompositionLocalProvider(LocalSignChoice provides sign) {
          Column {
            MovementRow(
                name = "سامي",
                kind = MovementKind.DEBT,
                direction = Direction.RECEIVABLE,
                amount = Cents(25_000),
                time = "14:05",
                index = 0,
                count = 2,
                onClick = {},
            )
            MovementRow(
                name = "ليلى",
                kind = MovementKind.PAYMENT,
                direction = Direction.RECEIVABLE,
                amount = Cents(5_000),
                time = "13:40",
                index = 1,
                count = 2,
                onClick = {},
            )
          }
        }
      }
    }
    compose.onNodeWithContentDescription("دين −").assertIsDisplayed()
    compose.onNodeWithContentDescription("دفعة +").assertIsDisplayed()
    compose.onAllNodesWithText("دين").assertCountEquals(0)
    compose.onAllNodesWithText("دفعة").assertCountEquals(0)
    compose.onAllNodes(hasText("·", substring = true)).assertCountEquals(0)
    compose.onNodeWithText("14:05").assertIsDisplayed()
    compose.onNodeWithText("13:40").assertIsDisplayed()

    compose.runOnUiThread { sign = SignChoice.FLIPPED }
    compose.waitUntil(5_000) {
      compose.onAllNodesWithContentDescription("دين +").fetchSemanticsNodes().isNotEmpty()
    }
    compose.onNodeWithContentDescription("دين +").assertIsDisplayed()
    compose.onNodeWithContentDescription("دفعة −").assertIsDisplayed()
  }

  @Test
  fun supplierRowsFollowTheSupplierDirections() {
    compose.setContent {
      SadadTheme {
        CompositionLocalProvider(LocalSignChoice provides SignChoice.DEFAULT) {
          Column {
            MovementRow(
                name = "مخبز الأمل",
                kind = MovementKind.DEBT,
                direction = Direction.PAYABLE,
                amount = Cents(2_000),
                time = "10:10",
                index = 0,
                count = 2,
                onClick = {},
            )
            MovementRow(
                name = "مخبز الأمل",
                kind = MovementKind.PAYMENT,
                direction = Direction.PAYABLE,
                amount = Cents(1_000),
                time = "09:15",
                index = 1,
                count = 2,
                onClick = {},
            )
          }
        }
      }
    }
    compose.onNodeWithContentDescription("دين +").assertIsDisplayed()
    compose.onNodeWithContentDescription("دفعة −").assertIsDisplayed()
  }
}
