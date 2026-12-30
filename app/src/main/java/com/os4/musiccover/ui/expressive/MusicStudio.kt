@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.os4.musiccover.ui.expressive

import android.app.Activity
import android.app.BroadcastOptions
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.os4.musiccover.BuildConfig
import com.os4.musiccover.PlayerExclusions
import com.os4.musiccover.SystemColors
import com.os4.musiccover.R
import com.os4.musiccover.app.LocaleHelper
import com.os4.musiccover.app.LsposedService
import com.os4.musiccover.app.ModuleBridge
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.os4.musiccover.app.ColorSchemeMode
import kotlin.math.*

internal data class LockOptions(
    val enabled: Boolean = true, val cover: Boolean = true, val style: Int = 0, val coverChoice: Int = 0,
    val bias: Float = .34f, val coverHeight: Float = 1f, val clock: Boolean = true, val compact: Boolean = true, val lyrics: Boolean = true,
    val fullShade: Boolean = false, val fingerprint: Int = 0, val playerGap: Int = -1,
    val pillGap: Int = -1, val pillFirst: Boolean = false, val scrollTitle: Boolean = true,
    val keep: Boolean = true, val translate: Boolean = true, val online: Boolean = false,
    val gap: Int = 22, val seconds: Int = 0, val sweep: Boolean = true, val duet: Boolean = true,
    val align: Int = 0, val size: Float = 25f, val neighborSize: Float = surroundingDefault(size),
    val excludedPlayers: Set<String> = emptySet(),
    val systemColors: Int = 0,
) {
    // Preserve lyric_clock (including its original polarity) for older modules.
    val colorScope get() = systemColors or if (clock) 0 else SystemColors.CLOCK

    fun withColorScope(mask: Int) = copy(
        systemColors = SystemColors.valid(mask) and SystemColors.CLOCK.inv(),
        clock = SystemColors.valid(mask) and SystemColors.CLOCK == 0
    )

    fun resetDisplay() = LockOptions(enabled = enabled, online = online, excludedPlayers = excludedPlayers)

    fun write(prefs: SharedPreferences, remote: Boolean) = prefs.edit()
        .putBoolean(if (remote) "enabled" else "lock_enabled", enabled)
        .putBoolean(if (remote) "online" else "lock_online", online)
        .putString(PlayerExclusions.KEY, PlayerExclusions.encode(excludedPlayers))
        .putInt("cover_choice", coverChoice)
        .putFloat("cover_height", coverHeight)
        .putInt("player_gap_dp", playerGap)
        .putInt("pill_gap_dp", pillGap)
        .putBoolean("pill_position_first", pillFirst)
        .putBoolean("scroll_title", scrollTitle)
        .putBoolean("notification_full_shade", fullShade)
        .putInt("fingerprint_style", fingerprint)
        .putInt(SystemColors.KEY, systemColors)
        .putBoolean(SystemColors.SPLIT, true)
        .putBoolean("cover", cover).putInt("style", style).putFloat("bias", bias)
        .putBoolean("lyrics", lyrics).putBoolean("translation", translate)
        .putBoolean("compact_player", compact).putBoolean("lyric_clock", clock).putBoolean("lyric_keep", keep)
        .putInt("lyric_gap", gap).putInt("lyric_seconds", seconds).putBoolean("lyric_sweep", sweep)
        .putBoolean("lyric_duet", duet)
        .putFloat("neighbor_size", neighborSize)
        .putInt("align", align).putFloat("size", size)
        .remove(if (remote) "demo" else "lock_demo")

    companion object {
        private fun surroundingDefault(size: Float) = (size * .87f).roundToInt().toFloat()

        fun load(p: SharedPreferences): LockOptions {
            val current = p.getFloat("size", 25f).coerceIn(18f, 36f)
            return LockOptions(
                enabled = p.getBoolean("lock_enabled", true),
                excludedPlayers = PlayerExclusions.decode(p.getString(PlayerExclusions.KEY, "")),
                systemColors = SystemColors.fromSaved(p.getInt(SystemColors.KEY, 0),
                    p.getBoolean(SystemColors.SPLIT, false)) and SystemColors.CLOCK.inv(),
                coverChoice = p.getInt("cover_choice", 0),
                coverHeight = p.getFloat("cover_height", 1f).takeIf { it.isFinite() }?.coerceIn(.5f, 1f) ?: 1f,
                playerGap = p.getInt("player_gap_dp", -1).takeIf { it in 0..4096 } ?: -1,
                pillGap = p.getInt("pill_gap_dp", -1).takeIf { it in 0..4096 } ?: -1,
                pillFirst = p.getBoolean("pill_position_first", false),
                scrollTitle = p.getBoolean("scroll_title", true),
                fullShade = p.getBoolean("notification_full_shade", false),
                fingerprint = p.getInt("fingerprint_style", 0).takeIf { it in 0..2 } ?: 0,
                cover = p.getBoolean("cover", true), style = p.getInt("style", 0).coerceIn(0, 2),
                bias = p.getFloat("bias", .34f).coerceIn(0f, 1f), clock = p.getBoolean("lyric_clock", true),
                compact = p.getBoolean("compact_player", true), lyrics = p.getBoolean("lyrics", true), keep = p.getBoolean("lyric_keep", true),
                translate = p.getBoolean("translation", true), online = p.getBoolean("lock_online", false),
                gap = p.getInt("lyric_gap", 22).coerceIn(4, 48),
                seconds = p.getInt("lyric_seconds", 0).takeIf { it in holdTimes } ?: 0,
                sweep = p.getBoolean("lyric_sweep", true),
                duet = p.getBoolean("lyric_duet", true),
                align = p.getInt("align", 0).coerceIn(0, 2), size = current,
                neighborSize = p.getFloat("neighbor_size", surroundingDefault(current)).coerceIn(14f, 36f)
            )
        }
    }
}

