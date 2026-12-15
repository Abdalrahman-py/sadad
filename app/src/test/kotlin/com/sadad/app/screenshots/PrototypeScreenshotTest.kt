package com.sadad.app.screenshots

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import com.sadad.app.prototypes.AddPersonLayout
import com.sadad.app.prototypes.ContactsEntryForm
import com.sadad.app.prototypes.HomeVariant
import com.sadad.app.prototypes.MarkerStyle
import com.sadad.app.prototypes.PrototypeAddPerson
import com.sadad.app.prototypes.PrototypeBottomBarScreen
import com.sadad.app.prototypes.PrototypeContactsEntry
import com.sadad.app.prototypes.PrototypeHome
import com.sadad.app.prototypes.PrototypePalette
import com.sadad.app.prototypes.PrototypeRowMarkers
import com.sadad.app.prototypes.PrototypeTheme
import com.sadad.app.ui.UiTestApplication
import java.io.File
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Throwaway pictures for ticket 230 / issue #433. Light and dark are two classes, as in
 * [ScreenshotTest]; without the `sadadScreenshots` property every test is skipped.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = UiTestApplication::class, qualifiers = "w411dp-h891dp-xhdpi")
open class PrototypeScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val outDir: File? = System.getProperty("sadad.screenshots")?.let(::File)

  @Before fun needsFolder() = assumeTrue("no sadadScreenshots folder given", outDir != null)

  @After fun tearDown() {}

  @Test fun homeA() = both { dark -> render(dark, "230-home-a") { PrototypeHome(HomeVariant.A) } }

  @Test fun homeB() = both { dark -> render(dark, "230-home-b") { PrototypeHome(HomeVariant.B) } }

  @Test fun homeC() = both { dark -> render(dark, "230-home-c") { PrototypeHome(HomeVariant.C) } }

  @Test fun homeD() = both { dark -> render(dark, "230-home-d") { PrototypeHome(HomeVariant.D) } }

  @Test
  fun rowMarkerCircle() = both { dark ->
    render(dark, "230-row-circle") { PrototypeRowMarkers(MarkerStyle.CIRCLE) }
  }

  @Test
  fun rowMarkerLabel() = both { dark ->
    render(dark, "230-row-label") { PrototypeRowMarkers(MarkerStyle.LABEL) }
  }

  @Test
  fun rowMarkerSign() = both { dark ->
    render(dark, "230-row-sign") { PrototypeRowMarkers(MarkerStyle.SIGN) }
  }

  @Test
  fun addPersonStack() = both { dark ->
    render(dark, "230-add-stack") { PrototypeAddPerson(AddPersonLayout.STACK) }
  }

  @Test
  fun addPersonCard() = both { dark ->
    render(dark, "230-add-card") { PrototypeAddPerson(AddPersonLayout.CARD) }
  }

  @Test
  fun addPersonContactsFirst() = both { dark ->
    render(dark, "230-add-contacts-first") { PrototypeAddPerson(AddPersonLayout.CONTACTS_FIRST) }
  }

  @Test
  fun contactsEntryRow() = both { dark ->
    render(dark, "230-contacts-row") { PrototypeContactsEntry(ContactsEntryForm.LIST_ROW) }
  }

  @Test
  fun contactsEntrySearchIcon() = both { dark ->
    render(dark, "230-contacts-search") { PrototypeContactsEntry(ContactsEntryForm.SEARCH_ICON) }
  }

  @Test
  fun contactsEntryBoth() = both { dark ->
    render(dark, "230-contacts-both") { PrototypeContactsEntry(ContactsEntryForm.BOTH) }
  }

  @Test
  fun paletteCurrent() = both { dark ->
    render(dark, "230-palette-current", brighter = false) { PrototypePalette(brighter = false) }
  }

  @Test
  fun paletteBrighter() = both { dark ->
    render(dark, "230-palette-brighter", brighter = true) { PrototypePalette(brighter = true) }
  }

  @Test
  fun bottomBar() = both { dark ->
    render(dark, "230-bottom-bar") { PrototypeBottomBarScreen() }
  }

  private fun render(
      dark: Boolean,
      name: String,
      brighter: Boolean = false,
      content: @Composable () -> Unit,
  ) {
    compose.setContent { PrototypeTheme(dark = dark, brighter = brighter) { content() } }
    repeat(5) {
      compose.waitForIdle()
      Thread.sleep(100)
    }
    val bitmap = compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
    val file = File(checkNotNull(outDir), "$name-${if (dark) "dark" else "light"}.png")
    file.parentFile?.mkdirs()
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  private fun both(body: (Boolean) -> Unit) = body(this is DarkPrototypeScreenshotTest)
}

/** Every prototype again in the dark theme. */
class DarkPrototypeScreenshotTest : PrototypeScreenshotTest()
