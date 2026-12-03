package io.github.yz8023.aghmanager.feature.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.ListCard
import com.zeroui.kit.components.PreferenceIcon
import com.zeroui.kit.components.SectionTitle
import com.zeroui.kit.components.SettingIcons
import com.zeroui.kit.components.SwitchPreference
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.TabRow
import com.zeroui.kit.components.TextField
import com.zeroui.kit.components.ArrowPreference
import com.zeroui.kit.components.ZeroPageFrame
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.Prefs
import io.github.yz8023.aghmanager.data.StartPage
import io.github.yz8023.aghmanager.feature.agh.ActionRow
import io.github.yz8023.aghmanager.feature.agh.AghCardModifier
import io.github.yz8023.aghmanager.feature.agh.itemEntrance
import io.github.yz8023.aghmanager.feature.agh.ConnBanner
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.aghContentPadding
import io.github.yz8023.aghmanager.navigation.AppRoute
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Redo
import top.yukonga.miuix.kmp.icon.extended.Reset
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Undo
import top.yukonga.miuix.kmp.icon.extended.Update

/**
 * 管理页 —— 这一页就是 AGH 网页端左侧那排侧边栏，做成能直接点的索引。
 *
 * 之前这些功能全平铺在四个标签页里（有的根本没做），找不到是必然的。
 * 现在按网页端的分组摆出来：常规设置 / DNS 设置 / 客户端 / DNS 重写 /
 * 访问控制 / 加密设置，点进去各是一个二级页。
 */
