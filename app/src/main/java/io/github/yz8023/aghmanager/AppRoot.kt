package io.github.yz8023.aghmanager

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zeroui.kit.components.ZeroPageFrame
import com.zeroui.kit.motion.ZeroMotion
import com.zeroui.kit.navigation.PageTransition
import com.zeroui.kit.navigation.ZeroNavHost
import com.zeroui.kit.navigation.page
import com.zeroui.kit.navigation.pushUnique
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Prefs
import io.github.yz8023.aghmanager.data.StartPage
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.detectReliableDoubleTap
import io.github.yz8023.aghmanager.feature.main.MainScreen
import io.github.yz8023.aghmanager.feature.manage.AccessPage
import io.github.yz8023.aghmanager.feature.manage.ClientsPage
import io.github.yz8023.aghmanager.feature.manage.DnsSettingsPage
import io.github.yz8023.aghmanager.feature.manage.GeneralSettingsPage
import io.github.yz8023.aghmanager.feature.manage.RewritePage
import io.github.yz8023.aghmanager.feature.manage.TlsPage
import io.github.yz8023.aghmanager.feature.settings.AboutPage
import io.github.yz8023.aghmanager.feature.settings.AppSettingsPage
import io.github.yz8023.aghmanager.feature.settings.ContributorsPage
import io.github.yz8023.aghmanager.feature.settings.GlassIntensityPage
import io.github.yz8023.aghmanager.feature.settings.HomeBackgroundPage
import io.github.yz8023.aghmanager.feature.settings.LicensesPage
import io.github.yz8023.aghmanager.feature.settings.NavTabsPage
import io.github.yz8023.aghmanager.feature.settings.ThemeSettingsPage
import io.github.yz8023.aghmanager.feature.web.WebScreen
import io.github.yz8023.aghmanager.feature.welcome.WelcomeScreen
import io.github.yz8023.aghmanager.navigation.AppRoute
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.nav.core.NavController
import top.yukonga.miuix.kmp.nav.core.rememberNavController
import kotlinx.coroutines.launch

/** Chooses between the welcome flow and the main navigation graph. */
@Composable
fun AppRoot(welcomeCompleted: Boolean, pageTransition: PageTransition) {
    // 启动页面：原生界面 or AGH 网页版。
    // 网页版刻意放在导航图**外面**全屏渲染 —— 导航转场会把页面包进 graphicsLayer，
    // WebView 在里面容易出现黑屏 / 模糊 / 触摸偏移。
    var startPage by remember { mutableStateOf(Prefs.startPage) }
    AnimatedContent(
        targetState = welcomeCompleted,
        transitionSpec = { ZeroMotion.crossFade() },
        label = "appRoot",
    ) { completed ->
        if (!completed) {
            WelcomeScreen()
        } else when (startPage) {
            StartPage.Native -> AppNavGraph(
                pageTransition = pageTransition,
                onOpenWeb = {
                    Prefs.startPage = StartPage.Web
                    startPage = StartPage.Web
                },
            )
            StartPage.Web -> WebScreen(onSwitchToNative = {
                Prefs.startPage = StartPage.Native
                startPage = StartPage.Native
            })
        }
    }
}

