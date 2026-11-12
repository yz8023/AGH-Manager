package io.github.yz8023.aghmanager.data

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zeroui.kit.theme.DarkMode
import com.zeroui.kit.theme.UiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** 连接阶段。UI 靠它决定显示加载、错误页还是正常内容。 */
enum class Conn { INIT, DETECTING, OK, NO_ROOT, NO_MODULE, NO_PORT, ERR }

/** 轻量持久化，就存几个配置项。 */
object Prefs {
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("agh", Context.MODE_PRIVATE)
    }

    private fun p(): SharedPreferences = sp!!

    var style: UiStyle
        get() = UiStyle.valueOf(p().getString("style", UiStyle.Miuix.name) ?: UiStyle.Miuix.name)
        set(v) = p().edit().putString("style", v.name).apply()

    var darkMode: DarkMode
        get() = DarkMode.valueOf(p().getString("dark", DarkMode.System.name) ?: DarkMode.System.name)
        set(v) = p().edit().putString("dark", v.name).apply()

    var dynamicColor: Boolean
        get() = p().getBoolean("monet", false)
        set(v) = p().edit().putBoolean("monet", v).apply()

    var user: String
        get() = p().getString("user", "root") ?: "root"
        set(v) = p().edit().putString("user", v).apply()

    var pass: String
        get() = p().getString("pass", "root") ?: "root"
        set(v) = p().edit().putString("pass", v).apply()

    /** 端口覆盖：0 表示每次用 root 自动探测 */
    var portOverride: Int
        get() = p().getInt("port", 0)
        set(v) = p().edit().putInt("port", v).apply()

    /** 引导页看没看过 */
    var welcomeDone: Boolean
        get() = p().getBoolean("welcome", false)
        set(v) = p().edit().putBoolean("welcome", v).apply()
}

/** 引导页 / 自检里的一项检查结果。 */
data class CheckItem(
    val id: String,
    val label: String,
    val ok: Boolean,
    val detail: String = "",
)

class AghVm : ViewModel() {

    private val _conn = MutableStateFlow(Conn.INIT)
    val conn: StateFlow<Conn> = _conn.asStateFlow()

    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    private val _status = MutableStateFlow(StatusInfo())
    val status: StateFlow<StatusInfo> = _status.asStateFlow()

    private val _stats = MutableStateFlow(StatsInfo())
    val stats: StateFlow<StatsInfo> = _stats.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    /** DNS 监听端口 与 iptables 劫持端口，对不上就是断网元凶 */
    private val _dnsPort = MutableStateFlow(0)
    val dnsPort: StateFlow<Int> = _dnsPort.asStateFlow()
    private val _hijackPort = MutableStateFlow(0)
    val hijackPort: StateFlow<Int> = _hijackPort.asStateFlow()

    private val _lastLog = MutableStateFlow("")
    val lastLog: StateFlow<String> = _lastLog.asStateFlow()

    /** 安全浏览 / 家长控制 的开关状态，从各自 status 接口读。 */
    private val _safeBrowsing = MutableStateFlow(false)
    val safeBrowsing: StateFlow<Boolean> = _safeBrowsing.asStateFlow()
    private val _parental = MutableStateFlow(false)
    val parental: StateFlow<Boolean> = _parental.asStateFlow()

    /** 查询日志（最新在前）。 */
    private val _queryLog = MutableStateFlow<List<QueryLogEntry>>(emptyList())
    val queryLog: StateFlow<List<QueryLogEntry>> = _queryLog.asStateFlow()

    /** 订阅列表。 */
    private val _filters = MutableStateFlow<List<FilterItem>>(emptyList())
    val filters: StateFlow<List<FilterItem>> = _filters.asStateFlow()

    private var started = false

    private val _checks = MutableStateFlow<List<CheckItem>>(emptyList())
    val checks: StateFlow<List<CheckItem>> = _checks.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    fun startOnce() {
        if (started) return
        started = true
        detect()
    }

