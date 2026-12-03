package io.github.yz8023.aghmanager.feature.filter

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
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
import com.zeroui.kit.components.ManagedDialog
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
import top.yukonga.miuix.kmp.basic.Switch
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
    val safeSearch by vm.safeSearch.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val userRules by vm.userRules.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    SnackbarBridge(vm, snackbar)
    val pullState = rememberPullRefreshState()
    val ready = conn == Conn.OK
    var editorOpen by remember { mutableStateOf(false) }
    var addFor: Boolean? by remember { mutableStateOf(null) }
    var editing by remember { mutableStateOf<FilterItem?>(null) }

    LaunchedEffect(Unit) {
        // 每次进入都回读：开关、订阅、安全搜索一律以服务端为准
        vm.loadFilters()
        vm.loadFlags()
        vm.loadStatus()
        vm.loadSafeSearch()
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
                        SwitchPreference(
                            title = stringResource(R.string.filter_safesearch),
                            summary = stringResource(R.string.filter_safesearch_sub),
                            checked = safeSearch.enabled,
                            onCheckedChange = { vm.setSafeSearch(safeSearch.copy(enabled = it)) },
                            enabled = ready,
                        )
                        if (safeSearch.enabled) {
                            Text(
                                text = stringResource(R.string.filter_safesearch_engines),
                                fontSize = 12.sp,
                                color = ZeroTheme.colors.contentMuted,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                            SafeSearchEngineRow("Google", safeSearch.google, ready) {
                                vm.setSafeSearch(safeSearch.copy(google = it))
                            }
                            SafeSearchEngineRow("YouTube", safeSearch.youtube, ready) {
                                vm.setSafeSearch(safeSearch.copy(youtube = it))
                            }
                            SafeSearchEngineRow("Bing", safeSearch.bing, ready) {
                                vm.setSafeSearch(safeSearch.copy(bing = it))
                            }
                            SafeSearchEngineRow("DuckDuckGo", safeSearch.duckduckgo, ready) {
                                vm.setSafeSearch(safeSearch.copy(duckduckgo = it))
                            }
                            SafeSearchEngineRow("Yandex", safeSearch.yandex, ready) {
                                vm.setSafeSearch(safeSearch.copy(yandex = it))
                            }
                            SafeSearchEngineRow("Ecosia", safeSearch.ecosia, ready) {
                                vm.setSafeSearch(safeSearch.copy(ecosia = it))
                            }
                            SafeSearchEngineRow("Pixabay", safeSearch.pixabay, ready) {
                                vm.setSafeSearch(safeSearch.copy(pixabay = it))
                            }
                        }
                    }
                }

                // ---------------- DNS 黑名单 ----------------
                item { SectionTitle(stringResource(R.string.filter_blocklist_section)) }
                item {
                    FilterList(
                        items = blocklists,
                        ready = ready,
                        emptyText = stringResource(R.string.filter_empty_hint),
                        onToggle = { item, on -> vm.setFilterEnabled(item, on) },
                        onRemove = { vm.removeFilterUrl(it.url, false) },
                        onEdit = { editing = it },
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
                        onToggle = { item, on -> vm.setFilterEnabled(item, on) },
                        onRemove = { vm.removeFilterUrl(it.url, true) },
                        onEdit = { editing = it },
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

    editing?.let { item ->
        AddFilterSheet(
            whitelist = item.whitelist,
            initialName = item.name,
            initialUrl = item.url,
            edit = true,
            onDismiss = { editing = null },
            onConfirm = { name, url ->
                editing = null
                vm.editFilterUrl(item.url, name, url, item.whitelist, item.enabled)
            },
        )
    }
}

/** 一组订阅列表：点行开关，长按出编辑 / 删除菜单（删除二次确认）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilterList(
    items: List<FilterItem>,
    ready: Boolean,
    emptyText: String,
    onToggle: (FilterItem, Boolean) -> Unit,
    onRemove: (FilterItem) -> Unit,
    onEdit: (FilterItem) -> Unit,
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

    var menuFor by remember { mutableStateOf<FilterItem?>(null) }
    var confirmDelete by remember { mutableStateOf<FilterItem?>(null) }

    ListCard(modifier.then(AghCardModifier)) {
        items.forEachIndexed { index, filter ->
            // 一行两层：名称后面直接跟规则数 / 更新时间，订阅地址放第二行；
            // 点行 = 开关，长按 = 菜单（编辑 / 删除），不再单独占一行删除按钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { if (ready) onToggle(filter, !filter.enabled) },
                        onLongClick = { if (ready) menuFor = filter },
                        enabled = ready,
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = filter.name.ifBlank { filter.url },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = ZeroTheme.colors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.filter_rules_count, filter.rulesCount) +
                                if (filter.lastUpdated.isBlank()) {
                                    ""
                                } else {
                                    " · ${filter.lastUpdated.take(10)}"
                                },
                            fontSize = 12.sp,
                            color = ZeroTheme.colors.contentMuted,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = filter.url,
                        fontSize = 12.sp,
                        color = ZeroTheme.colors.contentMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = filter.enabled,
                    onCheckedChange = { onToggle(filter, it) },
                    enabled = ready,
                )
            }
            if (index != items.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(1.dp)
                        .background(ZeroTheme.colors.outline.copy(alpha = 0.3f)),
                )
            }
        }
    }

    // 长按菜单：编辑 / 删除
    menuFor?.let { item ->
        ManagedDialog(
            onDismiss = { menuFor = null },
            title = item.name.ifBlank { item.url },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    text = stringResource(R.string.filter_edit_subscription),
                    onClick = { close { menuFor = null; onEdit(item) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    text = stringResource(R.string.filter_delete_subscription),
                    onClick = { close { confirmDelete = item; menuFor = null } },
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = ZeroTheme.colors.danger,
                    contentColor = ZeroTheme.colors.onDanger,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    text = stringResource(R.string.cancel),
                    onClick = { close { menuFor = null } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // 删除二次确认
    confirmDelete?.let { item ->
        ManagedDialog(
            onDismiss = { confirmDelete = null },
            title = stringResource(R.string.filter_delete_subscription),
            summary = stringResource(R.string.filter_remove_url_msg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(
                    text = stringResource(R.string.cancel),
                    onClick = { close { confirmDelete = null } },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = stringResource(R.string.filter_delete_subscription),
                    onClick = { close { onRemove(item); confirmDelete = null } },
                    modifier = Modifier.weight(1f),
                    containerColor = ZeroTheme.colors.danger,
                    contentColor = ZeroTheme.colors.onDanger,
                )
            }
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
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf(emptyList<Int>()) }
    var hitIndex by remember { mutableStateOf(0) }
    var onHit by remember { mutableStateOf(false) }
    val editorFocus = remember { FocusRequester() }

    fun computeHits(src: String, q: String): List<Int> {
        if (q.isEmpty()) return emptyList()
        val res = ArrayList<Int>()
        var i = src.indexOf(q, ignoreCase = true)
        while (i >= 0) {
            res.add(i)
            i = src.indexOf(q, i + 1)
        }
        return res
    }

    // 源码结论：编辑框必须拿到焦点才会把选区滚动进视野（showCursor 依赖 focus，
    // 获得焦点时会把当前选区 bringIntoView）。所以每次定位都先设选区再 requestFocus。
    fun applyHit(h: List<Int>, idx: Int, q: String) {
        if (h.isEmpty() || q.isEmpty()) return
        val real = ((idx % h.size) + h.size) % h.size
        hitIndex = real
        onHit = true
        val st = h[real]
        text = text.copy(selection = TextRange(st, st + q.length))
        editorFocus.requestFocus()
    }

    fun step(dir: Int) {
        val h = computeHits(text.text, query)
        hits = h
        if (h.isEmpty()) return
        applyHit(h, if (onHit) hitIndex + dir else hitIndex, query)
    }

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
            // 搜索行：输入即算命中，↑/↓（或回车）在命中之间切换定位
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = query,
                    onValueChange = { q ->
                        query = q
                        val h = computeHits(text.text, q)
                        hits = h
                        hitIndex = 0
                        onHit = false
                        if (h.isNotEmpty()) {
                            text = text.copy(selection = TextRange(h[0], h[0] + q.length))
                        }
                    },
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.filter_rule_search),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { step(1) }),
                    trailingIcon = if (hits.isEmpty()) {
                        null
                    } else {
                        {
                            Text(
                                text = "${hitIndex + 1}/${hits.size}",
                                fontSize = 12.sp,
                                color = ZeroTheme.colors.contentMuted,
                            )
                        }
                    },
                )
                Spacer(Modifier.width(8.dp))
                TextButton(
                    text = "↑",
                    onClick = { step(-1) },
                    enabled = hits.isNotEmpty(),
                    minWidth = 46.dp,
                )
                TextButton(
                    text = "↓",
                    onClick = { step(1) },
                    enabled = hits.isNotEmpty(),
                    minWidth = 46.dp,
                )
            }
            Spacer(Modifier.height(10.dp))
            TextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 380.dp)
                    .focusRequester(editorFocus),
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
    initialName: String = "",
    initialUrl: String = "",
    edit: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    val valid = url.trim().startsWith("http://") || url.trim().startsWith("https://")
    ManagedBottomSheet(
        onDismiss = onDismiss,
        title = if (edit) {
            stringResource(R.string.filter_edit_subscription)
        } else {
            stringResource(R.string.filter_add_url_title) + if (whitelist) "（白名单）" else "（黑名单）"
        },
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

/** 安全搜索：单个搜索引擎的开关行。 */
@Composable
private fun SafeSearchEngineRow(name: String, checked: Boolean, ready: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            fontSize = 14.sp,
            color = ZeroTheme.colors.content,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = ready,
        )
    }
}
