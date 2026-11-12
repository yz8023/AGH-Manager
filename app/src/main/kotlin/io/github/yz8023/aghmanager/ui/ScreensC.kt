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
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.TextField
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.data.AghApi
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.ApiException
import io.github.yz8023.aghmanager.data.ClientItem
import io.github.yz8023.aghmanager.data.RewriteItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 不同版本的 AGH 对「删除/更新客户端」的参数位置不一样（有的走 body，有的走 ?name=）。
 * 先试 body，400 就退回 query，省得用户看到报错一脸懵。
 */
private fun postWithFallback(path: String, body: JSONObject, name: String?): String = try {
    AghApi.post(path, body)
} catch (e: ApiException) {
    if (e.code == 400 && name != null) {
        AghApi.post("$path?name=${URLEncoder.encode(name, "UTF-8")}", body)
    } else {
        throw e
    }
}

// =====================================================================
// DNS 重写
// =====================================================================

@Composable
fun RewriteScreen(vm: AghVm) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<RewriteItem>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var newDomain by remember { mutableStateOf("") }
    var newAnswer by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<RewriteItem?>(null) }
    var editDomain by remember { mutableStateOf("") }
    var editAnswer by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            loading = true
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val arr = JSONArray(AghApi.get("/control/rewrite/list"))
                    (0 until arr.length()).mapNotNull { i ->
                        arr.optJSONObject(i)?.let(RewriteItem::parse)
                    }
                }
            }
            loading = false
            r.onSuccess { items = it; error = null }.onFailure { error = errText(it) }
        }
    }
    LaunchedEffect(Unit) { load() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            AccentBanner(
                text = "把某个域名强制解析到指定 IP。比如把 example.com 指到 192.168.1.10，" +
                    "不用改 hosts 文件，对所有设备都生效。",
            )
        }
        when {
            loading -> item { LoadingBox("读取重写列表…") }
            error != null -> item { ErrorCard(error!!) { load() } }
            else -> {
                item {
                    SectionTitle(text = "现有规则（${items.size}）")
                    Card {
                        if (items.isEmpty()) {
                            Text(
                                text = "还没有重写规则",
                                fontSize = 12.sp,
                                color = ZeroTheme.colors.contentMuted,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        items.forEachIndexed { idx, it ->
                            if (idx > 0) HorizontalDivider()
                            if (editing == it) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    TextField(
                                        value = editDomain,
                                        onValueChange = { editDomain = it },
                                        label = "域名",
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    TextField(
                                        value = editAnswer,
                                        onValueChange = { editAnswer = it },
                                        label = "解析到",
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        TextButton(
                                            text = "保存",
                                            onClick = {
                                                val target = it
                                                vm.act("修改重写") {
                                                    AghApi.post(
                                                        "/control/rewrite/update",
                                                        JSONObject()
                                                            .put(
                                                                "target",
                                                                JSONObject()
                                                                    .put("domain", target.domain)
                                                                    .put("answer", target.answer),
                                                            )
                                                            .put(
                                                                "update",
                                                                JSONObject()
                                                                    .put("domain", editDomain.trim())
                                                                    .put("answer", editAnswer.trim()),
                                                            ),
                                                    )
                                                    "已修改"
                                                }
                                                editing = null
                                                load()
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            text = "取消",
                                            onClick = { editing = null },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = it.domain,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = it.answer,
                                            fontSize = 13.sp,
                                            color = ZeroTheme.colors.accent,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        TextButton(
                                            text = "编辑",
                                            onClick = {
                                                editing = it
                                                editDomain = it.domain
                                                editAnswer = it.answer
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            text = "删除",
                                            onClick = {
                                                vm.act("删除重写") {
                                                    AghApi.post(
                                                        "/control/rewrite/delete",
                                                        JSONObject()
                                                            .put("domain", it.domain)
                                                            .put("answer", it.answer),
                                                    )
                                                    "已删除"
                                                }
                                                load()
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SectionTitle(text = "添加重写")
                    Card {
                        TextField(
                            value = newDomain,
                            onValueChange = { newDomain = it },
                            label = "域名（如 example.com）",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextField(
                            value = newAnswer,
                            onValueChange = { newAnswer = it },
                            label = "解析到（如 192.168.1.10）",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        TextButton(
                            text = "添加",
                            onClick = {
                                vm.act("添加重写") {
                                    AghApi.post(
                                        "/control/rewrite/add",
                                        JSONObject()
                                            .put("domain", newDomain.trim())
                                            .put("answer", newAnswer.trim()),
                                    )
                                    "已添加"
                                }
                                newDomain = ""; newAnswer = ""
                                load()
                            },
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

// =====================================================================
// 客户端
// =====================================================================

@Composable
fun ClientsScreen(vm: AghVm) {
    val scope = rememberCoroutineScope()
    var clients by remember { mutableStateOf<List<ClientItem>>(emptyList()) }
    var autoClients by remember { mutableStateOf<List<ClientItem>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var newName by remember { mutableStateOf("") }
    var newId by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            loading = true
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val o = AghApi.obj("/control/clients")
                    val list = o.optJSONArray("clients")?.let { arr ->
                        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(ClientItem::parse) }
                    } ?: emptyList()
                    val auto = o.optJSONArray("auto_clients")?.let { arr ->
                        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(ClientItem::parse) }
                    } ?: emptyList()
                    list to auto
                }
            }
            loading = false
            r.onSuccess {
                clients = it.first
                autoClients = it.second
                error = null
            }.onFailure { error = errText(it) }
        }
    }
    LaunchedEffect(Unit) { load() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            loading -> item { LoadingBox("读取客户端…") }
            error != null -> item { ErrorCard(error!!) { load() } }
            else -> {
                item {
                    SectionTitle(text = "手动添加的设备（${clients.size}）")
                    Card {
                        if (clients.isEmpty()) {
                            Text(
                                text = "还没有手动添加的设备",
                                fontSize = 12.sp,
                                color = ZeroTheme.colors.contentMuted,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        clients.forEachIndexed { idx, c ->
                            if (idx > 0) HorizontalDivider()
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = c.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Switch(
                                        checked = if (c.useGlobalSettings) true else c.filteringEnabled,
                                        onCheckedChange = { on ->
                                            vm.act("修改客户端设置") {
                                                AghApi.post(
                                                    "/control/clients/update",
                                                    JSONObject()
                                                        .put("name", c.name)
                                                        .put(
                                                            "data",
                                                            JSONObject()
                                                                .put("name", c.name)
                                                                .put("ids", JSONArray().apply { c.ids.forEach { put(it) } })
                                                                .put("use_global_settings", false)
                                                                .put("filtering_enabled", on)
                                                                .put("parental_enabled", c.parentalEnabled)
                                                                .put("safebrowsing_enabled", c.safeBrowsingEnabled)
                                                                .put("ignore_querylog", c.ignoreQueryLog),
                                                        ),
                                                )
                                                "已更新 ${c.name}"
                                            }
                                            load()
                                        },
                                    )
                                }
                                Text(
                                    text = buildList {
                                        addAll(c.ids)
                                        add(if (c.useGlobalSettings) "跟随全局设置" else "单独设置")
                                    }.joinToString("  ·  "),
                                    fontSize = 11.sp,
                                    color = ZeroTheme.colors.contentMuted,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                                TextButton(
                                    text = "删除",
                                    onClick = {
                                        vm.act("删除客户端") {
                                            postWithFallback(
                                                "/control/clients/delete",
                                                JSONObject().put("name", c.name),
                                                c.name,
                                            )
                                            "已删除 ${c.name}"
                                        }
                                        load()
                                    },
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }

                if (autoClients.isNotEmpty()) {
                    item {
                        SectionTitle(text = "自动识别的设备（${autoClients.size}）")
                        Card {
                            autoClients.take(30).forEachIndexed { idx, c ->
                                if (idx > 0) HorizontalDivider()
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    Text(text = c.name.ifBlank { c.ids.firstOrNull().orEmpty() }, fontSize = 13.sp)
                                    Text(
                                        text = c.ids.joinToString("  ·  "),
                                        fontSize = 11.sp,
                                        color = ZeroTheme.colors.contentMuted,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                            if (autoClients.size > 30) {
                                Text(
                                    text = "…还有 ${autoClients.size - 30} 个",
                                    fontSize = 11.sp,
                                    color = ZeroTheme.colors.contentMuted,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }

                item {
                    SectionTitle(text = "添加设备")
                    Card {
                        TextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = "名称（比如「我的笔记本」）",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextField(
                            value = newId,
                            onValueChange = { newId = it },
                            label = "标识（IP、MAC 或 客户端ID，多个用逗号隔开）",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        TextButton(
                            text = "添加",
                            onClick = {
                                val ids = newId.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                vm.act("添加客户端") {
                                    AghApi.post(
                                        "/control/clients/add",
                                        JSONObject()
                                            .put("name", newName.trim())
                                            .put(
                                                "data",
                                                JSONObject()
                                                    .put("name", newName.trim())
                                                    .put("ids", JSONArray().apply { ids.forEach { put(it) } })
                                                    .put("use_global_settings", true),
                                            ),
                                    )
                                    "已添加 ${newName.trim()}"
                                }
                                newName = ""; newId = ""
                                load()
                            },
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
