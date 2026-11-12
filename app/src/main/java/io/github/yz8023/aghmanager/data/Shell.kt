package io.github.yz8023.aghmanager.data

import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * root 相关的操作。
 *
 * 这个 App 只在两处需要 root：
 *   1. 找 AGH 的网页端口（模块每次开机随机换端口，只能读 yaml 才知道）
 *   2. 重启 AGH / 重启代理 / 看日志 / 紧急恢复网络
 * 其它所有功能都走普通 HTTP 接口，不需要 root。
 *
 * ⚠️ 这里的 sed 表达式全部照抄模块自带脚本（action.sh / restart.sh）里验证过的写法，
 * 不要改写成 \{n,m\} 那种 GNU 扩展 —— 部分 ROM 的精简 sed 不支持，会解析不出端口。
 */
/** 把异常翻成人话（供 ViewModel 在非 UI 线程里用）。 */
fun errMessageOf(e: Throwable): String = when (e) {
    is ApiException -> if (e.code == 404) "这个版本的 AGH 没有该功能（HTTP 404）" else "HTTP ${e.code}"
    else -> e.message?.take(200) ?: "未知错误"
}

object Shell {

    private const val AGH_DIR = "/data/adb/agh"
    private const val MODULE_DIR = "/data/adb/modules/AdGuardHome"
    private const val BIN = "$AGH_DIR/bin/AdGuardHome"
    const val YAML = "$AGH_DIR/bin/AdGuardHome.yaml"
    private const val CONF = "$AGH_DIR/scripts/config.prop"
    private const val RESTART = "$AGH_DIR/scripts/restart.sh"
    private const val IPTABLES_SH = "$AGH_DIR/scripts/iptables.sh"
    const val AGH_LOG = "$AGH_DIR/agh.log"
    private const val BOX_DIR = "/data/adb/box"
    private const val MARKER = "/data/local/tmp/agh_last_op.log"

    // ---------------------------------------------------------------
    // 基础执行
    // ---------------------------------------------------------------

    /** 以 root 执行并取回输出。只用于「会自己结束」的命令。 */
    fun su(cmd: String, timeoutSec: Int = 15): String {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        val out = StringBuilder()
        val reader = Thread {
            try {
                p.inputStream.bufferedReader(Charsets.UTF_8).useLines { it.forEach { l -> out.appendLine(l) } }
            } catch (_: Exception) {
            }
        }
        reader.start()
        val done = p.waitFor(timeoutSec.toLong(), TimeUnit.SECONDS)
        if (!done) {
            // 只有「卡住的命令」才会走到这里；后台任务请用 detached()，别用 su()
            p.destroyForcibly()
            reader.join(1_000)
            throw IOException("命令超时（${timeoutSec}s）")
        }
        reader.join(2_000)
        if (p.exitValue() != 0) throw IOException("exit ${p.exitValue()}")
        return out.toString().trim()
    }

    /**
     * 完全脱离当前进程执行：stdin/stdout/stderr 全重定向，末尾加 & 让 su 立刻返回。
     *
     * 这是重启 AGH 唯一安全的调用方式。之前用 su() 直接跑 restart.sh 会出事：
     * restart.sh 内部会 `nsenter ... &` 拉起 AGH，AGH 继承了 su 的 stdout 管道，
     * 管道一直不关 -> 读输出的线程一直阻塞 -> 超时后 destroyForcibly() 把整个进程组
     * 连同刚拉起来的 AGH 一起杀掉；而 iptables 的 53 端口劫持还挂着，
     * 于是 DNS 全部指向一个已经死掉的端口 —— 表现就是「重启后彻底断网，只能重启手机」。
     */
    private fun detached(cmd: String, logTo: String = "/dev/null") {
        val full = "$cmd </dev/null >$logTo 2>&1 &"
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", full))
        // 后台 & 让 su 立刻退出，这里只等它退（最多 8 秒），绝不 destroyForcibly
        p.waitFor(8, TimeUnit.SECONDS)
        runCatching { p.inputStream.close() }
        runCatching { p.errorStream.close() }
    }

    // ---------------------------------------------------------------
    // 环境探测
    // ---------------------------------------------------------------

