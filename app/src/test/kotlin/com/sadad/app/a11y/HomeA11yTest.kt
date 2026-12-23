package com.sadad.app.a11y

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import com.sadad.app.export.MovementKind
import com.sadad.app.feature.history.HistoryMovement
import com.sadad.app.feature.home.HomeContent
import com.sadad.app.feature.home.HomeOffline
import com.sadad.app.feature.home.HomeTags
import com.sadad.app.feature.home.HomeUiState
import com.sadad.app.ui.UiTestApplication
import com.sadad.ledger.Cents
import com.sadad.ledger.Direction
import java.time.Instant
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Home at the normal font size and at the largest (2.0), on a 360 dp phone: the hero, today's rows
 * and «عرض الكل», «عرض الأمس» on a quiet day, the empty card's button and the offline banner all
 * have to stay reachable and spoken when the text triples.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class, qualifiers = PHONE_QUALIFIERS)
class HomeA11yTest {
  @get:Rule val compose = createComposeRule()

  @Test fun home() = home(NORMAL_FONT)

  @Test fun homeAtLargestFont() = home(LARGEST_FONT)

  private fun home(fontScale: Float) {
    compose.showAt(fontScale) {
      HomeContent(
          state =
              HomeUiState(
                  today = LocalDate.of(2026, 12, 14),
                  debts = Cents(240_625),
                  collected = Cents(78_000),
                  owedToStore = Cents(1_043_050),
                  storeOwes = Cents(12_000),
                  movements =
                      (1..7).map { n ->
                        HistoryMovement(
                            id = "m$n",
                            contactId = "c$n",
                            name = "مريم حسن",
                            kind = if (n % 2 == 0) MovementKind.PAYMENT else MovementKind.DEBT,
                            direction = Direction.RECEIVABLE,
                            amount = Cents(112_000),
                            createdAt = Instant.parse("2026-12-14T10:00:00Z"),
                            pending = false,
                        )
                      },
              ),
      )
    }
    // The last thing a finger has to reach at this font size.
    compose.assertAccessible(hasTestTag(HomeTags.movement("m5")))
    compose.assertAccessible(hasTestTag(HomeTags.SHOW_ALL))
  }

  @Test
  fun aQuietDayOffersYesterdayAtTheLargestFont() {
    compose.showAt(LARGEST_FONT) {
      HomeContent(state = HomeUiState(today = LocalDate.of(2026, 12, 14)))
    }
    compose.assertAccessible(hasTestTag(HomeTags.YESTERDAY))
  }

  @Test
  fun theEmptyStoreIsReachableAtTheLargestFont() {
    compose.showAt(LARGEST_FONT) {
      HomeContent(state = HomeUiState(today = LocalDate.of(2026, 12, 14), empty = true))
    }
    compose.assertAccessible(hasTestTag(HomeTags.EMPTY_CTA))
  }

  @Test
  fun theOfflineBannerIsReachableAtTheLargestFont() {
    compose.showAt(LARGEST_FONT) {
      HomeContent(
          state =
              HomeUiState(
                  today = LocalDate.of(2026, 12, 14),
                  debts = Cents(12_000),
                  offline =
                      HomeOffline(
                          queued = 3,
                          leaseEndsAt = Instant.parse("2026-10-25T17:00:00Z"),
                      ),
              ),
      )
    }
    compose.assertAccessible(hasTestTag(HomeTags.OFFLINE))
  }
}
