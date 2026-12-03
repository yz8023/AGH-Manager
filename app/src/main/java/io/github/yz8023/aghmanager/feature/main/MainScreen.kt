package io.github.yz8023.aghmanager.feature.main

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.zeroui.kit.components.ConfirmDialog
import com.zeroui.kit.components.Icon
import com.zeroui.kit.glass.LiquidBottomTab
import com.zeroui.kit.glass.LiquidBottomTabs
import com.zeroui.kit.glass.LocalLiquidBottomTabActive
import com.zeroui.kit.glass.LocalLiquidIntensity
import com.zeroui.kit.glass.LocalPageBackground
import com.zeroui.kit.glass.frostedGlass
import com.zeroui.kit.glass.isLiquidGlassSupported
import com.zeroui.kit.glass.liquidSource
import com.zeroui.kit.theme.LocalIsDark
import com.zeroui.kit.theme.rememberDynamicPageBackground
import io.github.yz8023.aghmanager.feature.settings.LocalMonetEnabled
import com.zeroui.kit.glass.rememberBlurBackdrop
import com.zeroui.kit.glass.rememberLiquidBackdrop
import com.zeroui.kit.glass.rememberSquircleShape
import com.zeroui.kit.motion.LocalReducedMotion
import com.zeroui.kit.theme.GlassMode
import com.zeroui.kit.theme.LocalGlassMode
import com.zeroui.kit.theme.isMaterial
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.feature.filter.FilterScreen
import io.github.yz8023.aghmanager.feature.home.HomeScreen
import io.github.yz8023.aghmanager.feature.logs.LogsScreen
import io.github.yz8023.aghmanager.feature.home.rememberPageBackground
import io.github.yz8023.aghmanager.feature.settings.BackgroundScope
import io.github.yz8023.aghmanager.feature.settings.LocalAppController
import io.github.yz8023.aghmanager.feature.settings.LocalAppearanceExtras
import io.github.yz8023.aghmanager.feature.settings.NavLabelMode
import io.github.yz8023.aghmanager.feature.settings.observe
import io.github.yz8023.aghmanager.feature.settings.WideNav
import io.github.yz8023.aghmanager.feature.tools.ToolsScreen
import io.github.yz8023.aghmanager.navigation.AppRoute
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.FloatingToolbarDefaults
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarDefaults
import top.yukonga.miuix.kmp.basic.NavigationBarDisplayMode
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.nav.core.LocalNavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import com.zeroui.kit.glass.blurSource
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import androidx.compose.material3.Badge as MaterialBadge
import androidx.compose.material3.BadgedBox as MaterialBadgedBox
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.MaterialTheme as Material
import androidx.compose.material3.NavigationBar as MaterialNavigationBar
import androidx.compose.material3.NavigationBarItem as MaterialNavigationBarItem
import androidx.compose.material3.NavigationRail as MaterialNavigationRail
import androidx.compose.material3.NavigationRailItem as MaterialNavigationRailItem
import androidx.compose.material3.Text as MaterialText

private val NavBottomPadding = 96.dp
private val DockedNavBottomPadding = NavigationBarDefaults.ItemHeight
private val MaterialNavBottomPadding = 80.dp
private val RailMinWidth = 600.dp
// liquid glass dock：拉通到左右只留 16dp（原来固定 200dp，按钮挤成一小团点不到），
// 高度也从 56 加到 64，指头落得上去；按钮间距由等分槽位自然撑开。
private val NavGlassHeight = 64.dp
private val LiquidNavBottomGap = 28.dp
private const val NavRetreatSpan = 0.6f

/** Navigation bar placement, used to pick the retreat direction. */
private enum class NavEdge { Bottom, Start }

/**
 * Moves a navigation bar off its edge and fades it as this page gets covered.
 *
 * @param extraDistance Gap between the bar and the screen edge, added to the travel distance.
 */
private fun Modifier.retreatWhenCovered(
    transition: NavTransitionScope,
    edge: NavEdge,
    reduced: Boolean,
    extraDistance: Dp = 0.dp,
): Modifier = graphicsLayer {
    val covered = (transition.relativeDepth / NavRetreatSpan).coerceIn(0f, 1f)
    val eased = covered * covered * (3f - 2f * covered)
    alpha = 1f - eased
    if (!reduced) {
        when (edge) {
            NavEdge.Bottom -> translationY = eased * (size.height + extraDistance.toPx())
            NavEdge.Start -> {
                val direction = if (transition.layoutDirection == LayoutDirection.Rtl) 1f else -1f
                translationX = direction * eased * size.width
            }
        }
    }
}

/**
 * Main frame: tab pager with a docked bar, floating bar, Liquid Glass bar or side rail.
 *
 * @param isActive True while this page is the top of the navigation stack.
 */
