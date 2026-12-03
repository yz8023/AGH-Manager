package io.github.yz8023.aghmanager.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.material3.Text as M3Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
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
import io.github.yz8023.aghmanager.feature.agh.ConnBanner
import io.github.yz8023.aghmanager.feature.agh.CountUpText
import io.github.yz8023.aghmanager.feature.agh.KeyValueRow
import io.github.yz8023.aghmanager.feature.agh.QueryBars
import io.github.yz8023.aghmanager.feature.agh.RankBars
import io.github.yz8023.aghmanager.feature.agh.RatioDonut
import io.github.yz8023.aghmanager.feature.agh.SkeletonBar
import io.github.yz8023.aghmanager.feature.agh.shimmer
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.Sparkline
import io.github.yz8023.aghmanager.feature.agh.StatGrid
import io.github.yz8023.aghmanager.feature.agh.TopList
import io.github.yz8023.aghmanager.feature.agh.aghContentPadding
import io.github.yz8023.aghmanager.feature.agh.connLabel
import io.github.yz8023.aghmanager.feature.agh.itemEntrance
import io.github.yz8023.aghmanager.navigation.AppRoute
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Reset
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Undo

/** 概览页：状态卡、统计图表、排行、端口告警、快捷操作。 */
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
    val ok = conn == Conn.OK
    // 首屏还没拿到统计时用骨架屏，比一个干转圈更能说明「这里马上有内容」
    val loading = remember(conn, stats) { conn == Conn.DETECTING || (ok && stats.numDnsQueries == 0L && stats.dnsQueries.isEmpty()) }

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
            onRefresh = { vm.detect() },
            state = pullState,
            contentPadding = padding,
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = aghContentPadding(padding),
            ) {
                item {
                    HeroStatusCard(
                        conn = conn,
                        version = status.version,
                        dnsAddress = status.dnsAddress,
                        dnsPort = status.dnsPort,
                        stats = stats,
                        onRefresh = { vm.detect() },
                        modifier = Modifier.itemEntrance(0),
                    )
                }

                item {
                    AnimatedVisibility(
                        visible = conn.failed,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        ConnBanner(conn = conn, message = message, onRetry = { vm.detect() })
                    }
                }

                item {
                    AnimatedVisibility(
                        visible = dnsPort > 0 && hijackPort > 0 && dnsPort != hijackPort,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        PortMismatchCard(dnsPort = dnsPort, hijackPort = hijackPort, vm = vm)
                    }
                }

                item {
                    SectionTitle(stringResource(R.string.home_chart_section))
                }
                item {
                    if (loading) {
                        ChartSkeleton()
                    } else {
                        StatsChartCard(stats, modifier = Modifier.itemEntrance(1))
                    }
                }
                if (!loading && stats.queryTypes.isNotEmpty()) {
                    item {
                        QueryTypesCard(stats, modifier = Modifier.itemEntrance(4))
                    }
                }

                item { SectionTitle(stringResource(R.string.home_stats)) }
                item {
                    if (loading) {
                        StatGrid(
                            entries = listOf(
                                stringResource(R.string.stat_queries) to "—",
                                stringResource(R.string.stat_blocked) to "—",
                                stringResource(R.string.stat_ratio) to "—",
                                stringResource(R.string.stat_avg) to "—",
                            ),
                            modifier = AghCardModifier,
                        )
                    } else {
                        StatsGrid(stats, modifier = Modifier.itemEntrance(2))
                    }
                }

                item { SectionTitle(stringResource(R.string.home_quick)) }
                item { QuickActions(vm, modifier = Modifier.itemEntrance(3)) }

                item { SectionTitle(stringResource(R.string.home_top_blocked)) }
                item {
                    TopList(
                        title = stringResource(R.string.home_top_blocked),
                        items = stats.topBlockedDomains.take(10),
                        emptyText = if (loading) "正在统计…" else stringResource(R.string.home_no_data),
                    )
                }

                item { SectionTitle(stringResource(R.string.home_top_queried)) }
                item {
                    TopList(
                        title = stringResource(R.string.home_top_queried),
                        items = stats.topQueriedDomains.take(10),
                        emptyText = if (loading) "正在统计…" else stringResource(R.string.home_no_data),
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
 * 顶部大卡：渐变底 + 状态 + 迷你趋势线。
 *
 * 之前是一个白卡片加两行字，信息密度和「主屏」的身份都不够。
 * 渐变只用主题色，深色模式 / Material 皮肤下都跟主题走。
 */
@Composable
private fun HeroStatusCard(
    conn: Conn,
    version: String,
    dnsAddress: String,
    dnsPort: Int,
    stats: StatsInfo,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ok = conn == Conn.OK
    val tint = if (ok) ZeroTheme.colors.success else ZeroTheme.colors.danger
    Card(modifier = modifier.then(AghCardModifier)) {
        Box {
            // 一层很淡的主题色渐变，让状态卡从一堆白卡片里跳出来
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                tint.copy(alpha = 0.14f),
                                tint.copy(alpha = 0.03f),
                                ZeroTheme.colors.card.copy(alpha = 0f),
                            ),
                        ),
                    ),
            )
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (ok) R.string.home_running else R.string.home_not_running,
                            ),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = tint,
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
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = MiuixIcons.Refresh,
                            contentDescription = stringResource(R.string.act_refresh),
                            tint = ZeroTheme.colors.accent,
                        )
                    }
                }

                if (ok) {
                    Spacer(Modifier.height(12.dp))
                    KeyValueRow(
                        label = stringResource(R.string.home_listen),
                        value = if (dnsPort > 0) "$dnsAddress:$dnsPort" else dnsAddress,
                    )
                    if (stats.dnsQueries.size >= 2) {
                        Spacer(Modifier.height(6.dp))
                        Sparkline(
                            values = stats.dnsQueries,
                            color = ZeroTheme.colors.accent,
                            height = 36.dp,
                        )
                    }
                }
            }
        }
    }
}

