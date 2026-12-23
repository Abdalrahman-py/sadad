package com.sadad.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.sadad.app.export.MovementKind
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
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
  fun aCustomerDebtAndPaymentSpeakTheirSignAndKind() {
    compose.setContent {
      SadadTheme {
        Column {
          MovementRow(
              name = "سامي",
              kind = MovementKind.DEBT,
              amount = Cents(25_000),
              time = "14:05",
              index = 0,
              count = 2,
              onClick = {},
          )
          MovementRow(
              name = "ليلى",
              kind = MovementKind.PAYMENT,
              amount = Cents(5_000),
              time = "13:40",
              index = 1,
              count = 2,
              onClick = {},
          )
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
  }

  @Test
  fun aSuppliersRowsSignLikeACustomers() {
    compose.setContent {
      SadadTheme {
        Column {
          MovementRow(
              name = "مخبز الأمل",
              kind = MovementKind.DEBT,
              amount = Cents(2_000),
              time = "10:10",
              index = 0,
              count = 2,
              onClick = {},
          )
          MovementRow(
              name = "مخبز الأمل",
              kind = MovementKind.PAYMENT,
              amount = Cents(1_000),
              time = "09:15",
              index = 1,
              count = 2,
              onClick = {},
          )
        }
      }
    }
    compose.onNodeWithContentDescription("دين −").assertIsDisplayed()
    compose.onNodeWithContentDescription("دفعة +").assertIsDisplayed()
  }
}
