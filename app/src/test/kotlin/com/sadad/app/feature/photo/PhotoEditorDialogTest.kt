package com.sadad.app.feature.photo

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.R
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
// The smallest supported screen at the largest font, with real font metrics.
@Config(application = UiTestApplication::class, qualifiers = "w320dp-h640dp", fontScale = 2f)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoEditorDialogTest {
  @get:Rule val compose = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Test
  fun everyButtonCanBeReached() {
    show()

    for (id in listOf(R.string.photo_save, R.string.photo_cancel, R.string.photo_delete)) {
      compose.onNodeWithText(context.getString(id)).assertIsDisplayed()
    }
    for (id in listOf(R.string.photo_rotate, R.string.photo_center, R.string.photo_new)) {
      compose.onNodeWithText(context.getString(id)).performScrollTo().assertIsDisplayed()
    }
  }

  @Test
  fun draggingThePhotoDoesNotScrollTheDialog() {
    show()
    // The slider has the same description; the photo comes first.
    fun photo() =
        compose
            .onAllNodesWithContentDescription(context.getString(R.string.photo_preview))
            .onFirst()
    val before = photo().getBoundsInRoot()

    photo().performTouchInput { swipeUp() }

    assertEquals(before, photo().getBoundsInRoot())
  }

  private fun show() {
    val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
    compose.setContent { SadadTheme { PhotoEditorDialog(bitmap, {}, {}, {}, {}) } }
  }
}
