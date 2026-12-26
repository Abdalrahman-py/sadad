package com.sadad.app.feature.settings

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.R
import com.sadad.app.data.session.MoveState
import com.sadad.app.data.session.StoredInstallation
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.history.HistoryTags
import com.sadad.app.feature.photo.PhotoKind
import com.sadad.app.feature.photo.PhotoStore
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.STORE_B
import com.sadad.app.testing.TestGraph
import com.sadad.app.testing.seedDebt
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.WithAppSnackbar
import com.sadad.app.ui.theme.PaletteChoice
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class SettingsScreenTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()

  /** Where the store tab's rows lead, counted. */
  private class Nav {
    var trash = 0
    var recovery = 0
    var password = 0
    var addStore = 0
    var login = 0
  }

  @Test
  fun eachSectionTitleRenders() {
    show { _, _, _ ->
      for (title in listOf("الأجهزة والمزامنة", "الأمان", "البيانات", "المظهر", "الحساب")) {
        scrollTo(hasText(title))
        compose.onNodeWithText(title).assertIsDisplayed()
      }
    }
  }

  @Test
  fun thePlayBuildHasNoUpdateRow() {
    show(selfUpdate = false) { _, _, _ ->
      scrollTo(hasText("الحساب"))
      compose.onNodeWithTag(SettingsTags.UPDATE).assertDoesNotExist()
    }
  }

  @Test
  fun aTeamBuildKeepsTheUpdateRow() {
    show(selfUpdate = true) { _, _, _ ->
      scrollTo(hasTag(SettingsTags.UPDATE))
      compose.onNodeWithTag(SettingsTags.UPDATE).assertIsDisplayed()
    }
  }

  @Test
  fun aBuildThatIsNotTheOldAppOffersNoMove() {
    show { _, _, _ ->
      scrollTo(hasText("الحساب"))
      compose.onNodeWithTag(SettingsTags.MOVE_START).assertDoesNotExist()
    }
  }

  @Test
  fun theOldAppStartsTheMoveAndCancelsIt() {
    show(oldApp = true) { _, model, _ ->
      scrollTo(hasTag(SettingsTags.MOVE_START))
      compose.onNodeWithTag(SettingsTags.MOVE_START).performClick()
      compose.waitUntil(timeoutMillis = 10_000) {
        model.state.value.move?.state == MoveState.STARTED
      }
      scrollTo(hasTag(SettingsTags.MOVE_PLAY))
      scrollTo(hasTag(SettingsTags.MOVE_FINISH))
      scrollTo(hasTag(SettingsTags.MOVE_FINISH))
      compose.onNodeWithTag(SettingsTags.MOVE_FINISH).performClick()
      compose.waitUntil(timeoutMillis = 10_000) { model.state.value.pending != null }
      compose.onNodeWithTag(SettingsDialogTags.MOVE_CONFIRM).performClick()
      compose.waitUntil(timeoutMillis = 10_000) {
        model.state.value.move?.state == MoveState.FINISHED
      }
      compose.onNodeWithTag(SettingsTags.MOVE_FINISH).assertDoesNotExist()
      scrollTo(hasTag(SettingsTags.MOVE_CANCEL))
      compose.onNodeWithTag(SettingsTags.MOVE_CANCEL).performClick()
      compose.waitUntil(timeoutMillis = 10_000) {
        model.state.value.move?.state == MoveState.NOT_STARTED
      }
    }
  }

  @Test
  fun theSwitcherStaysHiddenWithOneStore() {
    show { _, _, _ -> compose.onNodeWithTag(SettingsTags.SWITCHER).assertDoesNotExist() }
  }

  @Test
  fun theSwitcherListsTheSavedStoresAndAddStoreAsksForALogin() {
    show(twoStores = true) { _, _, nav ->
      scrollTo(hasText("تبديل المتجر"))
      compose.onNodeWithText("تبديل المتجر").performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithText("متجر سامي").fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithTag(SettingsTags.ADD_STORE).performClick()
      assertEquals(1, nav.addStore)
    }
  }

  @Test
  fun choosingAnotherStoreInTheSwitcherOpensIt() {
    show(twoStores = true) { _, model, _ ->
      scrollTo(hasText("تبديل المتجر"))
      compose.onNodeWithText("تبديل المتجر").performClick()
      compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithText("متجر سامي").fetchSemanticsNodes().isNotEmpty()
      }

      compose.onNodeWithText("متجر سامي").performClick()

      val switched = runBlocking {
        withTimeoutOrNull(10_000) {
          model.state.first { state ->
            state.store.accounts.firstOrNull { it.active }?.storeUserId == STORE_A
          }
        }
      }
      assertEquals(STORE_A, switched?.store?.accounts?.firstOrNull { it.active }?.storeUserId)
    }
  }

  @Test
  fun theStoreNameOpensTheProfileDialog() {
    show { _, _, _ ->
      scrollTo(hasTag(SettingsTags.PROFILE))
      compose.onNodeWithTag(SettingsTags.PROFILE).performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        compose
            .onAllNodesWithTag(SettingsDialogTags.PROFILE_STORE)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      compose.onNodeWithTag(SettingsDialogTags.PROFILE_STORE).performTextInput("متجر سامي")
      compose.onNodeWithTag(SettingsDialogTags.PROFILE_OWNER).performTextInput("سامي")
      compose.onNodeWithTag(SettingsDialogTags.PROFILE_SAVE).performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithText("متجر سامي").fetchSemanticsNodes().isNotEmpty()
      }
    }
  }

  @Test
  fun theWholeStoreCardOpensTheProfileAndThePhotoIsInsideIt() {
    show { _, _, _ ->
      scrollTo(hasTag(SettingsTags.PROFILE))
      compose.onNodeWithTag(SettingsTags.PHOTO).assertDoesNotExist()
      assertFillsTheList(SettingsTags.PROFILE)
      // Inside the card's padding, at both ends.
      for (x in listOf(0.02f, 0.98f)) {
        compose.onNodeWithTag(SettingsTags.PROFILE).performTouchInput {
          click(percentOffset(x, 0.5f))
        }
        compose.waitUntil(timeoutMillis = 10_000) {
          compose
              .onAllNodesWithTag(SettingsDialogTags.PROFILE_STORE)
              .fetchSemanticsNodes()
              .isNotEmpty()
        }
        compose.onNodeWithTag(SettingsTags.PHOTO).assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText("إلغاء").performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
          compose
              .onAllNodesWithTag(SettingsDialogTags.PROFILE_STORE)
              .fetchSemanticsNodes()
              .isEmpty()
        }
      }
    }
  }

  @Test
  fun switchingStoresHasItsOwnFullWidthRow() {
    show(twoStores = true) { _, _, _ ->
      scrollTo(hasTag(SettingsTags.SWITCHER))
      assertFillsTheList(SettingsTags.SWITCHER)
    }
  }

  @Test
  fun theWholeSyncRowSyncs() {
    show { _, _, _ ->
      scrollTo(hasTag(SettingsTags.SYNC_NOW))
      assertFillsTheList(SettingsTags.SYNC_NOW)
    }
  }

  @Test
  fun typedProfileTextSurvivesOpeningThePhotoEditor() {
    val app = ApplicationProvider.getApplicationContext<Context>()
    val photo = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
    runBlocking { PhotoStore.get(app).save(STORE_A, PhotoKind.STORE, photo) }
    show { _, _, _ ->
      scrollTo(hasTag(SettingsTags.PROFILE))
      compose.onNodeWithTag(SettingsTags.PROFILE).performClick()
      compose.waitUntil(timeoutMillis = 10_000) {
        compose
            .onAllNodesWithTag(SettingsDialogTags.PROFILE_STORE)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      compose.onNodeWithTag(SettingsDialogTags.PROFILE_STORE).performTextReplacement("متجر سامي")
      compose.onNodeWithTag(SettingsTags.PHOTO).performClick()
      val editor = app.getString(R.string.photo_title)
      compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithText(editor).fetchSemanticsNodes().isNotEmpty()
      }
      // The editor's «إلغاء» is the last one: its window is on top of the profile dialog.
      compose.onAllNodesWithText(app.getString(R.string.photo_cancel)).onLast().performClick()
      compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithText(editor).fetchSemanticsNodes().isEmpty()
      }
      compose.onNodeWithTag(SettingsDialogTags.PROFILE_STORE).assertTextContains("متجر سامي")
    }
  }

  /** The row is as wide as the list less its 16 dp margins. */
  private fun assertFillsTheList(tag: String) {
    val list = compose.onNodeWithTag(SettingsTags.LIST).getBoundsInRoot()
    val row = compose.onNodeWithTag(tag).getBoundsInRoot()
    assertEquals((list.width - 32.dp).value, row.width.value, 1f)
  }

  @Test
  fun theRecoveryLinkStaysHiddenOnTheStoreTab() {
    show { _, _, _ -> compose.onNodeWithTag(SettingsTags.RECOVERY).assertDoesNotExist() }
  }

  @Test
  fun theWaitingEntriesAreCountedAndTheNewestIsNamed() {
    show(waitingDebt = true) { _, _, _ ->
      scrollTo(hasText("دين سارة محمود 120 ₪ · يُرسل تلقائيًا"))
      compose.onNodeWithText("إدخالان بانتظار الإرسال").assertIsDisplayed()
      compose.onNodeWithText("دين سارة محمود 120 ₪ · يُرسل تلقائيًا").assertIsDisplayed()
    }
  }

  @Test
  fun aStoreWithEverythingSentSaysSo() {
    show { _, _, _ ->
      scrollTo(hasText("كل الإدخالات مرسلة"))
      compose.onNodeWithText("كل الإدخالات مرسلة").assertIsDisplayed()
    }
  }

  @Test
  fun syncNowAsksTheSchedulerForTheOpenStore() {
    show { kit, _, _ ->
      scrollTo(hasTag(SettingsTags.SYNC_NOW))
      compose.onNodeWithTag(SettingsTags.SYNC_NOW).performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        runBlocking { kit.recording.syncNow.isNotEmpty() }
      }
      assertEquals(listOf(STORE_A), kit.recording.syncNow)
    }
  }

  @Test
  fun syncNowSaysItStartedOnTheSharedSnackbar() {
    show { _, _, _ ->
      scrollTo(hasTag(SettingsTags.SYNC_NOW))
      compose.onNodeWithTag(SettingsTags.SYNC_NOW).performClick()

      compose.onNodeWithText("جارٍ المزامنة…").assertIsDisplayed()
    }
  }

  @Test
  fun thePaletteControlChangesTheSavedChoice() {
    show { kit, _, _ ->
      scrollTo(hasText("الكلاسيكي"))
      compose.onNodeWithText("الكلاسيكي").performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText("الكلاسيكي") and isOn()).fetchSemanticsNodes().isNotEmpty()
      }
      assertEquals(PaletteChoice.CLASSIC, runBlocking { kit.preferences.palette.first() })
      compose.onNodeWithText("الأساسي").assertIsOff()
    }
  }

  @Test
  fun theThemeControlChangesTheSavedChoice() {
    show { kit, _, _ ->
      scrollTo(hasText("داكن"))
      compose.onNodeWithText("داكن").performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        runBlocking { kit.preferences.theme.first() } == ThemeChoice.DARK
      }
      assertEquals(ThemeChoice.DARK, runBlocking { kit.preferences.theme.first() })
      compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText("داكن") and isOn()).fetchSemanticsNodes().isNotEmpty()
      }
      // One connected group: choosing «داكن» turns the other two off.
      compose.onAllNodes(hasText("فاتح") and isOff()).assertCountEquals(1)
      compose.onAllNodes(hasText("حسب النظام") and isOff()).assertCountEquals(1)
    }
  }

  @Test
  fun theSuppliersSwitchStartsOffAndSavesTheChoice() {
    show { kit, _, _ ->
      scrollTo(hasTag(SettingsTags.SUPPLIERS))
      compose.onNodeWithTag(SettingsTags.SUPPLIERS).assertIsOff().performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        runBlocking { kit.preferences.suppliers.first() }
      }
      compose.waitUntil(timeoutMillis = 10_000) {
        compose
            .onAllNodes(hasTestTag(SettingsTags.SUPPLIERS) and isOn())
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
    }
  }

  @Test
  fun theStoreTabHasNoSearchField() {
    // Q26: the list is short, so there is nothing to search.
    show { _, _, _ -> compose.onAllNodes(hasSetTextAction()).assertCountEquals(0) }
  }

  @Test
  fun theExportPeriodIsNotOfferedHere() {
    // The restyle moved the statement export — and the period it covers — to «الحركات», where the
    // entries it lists are. HistoryScreenTest drives the chips there; this screen must not carry a
    // second copy of them.
    show { _, _, _ ->
      compose.onNodeWithTag(SettingsTags.LIST).performScrollToNode(hasTestTag(SettingsTags.TRASH))
      compose.onAllNodesWithTag(HistoryTags.PERIOD_YEAR).assertCountEquals(0)
      compose.onAllNodesWithTag(HistoryTags.PERIOD_MONTH).assertCountEquals(0)
    }
  }

  @Test
  fun theBiometricSwitchIsHiddenWithoutAFingerprintOrFace() {
    show(sensor = false) { _, _, _ ->
      scrollTo(hasText("الأمان"))
      compose.onAllNodesWithText("فتح بالبصمة أو الوجه").assertCountEquals(0)
    }
  }

  @Test
  fun theBiometricSwitchIsShownWhenThePhoneHasOne() {
    show(sensor = true) { _, _, _ ->
      scrollTo(hasText("فتح بالبصمة أو الوجه"))
      compose.onNodeWithText("فتح بالبصمة أو الوجه").assertIsDisplayed()
    }
  }

  @Test
  fun aDeviceWithoutDeletePermissionsSeesNoTrash() {
    show(canDelete = false) { _, _, _ ->
      // The trash is the only thing left in «البيانات», so the section itself is not drawn: there
      // is no heading to scroll to and nothing to open.
      compose.onAllNodesWithText("البيانات").assertCountEquals(0)
      compose.onAllNodesWithTag(SettingsTags.TRASH).assertCountEquals(0)
    }
  }

  @Test
  fun theTrashRowOpensTheTrashWithItsCount() {
    show { _, _, nav ->
      scrollTo(hasTag(SettingsTags.TRASH))
      compose.onNodeWithText("المحذوفات").assertIsDisplayed()
      compose.onNodeWithTag(SettingsTags.TRASH).performClick()
      assertEquals(1, nav.trash)
    }
  }

  @Test
  fun theVersionFooterShowsTheAppVersion() {
    show { _, _, _ ->
      scrollTo(hasTag(SettingsTags.VERSION))
      compose.onNodeWithTag(SettingsTags.VERSION).assertIsDisplayed()
      compose.onNode(hasText("سدد · الإصدار", substring = true)).assertIsDisplayed()
    }
  }

  @Test
  fun signingOutAsksBeforeLeavingAndCancelKeepsTheStore() {
    show { _, _, _ ->
      scrollTo(hasText("تسجيل الخروج"))
      compose.onNodeWithText("تسجيل الخروج").performScrollTo().performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        compose
            .onAllNodesWithText("هل تريد تسجيل الخروج؟ تبقى بيانات المتجر على هذا الهاتف.")
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      compose.onNodeWithText("إلغاء").performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        compose
            .onAllNodesWithTag(SettingsDialogTags.SIGN_OUT_CONFIRM)
            .fetchSemanticsNodes()
            .isEmpty()
      }
    }
  }

  @Test
  fun theChangeLockCodeLinkOpensThePinDialogAndATooShortPinIsRefused() {
    show { _, _, _ ->
      scrollTo(hasText("إنشاء رمز قفل"))
      compose.onNodeWithText("إنشاء رمز قفل").performScrollTo().performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithTag(SettingsDialogTags.PIN_FIRST).fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithTag(SettingsDialogTags.PIN_FIRST).performTextInput("12")
      compose.onNodeWithTag(SettingsDialogTags.PIN_SECOND).performTextInput("12")
      compose.onNodeWithTag(SettingsDialogTags.PIN_SAVE).performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithText("الرمز يجب أن يكون 4 أرقام.").fetchSemanticsNodes().isNotEmpty()
      }
    }
  }

  @Test
  fun thePinFieldsKeepOnlyFourDigits() {
    show { kit, _, _ ->
      scrollTo(hasText("إنشاء رمز قفل"))
      compose.onNodeWithText("إنشاء رمز قفل").performScrollTo().performClick()
      compose.waitUntil(10_000) {
        compose.onAllNodesWithTag(SettingsDialogTags.PIN_FIRST).fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithTag(SettingsDialogTags.PIN_FIRST).performTextInput("12345")
      compose.onNodeWithTag(SettingsDialogTags.PIN_SECOND).performTextInput("12346")
      compose.onNodeWithTag(SettingsDialogTags.PIN_SAVE).performClick()
      compose.waitUntil(10_000) {
        compose.onAllNodesWithTag(SettingsDialogTags.PIN_FIRST).fetchSemanticsNodes().isEmpty()
      }
      assertEquals(
          com.sadad.app.feature.lock.PinResult.Ok,
          runBlocking { kit.lock.verifyPin("1234") },
      )
    }
  }

  @Test
  fun theSecondRemovalConfirmationIsDisabledForAMomentSoADoubleTapCannotCountTwice() {
    show(waitingDebt = true) { _, _, _ ->
      scrollTo(hasText("إزالة هذا المتجر من الهاتف"))
      compose.onNodeWithText("إزالة هذا المتجر من الهاتف").performScrollTo().performClick()
      compose.waitUntil(timeoutMillis = 10_000) {
        compose
            .onAllNodesWithTag(SettingsDialogTags.REMOVE_CONFIRM)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      compose.onNodeWithTag(SettingsDialogTags.REMOVE_CONFIRM).assertIsEnabled().performClick()

      compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithText("تأكيد مرة أخرى").fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithTag(SettingsDialogTags.REMOVE_CONFIRM).assertIsNotEnabled()
      compose.waitUntil(timeoutMillis = 10_000) {
        runCatching { compose.onNodeWithTag(SettingsDialogTags.REMOVE_CONFIRM).assertIsEnabled() }
            .isSuccess
      }
    }
  }

  private fun hasTag(tag: String): SemanticsMatcher = hasTestTag(tag)

  private fun scrollTo(matcher: SemanticsMatcher) {
    compose.onNodeWithTag(SettingsTags.LIST).performScrollToNode(matcher)
  }

  /** Asserts inside the fixture's lifetime: closing the store empties every state flow. */
  private fun show(
      waitingDebt: Boolean = false,
      twoStores: Boolean = false,
      sensor: Boolean = false,
      canDelete: Boolean = true,
      selfUpdate: Boolean = true,
      oldApp: Boolean = false,
      check: (SettingsKit, SettingsViewModel, Nav) -> Unit,
  ) {
    runBlocking { TestGraph.signedIn(oldApp = oldApp) }
        .use { fixture ->
          SettingsKit(fixture).use { kit ->
            if (twoStores) {
              runBlocking {
                fixture.graph.accounts.update(STORE_A) { it.copy(storeName = "متجر سامي") }
                fixture.signIn(STORE_B)
                fixture.activate(STORE_B)
                fixture.graph.accounts.update(STORE_B) { it.copy(storeName = "متجر ليلى") }
              }
            }
            if (!canDelete) {
              runBlocking {
                fixture.graph.accounts.update(STORE_A) {
                  it.copy(
                      installation =
                          StoredInstallation(
                              status = "active",
                              generation = 1,
                              permissions =
                                  mapOf("deleteRecords" to false, "deleteContacts" to false),
                          )
                  )
                }
              }
            }
            if (waitingDebt) {
              runBlocking {
                var contact = ""
                fixture.seed {
                  contact = addContact("سارة محمود", null, null, null, null).getOrThrow()
                }
                checkNotNull(fixture.graph.current.value).seedDebt(contact, amount = Cents(12_000))
              }
            }
            val model = kit.viewModel(biometricAvailable = sensor)
            // Bounded: a module flow that never emits fails here instead of hanging the job.
            runBlocking { withTimeout(10_000) { model.state.first { it.loaded } } }
            val nav = Nav()
            compose.setContent {
              SadadTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                  WithAppSnackbar {
                    StoreScreen(
                        onOpenTrash = { nav.trash++ },
                        onOpenRecovery = { nav.recovery++ },
                        onChangePassword = { nav.password++ },
                        onAddStore = { nav.addStore++ },
                        onNeedsLogin = { nav.login++ },
                        settingsViewModel = model,
                        selfUpdate = selfUpdate,
                    )
                  }
                }
              }
            }
            compose.waitForIdle()
            check(kit, model, nav)
          }
        }
  }
}