private enum class Sheet { COVER, FINGERPRINT, NOTIFICATIONS, HOLD, THEME, LANGUAGE, HELP, RESET, NETWORK, RESTART, DIAGNOSTICS }
private enum class StudioPage { HOME, STYLE, PROVIDERS, ABOUT, PLAYER, PILL, EXCLUSIONS, COLORS }

internal fun MotionScheme.pageMotion(forward: Boolean): ContentTransform {
    val sign = if (forward) 1 else -1
    return (slideInHorizontally(spring(.59f, 360f)) { it * sign / 10 } +
        scaleIn(spring(.46f, 330f), initialScale = .90f) +
        fadeIn(defaultEffectsSpec())) togetherWith
        (slideOutHorizontally(defaultSpatialSpec()) { -it * sign / 10 } +
            fadeOut(fastEffectsSpec()))
}

@Composable
private fun Reveal(visible: Boolean, content: @Composable () -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spring(.64f, 380f), expandFrom = Alignment.Top) +
            fadeIn(motion.slowEffectsSpec()),
        exit = shrinkVertically(motion.defaultSpatialSpec(), shrinkTowards = Alignment.Top) +
            fadeOut(motion.fastEffectsSpec())
    ) { content() }
}

@Composable
private fun studioColor(color: Color) =
    animateColorAsState(color, MaterialTheme.motionScheme.fastEffectsSpec())

private enum class Sync { WAITING, SAVING, SAVED, FAILED }

// The module can be unreachable after a SystemUI exit. Keep only UI actions,
// never application lists or text typed by the user, on the settings side.
private fun recentActions(context: Context): List<String> {
    val now = System.currentTimeMillis()
    return context.getSharedPreferences("studio_diagnostics", 0).getString("actions", "")
        .orEmpty().lineSequence().filter { line ->
            val time = line.substringBefore(' ').toLongOrNull() ?: return@filter false
            now - time in 0L..86_400_000L
        }.take(16).toList()
}

private fun recordStudioAction(context: Context, action: String) {
    val rows = listOf("${System.currentTimeMillis()} $action") + recentActions(context).take(15)
    context.getSharedPreferences("studio_diagnostics", 0).edit()
        .putString("actions", rows.joinToString("\n")).apply()
}

