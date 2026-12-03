package io.github.yz8023.aghmanager.data

import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONObject

/** GET /control/status */
data class StatusInfo(
    val version: String = "",
    val running: Boolean = false,
    val dnsAddress: String = "",
    val dnsPort: Int = 0,
    val httpPort: Int = 0,
    val protectionEnabled: Boolean = false,
    val dhcpAvailable: Boolean = false,
    val language: String = "",
) {
    companion object {
        fun parse(o: JSONObject): StatusInfo {
            // 实机核对（AGH v0.107.57）：字段是 dns_addresses 数组，不是 dns_address。
            // 旧代码只读 dns_address，首页监听地址永远是空的。两个都读，数组优先。
            val addrs = o.optJSONArray("dns_addresses")
            val firstAddr = (0 until (addrs?.length() ?: 0))
                .mapNotNull { addrs?.optString(it)?.takeIf { s -> s.isNotBlank() } }
                .firstOrNull()
            val dnsAddr = firstAddr ?: o.s("dns_address")
            // dns_addresses[0] 形如 "127.0.0.1:15353"，拆出 host 供首页展示
            val host = dnsAddr.substringBeforeLast(":").takeIf { it.isNotBlank() } ?: dnsAddr
            return StatusInfo(
                version = o.s("version"),
                running = o.b("running", true),
                dnsAddress = host,
                dnsPort = o.i("dns_port").takeIf { it > 0 }
                    ?: dnsAddr.substringAfterLast(":", "").toIntOrNull() ?: 0,
                httpPort = o.i("http_port"),
                protectionEnabled = o.b("protection_enabled"),
                dhcpAvailable = o.b("dhcp_available"),
                language = o.s("language"),
            )
        }
    }
}

/** GET /control/stats */
data class StatsInfo(
    val numDnsQueries: Long = 0,
    val numBlockedFiltering: Long = 0,
    val numReplacedSafebrowsing: Long = 0,
    val numReplacedParental: Long = 0,
    val avgProcessingTime: Double = 0.0,
    val timeUnits: String = "ms",
    val dnsQueries: List<Long> = emptyList(),
    val blockedFiltering: List<Long> = emptyList(),
    val topQueriedDomains: List<Pair<String, Long>> = emptyList(),
    val topBlockedDomains: List<Pair<String, Long>> = emptyList(),
    val topClients: List<Pair<String, Long>> = emptyList(),
    val topUpstreams: List<Pair<String, Long>> = emptyList(),
    val queryTypes: List<Pair<String, Long>> = emptyList(),
) {
    val blockedRatio: Float
        get() = if (numDnsQueries == 0L) 0f else numBlockedFiltering.toFloat() / numDnsQueries

    companion object {
        private fun longs(o: JSONObject, key: String): List<Long> {
            val a = o.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).map { a.optLong(it) }
        }

        private fun pairs(o: JSONObject, key: String): List<Pair<String, Long>> {
            val a = o.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).mapNotNull { i ->
                val e = a.optJSONObject(i) ?: return@mapNotNull null
                // 实机格式（v0.107.57）：单键映射 {"example.com": 3}，不是
                // {"domain": "...", "count": 3}。旧代码只认后者，排行永远是空的。
                // 两种都认：先试单键映射，再试具名字段。
                val names = e.names()
                if (names != null && names.length() == 1) {
                    val k = names.optString(0)
                    val v = e.opt(k)
                    val num = when (v) {
                        is Number -> v.toLong()
                        is String -> v.toLongOrNull()
                        else -> null
                    }
                    if (k.isNotBlank() && num != null) return@mapNotNull k to num
                }
                val name = e.s("domain").ifBlank { e.s("client") }
                    .ifBlank { e.s("upstream") }.ifBlank { e.s("ip") }
                if (name.isBlank()) null else name to e.l("count", e.l("responses", e.l("time")))
            }
        }

        /** query_types 是对象映射 {"A": 123}；老版本可能给数组，两种都认。 */
        private fun typeCounts(o: JSONObject, key: String): List<Pair<String, Long>> {
            val obj = o.optJSONObject(key) ?: return pairs(o, key)
            val names = obj.names() ?: return emptyList()
            val out = mutableListOf<Pair<String, Long>>()
            for (i in 0 until names.length()) {
                val k = names.optString(i)
                val v = obj.opt(k)
                val num = when (v) {
                    is Number -> v.toLong()
                    is String -> v.toLongOrNull()
                    else -> null
                }
                if (k.isNotBlank() && num != null) out += k to num
            }
            return out.sortedByDescending { it.second }
        }

        fun parse(o: JSONObject) = StatsInfo(
            numDnsQueries = o.l("num_dns_queries"),
            numBlockedFiltering = o.l("num_blocked_filtering"),
            numReplacedSafebrowsing = o.l("num_replaced_safebrowsing"),
            numReplacedParental = o.l("num_replaced_parental"),
            avgProcessingTime = o.d("avg_processing_time"),
            timeUnits = o.s("time_units", "ms"),
            dnsQueries = longs(o, "dns_queries"),
            blockedFiltering = longs(o, "blocked_filtering"),
            topQueriedDomains = pairs(o, "top_queried_domains"),
            topBlockedDomains = pairs(o, "top_blocked_domains"),
            topClients = pairs(o, "top_clients"),
            topUpstreams = pairs(o, "top_upstreams_responses"),
            queryTypes = typeCounts(o, "query_types"),
        )
    }
}

