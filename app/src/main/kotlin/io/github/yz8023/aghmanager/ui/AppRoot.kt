package io.github.yz8023.aghmanager.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.ArrowPreference
import com.zeroui.kit.components.Icon
import com.zeroui.kit.components.IconButton
import com.zeroui.kit.components.LinearProgressIndicator
import com.zeroui.kit.components.ListRow
import com.zeroui.kit.components.Scaffold
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.TopAppBar
import com.zeroui.kit.components.NavBarItem
import com.zeroui.kit.components.ZeroNavigationBar
import com.zeroui.kit.components.ZeroPageFrame
import com.zeroui.kit.motion.ZeroMotion
import com.zeroui.kit.navigation.PageTransition
import com.zeroui.kit.navigation.ZeroNavHost
import com.zeroui.kit.navigation.page
import com.zeroui.kit.navigation.pushUnique
import com.zeroui.kit.theme.ThemeSettings
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.Prefs
import io.github.yz8023.aghmanager.ui.nav.Route
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Blocklist
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.ListView
import top.yukonga.miuix.kmp.icon.extended.Lock
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Replace
import top.yukonga.miuix.kmp.icon.extended.Community
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.nav.core.NavController
import top.yukonga.miuix.kmp.nav.core.rememberNavController

/** 底部四个主栏目 */
enum class Tab(val label: String) {
    Dashboard("仪表盘"),
    QueryLog("查询日志"),
    Filter("过滤规则"),
    More("更多"),
}

private fun tabIcon(tab: Tab) = when (tab) {
    Tab.Dashboard -> MiuixIcons.GridView
    Tab.QueryLog -> MiuixIcons.ListView
    Tab.Filter -> MiuixIcons.Blocklist
    Tab.More -> MiuixIcons.More
}

/**
 * 应用根。跟 ZeroUI 原版 AppRoot 一个结构：
 * 没看过引导就走 WelcomeScreen，看过就进 ZeroNavHost 导航图。
 */
@Composable
fun AghApp(vm: AghVm) {
    var welcomeDone by remember { mutableStateOf(Prefs.welcomeDone) }

    ZeroTheme(
        settings = ThemeSettings(
            style = UiStyleState.style,
            darkMode = UiStyleState.dark,
            dynamicColor = UiStyleState.monet,
        ),
    ) {
        AnimatedContent(
            targetState = welcomeDone,
            transitionSpec = { ZeroMotion.crossFade() },
            label = "appRoot",
        ) { done ->
            if (done) {
                AppNavGraph(vm)
            } else {
                WelcomeScreen(vm) {
                    Prefs.welcomeDone = true
                    welcomeDone = true
                    vm.detect()
                }
            }
        }
    }
}

@Composable
private fun AppNavGraph(vm: AghVm) {
    val controller = rememberNavController<Route>(Route.Main)
    ZeroNavHost(controller = controller, transition = PageTransition.SlideFade) {
        page<Route.Main>(controller) {
            MainScreen(vm = vm, onNavigate = { controller.pushUnique(it) })
        }
        page<Route.Dns>(controller) {
            SubPage(controller, "DNS 设置") { pad -> Box(Modifier.padding(pad)) { DnsScreen(vm) } }
        }
        page<Route.Rewrite>(controller) {
            SubPage(controller, "DNS 重写") { pad -> Box(Modifier.padding(pad)) { RewriteScreen(vm) } }
        }
        page<Route.Clients>(controller) {
            SubPage(controller, "客户端") { pad -> Box(Modifier.padding(pad)) { ClientsScreen(vm) } }
        }
        page<Route.Encryption>(controller) {
            SubPage(controller, "加密设置") { pad -> Box(Modifier.padding(pad)) { EncryptionScreen(vm) } }
        }
        page<Route.System>(controller) {
            SubPage(controller, "系统运维") { pad -> Box(Modifier.padding(pad)) { SystemScreen(vm) } }
        }
        page<Route.Appearance>(controller) {
            SubPage(controller, "外观") { pad -> Box(Modifier.padding(pad)) { AppearanceScreen() } }
        }
        page<Route.About>(controller) {
            SubPage(controller, "关于") { pad -> Box(Modifier.padding(pad)) { AboutScreen() } }
        }
    }
}

/** 二级页的统一外壳：大标题顶栏 + 返回键。 */
@Composable
private fun SubPage(
    controller: NavController,
    title: String,
    content: @Composable (PaddingValues) -> Unit,
) {
    ZeroPageFrame(
        title = title,
        onBack = { controller.pop() },
        bottomInset = 16.dp,
        content = content,
    )
}

// ---------------------------------------------------------------- 主页

