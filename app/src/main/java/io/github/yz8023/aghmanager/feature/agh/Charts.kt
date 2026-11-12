package io.github.yz8023.aghmanager.feature.agh

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeroui.kit.components.Text
import com.zeroui.kit.theme.ZeroTheme

/**
 * 自绘的几个统计图形。
 *
 * 全部用 Canvas 画，不引第三方图表库 —— 一是包体（现在单 dex 2.4MB），
 * 二是第三方图表库的主题不跟 `ZeroTheme.colors` 走，Miuix / Material 两套皮肤会打架。
 */

/** 环形图：中间大字是百分比，下面一行是「拦截 / 总数」。 */
@Composable
fun RatioDonut(
    ratio: Float,
    centerText: String,
    subText: String,
    modifier: Modifier = Modifier,
    size: Dp = 104.dp,
) {
    val track = ZeroTheme.colors.contentMuted.copy(alpha = 0.16f)
    val filled = if (ratio >= 0.5f) ZeroTheme.colors.danger else ZeroTheme.colors.success
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val w = 10.dp.toPx()
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = w),
            )
            drawArc(
                brush = Brush.linearGradient(listOf(filled, filled.copy(alpha = 0.65f))),
                startAngle = -90f,
                sweepAngle = (ratio.coerceIn(0f, 1f) * 360f),
                useCenter = false,
                style = Stroke(width = w, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerText,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZeroTheme.colors.content,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subText,
                fontSize = 10.sp,
                color = ZeroTheme.colors.contentMuted,
            )
        }
    }
}

/**
 * 堆叠柱状图：每根柱子的总高是这一时段的 DNS 查询数，
 * 底部深色段是被拦截的。AGH 的 /control/stats 给的就是这两条等长时间序列。
 */
@Composable
fun QueryBars(
    total: List<Long>,
    blocked: List<Long>,
    modifier: Modifier = Modifier,
    height: Dp = 132.dp,
) {
    if (total.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text(
                text = "暂无数据",
                fontSize = 12.sp,
                color = ZeroTheme.colors.contentMuted,
            )
        }
        return
    }
    val barColor = ZeroTheme.colors.accent
    val blockColor = ZeroTheme.colors.danger
    val grid = ZeroTheme.colors.contentMuted.copy(alpha = 0.14f)
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val n = total.size
        val max = total.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        val slot = size.width / n
        val barW = (slot * 0.56f).coerceAtMost(18.dp.toPx())
        val radius = (barW / 2f).coerceAtMost(4.dp.toPx())

        // 三条横向网格线，让高度有个参照
        for (i in 1..3) {
            val y = size.height - size.height * (i / 4f)
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }

        for (i in 0 until n) {
            val t = total[i].coerceAtLeast(0L)
            val b = blocked.getOrElse(i) { 0L }.coerceIn(0L, t)
            if (t == 0L) continue
            val h = (t.toFloat() / max) * size.height
            val bh = (b.toFloat() / max) * size.height
            val x = slot * i + (slot - barW) / 2f
            val yTop = size.height - h
            if (h > 0f) {
                drawRoundRect(
                    color = barColor.copy(alpha = 0.35f),
                    topLeft = Offset(x, yTop),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
            if (bh > 0f) {
                drawRoundRect(
                    color = blockColor,
                    topLeft = Offset(x, size.height - bh),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
        }
    }
}

/** 图表下面的图例。 */
@Composable
fun ChartLegend(items: List<Pair<String, Color>>) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(modifier = Modifier.size(10.dp)) {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(text = label, fontSize = 12.sp, color = ZeroTheme.colors.contentMuted)
            }
        }
    }
}

/**
 * 排行榜：左边的名字 + 右边按占比画的横条 + 次数。
 *
 * 比纯文字列表直观得多 —— 一眼能看出「就是这个域名占了绝大多数」。
 */
@Composable
fun RankBars(
    items: List<Pair<String, Long>>,
    modifier: Modifier = Modifier,
    barColor: Color = ZeroTheme.colors.accent,
) {
    if (items.isEmpty()) return
    val max = items.maxOf { it.second }.coerceAtLeast(1L)
    Column(modifier = modifier.fillMaxWidth()) {
        items.forEach { (name, count) ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        modifier = Modifier.weight(1f),
                        fontSize = 13.sp,
                        color = ZeroTheme.colors.content,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = count.toString(),
                        fontSize = 12.sp,
                        color = ZeroTheme.colors.contentMuted,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Canvas(modifier = Modifier.fillMaxWidth().height(6.dp)) {
                    val w = (count.toFloat() / max) * size.width
                    drawRoundRect(
                        color = barColor.copy(alpha = 0.18f),
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            listOf(barColor.copy(alpha = 0.55f), barColor),
                        ),
                        topLeft = Offset.Zero,
                        size = Size(w.coerceAtLeast(6.dp.toPx()), size.height),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                }
            }
        }
    }
}
