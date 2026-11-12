package io.github.yz8023.aghmanager.ui.nav

import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavKey

/**
 * 导航栏路由。
 *
 * 跟 ZeroUI 原版 AppRoot 完全一致的结构：密封接口 + @Serializable data object，
 * 交给 kit 的 ZeroNavHost 做页面栈管理（含预测性返回、页面转场动画）。
 *
 * Main 是底部标签页的宿主，其余都是它 push 出来的二级页。
 */
@Serializable
sealed interface Route : NavKey {

    @Serializable
    data object Main : Route

    @Serializable
    data object Dns : Route

    @Serializable
    data object Rewrite : Route

    @Serializable
    data object Clients : Route

    @Serializable
    data object Encryption : Route

    @Serializable
    data object System : Route

    @Serializable
    data object Appearance : Route

    @Serializable
    data object About : Route
}
