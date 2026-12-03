package io.github.yz8023.aghmanager.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** AGH 返回了非 2xx。code=404 通常说明这个版本没有该功能。 */
class ApiException(val code: Int, msg: String) : Exception(msg)

/**
 * 直接对着本机 AGH 的 REST 接口发请求。
 *
 * 鉴权用 HTTP Basic（账号密码默认 root/root，可在「系统」页改）。
 * 端口不写死：启动时用 root 读 AdGuardHome.yaml 里的 http.address 拿到，
 * 因为模块每次开机都会换一个随机端口。
 */
object AghApi {

    @Volatile var host: String = "127.0.0.1"
    @Volatile var port: Int = 0
    @Volatile var user: String = "root"
    @Volatile var pass: String = "root"

    /** 连的是本机的 127.0.0.1，正常情况下是毫秒级；留 3 秒余量给「AGH 卡住」的情况。 */
    @Volatile var connectTimeoutMs: Int = 3_000
    @Volatile var readTimeoutMs: Int = 20_000

    fun endpoint(): String = "http://$host:$port"

    private fun authHeader(): String =
        "Basic " + Base64.encodeToString(
            "$user:$pass".toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP,
        )

    private fun call(path: String, method: String, body: String?): String {
        if (port <= 0) throw IllegalStateException("还不知道 AGH 的端口")
        val conn = (URL(endpoint() + path).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            requestMethod = method
            setRequestProperty("Authorization", authHeader())
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw ApiException(code, text.take(300))
            text
        } finally {
            conn.disconnect()
        }
    }

    fun get(path: String): String = call(path, "GET", null)

    fun post(path: String, body: JSONObject = JSONObject()): String =
        call(path, "POST", body.toString())

    fun postText(path: String, body: String): String = call(path, "POST", body)

    /**
     * PUT 请求。实机核对：/control/querylog/config/update、
     * /control/blocked_services/update、/control/rewrite/update 只接受 PUT，
     * 用 POST 会直接 405「only method PUT is allowed」。
     */
    fun put(path: String, body: JSONObject = JSONObject()): String =
        call(path, "PUT", body.toString())

    fun putText(path: String, body: String): String = call(path, "PUT", body)

    /**
     * 自检专用：短超时 GET。
     * 默认 3s/20s 的超时在自检里串行 11 次能把界面拖住几分钟（用户报的「自检卡死」），
     * 这里给 0.8s/1.5s，配合 Shell.diagnose 的 8 秒总预算。
     */
    fun getQuick(path: String, connectMs: Int = 800, readMs: Int = 1_500): String {
        if (port <= 0) throw IllegalStateException("还不知道 AGH 的端口")
        val conn = (URL(endpoint() + path).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectMs
            readTimeout = readMs
            requestMethod = "GET"
            setRequestProperty("Authorization", authHeader())
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw ApiException(code, text.take(300))
            text
        } finally {
            conn.disconnect()
        }
    }

    fun obj(path: String): JSONObject = JSONObject(get(path))

    fun arr(path: String): JSONArray = JSONArray(get(path))

    /**
     * 把 AGH 网页端的主题跟 App 的深浅色对齐（v0.107.55+ 的 profile.theme）。
     * AGH 网页开页时读 profile.theme：dark/light/auto。写成 App 当前的深浅色，
     * 网页版就完全受 App 的深浅色开关控制；老版本没这个接口时静默失败，
     * 网页端回落到跟随系统深浅色。
     */
    fun syncWebTheme(dark: Boolean) {
        if (port <= 0) return
        runCatching {
            val profile = obj("/control/profile")
            val update = JSONObject()
                .put("theme", if (dark) "dark" else "light")
                .put("language", profile.optString("language"))
            put("/control/profile/update", update)
        }
    }

    /**
     * 网页版专用：用账号密码换会话 cookie（POST /control/login，200 响应带 Set-Cookie）。
     *
     * 为什么必须有这一步（v2.8.5 诊断卡 + 本地 AGH v1.0.1 + 无头浏览器实测）：
     * AGH 的 /main.js、/main.css 等关键资源**只认会话 cookie**。旧做法只在 loadUrl 的
     * 主文档请求上带 Authorization——index.html 空壳骗到手了，资源全部 401，JS 压根没执行，
     * 整页白屏。先登录拿到 cookie，才是浏览器的正常流程。
     * 失败返回 null：调用方不带 Basic 直接开页，最坏落到 AGH 自己的登录页，绝不白屏。
     */
    fun webLoginCookie(): String? {
        if (port <= 0) return null
        return runCatching {
            val body = JSONObject().put("name", user).put("password", pass).toString()
            val conn = (URL(endpoint() + "/control/login").openConnection() as HttpURLConnection).apply {
                connectTimeout = 1_500
                readTimeout = 1_500
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val cookie = conn.getHeaderField("Set-Cookie")
            conn.disconnect()
            if (code in 200..299) cookie else null
        }.getOrDefault(null)
    }

    /**
     * 拿一个候选端口去试 /control/status，通了就把响应体带回来，不通返回 null。
     *
     * 启动快路径用：AGH 每次开机都会换随机端口，但绝大多数情况下跟上一次是一样的。
     * 先用上次的端口打一枪，命中就完全不用拉起 root shell。
     * 端口不对时本机是 ECONNREFUSED，几乎立刻返回，不会拖慢启动。
     */
    fun tryStatus(port: Int, timeoutMs: Int = 1_200): String? =
        probeStatus(port, timeoutMs).second

    /**
     * 探测结果：(HTTP 状态码, 响应体)。状态码 0 表示连不上（端口不对 / AGH 没跑）。
     * 401/403 表示「AGH 在，但账号密码不对」—— 必须和「端口不对」区分开，
     * 否则用户会反复点重试，永远进不去。
     */
    fun probeStatus(port: Int, timeoutMs: Int = 1_200): Pair<Int, String?> = try {
        val conn = (URL("http://$host:$port/control/status").openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs * 3
            requestMethod = "GET"
            setRequestProperty("Authorization", authHeader())
            setRequestProperty("Accept", "application/json")
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        conn.disconnect()
        code to if (code in 200..299) text else null
    } catch (_: Exception) {
        0 to null
    }
}

// ---------- org.json 的安全取值 ----------
// 这个 AGH 是改版魔改的，字段跟上游不一定完全一致，全部走 opt* 兜底，
// 少一个字段不至于让整个页面崩掉。

internal fun JSONObject.s(key: String, fallback: String = ""): String =
    if (isNull(key)) fallback else optString(key, fallback).let { if (it == "null") fallback else it }

internal fun JSONObject.l(key: String, fallback: Long = 0L): Long = optLong(key, fallback)

internal fun JSONObject.i(key: String, fallback: Int = 0): Int = optInt(key, fallback)

internal fun JSONObject.b(key: String, fallback: Boolean = false): Boolean = optBoolean(key, fallback)

internal fun JSONObject.d(key: String, fallback: Double = 0.0): Double = optDouble(key, fallback)

internal fun JSONObject.strList(key: String): List<String> {
    val a = optJSONArray(key) ?: return emptyList()
    return (0 until a.length()).mapNotNull { i -> a.optString(i).takeIf { it.isNotBlank() } }
}

internal fun JSONArray.strList(): List<String> =
    (0 until length()).mapNotNull { i -> optString(i).takeIf { it.isNotBlank() } }

internal fun JSONArray.objects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }
