package io.github.yz8023.aghmanager.feature.logs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.Text as M3Text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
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
import com.zeroui.kit.components.TextField
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.ZeroPageFrame
import com.zeroui.kit.components.ButtonVariant
import com.zeroui.kit.components.rememberPullRefreshState
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.DomainAction
import io.github.yz8023.aghmanager.data.QueryLogEntry
import io.github.yz8023.aghmanager.feature.agh.AghCardModifier
import io.github.yz8023.aghmanager.feature.agh.ConnBanner
import io.github.yz8023.aghmanager.feature.agh.CountUpText
import io.github.yz8023.aghmanager.feature.agh.KeyValueRow
import io.github.yz8023.aghmanager.feature.agh.itemEntrance
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.aghContentPadding
import kotlinx.coroutines.delay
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
    val userRules by vm.userRules.collectAsStateWithLifecycle()
    val lastLog by vm.lastLog.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    SnackbarBridge(vm, snackbar)
    val pullState = rememberPullRefreshState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    var detail by remember { mutableStateOf<QueryLogEntry?>(null) }
    val ready = conn == Conn.OK

    // 搜索词变化 → 防抖后走服务端搜索（能搜完整历史，不止最近 60 条）；清空回普通列表
    var searchLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(search) {
        if (searchLoaded) delay(400)
        searchLoaded = true
        if (search.isBlank()) vm.loadQueryLog() else vm.searchQueryLog(search)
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
                if (tab != 0) {
                    vm.loadLog()
                } else if (search.isBlank()) {
                    vm.loadQueryLog()
                } else {
                    vm.searchQueryLog(search)
                }
            },
            state = pullState,
            contentPadding = padding,
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = aghContentPadding(padding),
            ) {
                if (conn.failed) {
                    item { ConnBanner(conn = conn, message = message, onRetry = { vm.detect() }) }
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
                        TextField(
                            value = search,
                            onValueChange = { search = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            label = stringResource(R.string.logs_search_hint),
                            singleLine = true,
                        )
                    }
                    item {
                        // 可视化统计头：大数字滚动 + 拦截占比条，跟首页同一种视觉语言
                        Card(
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .itemEntrance(0),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        CountUpText(
                                            value = stats.numDnsQueries,
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = stringResource(R.string.logs_stat_queries),
                                            fontSize = 12.sp,
                                            color = ZeroTheme.colors.contentMuted,
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        CountUpText(
                                            value = stats.numBlockedFiltering,
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ZeroTheme.colors.danger,
                                        )
                                        Text(
                                            text = stringResource(R.string.logs_stat_blocked),
                                            fontSize = 12.sp,
                                            color = ZeroTheme.colors.contentMuted,
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${(stats.blockedRatio * 100f).toInt()}%",
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ZeroTheme.colors.accent,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = stringResource(R.string.logs_stat_ratio),
                                            fontSize = 12.sp,
                                            color = ZeroTheme.colors.contentMuted,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                val ratio by animateFloatAsState(
                                    targetValue = stats.blockedRatio.coerceIn(0f, 1f),
                                    label = "blockedRatio",
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(ZeroTheme.colors.outline.copy(alpha = 0.25f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio)
                                            .fillMaxHeight()
                                            .background(
                                                ZeroTheme.colors.danger,
                                                RoundedCornerShape(50),
                                            ),
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                            CountUpText(
                                value = shown.size.toLong(),
                                fontSize = 12.sp,
                                color = ZeroTheme.colors.contentMuted,
                                suffix = " 条",
                            )
                            Text(
                                text = stringResource(R.string.logs_tap_hint),
                                fontSize = 12.sp,
                                color = ZeroTheme.colors.contentMuted,
                            )
                        }
                    }
                    if (shown.isEmpty()) {
                        item {
                            Card(modifier = AghCardModifier) {
                                Text(
                                    text = when {
                                        search.isNotBlank() -> stringResource(R.string.logs_search_empty)
                                        queryLog.isEmpty() -> stringResource(R.string.logs_empty)
                                        else -> stringResource(R.string.logs_empty_filtered)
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
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .itemEntrance(shown.indexOf(entry)),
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
                            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                                val logLines = lastLog.ifBlank { stringResource(R.string.logs_empty) }
                                    .lineSequence()
                                    .toList()
                                logLines.forEach { line ->
                                    M3Text(
                                        text = coloredLogLine(line),
                                        style = TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                        ),
                                        color = ZeroTheme.colors.contentMuted,
                                    )
                                }
                            }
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
            whitelisted = userRules.any { it.trim() == "@@||${entry.domain.trimEnd('.').lowercase()}^" },
            blockedByRule = userRules.any { it.trim() == "||${entry.domain.trimEnd('.').lowercase()}^" },
            enabled = ready,
            onDismiss = { detail = null },
            onAction = { action ->
                detail = null
                vm.domainAction(entry.domain, action)
            },
            onRemoveRule = { rule ->
                detail = null
                vm.removeMatchedRule(entry.domain, rule)
            },
        )
    }
}

/**
 * 列表里的一条查询日志：只有展示，没有任何按钮。
 * 想操作就点整条，详情抽屉（「二层菜单」）里再做。
 */
// 运行日志着色：日期时间前缀 / 级别 / 正文分三段上色。
// 之前整行一个灰法，日期和级别全埋在正文里（用户反馈「日期一个颜色不直观」）。
private val LogTimeColor = Color(0xFF7C8CF8)
private val LogWarnColor = Color(0xFFF59E0B)

@Composable
private fun coloredLogLine(line: String): AnnotatedString {
    val colors = ZeroTheme.colors
    val bracket = line.indexOf('[')
    if (bracket >= 0) {
        val close = line.indexOf(']', bracket)
        val levelEnd = if (close > bracket) close + 1 else line.length
        val level = line.substring(bracket, levelEnd).lowercase()
        val levelColor = when {
            "[error]" in level || "[fatal]" in level -> colors.danger
            "[warning]" in level || "[warn]" in level -> LogWarnColor
            "[debug]" in level -> colors.outline
            else -> colors.success
        }
        return buildAnnotatedString {
            val prefix = line.substring(0, bracket)
            if (prefix.isNotBlank()) {
                withStyle(SpanStyle(color = LogTimeColor)) { append(prefix) }
            }
            withStyle(SpanStyle(color = levelColor)) { append(line.substring(bracket, levelEnd)) }
            val rest = line.substring(levelEnd)
            if (rest.isNotEmpty()) {
                withStyle(SpanStyle(color = colors.contentMuted)) { append(rest) }
            }
        }
    }
    // 没有 [级别] 的行按关键词整体上色，空行原样
    val lower = line.lowercase()
    val whole = when {
        "error" in lower || "fatal" in lower -> colors.danger
        "warn" in lower -> LogWarnColor
        else -> colors.contentMuted
    }
    return AnnotatedString(line, SpanStyle(color = whole))
}

/** 查询日志耗时按快慢上色：<10ms 绿、<100ms 主题色、更慢红 —— 扫一眼知道谁在拖。 */
@Composable
private fun elapsedColor(raw: String): Color {
    if (raw.isBlank()) return ZeroTheme.colors.contentMuted
    val n = Regex("[-+]?\\d*\\.?\\d+").find(raw)?.value?.toDoubleOrNull()
        ?: return ZeroTheme.colors.contentMuted
    val lower = raw.lowercase()
    val ms = when {
        "\u00b5s" in lower || "\u03bcs" in lower || Regex("\\bus\\b").containsMatchIn(lower) -> n / 1000.0
        "ns" in lower -> n / 1_000_000.0
        "ms" in lower -> n
        "s" in lower -> n * 1000.0
        else -> n
    }
    return when {
        ms < 10 -> ZeroTheme.colors.success
        ms < 100 -> ZeroTheme.colors.accent
        else -> ZeroTheme.colors.danger
    }
}

@Composable
private fun QueryLogCard(
    entry: QueryLogEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val blocked = entry.blocked
    val accent = if (blocked) ZeroTheme.colors.danger else ZeroTheme.colors.success
    // 整条可点：点开详情抽屉做拦截 / 放行 / 加白（之前 onClick 没接上，点了没反应）
    Card(modifier = modifier.clickable(onClick = onClick)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // 左侧一条状态色条，扫一眼就能分出拦截 / 放行
            // （之前只有尺寸没有颜色，色条不可见 —— 补上 background 才生效）
            Spacer(
                modifier = Modifier
                    .width(4.dp)
                    .height(if (entry.rule.isBlank()) 66.dp else 84.dp)
                    .background(accent.copy(alpha = 0.9f), RoundedCornerShape(50)),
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
                    // 时间上主题色、客户端用正文色、耗时按快慢变色 —— 元信息不再一片灰
                    Text(
                        text = entry.displayTime,
                        fontSize = 12.sp,
                        color = ZeroTheme.colors.accent,
                        maxLines = 1,
                    )
                    Text(
                        text = entry.client,
                        modifier = Modifier.weight(1f),
                        fontSize = 12.sp,
                        color = ZeroTheme.colors.content,
                        maxLines = 1,
                    )
                    Text(text = entry.qType, fontSize = 12.sp, color = ZeroTheme.colors.contentMuted)
                    Text(
                        text = entry.elapsed,
                        fontSize = 12.sp,
                        color = elapsedColor(entry.elapsed),
                        maxLines = 1,
                    )
                }
                if (entry.rule.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = entry.rule,
                        fontSize = 12.sp,
                        color = if (blocked) {
                            ZeroTheme.colors.danger.copy(alpha = 0.85f)
                        } else {
                            ZeroTheme.colors.success.copy(alpha = 0.85f)
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 一条日志的详情抽屉（二层菜单）。
 *
 * 列表上不放任何按钮，点整条才展开这里；操作按当前状态给：
 *
 *  - **已经被拦截** → 「加入白名单」（给这个域名开例外）+「撤销这条规则」（删掉命中的规则原文）
 *  - **没有拦截**   → 「拦截」（加 `||d^`）；如果它本来就在白名单里，再给一个「移出白名单」
 */
@Composable
private fun QueryLogDetailSheet(
    entry: QueryLogEntry,
    whitelisted: Boolean,
    blockedByRule: Boolean,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onAction: (DomainAction) -> Unit,
    onRemoveRule: (String) -> Unit,
) {
    val blocked = entry.blocked
    val d = entry.domain.trimEnd('.').lowercase()
    ManagedBottomSheet(
        onDismiss = onDismiss,
        title = entry.domain.ifBlank { stringResource(R.string.logs_detail_title) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            // 状态大色块：拦截 / 放行 + 原因 + 耗时，一眼看全
            val accent = if (blocked) ZeroTheme.colors.danger else ZeroTheme.colors.success
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.12f))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (blocked) {
                            stringResource(R.string.logs_blocked)
                        } else {
                            stringResource(R.string.logs_detail_allowed)
                        },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = entry.reason.ifBlank { entry.status }
                            .ifBlank { entry.qType }
                            .ifBlank { entry.time },
                        fontSize = 12.sp,
                        color = ZeroTheme.colors.contentMuted,
                        maxLines = 1,
                    )
                }
                if (entry.elapsed.isNotBlank()) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = entry.elapsed,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                }
            }
            if (whitelisted || blockedByRule) {
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (whitelisted) StatusPill(text = "白名单", color = ZeroTheme.colors.accent)
                    if (blockedByRule) StatusPill(text = "自定义拦截", color = ZeroTheme.colors.danger)
                }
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
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (blocked) {
                    // 两个选择：给这个域名开例外（白名单），或把命中的那条规则整个撤掉
                    TextButton(
                        text = stringResource(R.string.logs_action_allowlist),
                        onClick = { close { onAction(DomainAction.ALLOW) } },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = enabled && d.isNotBlank(),
                        variant = ButtonVariant.Primary,
                    )
                    if (entry.rule.isNotBlank()) {
                        TextButton(
                            text = stringResource(R.string.logs_action_revoke_rule),
                            onClick = { close { onRemoveRule(entry.rule) } },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = enabled,
                        )
                    } else if (blockedByRule) {
                        TextButton(
                            text = stringResource(R.string.logs_action_unblock),
                            onClick = { close { onAction(DomainAction.UNBLOCK) } },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = enabled && d.isNotBlank(),
                        )
                    }
                } else {
                    TextButton(
                        text = stringResource(R.string.logs_action_block),
                        onClick = { close { onAction(DomainAction.BLOCK) } },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = enabled && d.isNotBlank(),
                        variant = ButtonVariant.Primary,
                        containerColor = ZeroTheme.colors.danger,
                        contentColor = ZeroTheme.colors.onDanger,
                    )
                    if (whitelisted) {
                        TextButton(
                            text = stringResource(R.string.logs_action_unallowlist),
                            onClick = { close { onAction(DomainAction.UNBLOCK) } },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = enabled,
                        )
                    }
                }
                TextButton(
                    text = stringResource(R.string.cancel),
                    onClick = { close { onDismiss() } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.logs_action_hint),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = ZeroTheme.colors.contentMuted,
            )
        }
    }
}

/** 详情里那个小状态胶囊。 */
@Composable
private fun StatusPill(
    text: String? = null,
    blocked: Boolean = false,
    color: Color = ZeroTheme.colors.success,
) {
    val bg = if (text == null) {
        if (blocked) ZeroTheme.colors.danger else ZeroTheme.colors.success
    } else {
        color
    }
    val label = text ?: stringResource(
        if (blocked) R.string.logs_blocked else R.string.logs_allowed,
    )
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text = label, fontSize = 12.sp, color = bg)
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
