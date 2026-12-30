package com.os4.musiccover

import com.os4.musiccover.app.AppNightMode
import com.os4.musiccover.app.AppSettings
import com.os4.musiccover.app.LaunchBackground
import com.os4.musiccover.app.LocaleHelper
import com.os4.musiccover.app.LsposedService
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.os4.musiccover.ui.expressive.MusicStudio
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import com.os4.musiccover.app.ColorSchemeMode

class MainActivity : ComponentActivity() {

    /** Set once the first composition has run, so the splash can hand over to real content. */
    @Volatile
    private var uiReady = false

    private var settingsEpoch by mutableStateOf(0)

    override fun onResume() {
        super.onResume()
        settingsEpoch++
    }

    /**
     * Deliberately not applied the moment the theme setting changes: it is a configuration
     * change, so the activity is recreated and the switch visibly jumps. Doing it once the app
     * is off screen gets the same result - the splash is right on the next launch - with nobody
     * watching the recreate.
     */
    override fun onStop() {
        super.onStop()
        AppNightMode.apply(this, AppSettings.load(this).themeMode)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LocaleHelper.migrate(this)
        LsposedService.init(this)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        val savedSettings = AppSettings.load(this)

        // Two halves of the same fix for the white flash on launch: paint the window with the
        // colour the UI is about to draw on, and keep the system splash up until it has drawn.
        LaunchBackground.peek(this, savedSettings.themeMode)?.let {
            window.setBackgroundDrawable(ColorDrawable(it))
        }
        // And the third: the splash's own background is a theme attribute, resolved before any
        // of this runs, so it can only be steered through the configuration. Normally a no-op -
        // it only does anything the first launch after the theme mode changes.
        AppNightMode.apply(this, savedSettings.themeMode)
        // A config change (rotation, language) re-runs onCreate with no splash behind it, but
        // the hold only lasts until the composition is ready either way.
        holdSplashUntilContentIsReady()
        setContent {
            // Re-read on the way back from the theme screen, which saves its own changes while
            // this activity is stopped. Keyed on the epoch so the values follow it, and nothing
            // else does - the pager keeps its page and every other page keeps its state.
            val settings = remember(settingsEpoch) { AppSettings.load(this@MainActivity) }
            var themeMode by remember(settingsEpoch) {
                mutableStateOf(
                    try {
                        ColorSchemeMode.valueOf(settings.themeMode)
                    } catch (_: Exception) {
                        ColorSchemeMode.System
                    }
                )
            }
            MusicStudio(
                mode = themeMode,
                changeMode = {
                    themeMode = it
                    AppSettings.save(this@MainActivity, settings.copy(themeMode = it.name))
                },
                onReady = { color ->
                    LaunchBackground.remember(this@MainActivity, themeMode.name, color.toArgb())
                    uiReady = true
                },
            )
        }
    }

    private fun holdSplashUntilContentIsReady() {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    // Cancelling the draw makes ViewRootImpl schedule another traversal, so this
                    // re-asks every frame on its own until the condition holds.
                    if (!uiReady) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            }
        )
        content.postDelayed({ uiReady = true }, SPLASH_HOLD_MAX_MS)
    }

    private companion object {
        const val SPLASH_HOLD_MAX_MS = 1500L
    }
}