/** GET /control/querylog 里的一条 */
/** ISO-8601 → 设备本地 HH:mm:ss；解析不了的格式原样截短，绝不崩。 */
private fun shortLocalTime(raw: String): String {
    if (raw.isBlank()) return ""
    val t = raw.indexOf('T')
    if (t < 0) {
        val sp = raw.indexOf(' ')
        return if (sp >= 0 && raw.length >= sp + 9) raw.substring(sp + 1, sp + 9) else raw.take(8)
    }
    val body = raw.substring(t + 1)
    if (body.length < 8) return body
    var h = body.substring(0, 2).toIntOrNull() ?: return body.take(8)
    var m = body.substring(3, 5).toIntOrNull() ?: return body.take(8)
    val sSec = body.substring(6, 8).toIntOrNull() ?: return body.take(8)
    // 时区后缀：Z = UTC；±HH:MM；没有后缀按本地时间处理（AGH 与设备同机）
    var srcOffMin: Int? = null
    if (body.length > 8) {
        when (body[8]) {
            'Z', 'z' -> srcOffMin = 0
            '+', '-' -> if (body.length >= 11) {
                val sign = if (body[8] == '-') -1 else 1
                val oh = body.substring(9, 11).toIntOrNull()
                val om = if (body.length >= 14) body.substring(12, 14).toIntOrNull() else null
                if (oh != null) srcOffMin = sign * (oh * 60 + (om ?: 0))
            }
        }
    }
    if (srcOffMin != null) {
        val devOffMin = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
        var total = h * 3600 + m * 60 + sSec + (devOffMin - srcOffMin) * 60
        total = ((total % 86400) + 86400) % 86400
        h = total / 3600
        m = (total % 3600) / 60
    }
    return "%02d:%02d:%02d".format(h, m, sSec)
}