@Composable
fun ToolsScreen(
    bottomPadding: Dp,
    onNavigate: (AppRoute) -> Unit,
    onOpenWeb: () -> Unit,
) {
    val vm = appViewModel { AghVm() }
    val conn by vm.conn.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    SnackbarBridge(vm, snackbar)
    val ready = conn == Conn.OK

    ZeroPageFrame(
        title = stringResource(R.string.tab_settings),
        bottomInset = bottomPadding,
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.padding(bottom = bottomPadding)) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = aghContentPadding(padding),
        ) {
            if (conn.failed) {
                item { ConnBanner(conn = conn, message = message, onRetry = { vm.detect() }) }
            }

            // ---------------- AGH 设置（对应网页端侧边栏 Settings） ----------------
            item { SectionTitle(stringResource(R.string.manage_general), Modifier.itemEntrance(1)) }
            item {
                ListCard(AghCardModifier.itemEntrance(2)) {
                    ArrowPreference(
                        title = stringResource(R.string.manage_general),
                        summary = stringResource(R.string.manage_general_sub),
                        startAction = { PreferenceIcon(SettingIcons.theme) },
                        onClick = { onNavigate(AppRoute.General) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.manage_dns),
                        summary = stringResource(R.string.manage_dns_sub),
                        startAction = { PreferenceIcon(SettingIcons.layers) },
                        onClick = { onNavigate(AppRoute.Dns) },
                    )
                }
            }

            // ---------------- 客户端 / 重写 / 访问控制 ----------------
            item { SectionTitle(stringResource(R.string.manage_clients), Modifier.itemEntrance(3)) }
            item {
                ListCard(AghCardModifier.itemEntrance(4)) {
                    ArrowPreference(
                        title = stringResource(R.string.manage_clients),
                        summary = stringResource(R.string.manage_clients_sub),
                        startAction = { PreferenceIcon(SettingIcons.about) },
                        onClick = { onNavigate(AppRoute.Clients) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.manage_rewrite),
                        summary = stringResource(R.string.manage_rewrite_sub),
                        startAction = { PreferenceIcon(SettingIcons.translate) },
                        onClick = { onNavigate(AppRoute.Rewrite) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.manage_access),
                        summary = stringResource(R.string.manage_access_sub),
                        startAction = { PreferenceIcon(SettingIcons.hideLauncher) },
                        onClick = { onNavigate(AppRoute.Access) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.manage_tls),
                        summary = stringResource(R.string.manage_tls_sub),
                        startAction = { PreferenceIcon(SettingIcons.keyColor) },
                        onClick = { onNavigate(AppRoute.Tls) },
                    )
                }
            }

            // ---------------- 运维与急救 ----------------
            item { SectionTitle(stringResource(R.string.manage_ops), Modifier.itemEntrance(5)) }
            item {
                ListCard(AghCardModifier.itemEntrance(6)) {
                    ActionRow(
                        text = stringResource(R.string.act_restart),
                        icon = MiuixIcons.Reset,
                        onClick = vm::restartAgh,
                    )
                    ActionRow(
                        text = stringResource(R.string.act_restart_box),
                        icon = MiuixIcons.Update,
                        onClick = vm::restartBox,
                    )
                    ActionRow(
                        text = stringResource(R.string.act_restore_net),
                        icon = MiuixIcons.Undo,
                        onClick = vm::restoreNetwork,
                        danger = true,
                    )
                    ActionRow(
                        text = stringResource(R.string.act_reapply),
                        icon = MiuixIcons.Redo,
                        onClick = vm::reapplyIptables,
                    )
                    ActionRow(
                        text = stringResource(R.string.act_diagnose),
                        icon = MiuixIcons.Search,
                        onClick = vm::diagnose,
                    )
                }
            }

            item { Box(Modifier.itemEntrance(7)) { CredentialCard(vm) } }

            // ---------------- 启动页面 ----------------
            item { Box(Modifier.itemEntrance(8)) { StartPageCard(onOpenWeb = onOpenWeb) } }

            // ---------------- 应用设置（ZeroUI 原版） ----------------
            item { SectionTitle(stringResource(R.string.settings_app_section), Modifier.itemEntrance(9)) }
            item {
                ListCard(AghCardModifier.itemEntrance(10)) {
                    ArrowPreference(
                        title = stringResource(R.string.settings_app),
                        summary = stringResource(R.string.settings_app_sub),
                        startAction = { PreferenceIcon(SettingIcons.theme) },
                        onClick = { onNavigate(AppRoute.AppSettings) },
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.settings_rescue_note),
                    modifier = Modifier.itemEntrance(11).padding(horizontal = 20.dp, vertical = 8.dp),
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                )
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

/**
 * 启动页面二选一：原生界面 / 网页版。
 *
 * 切到网页版会立刻跳过去（否则还得退出 App 再进才生效）。
 */
@Composable
private fun StartPageCard(onOpenWeb: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(Prefs.startPage) }
    Column {
        SectionTitle(stringResource(R.string.settings_start_page))
        Card(modifier = AghCardModifier) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                TabRow(
                    tabs = listOf(
                        stringResource(R.string.start_page_native),
                        stringResource(R.string.start_page_web),
                    ),
                    selectedTabIndex = page.ordinal,
                    onTabSelected = { index ->
                        val next = StartPage.entries[index]
                        if (next != page) {
                            page = next
                            Prefs.startPage = next
                            if (next == StartPage.Web) onOpenWeb()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(
                        if (page == StartPage.Web) {
                            R.string.start_page_web_sub
                        } else {
                            R.string.start_page_native_sub
                        },
                    ),
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                )
            }
        }
    }
}

/** 管理接口的账号密码和端口覆盖。 */
@Composable
private fun CredentialCard(vm: AghVm) {
    var user by rememberSaveable { mutableStateOf(Prefs.user) }
    var pass by rememberSaveable { mutableStateOf(Prefs.pass) }
    var port by rememberSaveable { mutableStateOf(Prefs.portOverride.takeIf { it > 0 }?.toString() ?: "") }

    Column {
        SectionTitle(stringResource(R.string.manage_cred))
        Card(modifier = AghCardModifier) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                TextField(
                    value = user,
                    onValueChange = { user = it },
                    label = stringResource(R.string.settings_user),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = stringResource(R.string.settings_pass),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = port,
                    onValueChange = { port = it.filter(Char::isDigit) },
                    label = stringResource(R.string.settings_port),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.settings_port_sub),
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                )
                Spacer(Modifier.height(16.dp))
                TextButton(
                    text = stringResource(R.string.settings_save),
                    onClick = {
                        Prefs.user = user.trim().ifBlank { "root" }
                        Prefs.pass = pass
                        Prefs.portOverride = port.toIntOrNull() ?: 0
                        vm.detect()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