@Composable
internal fun MusicStudio(mode: ColorSchemeMode, changeMode: (ColorSchemeMode) -> Unit, onReady: (Color) -> Unit) {
    val context = LocalContext.current
    // Retain display preferences from earlier builds.
    val prefs = remember { context.getSharedPreferences("studio_preview", 0) }
    var options by remember { mutableStateOf(LockOptions.load(prefs)) }
    fun edit(next: LockOptions) {
        if (options == next) return
        if (next.playerGap != options.playerGap || next.pillGap != options.pillGap ||
            next.pillFirst != options.pillFirst || next.coverChoice != options.coverChoice ||
            next.fingerprint != options.fingerprint || next.enabled != options.enabled) {
            recordStudioAction(context, "edit enabled=${next.enabled} dp=${next.playerGap}/${next.pillGap}" +
                " pillFirst=${next.pillFirst} cover=${next.cover}/${next.style} fp=${next.fingerprint}")
        }
        options = next
        next.write(prefs, remote = false).apply()
    }
    var dynamic by remember { mutableStateOf(prefs.getBoolean("dynamic", true)) }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    val themeIndex = when (mode) {
        ColorSchemeMode.Light, ColorSchemeMode.MonetLight -> 1
        ColorSchemeMode.Dark, ColorSchemeMode.MonetDark -> 2
        else -> 0
    }
    val dark = if (themeIndex == 0) isSystemInDarkTheme() else themeIndex == 2
    val colors = remember(dynamic, dark, androidx.compose.ui.platform.LocalConfiguration.current) {
        when {
            dynamic && dark -> dynamicDarkColorScheme(context)
            dynamic -> dynamicLightColorScheme(context)
            dark -> darkColorScheme()
            else -> expressiveLightColorScheme()
        }
    }
    val window = (LocalView.current.context as? Activity)?.window
    LaunchedEffect(colors, mode) {
        window?.let {
            WindowCompat.getInsetsController(it, it.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        onReady(colors.surface)
    }
    val service by LsposedService.service.collectAsState()
    var retry by remember { mutableIntStateOf(0) }
    val view = LocalView.current
    var check by remember { mutableIntStateOf(0) }
    var fingerprintState by remember { mutableStateOf("") }
    DisposableEffect(view) {
        val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { if (it) check++ }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }
    LaunchedEffect(check, service, sheet == Sheet.FINGERPRINT) {
        fingerprintState = requestSystemUi(context, fingerprintOnly = true)
    }
    val conflict = fingerprintState in setOf("alpha", "size", "transform", "drawable")
    val unavailable = fingerprintState == "unsupported"
    var sync by remember { mutableStateOf(Sync.WAITING) }
    var language by remember(context) { mutableStateOf(LocaleHelper.getSavedLanguage(context)) }
    LaunchedEffect(service, options, retry, language) {
        val current = service
        if (current == null) {
            sync = Sync.WAITING
            return@LaunchedEffect
        }
        val snapshot = options
        val locale = language.code
        sync = Sync.SAVING
        val written = withContext(Dispatchers.IO) {
            runCatching { snapshot.write(current.getRemotePreferences("pixel_lock"), remote = true)
                .putString("display_language", locale).commit() }
                .getOrDefault(false)
        }
        sync = if (written) Sync.SAVED else Sync.FAILED
    }

    MaterialExpressiveTheme(colorScheme = colors) {
        val scroll = rememberScrollState()
        var page by rememberSaveable { mutableStateOf(StudioPage.HOME) }
        fun home() { page = StudioPage.HOME }
        BackHandler(enabled = page != StudioPage.HOME) { home() }
        val motion = MaterialTheme.motionScheme
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        var restarting by remember { mutableStateOf(false) }
        AnimatedContent(page, Modifier.fillMaxSize(), label = "studio navigation",
            transitionSpec = {
                motion.pageMotion(targetState != StudioPage.HOME)
            }) { destination ->
            if (destination == StudioPage.ABOUT) {
                ProjectAbout(::home)
            } else if (destination == StudioPage.PROVIDERS) {
                LyricProviders(::home)
            } else if (destination == StudioPage.COLORS) {
                SystemColorsPage(options.colorScope, { edit(options.withColorScope(it)) }, ::home,
                    sync == Sync.FAILED, { retry++ }, conflict || unavailable)
            } else if (destination == StudioPage.EXCLUSIONS) {
                ExcludedAppsPage(options.excludedPlayers, { pkg, checked ->
                    val current = options.excludedPlayers
                    edit(options.copy(excludedPlayers = if (checked) current + pkg else current - pkg))
                }, ::home, sync == Sync.FAILED, { retry++ })
            } else if (destination == StudioPage.PLAYER || destination == StudioPage.PILL) {
                val pill = destination == StudioPage.PILL
                PlayerPositionPage(options, pill, {
                    edit(if (pill) options.copy(pillGap = it, pillFirst = it >= 0)
                         else options.copy(playerGap = it, pillFirst = false))
                }, ::home, check, sync == Sync.FAILED, { retry++ })
            } else if (destination == StudioPage.STYLE) {
                LyricStylePage(options, ::edit, sync, { retry++ }, ::home)
            } else {
                Scaffold(containerColor = colors.surface, snackbarHost = { SnackbarHost(snackbar) }, topBar = {
                    Surface(color = if (scroll.value > 2) colors.surfaceContainer else colors.surface) {
                        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                                Text(str(R.string.app_name), Modifier.semantics { heading() },
                                    style = if (str(R.string.app_name).length > 10) MaterialTheme.typography.titleLarge
                                        else MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Text("v${BuildConfig.VERSION_NAME}", color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(onClick = { sheet = Sheet.THEME }) {
                                Icon(Icons.Rounded.Palette, str(R.string.music_appearance))
                            }
                            IconButton(onClick = { sheet = Sheet.HELP }) {
                                Icon(Icons.AutoMirrored.Rounded.HelpOutline, str(R.string.music_help))
                            }
                            Box {
                                var expanded by remember { mutableStateOf(false) }
                                IconButton(onClick = { expanded = true }) {
                                    Icon(Icons.Rounded.MoreVert, str(R.string.music_more))
                                }
                                DropdownMenu(expanded, { expanded = false }, shape = RoundedCornerShape(22.dp)) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                                        text = { Text(str(R.string.music_restart)) },
                                        enabled = !restarting && sync != Sync.SAVING,
                                        onClick = { expanded = false; sheet = Sheet.RESTART })
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Language, null) },
                                        text = { Text(str(R.string.settings_language)) },
                                        onClick = { expanded = false; sheet = Sheet.LANGUAGE })
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Troubleshoot, null) },
                                        text = { Text(str(R.string.music_diagnostics)) },
                                        onClick = { expanded = false; sheet = Sheet.DIAGNOSTICS })
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Info, null) },
                                        text = { Text(str(R.string.music_about, str(R.string.app_name))) },
                                        onClick = { expanded = false; page = StudioPage.ABOUT })
                                }
                            }
                        }
                    }
                }) { insets ->
                    Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
                        Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(scroll)
                            .padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 28.dp)) {
                            val s = options
                            Master(s.enabled, sync) { edit(s.copy(enabled = it)) }
                            if (sync == Sync.FAILED) TextButton(onClick = { retry++ }) {
                                Icon(Icons.Rounded.Refresh, null)
                                Text(str(R.string.music_retry))
                            }
                            if (!s.enabled || ((!s.cover || s.style == 2) && !s.lyrics)) {
                                Text(str(if (!s.enabled) R.string.music_edit else R.string.music_none),
                                    Modifier.padding(start = 12.dp, top = 10.dp), color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                            Section(R.string.music_layout_section)
                            SettingsCluster {
                                PositionLinks(s.playerGap, s.pillGap,
                                    { page = StudioPage.PLAYER }, { page = StudioPage.PILL })
                                LinkRow(R.string.music_fingerprint, Icons.Rounded.Fingerprint,
                                    detail = if (conflict) str(R.string.music_fp_external) else null,
                                    value = str(if (conflict || unavailable) R.string.music_fp_skip
                                        else fingerprintLabels[s.fingerprint])) {
                                    sheet = Sheet.FINGERPRINT
                                }
                            }
                            Section(R.string.music_playback_section)
                            SettingsCluster {
                                LinkRow(R.string.music_album, Icons.Rounded.Album,
                                    value = str(if (s.cover) coverLabels[s.style] else R.string.music_off)) {
                                    sheet = Sheet.COVER
                                }
                                LinkRow(R.string.excluded_apps, Icons.Rounded.Apps,
                                    value = if (s.excludedPlayers.isEmpty()) str(R.string.excluded_none)
                                        else str(R.string.excluded_count, s.excludedPlayers.size)) {
                                    page = StudioPage.EXCLUSIONS
                                }
                                LinkRow(R.string.colors_title, Icons.Rounded.Palette,
                                    detail = str(R.string.colors_brief),
                                    value = if (s.colorScope == 0) str(R.string.music_off)
                                        else str(R.string.colors_count, s.colorScope.countOneBits())) {
                                    page = StudioPage.COLORS
                                }
                                Setting(R.string.music_scroll_title, Icons.AutoMirrored.Rounded.Subject, s.scrollTitle) {
                                    edit(s.copy(scrollTitle = it))
                                }
                                Setting(R.string.music_compact, Icons.Rounded.PlayCircle, s.compact) {
                                    edit(s.copy(compact = it))
                                }
                                LinkRow(R.string.music_notifications, Icons.Rounded.Notifications,
                                    value = str(if (s.fullShade) R.string.music_full_shade else R.string.music_half_shade)) {
                                    sheet = Sheet.NOTIFICATIONS
                                }
                            }
                            Section(R.string.lyrics_section)
                            SettingsCluster {
                                Setting(R.string.music_words, Icons.Rounded.Lyrics, s.lyrics) { edit(s.copy(lyrics = it)) }
                                LinkRow(R.string.music_provider_title, Icons.Rounded.Extension) {
                                    page = StudioPage.PROVIDERS
                                }
                                Reveal(s.lyrics) {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        LinkRow(R.string.music_format, Icons.Rounded.FormatSize,
                                            detail = str(R.string.music_format_summary, str(alignLabels[s.align]),
                                                s.size.roundToInt(), s.neighborSize.roundToInt(), s.gap)) {
                                            page = StudioPage.STYLE
                                        }
                                        Setting(R.string.music_sweep, Icons.Rounded.GraphicEq, s.sweep) {
                                            edit(s.copy(sweep = it))
                                        }
                                        Setting(R.string.lyrics_trans, Icons.Rounded.Translate, s.translate) {
                                            edit(s.copy(translate = it))
                                        }
                                        LinkRow(R.string.music_hold_short, Icons.Rounded.LightMode,
                                            value = if (s.keep) holdLabel(s.seconds) else str(R.string.music_off)) {
                                            sheet = Sheet.HOLD
                                        }
                                        Setting(R.string.music_online, Icons.Rounded.CloudDownload, s.online, R.string.music_online_hint) {
                                            if (it) sheet = Sheet.NETWORK else edit(s.copy(online = false))
                                        }
                                    }
                                }
                            }
                            TextButton(onClick = { sheet = Sheet.RESET }, modifier = Modifier.align(Alignment.CenterHorizontally)
                                .padding(top = 14.dp)) {
                                Icon(Icons.Rounded.Restore, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(str(R.string.music_reset))
                            }
                        }
                    }
                }
            }
        }

        fun dismiss() { sheet = null }
        when (sheet) {
            Sheet.COVER -> OptionsSheet(R.string.music_album, ::dismiss) {
                val s = options
                Group { Setting(R.string.music_cover, Icons.Rounded.Album, s.cover) { edit(s.copy(cover = it)) } }
                Reveal(s.cover) {
                    Column(Modifier.padding(top = 18.dp)) {
                        Choices(coverLabels, s.style,
                            listOf(Icons.Rounded.Fullscreen, Icons.Rounded.CropSquare, Icons.Rounded.Wallpaper)) {
                            // Re-selecting the current style also leaves the lyric or collapsed page.
                            edit(s.copy(style = it, coverChoice = s.coverChoice + 1))
                        }
                        Reveal(s.style != 2) {
                            Adjust(if (s.style == 1) R.string.music_cover_size else R.string.music_cover_height,
                                s.coverHeight, .5f..1f, true) { edit(s.copy(coverHeight = it)) }
                        }
                        Reveal(s.style == 0) {
                            Adjust(R.string.cover_bias, s.bias, 0f..1f, true) { edit(s.copy(bias = it)) }
                        }
                    }
                }
            }
            Sheet.FINGERPRINT -> OptionsSheet(R.string.music_fingerprint, ::dismiss) {
                if (conflict || unavailable) {
                    Text(str(if (conflict) R.string.music_fp_conflict else R.string.music_fp_unsupported),
                        style = MaterialTheme.typography.bodyLarge)
                } else {
                    Choices(fingerprintLabels, options.fingerprint,
                        listOf(Icons.Rounded.Circle, Icons.Rounded.Fingerprint, Icons.Rounded.VisibilityOff)) {
                        edit(options.copy(fingerprint = it))
                    }
                    Text(str(R.string.music_fingerprint_hint), Modifier.padding(top = 16.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Sheet.NOTIFICATIONS -> OptionsSheet(R.string.music_notifications, ::dismiss) {
                Choices(listOf(R.string.music_half_shade, R.string.music_full_shade),
                    if (options.fullShade) 1 else 0,
                    listOf(Icons.Rounded.VerticalAlignTop, Icons.Rounded.ExpandMore)) {
                    edit(options.copy(fullShade = it == 1))
                }
                Text(str(if (options.fullShade) R.string.music_full_hint else R.string.music_half_hint),
                    Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Sheet.HOLD -> OptionsSheet(R.string.music_hold_short, ::dismiss) {
                val s = options
                Group {
                    Setting(R.string.music_hold, Icons.Rounded.LightMode, s.keep, R.string.music_hold_hint) {
                        edit(s.copy(keep = it))
                    }
                }
                Reveal(s.keep) {
                    HoldDuration(s.seconds) { edit(s.copy(seconds = it)) }
                }
            }
            Sheet.LANGUAGE -> OptionsSheet(R.string.settings_language, ::dismiss) {
                val choices = listOf(LocaleHelper.Language.SYSTEM, LocaleHelper.Language.ZH_CN, LocaleHelper.Language.EN)
                Choices(listOf(R.string.music_language_system, R.string.language_zh_cn, R.string.language_en),
                    choices.indexOf(language), listOf(Icons.Rounded.Settings, Icons.Rounded.Language, Icons.Rounded.Language)) {
                    dismiss()
                    language = choices[it]
                    LocaleHelper.setLanguage(context, language)
                }
            }
            Sheet.THEME -> OptionsSheet(R.string.music_appearance, ::dismiss) {
                Choices(listOf(R.string.music_theme_auto, R.string.theme_light, R.string.theme_dark), themeIndex,
                    listOf(Icons.Rounded.BrightnessAuto, Icons.Rounded.LightMode, Icons.Rounded.DarkMode)) {
                    changeMode(listOf(ColorSchemeMode.System, ColorSchemeMode.Light, ColorSchemeMode.Dark)[it])
                }
                Spacer(Modifier.height(16.dp))
                Group {
                    Setting(R.string.music_dynamic, Icons.Rounded.Palette, dynamic) {
                        dynamic = it
                        prefs.edit().putBoolean("dynamic", it).apply()
                    }
                }
            }
            Sheet.HELP -> AlertDialog(onDismissRequest = ::dismiss,
                icon = { Icon(Icons.Rounded.Lock, null) }, title = { Text(str(R.string.music_help)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(str(R.string.music_provider_title), style = MaterialTheme.typography.titleMedium, color = colors.primary)
                        Text(str(R.string.music_provider))
                        Text(str(R.string.music_usage), style = MaterialTheme.typography.titleMedium, color = colors.primary)
                        Text(str(R.string.music_guide))
                    }
                },
                confirmButton = { TextButton(onClick = ::dismiss) { Text(str(R.string.music_done)) } })
            Sheet.DIAGNOSTICS -> DiagnosticDialog(::dismiss)
            Sheet.RESTART -> AlertDialog(onDismissRequest = ::dismiss,
                icon = { Icon(Icons.Rounded.RestartAlt, null) },
                title = { Text(str(R.string.music_restart_title)) },
                text = { Text(str(R.string.music_restart_body)) },
                confirmButton = {
                    val restartError = str(R.string.music_restart_failed)
                    Button(enabled = !restarting, onClick = {
                        dismiss()
                        restarting = true
                        recordStudioAction(context, "SystemUI restart requested in studio")
                        scope.launch {
                            val ok = try {
                                withContext(Dispatchers.IO) { ModuleBridge.restartSystemUi() }
                            } finally {
                                restarting = false
                            }
                            recordStudioAction(context, "SystemUI restart command success=$ok")
                            if (!ok) snackbar.showSnackbar(restartError)
                        }
                    }) { Text(str(R.string.music_restart_action)) }
                },
                dismissButton = { TextButton(onClick = ::dismiss) { Text(str(R.string.rules_cancel)) } })
            Sheet.NETWORK, Sheet.RESET -> {
                val network = sheet == Sheet.NETWORK
                AlertDialog(onDismissRequest = ::dismiss,
                    icon = { Icon(if (network) Icons.Rounded.CloudDownload else Icons.Rounded.Restore, null) },
                    title = { Text(str(if (network) R.string.music_consent else R.string.music_reset_title)) },
                    text = { Text(str(if (network) R.string.music_privacy else R.string.music_reset_text)) },
                    confirmButton = {
                        Button(onClick = {
                            edit(if (network) options.copy(online = true) else options.resetDisplay())
                            dismiss()
                        }) { Text(str(if (network) R.string.music_allow else R.string.music_reset_ok)) }
                    },
                    dismissButton = { TextButton(onClick = ::dismiss) { Text(str(R.string.rules_cancel)) } })
            }
            null -> Unit
        }
    }
}

@Composable
private fun Master(enabled: Boolean, sync: Sync, update: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by studioColor(if (enabled) c.primaryContainer else c.surfaceContainerHigh)
    val fg by studioColor(if (enabled) c.onPrimaryContainer else c.onSurfaceVariant)
    val twist by animateFloatAsState(if (enabled) 0f else -42f,
        spring(.4f, 430f), label = "logo rotation")
    val label = str(R.string.music_master)
    Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(30.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 88.dp)
            .semantics { contentDescription = label }
            .toggleable(enabled, role = Role.Switch, onValueChange = update)
            .padding(start = 15.dp, end = 17.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val accent by studioColor(if (enabled) c.onPrimaryContainer else c.outline)
            // The adaptive mask includes extra space around the symbol for launcher motion.
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_launcher_monochrome), null,
                    Modifier.requiredSize(92.dp).rotate(twist).scale(1f + twist * .003f), tint = accent)
            }
            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                Text(str(if (enabled) R.string.music_on else R.string.music_off),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(str(when (sync) {
                    Sync.WAITING -> R.string.music_wait
                    Sync.SAVING -> R.string.music_saving
                    Sync.SAVED -> R.string.music_synced
                    Sync.FAILED -> R.string.music_failed
                }), style = MaterialTheme.typography.bodySmall,
                    color = if (sync == Sync.FAILED) c.error else fg)
            }
            Switch(enabled, null, thumbContent = if (enabled) {
                { Icon(Icons.Rounded.Check, null, Modifier.size(17.dp)) }
            } else null)
        }
    }
}