data class QueryLogEntry(
    val time: String = "",
    val domain: String = "",
    val qType: String = "",
    val client: String = "",
    val clientProto: String = "",
    val status: String = "",
    val reason: String = "",
    val answer: String = "",
    val upstream: String = "",
    val elapsed: String = "",
    val rule: String = "",
) {
    /**
     * 这条请求是不是被拦了。
     *
     * ⚠️ 不能用 `reason.contains("Filtered")` —— 放行时的原因字段是
     * `NotFilteredNotFound`，它里面就含 "Filtered"，于是**每一条都会显示成已拦截**。
     * AGH 的拦截原因一律以 `Filtered` 开头（FilteredBlackList / FilteredSafeBrowsing /
     * FilteredParental / FilteredInvalid / FilteredBlockedService），
     * 放行原因一律以 `NotFiltered` 开头（NotFilteredNotFound / NotFilteredWhiteList /
     * NotFilteredError …）。所以判断前缀就够了，而且必须区分大小写。
     */
    val blocked: Boolean get() = reason.startsWith("Filtered")

    /**
     * 列表卡片直接显示的时间（本地 HH:mm:ss）。
     * AGH 的 time 是 ISO-8601 带时区（如 2018-11-26T00:02:41+03:00），
     * minSdk 24 用不了 java.time，手写换算成设备本地时间。
     */
    val displayTime: String get() = shortLocalTime(time)

    companion object {
        fun parse(o: JSONObject): QueryLogEntry {
            val q = o.optJSONObject("question")
            val rules = o.optJSONArray("rules")
            return QueryLogEntry(
                time = o.s("time"),
                domain = q?.s("name").orEmpty(),
                qType = q?.s("type").orEmpty(),
                client = o.s("client"),
                clientProto = o.s("client_proto"),
                status = o.s("status"),
                reason = o.s("reason"),
                answer = o.optJSONArray("answer")?.objects()
                    ?.joinToString("\n") { a -> a.s("value") }
                    .orEmpty(),
                upstream = o.s("upstream"),
                // 实机字段是 elapsedMs（字符串毫秒），不是 elapsed；rule 是字符串，
                // rules 数组只是补充。两个都读。
                elapsed = o.s("elapsedMs").ifBlank { o.s("elapsed") },
                rule = o.s("rule").ifBlank {
                    (0 until (rules?.length() ?: 0))
                        .mapNotNull { rules?.optJSONObject(it)?.s("text") }
                        .filter { it.isNotBlank() }
                        .joinToString(" | ")
                },
            )
        }
    }
}

/** GET /control/safesearch/status —— 安全搜索总开关 + 按引擎细则。 */
data class SafeSearchConfig(
    val enabled: Boolean = false,
    val google: Boolean = true,
    val youtube: Boolean = true,
    val bing: Boolean = true,
    val duckduckgo: Boolean = true,
    val yandex: Boolean = true,
    val ecosia: Boolean = true,
    val pixabay: Boolean = true,
) {
    companion object {
        fun parse(o: JSONObject) = SafeSearchConfig(
            enabled = o.b("enabled"),
            google = o.b("google", true),
            youtube = o.b("youtube", true),
            bing = o.b("bing", true),
            duckduckgo = o.b("duckduckgo", true),
            yandex = o.b("yandex", true),
            ecosia = o.b("ecosia", true),
            pixabay = o.b("pixabay", true),
        )
    }
}

/** /control/filtering/status 里的一条订阅列表 */
data class FilterItem(
    val id: Long = 0,
    val url: String = "",
    val name: String = "",
    val enabled: Boolean = false,
    val whitelist: Boolean = false,
    val rulesCount: Int = 0,
    val lastUpdated: String = "",
) {
    companion object {
        /**
         * @param asWhitelist 数组本身是 whitelist_filters 时强制置 true ——
         * 实机这个数组里的条目没有 "whitelist" 字段，只靠字段读会全部落到黑名单组。
         */
        fun parse(o: JSONObject, asWhitelist: Boolean = false) = FilterItem(
            id = o.l("id"),
            url = o.s("url"),
            name = o.s("name"),
            enabled = o.b("enabled"),
            whitelist = asWhitelist || o.b("whitelist"),
            rulesCount = o.i("rules_count"),
            lastUpdated = o.s("last_updated"),
        )
    }
}

/** /control/clients 里的一个客户端 */
data class ClientItem(
    val name: String = "",
    val ids: List<String> = emptyList(),
    val useGlobalSettings: Boolean = true,
    val filteringEnabled: Boolean = false,
    val parentalEnabled: Boolean = false,
    val safeBrowsingEnabled: Boolean = false,
    val upstreams: List<String> = emptyList(),
    val ignoreQueryLog: Boolean = false,
) {
    companion object {
        fun parse(o: JSONObject) = ClientItem(
            name = o.s("name"),
            ids = o.strList("ids"),
            useGlobalSettings = o.b("use_global_settings", true),
            filteringEnabled = o.b("filtering_enabled"),
            parentalEnabled = o.b("parental_enabled"),
            safeBrowsingEnabled = o.b("safebrowsing_enabled"),
            upstreams = o.strList("upstreams"),
            ignoreQueryLog = o.b("ignore_querylog"),
        )
    }
}

