package io.github.yz8023.aghmanager.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.Icon
import com.zeroui.kit.components.IconButton
import com.zeroui.kit.components.ListCard
import com.zeroui.kit.components.PullToRefresh
import com.zeroui.kit.components.SectionTitle
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.ZeroPageFrame
import com.zeroui.kit.components.rememberPullRefreshState
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.AppSettings
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.StatsInfo
import io.github.yz8023.aghmanager.feature.agh.AghCardModifier
import io.github.yz8023.aghmanager.feature.agh.ActionRow
import io.github.yz8023.aghmanager.feature.agh.ChartLegend
import io.github.yz8023.aghmanager.feature.agh.QueryBars
import io.github.yz8023.aghmanager.feature.agh.RatioDonut
import io.github.yz8023.aghmanager.feature.agh.ConnBanner
import io.github.yz8023.aghmanager.feature.agh.KeyValueRow
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.StatGrid
import io.github.yz8023.aghmanager.feature.agh.TopList
import io.github.yz8023.aghmanager.feature.agh.aghContentPadding
import io.github.yz8023.aghmanager.feature.agh.connLabel
import io.github.yz8023.aghmanager.navigation.AppRoute
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Reset
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Undo

/** 概览页：运行状态、快捷操作、统计。 */
@Composable
fun HomeScreen(
    bottomPadding: Dp,
    onNavigate: (AppRoute) -> Unit,
) {
    val vm = appViewModel { AghVm() }
    val conn by vm.conn.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val dnsPort by vm.dnsPort.collectAsStateWithLifecycle()
    val hijackPort by vm.hijackPort.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    SnackbarBridge(vm, snackbar)
    val pullState = rememberPullRefreshState()

    ZeroPageFrame(
        title = stringResource(R.string.tab_home),
        bottomInset = bottomPadding,
        actions = {
            IconButton(onClick = { onNavigate(AppRoute.AppSettings) }) {
                Icon(
                    imageVector = MiuixIcons.Settings,
                    contentDescription = stringResource(R.string.app_settings),
                    tint = ZeroTheme.colors.content,
                )
            }
        },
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
                item { StatusCard(vm, conn, status.version, status.dnsAddress, status.dnsPort) }

                if (conn.failed) {
                    item { ConnBanner(conn = conn, message = message, onRetry = vm::detect) }
                }

                if (dnsPort > 0 && hijackPort > 0 && dnsPort != hijackPort) {
                    item { PortMismatchCard(dnsPort = dnsPort, hijackPort = hijackPort, vm = vm) }
                }

                item { SectionTitle(stringResource(R.string.home_quick)) }
                item { QuickActions(vm) }

                item { SectionTitle(stringResource(R.string.home_chart_section)) }
                item { StatsChartCard(stats) }

                item { SectionTitle(stringResource(R.string.home_stats)) }
                item {
                    StatGrid(
                        entries = listOf(
                            stringResource(R.string.stat_queries) to stats.numDnsQueries.toString(),
                            stringResource(R.string.stat_blocked) to stats.numBlockedFiltering.toString(),
                            stringResource(R.string.stat_ratio) to "${(stats.blockedRatio * 100).toInt()}%",
                            stringResource(R.string.stat_avg) to
                                "${"%.2f".format(stats.avgProcessingTime)} ${stats.timeUnits}",
                        ),
                        modifier = AghCardModifier,
                    )
                }

                item { SectionTitle(stringResource(R.string.home_top_blocked)) }
                item {
                    TopList(
                        title = stringResource(R.string.home_top_blocked),
                        items = stats.topBlockedDomains.take(10),
                        emptyText = stringResource(R.string.home_no_data),
                    )
                }

                item { SectionTitle(stringResource(R.string.home_top_queried)) }
                item {
                    TopList(
                        title = stringResource(R.string.home_top_queried),
                        items = stats.topQueriedDomains.take(10),
                        emptyText = stringResource(R.string.home_no_data),
                    )
                }

                if (stats.topClients.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.home_top_clients)) }
                    item {
                        TopList(
                            title = stringResource(R.string.home_top_clients),
                            items = stats.topClients.take(5),
                            emptyText = stringResource(R.string.home_no_data),
                        )
                    }
                }

                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

/**
 * 统计图表卡：左边一个拦截率环形图，右边一条查询趋势柱状图。
 *
 * 之前这一页只有四个数字格子，看不出「什么时候拦得多、拦的比例有多高」。
 */
