package io.github.yz8023.aghmanager.feature.agh

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeroui.kit.components.Text
import com.zeroui.kit.motion.LocalReducedMotion
import com.zeroui.kit.theme.ZeroTheme

/**
 * 自绘的几个统计图形。
 *
 * 全部用 Canvas 画，不引第三方图表库 —— 一是包体（现在单 dex 2.7MB），
 * 二是第三方图表库的主题不跟 `ZeroTheme.colors` 走，Miuix / Material 两套皮肤会打架。
 *
 * 每个图都带入场动画：环形图从 0 扫到目标角度、柱子从底部长起来、
 * 横条从 0 拉到目标宽度。数据变化时也会平滑过渡，不会硬跳。
 */

/** 全局动画开关：系统关了动画就一律直出最终值。 */
private fun animSpec(duration: Int = 900) =
    tween<Float>(durationMillis = duration, easing = FastOutSlowInEasing)

/** 环形图：中间大字是百分比，下面一行是「拦截 / 总数」。带扫入动画。 */
@Composable
fun RatioDonut(
    ratio: Float,
    centerText: String,
    subText: String,
    modifier: Modifier = Modifier,
    size: Dp = 104.dp,
) {
    val reduced = LocalReducedMotion.current
    val target = ratio.coerceIn(0f, 1f)
    var played by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { played = true }
    val sweep by animateFloatAsState(
        targetValue = if (played || reduced) target else 0f,
        animationSpec = animSpec(1_100),
        label = "donut",
    )
    val track = ZeroTheme.colors.contentMuted.copy(alpha = 0.16f)
    val filled = if (target >= 0.5f) ZeroTheme.colors.danger else ZeroTheme.colors.success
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
                brush = Brush.sweepGradient(listOf(filled.copy(alpha = 0.55f), filled)),
                startAngle = -90f,
                sweepAngle = sweep * 360f,
                useCenter = false,
                style = Stroke(width = w, cap = StrokeCap.Round),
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
 * 堆叠柱状图：每根柱子的总高是这一时段的 DNS 查询数，底部深色段是被拦截的。
 * 带「从底部长起来」的入场动画和逐根错开。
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
            Text(text = "暂无数据", fontSize = 12.sp, color = ZeroTheme.colors.contentMuted)
        }
        return
    }
    val reduced = LocalReducedMotion.current
    var played by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { played = true }
    val grow by animateFloatAsState(
        targetValue = if (played || reduced) 1f else 0f,
        animationSpec = animSpec(1_000),
        label = "bars",
    )
    val barColor = ZeroTheme.colors.accent
    val blockColor = ZeroTheme.colors.danger
    val grid = ZeroTheme.colors.contentMuted.copy(alpha = 0.14f)
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val n = total.size
        val max = total.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        val slot = size.width / n
        val barW = (slot * 0.56f).coerceAtMost(18.dp.toPx())
        val radius = (barW / 2f).coerceAtMost(4.dp.toPx())

        for (i in 1..3) {
            val y = size.height - size.height * (i / 4f)
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }

        for (i in 0 until n) {
            // 逐根错开：越靠后开始得越晚，形成从左到右的生长感
            val delay = (i.toFloat() / n.coerceAtLeast(1)) * 0.35f
            val local = ((grow - delay) / 0.65f).coerceIn(0f, 1f)
            if (local <= 0f) continue
            val eased = 1f - (1f - local) * (1f - local)
            val t = total[i].coerceAtLeast(0L)
            val b = blocked.getOrElse(i) { 0L }.coerceIn(0L, t)
            if (t == 0L) continue
            val h = (t.toFloat() / max) * size.height * eased
            val bh = (b.toFloat() / max) * size.height * eased
            val x = slot * i + (slot - barW) / 2f
            drawRoundRect(
                color = barColor.copy(alpha = 0.35f),
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(radius, radius),
            )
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

/** 迷你趋势线：一条平滑折线 + 渐变填充，放在状态卡里当背景。 */
@Composable
fun Sparkline(
    values: List<Long>,
    modifier: Modifier = Modifier,
    height: Dp = 34.dp,
    color: Color = ZeroTheme.colors.accent,
) {
    if (values.size < 2) return
    val reduced = LocalReducedMotion.current
    var played by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { played = true }
    val grow by animateFloatAsState(
        targetValue = if (played || reduced) 1f else 0f,
        animationSpec = tween(1_000, easing = LinearOutSlowInEasing),
        label = "spark",
    )
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val max = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        val step = size.width / (values.size - 1)
        val pts = values.mapIndexed { i, v ->
            Offset(i * step, size.height - (v.toFloat() / max) * (size.height - 4.dp.toPx()) - 2.dp.toPx())
        }
        val shown = (pts.size * grow).toInt().coerceAtLeast(2).coerceAtMost(pts.size)
        if (shown < 2) return@Canvas
        val line = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until shown) {
                val prev = pts[i - 1]
                val cur = pts[i]
                cubicTo(
                    (prev.x + cur.x) / 2f, prev.y,
                    (prev.x + cur.x) / 2f, cur.y,
                    cur.x, cur.y,
                )
            }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(pts[shown - 1].x, size.height)
            lineTo(pts[0].x, size.height)
            close()
        }
        drawPath(
            fill,
            Brush.verticalGradient(
                listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f)),
            ),
        )
        drawPath(
            line,
            color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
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
 * 横条带宽度动画，数据刷新时会平滑过渡。
 */
@Composable
fun RankBars(
    items: List<Pair<String, Long>>,
    modifier: Modifier = Modifier,
    barColor: Color = ZeroTheme.colors.accent,
    barColors: List<Color> = emptyList(),
) {
    if (items.isEmpty()) return
    val max = items.maxOf { it.second }.coerceAtLeast(1L)
    val reduced = LocalReducedMotion.current
    var played by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { played = true }
    val grow by animateFloatAsState(
        targetValue = if (played || reduced) 1f else 0f,
        animationSpec = animSpec(900),
        label = "rank",
    )
    Column(modifier = modifier.fillMaxWidth()) {
        items.forEachIndexed { index, (name, count) ->
            val hue = if (barColors.isEmpty()) barColor else barColors[index % barColors.size]
            val delay = (index * 0.06f).coerceAtMost(0.4f)
            val local = ((grow - delay) / 0.6f).coerceIn(0f, 1f)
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
                val w = (count.toFloat() / max) * local
                Canvas(modifier = Modifier.fillMaxWidth().height(6.dp)) {
                    drawRoundRect(
                        color = hue.copy(alpha = 0.16f),
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            listOf(hue.copy(alpha = 0.55f), hue),
                        ),
                        topLeft = Offset.Zero,
                        size = Size((size.width * w).coerceAtLeast(0f), size.height),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                }
            }
        }
    }
}
