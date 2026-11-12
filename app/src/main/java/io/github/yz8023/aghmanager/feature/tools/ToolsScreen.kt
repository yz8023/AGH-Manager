package io.github.yz8023.aghmanager.feature.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import com.zeroui.kit.components.ArrowPreference
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.ListCard
import com.zeroui.kit.components.PreferenceIcon
import com.zeroui.kit.components.SectionTitle
import com.zeroui.kit.components.SettingIcons
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.TextField
import com.zeroui.kit.components.ZeroPageFrame
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.Prefs
import io.github.yz8023.aghmanager.feature.agh.ActionRow
import io.github.yz8023.aghmanager.feature.agh.AghCardModifier
import io.github.yz8023.aghmanager.feature.agh.ConnBanner
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.aghContentPadding
import io.github.yz8023.aghmanager.navigation.AppRoute
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Redo
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Reset
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Undo
import top.yukonga.miuix.kmp.icon.extended.Update

/** 设置页：AGH 服务控制、网络急救、接口凭据、应用设置入口。 */
@Composable
fun ToolsScreen(
    bottomPadding: Dp,
    onNavigate: (AppRoute) -> Unit,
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
            if (conn != Conn.OK) {
                item { ConnBanner(conn = conn, message = message, onRetry = vm::detect) }
            }

            item { SectionTitle(stringResource(R.string.settings_service_section)) }
            item {
                ListCard(AghCardModifier) {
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
                        text = stringResource(R.string.act_refresh_filters),
                        icon = MiuixIcons.Refresh,
                        onClick = vm::refreshFilters,
                        enabled = ready,
                    )
                    ActionRow(
                        text = stringResource(R.string.act_clear_cache),
                        icon = MiuixIcons.Delete,
                        onClick = vm::clearCache,
                        enabled = ready,
                    )
                    ActionRow(
                        text = stringResource(R.string.act_reset_stats),
                        icon = MiuixIcons.Delete,
                        onClick = vm::resetStats,
                        enabled = ready,
                    )
                }
            }

            item { SectionTitle(stringResource(R.string.settings_rescue_section)) }
            item {
                ListCard(AghCardModifier) {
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

            item { CredentialCard(vm) }

            item { SectionTitle(stringResource(R.string.settings_app_section)) }
            item {
                ListCard(AghCardModifier) {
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
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                )
            }

            item { Spacer(Modifier.height(8.dp)) }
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
        SectionTitle(stringResource(R.string.settings_cred_section))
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
