package io.github.yz8023.aghmanager.feature.agh

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.zeroui.kit.components.Text
import com.zeroui.kit.motion.LocalReducedMotion
import com.zeroui.kit.theme.ZeroTheme
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * 这一版补的动效基础件。
 *
 * 全部用 Compose 自带的动画 API 写，不引第三方库；
 * 并且统一尊重 `LocalReducedMotion`（系统关了动画就一律直出）。
 */

/**
 * 列表项进场：淡入 + 轻微上移，按顺序错开。
 *
 * 只给前 [staggerLimit] 项做 —— 长列表滚到后面还在逐条弹会很烦，
 * 而且 LazyColumn 复用 item 时动画会反复重播。
 */
fun Modifier.itemEntrance(index: Int, staggerLimit: Int = 12): Modifier = composed {
    if (LocalReducedMotion.current || index >= staggerLimit) return@composed this
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val density = LocalDensity.current
    val slidePx = remember(density) { with(density) { 14.dp.toPx() } }
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = 280,
            delayMillis = (index * 30).coerceAtMost(360),
            easing = FastOutSlowInEasing,
        ),
        label = "itemEntrance",
    )
    graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * slidePx
    }
}

/** 内容切换时的淡入淡出（筛选 Tab 切换用它，避免生硬跳变）。 */
fun Modifier.fadeSwap(): Modifier = composed {
    if (LocalReducedMotion.current) return@composed this
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "fadeSwap",
    )
    graphicsLayer { alpha = progress }
}

/**
 * 数字滚动。
 *
 * 统计数字从 0 跳到最终值，比直接刷出来有「正在算」的感觉。
 * 数值太大时用 [compact] 缩写成 1.2k / 3.4M，免得格子被撑破。
 */
@Composable
fun CountUpText(
    value: Long,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 24.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    color: androidx.compose.ui.graphics.Color = ZeroTheme.colors.content,
    suffix: String = "",
    compact: Boolean = false,
    grouped: Boolean = false,
) {
    val reduced = LocalReducedMotion.current
    val target = value.toFloat()
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = if (reduced) 0 else 800, easing = FastOutSlowInEasing),
        label = "countUp",
    )
    val shown = animated.toLong()
    val base = when {
        compact -> compactNumber(shown)
        grouped -> "%,d".format(shown)
        else -> shown.toString()
    }
    Text(
        text = base + suffix,
        modifier = modifier,
        fontSize = fontSize,
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
    )
}

/** 把大数字缩写成 12.3k / 4.5M。 */
internal fun compactNumber(n: Long): String = when {
    n < 1_000 -> n.toString()
    n < 1_000_000 -> {
        val v = n / 1000.0
        (if (v < 10) "%.1f".format(v) else "%.0f".format(v)) + "k"
    }
    else -> "%.1f".format(n / 1_000_000.0) + "M"
}

/**
 * 骨架屏的微光扫过效果。
 *
 * 首屏数据还没到的时候用，比一个转圈更能说明「这里马上会有内容」。
 */
@Composable
fun Modifier.shimmer(enabled: Boolean = true): Modifier = composed {
    if (!enabled || LocalReducedMotion.current) return@composed this
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_200, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerProgress",
    )
    val base = ZeroTheme.colors.contentMuted.copy(alpha = 0.10f)
    val highlight = ZeroTheme.colors.contentMuted.copy(alpha = 0.22f)
    drawWithContent {
        drawContent()
        val w = size.width
        val x = (progress * 2f - 1f) * w
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(base, highlight, base),
                start = Offset(x, 0f),
                end = Offset(x + w * 0.6f, size.height),
            ),
            blendMode = BlendMode.SrcAtop,
        )
    }
}

/** 骨架屏里的一根占位条。 */
@Composable
fun SkeletonBar(
    widthFraction: Float = 1f,
    height: Dp = 14.dp,
    modifier: Modifier = Modifier,
) {
    val color = ZeroTheme.colors.contentMuted.copy(alpha = 0.12f)
    Box(
        modifier = modifier
            .fillMaxWidth(widthFraction.coerceIn(0f, 1f))
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(color)
            .shimmer(),
    )
}
