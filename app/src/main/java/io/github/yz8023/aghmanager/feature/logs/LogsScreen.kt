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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.aghContentPadding
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState

/** 日志页：查询日志和运行日志两个页签。 */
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

    val tabs = listOf(
        stringResource(R.string.logs_query),
        stringResource(R.string.logs_runtime),
    )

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
                if (conn != Conn.OK) {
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
                    item { SectionTitle(stringResource(R.string.logs_query_sub)) }
                    if (queryLog.isEmpty()) {
                        item {
                            Card(modifier = AghCardModifier) {
                                Text(
                                    text = stringResource(R.string.logs_empty),
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                    fontSize = 14.sp,
                                    color = ZeroTheme.colors.contentMuted,
                                )
                            }
                        }
                    } else {
                        items(queryLog.size) { index ->
                            QueryLogCard(queryLog[index], modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                        }
                    }
                    item {
                        TextButton(
                            text = stringResource(R.string.act_load_more),
                            onClick = { vm.loadQueryLog(200) },
                            modifier = AghCardModifier.fillMaxWidth(),
                            enabled = conn == Conn.OK,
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
}

/** 一条查询日志。 */
@Composable
private fun QueryLogCard(entry: QueryLogEntry, modifier: Modifier = Modifier) {
    val blocked = entry.reason.contains("Filtered", ignoreCase = true)
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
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
                    text = if (blocked) stringResource(R.string.logs_blocked) else stringResource(R.string.logs_allowed),
                    fontSize = 12.sp,
                    color = if (blocked) ZeroTheme.colors.danger else ZeroTheme.colors.success,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = entry.client,
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                    maxLines = 1,
                )
                Text(
                    text = entry.qType,
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                )
                Text(
                    text = entry.elapsed,
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                )
            }
            if (entry.rule.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = entry.rule,
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                    maxLines = 2,
                )
            }
        }
    }
}
