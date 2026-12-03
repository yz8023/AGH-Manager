package io.github.yz8023.aghmanager.feature.manage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.DialogButtons
import com.zeroui.kit.components.ListCard
import com.zeroui.kit.components.ListRow
import com.zeroui.kit.components.ManagedBottomSheet
import com.zeroui.kit.components.SectionTitle
import com.zeroui.kit.components.SwitchPreference
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.TextField
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.DnsInfo
import io.github.yz8023.aghmanager.feature.agh.AghCardModifier
import io.github.yz8023.aghmanager.feature.agh.KeyValueRow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Search
import androidx.compose.ui.graphics.vector.ImageVector

// =====================================================================
// 常规设置
// =====================================================================

/** 常规设置：防护 / 查询日志 / 统计 / 缓存 / 规则更新。 */
@Composable
fun GeneralSettingsPage(vm: AghVm, pad: PaddingValues) {
    val conn by vm.conn.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val logConfig by vm.logConfig.collectAsStateWithLifecycle()
    val ready = conn == Conn.OK

    LaunchedEffect(Unit) { vm.loadLogConfig() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = pad,
    ) {
        item { SectionTitle(stringResource(R.string.filter_protection_section)) }
        item {
            ListCard(AghCardModifier) {
                SwitchPreference(
                    title = stringResource(R.string.general_protection),
                    summary = stringResource(R.string.general_protection_sub),
                    checked = status.protectionEnabled,
                    onCheckedChange = { vm.setProtection(it) },
                    enabled = ready,
                )
            }
        }

        item { SectionTitle(stringResource(R.string.general_log_section)) }
        item {
            ListCard(AghCardModifier) {
                SwitchPreference(
                    title = stringResource(R.string.general_log_enable),
                    summary = stringResource(R.string.general_log_enable_sub),
                    checked = logConfig.enabled,
                    onCheckedChange = { vm.setLogEnabled(it) },
                    enabled = ready,
                )
            }
        }
        item {
            ListCard(AghCardModifier) {
                ActionText(
                    text = stringResource(R.string.act_clear_querylog),
                    icon = MiuixIcons.Delete,
                    onClick = vm::clearQueryLog,
                    enabled = ready,
                )
            }
        }

        item { SectionTitle(stringResource(R.string.general_stats_section)) }
        item {
            ListCard(AghCardModifier) {
                ActionText(
                    text = stringResource(R.string.act_reset_stats),
                    icon = MiuixIcons.Delete,
                    onClick = vm::resetStats,
                    enabled = ready,
                )
            }
        }

        item { SectionTitle(stringResource(R.string.general_cache)) }
        item {
            ListCard(AghCardModifier) {
                ActionText(
                    text = stringResource(R.string.act_clear_cache),
                    icon = MiuixIcons.Delete,
                    onClick = vm::clearCache,
                    enabled = ready,
                )
                ActionText(
                    text = stringResource(R.string.act_refresh_filters),
                    icon = MiuixIcons.Refresh,
                    onClick = vm::refreshFilters,
                    enabled = ready,
                )
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

// =====================================================================
// DNS 设置
// =====================================================================

/** DNS 设置：上游 DNS、Bootstrap、拦截模式、缓存、DNSSEC 等。 */
@Composable
fun DnsSettingsPage(vm: AghVm, pad: PaddingValues) {
    val info by vm.dnsInfo.collectAsStateWithLifecycle()
    val lastLog by vm.lastLog.collectAsStateWithLifecycle()
    val conn by vm.conn.collectAsStateWithLifecycle()
    val ready = conn == Conn.OK

    LaunchedEffect(Unit) { vm.loadDnsInfo() }

    // 编辑态：进入时从服务端数据初始化，所有改动只影响这个副本，保存时才整体回写
    var upstream by remember(info) { mutableStateOf(info.upstreamDns.joinToString("\n")) }
    var bootstrap by remember(info) { mutableStateOf(info.bootstrapDns.joinToString("\n")) }
    var rateLimit by remember(info) { mutableStateOf(info.rateLimit.toString()) }
    var cacheSize by remember(info) { mutableStateOf(info.cacheSize.toString()) }
    var ttlMin by remember(info) { mutableStateOf(info.cacheTtlMin.toString()) }
    var ttlMax by remember(info) { mutableStateOf(info.cacheTtlMax.toString()) }
    var edns by remember(info) { mutableStateOf(info.ednsCsEnabled) }
    var dnssec by remember(info) { mutableStateOf(info.dnssecEnabled) }
    var disableIpv6 by remember(info) { mutableStateOf(info.disableIpv6) }
    var resolveClients by remember(info) { mutableStateOf(info.resolveClients) }
    var optimistic by remember(info) { mutableStateOf(info.cacheOptimistic) }
    var mode by remember { mutableStateOf<String?>(null) }
    var blocking by remember { mutableStateOf<String?>(null) }

    val upstreamMode = mode ?: info.upstreamMode
    val blockingMode = blocking ?: info.blockingMode

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = pad) {
        item { SectionTitle(stringResource(R.string.dns_upstream_section)) }
        item {
            Card(modifier = AghCardModifier) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    MultiLineField(
                        label = stringResource(R.string.dns_upstream_label),
                        value = upstream,
                        onValueChange = { upstream = it },
                        minLines = 3,
                    )
                    Spacer(Modifier.height(14.dp))
                    MultiLineField(
                        label = stringResource(R.string.dns_bootstrap_label),
                        value = bootstrap,
                        onValueChange = { bootstrap = it },
                        minLines = 2,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.dns_bootstrap_sub),
                        fontSize = 12.sp,
                        color = ZeroTheme.colors.contentMuted,
                    )
                }
            }
        }
        item {
            ListCard(AghCardModifier) {
                ActionText(
                    text = stringResource(R.string.dns_test_upstream),
                    icon = MiuixIcons.Search,
                    onClick = {
                        vm.testUpstream(
                            upstream.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList(),
                        )
                    },
                    enabled = ready,
                )
            }
        }
        if (lastLog.isNotBlank()) {
            item {
                Card(modifier = AghCardModifier) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                        Text(
                            text = lastLog,
                            fontSize = 12.sp,
                            color = ZeroTheme.colors.contentMuted,
                        )
                    }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.dns_upstream_mode)) }
        item {
            ListCard(AghCardModifier) {
                ChoiceRow(
                    label = stringResource(R.string.dns_upstream_mode),
                    options = listOf(
                        "load_balance" to stringResource(R.string.dns_upstream_mode_load),
                        "parallel" to stringResource(R.string.dns_upstream_mode_parallel),
                        "fastest_addr" to stringResource(R.string.dns_upstream_mode_fastest),
                    ),
                    current = upstreamMode,
                    onPick = { mode = it },
                )
                ChoiceRow(
                    label = stringResource(R.string.dns_blocking_mode),
                    options = listOf(
                        "default" to "默认（返回 0.0.0.0）",
                        "refused" to "REFUSED",
                        "nxdomain" to "NXDOMAIN",
                        "null_ip" to "未指定地址",
                        "custom_ip" to "自定义 IP",
                    ),
                    current = blockingMode,
                    onPick = { blocking = it },
                )
            }
        }

        item { SectionTitle(stringResource(R.string.general_cache)) }
        item {
            Card(modifier = AghCardModifier) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    NumberField(stringResource(R.string.dns_rate_limit), rateLimit) { rateLimit = it }
                    Spacer(Modifier.height(12.dp))
                    NumberField(stringResource(R.string.dns_cache_size), cacheSize) { cacheSize = it }
                    Spacer(Modifier.height(12.dp))
                    NumberField(stringResource(R.string.dns_cache_ttl_min), ttlMin) { ttlMin = it }
                    Spacer(Modifier.height(12.dp))
                    NumberField(stringResource(R.string.dns_cache_ttl_max), ttlMax) { ttlMax = it }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.dns_flags_section)) }
        item {
            ListCard(AghCardModifier) {
                SwitchPreference(
                    title = stringResource(R.string.dns_edns),
                    summary = "edns_cs_enabled",
                    checked = edns,
                    onCheckedChange = { edns = it },
                )
                SwitchPreference(
                    title = stringResource(R.string.dns_dnssec),
                    summary = "dnssec_enabled",
                    checked = dnssec,
                    onCheckedChange = { dnssec = it },
                )
                SwitchPreference(
                    title = stringResource(R.string.dns_disable_ipv6),
                    summary = "disable_ipv6",
                    checked = disableIpv6,
                    onCheckedChange = { disableIpv6 = it },
                )
                SwitchPreference(
                    title = stringResource(R.string.dns_resolve_clients),
                    summary = "resolve_clients",
                    checked = resolveClients,
                    onCheckedChange = { resolveClients = it },
                )
                SwitchPreference(
                    title = stringResource(R.string.dns_optimistic),
                    summary = "cache_optimistic",
                    checked = optimistic,
                    onCheckedChange = { optimistic = it },
                )
            }
        }

        item {
            TextButton(
                text = stringResource(R.string.dns_apply),
                onClick = {
                    vm.saveDnsInfo(
                        DnsInfo(
                            upstreamDns = upstream.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList(),
                            bootstrapDns = bootstrap.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList(),
                            protectionEnabled = info.protectionEnabled,
                            rateLimit = rateLimit.toIntOrNull() ?: 0,
                            blockingMode = blockingMode,
                            blockingIpv4 = info.blockingIpv4,
                            blockingIpv6 = info.blockingIpv6,
                            blockedResponseTtl = info.blockedResponseTtl,
                            ednsCsEnabled = edns,
                            dnssecEnabled = dnssec,
                            disableIpv6 = disableIpv6,
                            upstreamMode = upstreamMode,
                            cacheSize = cacheSize.toLongOrNull() ?: info.cacheSize,
                            cacheTtlMin = ttlMin.toIntOrNull() ?: 0,
                            cacheTtlMax = ttlMax.toIntOrNull() ?: 0,
                            cacheOptimistic = optimistic,
                            resolveClients = resolveClients,
                            usePrivatePtrResolvers = info.usePrivatePtrResolvers,
                            localPtrUpstreams = info.localPtrUpstreams,
                            // 页面上没编辑的字段必须原样带回：dns_config 是全量覆盖，
                            // 漏传一个字段就会被 AGH 清成零值（上游超时、限速子网等）。
                            fallbackDns = info.fallbackDns,
                            upstreamDnsFile = info.upstreamDnsFile,
                            upstreamTimeout = info.upstreamTimeout,
                            ratelimitSubnetLenIpv4 = info.ratelimitSubnetLenIpv4,
                            ratelimitSubnetLenIpv6 = info.ratelimitSubnetLenIpv6,
                            ratelimitWhitelist = info.ratelimitWhitelist,
                            ednsCsUseCustom = info.ednsCsUseCustom,
                            ednsCsCustomIp = info.ednsCsCustomIp,
                        ),
                    )
                },
                modifier = AghCardModifier.fillMaxWidth(),
                enabled = ready,
            )
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

// =====================================================================
// 客户端
// =====================================================================

/** 客户端：按设备区分，可以给每台设备单独设过滤规则。 */
@Composable
fun ClientsPage(vm: AghVm, pad: PaddingValues) {
    val clients by vm.clients.collectAsStateWithLifecycle()
    val conn by vm.conn.collectAsStateWithLifecycle()
    val ready = conn == Conn.OK
    var addOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.loadClients() }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            TextButton(
                text = stringResource(R.string.clients_add),
                onClick = { addOpen = true },
                modifier = AghCardModifier.fillMaxWidth(),
                enabled = ready,
            )
        }
        item { SectionTitle(stringResource(R.string.page_clients)) }
        if (clients.isEmpty()) {
            item {
                Card(modifier = AghCardModifier) {
                    Text(
                        text = stringResource(R.string.clients_empty),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        fontSize = 14.sp,
                        color = ZeroTheme.colors.contentMuted,
                    )
                }
            }
        } else {
            item {
                ListCard(AghCardModifier) {
                    clients.forEach { c ->
                        ListRow(
                            title = c.name,
                            summary = c.ids.joinToString("、").ifBlank { "（没有标识）" },
                            onClick = null,
                        )
                        ListRow(
                            title = stringResource(R.string.rewrite_delete),
                            summary = "",
                            onClick = { vm.deleteClient(c.name) },
                            enabled = ready,
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }

    if (addOpen) {
        TwoFieldSheet(
            title = stringResource(R.string.clients_add_title),
            firstLabel = stringResource(R.string.clients_name_label),
            secondLabel = stringResource(R.string.clients_ids_label),
            hint = stringResource(R.string.clients_ids_hint),
            onDismiss = { addOpen = false },
            onConfirm = { a, b ->
                addOpen = false
                vm.addClient(a, b.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList())
            },
        )
    }
}

// =====================================================================
// DNS 重写
// =====================================================================

/** DNS 重写：把一个域名直接指向指定 IP / CNAME。 */
@Composable
fun RewritePage(vm: AghVm, pad: PaddingValues) {
    val rewrites by vm.rewrites.collectAsStateWithLifecycle()
    val conn by vm.conn.collectAsStateWithLifecycle()
    val ready = conn == Conn.OK
    var addOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.loadRewrites() }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            TextButton(
                text = stringResource(R.string.rewrite_add),
                onClick = { addOpen = true },
                modifier = AghCardModifier.fillMaxWidth(),
                enabled = ready,
            )
        }
        item { SectionTitle(stringResource(R.string.page_rewrite)) }
        if (rewrites.isEmpty()) {
            item {
                Card(modifier = AghCardModifier) {
                    Text(
                        text = stringResource(R.string.rewrite_empty),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        fontSize = 14.sp,
                        color = ZeroTheme.colors.contentMuted,
                    )
                }
            }
        } else {
            item {
                ListCard(AghCardModifier) {
                    rewrites.forEach { r ->
                        ListRow(
                            title = r.domain,
                            summary = r.answer,
                            onClick = null,
                        )
                        ListRow(
                            title = stringResource(R.string.rewrite_delete),
                            onClick = { vm.deleteRewrite(r) },
                            enabled = ready,
                        )
                    }
                }
            }
        }
        item {
            Card(modifier = AghCardModifier) {
                Text(
                    text = stringResource(R.string.rewrite_hint),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                )
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }

    if (addOpen) {
        TwoFieldSheet(
            title = stringResource(R.string.rewrite_add_title),
            firstLabel = stringResource(R.string.rewrite_domain_label),
            secondLabel = stringResource(R.string.rewrite_answer_label),
            hint = stringResource(R.string.rewrite_hint),
            onDismiss = { addOpen = false },
            onConfirm = { a, b ->
                addOpen = false
                vm.addRewrite(a, b)
            },
        )
    }
}

// =====================================================================
// 访问控制
// =====================================================================

/** 访问控制：允许 / 拒绝的客户端，以及禁止访问的域名。 */
@Composable
fun AccessPage(vm: AghVm, pad: PaddingValues) {
    val access by vm.access.collectAsStateWithLifecycle()
    val conn by vm.conn.collectAsStateWithLifecycle()
    val ready = conn == Conn.OK

    LaunchedEffect(Unit) { vm.loadAccess() }

    var allowed by remember(access) { mutableStateOf(access.allowedClients.joinToString("\n")) }
    var disallowed by remember(access) { mutableStateOf(access.disallowedClients.joinToString("\n")) }
    var hosts by remember(access) { mutableStateOf(access.blockedHosts.joinToString("\n")) }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = pad) {
        item { SectionTitle(stringResource(R.string.page_access)) }
        item {
            Card(modifier = AghCardModifier) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    MultiLineField(
                        label = stringResource(R.string.access_allowed),
                        value = allowed,
                        onValueChange = { allowed = it },
                    )
                    Spacer(Modifier.height(14.dp))
                    MultiLineField(
                        label = stringResource(R.string.access_disallowed),
                        value = disallowed,
                        onValueChange = { disallowed = it },
                    )
                    Spacer(Modifier.height(14.dp))
                    MultiLineField(
                        label = stringResource(R.string.access_blocked_hosts),
                        value = hosts,
                        onValueChange = { hosts = it },
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.access_hint),
                        fontSize = 12.sp,
                        color = ZeroTheme.colors.contentMuted,
                    )
                }
            }
        }
        item {
            TextButton(
                text = stringResource(R.string.access_apply),
                onClick = {
                    vm.saveAccess(
                        io.github.yz8023.aghmanager.data.AccessInfo(
                            allowedClients = allowed.lines(),
                            disallowedClients = disallowed.lines(),
                            blockedHosts = hosts.lines(),
                        ),
                    )
                },
                modifier = AghCardModifier.fillMaxWidth(),
                enabled = ready,
            )
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

// =====================================================================
// 加密设置（只读）
// =====================================================================

/** 加密设置：这个 AGH 只给了状态查询接口，这里只读展示。 */
@Composable
fun TlsPage(vm: AghVm, pad: PaddingValues) {
    val tls by vm.tlsSummary.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadTls() }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = pad) {
        item { SectionTitle(stringResource(R.string.page_tls)) }
        item {
            Card(modifier = AghCardModifier) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    tls.forEach { (k, v) -> KeyValueRow(label = k, value = v) }
                }
            }
        }
        item {
            Card(modifier = AghCardModifier) {
                Text(
                    text = stringResource(R.string.tls_note),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.contentMuted,
                )
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

// =====================================================================
// 共用小组件
// =====================================================================

/** 一行可点的操作。 */
@Composable
private fun ActionText(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    ListRow(
        title = text,
        startAction = {
            com.zeroui.kit.components.Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ZeroTheme.colors.accent,
                modifier = Modifier.size(22.dp),
            )
        },
        enabled = enabled,
        onClick = if (enabled) onClick else null,
    )
}

/** 多行文本输入（等宽字体，用来编辑一行一条的列表）。 */
@Composable
private fun MultiLineField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    minLines: Int = 4,
) {
    var state by remember { mutableStateOf(TextFieldValue(value)) }
    var touched by remember { mutableStateOf(false) }
    // 服务端数据是异步到的；只要用户还没动过这个框，就用最新值覆盖。
    // 不能用 remember(value) 当 key —— 那样每敲一个字都会重建 state，光标跳回开头。
    LaunchedEffect(value) { if (!touched) state = TextFieldValue(value) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = label, fontSize = 13.sp, color = ZeroTheme.colors.contentMuted)
        Spacer(Modifier.height(6.dp))
        TextField(
            value = state,
            onValueChange = {
                state = it
                touched = true
                onValueChange(it.text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = (minLines * 26).dp, max = 200.dp),
            textStyle = TextStyle(
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                color = ZeroTheme.colors.content,
            ),
            maxLines = 20,
            minLines = minLines,
        )
    }
}