/** 统计图表卡：拦截率环形图 + 查询趋势柱状图。 */
@Composable
private fun StatsChartCard(stats: StatsInfo, modifier: Modifier = Modifier) {
    Card(modifier = modifier.then(AghCardModifier)) {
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
                        fontSize = 12.sp,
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

/** 平均耗时换算成毫秒。AGH 的 time_units 会随量级变（s / ms / us / ns），统一成 ms 才好比较。 */
private fun avgMsValue(stats: StatsInfo): Double = when (stats.timeUnits.trim().lowercase()) {
    "s", "sec", "secs", "second", "seconds" -> stats.avgProcessingTime * 1000.0
    "us", "\u00b5s", "\u03bcs" -> stats.avgProcessingTime / 1000.0
    "ns", "nanoseconds" -> stats.avgProcessingTime / 1_000_000.0
    else -> stats.avgProcessingTime
}

/** ms 数字按量级自适应小数位，免得出现 "0.00 ms" 这种空样子。 */
private fun msText(ms: Double): String = when {
    ms >= 100 -> "%.0f".format(ms)
    ms >= 10 -> "%.1f".format(ms)
    ms >= 1 -> "%.2f".format(ms)
    ms >= 0.01 -> "%.3f".format(ms)
    else -> "%.4f".format(ms)
}

/** 数字越长字号越小：精确值不缩写，也不会把格子撑破。 */
private fun statValueSize(digits: Int): TextUnit = when {
    digits > 10 -> 19.sp
    digits > 8 -> 22.sp
    else -> 26.sp
}

/** 查询类型分布：多色横条图（A / AAAA / CNAME …），比纯数字排行更直观。 */
@Composable
private fun QueryTypesCard(stats: StatsInfo, modifier: Modifier = Modifier) {
    Card(modifier = modifier.then(AghCardModifier)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(
                text = stringResource(R.string.home_top_types),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZeroTheme.colors.content,
            )
            Spacer(Modifier.height(12.dp))
            RankBars(
                items = stats.queryTypes.take(6),
                barColors = listOf(
                    ZeroTheme.colors.accent,
                    Color(0xFF8B5CF6),
                    ZeroTheme.colors.success,
                    Color(0xFFF59E0B),
                    Color(0xFF06B6D4),
                ),
            )
        }
    }
}

/** 单个统计格：大数字 + 圆点标签，可选底部微图（进度条 / 速度徽标）。 */
@Composable
private fun StatCell(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    slot: (@Composable () -> Unit)? = null,
    value: @Composable () -> Unit,
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
            // 数字行统一 34dp 底对齐：字号长短不一，标签也能横向成线
            Box(modifier = Modifier.height(34.dp), contentAlignment = Alignment.BottomStart) {
                value()
            }
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = ZeroTheme.colors.contentMuted,
                    maxLines = 1,
                )
            }
            if (slot != null) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier.fillMaxWidth().height(20.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    slot()
                }
            }
        }
    }
}

