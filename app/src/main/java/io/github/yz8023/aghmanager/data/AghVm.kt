package io.github.yz8023.aghmanager.data

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zeroui.kit.theme.DarkMode
import com.zeroui.kit.theme.UiStyle
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * App 打开后进哪个界面。
 *
 *  [Native] 现在的原生界面（Compose 控件直连 AGH 接口）
 *  [Web]    AGH 自带的网页端，用 WebView 原样加载，不加任何样式
 */
enum class StartPage { Native, Web }

/** 连接阶段。UI 靠它决定显示加载、错误页还是正常内容。 */
enum class Conn {
    /** 还没开始（首帧） */
    INIT,

    /** 正在探测，不算失败 —— 别在这时候弹「连接失败」 */
    DETECTING,

    /** 已连上 */
    OK,

    /** 没拿到 root */
    NO_ROOT,

    /** 模块没装 */
    NO_MODULE,

    /** 读不到网页端口 */
    NO_PORT,

    /** 其它错误 */
    ERR;

    /** 只有这几种才是「真的连不上」，UI 才该弹错误卡。 */
    val failed: Boolean get() = this != INIT && this != DETECTING && this != OK
}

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

    // 下面三个是「上次连上时记住的值」。AGH 每次开机都会换随机端口，
    // 但绝大多数情况下跟上一次是同一个 —— 启动时先用它直接发一个 HTTP，
    // 命中就完全不用拉起 root shell（省掉 0.5~2.5 秒）。
    var lastPort: Int
        get() = p().getInt("last_port", 0)
        set(v) = p().edit().putInt("last_port", v).apply()

    var lastDnsPort: Int
        get() = p().getInt("last_dns_port", 0)
        set(v) = p().edit().putInt("last_dns_port", v).apply()

    var lastHijackPort: Int
        get() = p().getInt("last_hijack_port", 0)
        set(v) = p().edit().putInt("last_hijack_port", v).apply()

    /** 启动后打开哪个页面 */
    var startPage: StartPage
        get() = StartPage.valueOf(p().getString("start_page", StartPage.Native.name) ?: StartPage.Native.name)
        set(v) = p().edit().putString("start_page", v.name).apply()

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

    /** 正在执行的操作数。`busy` 由它驱动，避免并发时互相把标志清掉。 */
    private val _acting = java.util.concurrent.atomic.AtomicInteger(0)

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
    private val _safeSearch = MutableStateFlow(SafeSearchConfig())
    val safeSearch: StateFlow<SafeSearchConfig> = _safeSearch.asStateFlow()

    /** 查询日志（最新在前）。 */
    private val _queryLog = MutableStateFlow<List<QueryLogEntry>>(emptyList())
    val queryLog: StateFlow<List<QueryLogEntry>> = _queryLog.asStateFlow()

    /** 订阅列表。 */
    private val _filters = MutableStateFlow<List<FilterItem>>(emptyList())
    val filters: StateFlow<List<FilterItem>> = _filters.asStateFlow()

    /** 用户自定义过滤规则（一行一条）。和订阅列表同一个接口取回来。 */
    private val _userRules = MutableStateFlow<List<String>>(emptyList())
    val userRules: StateFlow<List<String>> = _userRules.asStateFlow()

    /** 网页版要加载的根地址，连上之后才有值。 */
    private val _webUrl = MutableStateFlow("")
    val webUrl: StateFlow<String> = _webUrl.asStateFlow()

    /** AGH 进程在不在跑（root 探测才有，快路径下是 false 直到后台补探测）。 */
    private val _aghRunning = MutableStateFlow(false)
    val aghRunning: StateFlow<Boolean> = _aghRunning.asStateFlow()

    // ---- 下面这些是 AGH 网页端侧边栏里那些页面的数据，按需在各自的二级页里加载 ----

    /** GET /control/dns_info —— DNS 设置页 */
    private val _dnsInfo = MutableStateFlow(DnsInfo())
    val dnsInfo: StateFlow<DnsInfo> = _dnsInfo.asStateFlow()

    /** GET /control/clients —— 客户端页 */
    private val _clients = MutableStateFlow<List<ClientItem>>(emptyList())
    val clients: StateFlow<List<ClientItem>> = _clients.asStateFlow()

    /** GET /control/rewrite/list —— DNS 重写页 */
    private val _rewrites = MutableStateFlow<List<RewriteItem>>(emptyList())
    val rewrites: StateFlow<List<RewriteItem>> = _rewrites.asStateFlow()

    /** GET /control/access/list —— 访问控制页 */
    private val _access = MutableStateFlow(AccessInfo())
    val access: StateFlow<AccessInfo> = _access.asStateFlow()

    /** GET /control/querylog/config —— 查询日志开关 */
    private val _logConfig = MutableStateFlow(LogConfig())
    val logConfig: StateFlow<LogConfig> = _logConfig.asStateFlow()

    /** GET /control/tls/status —— 加密设置页（只读） */
    private val _tlsSummary = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val tlsSummary: StateFlow<List<Pair<String, String>>> = _tlsSummary.asStateFlow()

    private var started = false

    private val _checks = MutableStateFlow<List<CheckItem>>(emptyList())
    val checks: StateFlow<List<CheckItem>> = _checks.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    fun startOnce() {
        if (started) return
        started = true
        // 秒开：上次连上的端口还在凭据里，就先按「已连接」直接进主界面，
        // 后台立刻用 detect(quiet) 校验；连不上才回落到正常的连接流程。
        // 用户感知从「每次先转几秒」变成「打开即用」。
        val port = Prefs.portOverride.takeIf { it > 0 } ?: Prefs.lastPort.takeIf { it > 0 }
        if (port != null) {
            AghApi.port = port
            AghApi.user = Prefs.user
            AghApi.pass = Prefs.pass
            _webUrl.value = "http://127.0.0.1:$port/"
            _dnsPort.value = Prefs.lastDnsPort
            _hijackPort.value = Prefs.lastHijackPort
            _conn.value = Conn.OK
            _message.value = "已连接 127.0.0.1:$port"
            detect(quiet = true)
        } else {
            detect()
        }
    }

    /**
     * 引导页的环境检查：root / 模块 / AGH 进程 / 接口连通，逐项跑一遍。
     *
     * 前四项全部来自同一次 [Shell.probeAll]（一个 su），只有最后「接口通不通」是真的发 HTTP。
     */
    fun runSetupChecks() {
        viewModelScope.launch {
            _checking.value = true
            val result = withContext(Dispatchers.IO) {
                val list = mutableListOf<CheckItem>()
                val probe = Shell.probeAll()
                list += CheckItem(
                    "root", "已获取 root 权限", probe.root,
                    if (probe.root) "" else "首次打开请允许 root 授权，否则读不到 AGH 端口",
                )
                list += CheckItem(
                    "module", "AGH 模块已安装", probe.module,
                    if (probe.module) "" else "没找到 /data/adb/modules/AdGuardHome",
                )
                list += CheckItem(
                    "port", "读到网页端口", probe.webPort > 0,
                    if (probe.webPort > 0) {
                        "127.0.0.1:${probe.webPort}"
                    } else {
                        "AdGuardHome.yaml 里没有 http.address"
                    },
                )
                list += CheckItem(
                    "running", "AGH 正在运行", probe.running,
                    if (probe.running) "" else "进程没起来，进 App 后点「重启 AGH」",
                )
                var api = false
                var apiDetail = ""
                if (probe.webPort > 0) {
                    AghApi.port = probe.webPort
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

    /**
     * 探测并连接。
     *
     * 分两步，绝大多数情况下只走第一步：
     *
     *  **快路径** —— 拿上次记住的端口直接发一个 `/control/status`。
     *  AGH 每次开机随机换端口，但多数时候跟上一次一样；命中就完全不用拉起 root shell，
     *  整个启动从「两三秒」变成「一次本机 HTTP 的耗时」（通常几十毫秒）。
     *
     *  **慢路径** —— 快路径没命中（AGH 重启过 / 首次安装 / 端口真变了）才用 root 探测，
     *  而且只用 **一个** su 把 root / 模块 / 三个端口 / 进程状态全取回来。
     */
    /** 单飞守卫：detect() 可能被启动、网页版入口、下拉刷新、重试同时触发，
     *  并发跑会互相覆盖端口和 webUrl，表现为「时好时坏、进不去」。 */
    private val _detecting = java.util.concurrent.atomic.AtomicBoolean(false)

    fun detect(quiet: Boolean = false) {
        if (!_detecting.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                // 乐观模式（quiet）且当前已连接：保持 OK，不把首屏打回骨架；
                // 只有快路径也连不上时才回落到 DETECTING 走完整探测。
                val quietOk = quiet && _conn.value == Conn.OK
                if (!quietOk) {
                    _busy.value = true
                    _conn.value = Conn.DETECTING
                    _message.value = "正在连接…"
                }

                // 候选端口：手动覆盖优先，其次上次记住的。两个都试，别只试一个。
                val candidates = listOfNotNull(
                    Prefs.portOverride.takeIf { it > 0 },
                    Prefs.lastPort.takeIf { it > 0 },
                ).distinct()

                // root 探测与快路径并行开跑：快路径没中时 su 已经在半路上了，
                // 命中时这趟结果直接复用（后台刷端口真值），全程不多花一次 su。
                val probeDeferred = async(Dispatchers.IO) {
                    runCatching { Shell.probeAll() }.getOrNull()
                }

                var sawAuthFail = false
                var authFailPort = 0
                for (cached in candidates) {
                    val hit = withContext(Dispatchers.IO) { fastTry(cached) }
                    when {
                        hit.status != null -> {
                            AghApi.port = cached
                            if (Prefs.portOverride <= 0) Prefs.lastPort = cached
                            _status.value = hit.status
                            _dnsPort.value = Prefs.lastDnsPort
                            _hijackPort.value = Prefs.lastHijackPort
                            _busy.value = false
                            _conn.value = Conn.OK
                            _webUrl.value = "http://127.0.0.1:$cached/"
                            _message.value = "已连接 127.0.0.1:$cached"
                            loadAll()
                            // 首屏已经出来了，把 root 探测结果在后台应用掉，
                            // DNS 端口 / 劫持端口 / 进程状态刷成真值。
                            viewModelScope.launch { applyProbe(probeDeferred.await()) }
                            return@launch
                        }
                        hit.authFailed -> {
                            // 这个端口上有服务应答但凭据不对；先记住，
                            // 还有候选端口就继续试，全试完再报凭据错误。
                            sawAuthFail = true
                            authFailPort = cached
                        }
                    }
                }

                if (sawAuthFail && candidates.size == 1) {
                    // 只有一个候选且 401/403：AGH 在，密码错 —— 别让他反复重试。
                    _busy.value = false
                    _conn.value = Conn.ERR
                    _message.value =
                        "AGH 在 127.0.0.1:$authFailPort 上，但账号密码不对（HTTP 401/403）。\n" +
                            "请到「管理 → 接口凭据」改成 AGH 网页端的账号密码，再点重试。"
                    return@launch
                }

                // 快路径没中（端口变了 / AGH 重启过）：这时才把 UI 打回「连接中」。
                if (quietOk) {
                    _busy.value = true
                    _conn.value = Conn.DETECTING
                    _message.value = "正在连接…"
                }
                val result: Pair<Conn, String> = withContext(Dispatchers.IO) { slowDetect(probeDeferred) }
                _busy.value = false
                _conn.value = result.first
                _message.value = result.second
                if (result.first == Conn.OK) loadAll()
            } finally {
                _detecting.set(false)
            }
        }
    }

    private data class FastHit(val status: StatusInfo?, val authFailed: Boolean = false)

    /** 快路径：拿候选端口直接打一枪 /control/status。 */
    private fun fastTry(port: Int): FastHit {
        AghApi.user = Prefs.user
        AghApi.pass = Prefs.pass
        val (code, body) = AghApi.probeStatus(port, 1_200)
        if (code == 401 || code == 403) return FastHit(null, authFailed = true)
        if (body == null) return FastHit(null)
        return try {
            val o = JSONObject(body)
            // /control/status 一定有 version / dns_addresses，拿它当「确实是 AGH」的凭据，
            // 免得命中了别的应用导致后面全是空数据。
            val addrs = o.optJSONArray("dns_addresses")
            val hasAddr = (addrs?.length() ?: 0) > 0 || o.s("dns_address").isNotBlank()
            if (o.s("version").isBlank() && !hasAddr) FastHit(null)
            else FastHit(StatusInfo.parse(o))
        } catch (_: Exception) {
            FastHit(null)
        }
    }

    /** 慢路径：一次 su 拿全信息，再发一个 HTTP 确认接口通。 */
    private suspend fun slowDetect(probeDeferred: Deferred<Shell.EnvProbe?>): Pair<Conn, String> = try {
        val probe = probeDeferred.await() ?: Shell.probeAll()
        if (!probe.root) {
            return Conn.NO_ROOT to
                "没有拿到 root 权限。\n首次打开请在 root 授权弹窗里点「允许」，然后点重试。\n" +
                "如果一直没弹窗，说明当前 root 方案（Magisk/KernelSU）没有给本 App 授权。"
        }
        if (!probe.module) {
            return Conn.NO_MODULE to "找不到 /data/adb/modules/AdGuardHome，模块可能没装或没启用"
        }
        _dnsPort.value = probe.dnsPort
        _hijackPort.value = probe.hijackPort
        _aghRunning.value = probe.running
        if (probe.dnsPort > 0) Prefs.lastDnsPort = probe.dnsPort
        if (probe.hijackPort > 0) Prefs.lastHijackPort = probe.hijackPort

        // 候选顺序：手动覆盖 -> yaml 读到的端口。覆盖端口连不上时回退到 yaml 端口，
        // 旧代码只用覆盖端口，填错一次就永久进不去。
        val candidates = listOfNotNull(
            Prefs.portOverride.takeIf { it > 0 },
            probe.webPort.takeIf { it > 0 },
        ).distinct()
        if (candidates.isEmpty()) {
            // 把 yaml 的 http: 段原样带出来，一眼就能看出是文件不存在、
            // 缩进变了、还是 address 行的写法跟预期不一样。
            return Conn.NO_PORT to
                "读不到 AGH 的网页端口（yaml 里 http: 段的 address）\n\n" +
                Shell.yamlHttpSection()
        }
        var lastErr: Exception? = null
        for (port in candidates) {
            AghApi.port = port
            AghApi.user = Prefs.user
            AghApi.pass = Prefs.pass
            try {
                _status.value = StatusInfo.parse(AghApi.obj("/control/status"))
                Prefs.lastPort = port
                _webUrl.value = "http://127.0.0.1:$port/"
                return Conn.OK to "已连接 127.0.0.1:$port"
            } catch (e: Exception) {
                lastErr = e
                if (e is ApiException && (e.code == 401 || e.code == 403)) {
                    return Conn.ERR to
                        "AGH 在 127.0.0.1:$port 上，但账号密码不对（HTTP ${e.code}）。\n" +
                            "请到「管理 → 接口凭据」改成 AGH 网页端的账号密码，再点重试。"
                }
                // 连接拒绝多半是 AGH 进程没起来，换下一个候选端口再试
            }
        }
        if (!probe.running) {
            Conn.ERR to
                "读到了端口，但 AGH 进程没在跑（端口 ${candidates.first()} 上没人监听）。\n" +
                    "请点「重启 AGH」，等它起来后再重试。\n" +
                    "如果现在上不了网，先点「紧急恢复网络」把 53 端口劫持撤掉。"
        } else {
            Conn.ERR to ("连不上 AGH 接口：${lastErr?.message?.take(160) ?: "未知错误"}\n" +
                "端口 ${candidates.first()}，请确认 AGH 已启动后重试。")
        }
    } catch (e: Exception) {
        Conn.ERR to (e.message ?: "未知错误")
    }

    /**
     * 快路径命中之后的补充探测：只为了把 DNS 端口 / 劫持端口 / 进程状态刷成真值。
     *
     * 这一趟在后台跑，不阻塞首屏。发现端口换了就静默切过去 ——
     * 反正接口是通的，没必要打断用户去弹一次「重新连接」。
     */
    private suspend fun applyProbe(probe: Shell.EnvProbe?) {
        if (probe == null) return
        _aghRunning.value = probe.running
        _dnsPort.value = probe.dnsPort
        _hijackPort.value = probe.hijackPort
        if (probe.dnsPort > 0) Prefs.lastDnsPort = probe.dnsPort
        if (probe.hijackPort > 0) Prefs.lastHijackPort = probe.hijackPort
        if (probe.webPort > 0 && probe.webPort != AghApi.port) {
            AghApi.port = probe.webPort
            Prefs.lastPort = probe.webPort
            _webUrl.value = "http://127.0.0.1:${probe.webPort}/"
            withContext(Dispatchers.IO) {
                runCatching { _status.value = StatusInfo.parse(AghApi.obj("/control/status")) }
            }
        }
    }

    /**
     * 连上之后的数据加载。
     *
     * 四个请求并发发，总耗时约等于最慢的那一个。之前是串行，
     * stats → safebrowsing → parental → filtering → querylog 五个来回全堵在启动路径上。
     */
    fun loadAll() {
        viewModelScope.launch {
            coroutineScope {
                val a = async(Dispatchers.IO) { reloadStats() }
                val b = async(Dispatchers.IO) { reloadFlags() }
                val c = async(Dispatchers.IO) { reloadFilters() }
                val d = async(Dispatchers.IO) { reloadQueryLog(60) }
                a.await(); b.await(); c.await(); d.await()
            }
        }
    }

    fun loadStats() {
        viewModelScope.launch { withContext(Dispatchers.IO) { reloadStats() } }
    }

    private suspend fun reloadStats() {
        runCatching { StatsInfo.parse(AghApi.obj("/control/stats")) }
            .getOrNull()?.let { _stats.value = it }
    }

    /**
     * 会改配置的请求统一走这里：后台执行 + 出错弹提示。
     *
     * 三个改动都是为了不再「点一下就卡死」：
     *
     *  1. **并发计数**：`busy` 用计数器驱动而不是布尔。之前两个操作叠在一起时，
     *     先结束的那个把 `busy` 置回 false、后一个还在跑，或者反过来有路径忘了复位，
     *     转圈就停不下来、按钮一直灰着 —— 用户看到的就是「卡死，没法操作」。
     *  2. **硬超时**：[timeoutMs] 到了就返回一条超时提示。AGH 有些接口
     *     （更新规则、加订阅）会同步下载，没有超时的话一个卡住的请求能把
     *     整个 App 拖成无响应。
     *  3. **finally 复位**：不管成功、失败还是被取消，计数一定减回去。
     */
    fun act(
        name: String,
        reloadAfter: Boolean = false,
        timeoutMs: Long = 15_000,
        block: suspend () -> String,
    ) {
        viewModelScope.launch {
            _acting.incrementAndGet()
            _busy.value = true
            _message.value = "正在执行：$name"
            val result = try {
                withContext(Dispatchers.IO) {
                    try {
                        withTimeout(timeoutMs) { block() }
                    } catch (e: TimeoutCancellationException) {
                        "等 AGH 响应超时（${timeoutMs / 1000} 秒）。它多半还在后台忙，\n" +
                            "稍等几秒下拉刷新看看，别急着重复点。"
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
            } finally {
                if (_acting.decrementAndGet() == 0) _busy.value = false
            }
            _message.value = result
            _toast.value = result
            if (reloadAfter) {
                delay(2_500)
                detect()
            }
        }
    }

    /**
     * 给「AGH 会长时间阻塞」的接口用的发射后不管版。
     *
     * `/control/filtering/refresh` 要同步下载并重建所有订阅的规则，
     * 几十秒才返回是常态。之前老老实实等它返回，于是点一下「更新过滤规则」
     * 整个页面就废了二十秒 —— 用户报的「一点就卡死」就是这个。
     * 现在只给 [budgetMs] 让它起步，超了就直接告诉用户「已经在后台跑了」，
     * 剩下的等待丢给后面的协程，UI 立刻恢复可操作。
     */
    fun actDetached(name: String, budgetMs: Long = 3_000, block: suspend () -> String) {
        viewModelScope.launch {
            _acting.incrementAndGet()
            _busy.value = true
            _message.value = "正在执行：$name"
            val started = System.currentTimeMillis()
            try {
                val quick = withContext(Dispatchers.IO) {
                    try {
                        withTimeoutOrNull(budgetMs) { block() }
                    } catch (e: Exception) {
                        errMessageOf(e)
                    }
                }
                val msg = quick ?: "$name 已在后台运行，AGH 那边要处理一会儿。\n" +
                    "不用一直盯着，过几秒下拉刷新看结果就行。"
                _message.value = msg
                _toast.value = msg
            } finally {
                if (_acting.decrementAndGet() == 0) _busy.value = false
            }
            // 后台把剩下的活干完；成功与否只刷新数据，不再弹提示打扰用户
            val slow = withContext(Dispatchers.IO) {
                System.currentTimeMillis() - started >= budgetMs &&
                    runCatching { withTimeout(120_000) { block() } }.isSuccess
            }
            if (slow) {
                delay(600)
                loadFilters()
            }
        }
    }

    fun restartAgh() = act("重启 AGH", reloadAfter = true) { Shell.restartAgh(_aghRunning.value) }
    fun restartBox() = act("重启代理") { Shell.restartBox() }
    /**
     * 更新过滤规则。
     *
     * 走 [actDetached]：这个接口 AGH 要同步下载并重建所有订阅的规则，几十秒才返回。
     * 老老实实等的话点一下整页就废了 —— 用户报的「一点就卡死」就是它。
     */
    fun refreshFilters() = actDetached("更新过滤规则") { Shell.refreshFilters() }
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
        // 短提示：整段日志进 snackbar 会盖满全屏（几百行），全文在「运行日志」卡里看
        "日志已读取（${text.lines().size} 行）"
    }

    fun diagnose() = act("自检") {
        // 8 秒封顶 + 分阶段进度（见 Shell.diagnose）；结果全文放「运行日志」卡，
        // snackbar 只给一句话 —— 以前整段文本进 snackbar 盖住全屏，只剩 dock 能点
        val text = Shell.diagnose { phase -> _message.value = "自检：$phase" }
        _lastLog.value = text
        "自检完成（${text.lines().size} 行），完整结果见「日志 → 运行日志」"
    }

    /** 防护总开关 */
    fun setProtection(on: Boolean) {
        // 乐观更新：开关立刻动；reloadAfter 2.5 秒后 detect() 以服务端为准校准
        _status.value = _status.value.copy(protectionEnabled = on)
        act(if (on) "开启防护" else "关闭防护", reloadAfter = true) {
            AghApi.post("/control/protection", JSONObject().put("enabled", on))
            if (on) "防护已开启" else "防护已关闭"
        }
    }

    /** 开关型接口（安全浏览 / 家长控制） */
    fun toggleFlag(path: String, on: Boolean, label: String) =
        act(if (on) "开启$label" else "关闭$label") {
            AghApi.post(path)
            if (on) "$label 已开启" else "$label 已关闭"
        }

    /** 读安全浏览 / 家长控制的开关状态。 */
    fun loadFlags() {
        viewModelScope.launch { withContext(Dispatchers.IO) { reloadFlags() } }
    }

    /** 只读一次 /control/status（防护开关等），过滤页进入时刷新用。 */
    fun loadStatus() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { _status.value = StatusInfo.parse(AghApi.obj("/control/status")) }
            }
        }
    }

    /** 读安全搜索配置（总开关 + 按引擎细则）。 */
    fun loadSafeSearch() {
        viewModelScope.launch { withContext(Dispatchers.IO) { reloadSafeSearch() } }
    }

    private suspend fun reloadSafeSearch() {
        runCatching { _safeSearch.value = SafeSearchConfig.parse(AghApi.obj("/control/safesearch/status")) }
    }

    /** 写安全搜索配置 —— PUT 是整体替换，所以每次都带全量字段。 */
    fun setSafeSearch(cfg: SafeSearchConfig) {
        _safeSearch.value = cfg
        act("更新安全搜索") {
            AghApi.put(
                "/control/safesearch/settings",
                JSONObject()
                    .put("enabled", cfg.enabled)
                    .put("google", cfg.google)
                    .put("youtube", cfg.youtube)
                    .put("bing", cfg.bing)
                    .put("duckduckgo", cfg.duckduckgo)
                    .put("yandex", cfg.yandex)
                    .put("ecosia", cfg.ecosia)
                    .put("pixabay", cfg.pixabay),
            )
            runCatching { reloadSafeSearch() }
            "安全搜索设置已更新"
        }
    }

    private suspend fun reloadFlags() {
        coroutineScope {
            val a = async(Dispatchers.IO) {
                runCatching { AghApi.obj("/control/safebrowsing/status").b("enabled") }.getOrDefault(false)
            }
            val b = async(Dispatchers.IO) {
                runCatching { AghApi.obj("/control/parental/status").b("enabled") }.getOrDefault(false)
            }
            _safeBrowsing.value = a.await()
            _parental.value = b.await()
        }
    }

    fun setSafeBrowsing(on: Boolean) {
        // 乐观更新：开关立刻动；完成后回读服务端真实状态
        _safeBrowsing.value = on
        act(if (on) "开启安全浏览" else "关闭安全浏览") {
            AghApi.post(if (on) "/control/safebrowsing/enable" else "/control/safebrowsing/disable")
            runCatching { reloadFlags() }
            if (on) "安全浏览已开启" else "安全浏览已关闭"
        }
    }

    fun setParental(on: Boolean) {
        // 乐观更新：开关立刻动；完成后回读服务端真实状态
        _parental.value = on
        act(if (on) "开启家长控制" else "关闭家长控制") {
            AghApi.post(if (on) "/control/parental/enable" else "/control/parental/disable")
            runCatching { reloadFlags() }
            if (on) "家长控制已开启" else "家长控制已关闭"
        }
    }

    /** 加一条订阅。whitelist=true 加到 DNS 白名单，false 加到 DNS 黑名单。 */
    fun addFilterUrl(name: String, url: String, whitelist: Boolean) =
        act(if (whitelist) "添加白名单订阅" else "添加黑名单订阅") {
            val u = url.trim()
            if (u.isBlank()) return@act "订阅地址不能为空"
            if (!u.startsWith("http://") && !u.startsWith("https://")) {
                return@act "订阅地址要以 http:// 或 https:// 开头"
            }
            AghApi.post(
                "/control/filtering/add_url",
                JSONObject().put("name", name.trim().ifBlank { u }).put("url", u)
                    .put("whitelist", whitelist),
            )
            reloadFiltersSync()
            "已添加订阅：$u（规则更新需要几秒）"
        }

    /** 删一条订阅。 */
    fun removeFilterUrl(url: String, whitelist: Boolean) =
        act(if (whitelist) "删除白名单订阅" else "删除黑名单订阅") {
            AghApi.post(
                "/control/filtering/remove_url",
                JSONObject().put("url", url).put("whitelist", whitelist),
            )
            reloadFiltersSync()
            "已删除订阅"
        }

    /** 编辑订阅：改名 / 改地址。定位用旧 url，data 里带新值。 */
    fun editFilterUrl(oldUrl: String, name: String, url: String, whitelist: Boolean, enabled: Boolean) =
        act(if (whitelist) "编辑白名单订阅" else "编辑黑名单订阅") {
            val u = url.trim()
            if (!u.startsWith("http://") && !u.startsWith("https://")) {
                return@act "订阅地址要以 http:// 或 https:// 开头"
            }
            AghApi.post(
                "/control/filtering/set_url",
                JSONObject()
                    .put("url", oldUrl)
                    .put("whitelist", whitelist)
                    .put(
                        "data",
                        JSONObject()
                            .put("enabled", enabled)
                            .put("name", name.trim().ifBlank { u })
                            .put("url", u),
                    ),
            )
            reloadFiltersSync()
            "订阅已更新"
        }

    private fun reloadFiltersSync() {
        runCatching {
            val o = AghApi.obj("/control/filtering/status")
            val list = ArrayList<FilterItem>()
            for (key in listOf("filters", "whitelist_filters")) {
                val array = o.optJSONArray(key) ?: continue
                val asWhite = key == "whitelist_filters"
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let { list.add(FilterItem.parse(it, asWhite)) }
                }
            }
            _filters.value = list
            _userRules.value = o.strList("user_rules")
        }
    }

    /** 拉订阅列表 + 自定义规则（同一个接口，一次拿全）。 */
    fun loadFilters() {
        viewModelScope.launch { withContext(Dispatchers.IO) { reloadFilters() } }
    }

    private suspend fun reloadFilters() {
        runCatching {
            val o = AghApi.obj("/control/filtering/status")
            val list = ArrayList<FilterItem>()
            // 实机把黑名单订阅和白名单订阅放在两个独立数组里（filters / whitelist_filters），
            // 旧代码只读 filters，白名单订阅在 App 里永远看不见。
            for (key in listOf("filters", "whitelist_filters")) {
                val array = o.optJSONArray(key) ?: continue
                val asWhite = key == "whitelist_filters"
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let { list.add(FilterItem.parse(it, asWhite)) }
                }
            }
            _filters.value = list
            _userRules.value = o.strList("user_rules")
        }
    }

    /** 保存自定义过滤规则（整段覆盖，一行一条）。 */
    fun saveUserRules(text: String) = act("保存自定义规则") {
        val rules = text.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        AghApi.postText(
            "/control/filtering/set_rules",
            // 实机校验 rules 是字符串数组；直接传换行拼接的字符串会 400
            // "body/rules: invalid type: string, expected a sequence"。
            JSONObject().put("rules", JSONArray(rules)).toString(),
        )
        _userRules.value = rules
        "自定义规则已保存（${rules.size} 条）"
    }

    /**
     * 从查询日志里操作某个域名。三种语义，改的都是自定义过滤规则：
     *
     * | 操作 | 实际动作 |
     * |---|---|
     * | [DomainAction.BLOCK] 拦截 | 去掉 `@@||d^`，加上 `||d^` |
     * | [DomainAction.UNBLOCK] 撤销拦截 | **只**去掉 `||d^`，不加白名单 |
     * | [DomainAction.ALLOW] 加入白名单 | 去掉 `||d^`，再加上 `@@||d^`（先撤销，再放行） |
     *
     * 「撤销拦截」和「加入白名单」的区别是关键：前者只是不再拦它，域名该怎么解析
     * 还怎么解析；后者是显式放行，优先级高于其它黑名单规则。
     * 切方向时一定先把相反的那条删掉，否则两条规则互相打架，表现是「点了没反应」。
     */
    fun domainAction(domain: String, action: DomainAction) = act(
        when (action) {
            DomainAction.BLOCK -> "拦截 $domain"
            DomainAction.UNBLOCK -> "撤销拦截 $domain"
            DomainAction.ALLOW -> "把 $domain 加入白名单"
        },
    ) {
        val d = domain.trim().trimEnd('.').lowercase()
        if (d.isBlank()) return@act "域名是空的，没法加规则"
        val blockRule = "||$d^"
        val allowRule = "@@||$d^"
        val current = fetchUserRules().map { it.trim() }
        val hasBlock = current.any { it == blockRule }
        val hasAllow = current.any { it == allowRule }

        val next = when (action) {
            DomainAction.BLOCK -> {
                if (hasBlock && !hasAllow) return@act "$d 已经在拦截列表里了"
                current.filter { it != allowRule } + blockRule
            }
            DomainAction.UNBLOCK -> {
                if (!hasBlock) return@act "$d 本来就没有被手动拦截，不用撤销"
                current.filter { it != blockRule }
            }
            DomainAction.ALLOW -> {
                if (hasAllow && !hasBlock) return@act "$d 已经在白名单里了"
                current.filter { it != blockRule } + allowRule
            }
        }
        AghApi.postText(
            "/control/filtering/set_rules",
            // 同 saveUserRules：必须是字符串数组，不是拼接字符串
            JSONObject().put("rules", JSONArray(next)).toString(),
        )
        _userRules.value = next
        when (action) {
            DomainAction.BLOCK -> "已拦截 $d"
            DomainAction.UNBLOCK -> "已撤销对 $d 的拦截"
            DomainAction.ALLOW -> "已撤销拦截，并把 $d 加入白名单"
        }
    }

    /** 改之前先重读一次自定义规则，避免覆盖掉网页端那边刚加的规则。 */
    private fun fetchUserRules(): List<String> =
        runCatching { AghApi.obj("/control/filtering/status").strList("user_rules") }
            .getOrElse { _userRules.value }

    /**
     * 撤销「命中的那条规则」：在自定义规则里删掉这一行。
     * 与 UNBLOCK 的区别：UNBLOCK 只认精确的 `||域名^`，命中的是更宽的规则（别的写法）时
     * 删不掉；这里按命中的规则原文删。规则来自订阅列表（不在 user_rules）时删不了，
     * 返回提示让用户改用白名单例外。
     */
    fun removeMatchedRule(domain: String, rule: String) = act("撤销规则") {
        val r = rule.trim()
        if (r.isBlank()) return@act "这条记录没有命中规则，不用撤销"
        val current = fetchUserRules()
        // 详情里多条命中会拼成 "a | b"，逐段找；单条规则自带 " | " 的情况极少见
        val parts = if (r.contains(" | ")) {
            r.split(" | ").map { it.trim() }.filter { it.isNotBlank() }
        } else {
            listOf(r)
        }
        val next = current.filter { line -> parts.none { p -> line.trim() == p } }
        if (next.size == current.size) {
            return@act "这条规则来自订阅列表，没法单独撤销；给 $domain 加白名单开例外就行"
        }
        AghApi.postText(
            "/control/filtering/set_rules",
            JSONObject().put("rules", JSONArray(next)).toString(),
        )
        _userRules.value = next
        "已撤销 ${current.size - next.size} 条命中的自定义规则"
    }

    /** 启用 / 停用一条订阅。 */
    /** 启用 / 停用订阅。AGH 会同步重建规则引擎，订阅多时也慢，给 20 秒上限。 */
    fun setFilterEnabled(item: FilterItem, on: Boolean) {
        // 乐观更新开关，服务端确认后整体回读校准
        _filters.value = _filters.value.map { if (it.url == item.url) it.copy(enabled = on) else it }
        act(if (on) "启用订阅" else "停用订阅", timeoutMs = 20_000) {
            // AGH ≥ v1.0.1 的 set_url 强制要求 data{enabled,name,url}（缺了直接 400），
            // 还要带 whitelist 才能定位到白名单组里的订阅 —— 旧实现两个都没带，开关等于没生效。
            AghApi.post(
                "/control/filtering/set_url",
                JSONObject()
                    .put("url", item.url)
                    .put("whitelist", item.whitelist)
                    .put(
                        "data",
                        JSONObject()
                            .put("enabled", on)
                            .put("name", item.name.ifBlank { item.url })
                            .put("url", item.url),
                    ),
            )
            reloadFiltersSync()
            if (on) "订阅已启用" else "订阅已停用"
        }
    }

    /** 拉查询日志，limit 是条数。 */
    fun loadQueryLog(limit: Int = 60) {
        viewModelScope.launch { withContext(Dispatchers.IO) { reloadQueryLog(limit) } }
    }

    private suspend fun reloadQueryLog(limit: Int, search: String = "") {
        runCatching {
            val q = search.trim()
            val searchPart = if (q.isEmpty()) "" else "&search=" + URLEncoder.encode(q, "UTF-8")
            val data = AghApi.obj("/control/querylog?limit=$limit$searchPart").optJSONArray("data")
                ?: return@runCatching emptyList<QueryLogEntry>()
            (0 until data.length()).mapNotNull { i ->
                data.optJSONObject(i)?.let { QueryLogEntry.parse(it) }
            }
        }.getOrDefault(emptyList()).let { _queryLog.value = it }
    }

    /** 服务端搜索完整日志（域名 / 客户端），不止最近几条。 */
    fun searchQueryLog(query: String, limit: Int = 200) {
        viewModelScope.launch { withContext(Dispatchers.IO) { reloadQueryLog(limit, query) } }
    }

    // ---------------------------------------------------------------
    // DNS 设置（/control/dns_info + /control/dns_config）
    // ---------------------------------------------------------------

    fun loadDnsInfo() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { DnsInfo.parse(AghApi.obj("/control/dns_info")) }
                    .getOrNull()?.let { _dnsInfo.value = it }
            }
        }
    }

    /**
     * 保存 DNS 设置。
     *
     * ⚠️ /control/dns_config 是**全量覆盖**，不是打补丁：请求里没带的字段会被清成零值。
     * 所以这里一定是在当前 [DnsInfo] 上改一个字段再整体回写，绝不能只发改动的那一项。
     */
    fun saveDnsInfo(next: DnsInfo) = act("保存 DNS 设置") {
        AghApi.post("/control/dns_config", DnsInfo.bodyOf(next))
        _dnsInfo.value = next
        "DNS 设置已保存"
    }

    /** 用 POST /control/test_upstream_dns 试一批上游能不能通。 */
    fun testUpstream(list: List<String>) = act("测试上游 DNS") {
        if (list.isEmpty()) return@act "先填至少一个上游地址"
        AghApi.postText(
            "/control/test_upstream_dns",
            JSONObject().put("upstream_dns", JSONArray(list)).toString(),
        )
        _lastLog.value = list.joinToString("\n")
        "测试已提交，结果会直接显示在下方"
    }

    // ---------------------------------------------------------------
    // 客户端（/control/clients）
    // ---------------------------------------------------------------

    fun loadClients() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val o = AghApi.obj("/control/clients")
                    o.optJSONArray("clients")?.objects()?.map { ClientItem.parse(it) }.orEmpty()
                }.getOrDefault(emptyList()).let { _clients.value = it }
            }
        }
    }

    fun addClient(name: String, ids: List<String>) = act("添加客户端") {
        val n = name.trim()
        if (n.isBlank() || ids.isEmpty()) return@act "名称和至少一个标识都不能为空"
        AghApi.post(
            "/control/clients/add",
            JSONObject().apply {
                put("name", n)
                put("ids", JSONArray(ids))
                put("use_global_settings", true)
                put("filtering_enabled", false)
                put("parental_enabled", false)
                put("safebrowsing_enabled", false)
                put("upstreams", JSONArray())
                put("ignore_querylog", false)
                put("ignore_statistics", false)
            },
        )
        loadClients()
        "已添加客户端 $n"
    }

    fun deleteClient(name: String) = act("删除客户端") {
        AghApi.post("/control/clients/delete", JSONObject().put("name", name))
        loadClients()
        "已删除客户端 $name"
    }

    // ---------------------------------------------------------------
    // DNS 重写（/control/rewrite/...）
    // ---------------------------------------------------------------

    fun loadRewrites() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    AghApi.arr("/control/rewrite/list").objects()
                        .map { RewriteItem.parse(it) }
                        .filter { it.domain.isNotBlank() }
                }.getOrDefault(emptyList()).let { _rewrites.value = it }
            }
        }
    }

    fun addRewrite(domain: String, answer: String) = act("添加 DNS 重写") {
        val d = domain.trim().lowercase()
        val a = answer.trim()
        if (d.isBlank() || a.isBlank()) return@act "域名和应答都要填"
        AghApi.post("/control/rewrite/add", JSONObject().put("domain", d).put("answer", a))
        loadRewrites()
        "已添加 $d → $a"
    }

    fun deleteRewrite(item: RewriteItem) = act("删除 DNS 重写") {
        AghApi.post(
            "/control/rewrite/delete",
            JSONObject().put("domain", item.domain).put("answer", item.answer),
        )
        loadRewrites()
        "已删除 ${item.domain}"
    }

    // ---------------------------------------------------------------
    // 访问控制（/control/access/...）
    // ---------------------------------------------------------------

    fun loadAccess() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { AccessInfo.parse(AghApi.obj("/control/access/list")) }
                    .getOrNull()?.let { _access.value = it }
            }
        }
    }

    fun saveAccess(next: AccessInfo) = act("保存访问控制") {
        AghApi.post("/control/access/set", AccessInfo.bodyOf(next))
        _access.value = next
        "访问控制已保存"
    }

    // ---------------------------------------------------------------
    // 日志 / 统计开关
    // ---------------------------------------------------------------

    fun loadLogConfig() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { LogConfig.parse(AghApi.obj("/control/querylog/config")) }
                    .getOrNull()?.let { _logConfig.value = it }
            }
        }
    }

    fun setLogEnabled(on: Boolean) = act(if (on) "开启查询日志" else "关闭查询日志") {
        AghApi.put(
            "/control/querylog/config/update",
            JSONObject()
                .put("enabled", on)
                // interval 是毫秒数（90 天 = 7776000000），旧代码按「天数」存，回写
                // 会把 90 天变成 90 毫秒 → 日志秒清。原样透传读到的值。
                .put("interval", _logConfig.value.intervalRaw)
                .put("anonymize_client_ip", _logConfig.value.anonymizeClientIp),
        )
        _logConfig.value = _logConfig.value.copy(enabled = on)
        if (on) "查询日志已开启" else "查询日志已关闭（之后不再记录）"
    }

    fun clearQueryLog() = act("清空查询日志") {
        AghApi.post("/control/querylog_clear")
        _queryLog.value = emptyList()
        "查询日志已清空"
    }

    // ---------------------------------------------------------------
    // 加密（TLS）—— 这个模块只编译了 status，没有 configure 的界面，只读展示
    // ---------------------------------------------------------------

    fun loadTls() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val rows = runCatching {
                    val o = AghApi.obj("/control/tls/status")
                    // 实机里 valid_cert / valid_chain / valid_key / valid_pair 都是布尔，
                    // 旧代码按 "1"/"0" 字符串和天数整数去读，永远显示不出正确状态。
                    val yesNo = { v: Boolean -> if (v) "是" else "否" }
                    listOf(
                        "已启用" to yesNo(o.b("enabled")),
                        "强制 HTTPS" to yesNo(o.b("force_https")),
                        "明文 DNS" to yesNo(o.b("serve_plain_dns")),
                        "证书有效" to yesNo(o.b("valid_cert")),
                        "证书链有效" to yesNo(o.b("valid_chain")),
                        "私钥有效" to yesNo(o.b("valid_key")),
                        "证书+私钥匹配" to yesNo(o.b("valid_pair")),
                        "端口 HTTPS" to o.i("port_https").toString(),
                        "端口 DoT" to o.i("port_dns_over_tls").toString(),
                        "端口 DoQ" to o.i("port_dns_over_quic").toString(),
                        "域名" to o.s("server_name"),
                        "证书" to o.s("certificate_chain").let { if (it.isBlank()) "-" else "已配置 ${it.length} 字符" },
                        "私钥" to o.s("private_key").let { if (it.isBlank()) "-" else "已配置" },
                    ).filter { it.second.isNotBlank() && it.second != "-" } +
                        listOf("原始字段" to o.toString().take(300))
                }.getOrDefault(listOf("" to "读不到 /control/tls/status"))
                _tlsSummary.value = rows
            }
        }
    }

    /** 未覆盖到的接口留了个口子，直接在 UI 里调用。 */
    fun rawPost(path: String, body: JSONObject = JSONObject(), label: String = "提交") =
        act(label) { AghApi.post(path, body); "$label 完成" }
}
