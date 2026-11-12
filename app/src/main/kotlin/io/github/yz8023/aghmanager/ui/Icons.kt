package io.github.yz8023.aghmanager.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 自己画的一套图标。
 *
 * 没有引 material-icons-extended（那玩意儿会把 dex 撑大好几 MB），
 * material-icons-core 里又没我需要的几个，所以全部手搓。
 * 只用 moveTo/lineTo/quadraticTo/close —— 都是稳定 API，不碰 PathParser。
 */
private fun ic(name: String, draw: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(fill = SolidColor(Color.White), pathBuilder = draw).build()

/** 仪表盘：四宫格 */
val IconDashboard = ic("dashboard") {
    moveTo(4f, 4f); lineTo(10.5f, 4f); lineTo(10.5f, 10.5f); lineTo(4f, 10.5f); close()
    moveTo(13.5f, 4f); lineTo(20f, 4f); lineTo(20f, 10.5f); lineTo(13.5f, 10.5f); close()
    moveTo(4f, 13.5f); lineTo(10.5f, 13.5f); lineTo(10.5f, 20f); lineTo(4f, 20f); close()
    moveTo(13.5f, 13.5f); lineTo(20f, 13.5f); lineTo(20f, 20f); lineTo(13.5f, 20f); close()
}

/** 查询日志：列表 */
val IconList = ic("list") {
    moveTo(4f, 6f); lineTo(6f, 6f); lineTo(6f, 8f); lineTo(4f, 8f); close()
    moveTo(4f, 11f); lineTo(6f, 11f); lineTo(6f, 13f); lineTo(4f, 13f); close()
    moveTo(4f, 16f); lineTo(6f, 16f); lineTo(6f, 18f); lineTo(4f, 18f); close()
    moveTo(9f, 6f); lineTo(20f, 6f); lineTo(20f, 8f); lineTo(9f, 8f); close()
    moveTo(9f, 11f); lineTo(20f, 11f); lineTo(20f, 13f); lineTo(9f, 13f); close()
    moveTo(9f, 16f); lineTo(20f, 16f); lineTo(20f, 18f); lineTo(9f, 18f); close()
}

/** 过滤：漏斗 */
val IconFilter = ic("filter") {
    moveTo(3f, 5f); lineTo(21f, 5f); lineTo(14f, 13f); lineTo(14f, 20f); lineTo(10f, 20f); lineTo(10f, 13f); close()
}

/** DNS：两条服务器横梁 + 连接 */
val IconDns = ic("dns") {
    moveTo(3f, 4.5f); lineTo(21f, 4.5f); lineTo(21f, 7.5f); lineTo(3f, 7.5f); close()
    moveTo(3f, 16.5f); lineTo(21f, 16.5f); lineTo(21f, 19.5f); lineTo(3f, 19.5f); close()
    moveTo(6.5f, 7.5f); lineTo(8.5f, 7.5f); lineTo(8.5f, 16.5f); lineTo(6.5f, 16.5f); close()
    moveTo(15.5f, 7.5f); lineTo(17.5f, 7.5f); lineTo(17.5f, 16.5f); lineTo(15.5f, 16.5f); close()
}

/** 重写：上下两个反向箭头 */
val IconSwap = ic("swap") {
    moveTo(4f, 6f); lineTo(13f, 6f); lineTo(13f, 3f); lineTo(19.5f, 7.5f)
    lineTo(13f, 12f); lineTo(13f, 9f); lineTo(4f, 9f); close()
    moveTo(20f, 18f); lineTo(11f, 18f); lineTo(11f, 21f); lineTo(4.5f, 16.5f)
    lineTo(11f, 12f); lineTo(11f, 15f); lineTo(20f, 15f); close()
}

/** 客户端：人 */
val IconPeople = ic("people") {
    moveTo(15.4f, 8f); lineTo(14.4f, 10.4f); lineTo(12f, 11.4f); lineTo(9.6f, 10.4f)
    lineTo(8.6f, 8f); lineTo(9.6f, 5.6f); lineTo(12f, 4.6f); lineTo(14.4f, 5.6f); close()
    moveTo(3.5f, 21f); lineTo(6.5f, 16.2f); lineTo(17.5f, 16.2f); lineTo(20.5f, 21f); close()
}

/** 加密：锁 */
val IconLock = ic("lock") {
    moveTo(8f, 10f); lineTo(8f, 8.2f); lineTo(8.9f, 6.3f); lineTo(10.5f, 5.3f)
    lineTo(13.5f, 5.3f); lineTo(15.1f, 6.3f); lineTo(16f, 8.2f); lineTo(16f, 10f); close()
    moveTo(6f, 10f); lineTo(18f, 10f); lineTo(18f, 20f); lineTo(6f, 20f); close()
}

/** 系统：滑杆 */
val IconTune = ic("tune") {
    moveTo(3f, 6.5f); lineTo(21f, 6.5f); lineTo(21f, 8.5f); lineTo(3f, 8.5f); close()
    moveTo(3f, 15.5f); lineTo(21f, 15.5f); lineTo(21f, 17.5f); lineTo(3f, 17.5f); close()
    moveTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 11f); lineTo(9f, 11f); close()
    moveTo(6f, 13f); lineTo(12f, 13f); lineTo(12f, 20f); lineTo(6f, 20f); close()
}

/** 外观：圆 */
val IconPalette = ic("palette") {
    moveTo(12f, 3f); lineTo(15.8f, 5f); lineTo(18f, 8.8f); lineTo(18f, 15.2f)
    lineTo(15.8f, 19f); lineTo(12f, 21f); lineTo(8.2f, 19f); lineTo(6f, 15.2f)
    lineTo(6f, 8.8f); lineTo(8.2f, 5f); close()
}

/** 刷新 */
val IconRefresh = ic("refresh") {
    moveTo(12f, 4f); lineTo(16f, 8f); lineTo(13.5f, 8f)
    lineTo(13.5f, 12.5f); lineTo(9f, 12.5f); lineTo(9f, 8f); lineTo(6.5f, 8f); close()
    moveTo(12f, 20f); lineTo(8f, 16f); lineTo(10.5f, 16f)
    lineTo(10.5f, 11.5f); lineTo(15f, 11.5f); lineTo(15f, 16f); lineTo(17.5f, 16f); close()
}

/** 加号 */
val IconAdd = ic("add") {
    moveTo(11f, 4f); lineTo(13f, 4f); lineTo(13f, 11f); lineTo(20f, 11f)
    lineTo(20f, 13f); lineTo(13f, 13f); lineTo(13f, 20f); lineTo(11f, 20f)
    lineTo(11f, 13f); lineTo(4f, 13f); lineTo(4f, 11f); lineTo(11f, 11f); close()
}

/** 删除/减号 */
val IconRemove = ic("remove") {
    moveTo(4f, 11f); lineTo(20f, 11f); lineTo(20f, 13f); lineTo(4f, 13f); close()
}