/** /control/rewrite/list 里的一条 DNS 重写 */
data class RewriteItem(
    val domain: String = "",
    val answer: String = "",
) {
    companion object {
        fun parse(o: JSONObject) = RewriteItem(o.s("domain"), o.s("answer"))
    }
}

/** GET /control/dns_info */
data class DnsInfo(
    val upstreamDns: List<String> = emptyList(),
    val bootstrapDns: List<String> = emptyList(),
    val protectionEnabled: Boolean = true,
    val rateLimit: Int = 0,
    val blockingMode: String = "",
    val blockingIpv4: String = "",
    val blockingIpv6: String = "",
    val blockedResponseTtl: Int = 0,
    val ednsCsEnabled: Boolean = false,
    val dnssecEnabled: Boolean = false,
    val disableIpv6: Boolean = false,
    val upstreamMode: String = "",
    val cacheSize: Long = 0,
    val cacheTtlMin: Int = 0,
    val cacheTtlMax: Int = 0,
    val cacheOptimistic: Boolean = false,
    val resolveClients: Boolean = true,
    val usePrivatePtrResolvers: Boolean = false,
    val localPtrUpstreams: List<String> = emptyList(),
    // 下面这些是实机 dns_info 里有、旧代码没存的字段。保存时原样回写，
    // 避免「全量覆盖」型接口把它们清成零值（限速子网长度、上游超时等）。
    val fallbackDns: List<String> = emptyList(),
    val upstreamDnsFile: String = "",
    val upstreamTimeout: Int = 0,
    val ratelimitSubnetLenIpv4: Int = 0,
    val ratelimitSubnetLenIpv6: Int = 0,
    val ratelimitWhitelist: List<String> = emptyList(),
    val ednsCsUseCustom: Boolean = false,
    val ednsCsCustomIp: String = "",
) {
    companion object {
        fun parse(o: JSONObject): DnsInfo {
            // 实机字段是 ratelimit（无下划线），不是 rate_limit。旧代码读 rate_limit
            // 永远是 0，保存时又把 rate_limit 发回去，AGH 直接忽略 —— 改了也不生效。
            val rate = if (o.has("ratelimit")) o.i("ratelimit") else o.i("rate_limit")
            // 实机 upstream_mode：load_balance 在 API 里是空字符串 ""，
            // 归一化成 load_balance，设置页才能选中对应选项。
            val modeRaw = o.s("upstream_mode")
            val mode = if (modeRaw.isBlank()) "load_balance" else modeRaw
            return DnsInfo(
                upstreamDns = o.strList("upstream_dns"),
                bootstrapDns = o.strList("bootstrap_dns"),
                protectionEnabled = o.b("protection_enabled", true),
                rateLimit = rate,
                blockingMode = o.s("blocking_mode"),
                blockingIpv4 = o.s("blocking_ipv4"),
                blockingIpv6 = o.s("blocking_ipv6"),
                blockedResponseTtl = o.i("blocked_response_ttl"),
                ednsCsEnabled = o.b("edns_cs_enabled"),
                dnssecEnabled = o.b("dnssec_enabled"),
                disableIpv6 = o.b("disable_ipv6"),
                upstreamMode = mode,
                cacheSize = o.l("cache_size"),
                cacheTtlMin = o.i("cache_ttl_min"),
                cacheTtlMax = o.i("cache_ttl_max"),
                cacheOptimistic = o.b("cache_optimistic"),
                resolveClients = o.b("resolve_clients", true),
                usePrivatePtrResolvers = o.b("use_private_ptr_resolvers"),
                localPtrUpstreams = o.strList("local_ptr_upstreams"),
                fallbackDns = o.strList("fallback_dns"),
                upstreamDnsFile = o.s("upstream_dns_file"),
                upstreamTimeout = o.i("upstream_timeout"),
                ratelimitSubnetLenIpv4 = o.i("ratelimit_subnet_len_ipv4"),
                ratelimitSubnetLenIpv6 = o.i("ratelimit_subnet_len_ipv6"),
                ratelimitWhitelist = o.strList("ratelimit_whitelist"),
                ednsCsUseCustom = o.b("edns_cs_use_custom"),
                ednsCsCustomIp = o.s("edns_cs_custom_ip"),
            )
        }

        /** 提交给 POST /control/dns_config 的完整对象。 */
        fun bodyOf(info: DnsInfo) = JSONObject().apply {
            put("upstream_dns", JSONArray(info.upstreamDns))
            put("bootstrap_dns", JSONArray(info.bootstrapDns))
            put("protection_enabled", info.protectionEnabled)
            // 正确键名是 ratelimit；同时带上 rate_limit 兼容魔改版（多余字段会被忽略）
            put("ratelimit", info.rateLimit)
            put("rate_limit", info.rateLimit)
            put("blocking_mode", info.blockingMode)
            put("blocking_ipv4", info.blockingIpv4)
            put("blocking_ipv6", info.blockingIpv6)
            put("blocked_response_ttl", info.blockedResponseTtl)
            put("edns_cs_enabled", info.ednsCsEnabled)
            put("dnssec_enabled", info.dnssecEnabled)
            put("disable_ipv6", info.disableIpv6)
            put("upstream_mode", info.upstreamMode)
            put("cache_size", info.cacheSize)
            put("cache_ttl_min", info.cacheTtlMin)
            put("cache_ttl_max", info.cacheTtlMax)
            put("cache_optimistic", info.cacheOptimistic)
            put("resolve_clients", info.resolveClients)
            put("use_private_ptr_resolvers", info.usePrivatePtrResolvers)
            put("local_ptr_upstreams", JSONArray(info.localPtrUpstreams))
            put("fallback_dns", JSONArray(info.fallbackDns))
            put("upstream_dns_file", info.upstreamDnsFile)
            put("upstream_timeout", info.upstreamTimeout)
            put("ratelimit_subnet_len_ipv4", info.ratelimitSubnetLenIpv4)
            put("ratelimit_subnet_len_ipv6", info.ratelimitSubnetLenIpv6)
            put("ratelimit_whitelist", JSONArray(info.ratelimitWhitelist))
            put("edns_cs_use_custom", info.ednsCsUseCustom)
            put("edns_cs_custom_ip", info.ednsCsCustomIp)
        }
    }
}