@Composable internal fun Section(label: Int) {
    Text(str(label), Modifier.padding(start = 12.dp, top = 17.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
}

@Composable internal fun Group(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(26.dp)) { Column(content = content) }
}

@Composable internal fun Rule() {
    HorizontalDivider(Modifier.padding(start = 62.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(.65f))
}

private val fingerprintLabels = listOf(R.string.music_fp_default, R.string.music_fp_icon, R.string.music_fp_hidden)
private val coverLabels = listOf(R.string.music_full, R.string.music_square, R.string.music_wall)
private val alignLabels = listOf(R.string.lyrics_align_left, R.string.lyrics_align_center, R.string.lyrics_align_right)

@Composable internal fun SettingsCluster(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)),
        verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
}

@Composable internal fun Setting(id: Int, icon: ImageVector, checked: Boolean, detail: Int? = null,
                                update: (Boolean) -> Unit) {
    StudioRow(id, icon, detail?.let { str(it) }, checked, { update(!checked) }) {
        Switch(checked, null)
    }
}

@Composable private fun LinkRow(id: Int, icon: ImageVector, detail: String? = null,
                                value: String? = null, open: () -> Unit) {
    StudioRow(id, icon, detail, null, open) {
        if (value != null) {
            Text(value, Modifier.widthIn(max = 122.dp), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End)
            Spacer(Modifier.width(6.dp))
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun StudioRow(id: Int, icon: ImageVector, detail: String?, checked: Boolean?,
                                   click: () -> Unit, trailing: @Composable RowScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val compression by animateFloatAsState(if (pressed) .952f else 1f,
        spring(.41f, 560f), label = "row compression")
    val curve by animateDpAsState(if (pressed) 30.dp else 6.dp,
        MaterialTheme.motionScheme.fastSpatialSpec(), label = "row press")
    val bg by studioColor(if (pressed) c.secondaryContainer else c.surfaceContainer)
    val ink by studioColor(if (checked == false) c.onSurfaceVariant else c.primary)
    val behavior = if (checked == null) Modifier.clickable(interactionSource = source,
        indication = LocalIndication.current, role = Role.Button, onClick = click)
    else Modifier.toggleable(checked, interactionSource = source, indication = LocalIndication.current,
        role = Role.Switch) { click() }
    Row(Modifier.fillMaxWidth().heightIn(min = if (detail == null) 56.dp else 68.dp)
        .graphicsLayer { scaleX = compression; scaleY = 1f + 1.55f * (compression - 1f) }
        .clip(RoundedCornerShape(curve.coerceAtLeast(0.dp))).background(bg).then(behavior)
        .padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
            Text(str(id), style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            if (detail != null) Text(detail, Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable private fun OptionsSheet(title: Int, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = state,
        containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(str(title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 18.dp).semantics { heading() })
            content()
            Button(onClick = {
                scope.launch {
                    state.hide()
                    if (!state.isVisible) dismiss()
                }
            }, modifier = Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(min = 50.dp)) {
                Text(str(R.string.music_done))
            }
        }
    }
}

@Composable private fun LyricStylePage(s: LockOptions, edit: (LockOptions) -> Unit, sync: Sync,
                                       retry: () -> Unit, back: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Scaffold(containerColor = colors.surface, topBar = {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.music_back))
            }
            Text(str(R.string.music_format), Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (sync == Sync.FAILED) TextButton(onClick = retry) { Text(str(R.string.music_retry)) }
        }
    }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
                Section(R.string.lyrics_align)
                Choices(alignLabels, s.align, listOf(Icons.AutoMirrored.Rounded.FormatAlignLeft, Icons.Rounded.FormatAlignCenter,
                    Icons.AutoMirrored.Rounded.FormatAlignRight)) { edit(s.copy(align = it)) }
                Spacer(Modifier.height(12.dp))
                Group {
                    Setting(R.string.music_duet, Icons.Rounded.People, s.duet, R.string.music_duet_hint) {
                        edit(s.copy(duet = it))
                    }
                }
                Section(R.string.music_type_section)
                SettingsCluster {
                    SliderRow(R.string.music_size, s.size, 18f..36f) { edit(s.copy(size = it)) }
                    SliderRow(R.string.music_neighbor_size, s.neighborSize, 14f..36f) { edit(s.copy(neighborSize = it)) }
                    SliderRow(R.string.music_gap, s.gap.toFloat(), 4f..48f, "dp") {
                        edit(s.copy(gap = it.roundToInt()))
                    }
                }
            }
        }
    }
}

