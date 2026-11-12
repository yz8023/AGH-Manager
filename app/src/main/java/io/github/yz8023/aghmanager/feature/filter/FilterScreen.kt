package io.github.yz8023.aghmanager.feature.filter

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.ListCard
import com.zeroui.kit.components.ListRow
import com.zeroui.kit.components.PullToRefresh
import com.zeroui.kit.components.SectionTitle
import com.zeroui.kit.components.SwitchPreference
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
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

/** 过滤页：防护开关、安全浏览 / 家长控制、订阅列表。 */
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

    val snackbar = remember { SnackbarHostState() }
    SnackbarBridge(vm, snackbar)
    val pullState = rememberPullRefreshState()
    val ready = conn == Conn.OK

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
                if (conn != Conn.OK) {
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
}
