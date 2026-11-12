package io.github.yz8023.aghmanager.data

import java.io.IOException

/**
 * root 相关的操作。
 *
 * 这个 App 只在两处需要 root：
 *   1. 找 AGH 的网页端口（模块每次开机随机换端口，只能读 yaml 才知道）
 *   2. 重启 AGH / 重启代理 / 更新规则 / 看日志
 * 其它所有功能都走普通 HTTP 接口，不需要 root。
 */
object Shell {

    private const val AGH_DIR = "/data/adb/agh"
    private const val MODULE_DIR = "/data/adb/modules/AdGuardHome"
    const val YAML = "$AGH_DIR/bin/AdGuardHome.yaml"
    const val CONFIG_PROP = "$AGH_DIR/scripts/config.prop"
    const val RESTART_SH = "$AGH_DIR/scripts/restart.sh"
    const val AGH_LOG = "$AGH_DIR/agh.log"
    const val BOX_DIR = "/data/adb/box"

    /** 以 root 执行一条命令，返回标准输出；失败抛异常。 */
    fun su(cmd: String, timeoutSec: Int = 20): String {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        val out = StringBuilder()
        val err = StringBuilder()
        val reader = Thread {
            try {
                p.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { out.appendLine(it) }
                }
            } catch (_: IOException) {
            }
        }
        val errReader = Thread {
            try {
                p.errorStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { err.appendLine(it) }
                }
            } catch (_: IOException) {
            }
        }
        reader.start(); errReader.start()
        val done = p.waitFor(timeoutSec.toLong(), java.util.concurrent.TimeUnit.SECONDS)
        if (!done) {
            p.destroyForcibly()
            throw IOException("命令超时（${timeoutSec}s）: $cmd")
        }
        reader.join(2_000); errReader.join(2_000)
        if (p.exitValue() != 0) {
            throw IOException("执行失败(exit ${p.exitValue()}): ${err.toString().trim().take(300)}")
        }
        return out.toString().trim()
    }

    /** 有没有 root。 */
    fun hasRoot(): Boolean = try {
        su("id -u", 10).trim().trimEnd().toIntOrNull() == 0
    } catch (_: Exception) {
        false
    }

    /** 模块装了没。 */
    fun moduleInstalled(): Boolean = try {
        su("[ -d $MODULE_DIR ] && echo yes || echo no", 10).contains("yes")
    } catch (_: Exception) {
        false
    }

    /**
     * 从 yaml 里读 http.address（形如 127.0.0.1:55695）。
     * 只用最朴素的 sed/grep，避免部分 ROM 的精简 sed 不支持 \{n,m\}。
     */
    fun detectWebPort(): Int {
        val raw = try {
            su("cat $YAML 2>/dev/null | grep -m1 -A9 '^http:' | grep -m1 'address:'")
        } catch (_: Exception) {
            ""
        }.let { if (it.isBlank()) try { su("grep -m1 'address:' $YAML") } catch (_: Exception) { "" } else it }
        val digits = raw.filter { it.isDigit() }
        // address: 127.0.0.1:55695 —— 去掉前面 IP 的数字，只要冒号后面那截
        val idx = raw.lastIndexOf(':')
        val port = if (idx >= 0) raw.substring(idx + 1).filter { it.isDigit() } else digits
        return port.toIntOrNull() ?: 0
    }

    /** config.prop 里的 redir_port（DNS 实际监听端口）。 */
    fun detectDnsPort(): Int = try {
        su("grep -m1 '^redir_port=' $CONFIG_PROP 2>/dev/null | tr -cd '0-9'", 10)
            .toIntOrNull() ?: 0
    } catch (_: Exception) {
        0
    }

    /** iptables 里实际劫持到哪个端口。跟 DNS 端口对不上多半就会断网。 */
    fun detectHijackPort(): Int = try {
        su("iptables -t nat -S ADGUARD 2>/dev/null | grep -m1 'to-ports' | sed 's/.*--to-ports //' | tr -cd '0-9'", 15)
            .toIntOrNull() ?: 0
    } catch (_: Exception) {
        0
    }

    /** AGH 进程在不在。 */
    fun aghRunning(): Boolean = try {
        su("ps -A 2>/dev/null | grep -i '[A]dGuardHome' | head -1", 10).isNotBlank()
    } catch (_: Exception) {
        false
    }

    /** 代理（box）在不在。 */
    fun boxRunning(): Boolean = try {
        su("ps -A 2>/dev/null | grep -iE '[b]ox|[s]ing-box|[c]lash' | head -1", 10).isNotBlank()
    } catch (_: Exception) {
        false
    }

    /** 重启 AGH：优先用模块自带脚本，没有就 nsenter 兜底。 */
    fun restartAgh(): String {
        return try {
            su("sh $RESTART_SH agh", 40)
            "已执行 restart.sh agh"
        } catch (e: Exception) {
            su(
                "nsenter -t 1 -m sh -c '" +
                    "killall -9 AdGuardHome 2>/dev/null; " +
                    "nohup $AGH_DIR/bin/AdGuardHome -c $AGH_DIR/bin/AdGuardHome.yaml " +
                    "-w $AGH_DIR/bin -l $AGH_LOG >/dev/null 2>&1 &'",
                40,
            )
            "restart.sh 不可用，已用 nsenter 直接拉起（${e.message?.take(60).orEmpty()}）"
        }
    }

    /** 重启代理（box）。 */
    fun restartBox(): String = try {
        su("sh $RESTART_SH box", 40)
        "已执行 restart.sh box"
    } catch (e: Exception) {
        try {
            su("nsenter -t 1 -m sh -c '$BOX_DIR/scripts/box.service restart'", 40)
            "已用 box.service restart"
        } catch (e2: Exception) {
            "重启失败：${e2.message?.take(120)}"
        }
    }

    /** 更新所有过滤规则。 */
    fun refreshFilters(): String = try {
        AghApi.post("/control/filtering/refresh", org.json.JSONObject().put("whitelist", false))
        "已触发规则更新"
    } catch (e: Exception) {
        "更新失败：${e.message?.take(120)}"
    }

    /** 看 AGH 日志尾部。 */
    fun tailLog(lines: Int = 120): String = try {
        su("tail -n $lines $AGH_LOG 2>/dev/null || echo '(读不到日志)'", 15)
    } catch (e: Exception) {
        "读日志失败：${e.message}"
    }

    /** 一键自检，把关键信息拼成一段可以直接发出去的文本。 */
    fun diagnose(): String {
        val sb = StringBuilder()
        sb.appendLine("=== AGH 自检 ===")
        sb.appendLine("root: ${if (hasRoot()) "有" else "没有"}")
        sb.appendLine("模块: ${if (moduleInstalled()) "已安装" else "未安装"}")
        sb.appendLine("AGH 进程: ${if (aghRunning()) "在跑" else "没跑"}")
        sb.appendLine("代理进程: ${if (boxRunning()) "在跑" else "没跑"}")
        val web = detectWebPort(); val dns = detectDnsPort(); val hij = detectHijackPort()
        sb.appendLine("网页端口: $web")
        sb.appendLine("DNS 端口: $dns")
        sb.appendLine("iptables 劫持端口: $hij")
        sb.appendLine("端口一致: ${if (dns == hij && dns != 0) "是" else "否 ← 不一致多半会断网"}")
        sb.appendLine("--- 接口探测 ---")
        AghApi.port = web
        for (p in listOf("/control/status", "/control/stats", "/control/filtering/status",
                "/control/querylog", "/control/dns_info", "/control/clients",
                "/control/rewrite/list", "/control/tls/status", "/control/access/list",
                "/control/dhcp/status", "/control/blocked_services/all")) {
            val r = try {
                val body = AghApi.get(p)
                "OK (${body.length} 字节)"
            } catch (e: Exception) {
                when (e) {
                    is ApiException -> "HTTP ${e.code}"
                    else -> e.message?.take(80) ?: "失败"
                }
            }
            sb.appendLine("$p -> $r")
        }
        return sb.toString()
    }
}
