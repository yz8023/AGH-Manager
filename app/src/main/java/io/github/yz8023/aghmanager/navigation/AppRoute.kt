package io.github.yz8023.aghmanager.navigation

import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavKey

/** Destinations of the app navigation stack. */
@Serializable
sealed interface AppRoute : NavKey {
    @Serializable
    data object Main : AppRoute

    /** 常规设置：防护 / 日志 / 统计 / 缓存 / 规则更新 */
    @Serializable
    data object General : AppRoute

    /** DNS 设置：上游、拦截模式、缓存、DNSSEC */
    @Serializable
    data object Dns : AppRoute

    /** 客户端 */
    @Serializable
    data object Clients : AppRoute

    /** DNS 重写 */
    @Serializable
    data object Rewrite : AppRoute

    /** 访问控制 */
    @Serializable
    data object Access : AppRoute

    /** 加密设置（只读） */
    @Serializable
    data object Tls : AppRoute

    @Serializable
    data object AppSettings : AppRoute

    @Serializable
    data object Theme : AppRoute

    @Serializable
    data object NavTabs : AppRoute

    @Serializable
    data object HomeBackground : AppRoute

    @Serializable
    data object GlassIntensity : AppRoute

    @Serializable
    data object About : AppRoute

    @Serializable
    data object Licenses : AppRoute

    @Serializable
    data object Contributors : AppRoute
}
