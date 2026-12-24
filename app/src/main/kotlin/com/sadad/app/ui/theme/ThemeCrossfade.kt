package com.sadad.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer

/**
 * Moves the whole screen to the [theme] (light or dark, and the palette) in one even fade. Material
 * 3 rebuilds every composable when the colour scheme changes (its `LocalColorScheme` is static),
 * and some components then ease their own colours while most jump, so the change arrives in chunks.
 * Instead, the screen as it was is held as a picture while the new theme builds under it, then the
 * picture fades out. The fade is read only while drawing, so it recomposes nothing.
 *
 * [animate] is false until the app has drawn, so the saved theme at start never fades in.
 */
@Composable
fun <T> ThemeCrossfade(
    theme: T,
    animate: Boolean,
    content: @Composable (theme: T) -> Unit,
) {
  var shown by remember { mutableStateOf(theme) }
  var picture by remember { mutableStateOf<ImageBitmap?>(null) }
  val fade = remember { Animatable(0f) }
  val layer = rememberGraphicsLayer()
  val animating by rememberUpdatedState(animate)
  SideEffect { if (!animate) shown = theme }
  LaunchedEffect(theme) {
    if (!animating || theme == shown) {
      shown = theme
      return@LaunchedEffect
    }
    try {
      picture = layer.toImageBitmap()
      fade.snapTo(1f)
      shown = theme
      // The tree rebuilds under the picture, then some components ease their own colours for a few
      // slow frames. The fade waits for two fast frames in a row, so every step of it is drawn.
      val start = withFrameNanos { it }
      var last = start
      var fast = 0
      while (fast < 2 && last - start < SETTLE_MAX_NS) {
        val now = withFrameNanos { it }
        fast = if (now - last < FAST_FRAME_NS) fast + 1 else 0
        last = now
      }
      fade.animateTo(0f, tween(THEME_FADE_MS))
    } finally {
      picture = null
      shown = theme
    }
  }
  Box(
      Modifier.fillMaxSize().drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
        picture?.let { drawImage(it, alpha = fade.value) }
      }
  ) {
    content(if (animate) shown else theme)
  }
}

private const val THEME_FADE_MS = 300
private const val FAST_FRAME_NS = 20_000_000L
private const val SETTLE_MAX_NS = 400_000_000L
