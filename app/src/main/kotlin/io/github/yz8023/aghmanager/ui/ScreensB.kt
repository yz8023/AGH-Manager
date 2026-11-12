package io.github.yz8023.aghmanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeroui.kit.components.AccentBanner
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.HorizontalDivider
import com.zeroui.kit.components.SectionTitle
import com.zeroui.kit.components.Switch
import com.zeroui.kit.components.SwitchPreference
import com.zeroui.kit.components.TabRow
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.TextField
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.data.AghApi
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.FilterItem
import io.github.yz8023.aghmanager.data.b
import io.github.yz8023.aghmanager.data.i
import io.github.yz8023.aghmanager.data.s
import io.github.yz8023.aghmanager.data.strList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// =====================================================================
// 过滤规则
// =====================================================================

@Composable
fun FilteringScreen(vm: AghVm) {
    var tab by remember { mutableStateOf(0) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            TabRow(
                tabs = listOf("订阅列表", "自定义规则", "安全"),
                selectedTabIndex = tab,
                onTabSelected = { tab = it },
            )
        }
        when (tab) {
            0 -> item { FilterListPane(vm) }
            1 -> item { UserRulesPane(vm) }
            else -> item { SafetyPane(vm) }
        }
    }
}

// ---------- 订阅列表 ----------