    /** 引导页的环境检查：root / 模块 / AGH 进程 / 接口连通，逐项跑一遍。 */
    fun runSetupChecks() {
        viewModelScope.launch {
            _checking.value = true
            val result = withContext(Dispatchers.IO) {
                val list = mutableListOf<CheckItem>()
                val root = Shell.hasRoot()
                list += CheckItem("root", "已获取 root 权限", root,
                    if (root) "" else "首次打开请允许 root 授权，否则读不到 AGH 端口")
                val mod = if (root) Shell.moduleInstalled() else false
                list += CheckItem("module", "AGH 模块已安装", mod,
                    if (mod) "" else "没找到 /data/adb/modules/AdGuardHome")
                val port = if (mod) Shell.detectWebPort() else 0
                list += CheckItem("port", "读到网页端口", port > 0,
                    if (port > 0) "127.0.0.1:$port" else "AdGuardHome.yaml 里没有 http.address")
                val running = if (mod) Shell.aghRunning() else false
                list += CheckItem("running", "AGH 正在运行", running,
                    if (running) "" else "进程没起来，进 App 后点「重启 AGH」")
                var api = false
                var apiDetail = ""
                if (port > 0) {
                    AghApi.port = port
                    AghApi.user = Prefs.user
                    AghApi.pass = Prefs.pass
                    api = try {
                        AghApi.obj("/control/status"); true
                    } catch (e: Exception) {
                        apiDetail = errMessageOf(e); false
                    }
                } else {
                    apiDetail = "端口未知，跳过"
                }
                list += CheckItem("api", "管理接口可连通", api, apiDetail)
                list
            }
            _checks.value = result
            _checking.value = false
        }
    }

    fun toast(msg: String) { _toast.value = msg }
    fun clearMessage() { _message.value = "" }
    fun clearToast() { _toast.value = null }

    /** 探测：root → 模块 → 端口 → 接口。任何一步失败都给出明确原因。 */
    fun detect() {
        viewModelScope.launch {
            _busy.value = true
            _conn.value = Conn.DETECTING
            _message.value = "正在检测环境…"
            val result: Pair<Conn, String> = withContext(Dispatchers.IO) {
                try {
                    if (!Shell.hasRoot()) return@withContext Conn.NO_ROOT to "没有拿到 root 权限"
                    if (!Shell.moduleInstalled()) {
                        return@withContext Conn.NO_MODULE to
                            "找不到 /data/adb/modules/AdGuardHome，模块可能没装或没启用"
                    }
                    val port = Prefs.portOverride.takeIf { it > 0 } ?: Shell.detectWebPort()
                    if (port <= 0) {
                        // 把 yaml 的 http: 段原样带出来，一眼就能看出是文件不存在、
                        // 缩进变了、还是 address 行的写法跟预期不一样。
                        return@withContext Conn.NO_PORT to
                            "读不到 AGH 的网页端口（yaml 里 http: 段的 address）\n\n" +
                            Shell.yamlHttpSection()
                    }
                    AghApi.port = port
                    AghApi.user = Prefs.user
                    AghApi.pass = Prefs.pass
                    _dnsPort.value = Shell.detectDnsPort()
                    _hijackPort.value = Shell.detectHijackPort()
                    _status.value = StatusInfo.parse(AghApi.obj("/control/status"))
                    Conn.OK to "已连接 127.0.0.1:$port"
                } catch (e: Exception) {
                    Conn.ERR to (e.message ?: "未知错误")
                }
            }
            _busy.value = false
            _conn.value = result.first
            _message.value = result.second
            if (result.first == Conn.OK) {
                loadStats()
                loadFlags()
                loadFilters()
                loadQueryLog()
            }
        }
    }

    fun loadStats() {
        viewModelScope.launch {
            val s = withContext(Dispatchers.IO) {
                try {
                    StatsInfo.parse(AghApi.obj("/control/stats"))
                } catch (_: Exception) {
                    null
                }
            }
            s?.let { _stats.value = it }
        }
    }

    /** 会改配置的请求统一走这里：后台执行 + 出错弹提示。 */
    fun act(name: String, reloadAfter: Boolean = false, block: suspend () -> String) {
        viewModelScope.launch {
            _busy.value = true
            _message.value = "正在执行：$name"
            val result = withContext(Dispatchers.IO) {
                try {
                    block()
                } catch (e: Exception) {
                    when (e) {
                        is ApiException -> if (e.code == 404) {
                            "这个版本的 AGH 没有该功能（HTTP 404）"
                        } else {
                            "HTTP ${e.code}"
                        }
                        else -> "失败：${e.message?.take(200)}"
                    }
                }
            }
            _busy.value = false
            _message.value = result
            _toast.value = result
            if (reloadAfter) {
                delay(2_500)
                detect()
            }
        }
    }