@Composable private fun SliderRow(id: Int, value: Float, range: ClosedFloatingPointRange<Float>,
                                   unit: String = "sp", change: (Float) -> Unit) {
    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Box(Modifier.padding(horizontal = 18.dp).padding(bottom = 10.dp)) {
            Adjust(id, value, range, false, unit, change)
        }
    }
}

@Composable private fun Choices(labels: List<Int>, selected: Int, icons: List<ImageVector>, choose: (Int) -> Unit) {
    val names = labels.map { str(it) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelLarge
    val widest = names.maxOf { measurer.measure(it, style, softWrap = false).size.width }
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        // Account for the leading icon, its gap and padding before choosing a single row.
        val required = (with(density) { widest.toDp() } + 36.dp) * names.size + 4.dp * (names.size - 1)
        if (maxWidth < required) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                names.forEachIndexed { i, name ->
                    Choice(Modifier.fillMaxWidth(), name, icons[i], i == selected, i == 0, i == names.lastIndex,
                        vertical = true) { choose(i) }
                }
            }
        } else {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                names.forEachIndexed { i, name ->
                    Choice(Modifier.weight(1f).fillMaxHeight(), name, icons[i], i == selected, i == 0,
                        i == names.lastIndex, vertical = false) { choose(i) }
                }
            }
        }
    }
}