@Composable
private fun AppNavGraph(pageTransition: PageTransition, onOpenWeb: () -> Unit) {
    val controller = rememberNavController<AppRoute>(AppRoute.Main)
    Box(modifier = Modifier.fillMaxSize()) {
    ZeroNavHost(
        controller = controller,
        transition = pageTransition,
    ) {
        page<AppRoute.Main>(controller) {
            MainScreen(
                // Main stays composed under pushed pages; this tells it when it is covered.
                isActive = controller.backStack.size == 1,
                onNavigate = { route -> controller.pushUnique(route) },
                onOpenWeb = onOpenWeb,
            )
        }
        // ---- AGH 自己的设置（对应网页端侧边栏），每个一个二级页 ----
        page<AppRoute.General>(controller) {
            val vm = appViewModel { AghVm() }
            val snackbar = remember { SnackbarHostState() }
            SnackbarBridge(vm, snackbar)
            SettingsPage(controller, R.string.page_general, snackbar) { padding ->
                GeneralSettingsPage(vm = vm, pad = padding)
            }
        }
        page<AppRoute.Dns>(controller) {
            val vm = appViewModel { AghVm() }
            val snackbar = remember { SnackbarHostState() }
            SnackbarBridge(vm, snackbar)
            SettingsPage(controller, R.string.page_dns, snackbar) { padding ->
                DnsSettingsPage(vm = vm, pad = padding)
            }
        }
        page<AppRoute.Clients>(controller) {
            val vm = appViewModel { AghVm() }
            val snackbar = remember { SnackbarHostState() }
            SnackbarBridge(vm, snackbar)
            SettingsPage(controller, R.string.page_clients, snackbar) { padding ->
                ClientsPage(vm = vm, pad = padding)
            }
        }
        page<AppRoute.Rewrite>(controller) {
            val vm = appViewModel { AghVm() }
            val snackbar = remember { SnackbarHostState() }
            SnackbarBridge(vm, snackbar)
            SettingsPage(controller, R.string.page_rewrite, snackbar) { padding ->
                RewritePage(vm = vm, pad = padding)
            }
        }
        page<AppRoute.Access>(controller) {
            val vm = appViewModel { AghVm() }
            val snackbar = remember { SnackbarHostState() }
            SnackbarBridge(vm, snackbar)
            SettingsPage(controller, R.string.page_access, snackbar) { padding ->
                AccessPage(vm = vm, pad = padding)
            }
        }
        page<AppRoute.Tls>(controller) {
            val vm = appViewModel { AghVm() }
            val snackbar = remember { SnackbarHostState() }
            SnackbarBridge(vm, snackbar)
            SettingsPage(controller, R.string.page_tls, snackbar) { padding ->
                TlsPage(vm = vm, pad = padding)
            }
        }
        page<AppRoute.AppSettings>(controller) {
            SettingsPage(controller, R.string.app_settings) { padding ->
                AppSettingsPage(
                    pad = padding,
                    onTheme = { controller.pushUnique(AppRoute.Theme) },
                    onAbout = { controller.pushUnique(AppRoute.About) },
                )
            }
        }
        page<AppRoute.Theme>(controller) {
            SettingsPage(controller, R.string.theme_settings) { padding ->
                ThemeSettingsPage(
                    pad = padding,
                    onGlassIntensity = { controller.pushUnique(AppRoute.GlassIntensity) },
                    onNavTabs = { controller.pushUnique(AppRoute.NavTabs) },
                    onHomeBackground = { controller.pushUnique(AppRoute.HomeBackground) },
                )
            }
        }
        page<AppRoute.NavTabs>(controller) {
            SettingsPage(controller, R.string.nav_tabs_title) { padding -> NavTabsPage(padding) }
        }
        page<AppRoute.HomeBackground>(controller) {
            val snackbar = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            SettingsPage(controller, R.string.home_bg_title, snackbar) { padding ->
                HomeBackgroundPage(
                    pad = padding,
                    toast = { message -> scope.launch { snackbar.showSnackbar(message) } },
                )
            }
        }
        page<AppRoute.GlassIntensity>(controller) {
            SettingsPage(controller, R.string.glass_intensity) { padding -> GlassIntensityPage(padding) }
        }
        page<AppRoute.About>(controller) {
            SettingsPage(controller, R.string.about) { padding ->
                AboutPage(
                    pad = padding,
                    onLicenses = { controller.pushUnique(AppRoute.Licenses) },
                    onContributors = { controller.pushUnique(AppRoute.Contributors) },
                )
            }
        }
        page<AppRoute.Licenses>(controller) {
            SettingsPage(controller, R.string.open_source_licenses) { padding -> LicensesPage(padding) }
        }
        page<AppRoute.Contributors>(controller) {
            SettingsPage(controller, R.string.contributors_title) { padding -> ContributorsPage(padding) }
        }
    }

        // 顶部热区：双击切到网页版 —— 与网页版「双击顶部切回原生」对称。
        // 高度 = 状态栏 + 48dp（原24dp 太窄：状态栏吃掉上方、剩下一条很难点中）。
        // 判定用 detectReliableDoubleTap：不理会按钮对触摸的消费（原实现里两侧
        // 返回键/动作键会把第一击吃掉，只剩标题区能成双击）、双击窗口更宽、不吞单击。
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val openWeb = rememberUpdatedState(onOpenWeb)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusTop + 48.dp)
                .pointerInput(Unit) {
                    detectReliableDoubleTap { openWeb.value() }
                },
        )
    }
}


@Composable
private fun SettingsPage(
    controller: NavController,
    titleRes: Int,
    snackbar: SnackbarHostState? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    ZeroPageFrame(
        title = stringResource(titleRes),
        onBack = { controller.pop() },
        bottomInset = 96.dp,
        snackbarHost = { if (snackbar != null) SnackbarHost(snackbar) },
        content = content,
    )
}