@Composable
private fun StatsChartCard(stats: StatsInfo) {
    Card(modifier = AghCardModifier) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RatioDonut(
                    ratio = stats.blockedRatio,
                    centerText = "${(stats.blockedRatio * 100).toInt()}%",
                    subText = stringResource(R.string.home_chart_ratio_sub),
                    size = 110.dp,
                )
                Spacer(Modifier.width(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_chart_trend),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZeroTheme.colors.content,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.home_chart_trend_sub),
                        fontSize = 11.sp,
                        color = ZeroTheme.colors.contentMuted,
                    )
                    Spacer(Modifier.height(10.dp))
                    QueryBars(
                        total = stats.dnsQueries,
                        blocked = stats.blockedFiltering,
                        height = 96.dp,
                    )
                    ChartLegend(
                        listOf(
                            stringResource(R.string.home_chart_total) to
                                ZeroTheme.colors.accent.copy(alpha = 0.45f),
                            stringResource(R.string.stat_blocked) to ZeroTheme.colors.danger,
                        ),
                    )
                }
            }
        }
    }
}

/** 顶部的大状态卡。 */
@Composable
private fun StatusCard(
    vm: AghVm,
    conn: Conn,
    version: String,
    dnsAddress: String,
    dnsPort: Int,
) {
    val ok = conn == Conn.OK
    Card(modifier = AghCardModifier) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(if (ok) R.string.home_running else R.string.home_not_running),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (ok) ZeroTheme.colors.success else ZeroTheme.colors.danger,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (ok) {
                            stringResource(R.string.home_version_value, version)
                        } else {
                            connLabel(conn)
                        },
                        fontSize = 13.sp,
                        color = ZeroTheme.colors.contentMuted,
                    )
                }
                Spacer(Modifier.width(12.dp))
                IconButton(onClick = vm::detect) {
                    Icon(
                        imageVector = MiuixIcons.Refresh,
                        contentDescription = stringResource(R.string.act_refresh),
                        tint = ZeroTheme.colors.accent,
                    )
                }
            }
            if (ok) {
                Spacer(Modifier.height(14.dp))
                KeyValueRow(
                    label = stringResource(R.string.home_listen),
                    value = if (dnsPort > 0) "$dnsAddress:$dnsPort" else dnsAddress,
                )
            }
        }
    }
}

/** DNS 监听端口和 iptables 劫持端口不一致，这正是断网的常见原因。 */
@Composable
private fun PortMismatchCard(dnsPort: Int, hijackPort: Int, vm: AghVm) {
    Card(modifier = AghCardModifier) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(
                text = stringResource(R.string.warn_port_mismatch_title),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZeroTheme.colors.danger,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.warn_port_mismatch_body, dnsPort, hijackPort),
                fontSize = 14.sp,
                color = ZeroTheme.colors.contentMuted,
            )
            Spacer(Modifier.height(16.dp))
            TextButton(
                text = stringResource(R.string.act_reapply),
                onClick = vm::reapplyIptables,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 概览页的快捷操作。 */
@Composable
private fun QuickActions(vm: AghVm) {
    ListCard(AghCardModifier) {
        ActionRow(
            text = stringResource(R.string.act_restart),
            icon = MiuixIcons.Reset,
            onClick = vm::restartAgh,
        )
        ActionRow(
            text = stringResource(R.string.act_refresh_filters),
            icon = MiuixIcons.Refresh,
            onClick = vm::refreshFilters,
        )
        ActionRow(
            text = stringResource(R.string.act_clear_cache),
            icon = MiuixIcons.Delete,
            onClick = vm::clearCache,
        )
        ActionRow(
            text = stringResource(R.string.act_restore_net),
            icon = MiuixIcons.Undo,
            onClick = vm::restoreNetwork,
            danger = true,
        )
    }
}

/** Reorderable cards of the home page. */
enum class HomeCard { Status, Device, Components }

private data class HomeLayout(val visible: List<HomeCard>, val hidden: List<HomeCard>)

private fun parseCards(csv: String): List<HomeCard> =
    csv.split(",").mapNotNull { name -> HomeCard.entries.firstOrNull { it.name == name } }.distinct()

private fun AppSettings.homeLayout(): HomeLayout {
    val hidden = parseCards(homeHidden)
    val saved = parseCards(homeOrder).filterNot { it in hidden }
    val visible = saved.toMutableList()
    HomeCard.entries.filterNot { it in saved || it in hidden }.forEach { card ->
        visible.add(HomeCard.entries.indexOf(card).coerceAtMost(visible.size), card)
    }
    return HomeLayout(visible, hidden)
}

/** Visible home cards in their current order. */
internal fun AppSettings.visibleHomeCards(): List<HomeCard> = homeLayout().visible
