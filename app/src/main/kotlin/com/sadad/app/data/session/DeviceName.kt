package com.sadad.app.data.session

import android.content.Context
import android.os.Build
import android.provider.Settings

/** The phone's user-given name from Android's global setting, or its model when unset. */
fun deviceName(context: Context): String {
  val given = Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
  return given?.trim()?.takeIf { it.isNotEmpty() } ?: Build.MODEL
}