    fun hasRoot(): Boolean = try {
        su("id -u", 10).trim().toIntOrNull() == 0
    } catch (_: Exception) {
        false
    }

    fun moduleInstalled(): Boolean = try {
        su("[ -d $MODULE_DIR ] && echo yes || echo no", 10).contains("yes")
    } catch (_: Exception) {
        false
    }

    /** 网页后台端口。表达式照抄模块 action.sh（不要改成 GNU 扩展写法）。 */
    /**
     * 网页后台端口。
     *
     * 这里**故意一个反斜杠都不用**。
     *
     * 之前照抄模块 action.sh 的 sed 表达式，但在 Kotlin 字符串里多写了一层转义，
     * 实际发给 sed 的是两个反斜杠（转义后的反斜杠 + 任意字符），永远匹配不到，
     * 端口恒为 0 —— 表现就是「找不到端口，连接不到 AGH」。
     *
     * 现在的做法是「先取 http: 段，再取最后一个冒号后面的数字」，
     * 不依赖 sed 对 BRE 分组的实现差异（Android 是 toybox sed，跟 GNU sed 不完全一样）。
     */
    fun detectWebPort(): Int {
        yamlHttpAddress()?.let { return it }
        return try {
            su("grep -m1 'address:' $YAML 2>/dev/null | sed 's/.*://' | sed 's/[^0-9]//g'", 10)
                .trim().toIntOrNull() ?: 0
        } catch (_: Exception) {
            0
        }
    }

    /** 从 http: 段里取 address 行的端口；取不到返回 null。 */
    private fun yamlHttpAddress(): Int? {
        val out = try {
            su(
                "sed -n '/^http:/,/^[^[:space:]]/p' $YAML 2>/dev/null | " +
                    "grep -m1 'address:' | sed 's/.*://' | sed 's/[^0-9]//g'",
                10,
            ).trim()
        } catch (_: Exception) {
            return null
        }
        return out.toIntOrNull()?.takeIf { it in 1..65535 }
    }

    /** yaml 文件在不在。 */
    fun yamlExists(): Boolean = try {
        su("[ -f $YAML ] && echo yes || echo no", 10).contains("yes")
    } catch (_: Exception) {
        false
    }

    /** 端口探测失败时把 http: 段原样捞出来，方便定位到底哪里不对。 */
    fun yamlHttpSection(): String = if (!yamlExists()) {
        "找不到 $YAML"
    } else {
        try {
            su("sed -n '/^http:/,/^[^[:space:]]/p' $YAML 2>&1 | head -n 12", 10)
        } catch (e: Exception) {
            "读 $YAML 失败：" + (e.message ?: "")
        }
    }

    /** DNS 监听端口。表达式照抄模块 restart.sh（只在 dns: 段里找 port:）。 */
    /** DNS 监听端口。同样不用反斜杠：先取 dns: 段，再取第一个 port: 的数字。 */
    fun detectDnsPort(): Int {
        val fromYaml = try {
            su(
                "sed -n '/^dns:/,/^[^[:space:]]/p' $YAML 2>/dev/null | " +
                    "grep -m1 -E '^[[:space:]]*port:' | sed 's/.*:[[:space:]]*//' | sed 's/[^0-9]//g'",
                10,
            ).trim().toIntOrNull() ?: 0
        } catch (_: Exception) {
            0
        }
        if (fromYaml > 0) return fromYaml
        return try {
            su("grep -m1 '^redir_port=' $CONF 2>/dev/null | sed 's/.*=//' | sed 's/[^0-9]//g'", 10)
                .trim().toIntOrNull() ?: 0
        } catch (_: Exception) {
            0
        }
    }

    /** iptables 实际把 53 劫持到哪个端口。跟 DNS 端口不一致就是断网元凶。 */
    /** iptables 实际把 53 劫持到哪个端口。跟 DNS 端口不一致就是断网元凶。 */
    fun detectHijackPort(): Int = try {
        su(
            "iptables -t nat -S ADGUARD 2>/dev/null | " +
                "grep -m1 -e '--to-ports' | sed 's/.*--to-ports //' | sed 's/[^0-9]//g'",
            10,
        ).trim().toIntOrNull() ?: 0
    } catch (_: Exception) {
        0
    }

