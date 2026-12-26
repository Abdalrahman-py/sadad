package com.sadad.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.sadad.app.feature.lock.AppLock
import com.sadad.app.feature.notifications.DueReminders
import com.sadad.app.feature.notifications.reminderDestination
import com.sadad.app.feature.settings.ThemePreference
import com.sadad.app.feature.updates.updateRoute
import com.sadad.app.ui.RecentsPrivacy
import com.sadad.app.ui.SadadApp
import com.sadad.app.ui.theme.LocalPaletteChoice
import com.sadad.app.ui.theme.PaletteChoice
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.app.ui.theme.ThemeCrossfade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
  private var launchIntent by mutableStateOf<Intent?>(null)

  /** The system splash stays until the first screen knows its route and theme. */
  @Volatile private var ready = false

  override fun onCreate(savedInstanceState: Bundle?) {
    installSplashScreen().setKeepOnScreenCondition { !ready }
    super.onCreate(savedInstanceState)
    // Never hold the splash past this, whatever the store is doing.
    lifecycleScope.launch {
      delay(SPLASH_LIMIT_MS)
      ready = true
    }
    launchIntent = intent
    // The ledger never becomes the app-switcher snapshot: recents keeps a picture of whatever was
    // on screen when the owner left, and that picture is his customers' balances. Unlike
    // FLAG_SECURE this only covers the recents thumbnail, so the owner can still screenshot a
    // receipt to send it (#177). API 33+ turns the picture off; below it RecentsPrivacy secures
    // the window only while the app is not in front.
    RecentsPrivacy.attach(this)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
    observeNotificationPermission()
    lifecycleScope.launch {
      val graph = withContext(Dispatchers.IO) { (application as SadadApplication).graph }
      repeatOnLifecycle(Lifecycle.State.STARTED) { graph.syncWhileVisible() }
    }
    setContent {
      var destination by remember { mutableStateOf<Any?>(null) }
      val request = launchIntent
      LaunchedEffect(request) {
        destination = null
        destination =
            withContext(Dispatchers.IO) {
              val graph = (application as SadadApplication).graph
              (if (BuildConfig.SELF_UPDATE) updateRoute(graph, request) else null)
                  ?: reminderDestination(graph, request, DueReminders.get(applicationContext))
            }
      }
      val route = destination
      val saved by remember {
        val preference = ThemePreference.get(applicationContext)
        preference.theme.combine(preference.palette, ::Pair)
      }
          .collectAsState(null)
      val systemDark = isSystemInDarkTheme()
      var drawn by remember { mutableStateOf(false) }
      val target =
          (saved?.first?.isDark(systemDark) ?: systemDark) to
              (saved?.second ?: PaletteChoice.DEFAULT)
      ThemeCrossfade(target, animate = drawn) { (dark, palette) ->
        // The system bars follow the chosen theme, not the device's night mode.
        DisposableEffect(dark) {
          enableEdgeToEdge(
              statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
              navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
          )
          onDispose {}
        }
        // Hold the splash until the saved theme is read, so a saved dark theme never flashes light.
        if (route == null || saved == null) Splash(dark)
        else {
          SideEffect {
            ready = true
            drawn = true
          }
          CompositionLocalProvider(LocalPaletteChoice provides palette) {
            key(route, request) { SadadApp(startDestination = route, dark = dark) }
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    launchIntent = intent
  }

  override fun onDestroy() {
    super.onDestroy()
    // A finished activity is a closed app: the lock is armed at once, even inside the same process.
    if (isFinishing) AppLock.get(this).lockNow()
  }

  private fun observeNotificationPermission() {
    if (Build.VERSION.SDK_INT < 33) return
    lifecycleScope.launch {
      val accounts =
          withContext(Dispatchers.IO) { (application as SadadApplication).graph.accounts }
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        accounts.state.collect { file ->
          if (!file.notificationsAsked && file.accounts.any { it.sealedRefreshToken != null }) {
            accounts.setNotificationsAsked()
            if (
                ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
              requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
            }
          }
        }
      }
    }
  }
}

private const val SPLASH_LIMIT_MS = 6_000L

/** The system navigation bar's scrims, as `enableEdgeToEdge` uses by default. */
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

/** Shown while the accounts and the saved theme are read off the main thread. */
@Composable
private fun Splash(dark: Boolean) {
  SadadTheme(dark = dark) { Surface(modifier = Modifier.fillMaxSize()) {} }
}