@Composable private fun Choice(modifier: Modifier, name: String, icon: ImageVector, active: Boolean,
                               first: Boolean, last: Boolean, vertical: Boolean, choose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val corner by animateDpAsState(if (active) 28.dp else 7.dp,
        MaterialTheme.motionScheme.fastSpatialSpec(), label = "choice corner")
    val tint by studioColor(if (active) c.primary else c.surfaceContainerHighest)
    val ink by studioColor(if (active) c.onPrimary else c.onSurfaceVariant)
    val start = if (first) 28.dp else corner.coerceAtLeast(0.dp)
    val end = if (last) 28.dp else corner.coerceAtLeast(0.dp)
    val motion = MaterialTheme.motionScheme
    val shape = if (vertical) RoundedCornerShape(start, start, end, end)
        else RoundedCornerShape(start, end, end, start)
    Row(modifier.heightIn(min = 48.dp).clip(shape).background(tint)
        .selectable(active, role = Role.RadioButton, onClick = choose)
        .padding(horizontal = 5.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(active, label = "choice icon", transitionSpec = {
            (scaleIn(spring(.38f, 550f), initialScale = .5f) + fadeIn(motion.defaultEffectsSpec())) togetherWith
                (scaleOut(motion.fastSpatialSpec(), targetScale = .76f) + fadeOut(motion.fastEffectsSpec()))
        }) { checked ->
            Icon(if (checked) Icons.Rounded.Check else icon, null, Modifier.size(19.dp), tint = ink)
        }
        Spacer(Modifier.width(5.dp))
        Text(name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, color = ink)
    }
}

private val holdTimes = listOf(15, 30, 60, 120, 300, 600, 1800, 0)

@Composable private fun holdLabel(seconds: Int) = when {
    seconds == 0 -> str(R.string.music_unlimited)
    seconds < 60 -> str(R.string.music_seconds, seconds)
    else -> str(R.string.music_minutes, seconds / 60)
}

@Composable private fun HoldDuration(seconds: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Section(R.string.music_duration)
        holdTimes.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { time ->
                    val selected = seconds == time
                    val radius by animateDpAsState(if (selected) 28.dp else 14.dp,
                        MaterialTheme.motionScheme.fastSpatialSpec(), label = "duration shape")
                    val bg by studioColor(if (selected) colors.primary else colors.surfaceContainerHigh)
                    val ink by studioColor(if (selected) colors.onPrimary else colors.onSurface)
                    Row(Modifier.weight(1f).fillMaxHeight().heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(radius)).background(bg)
                        .selectable(selected, role = Role.RadioButton) { select(time) }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        val motion = MaterialTheme.motionScheme
                        AnimatedVisibility(selected,
                            enter = expandHorizontally(motion.fastSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                            exit = shrinkHorizontally(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
                            Icon(Icons.Rounded.Check, null, Modifier.padding(end = 6.dp).size(18.dp), tint = ink)
                        }
                        Text(holdLabel(time), color = ink, style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable private fun Adjust(id: Int, value: Float, range: ClosedFloatingPointRange<Float>,
                              percent: Boolean, unit: String = "sp", change: (Float) -> Unit) {
    var drag by remember(value) { mutableStateOf<Float?>(null) }
    val shown = drag ?: value
    val title = str(id)
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).padding(start = 2.dp), style = MaterialTheme.typography.titleMedium)
            Surface(color = c.secondaryContainer, contentColor = c.onSecondaryContainer, shape = CircleShape) {
                Text(if (percent) "${(shown * 100).roundToInt()}%" else "${shown.roundToInt()} $unit",
                    Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
        Slider(value = shown, onValueChange = { drag = if (percent) it else it.roundToInt().toFloat() },
            valueRange = range, steps = if (percent) 0 else (range.endInclusive - range.start).roundToInt() - 1,
            modifier = Modifier.semantics { contentDescription = title },
            onValueChangeFinished = { drag?.let(change); drag = null })
    }
}

internal suspend fun requestSystemUi(context: Context, fingerprintOnly: Boolean = false, placementOnly: Boolean = false): String {
    val result = kotlinx.coroutines.CompletableDeferred<String?>()
    val request = Intent(context.packageName + ".PIXEL_REPORT")
        .putExtra("fingerprintOnly", fingerprintOnly)
        .putExtra("placementOnly", placementOnly)
        .putExtra("english", context.resources.configuration.locales[0].language == "en")
        .setPackage("com.android.systemui").addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) { result.complete(resultData) }
    }
    return try {
        val options = BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle()
        context.sendOrderedBroadcast(request, null, options, receiver, null, Activity.RESULT_CANCELED, null, null)
        kotlinx.coroutines.withTimeoutOrNull(2500) { result.await() }.orEmpty()
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: RuntimeException) { "" }
}

@Composable
private fun DiagnosticDialog(dismiss: () -> Unit) {
    val dialogTitle = str(R.string.music_diagnostics)
    val context = LocalContext.current
    var report by remember { mutableStateOf<String?>(null) }
    val reportView = LocalView.current
    val unavailable = str(R.string.music_diag_unavailable)
    LaunchedEffect(context, reportView, unavailable) {
        var lastReply = ""
        val owner = reportView.findViewTreeLifecycleOwner() ?: return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (reportView.windowVisibility == android.view.View.VISIBLE) {
                    val snapshot = requestSystemUi(context)
                    if (snapshot.isNotBlank()) lastReply = snapshot
                    val actions = recentActions(context)
                    report = buildString {
                        if (snapshot.isBlank()) {
                            appendLine(unavailable)
                            appendLine("Studio ${BuildConfig.VERSION_NAME} / API ${android.os.Build.VERSION.SDK_INT} / ${android.os.Build.MODEL}")
                            if (lastReply.isNotBlank()) appendLine("Last successful reply")
                        }
                        append(lastReply)
                        if (actions.isNotEmpty()) {
                            append("\nStudio actions (timeMs, newest first)\n")
                            append(actions.joinToString("\n"))
                        }
                    }
                }
                kotlinx.coroutines.delay(5000)
            }
        }
    }
    val text = report
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    fun notifySave(success: Boolean) {
        android.widget.Toast.makeText(context,
            if (success) R.string.music_diag_saved else R.string.music_diag_save_failed,
            android.widget.Toast.LENGTH_SHORT).show()
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri!=null && !text.isNullOrBlank()) scope.launch {
            saving=true
            val ok=withContext(Dispatchers.IO) {
                runCatching {
                    val output=checkNotNull(context.contentResolver.openOutputStream(uri,"wt"))
                    output.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
                }.isSuccess
            }
            saving=false
            notifySave(ok)
        }
    }
    AlertDialog(onDismissRequest = { if (!saving) dismiss() },
        icon = { Icon(Icons.Rounded.Troubleshoot, null) },
        title = { Text(dialogTitle) },
        text = {
            when {
                text == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                text.isBlank() -> Text(str(R.string.music_diag_unavailable))
                else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(str(R.string.music_diag_hint), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = {
                        runCatching { save.launch("MusicLockScreen-"+System.currentTimeMillis()+".txt") }
                            .onFailure { notifySave(false) }
                    }, enabled = !saving) {
                        Icon(Icons.Rounded.Save, null)
                        Spacer(Modifier.width(8.dp))
                        Text(str(R.string.music_diag_save))
                    }
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        val chunks = remember(text) { text.lines().chunked(10).map { it.joinToString("\n") } }
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp), contentPadding = PaddingValues(14.dp)) {
                            items(chunks) { chunk ->
                                Text(chunk, style = MaterialTheme.typography.bodySmall,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!text.isNullOrBlank()) Button(enabled = !saving, onClick = {
                val clip = ClipData.newPlainText(dialogTitle, text)
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
                dismiss()
            }) { Text(str(R.string.music_diag_copy)) }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = dismiss) { Text(str(R.string.music_done)) } })
}