    /**
     * AGH 在不在跑。用模块自己那套扫 /proc 的办法，不依赖 ps（部分 ROM 的 ps 很残）。
     */
    fun aghRunning(): Boolean = try {
        // 之前多写了一层转义，实际发出去的是字面引号，文件名带引号必然打不开，
        // 这个函数恒为 false。现在整个命令里没有反斜杠，$p 正常展开。
        su(
            "for p in /proc/[0-9]*; do " +
                "grep -q '$BIN' \$p/cmdline 2>/dev/null && { echo yes; break; }; done",
            10,
        ).contains("yes")
    } catch (_: Exception) {
        false
    }

    fun boxRunning(): Boolean = try {
        su("pidof mihomo clash sing-box box >/dev/null 2>&1 && echo yes || echo no", 10).contains("yes")
    } catch (_: Exception) {
        false
    }

    // ---------------------------------------------------------------
    // 运维操作
    // ---------------------------------------------------------------

    /**
     * 重启 AGH。走模块自带的 restart.sh，它会：
     *   kill -> 等 iptables.sh 的守护循环拉起（最多 12s）-> 起不来就手动 nsenter 拉
     *   -> 同步 config.prop 的 redir_port
     * 整个流程是脱离执行的，App 不会被卡住，也不会误杀刚起来的进程。
     */
    fun restartAgh(): String {
        if (aghRunning().not()) {
            // 没在跑就直接拉，省掉 restart.sh 里那段 12 秒等待
            detached(startAghCmd(), MARKER)
        } else {
            detached("sh $RESTART agh", MARKER)
        }
        var up = false
        for (i in 0 until 30) {
            Thread.sleep(1000)
            if (aghRunning()) {
                up = true
                break
            }
        }
        val tail = try {
            su("tail -n 12 $MARKER 2>/dev/null", 8)
        } catch (_: Exception) {
            ""
        }
        return if (up) {
            "AGH 已重启${if (tail.isNotBlank()) "\n$tail" else ""}"
        } else {
            "AGH 没能起来。${if (tail.isNotBlank()) "\n$tail\n" else "\n"}" +
                "\n如果现在上不了网，点下面的「紧急恢复网络」，" +
                "它会把 53 端口的劫持撤掉让你先能上网（代价是暂时没有广告过滤）。"
        }
    }

    /**
     * 手动拉起 AGH 的命令串。
     *
     * 必须带 `-G 9000`：模块 20261111 的 iptables 是按「uid 0 gid 9000 放行」写的，
     * 不用 gid 9000 启动的话，AGH 自己的 DNS 查询会被劫持回它自己 -> DNS 自噬 -> 断网。
     * （这一段是从 service.sh / restart.sh 原样抄的，别改）
     */
    private fun startAghCmd(): String =
        "export SSL_CERT_DIR=/system/etc/security/cacerts/; " +
            "nsenter -G 9000 -t 1 $BIN --no-check-update " +
            "--crash-log $AGH_DIR/crash.log --logfile discard"

    /** 重启 box（代理）。 */
    fun restartBox(): String {
        detached("sh $RESTART box", MARKER)
        for (i in 0 until 20) {
            Thread.sleep(1000)
            if (boxRunning()) break
        }
        val tail = try {
            su("tail -n 12 $MARKER 2>/dev/null", 8)
        } catch (_: Exception) {
            ""
        }
        return if (boxRunning()) {
            "代理已重启${if (tail.isNotBlank()) "\n$tail" else ""}"
        } else {
            "代理没起来${if (tail.isNotBlank()) "：\n$tail" else "（未找到 box，可能没装 box 模块）"}"
        }
    }

