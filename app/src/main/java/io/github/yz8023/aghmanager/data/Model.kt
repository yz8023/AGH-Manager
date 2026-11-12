package io.github.yz8023.aghmanager.data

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
        fun parse(o: JSONObject) = StatusInfo(
            version = o.s("version"),
            running = o.b("running", true),
            dnsAddress = o.s("dns_address"),
            dnsPort = o.i("dns_port"),
            httpPort = o.i("http_port"),
            protectionEnabled = o.b("protection_enabled"),
            dhcpAvailable = o.b("dhcp_available"),
            language = o.s("language"),
        )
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
                val name = e.s("domain").ifBlank { e.s("client") }
                    .ifBlank { e.s("upstream") }.ifBlank { e.s("ip") }
                if (name.isBlank()) null else name to e.l("count", e.l("responses", e.l("time")))
            }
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
        )
    }
}

/** GET /control/querylog 里的一条 */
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
                elapsed = o.s("elapsed"),
                rule = (0 until (rules?.length() ?: 0))
                    .mapNotNull { rules?.optJSONObject(it)?.s("text") }
                    .filter { it.isNotBlank() }
                    .joinToString(" | "),
            )
        }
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
        fun parse(o: JSONObject) = FilterItem(
            id = o.l("id"),
            url = o.s("url"),
            name = o.s("name"),
            enabled = o.b("enabled"),
            whitelist = o.b("whitelist"),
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
) {
    companion object {
        fun parse(o: JSONObject) = DnsInfo(
            upstreamDns = o.strList("upstream_dns"),
            bootstrapDns = o.strList("bootstrap_dns"),
            protectionEnabled = o.b("protection_enabled", true),
            rateLimit = o.i("rate_limit"),
            blockingMode = o.s("blocking_mode"),
            blockingIpv4 = o.s("blocking_ipv4"),
            blockingIpv6 = o.s("blocking_ipv6"),
            blockedResponseTtl = o.i("blocked_response_ttl"),
            ednsCsEnabled = o.b("edns_cs_enabled"),
            dnssecEnabled = o.b("dnssec_enabled"),
            disableIpv6 = o.b("disable_ipv6"),
            upstreamMode = o.s("upstream_mode"),
            cacheSize = o.l("cache_size"),
            cacheTtlMin = o.i("cache_ttl_min"),
            cacheTtlMax = o.i("cache_ttl_max"),
            cacheOptimistic = o.b("cache_optimistic"),
            resolveClients = o.b("resolve_clients", true),
            usePrivatePtrResolvers = o.b("use_private_ptr_resolvers"),
            localPtrUpstreams = o.strList("local_ptr_upstreams"),
        )

        /** 提交给 POST /control/dns_config 的完整对象（这个接口是全量覆盖）。 */
        fun bodyOf(info: DnsInfo) = JSONObject().apply {
            put("upstream_dns", JSONArray(info.upstreamDns))
            put("bootstrap_dns", JSONArray(info.bootstrapDns))
            put("protection_enabled", info.protectionEnabled)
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
        }
    }
}

/** GET /control/querylog/config */
data class LogConfig(
    val enabled: Boolean = true,
    val anonymizeClientIp: Boolean = false,
    val intervalDays: Int = 0,
) {
    companion object {
        fun parse(o: JSONObject) = LogConfig(
            enabled = o.b("enabled", true),
            anonymizeClientIp = o.b("anonymize_client_ip"),
            intervalDays = o.i("interval"),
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