/** 纯数字输入。 */
@Composable
private fun NumberField(label: String, value: String, onValueChange: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = label, fontSize = 13.sp, color = ZeroTheme.colors.contentMuted)
        Spacer(Modifier.height(6.dp))
        TextField(
            value = value,
            onValueChange = { onValueChange(it.filter(Char::isDigit)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 一组单选，用底部抽屉选。 */
@Composable
private fun ChoiceRow(
    label: String,
    options: List<Pair<String, String>>,
    current: String,
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val shown = options.firstOrNull { it.first == current }?.second ?: current.ifBlank { "-" }
    ListRow(title = label, summary = shown, onClick = { open = true })
    if (open) {
        ManagedBottomSheet(onDismiss = { open = false }, title = label) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
            ) {
                options.forEach { (value, text) ->
                    ListRow(
                        title = text,
                        summary = if (value == current) "当前" else "",
                        onClick = {
                            open = false
                            onPick(value)
                        },
                    )
                }
            }
        }
    }
}

/** 两个输入框的底部抽屉（客户端 / DNS 重写 / 订阅都在用）。 */
@Composable
private fun TwoFieldSheet(
    title: String,
    firstLabel: String,
    secondLabel: String,
    hint: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    ManagedBottomSheet(onDismiss = onDismiss, title = title) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(text = hint, fontSize = 12.sp, color = ZeroTheme.colors.contentMuted)
            Spacer(Modifier.height(12.dp))
            TextField(
                value = a,
                onValueChange = { a = it },
                label = firstLabel,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            TextField(
                value = b,
                onValueChange = { b = it },
                label = secondLabel,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            DialogButtons(
                confirmText = stringResource(R.string.save),
                confirmEnabled = a.isNotBlank() && b.isNotBlank(),
                onConfirm = { close { onConfirm(a, b) } },
                onCancel = { close { onDismiss() } },
            )
        }
    }
}
