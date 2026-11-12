package io.github.yz8023.aghmanager.feature.logs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.zeroui.kit.components.TabRow
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.ZeroPageFrame
import com.zeroui.kit.components.rememberPullRefreshState
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.QueryLogEntry
import io.github.yz8023.aghmanager.feature.agh.AghCardModifier
import io.github.yz8023.aghmanager.feature.agh.ConnBanner
import io.github.yz8023.aghmanager.feature.agh.KeyValueRow
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.aghContentPadding
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState

/** 日志页：查询日志（可按拦截结果筛选）+ 运行日志。 */
@Composable
fun LogsScreen(bottomPadding: Dp) {
    val vm = appViewModel { AghVm() }
    val conn by vm.conn.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val queryLog by vm.queryLog.collectAsStateWithLifecycle()
    val lastLog by vm.lastLog.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    SnackbarBridge(vm, snackbar)
    val pullState = rememberPullRefreshState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<QueryLogEntry?>(null) }
    val ready = conn == Conn.OK

    LaunchedEffect(Unit) {
        if (queryLog.isEmpty()) vm.loadQueryLog()
    }

    val tabs = listOf(
        stringResource(R.string.logs_query),
        stringResource(R.string.logs_runtime),
    )
    val filters = listOf(
        stringResource(R.string.logs_filter_all),
        stringResource(R.string.logs_filter_blocked),
        stringResource(R.string.logs_filter_allowed),
    )
    val shown = remember(queryLog, filter) {
        when (filter) {
            1 -> queryLog.filter { it.blocked }
            2 -> queryLog.filter { !it.blocked }
            else -> queryLog
        }
    }

    ZeroPageFrame(
        title = stringResource(R.string.tab_logs),
        bottomInset = bottomPadding,
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.padding(bottom = bottomPadding)) },
    ) { padding ->
        PullToRefresh(
            isRefreshing = busy,
            onRefresh = {
                if (tab == 0) vm.loadQueryLog() else vm.loadLog()
            },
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

                item {
                    TabRow(
                        tabs = tabs,
                        selectedTabIndex = tab,
                        onTabSelected = { tab = it },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                if (tab == 0) {
                    item {
                        TabRow(
                            tabs = filters,
                            selectedTabIndex = filter,
                            onTabSelected = { filter = it },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                        )
                    }
                    item {
                        Text(
                            text = stringResource(R.string.logs_count, shown.size),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            fontSize = 12.sp,
                            color = ZeroTheme.colors.contentMuted,
                        )
                    }
                    if (shown.isEmpty()) {
                        item {
                            Card(modifier = AghCardModifier) {
                                Text(
                                    text = if (queryLog.isEmpty()) {
                                        stringResource(R.string.logs_empty)
                                    } else {
                                        stringResource(R.string.logs_empty_filtered)
                                    },
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                    fontSize = 14.sp,
                                    color = ZeroTheme.colors.contentMuted,
                                )
                            }
                        }
                    } else {
                        items(shown) { entry ->
                            QueryLogCard(
                                entry = entry,
                                onClick = { detail = entry },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                    }
                    item {
                        TextButton(
                            text = stringResource(R.string.act_load_more),
                            onClick = { vm.loadQueryLog(200) },
                            modifier = AghCardModifier.fillMaxWidth(),
                            enabled = ready,
                        )
                    }
                    item {
                        TextButton(
                            text = stringResource(R.string.act_clear_querylog),
                            onClick = vm::clearQueryLog,
                            modifier = AghCardModifier.fillMaxWidth(),
                            enabled = ready,
                        )
                    }
                } else {
                    item { SectionTitle(stringResource(R.string.logs_runtime_sub)) }
                    item {
                        Card(modifier = AghCardModifier) {
                            Text(
                                text = lastLog.ifBlank { stringResource(R.string.logs_empty) },
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                fontSize = 12.sp,
                                color = ZeroTheme.colors.content,
                            )
                        }
                    }
                    item {
                        TextButton(
                            text = stringResource(R.string.act_read_log),
                            onClick = vm::loadLog,
                            modifier = AghCardModifier.fillMaxWidth(),
                        )
                    }
                    item {
                        TextButton(
                            text = stringResource(R.string.act_diagnose),
                            onClick = vm::diagnose,
                            modifier = AghCardModifier.fillMaxWidth(),
                        )
                    }
                }

                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }

    // 二层菜单：点某条日志才展开详情和操作，列表上不放按钮
    detail?.let { entry ->
        QueryLogDetailSheet(
            entry = entry,
            enabled = ready,
            onDismiss = { detail = null },
            onBlock = { vm.blockDomain(entry.domain, true); detail = null },
            onAllow = { vm.blockDomain(entry.domain, false); detail = null },
        )
    }
}

/**
 * 列表里的一条查询日志：只有展示，没有任何按钮。
 * 想操作就点整条，详情抽屉（「二层菜单」）里再做。
 */
@Composable
private fun QueryLogCard(
    entry: QueryLogEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val blocked = entry.blocked
    val accent = if (blocked) ZeroTheme.colors.danger else ZeroTheme.colors.success
    Card(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // 左侧一条状态色条，扫一眼就能分出拦截 / 放行
            Spacer(
                modifier = Modifier
                    .width(4.dp)
                    .height(if (entry.rule.isBlank()) 66.dp else 84.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.domain.ifBlank { entry.client },
                        modifier = Modifier.weight(1f),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = ZeroTheme.colors.content,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (blocked) {
                            stringResource(R.string.logs_blocked)
                        } else {
                            stringResource(R.string.logs_allowed)
                        },
                        fontSize = 12.sp,
                        color = accent,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = entry.client,
                        modifier = Modifier.weight(1f),
                        fontSize = 12.sp,
                        color = ZeroTheme.colors.contentMuted,
                        maxLines = 1,
                    )
                    Text(text = entry.qType, fontSize = 12.sp, color = ZeroTheme.colors.contentMuted)
                    Text(text = entry.elapsed, fontSize = 12.sp, color = ZeroTheme.colors.contentMuted)
                }
                if (entry.rule.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = entry.rule,
                        fontSize = 12.sp,
                        color = ZeroTheme.colors.contentMuted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 一条日志的详情抽屉。
 *
 * 用户的原话是「不要将旁边的什么取消拦截直接标出来，改成二层菜单」——
 * 所以列表上干干净净，拦截 / 放行这两个操作收在这里，顺带把完整字段都列出来。
 */
@Composable
private fun QueryLogDetailSheet(
    entry: QueryLogEntry,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onBlock: () -> Unit,
    onAllow: () -> Unit,
) {
    val blocked = entry.blocked
    ManagedBottomSheet(
        onDismiss = onDismiss,
        title = entry.domain.ifBlank { stringResource(R.string.logs_detail_title) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (blocked) {
                        stringResource(R.string.logs_blocked)
                    } else {
                        stringResource(R.string.logs_allowed)
                    },
                    fontSize = 13.sp,
                    color = if (blocked) ZeroTheme.colors.danger else ZeroTheme.colors.success,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = entry.qType,
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                )
            }
            Spacer(Modifier.height(10.dp))
            ListCard(Modifier.fillMaxWidth()) {
                detailRow(R.string.logs_field_time, entry.time)
                detailRow(R.string.logs_field_client, entry.client)
                if (entry.clientProto.isNotBlank()) {
                    detailRow(R.string.logs_field_proto, entry.clientProto)
                }
                detailRow(R.string.logs_field_status, entry.status)
                detailRow(R.string.logs_field_reason, entry.reason)
                if (entry.upstream.isNotBlank()) {
                    detailRow(R.string.logs_field_upstream, entry.upstream)
                }
                detailRow(R.string.logs_field_elapsed, entry.elapsed)
                if (entry.answer.isNotBlank()) {
                    detailRow(R.string.logs_field_answer, entry.answer.replace("\n", "、"))
                }
                if (entry.rule.isNotBlank()) {
                    detailRow(R.string.logs_field_rule, entry.rule)
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.logs_detail_actions),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZeroTheme.colors.content,
            )
            Spacer(Modifier.height(8.dp))
            DialogButtons(
                confirmText = stringResource(
                    if (blocked) R.string.logs_unblock else R.string.logs_block,
                ),
                confirmEnabled = enabled && entry.domain.isNotBlank(),
                cancelText = stringResource(R.string.cancel),
                onConfirm = { close { if (blocked) onAllow() else onBlock() } },
                onCancel = { close { onDismiss() } },
            )
        }
    }
}

@Composable
private fun detailRow(labelRes: Int, value: String) {
    if (value.isBlank()) return
    ListRow(
        title = stringResource(labelRes),
        summary = value,
        insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 11.dp),
    )
}
