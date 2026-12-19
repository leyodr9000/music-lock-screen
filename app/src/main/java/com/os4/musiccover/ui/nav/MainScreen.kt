package com.os4.musiccover.ui.nav

import com.os4.musiccover.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.os4.musiccover.ui.component.PagerNavigationSpringSpec
import com.os4.musiccover.ui.component.liquid.IosLiquidGlassNavigationBar
import com.os4.musiccover.updater.UpdateCheck
import com.os4.musiccover.ui.screen.home.HomePageView
import com.os4.musiccover.ui.screen.settings.SettingsPageView
import com.os4.musiccover.ui.util.LocalOs4Ui
import com.os4.musiccover.ui.util.LocalPageBackdrop
import com.os4.musiccover.ui.util.isInDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.FloatingToolbarDefaults
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.material.EdgeStrokes
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.edgeStroke
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MainScreen(
    themeMode: ColorSchemeMode,
    isFloatingNavbar: Boolean,
    isLiquidGlass: Boolean,
    isBlurEnabled: Boolean,
    resumeKey: Int,
    backEnabled: Boolean,
    onNavigate: (Route) -> Unit,
    onThemeModeChange: (ColorSchemeMode) -> Unit,
    onFloatingNavbarChange: (Boolean) -> Unit,
    onLiquidGlassChange: (Boolean) -> Unit,
    onBlurEnabledChange: (Boolean) -> Unit,
    onShowWelcome: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 2 })
    var selectedIndex by remember { mutableIntStateOf(0) }
    var isNavigating by remember { mutableStateOf(false) }
    var navJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope = rememberCoroutineScope()
    val items = listOf(
        stringResource(R.string.tab_home),
        stringResource(R.string.tab_settings),
    )
    // The symbol set is variable-weight vector data, not ImageVectors; the tab bars take
    // ImageVectors, so materialise each one once instead of rebuilding it on every recomposition.
    val icons = remember {
        listOf(MiuixIcons.Symbol.HomeScreen.toImageVector(), MiuixIcons.Symbol.Settings.toImageVector())
    }

    // The settings tab carries a dot while a release is waiting. The check runs once when the
    // app starts (see below); this only picks up its answer. `UpdateCheck.result` is a plain
    // volatile field rather than Compose state, so an answer that lands after this composed is
    // polled for, bounded, and the poll also stops once a check has been recorded either way.
    var hasUpdate by remember { mutableStateOf(UpdateCheck.result != null) }
    LaunchedEffect(resumeKey) {
        hasUpdate = UpdateCheck.result != null
        repeat(120) {
            if (hasUpdate || UpdateCheck.isFresh()) return@LaunchedEffect
            delay(500)
            hasUpdate = UpdateCheck.result != null
        }
    }

    /**
     * One flag per page rather than one counter shared by all of them.
     *
     * The pages re-ask the module when they come to the front, and a single counter bumped on
     * every tab change made that *every* page: a tap re-composed and re-queried the pages nobody
     * asked about, in the same frames the transition was trying to fill, and one of those queries
     * is an ordered broadcast into SystemUI.
     *
     * `derivedStateOf` is what keeps it to the one page. Reading `pagerState.currentPage` from
     * the page would make every page a subscriber to every page change; comparing it here and
     * publishing only the answer means a page hears about it exactly when its own answer flips.
     * The lambdas are remembered so the parameter is the same instance every recomposition -
     * otherwise every page is unskippable and the split buys nothing.
     */
    val onHomePage = remember { derivedStateOf { pagerState.currentPage == 0 } }
    // A route over the pager means the home page is not on screen even though its pager page is
    // still the current one: the page's own effects (and its background shader) key off this.
    val isHomeCurrent: () -> Boolean = remember(onHomePage, backEnabled) {
        { backEnabled && onHomePage.value }
    }

    LaunchedEffect(pagerState.currentPage) {
        if (!isNavigating && selectedIndex != pagerState.currentPage) {
            selectedIndex = pagerState.currentPage
        }
    }

    val surfaceColor = MiuixTheme.colorScheme.surface
    // OS4 records this whether the blur switch is on or not: the glass bars have nothing to
    // sample otherwise, and the switch only governs the OS3 chrome. OS3 keeps the old gate,
    // where recording with blur off was a second render nobody read.
    val os4 = LocalOs4Ui.current
    val backdropActive = isBlurEnabled || os4
    // rc06 dropped rememberLayerBackdrop's onDraw; a solid fill before the content is now
    // backgroundColor, which records the same drawRect(surface) + drawContent in one pass.
    val backdrop = rememberLayerBackdrop(backgroundColor = surfaceColor)
    val navBarMode = if (!isFloatingNavbar) 0 else if (!isLiquidGlass) 1 else 2

    fun goToPage(index: Int) {
        if (index == selectedIndex) return
        navJob?.cancel()
        selectedIndex = index
        isNavigating = true
        navJob = scope.launch {
            val myJob = coroutineContext.job
            try {
                pagerState.scroll(MutatePriority.UserInput) {
                    val layoutInfo = pagerState.layoutInfo
                    val pageSize = layoutInfo.pageSize + layoutInfo.pageSpacing
                    val currentDistanceInPages =
                        index - pagerState.currentPage - pagerState.currentPageOffsetFraction
                    val scrollPixels = currentDistanceInPages * pageSize
                    var previousValue = 0f
                    animate(
                        initialValue = 0f,
                        targetValue = scrollPixels,
                        animationSpec = PagerNavigationSpringSpec,
                    ) { currentValue, _ ->
                        previousValue += scrollBy(currentValue - previousValue)
                    }
                }
                if (pagerState.currentPage != index) {
                    pagerState.scrollToPage(index)
                }
            } finally {
                if (navJob == myJob) {
                    isNavigating = false
                    if (pagerState.currentPage != index) {
                        selectedIndex = pagerState.currentPage
                    }
                }
            }
        }
    }

    // Back goes to the first page before it leaves the app, the way KernelSU's does: enabled
    // only off the first page, so on the first one the system handles it as usual. Going through
    // goToPage rather than the pager directly means back and tapping the tab are the same
    // action, down to the refresh the pages do when they come to the front.
    //
    // Off while a route sits over the pager: that route owns back, and this handler is still
    // composed underneath it.
    BackHandler(enabled = backEnabled && selectedIndex != 0) { goToPage(0) }

    Scaffold(
        bottomBar = {
            BottomNavigationBar(
                mode = navBarMode,
                items = items,
                icons = icons,
                selectedIndex = selectedIndex,
                backdrop = backdrop,
                blurActive = isBlurEnabled,
                showSettingsBadge = hasUpdate,
                onItemSelected = { index -> goToPage(index) },
            )
        }
    ) { globalPadding ->
        val navBarHeight = globalPadding.calculateBottomPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Gated on the setting, not just on the bar that samples it. Recording a layer
                // is a second render of everything inside it, and with blur off nothing was
                // reading this one - the bar had already switched to its opaque colour.
                .then(if (backdropActive) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(surfaceColor)
        ) {
            // The fallback page for anything drawn inside the pager that records no backdrop
            // of its own (the pages under PageScaffold provide their own): its dialogs still
            // get something to sample, and the root popup host lives outside this recording,
            // so a dialog never samples itself.
            CompositionLocalProvider(
                LocalPageBackdrop provides backdrop.takeIf { backdropActive },
            ) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    overscrollEffect = null,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    when (page) {
                        0 -> HomePageView(
                            isBlurEnabled = isBlurEnabled,
                            isCurrent = isHomeCurrent,
                            resumeKey = resumeKey,
                            extraBottomPadding = navBarHeight,
                            onNavigate = onNavigate,
                        )

                        1 -> SettingsPageView(
                            isBlurEnabled = isBlurEnabled,
                            extraBottomPadding = navBarHeight,
                            onShowWelcome = onShowWelcome,
                            onNavigate = onNavigate,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomNavigationBar(
    mode: Int,
    items: List<String>,
    icons: List<androidx.compose.ui.graphics.vector.ImageVector>,
    selectedIndex: Int,
    backdrop: LayerBackdrop?,
    blurActive: Boolean,
    showSettingsBadge: Boolean,
    onItemSelected: (Int) -> Unit,
) {
    // The settings tab is always the last one, which is what the update dot hangs on.
    val settingsTab = items.lastIndex
    val badge: (@Composable () -> Unit)? =
        if (showSettingsBadge) ({ Badge() }) else null

    // miuix's demo lets the floating capsule bars size themselves and leaves the standard bar to
    // its container. With four tabs the capsule bars gave each tab the width the demo shows; with
    // two it doubles it, so the capsules are given the width they had and centred instead of
    // stretched. The standard bar stays full width - it is a surface, not a capsule.
    val liquidWidth = (items.size * 74).dp + 96.dp

    // In OS4 the bar is glass, whatever the OS3 trio was set to. Those settings stay stored,
    // untouched, and come back with the OS3 interface.
    if (LocalOs4Ui.current) {
        BottomNavigationBarOs4(
            items = items,
            icons = icons,
            selectedIndex = selectedIndex,
            backdrop = backdrop,
            showSettingsBadge = showSettingsBadge,
            onItemSelected = onItemSelected,
        )
        return
    }

    when (mode) {
        2 -> {
            val navigationItems = remember(items, icons) {
                List(items.size) { i -> NavigationItem(items[i], icons[i]) }
            }
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                IosLiquidGlassNavigationBar(
                    modifier = Modifier.width(liquidWidth),
                    items = navigationItems,
                    selectedIndex = selectedIndex,
                    onItemClick = onItemSelected,
                    backdrop = backdrop,
                    isBlurActive = blurActive,
                    badge = { index -> if (index == settingsTab) badge else null },
                )
            }
        }

        1 -> {
            val floatingBarColor =
                if (blurActive) Color.Transparent else MiuixTheme.colorScheme.surfaceContainer
            val floatingBarShape = RoundedCornerShape(FloatingToolbarDefaults.CornerRadius)
            val isDark = isInDarkTheme()
            val floatingStroke = remember(isDark) {
                if (isDark) EdgeStrokes.MiddleDark else EdgeStrokes.MiddleLight
            }
            FloatingNavigationBar(
                modifier = if (blurActive && backdrop != null) {
                    Modifier.textureBlur(
                        backdrop = backdrop,
                        shape = floatingBarShape,
                        blurRadius = 25f,
                        colors = BlurDefaults.blurColors(
                            blendColors = listOf(
                                BlendColorEntry(color = MiuixTheme.colorScheme.surfaceContainer.copy(0.4f)),
                            ),
                        ),
                    ).edgeStroke(floatingBarShape, floatingStroke)
                } else {
                    Modifier
                },
                color = floatingBarColor,
            ) {
                items.forEachIndexed { index, label ->
                    FloatingNavigationBarItem(
                        selected = selectedIndex == index,
                        onClick = { onItemSelected(index) },
                        icon = icons[index],
                        label = label,
                        enabled = true,
                        badge = if (index == settingsTab) badge else null,
                    )
                }
            }
        }

        else -> {
            // The standard bar is a full-width surface under the page, not a floating capsule:
            // narrowing it left the blur and the colour only under the two tabs and the page
            // showing through on either side. It keeps its width and stretches its two tabs.
            val barColor = if (blurActive) Color.Transparent else MiuixTheme.colorScheme.surface
            Box(
                modifier = Modifier
                    .then(
                        if (blurActive && backdrop != null) {
                            Modifier.textureBlur(
                                backdrop = backdrop,
                                shape = RectangleShape,
                                blurRadius = 25f,
                                colors = BlurDefaults.blurColors(
                                    blendColors = listOf(
                                        BlendColorEntry(color = MiuixTheme.colorScheme.surface.copy(0.5f)),
                                    ),
                                ),
                            )
                        } else {
                            Modifier
                        }
                    )
                    .background(barColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
            ) {
                NavigationBar(color = barColor) {
                    items.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = selectedIndex == index,
                            onClick = { onItemSelected(index) },
                            icon = icons[index],
                            label = label,
                            enabled = true,
                            badge = if (index == settingsTab) badge else null,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The OS4 bar: a floating glass capsule sampling the page behind it.
 *
 * The insets and the floating margin are the bar's own (defaultWindowInsetsPadding), so the
 * height the Scaffold hands the pages includes them and the lists stop above it. Doing that
 * here and not around it keeps one source for the gap under the content.
 */
@Composable
private fun BottomNavigationBarOs4(
    items: List<String>,
    icons: List<androidx.compose.ui.graphics.vector.ImageVector>,
    selectedIndex: Int,
    backdrop: LayerBackdrop?,
    showSettingsBadge: Boolean,
    onItemSelected: (Int) -> Unit,
) {
    val settingsTab = items.lastIndex
    val glassItems = remember(items, icons, showSettingsBadge) {
        List(items.size) { i ->
            GlassNavigationItem(
                icon = icons[i],
                label = items[i],
                badge = if (showSettingsBadge && i == settingsTab) ({ Badge() }) else null,
            )
        }
    }
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        GlassNavigationBar(
            items = glassItems,
            selectedIndex = selectedIndex,
            onSelect = onItemSelected,
            backdrop = backdrop,
            // The demo's four-tab bar: 8dp of content padding each side plus 84dp a tab.
            modifier = Modifier.width((items.size * 84).dp + 16.dp),
            style = GlassDefaults.style(isInDarkTheme()),
        )
    }
}
