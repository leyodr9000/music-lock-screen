package com.os4.musiccover

import com.os4.musiccover.app.AppNightMode
import com.os4.musiccover.app.AppSettings
import com.os4.musiccover.app.LaunchBackground
import com.os4.musiccover.app.LocaleHelper
import com.os4.musiccover.app.LsposedService
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.os4.musiccover.ui.expressive.MusicStudio
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import com.os4.musiccover.ui.screen.home.HomePageView
import com.os4.musiccover.ui.welcome.SplashIcon
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.ColorSchemeMode

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val language = LocaleHelper.getSavedLanguage(newBase)
        super.attachBaseContext(LocaleHelper.wrapContext(newBase, language))
    }

    /** Set once the first composition has run, so the splash can hand over to real content. */
    @Volatile
    private var uiReady = false

    /**
     * Where the system splash drew the app icon, read once as the splash goes away. The welcome
     * page starts its own mark from there, so the hand-over does not jump; measured rather than
     * assumed, because the platform draws that icon itself and a vendor can change where.
     */
    private val splashIcon = mutableStateOf<SplashIcon?>(null)

    /**
     * True once the system splash has actually gone. The welcome page waits for it instead of
     * counting from the process start: the platform keeps the splash up past the icon animation,
     * until the first frame is drawn and its own exit runs, so a timer started at launch played
     * the page's entrance behind the splash and finished before it went.
     */
    private val splashGone = mutableStateOf<Boolean?>(null)

    /** The platform splash object, kept only so the listener can be cleared on destroy. */
    private var activitySplash: Any? = null

    /**
     * Bumped every time this activity comes back to the front, read as a `remember` key in
     * `setContent` below, and handed to the home page as its resume signal.
     *
     * The theme screen is an activity of its own - the house pattern for a sub-screen - so it
     * saves what it changes while this one is stopped, and the settings this page holds were read
     * in `onCreate`. Coming home from a theme change without re-reading them would leave the app
     * drawn in the theme it had on the way out, until the next cold start.
     *
     * The home page reads it for the other half of the same moment: the module can be enabled,
     * disabled or restarted while the app is away, and a page that is up when the app comes back
     * re-asks rather than keeping the answer it had (HomePageView).
     */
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

    override fun onDestroy() {
        super.onDestroy()
        // The window usually takes the listener with it; clearing is for the times it does not
        // (multi-window, a window kept alive past the activity). By reflection, like the rest of
        // this: the type is SystemApi and not in the SDK this compiles against.
        runCatching {
            activitySplash?.let {
                it.javaClass.getMethod("clearOnExitAnimationListener").invoke(it)
            }
        }
        activitySplash = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        // Only a cold start has a splash to hand over; on a recreation the listener would wait
        // for an exit that never comes, on a window that no longer exists.
        if (savedInstanceState == null) readSplashIcon()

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

    /**
     * Takes over the splash's exit: reads the icon's place and size off the splash view, lets
     * the composition see them, and only then lets the splash go. Past API 31 the splash hands
     * its view out here instead of animating itself away.
     */
    private fun readSplashIcon() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            // Built at run time: R8 rewrites constant Class.forName arguments into this app's
            // own obfuscated names (see the module's notes on the same trap).
            //
            // From Android 15 the splash is an object reached through the activity -
            // Activity.getSplashScreen() - and its listener is a method on that object; the old
            // static SplashScreen.setOnExitAnimationListener(Window, listener) is gone, which is
            // why asking for it threw NoSuchMethodException.
            val activityClass = Class.forName(listOf("android", "app", "Activity").joinToString("."))
            val splash = activityClass.getMethod("getSplashScreen").invoke(this) ?: return
            activitySplash = splash
            val splashClass = Class.forName(listOf("android", "window", "SplashScreen").joinToString("."))
            // The listener is a nested interface: its binary name uses a dollar, not a dot.
            val listenerClass = Class.forName(splashClass.name + "\$OnExitAnimationListener")
            // The platform hands its splash view over here instead of animating it away. Both
            // the listener and the provider are SystemApi: present at run time, missing from the
            // public SDK that this compiles against.
            val listener = java.lang.reflect.Proxy.newProxyInstance(
                listenerClass.classLoader,
                arrayOf(listenerClass),
            ) { _, method, args ->
                if (method.name == "onSplashScreenExit" && args != null && args.isNotEmpty()) {
                    android.util.Log.i(SPLASH_LOG, "splash exit callback")
                    // The argument is the splash's own view; its icon is asked for directly. On
                    // a cold start the first frame can be asked before the icon has been laid
                    // out, so an empty answer is retried a frame later.
                    val splashView = args[0] as? View ?: return@newProxyInstance null
                    var attempts = 0
                    fun take() {
                        val icon = runCatching {
                            splashView.javaClass.getMethod("getIconView").invoke(splashView) as? View
                        }.getOrNull()
                        if ((icon == null || icon.width <= 0) && attempts < 3) {
                            attempts++
                            window.decorView.postDelayed({ take() }, 16)
                            return
                        }
                        if (icon != null && icon.width > 0) {
                            val at = IntArray(2)
                            icon.getLocationOnScreen(at)
                            android.util.Log.i(
                                SPLASH_LOG,
                                "icon w=${icon.width} h=${icon.height} at=${at[0]},${at[1]} (attempts=$attempts)",
                            )
                            splashIcon.value = SplashIcon(
                                centerX = at[0] + icon.width / 2f,
                                centerY = at[1] + icon.height / 2f,
                                size = icon.width.toFloat(),
                            )
                        }
                        // One frame for the welcome page to take the new place before the splash
                        // goes, so the mark is never drawn in the wrong spot.
                        window.decorView.postDelayed({
                            val removed = runCatching { splashView.javaClass.getMethod("remove").invoke(splashView) }
                            android.util.Log.i(SPLASH_LOG, "splash exit: removed=$removed")
                            // The view letting go of the window is the splash going, and it is
                            // what the page starts on. remove() takes effect on the next frame
                            // or two - measured at 27ms - so there is nothing to wait for past
                            // that. A fixed wait after remove() (300ms was tried) only left
                            // the mark standing still on an empty screen before it flew.
                            val removedAt = SystemClock.uptimeMillis()
                            val done = object : Runnable {
                                override fun run() {
                                    val elapsed = SystemClock.uptimeMillis() - removedAt
                                    // Not for ever: a view that never detaches would hold the
                                    // page still for the rest of the launch.
                                    if (splashView.isAttachedToWindow &&
                                        elapsed < SPLASH_DETACH_MAX_MS
                                    ) {
                                        window.decorView.postDelayed(this, 16)
                                        return
                                    }
                                    android.util.Log.i(SPLASH_LOG, "splash gone after ${elapsed}ms")
                                    splashGone.value = true
                                }
                            }
                            window.decorView.postDelayed(done, 16)
                        }, 32)
                    }
                    take()
                }
                null
            }
            splashClass
                .getMethod("setOnExitAnimationListener", listenerClass)
                .invoke(splash, listener)
            // There is a splash and it is being waited for. Without this the state stays null,
            // which reads as "no signal" and lets the entrance play behind the splash.
            splashGone.value = false
        } catch (e: Throwable) {
            // No listener: the splash goes by itself and the welcome page starts from the
            // platform's own numbers instead - splashGone stays null, which the page reads as
            // "no signal".
            android.util.Log.w(SPLASH_LOG, "splash listener unavailable", e)
        }
        // The listener is the signal. This is only for a platform that takes the listener and
        // never calls it, which would otherwise leave the page waiting for ever.
        window.decorView.postDelayed({
            if (splashGone.value != true) {
                android.util.Log.w(SPLASH_LOG, "splash listener never fired; falling back")
                splashGone.value = true
            }
        }, SPLASH_GONE_TIMEOUT_MS)
    }

    /**
     * Android 12+ shows a splash screen on a cold start and takes it away as soon as the app
     * draws its first frame - which, with Compose, is an empty window. Refusing that first draw
     * until the content is composed keeps the splash up instead, so the launch goes straight
     * from the splash to the UI with nothing blank in between.
     *
     * The timeout is the escape hatch: a launch must never be held hostage by a composition that
     * is slower than expected, so past it the window is shown with whatever it has.
     */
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

        /** How long to wait for a splash listener that was accepted but never called. */
        const val SPLASH_GONE_TIMEOUT_MS = 2000L

        const val SPLASH_LOG = "HMC-Splash"

        /** The longest wait for the splash view to leave the window on its own. */
        const val SPLASH_DETACH_MAX_MS = 1000L
    }
}
