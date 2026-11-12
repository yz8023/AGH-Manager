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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.AccentBanner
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
import com.zeroui.kit.theme.DarkMode
import com.zeroui.kit.theme.UiStyle
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.data.AghApi
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Prefs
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
// 加密设置（DoH / DoT / DoQ）
// =====================================================================

@Composable
fun EncryptionScreen(vm: AghVm) {
    val scope = rememberCoroutineScope()
    var raw by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    var enabled by remember { mutableStateOf(false) }
    var serverName by remember { mutableStateOf("") }
    var forceHttps by remember { mutableStateOf(false) }
    var portHttps by remember { mutableStateOf("") }
    var portDot by remember { mutableStateOf("") }
    var portDoq by remember { mutableStateOf("") }
    var cert by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            loading = true
            val r = withContext(Dispatchers.IO) {
                runCatching { AghApi.obj("/control/tls/status") }
            }
            loading = false
            r.onSuccess {
                raw = it
                enabled = it.b("enabled")
                serverName = it.s("server_name")
                forceHttps = it.b("force_https")
                portHttps = it.i("port_https").takeIf { v -> v > 0 }?.toString().orEmpty()
                portDot = it.i("port_dns_over_tls").takeIf { v -> v > 0 }?.toString().orEmpty()
                portDoq = it.i("port_dns_over_quic").takeIf { v -> v > 0 }?.toString().orEmpty()
                cert = it.s("certificate_chain")
                key = it.s("private_key")
                error = null
            }.onFailure { error = errText(it) }
        }
    }
    LaunchedEffect(Unit) { load() }

    fun save() {
        vm.act("保存加密设置") {
            AghApi.post(
                "/control/tls/configure",
                JSONObject()
                    .put("enabled", enabled)
                    .put("server_name", serverName.trim())
                    .put("force_https", forceHttps)
                    .put("port_https", portHttps.toIntOrNull() ?: 443)
                    .put("port_dns_over_tls", portDot.toIntOrNull() ?: 853)
                    .put("port_dns_over_quic", portDoq.toIntOrNull() ?: 853)
                    .put("certificate_chain", cert)
                    .put("private_key", key)
                    .put("certificate_path", "")
                    .put("private_key_path", "")
                    .put("private_key_saved", key.isNotBlank()),
            )
            "已保存"
        }.also { load() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            loading -> item { LoadingBox("读取加密设置…") }
            error != null -> item { ErrorCard(error!!) { load() } }
            else -> {
                item {
                    SectionTitle(text = "证书")
                    Card {
                        KeyValue("证书有效", if (raw?.b("valid_cert") == true) "是" else "否")
                        KeyValue("证书链完整", if (raw?.b("valid_chain") == true) "是" else "否")
                        KeyValue("颁发给", raw?.s("subject").ifNullOrBlank { "-" })
                        KeyValue("颁发者", raw?.s("issuer").ifNullOrBlank { "-" })
                        KeyValue("有效期至", raw?.s("not_after").ifNullOrBlank { "-" })
                        KeyValue(
                            "覆盖域名",
                            raw?.strList("dns_names")?.joinToString(", ").ifNullOrBlank { "-" },
                        )
                        val warn = raw?.s("warning_validation").orEmpty()
                        if (warn.isNotBlank()) {
                            Text(
                                text = "警告：$warn",
                                fontSize = 11.sp,
                                color = ZeroTheme.colors.danger,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }

                item {
                    SectionTitle(text = "加密 DNS 服务端")
                    Card {
                        SwitchPreference(
                            checked = enabled,
                            onCheckedChange = { enabled = it },
                            title = "启用加密",
                            summary = "让 AGH 对外提供 DoH / DoT / DoQ",
                        )
                        HorizontalDivider()
                        TextField(
                            value = serverName,
                            onValueChange = { serverName = it },
                            label = "服务器域名",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextField(
                                value = portHttps,
                                onValueChange = { portHttps = it.filter { c -> c.isDigit() } },
                                label = "DoH 端口",
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            TextField(
                                value = portDot,
                                onValueChange = { portDot = it.filter { c -> c.isDigit() } },
                                label = "DoT 端口",
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            TextField(
                                value = portDoq,
                                onValueChange = { portDoq = it.filter { c -> c.isDigit() } },
                                label = "DoQ 端口",
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(text = "强制 HTTPS")
                            Switch(checked = forceHttps, onCheckedChange = { forceHttps = it })
                        }
                        TextButton(text = "保存", onClick = { save() }, modifier = Modifier.padding(top = 10.dp))
                    }
                }

                item {
                    SectionTitle(text = "自定义证书（可选）")
                    Card {
                        Text(
                            text = "留空就用 AGH 自签的证书。要用自己的证书，把 PEM 内容整段粘进来。",
                            fontSize = 11.sp,
                            color = ZeroTheme.colors.contentMuted,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        TextField(
                            value = cert,
                            onValueChange = { cert = it },
                            label = "证书链（PEM）",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextField(
                            value = key,
                            onValueChange = { key = it },
                            label = "私钥（PEM）",
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        TextButton(text = "保存证书", onClick = { save() }, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

private fun String?.ifNullOrBlank(block: () -> String): String =
    if (this.isNullOrBlank()) block() else this

// =====================================================================
// 系统运维
// =====================================================================

@Composable
fun SystemScreen(vm: AghVm) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val log by vm.lastLog.collectAsStateWithLifecycle()
    val dnsPort by vm.dnsPort.collectAsStateWithLifecycle()
    val hijackPort by vm.hijackPort.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()

    var user by remember { mutableStateOf(Prefs.user) }
    var pass by remember { mutableStateOf(Prefs.pass) }
    var portOverride by remember { mutableStateOf(Prefs.portOverride.takeIf { it > 0 }?.toString().orEmpty()) }

    var allowed by remember { mutableStateOf("") }
    var disallowed by remember { mutableStateOf("") }
    var blockedHosts by remember { mutableStateOf("") }
    var accessLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) {
            runCatching { AghApi.obj("/control/access/list") }
        }
        r.onSuccess {
            allowed = it.strList("allowed_clients").joinToString("\n")
            disallowed = it.strList("disallowed_clients").joinToString("\n")
            blockedHosts = it.strList("blocked_hosts").joinToString("\n")
            accessLoaded = true
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionTitle(text = "运行状态")
            Card {
                KeyValue("AGH 版本", status.version.ifBlank { "-" })
                KeyValue("网页端口", AghApi.port.takeIf { it > 0 }?.toString() ?: "-")
                KeyValue("DNS 端口", dnsPort.takeIf { it > 0 }?.toString() ?: "-")
                KeyValue(
                    "iptables 劫持端口",
                    hijackPort.takeIf { it > 0 }?.toString() ?: "-",
                    if (hijackPort > 0 && dnsPort > 0 && hijackPort != dnsPort) {
                        ZeroTheme.colors.danger
                    } else {
                        ZeroTheme.colors.content
                    },
                )
            }
        }

        item {
            SectionTitle(text = "运维操作")
            Card {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(text = "重启 AGH", onClick = { vm.restartAgh() }, modifier = Modifier.weight(1f))
                    TextButton(text = "重启代理", onClick = { vm.restartBox() }, modifier = Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(text = "更新规则", onClick = { vm.refreshFilters() }, modifier = Modifier.weight(1f))
                    TextButton(text = "清 DNS 缓存", onClick = { vm.clearCache() }, modifier = Modifier.weight(1f))
                }
            }
        }

        item {
            SectionTitle(text = "断网急救")
            Card {
                AccentBanner(
                    text = "如果点了「重启 AGH」之后整个手机都上不了网：那是 AGH 没起来，" +
                        "但 53 端口的劫持规则还挂着，所有 DNS 都被送到一个没人监听的端口。" +
                        "点下面的按钮直接把劫持撤掉，网络立刻恢复（代价是暂时没有广告过滤）。",
                    danger = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        text = "紧急恢复网络",
                        onClick = { vm.restoreNetwork() },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        text = "重新应用规则",
                        onClick = { vm.reapplyIptables() },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            SectionTitle(text = "日志与自检")
            Card {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(text = "看 AGH 日志", onClick = { vm.loadLog() }, modifier = Modifier.weight(1f))
                    TextButton(text = "生成自检报告", onClick = { vm.diagnose() }, modifier = Modifier.weight(1f))
                }
                if (log.isNotBlank()) {
                    HorizontalDivider()
                    Text(
                        text = log,
                        fontSize = 11.sp,
                        color = ZeroTheme.colors.contentMuted,
                        modifier = Modifier.padding(12.dp),
                    )
                    TextButton(
                        text = "复制",
                        onClick = { clipboard.setText(AnnotatedString(log)) },
                        modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp),
                    )
                }
            }
        }

        item {
            SectionTitle(text = "连接设置")
            Card {
                TextField(
                    value = user,
                    onValueChange = { user = it },
                    label = "管理后台用户名",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = "管理后台密码",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Text(
                    text = "改完点保存，App 会立刻用它重新连一次。默认 root / root。",
                    fontSize = 11.sp,
                    color = ZeroTheme.colors.contentMuted,
                    modifier = Modifier.padding(top = 6.dp),
                )
                TextField(
                    value = portOverride,
                    onValueChange = { portOverride = it.filter { c -> c.isDigit() } },
                    label = "端口覆盖（留空=每次自动探测）",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                TextButton(
                    text = "保存并重连",
                    onClick = {
                        Prefs.user = user.trim()
                        Prefs.pass = pass
                        Prefs.portOverride = portOverride.toIntOrNull() ?: 0
                        vm.detect()
                    },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        if (accessLoaded) {
            item {
                SectionTitle(text = "访问控制")
                Card {
                    Text(
                        text = "允许/禁止哪些 IP 使用这个 DNS，以及禁止解析哪些域名。一行一条，留空=不限制。",
                        fontSize = 11.sp,
                        color = ZeroTheme.colors.contentMuted,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    TextField(
                        value = allowed,
                        onValueChange = { allowed = it },
                        label = "允许的设备（IP / CIDR）",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextField(
                        value = disallowed,
                        onValueChange = { disallowed = it },
                        label = "禁止的设备",
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    TextField(
                        value = blockedHosts,
                        onValueChange = { blockedHosts = it },
                        label = "禁止解析的域名",
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    TextButton(
                        text = "保存访问控制",
                        onClick = {
                            vm.act("保存访问控制") {
                                AghApi.post(
                                    "/control/access/set",
                                    JSONObject()
                                        .put(
                                            "allowed_clients",
                                            JSONArray().apply { lines(allowed).forEach { put(it) } },
                                        )
                                        .put(
                                            "disallowed_clients",
                                            JSONArray().apply { lines(disallowed).forEach { put(it) } },
                                        )
                                        .put(
                                            "blocked_hosts",
                                            JSONArray().apply { lines(blockedHosts).forEach { put(it) } },
                                        ),
                                )
                                "访问控制已保存"
                            }
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }

        item {
            AccentBanner(
                text = "这个版本的 AGH 二进制里没有编译 DHCP 服务端，" +
                    "所以「DHCP 设置」这一栏整个拿掉了 —— 不是 App 漏做，是接口真的不存在。",
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
    }
}

// =====================================================================
// 外观（Miuix ↔ Material 3）
// =====================================================================

@Composable
fun AppearanceScreen() {
    val styleItems = listOf("Miuix（小米 HyperOS 风）", "Material 3（原生安卓风）")
    val darkItems = listOf("跟随系统", "浅色", "深色")

    LaunchedEffect(Unit) { /* 取值直接从 UiStyleState 读，不需要额外加载 */ }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            AccentBanner(
                text = "ZeroUI 的核心就是「一套代码、两种设计语言」。切完立刻生效，" +
                    "所有页面、控件、弹窗都会跟着换。",
            )
        }
        item {
            SectionTitle(text = "设计语言")
            Card {
                DropdownPreference(
                    items = styleItems,
                    selectedIndex = if (UiStyleState.style == UiStyle.Miuix) 0 else 1,
                    onSelectedIndexChange = { idx ->
                        UiStyleState.style = if (idx == 0) UiStyle.Miuix else UiStyle.Material
                        Prefs.style = UiStyleState.style
                    },
                    title = "界面风格",
                    summary = "当前：${if (UiStyleState.style == UiStyle.Miuix) "Miuix" else "Material 3"}",
                )
            }
        }
        item {
            SectionTitle(text = "主题")
            Card {
                DropdownPreference(
                    items = darkItems,
                    selectedIndex = UiStyleState.dark.ordinal,
                    onSelectedIndexChange = { idx ->
                        UiStyleState.dark = DarkMode.entries[idx]
                        Prefs.darkMode = UiStyleState.dark
                    },
                    title = "深浅色",
                    summary = "当前：${darkItems[UiStyleState.dark.ordinal]}",
                )
                HorizontalDivider()
                SwitchPreference(
                    checked = UiStyleState.monet,
                    onCheckedChange = {
                        UiStyleState.monet = it
                        Prefs.dynamicColor = it
                    },
                    title = "动态取色",
                    summary = "从壁纸取主色调（Android 12+）",
                )
            }
        }
        item {
            SectionTitle(text = "关于")
            Card {
                ListRow(title = "版本", summary = "2.0.0（纯原生版）")
                HorizontalDivider()
                ListRow(
                    title = "UI 框架",
                    summary = "ZeroUI（Apache-2.0）+ Jetpack Compose + Miuix",
                )
                HorizontalDivider()
                ListRow(
                    title = "数据来源",
                    summary = "AGH 自带的 /control/* REST 接口 + root shell",
                )
            }
        }
    }
}
