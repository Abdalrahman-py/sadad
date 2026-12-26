package com.sadad.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.sadad.app.ui.LocalTopBarActions
import com.sadad.app.ui.TopBarActionsHolder

/** The shell's bar-actions slot above a screen rendered alone, so its bar buttons can be tapped. */
@Composable
internal fun WithTopBarActions(content: @Composable () -> Unit) {
  val holder = remember { TopBarActionsHolder() }
  CompositionLocalProvider(LocalTopBarActions provides holder) {
    Column {
      Row { holder.content?.invoke(this) }
      content()
    }
  }
}