@Composable
fun MainScreen(
    isActive: Boolean,
    onNavigate: (AppRoute) -> Unit,
    onOpenWeb: () -> Unit,
) {
    val context = LocalContext.current
    val controller = LocalAppController.current
    val visibleTabs = controller.observe { it.navLayout().order }
    val pagerState = rememberPagerState(
        initialPage = visibleTabs.indexOf(MainTab.Home).coerceAtLeast(0),
        pageCount = { visibleTabs.size },
    )
    val pagerScope = rememberCoroutineScope()
    val tab = visibleTabs.getOrElse(pagerState.targetPage) { MainTab.Home }

    var activeTab by rememberSaveable { mutableStateOf(MainTab.Home) }
    val visibleTabsState = rememberUpdatedState(visibleTabs)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            visibleTabsState.value.getOrNull(page)?.let { activeTab = it }
        }
    }
    LaunchedEffect(visibleTabs) {
        val index = visibleTabs.indexOf(activeTab).let { if (it >= 0) it else 0 }
        if (index != pagerState.currentPage) pagerState.scrollToPage(index)
    }
    var neighborsReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        neighborsReady = true
    }
    val goToTab: (Int) -> Unit = { index ->
        if (index != pagerState.targetPage) pagerScope.launch { pagerState.springAnimateToPage(index) }
    }

    var showExit by remember { mutableStateOf(false) }
    val glassMode = LocalGlassMode.current
    val liquid = glassMode == GlassMode.Liquid && isLiquidGlassSupported()
    val docked = glassMode == GlassMode.Off
    val backdrop = if (liquid) null else rememberBlurBackdrop()
    val liquidBackdrop = rememberLiquidBackdrop()
    val intensity = LocalLiquidIntensity.current
    val selectedTabProvider = remember(pagerState) { { pagerState.targetPage } }
    val navShape = rememberSquircleShape(FloatingToolbarDefaults.CornerRadius)

    BackHandler(enabled = isActive) {
        if (tab != MainTab.Home) goToTab(visibleTabs.indexOf(MainTab.Home)) else showExit = true
    }

    val material = isMaterial()
    // 动态取色开启时，背景跟壁纸色一起变（Material You 微 tint），不再是固定白
    val monetBackground = rememberDynamicPageBackground(LocalIsDark.current, LocalMonetEnabled.current)
    val background = when {
        material -> Material.colorScheme.surfaceContainer
        monetBackground != null -> monetBackground
        else -> MiuixTheme.colorScheme.background
    }

    val tabs: @Composable (bottomPadding: Dp) -> Unit = { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = if (neighborsReady) 1 else 0,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapAnimationSpec = PagerNavigationSpringSpec,
            ),
            key = { visibleTabs.getOrNull(it)?.name ?: "page-$it" },
        ) { index ->
            when (visibleTabs.getOrNull(index)) {
                MainTab.Home -> HomeScreen(bottomPadding = padding, onNavigate = onNavigate)
                MainTab.Filter -> FilterScreen(bottomPadding = padding)
                MainTab.Logs -> LogsScreen(bottomPadding = padding)
                MainTab.Settings -> ToolsScreen(
                    bottomPadding = padding,
                    onNavigate = onNavigate,
                    onOpenWeb = onOpenWeb,
                )
                null -> Unit
            }
        }
    }

    val tabBadge: (MainTab) -> (@Composable () -> Unit)? = { _ -> null }
    val navLabels = LocalAppearanceExtras.current.navLabels
    val railAllowed = LocalAppearanceExtras.current.wideNav == WideNav.Rail

    val floatingBar: @Composable () -> Unit = {
        FloatingNavigationBar(
            color = if (backdrop != null) Color.Transparent else MiuixTheme.colorScheme.surfaceContainer,
            modifier = Modifier.frostedGlass(
                backdrop = backdrop,
                shape = navShape,
                tint = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f),
            ),
        ) {
            visibleTabs.forEach { entry ->
                FloatingNavigationBarItem(
                    selected = tab == entry,
                    onClick = { goToTab(visibleTabs.indexOf(entry)) },
                    icon = mainTabIcon(entry),
                    label = stringResource(entry.labelRes),
                    badge = tabBadge(entry),
                )
            }
        }
    }
    val dockedBar: @Composable () -> Unit = {
        NavigationBar(
            mode = when (navLabels) {
                NavLabelMode.IconAndText -> NavigationBarDisplayMode.IconAndText
                NavLabelMode.SelectedOnly -> NavigationBarDisplayMode.IconWithSelectedLabel
                NavLabelMode.IconOnly -> NavigationBarDisplayMode.IconOnly
            },
        ) {
            visibleTabs.forEach { entry ->
                NavigationBarItem(
                    selected = tab == entry,
                    onClick = { goToTab(visibleTabs.indexOf(entry)) },
                    icon = mainTabIcon(entry),
                    label = stringResource(entry.labelRes),
                    badge = tabBadge(entry),
                )
            }
        }
    }
    val rail: @Composable () -> Unit = {
        NavigationRail {
            visibleTabs.forEach { entry ->
                NavigationRailItem(
                    selected = tab == entry,
                    onClick = { goToTab(visibleTabs.indexOf(entry)) },
                    icon = mainTabIcon(entry),
                    label = stringResource(entry.labelRes),
                    badge = tabBadge(entry),
                )
            }
        }
    }
    val materialIcon: @Composable (MainTab) -> Unit = { entry ->
        MaterialBadgedBox(badge = {}) {
            MaterialIcon(imageVector = mainTabIcon(entry), contentDescription = null)
        }
    }
    val materialBar: @Composable () -> Unit = {
        MaterialNavigationBar {
            visibleTabs.forEach { entry ->
                MaterialNavigationBarItem(
                    selected = tab == entry,
                    onClick = { goToTab(visibleTabs.indexOf(entry)) },
                    icon = { materialIcon(entry) },
                    label = if (navLabels == NavLabelMode.IconOnly) {
                        null
                    } else {
                        { MaterialText(stringResource(entry.labelRes)) }
                    },
                    alwaysShowLabel = navLabels == NavLabelMode.IconAndText,
                )
            }
        }
    }
    val materialRail: @Composable () -> Unit = {
        MaterialNavigationRail {
            visibleTabs.forEach { entry ->
                MaterialNavigationRailItem(
                    selected = tab == entry,
                    onClick = { goToTab(visibleTabs.indexOf(entry)) },
                    icon = { materialIcon(entry) },
                    label = { MaterialText(stringResource(entry.labelRes)) },
                )
            }
        }
    }

    val navTransition = LocalNavTransitionScope.current
    val reducedMotion = LocalReducedMotion.current
    val bottomRetreat = Modifier.retreatWhenCovered(navTransition, NavEdge.Bottom, reducedMotion)

    val pageBackground = rememberPageBackground()
        ?.takeIf { LocalAppearanceExtras.current.bgScope == BackgroundScope.All }
    CompositionLocalProvider(LocalPageBackground provides pageBackground) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().background(background)) {
            when {
                maxWidth >= RailMinWidth && railAllowed -> Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.retreatWhenCovered(navTransition, NavEdge.Start, reducedMotion)) {
                        if (material) materialRail() else rail()
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) { tabs(0.dp) }
                }
                material -> Box(modifier = Modifier.fillMaxSize()) {
                    tabs(MaterialNavBottomPadding)
                    Box(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(bottomRetreat)) {
                        materialBar()
                    }
                }
                liquid && liquidBackdrop != null -> Box(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize().liquidSource(liquidBackdrop)) { tabs(NavBottomPadding) }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = LiquidNavBottomGap)
                            .retreatWhenCovered(navTransition, NavEdge.Bottom, reducedMotion, LiquidNavBottomGap),
                    ) {
                        LiquidBottomTabs(
                            selectedTabIndex = selectedTabProvider,
                            onTabSelected = goToTab,
                            backdrop = liquidBackdrop,
                            tabsCount = visibleTabs.size,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            barHeight = NavGlassHeight,
                            intensity = intensity,
                        ) {
                            val iconColor = MiuixTheme.colorScheme.onSurfaceContainer
                            visibleTabs.forEach { entry ->
                                LiquidBottomTab(onClick = { goToTab(visibleTabs.indexOf(entry)) }) {
                                    val active = LocalLiquidBottomTabActive.current
                                    Icon(
                                        imageVector = mainTabIcon(entry),
                                        contentDescription = stringResource(entry.labelRes),
                                        tint = if (active) iconColor else iconColor.copy(alpha = 0.4f),
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                else -> Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (backdrop != null) Modifier.blurSource(backdrop) else Modifier),
                    ) {
                        tabs(if (docked) DockedNavBottomPadding else NavBottomPadding)
                    }
                    Box(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(bottomRetreat)) {
                        if (docked) dockedBar() else floatingBar()
                    }
                }
            }
        }
    }

    if (showExit) {
        ConfirmDialog(
            title = stringResource(R.string.exit_app),
            message = stringResource(R.string.exit_app_msg),
            confirmText = stringResource(R.string.exit),
            onDismiss = { showExit = false },
            onConfirm = {
                showExit = false
                (context as? Activity)?.finish()
            },
        )
    }
}