    fun restartAgh() = act("重启 AGH", reloadAfter = true) { Shell.restartAgh() }
    fun restartBox() = act("重启代理") { Shell.restartBox() }
    fun refreshFilters() = act("更新过滤规则") { Shell.refreshFilters() }
    fun clearCache() = act("清空 DNS 缓存") {
        AghApi.post("/control/cache_clear"); "已清空 DNS 缓存"
    }
    fun resetStats() = act("重置统计") {
        AghApi.post("/control/stats_reset"); "已重置统计"
    }

    /** 断网急救：撤掉 53 端口劫持，让网络先恢复。 */
    fun restoreNetwork() = act("紧急恢复网络") { Shell.restoreNetwork() }

    /** 恢复劫持规则（紧急恢复之后想重新开过滤时用）。 */
    fun reapplyIptables() = act("重新应用 iptables") { Shell.reapplyIptables() }

    fun loadLog() = act("读取日志") {
        val text = Shell.tailLog()
        _lastLog.value = text
        text
    }

    fun diagnose() = act("自检") {
        val text = Shell.diagnose()
        _lastLog.value = text
        text
    }

    /** 防护总开关 */
    fun setProtection(on: Boolean) = act(if (on) "开启防护" else "关闭防护", reloadAfter = true) {
        AghApi.post("/control/protection", JSONObject().put("enabled", on))
        if (on) "防护已开启" else "防护已关闭"
    }

    /** 开关型接口（安全浏览 / 家长控制） */
    fun toggleFlag(path: String, on: Boolean, label: String) =
        act(if (on) "开启$label" else "关闭$label") {
            AghApi.post(path)
            if (on) "$label 已开启" else "$label 已关闭"
        }

    /** 读安全浏览 / 家长控制的开关状态。 */
    fun loadFlags() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                _safeBrowsing.value = runCatching {
                    AghApi.obj("/control/safebrowsing/status").b("enabled")
                }.getOrDefault(false)
                _parental.value = runCatching {
                    AghApi.obj("/control/parental/status").b("enabled")
                }.getOrDefault(false)
            }
        }
    }

    fun setSafeBrowsing(on: Boolean) = act(if (on) "开启安全浏览" else "关闭安全浏览") {
        AghApi.post(if (on) "/control/safebrowsing/enable" else "/control/safebrowsing/disable")
        if (on) "安全浏览已开启" else "安全浏览已关闭"
    }

    fun setParental(on: Boolean) = act(if (on) "开启家长控制" else "关闭家长控制") {
        AghApi.post(if (on) "/control/parental/enable" else "/control/parental/disable")
        if (on) "家长控制已开启" else "家长控制已关闭"
    }

    /** 拉订阅列表。 */
    fun loadFilters() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                runCatching {
                    val array = AghApi.obj("/control/filtering/status").optJSONArray("filters")
                        ?: return@runCatching emptyList<FilterItem>()
                    (0 until array.length()).mapNotNull { i ->
                        array.optJSONObject(i)?.let { FilterItem.parse(it) }
                    }
                }.getOrDefault(emptyList())
            }
            _filters.value = list
        }
    }

    /** 启用 / 停用一条订阅。 */
    fun setFilterEnabled(url: String, on: Boolean) = act(if (on) "启用订阅" else "停用订阅") {
        AghApi.post(
            "/control/filtering/set_url",
            JSONObject().put("url", url).put("enabled", on),
        )
        loadFilters()
        if (on) "订阅已启用" else "订阅已停用"
    }

    /** 拉查询日志，limit 是条数。 */
    fun loadQueryLog(limit: Int = 60) {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                runCatching {
                    val data = AghApi.obj("/control/querylog?limit=$limit").optJSONArray("data")
                        ?: return@runCatching emptyList<QueryLogEntry>()
                    (0 until data.length()).mapNotNull { i ->
                        data.optJSONObject(i)?.let { QueryLogEntry.parse(it) }
                    }
                }.getOrDefault(emptyList())
            }
            _queryLog.value = list
        }
    }

    /** 未覆盖到的接口留了个口子，直接在 UI 里调用。 */
    fun rawPost(path: String, body: JSONObject = JSONObject(), label: String = "提交") =
        act(label) { AghApi.post(path, body); "$label 完成" }
}