@Composable
private fun FilterListPane(vm: AghVm) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<FilterItem>>(emptyList()) }
    var enabled by remember { mutableStateOf(true) }
    var interval by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    var newName by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            loading = true
            val r = withContext(Dispatchers.IO) {
                runCatching { AghApi.obj("/control/filtering/status") }
            }
            loading = false
            r.onSuccess {
                enabled = it.b("enabled", true)
                interval = it.i("interval", 72)
                items = it.optJSONArray("filters")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(FilterItem::parse) }
                } ?: emptyList()
                error = null
            }.onFailure { error = errText(it) }
        }
    }
    LaunchedEffect(Unit) { load() }

    Column {
        if (error != null) {
            ErrorCard(error!!) { load() }
            return
        }
        if (loading) {
            LoadingBox("正在读过滤规则…")
            return
        }

        SectionTitle(text = "总开关")
        Card {
            SwitchPreference(
                checked = enabled,
                onCheckedChange = { on ->
                    enabled = on
                    vm.act("修改过滤总开关") {
                        AghApi.post(
                            "/control/filtering/config",
                            JSONObject().put("enabled", on).put("interval", interval),
                        )
                        if (on) "过滤已开启" else "过滤已关闭"
                    }
                },
                title = "启用过滤",
                summary = "关掉之后所有拦截规则都不生效",
            )
        }

        SectionTitle(text = "订阅列表（${items.size}）")
        Card {
            if (items.isEmpty()) {
                Text(
                    text = "还没有订阅。下面加一条，或者去「系统运维」点更新规则。",
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                    modifier = Modifier.padding(12.dp),
                )
            }
            items.forEachIndexed { idx, f ->
                if (idx > 0) HorizontalDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = f.name.ifBlank { f.url.ifBlank { "(无名)" } },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = buildList {
                                    if (f.rulesCount > 0) add("${fmt(f.rulesCount.toLong())} 条规则")
                                    if (f.whitelist) add("允许列表")
                                    if (f.lastUpdated.isNotBlank()) add("更新于 ${f.lastUpdated.take(10)}")
                                }.joinToString("  ·  "),
                                fontSize = 11.sp,
                                color = ZeroTheme.colors.contentMuted,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                            if (f.url.isNotBlank()) {
                                Text(
                                    text = f.url,
                                    fontSize = 10.sp,
                                    color = ZeroTheme.colors.contentMuted,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                        Switch(
                            checked = f.enabled,
                            onCheckedChange = { on ->
                                vm.act("切换规则开关") {
                                    AghApi.post(
                                        "/control/filtering/set_url",
                                        JSONObject().put("url", f.url).put("enabled", on),
                                    )
                                    "已提交，稍后刷新"
                                }.also { load() }
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            text = "更新这条",
                            onClick = {
                                vm.act("更新单条规则") {
                                    AghApi.post(
                                        "/control/filtering/refresh",
                                        JSONObject().put("whitelist", f.whitelist).put("url", f.url),
                                    )
                                    "已触发更新"
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = "删除",
                            onClick = {
                                vm.act("删除规则") {
                                    AghApi.post(
                                        "/control/filtering/remove_url",
                                        JSONObject().put("url", f.url),
                                    )
                                    "已删除"
                                }.also { load() }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        SectionTitle(text = "添加订阅")
        Card {
            TextField(
                value = newName,
                onValueChange = { newName = it },
                label = "名称（随便起，比如「广告规则」）",
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            TextField(
                value = newUrl,
                onValueChange = { newUrl = it },
                label = "订阅地址（https://…）",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                text = "添加",
                onClick = {
                    vm.act("添加订阅") {
                        AghApi.post(
                            "/control/filtering/add_url",
                            JSONObject().put("name", newName.trim()).put("url", newUrl.trim()),
                        )
                        "已添加：${newName.trim()}"
                    }.also { load() }
                },
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

// ---------- 自定义规则 ----------

@Composable
private fun UserRulesPane(vm: AghVm) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var checkHost by remember { mutableStateOf("") }
    var checkResult by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            loading = true
            val r = withContext(Dispatchers.IO) {
                runCatching { AghApi.obj("/control/filtering/status") }
            }
            loading = false
            r.onSuccess {
                text = it.optJSONArray("user_rules")
                    ?.let { arr -> (0 until arr.length()).joinToString("\n") { i -> arr.optString(i) } }
                    .orEmpty()
                error = null
            }.onFailure { error = errText(it) }
        }
    }
    LaunchedEffect(Unit) { load() }

    Column {
        when {
            loading -> LoadingBox("正在读自定义规则…")
            error != null -> ErrorCard(error!!) { load() }
            else -> {
                SectionTitle(text = "自定义过滤规则")
                Card {
                    Text(
                        text = "一行一条，语法跟 AdGuard 一致，例如 ||example.com^ 或 @@||example.com^（放行）。",
                        fontSize = 11.sp,
                        color = ZeroTheme.colors.contentMuted,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    TextField(
                        value = text,
                        onValueChange = { text = it },
                        label = "规则",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        text = "保存（${text.lines().count { l -> l.isNotBlank() }} 条）",
                        onClick = {
                            vm.act("保存自定义规则") {
                                val arr = JSONArray()
                                text.lineSequence().map { it.trim() }.filter { it.isNotBlank() }
                                    .forEach { arr.put(it) }
                                AghApi.post("/control/filtering/set_rules", JSONObject().put("rules", arr))
                                "已保存 ${arr.length()} 条"
                            }
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                SectionTitle(text = "检查域名")
                Card {
                    TextField(
                        value = checkHost,
                        onValueChange = { checkHost = it },
                        label = "输入域名，比如 ads.example.com",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        text = "检查",
                        onClick = {
                            if (checkHost.isBlank()) return@TextButton
                            scope.launch {
                                val r = withContext(Dispatchers.IO) {
                                    runCatching {
                                        AghApi.post(
                                            "/control/filtering/check_host",
                                            JSONObject().put("host", checkHost.trim()),
                                        )
                                    }
                                }
                                checkResult = r.getOrNull() ?: errText(r.exceptionOrNull()!!)
                            }
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    if (checkResult.isNotBlank()) {
                        Text(
                            text = checkResult.take(600),
                            fontSize = 11.sp,
                            color = ZeroTheme.colors.contentMuted,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---------- 安全浏览 / 家长控制 ----------

@Composable
private fun SafetyPane(vm: AghVm) {
    val scope = rememberCoroutineScope()
    var sb by remember { mutableStateOf(false) }
    var parental by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        loaded = false
        val (a, b) = withContext(Dispatchers.IO) {
            val s = runCatching { AghApi.obj("/control/safebrowsing/status").b("enabled") }.getOrDefault(false)
            val p = runCatching { AghApi.obj("/control/parental/status").b("enabled") }.getOrDefault(false)
            s to p
        }
        sb = a; parental = b; loaded = true
    }

    Column {
        if (!loaded) {
            LoadingBox("读取中…")
            return
        }
        SectionTitle(text = "安全")
        Card {
            SwitchPreference(
                checked = sb,
                onCheckedChange = { on ->
                    sb = on
                    vm.toggleFlag("/control/safebrowsing/${if (on) "enable" else "disable"}", on, "安全浏览")
                },
                title = "安全浏览",
                summary = "拦截已知的钓鱼和恶意网站（会额外查一次 Google 数据库）",
            )
            HorizontalDivider()
            SwitchPreference(
                checked = parental,
                onCheckedChange = { on ->
                    parental = on
                    vm.toggleFlag("/control/parental/${if (on) "enable" else "disable"}", on, "家长控制")
                },
                title = "家长控制",
                summary = "屏蔽成人内容",
            )
        }
        AccentBanner(
            text = "说明：这个版本的 AGH 没有编译「拦截服务」和「安全搜索」接口，" +
                "所以这两项在 App 里不显示 —— 不是没做，是二进制里就没有。",
            modifier = Modifier.padding(top = 8.dp),
        )
        SectionTitle(text = "查询日志统计")
        StatsConfigPane(vm)
    }
}

@Composable
private fun StatsConfigPane(vm: AghVm) {
    val scope = rememberCoroutineScope()
    var interval by remember { mutableStateOf(0) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val v = withContext(Dispatchers.IO) {
            runCatching { AghApi.obj("/control/stats/config").i("interval", 1) }.getOrDefault(1)
        }
        interval = when (v) { 1 -> 0; 7 -> 1; 30 -> 2; 90 -> 3; else -> 0 }
        loaded = true
    }
    if (!loaded) return
    Card {
        com.zeroui.kit.components.DropdownPreference(
            items = listOf("保留 1 天", "保留 7 天", "保留 30 天", "保留 90 天"),
            selectedIndex = interval,
            onSelectedIndexChange = { idx ->
                interval = idx
                val days = when (idx) { 1 -> 7; 2 -> 30; 3 -> 90; else -> 1 }
                vm.act("修改统计保留时长") {
                    AghApi.post("/control/stats/config/update", JSONObject().put("interval", days))
                    "统计保留 $days 天"
                }
            },
            title = "统计数据保留",
        )
        HorizontalDivider()
        com.zeroui.kit.components.ListRow(
            title = "重置统计",
            summary = "把计数器清零，重新开始统计",
            onClick = { vm.resetStats() },
        )
    }
}

// =====================================================================
// DNS 设置
// =====================================================================

@Composable
fun DnsScreen(vm: AghVm) {
    val scope = rememberCoroutineScope()
    var upstreams by remember { mutableStateOf("") }
    var fallback by remember { mutableStateOf("") }
    var bootstrap by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var testResult by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            loading = true
            val r = withContext(Dispatchers.IO) {
                runCatching { AghApi.obj("/control/dns_info") }
            }
            loading = false
            r.onSuccess {
                upstreams = it.strList("upstream_dns").joinToString("\n")
                fallback = it.strList("fallback_dns").joinToString("\n")
                bootstrap = it.strList("bootstrap_dns").joinToString("\n")
                error = null
            }.onFailure { error = errText(it) }
        }
    }
    LaunchedEffect(Unit) { load() }

    fun save() {
        vm.act("保存 DNS 配置") {
            AghApi.post(
                "/control/dns_config",
                JSONObject()
                    .put("upstreams", JSONArray().apply { lines(upstreams).forEach { put(it) } })
                    .put("fallback", JSONArray().apply { lines(fallback).forEach { put(it) } })
                    .put("bootstrap", JSONArray().apply { lines(bootstrap).forEach { put(it) } }),
            )
            "已保存，正在生效"
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            loading -> item { LoadingBox("读取 DNS 配置…") }
            error != null -> item { ErrorCard(error!!) { load() } }
            else -> {
                item {
                    SectionTitle(text = "上游 DNS")
                    Card {
                        Text(
                            text = "一行一个。支持 1.1.1.1、tls://1.1.1.1、https://dns.google/dns-query、" +
                                "quic://dns.adguard.com、[/domain/]1.2.3.4 这些写法。",
                            fontSize = 11.sp,
                            color = ZeroTheme.colors.contentMuted,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        TextField(
                            value = upstreams,
                            onValueChange = { upstreams = it },
                            label = "上游 DNS",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item {
                    SectionTitle(text = "回退 DNS")
                    Card {
                        Text(
                            text = "上游全部解析失败时才用这些，一般填普通 IP 就行。",
                            fontSize = 11.sp,
                            color = ZeroTheme.colors.contentMuted,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        TextField(
                            value = fallback,
                            onValueChange = { fallback = it },
                            label = "回退 DNS",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item {
                    SectionTitle(text = "引导 DNS")
                    Card {
                        Text(
                            text = "用来解析上游 DoH/DoT 域名本身的 IP，必须填普通 IP，不能填域名。",
                            fontSize = 11.sp,
                            color = ZeroTheme.colors.contentMuted,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        TextField(
                            value = bootstrap,
                            onValueChange = { bootstrap = it },
                            label = "引导 DNS",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(text = "保存", onClick = { save() }, modifier = Modifier.weight(1f))
                        TextButton(
                            text = "测速",
                            onClick = {
                                scope.launch {
                                    testResult = "测试中…"
                                    val arr = JSONArray().apply { lines(upstreams).forEach { put(it) } }
                                    val r = withContext(Dispatchers.IO) {
                                        runCatching {
                                            AghApi.post("/control/test_upstream_dns", JSONObject().put("upstreams", arr))
                                        }
                                    }
                                    testResult = r.getOrNull()?.take(1500) ?: errText(r.exceptionOrNull()!!)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (testResult.isNotBlank()) {
                    item {
                        Card {
                            Text(
                                text = testResult,
                                fontSize = 11.sp,
                                color = ZeroTheme.colors.contentMuted,
                            )
                        }
                    }
                }
                item {
                    SectionTitle(text = "其它")
                    Card {
                        com.zeroui.kit.components.ListRow(
                            title = "清空 DNS 缓存",
                            summary = "改完上游之后清一下，避免命中旧记录",
                            onClick = { vm.clearCache() },
                        )
                    }
                }
            }
        }
    }
}

private val WS = Regex("\\s+")

internal fun lines(s: String): List<String> =
    s.split("\n", ",").map { it.trim() }.filter { it.isNotBlank() }
