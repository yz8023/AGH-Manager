package io.github.yz8023.aghmanager.feature.filter

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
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
import com.zeroui.kit.components.SwitchPreference
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.TextField
import com.zeroui.kit.components.ZeroPageFrame
import com.zeroui.kit.components.rememberPullRefreshState
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.FilterItem
import io.github.yz8023.aghmanager.feature.agh.AghCardModifier
import io.github.yz8023.aghmanager.feature.agh.ConnBanner
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.itemEntrance
import io.github.yz8023.aghmanager.feature.agh.aghContentPadding
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState

/**
 * 过滤页。
 *
 * 分组完全照 AGH 网页端侧边栏的「Filters」来：
 *   防护 / 安全 / DNS 黑名单 / DNS 白名单 / 自定义过滤规则 / 拦截服务
 * 黑名单和白名单其实是同一份订阅列表，按 `whitelist` 字段分成两段展示。
 */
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
    val userRules by vm.userRules.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    SnackbarBridge(vm, snackbar)
    val pullState = rememberPullRefreshState()
    val ready = conn == Conn.OK
    var editorOpen by remember { mutableStateOf(false) }
    var addFor: Boolean? by remember { mutableStateOf(null) }

    LaunchedEffect(Unit) {
        if (filters.isEmpty() && userRules.isEmpty()) vm.loadFilters()
    }

    val blocklists = remember(filters) { filters.filter { !it.whitelist } }
    val allowlists = remember(filters) { filters.filter { it.whitelist } }

    ZeroPageFrame(
        title = stringResource(R.string.tab_filter),
        bottomInset = bottomPadding,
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
                if (conn.failed) {
                    item { ConnBanner(conn = conn, message = message, onRetry = { vm.detect() }) }
                }

                // ---------------- 防护 ----------------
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

                // ---------------- 安全 ----------------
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

                // ---------------- DNS 黑名单 ----------------
                item { SectionTitle(stringResource(R.string.filter_blocklist_section)) }
                item {
                    FilterList(
                        items = blocklists,
                        ready = ready,
                        emptyText = stringResource(R.string.filter_empty_hint),
                        onToggle = { url, on -> vm.setFilterEnabled(url, on) },
                        onRemove = { vm.removeFilterUrl(it.url, false) },
                        modifier = Modifier.itemEntrance(1),
                    )
                }
                item {
                    TextButton(
                        text = stringResource(R.string.filter_add_url),
                        onClick = { addFor = false },
                        modifier = AghCardModifier.fillMaxWidth(),
                        enabled = ready,
                    )
                }

                // ---------------- DNS 白名单 ----------------
                item { SectionTitle(stringResource(R.string.filter_allowlist_section)) }
                item {
                    FilterList(
                        items = allowlists,
                        ready = ready,
                        emptyText = stringResource(R.string.filter_empty_hint),
                        onToggle = { url, on -> vm.setFilterEnabled(url, on) },
                        onRemove = { vm.removeFilterUrl(it.url, true) },
                    )
                }
                item {
                    TextButton(
                        text = stringResource(R.string.filter_add_url),
                        onClick = { addFor = true },
                        modifier = AghCardModifier.fillMaxWidth(),
                        enabled = ready,
                    )
                }
                item {
                    TextButton(
                        text = stringResource(R.string.act_refresh_filters),
                        onClick = vm::refreshFilters,
                        modifier = AghCardModifier.fillMaxWidth(),
                        enabled = ready,
                    )
                }

                // ---------------- 自定义过滤规则 ----------------
                item { SectionTitle(stringResource(R.string.filter_user_rules_section)) }
                item {
                    ListCard(AghCardModifier) {
                        ListRow(
                            title = stringResource(R.string.filter_user_rules),
                            summary = if (userRules.isEmpty()) {
                                stringResource(R.string.filter_user_rules_empty)
                            } else {
                                stringResource(R.string.filter_user_rules_sub, userRules.size)
                            },
                            endActions = {
                                Text(
                                    text = stringResource(R.string.filter_user_rules_open),
                                    fontSize = 14.sp,
                                    color = ZeroTheme.colors.accent,
                                )
                            },
                            onClick = { editorOpen = true },
                            enabled = ready,
                        )
                    }
                }

                // ---------------- 拦截服务 ----------------
                item { SectionTitle(stringResource(R.string.filter_services_section)) }
                item {
                    Card(modifier = AghCardModifier) {
                        Text(
                            text = stringResource(R.string.filter_services_note),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            fontSize = 13.sp,
                            color = ZeroTheme.colors.contentMuted,
                        )
                    }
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

    if (editorOpen) {
        RulesEditorSheet(
            initial = userRules.joinToString("\n"),
            onDismiss = { editorOpen = false },
            onSave = { text ->
                editorOpen = false
                vm.saveUserRules(text)
            },
        )
    }

    addFor?.let { whitelist ->
        AddFilterSheet(
            whitelist = whitelist,
            onDismiss = { addFor = null },
            onConfirm = { name, url ->
                addFor = null
                vm.addFilterUrl(name, url, whitelist)
            },
        )
    }
}

/** 一组订阅列表：开关 + 长按式删除入口。 */
@Composable
private fun FilterList(
    items: List<FilterItem>,
    ready: Boolean,
    emptyText: String,
    onToggle: (String, Boolean) -> Unit,
    onRemove: (FilterItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        Card(modifier = modifier.then(AghCardModifier)) {
            Text(
                text = emptyText,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                fontSize = 13.sp,
                color = ZeroTheme.colors.contentMuted,
            )
        }
        return
    }
    ListCard(modifier.then(AghCardModifier)) {
        items.forEach { filter ->
            SwitchPreference(
                title = filter.name.ifBlank { filter.url },
                summary = stringResource(R.string.filter_rules_count, filter.rulesCount) +
                    if (filter.lastUpdated.isBlank()) "" else " · ${filter.lastUpdated.take(10)}",
                checked = filter.enabled,
                onCheckedChange = { onToggle(filter.url, it) },
                enabled = ready,
            )
            ListRow(
                title = stringResource(R.string.filter_remove_url),
                summary = filter.url,
                onClick = { onRemove(filter) },
                enabled = ready,
            )
        }
    }
}

/** 自定义过滤规则编辑器：底部抽屉，打开时重新从 VM 取一次，避免用到上次的旧文本。 */
@Composable
private fun RulesEditorSheet(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(TextFieldValue(initial)) }
    ManagedBottomSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.filter_user_rules_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.filter_user_rules_hint),
                fontSize = 12.sp,
                color = ZeroTheme.colors.contentMuted,
            )
            Spacer(Modifier.height(12.dp))
            TextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 380.dp),
                textStyle = TextStyle(
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = ZeroTheme.colors.content,
                ),
                maxLines = 30,
                minLines = 10,
            )
            Spacer(Modifier.height(16.dp))
            DialogButtons(
                confirmText = stringResource(R.string.save),
                onConfirm = { close { onSave(text.text) } },
                onCancel = { close { onDismiss() } },
            )
        }
    }
}

/** 添加订阅（黑名单或白名单）。 */
@Composable
private fun AddFilterSheet(
    whitelist: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    val valid = url.trim().startsWith("http://") || url.trim().startsWith("https://")
    ManagedBottomSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.filter_add_url_title) +
            if (whitelist) "（白名单）" else "（黑名单）",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.filter_url_hint),
                fontSize = 12.sp,
                color = ZeroTheme.colors.contentMuted,
            )
            Spacer(Modifier.height(12.dp))
            TextField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.filter_url_name),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            TextField(
                value = url,
                onValueChange = { url = it },
                label = stringResource(R.string.filter_url_label),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (url.isNotBlank() && !valid) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.filter_url_invalid),
                    fontSize = 12.sp,
                    color = ZeroTheme.colors.danger,
                )
            }
            Spacer(Modifier.height(18.dp))
            DialogButtons(
                confirmText = stringResource(R.string.save),
                confirmEnabled = valid,
                onConfirm = { close { onConfirm(name, url) } },
                onCancel = { close { onDismiss() } },
            )
        }
    }
}