@Composable
private fun MainScreen(vm: AghVm, onNavigate: (Route) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Dashboard) }

    val conn by vm.conn.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = tab.label,
                actions = {
                    if (conn == Conn.OK) {
                        IconButton(onClick = { vm.detect() }) {
                            Icon(imageVector = MiuixIcons.Refresh, contentDescription = "刷新")
                        }
                    }
                },
            )
        },
        bottomBar = {
            ZeroNavigationBar(
                items = Tab.entries.map { NavBarItem(it.label, tabIcon(it)) },
                selectedIndex = tab.ordinal,
                onSelect = { tab = Tab.entries[it] },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), progress = null)
            MessageBar(message = message, onDismiss = { vm.clearMessage() })
            when (conn) {
                Conn.INIT, Conn.DETECTING -> LoadingBox(message)
                Conn.OK -> when (tab) {
                    Tab.Dashboard -> DashboardScreen(vm)
                    Tab.QueryLog -> QueryLogScreen(vm)
                    Tab.Filter -> FilteringScreen(vm)
                    Tab.More -> MoreScreen(onNavigate)
                }
                else -> ErrorPage(conn = conn, message = message, vm = vm)
            }
        }
    }
}

@Composable
private fun ErrorPage(conn: Conn, message: String, vm: AghVm) {
    val title = when (conn) {
        Conn.NO_ROOT -> "没有 root"
        Conn.NO_MODULE -> "没装模块"
        Conn.NO_PORT -> "AGH 没在跑"
        else -> "连不上"
    }
    val hint = when (conn) {
        Conn.NO_ROOT -> "首次打开会弹 root 授权，请点「允许」。读不到 AGH 端口就什么都做不了。"
        Conn.NO_MODULE -> "先刷入仓库 modules/ 下的 AGH 模块，重启手机后再打开这个 App。"
        Conn.NO_PORT -> "读不到 yaml 里的 http.address。点下面的按钮把它拉起来。"
        Conn.ERR -> message
        else -> message
    }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        com.zeroui.kit.components.AccentBanner(text = hint, danger = true)
        Text(text = title, modifier = Modifier.padding(top = 12.dp))
        TextButton(text = "重新检测", onClick = { vm.detect() }, modifier = Modifier.padding(top = 12.dp))
        if (conn == Conn.NO_PORT || conn == Conn.ERR) {
            TextButton(text = "尝试启动 AGH", onClick = { vm.restartAgh() }, modifier = Modifier.padding(top = 8.dp))
        }
        TextButton(text = "生成自检报告", onClick = { vm.diagnose() }, modifier = Modifier.padding(top = 8.dp))
        val log by vm.lastLog.collectAsStateWithLifecycle()
        if (log.isNotBlank()) {
            Box(modifier = Modifier.padding(top = 12.dp)) {
                Text(text = log, fontSize = 11.sp, color = ZeroTheme.colors.contentMuted)
            }
        }
    }
}

// ---------------------------------------------------------------- 更多

@Composable
private fun MoreScreen(onNavigate: (Route) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Entry(
            icon = MiuixIcons.Layers,
            title = "DNS 设置",
            summary = "上游 DNS、回退、引导、一键测速",
            onClick = { onNavigate(Route.Dns) },
        )
        Entry(
            icon = MiuixIcons.Replace,
            title = "DNS 重写",
            summary = "把某个域名强制解析到指定 IP",
            onClick = { onNavigate(Route.Rewrite) },
        )
        Entry(
            icon = MiuixIcons.Community,
            title = "客户端",
            summary = "按设备分别设置过滤规则",
            onClick = { onNavigate(Route.Clients) },
        )
        Entry(
            icon = MiuixIcons.Lock,
            title = "加密设置",
            summary = "DoH / DoT / DoQ 端口与证书",
            onClick = { onNavigate(Route.Encryption) },
        )
        Entry(
            icon = MiuixIcons.Tune,
            title = "系统运维",
            summary = "重启、日志、自检、紧急恢复网络",
            onClick = { onNavigate(Route.System) },
        )
        Entry(
            icon = MiuixIcons.Theme,
            title = "外观",
            summary = "Miuix ↔ Material 3 随时切换",
            onClick = { onNavigate(Route.Appearance) },
        )
        Entry(
            icon = MiuixIcons.Info,
            title = "关于",
            summary = "版本、技术栈、接口说明",
            onClick = { onNavigate(Route.About) },
        )
    }
}

@Composable
private fun Entry(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    ArrowPreference(
        title = title,
        summary = summary,
        startAction = {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.padding(end = 12.dp))
        },
        onClick = onClick,
    )
}

// ---------------------------------------------------------------- 关于

@Composable
fun AboutScreen() {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        com.zeroui.kit.components.Card {
            ListRow(title = "版本", summary = "2.1.0（纯原生）")
            com.zeroui.kit.components.HorizontalDivider()
            ListRow(title = "UI 框架", summary = "ZeroUI（Apache-2.0）+ Jetpack Compose + Miuix")
            com.zeroui.kit.components.HorizontalDivider()
            ListRow(title = "数据来源", summary = "AGH 的 /control/* REST 接口 + root shell")
        }
        com.zeroui.kit.components.SectionTitle(text = "这个版本没有的功能")
        com.zeroui.kit.components.Card {
            Text(
                text = "DHCP 服务端、拦截服务、安全搜索 —— 这三个在这个 AGH 二进制里" +
                    "根本没编译（我做过字节级查找），所以 App 里没有对应栏目。",
                fontSize = 12.sp,
                color = ZeroTheme.colors.contentMuted,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