/**
 * 四个统计格，数字带滚动动画。
 *
 * v2.8.8 观感升级：数值按语义上色（查询蓝 / 拦截红 / 耗时按快慢）、
 * 千分位分组、单位小字、标签前圆点；拦截率带迷你进度条、平均耗时带速度徽标。
 * 之前四格全是「黑数字 + 灰标签」，一片平。
 */
@Composable
private fun StatsGrid(stats: StatsInfo, modifier: Modifier = Modifier) {
    val colors = ZeroTheme.colors
    val ms = avgMsValue(stats)
    val speedColor = when {
        ms < 100 -> colors.success
        ms < 500 -> colors.accent
        else -> colors.danger
    }
    val barProgress by animateFloatAsState(
        targetValue = stats.blockedRatio.coerceIn(0f, 1f),
        label = "ratioBar",
    )
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCell(
                label = stringResource(R.string.stat_queries),
                accent = colors.accent,
                modifier = Modifier.weight(1f),
            ) {
                CountUpText(
                    value = stats.numDnsQueries,
                    fontSize = statValueSize(stats.numDnsQueries.toString().length),
                    fontWeight = FontWeight.Bold,
                    color = colors.accent,
                    grouped = true,
                )
            }
            StatCell(
                label = stringResource(R.string.stat_blocked),
                accent = colors.danger,
                modifier = Modifier.weight(1f),
            ) {
                CountUpText(
                    value = stats.numBlockedFiltering,
                    fontSize = statValueSize(stats.numBlockedFiltering.toString().length),
                    fontWeight = FontWeight.Bold,
                    color = colors.danger,
                    grouped = true,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCell(
                label = stringResource(R.string.stat_ratio),
                accent = colors.danger,
                modifier = Modifier.weight(1f),
                slot = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.danger.copy(alpha = 0.15f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(barProgress)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(colors.danger.copy(alpha = 0.65f), colors.danger),
                                    ),
                                ),
                        )
                    }
                },
            ) {
                // 大数字 + 小单位混排：同一行文本，基线天然对齐
                M3Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.danger,
                            ),
                        ) { append("${(stats.blockedRatio * 100).toInt()}") }
                        withStyle(
                            SpanStyle(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.danger,
                            ),
                        ) { append("%") }
                    },
                    maxLines = 1,
                )
            }
            StatCell(
                label = stringResource(R.string.stat_avg),
                accent = speedColor,
                modifier = Modifier.weight(1f),
                slot = {
                    Text(
                        text = when {
                            ms < 100 -> "流畅"
                            ms < 500 -> "正常"
                            else -> "偏慢"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = speedColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(speedColor.copy(alpha = 0.12f))
                            .padding(horizontal = 9.dp, vertical = 2.dp),
                    )
                },
            ) {
                M3Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                fontSize = statValueSize(msText(ms).length),
                                fontWeight = FontWeight.Bold,
                                color = speedColor,
                            ),
                        ) { append(msText(ms)) }
                        withStyle(
                            SpanStyle(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = ZeroTheme.colors.contentMuted,
                            ),
                        ) { append(" ms") }
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

/** 数据还没到时的图表骨架屏。 */
@Composable
private fun ChartSkeleton() {
    Card(modifier = AghCardModifier) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBlock(Modifier.weight(0.34f).height(96.dp))
                Spacer(Modifier.width(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    SkeletonBar(widthFraction = 0.6f, height = 12.dp)
                    Spacer(Modifier.height(10.dp))
                    SkeletonBar(widthFraction = 1f, height = 96.dp)
                    Spacer(Modifier.height(12.dp))
                    SkeletonBar(widthFraction = 0.45f, height = 10.dp)
                }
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
private fun QuickActions(vm: AghVm, modifier: Modifier = Modifier) {
    ListCard(modifier.then(AghCardModifier)) {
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

/** 骨架屏里的一个整块占位（图表左边那个环形图的位置）。 */
@Composable
private fun SkeletonBlock(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(52.dp))
            .background(ZeroTheme.colors.contentMuted.copy(alpha = 0.12f))
            .shimmer(),
    )
}