/** GET /control/querylog/config */
data class LogConfig(
    val enabled: Boolean = true,
    val anonymizeClientIp: Boolean = false,
    /** 实机 interval 是毫秒数（Long，如 90 天 = 7776000000），不是天数。原样存、原样回写。 */
    val intervalRaw: Long = 0L,
) {
    companion object {
        fun parse(o: JSONObject) = LogConfig(
            enabled = o.b("enabled", true),
            anonymizeClientIp = o.b("anonymize_client_ip"),
            intervalRaw = o.l("interval"),
        )
    }
}

/** GET /control/access/list */
data class AccessInfo(
    val allowedClients: List<String> = emptyList(),
    val disallowedClients: List<String> = emptyList(),
    val blockedHosts: List<String> = emptyList(),
) {
    companion object {
        fun parse(o: JSONObject) = AccessInfo(
            allowedClients = o.strList("allowed_clients"),
            disallowedClients = o.strList("disallowed_clients"),
            blockedHosts = o.strList("blocked_hosts"),
        )

        fun bodyOf(a: AccessInfo) = JSONObject().apply {
            put("allowed_clients", JSONArray(a.allowedClients))
            put("disallowed_clients", JSONArray(a.disallowedClients))
            put("blocked_hosts", JSONArray(a.blockedHosts))
        }
    }
}

/** 查询日志里对某个域名能做的三种操作。 */
enum class DomainAction { BLOCK, UNBLOCK, ALLOW }
