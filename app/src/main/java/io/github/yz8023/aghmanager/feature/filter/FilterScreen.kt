package io.github.yz8023.aghmanager.feature.filter

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.DialogButtons
import com.zeroui.kit.components.ListCard
import com.zeroui.kit.components.ListRow
import com.zeroui.kit.components.ManagedBottomSheet
import com.zeroui.kit.components.PullToRefresh
import com.zeroui.kit.components.SectionTitle
import com.zeroui.kit.components.SwitchPreference
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.TextField
import com.zeroui.kit.components.ZeroPageFrame
import com.zeroui.kit.components.rememberPullRefreshState
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.feature.agh.AghCardModifier
import io.github.yz8023.aghmanager.feature.agh.ConnBanner
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.aghContentPadding
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState

/** 过滤页：防护开关、安全浏览 / 家长控制、订阅列表、自定义规则。 */
@Composable
fun FilterScreen(bottomPadding: Dp) {
    val vm = appViewModel { AghVm() }
    val conn by vm.conn.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val safeBrowsing by vm.safeBrowsing.collectAsStateWithLifecycle()
    val parental by vm.parental.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val userRules by vm.userRules.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    SnackbarBridge(vm, snackbar)
    val pullState = rememberPullRefreshState()
    val ready = conn == Conn.OK
    var editorOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (filters.isEmpty() && userRules.isEmpty()) vm.loadFilters()
    }

    ZeroPageFrame(
        title = stringResource(R.string.tab_filter),
        bottomInset = bottomPadding,
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.padding(bottom = bottomPadding)) },
    ) { padding ->
        PullToRefresh(
            isRefreshing = busy,
            onRefresh = vm::detect,
            state = pullState,
            contentPadding = padding,
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = aghContentPadding(padding),
            ) {
                if (conn.failed) {
                    item { ConnBanner(conn = conn, message = message, onRetry = vm::detect) }
                }

                item { SectionTitle(stringResource(R.string.filter_protection_section)) }
                item {
                    ListCard(AghCardModifier) {
                        SwitchPreference(
                            title = stringResource(R.string.filter_protection),
                            summary = stringResource(R.string.filter_protection_sub),
                            checked = status.protectionEnabled,
                            onCheckedChange = { vm.setProtection(it) },
                            enabled = ready,
                        )
                    }
                }

                item { SectionTitle(stringResource(R.string.filter_safety_section)) }
                item {
                    ListCard(AghCardModifier) {
                        SwitchPreference(
                            title = stringResource(R.string.filter_safebrowsing),
                            summary = stringResource(R.string.filter_safebrowsing_sub),
                            checked = safeBrowsing,
                            onCheckedChange = { vm.setSafeBrowsing(it) },
                            enabled = ready,
                        )
                        SwitchPreference(
                            title = stringResource(R.string.filter_parental),
                            summary = stringResource(R.string.filter_parental_sub),
                            checked = parental,
                            onCheckedChange = { vm.setParental(it) },
                            enabled = ready,
                        )
                    }
                }

                item { SectionTitle(stringResource(R.string.filter_lists_section)) }
                item {
                    if (filters.isEmpty()) {
                        Card(modifier = AghCardModifier) {
                            ListRow(
                                title = stringResource(R.string.filter_lists_empty),
                                summary = stringResource(R.string.filter_lists_empty_sub),
                            )
                        }
                    } else {
                        ListCard(AghCardModifier) {
                            filters.forEach { filter ->
                                SwitchPreference(
                                    title = filter.name.ifBlank { filter.url },
                                    summary = stringResource(R.string.filter_rules_count, filter.rulesCount),
                                    checked = filter.enabled,
                                    onCheckedChange = { vm.setFilterEnabled(filter.url, it) },
                                )
                            }
                        }
                    }
                }

                item {
                    TextButton(
                        text = stringResource(R.string.act_refresh_filters),
                        onClick = vm::refreshFilters,
                        modifier = AghCardModifier.fillMaxWidth(),
                        enabled = ready,
                    )
                }

                item { SectionTitle(stringResource(R.string.filter_user_rules_section)) }
                item {
                    ListCard(AghCardModifier) {
                        ListRow(
                            title = stringResource(R.string.filter_user_rules),
                            summary = if (userRules.isEmpty()) {
                                stringResource(R.string.filter_user_rules_empty)
                            } else {
                                stringResource(R.string.filter_user_rules_sub, userRules.size)
                            },
                            endActions = {
                                Text(
                                    text = stringResource(R.string.filter_user_rules_open),
                                    fontSize = 14.sp,
                                    color = ZeroTheme.colors.accent,
                                )
                            },
                            onClick = { editorOpen = true },
                            enabled = ready,
                        )
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.filter_note),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        fontSize = 12.sp,
                        color = ZeroTheme.colors.contentMuted,
                    )
                }

                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }

    // 每次打开都重新从 VM 里取一次，避免用到上次编辑留下的旧文本
    if (editorOpen) {
        RulesEditorSheet(
            initial = userRules.joinToString("\n"),
            onDismiss = { editorOpen = false },
            onSave = { text ->
                editorOpen = false
                vm.saveUserRules(text)
            },
        )
    }
}

/**
 * 自定义过滤规则编辑器。
 *
 * 用底部抽屉而不是跳页，是为了让「看一眼现有规则 → 改一行 → 保存」在一个屏幕里完成，
 * 也顺带避开了大段文本在页面转场动画里闪烁的问题。
 */
@Composable
private fun RulesEditorSheet(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(TextFieldValue(initial)) }
    ManagedBottomSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.filter_user_rules_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.filter_user_rules_hint),
                fontSize = 12.sp,
                color = ZeroTheme.colors.contentMuted,
            )
            Spacer(Modifier.height(12.dp))
            TextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 380.dp),
                textStyle = TextStyle(
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = ZeroTheme.colors.content,
                ),
                maxLines = 30,
                minLines = 10,
            )
            Spacer(Modifier.height(16.dp))
            DialogButtons(
                confirmText = stringResource(R.string.save),
                onConfirm = { close { onSave(text.text) } },
                onCancel = { close { onDismiss() } },
            )
        }
    }
}
