package io.github.yz8023.aghmanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.AccentBanner
import com.zeroui.kit.components.BreathingDot
import com.zeroui.kit.components.PullToRefresh
import com.zeroui.kit.components.ArrowPreference
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.DropdownPreference
import com.zeroui.kit.components.HorizontalDivider
import com.zeroui.kit.components.ListRow
import com.zeroui.kit.components.SectionTitle
import com.zeroui.kit.components.Switch
import com.zeroui.kit.components.SwitchPreference
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.TextField
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.data.AghApi
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.QueryLogEntry
import io.github.yz8023.aghmanager.data.StatusInfo
import io.github.yz8023.aghmanager.data.b
import io.github.yz8023.aghmanager.data.i
import io.github.yz8023.aghmanager.data.s
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat

private val NF = NumberFormat.getIntegerInstance()
internal fun fmt(n: Long): String = NF.format(n)

// =====================================================================
// 仪表盘
// =====================================================================

@Composable
fun DashboardScreen(vm: AghVm) {
    val status by vm.status.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val dnsPort by vm.dnsPort.collectAsStateWithLifecycle()
    val hijackPort by vm.hijackPort.collectAsStateWithLifecycle()

    var chartMode by remember { mutableStateOf(0) }
    val busy by vm.busy.collectAsStateWithLifecycle()

    PullToRefresh(
        isRefreshing = busy,
        onRefresh = { vm.detect() },
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 端口对不上 = 断网元凶，放最上面
        if (dnsPort > 0 && hijackPort > 0 && dnsPort != hijackPort) {
            item {
                AccentBanner(
                    text = "端口不一致：DNS 监听 $dnsPort，但 iptables 劫持到 $hijackPort。" +
                        "这两个数不一致时手机基本就上不了网了，去「更多 → 系统运维」重开一次。",
                    danger = true,
                )
            }
        }

        item {
            Column {
                SectionTitle(text = "运行状态")
                Card {
                    KeyValue("AGH 版本", status.version.ifBlank { "-" })
                    KeyValue(
                        "运行状态",
                        if (status.running) "运行中" else "已停止",
                        colorOf(status.running),
                    )
                    KeyValue("DNS 地址", status.dnsAddress.ifBlank { "-" })
                    KeyValue(
                        "DNS 端口",
                        (dnsPort.takeIf { it > 0 } ?: status.dnsPort).let {
                            if (it > 0) it.toString() else "-"
                        },
                    )
                    KeyValue(
                        "iptables 劫持端口",
                        if (hijackPort > 0) hijackPort.toString() else "-",
                        if (hijackPort > 0 && dnsPort > 0 && hijackPort != dnsPort) {
                            ZeroTheme.colors.danger
                        } else {
                            ZeroTheme.colors.content
                        },
                    )
                    KeyValue(
                        "网页端口",
                        status.httpPort.takeIf { it > 0 }?.toString()
                            ?: AghApi.port.takeIf { it > 0 }?.toString() ?: "-",
                    )
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(text = "DNS 防护")
                        Switch(
                            checked = status.protectionEnabled,
                            onCheckedChange = { vm.setProtection(it) },
                        )
                    }
                }
            }
        }

        item {
            Column {
                SectionTitle(text = "统计")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(modifier = Modifier.weight(1f), label = "DNS 查询", value = fmt(stats.numDnsQueries))
                    StatTile(modifier = Modifier.weight(1f), label = "被拦截", value = fmt(stats.numBlockedFiltering), color = ZeroTheme.colors.danger)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    StatTile(modifier = Modifier.weight(1f), label = "拦截率", value = "${(stats.blockedRatio * 100).toInt()}%")
                    StatTile(modifier = Modifier.weight(1f), label = "平均耗时", value = "${"%.1f".format(stats.avgProcessingTime)} ${stats.timeUnits}")
                }
            }
        }

        item {
            Column {
                SectionTitle(text = "趋势（最近 24 小时）")
                Card {
                    com.zeroui.kit.components.TabRow(
                        tabs = listOf("DNS 查询", "被拦截"),
                        selectedTabIndex = chartMode,
                        onTabSelected = { chartMode = it },
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    BarChart(
                        values = if (chartMode == 0) stats.dnsQueries else stats.blockedFiltering,
                        color = if (chartMode == 0) ZeroTheme.colors.accent else ZeroTheme.colors.danger,
                    )
                }
            }
        }

        item {
            Column {
                SectionTitle(text = "排行 Top 5")
                Card {
                    TopList("查询最多的域名", stats.topQueriedDomains)
                    if (stats.topBlockedDomains.isNotEmpty()) {
                        HorizontalDivider()
                        TopList("被拦截最多的域名", stats.topBlockedDomains)
                    }
                    if (stats.topClients.isNotEmpty()) {
                        HorizontalDivider()
                        TopList("最活跃的设备", stats.topClients)
                    }
                    if (stats.topUpstreams.isNotEmpty()) {
                        HorizontalDivider()
                        TopList("上游响应", stats.topUpstreams)
                    }
                }
            }
        }

        item {
            Column {
                SectionTitle(text = "快捷操作")
                Card {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(text = "重启 AGH", onClick = { vm.restartAgh() }, modifier = Modifier.weight(1f))
                        TextButton(text = "更新规则", onClick = { vm.refreshFilters() }, modifier = Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(text = "重启代理", onClick = { vm.restartBox() }, modifier = Modifier.weight(1f))
                        TextButton(text = "清 DNS 缓存", onClick = { vm.clearCache() }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun HeroCard(status: StatusInfo, running: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (running) "AGH 运行中" else "AGH 已停止",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (running) ZeroTheme.colors.success else ZeroTheme.colors.danger,
                )
                Text(
                    text = listOfNotNull(
                        status.version.takeIf { it.isNotBlank() }?.let { "v$it" },
                        "127.0.0.1:${AghApi.port}".takeIf { AghApi.port > 0 },
                    ).joinToString("  ·  "),
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            BreathingDot(
                modifier = Modifier.size(14.dp),
                color = if (running) ZeroTheme.colors.success else ZeroTheme.colors.danger,
            )
        }
    }
}

@Composable
private fun colorOf(ok: Boolean) =
    if (ok) ZeroTheme.colors.success else ZeroTheme.colors.danger

@Composable
private fun TopList(title: String, items: List<Pair<String, Long>>) {
    if (items.isEmpty()) return
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = ZeroTheme.colors.contentMuted,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        items.take(5).forEach { (name, count) ->
            KeyValue(name, fmt(count))
        }
    }
}

// =====================================================================
// 查询日志
// =====================================================================

private fun isBlocked(e: QueryLogEntry): Boolean =
    e.reason.startsWith("Filtered", ignoreCase = true) ||
        e.status.equals("FILTERED", ignoreCase = true) ||
        e.reason.contains("Blocked", ignoreCase = true)

@Composable
fun QueryLogScreen(vm: AghVm) {
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<QueryLogEntry>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) }

    // 日志保留策略
    var logEnabled by remember { mutableStateOf(true) }
    var logDays by remember { mutableStateOf(0) }
    var cfgError by remember { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            loading = true
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = AghApi.get("/control/querylog?limit=300")
                    val arr = try {
                        JSONObject(raw).optJSONArray("data")
                    } catch (_: Exception) {
                        null
                    } ?: JSONArray(raw)
                    (0 until arr.length()).mapNotNull { i ->
                        arr.optJSONObject(i)?.let { QueryLogEntry.parse(it) }
                    }
                }
            }
            loading = false
            r.onSuccess { entries = it; error = null }
                .onFailure { error = errText(it) }
        }
    }

    fun loadConfig() {
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { AghApi.obj("/control/querylog/config") }
            }
            r.onSuccess {
                logEnabled = it.b("enabled", true)
                logDays = when (it.i("interval", 1)) {
                    1 -> 0; 7 -> 1; 30 -> 2; 90 -> 3; else -> 0
                }
                cfgError = null
            }.onFailure { cfgError = errText(it) }
        }
    }

    LaunchedEffect(Unit) { load(); loadConfig() }

    val shown = remember(entries, query, filter) {
        entries.filter { e ->
            (query.isBlank() || e.domain.contains(query, ignoreCase = true) ||
                e.client.contains(query, ignoreCase = true)) &&
                when (filter) {
                    1 -> isBlocked(e)
                    2 -> !isBlocked(e)
                    else -> true
                }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            TextField(
                value = query,
                onValueChange = { query = it },
                label = "按域名或设备搜索",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            com.zeroui.kit.components.TabRow(
                tabs = listOf("全部", "已拦截", "已放行"),
                selectedTabIndex = filter,
                onTabSelected = { filter = it },
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(text = "刷新", onClick = { load() }, modifier = Modifier.weight(1f))
                TextButton(
                    text = "清空日志",
                    onClick = {
                        vm.act("清空查询日志") {
                            AghApi.post("/control/querylog_clear")
                            "已清空"
                        }.also { load() }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (cfgError == null) {
            item {
                Column {
                    SectionTitle(text = "日志设置")
                    Card {
                        SwitchPreference(
                            checked = logEnabled,
                            onCheckedChange = { on ->
                                logEnabled = on
                                vm.act("修改日志开关") {
                                    AghApi.post(
                                        "/control/querylog/config/update",
                                        JSONObject()
                                            .put("enabled", on)
                                            .put("interval", intervalOf(logDays))
                                            .put("anonymize_client_ip", false),
                                    )
                                    if (on) "查询日志已开启" else "查询日志已关闭"
                                }
                            },
                            title = "记录查询日志",
                            summary = "关掉可以省一点电和内存，但日志页就没数据了",
                        )
                        HorizontalDivider()
                        DropdownPreference(
                            items = listOf("保留 1 天", "保留 7 天", "保留 30 天", "保留 90 天"),
                            selectedIndex = logDays,
                            onSelectedIndexChange = { idx ->
                                logDays = idx
                                vm.act("修改日志保留时长") {
                                    AghApi.post(
                                        "/control/querylog/config/update",
                                        JSONObject()
                                            .put("enabled", logEnabled)
                                            .put("interval", intervalOf(idx))
                                            .put("anonymize_client_ip", false),
                                    )
                                    "已设为保留 ${intervalOf(idx)} 天"
                                }
                            },
                            title = "保留时长",
                        )
                    }
                }
            }
        }

        when {
            loading -> item { LoadingBox("正在拉日志…") }
            error != null -> item { ErrorCard(error!!) { load() } }
            shown.isEmpty() -> item {
                AccentBanner(text = "没有匹配的记录（共 ${entries.size} 条）")
            }
            else -> items(shown.take(200)) { e ->
                QueryLogRow(e)
            }
        }
    }
}

private fun intervalOf(idx: Int): Int = when (idx) {
    1 -> 7; 2 -> 30; 3 -> 90; else -> 1
}

@Composable
private fun QueryLogRow(e: QueryLogEntry) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = e.domain.ifBlank { "(无域名)" },
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            StatusDot(ok = !isBlocked(e), okText = "放行", badText = "拦截")
        }
        Text(
            text = buildList {
                if (e.time.isNotBlank()) add(e.time)
                if (e.client.isNotBlank()) add(e.client)
                if (e.qType.isNotBlank()) add(e.qType)
            }.joinToString("  ·  "),
            fontSize = 11.sp,
            color = ZeroTheme.colors.contentMuted,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (e.reason.isNotBlank()) {
            Text(
                text = reasonText(e.reason),
                fontSize = 11.sp,
                color = ZeroTheme.colors.contentMuted,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (e.answer.isNotBlank()) {
            Text(
                text = "→ ${e.answer.replace("\n", ", ")}",
                fontSize = 11.sp,
                color = ZeroTheme.colors.contentMuted,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

private fun reasonText(reason: String): String = when {
    reason.startsWith("FilteredBlackList") -> "命中拦截规则"
    reason.startsWith("FilteredWhiteList") -> "在允许列表里"
    reason.startsWith("NotFilteredWhiteList") -> "允许列表放行"
    reason.startsWith("FilteredSafeBrowsing") -> "安全浏览拦截"
    reason.startsWith("FilteredParental") -> "家长控制拦截"
    reason.startsWith("FilteredSafeSearch") -> "安全搜索"
    reason.startsWith("FilteredBlockedService") -> "被封禁的服务"
    reason.startsWith("FilteredInvalid") -> "无效请求"
    reason.startsWith("FilteredRewrited") -> "重写规则"
    reason.startsWith("FilteredNotFiltered") -> "未拦截"
    reason.isBlank() -> ""
    else -> reason
}
