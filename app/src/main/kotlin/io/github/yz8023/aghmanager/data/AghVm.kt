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
}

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

    private var started = false

    fun startOnce() {
        if (started) return
        started = true
        detect()
    }

    fun toast(msg: String) { _toast.value = msg }
    fun clearMessage() { _message.value = "" }
    fun clearToast() { _toast.value = null }

    /** 探测：root → 模块 → 端口 → 接口。任何一步失败都给出明确原因。 */
    fun detect() {
        viewModelScope.launch {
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
                        return@withContext Conn.NO_PORT to
                            "读不到 AGH 的网页端口（yaml 里的 http.address）"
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
            _conn.value = result.first
            _message.value = result.second
            if (result.first == Conn.OK) loadStats()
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

    /** 未覆盖到的接口留了个口子，直接在 UI 里调用。 */
    fun rawPost(path: String, body: JSONObject = JSONObject(), label: String = "提交") =
        act(label) { AghApi.post(path, body); "$label 完成" }
}
