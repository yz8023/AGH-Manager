package io.github.yz8023.aghmanager.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeroui.kit.components.AccentBanner
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.LoadingIndicator
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.data.ApiException

/** 把异常翻成人话。404 在这款魔改 AGH 上基本等于「没编译这个功能」。 */
fun errText(e: Throwable): String = when (e) {
    is ApiException -> if (e.code == 404) {
        "这个版本的 AGH 没有该功能（HTTP 404）"
    } else {
        "HTTP ${e.code}"
    }
    else -> e.message?.take(200) ?: "未知错误"
}

@Composable
fun LoadingBox(text: String = "加载中…") {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LoadingIndicator()
        Text(text = text, modifier = Modifier.padding(top = 12.dp), color = ZeroTheme.colors.contentMuted)
    }
}

@Composable
fun ErrorCard(message: String, onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        AccentBanner(text = message, danger = true)
        TextButton(text = "重试", onClick = onRetry, modifier = Modifier.padding(top = 12.dp))
    }
}

/** 顶部那条状态栏：显示最近一次操作的结果。 */
@Composable
fun MessageBar(message: String, onDismiss: () -> Unit) {
    if (message.isBlank()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentBanner(text = message, modifier = Modifier.weight(1f))
        TextButton(text = "关闭", onClick = onDismiss, modifier = Modifier.padding(start = 8.dp))
    }
}

/** 统计卡片：上面大数字，下面说明。 */
@Composable
fun StatTile(
    label: String,
    value: String,
    color: Color = ZeroTheme.colors.content,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Text(
            text = value,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = color,
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = ZeroTheme.colors.contentMuted,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** 极简柱状图（统计趋势）。数据点太多就只画最后 48 个。 */
@Composable
fun BarChart(values: List<Long>, color: Color) {
    val data = values.takeLast(48)
    if (data.isEmpty()) {
        Text(
            text = "暂无数据",
            fontSize = 12.sp,
            color = ZeroTheme.colors.contentMuted,
            modifier = Modifier.padding(4.dp),
        )
        return
    }
    val max = (data.maxOrNull() ?: 1L).coerceAtLeast(1L)
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp),
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        data.forEach { v ->
            val frac = (v.toFloat() / max.toFloat()).coerceIn(0.02f, 1f)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(frac)
                    .background(color, RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)),
            )
        }
    }
}

/** 一行「标题：值」，用于详情页。 */
@Composable
fun KeyValue(key: String, value: String, valueColor: Color = ZeroTheme.colors.content) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = key, fontSize = 13.sp, color = ZeroTheme.colors.contentMuted)
        Box(modifier = Modifier.padding(start = 12.dp).weight(1f), contentAlignment = Alignment.CenterEnd) {
            Text(text = value, fontSize = 13.sp, color = valueColor)
        }
    }
}

/** 小圆点：绿=正常，红=异常，灰=未知。 */
@Composable
fun StatusDot(ok: Boolean?, okText: String = "正常", badText: String = "异常") {
    val color = when (ok) {
        true -> ZeroTheme.colors.success
        false -> ZeroTheme.colors.danger
        null -> ZeroTheme.colors.outline
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(4.dp)),
        )
        Text(
            text = if (ok == true) okText else if (ok == false) badText else "未知",
            fontSize = 12.sp,
            color = ZeroTheme.colors.contentMuted,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}
