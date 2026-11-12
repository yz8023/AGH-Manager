package io.github.yz8023.aghmanager.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zeroui.kit.theme.DarkMode
import com.zeroui.kit.theme.UiStyle
import io.github.yz8023.aghmanager.data.Prefs

/**
 * 界面风格的全局状态。
 *
 * 写在 composable 外面，改动会触发整个 ZeroTheme 重组 ——
 * 这正是 ZeroUI「一套代码两种设计语言」的开关所在。
 */
object UiStyleState {
    var style: UiStyle by mutableStateOf(Prefs.style)
    var dark: DarkMode by mutableStateOf(Prefs.darkMode)
    var monet: Boolean by mutableStateOf(Prefs.dynamicColor)
}
