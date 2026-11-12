package io.github.yz8023.aghmanager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.AccentBanner
import com.zeroui.kit.components.Icon
import com.zeroui.kit.components.IconButton
import com.zeroui.kit.components.LinearProgressIndicator
import com.zeroui.kit.components.LoadingIndicator
import com.zeroui.kit.components.Scaffold
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.TopAppBar
import com.zeroui.kit.components.NavBarItem
import com.zeroui.kit.components.ZeroNavigationBar
import com.zeroui.kit.theme.DarkMode
import com.zeroui.kit.theme.ThemeSettings
import com.zeroui.kit.theme.UiStyle
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.Prefs

/** 底部四个主栏目 */
enum class Tab(val label: String) {
    Dashboard("仪表盘"),
    QueryLog("查询日志"),
    Filter("过滤规则"),
    More("更多"),
}

/** 「更多」里的二级页面 */
enum class Sub(val label: String) {
    None(""),
    Dns("DNS 设置"),
    Rewrite("DNS 重写"),
    Clients("客户端"),
    Encryption("加密设置"),
    System("系统运维"),
    Appearance("外观"),
}

/** 界面风格状态。写在 composable 外面，改了整个 App 会跟着重组。 */
object UiStyleState {
    var style by mutableStateOf(Prefs.style)
    var dark by mutableStateOf(Prefs.darkMode)
    var monet by mutableStateOf(Prefs.dynamicColor)
}

private fun iconFor(tab: Tab): ImageVector = when (tab) {
    Tab.Dashboard -> IconDashboard
    Tab.QueryLog -> IconList
    Tab.Filter -> IconFilter
    Tab.More -> IconTune
}

@Composable
fun AghApp(vm: AghVm) {
    var tab by rememberSaveable { mutableStateOf(Tab.Dashboard) }
    var sub by rememberSaveable { mutableStateOf(Sub.None) }
    BackHandler(enabled = sub != Sub.None) { sub = Sub.None }

    val conn by vm.conn.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    val title = if (sub != Sub.None) sub.label else tab.label

    ZeroTheme(
        settings = ThemeSettings(
            style = UiStyleState.style,
            darkMode = UiStyleState.dark,
            dynamicColor = UiStyleState.monet,
        ),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = title,
                    actions = {
                        if (conn == Conn.OK && tab != Tab.More && sub == Sub.None) {
                            IconButton(onClick = { vm.detect() }) {
                                Icon(imageVector = IconRefresh, contentDescription = "刷新")
                            }
                        }
                    },
                )
            },
            bottomBar = {
                ZeroNavigationBar(
                    items = Tab.entries.map { NavBarItem(it.label, iconFor(it)) },
                    selectedIndex = tab.ordinal,
                    onSelect = { tab = Tab.entries[it]; sub = Sub.None },
                )
            },
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), progress = null)
                MessageBar(message = message, onDismiss = { vm.clearMessage() })
                when (conn) {
                    Conn.INIT, Conn.DETECTING -> LoadingBox(message)
                    Conn.OK -> Content(vm = vm, tab = tab, sub = sub, onOpen = { sub = it })
                    else -> ErrorPage(conn = conn, message = message, vm = vm)
                }
            }
        }
    }
}

@Composable
private fun Content(vm: AghVm, tab: Tab, sub: Sub, onOpen: (Sub) -> Unit) {
    when {
        sub == Sub.Dns -> DnsScreen(vm)
        sub == Sub.Rewrite -> RewriteScreen(vm)
        sub == Sub.Clients -> ClientsScreen(vm)
        sub == Sub.Encryption -> EncryptionScreen(vm)
        sub == Sub.System -> SystemScreen(vm)
        sub == Sub.Appearance -> AppearanceScreen()
        tab == Tab.Dashboard -> DashboardScreen(vm)
        tab == Tab.QueryLog -> QueryLogScreen(vm)
        tab == Tab.Filter -> FilteringScreen(vm)
        else -> MoreScreen(onOpen)
    }
}

@Composable
private fun ErrorPage(conn: Conn, message: String, vm: AghVm) {
    val hint = when (conn) {
        Conn.NO_ROOT -> "这个 App 需要 root 才能找到 AGH 的端口。首次打开时如果弹了授权，请点「允许」。"
        Conn.NO_MODULE -> "先刷入仓库 modules/ 目录下的 AGH 模块，重启后再打开这个 App。"
        Conn.NO_PORT -> "读不到 AGH 的网页端口。可能是 AGH 没启动，试试下面的按钮。"
        Conn.ERR -> message
        else -> message
    }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        AccentBanner(text = hint, danger = true)
        Text(
            text = when (conn) {
                Conn.NO_ROOT -> "没有 root"
                Conn.NO_MODULE -> "没装模块"
                Conn.NO_PORT -> "AGH 没在跑"
                else -> "连不上"
            },
            modifier = Modifier.padding(top = 12.dp),
        )
        TextButton(
            text = "重新检测",
            onClick = { vm.detect() },
            modifier = Modifier.padding(top = 12.dp),
        )
        if (conn == Conn.NO_PORT || conn == Conn.ERR) {
            TextButton(
                text = "尝试启动 AGH",
                onClick = { vm.restartAgh() },
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        TextButton(
            text = "生成自检报告",
            onClick = { vm.diagnose() },
            modifier = Modifier.padding(top = 8.dp),
        )
        val log by vm.lastLog.collectAsStateWithLifecycle()
        if (log.isNotBlank()) {
            Box(modifier = Modifier.padding(top = 12.dp)) {
                Text(text = log, fontSize = 11.sp, color = ZeroTheme.colors.contentMuted)
            }
        }
    }
}

/** 「更多」页：二级功能的入口 */
@Composable
private fun MoreScreen(onOpen: (Sub) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        MoreEntry("DNS 设置", "上游 DNS、回退、引导、限速、测速") { onOpen(Sub.Dns) }
        MoreEntry("DNS 重写", "把某个域名强制解析到指定 IP") { onOpen(Sub.Rewrite) }
        MoreEntry("客户端", "按设备分别设置过滤规则") { onOpen(Sub.Clients) }
        MoreEntry("加密设置", "DoH / DoT / DoQ 端口与证书") { onOpen(Sub.Encryption) }
        MoreEntry("系统运维", "重启、日志、自检、账号密码、统计") { onOpen(Sub.System) }
        MoreEntry("外观", "Miuix ↔ Material 3 随时切换") { onOpen(Sub.Appearance) }
    }
}

@Composable
private fun MoreEntry(title: String, summary: String, onClick: () -> Unit) {
    com.zeroui.kit.components.ArrowPreference(
        title = title,
        summary = summary,
        onClick = onClick,
    )
}

/** 顺手导出一下，避免别的文件重复写 LoadingIndicator 的 import */
@Composable
fun TinySpinner() = LoadingIndicator()