    /**
     * 紧急恢复网络：把 53 端口的劫持全部撤掉。
     *
     * AGH 挂了但劫持还在时，手机所有 DNS 都会被送到一个没人监听的端口，
     * 表现就是「什么都打不开，只能重启手机」。这个直接解除劫持，网络立刻恢复，
     * 代价是暂时没有广告过滤。想恢复过滤，重新点「重启 AGH」即可。
     *
     * 这一段抄自模块 service.sh 里的 fail_open()。
     */
    fun restoreNetwork(): String {
        su(
            "iptables -w 2 -t nat -D OUTPUT -j ADGUARD 2>/dev/null; " +
                "iptables -w 2 -t nat -F ADGUARD 2>/dev/null; " +
                "ip6tables -w 2 -D OUTPUT -j ADGUARD6 2>/dev/null; " +
                "ip6tables -w 2 -F ADGUARD6 2>/dev/null; " +
                "echo done",
            15,
        )
        val hijack = detectHijackPort()
        return if (hijack == 0) {
            "已撤销 53 端口劫持，网络应该已经恢复（暂时没有广告过滤）。\n" +
                "想恢复过滤：点「重启 AGH」，它会重新应用 iptables 规则。"
        } else {
            "劫持规则还在（端口 $hijack），可能是 IPv6 链没清掉。再点一次试试。"
        }
    }

    /** 重新应用 iptables 劫持规则（恢复过滤用）。 */
    fun reapplyIptables(): String {
        detached("sh $IPTABLES_SH", MARKER)
        Thread.sleep(4000)
        val hijack = detectHijackPort()
        return if (hijack > 0) {
            "iptables 规则已重新应用，劫持端口 $hijack"
        } else {
            "没检测到劫持规则，可能 AGH 还没起来。先点「重启 AGH」。"
        }
    }

    /** 触发过滤规则更新。 */
    fun refreshFilters(): String = try {
        AghApi.post("/control/filtering/refresh", org.json.JSONObject().put("whitelist", false))
        "已触发规则更新"
    } catch (e: Exception) {
        "更新失败：${e.message?.take(120)}"
    }

    fun tailLog(lines: Int = 150): String = try {
        su("tail -n $lines $AGH_LOG 2>/dev/null || echo '(读不到日志)'", 15)
    } catch (e: Exception) {
        "读日志失败：${e.message}"
    }

    /** 一键自检：把排障需要的信息全拼成一段可以直接发出去的文本。 */
    fun diagnose(): String {
        val sb = StringBuilder()
        sb.appendLine("=== AGH 自检 ===")
        sb.appendLine("时间: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.CHINA).format(java.util.Date())}")
        sb.appendLine("root: ${if (hasRoot()) "有" else "没有"}")
        sb.appendLine("模块: ${if (moduleInstalled()) "已安装" else "未安装"}")
        sb.appendLine("AGH 进程: ${if (aghRunning()) "在跑" else "没跑"}")
        sb.appendLine("代理进程: ${if (boxRunning()) "在跑" else "没跑"}")
        val web = detectWebPort()
        val dns = detectDnsPort()
        val hij = detectHijackPort()
        sb.appendLine("网页端口: $web")
        sb.appendLine("DNS 端口: $dns")
        sb.appendLine("iptables 劫持端口: $hij")
        sb.appendLine("端口一致: ${if (dns == hij && dns != 0) "是" else "否 ← 不一致会断网"}")
        if (!aghRunning() && hij > 0) {
            sb.appendLine("⚠️ AGH 没在跑但劫持还在 —— 这就是断网的原因，用 App 里的「紧急恢复网络」")
        }
        sb.appendLine()
        sb.appendLine("--- 接口探测 ---")
        AghApi.port = web
        for (p in listOf(
            "/control/status", "/control/stats", "/control/filtering/status",
            "/control/querylog", "/control/dns_info", "/control/clients",
            "/control/rewrite/list", "/control/tls/status", "/control/access/list",
            "/control/dhcp/status", "/control/blocked_services/all",
        )) {
            val r = try {
                "OK (${AghApi.get(p).length} 字节)"
            } catch (e: Exception) {
                when (e) {
                    is ApiException -> "HTTP ${e.code}"
                    else -> e.message?.take(60) ?: "失败"
                }
            }
            sb.appendLine("$p -> $r")
        }
        sb.appendLine()
        sb.appendLine("--- 日志尾部 ---")
        sb.appendLine(tailLog(40))
        return sb.toString()
    }
}
