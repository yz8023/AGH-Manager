package io.github.yz8023.aghmanager.feature.agh

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.hypot
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.Icon
import com.zeroui.kit.components.Text
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import androidx.compose.ui.res.stringResource
import top.yukonga.miuix.kmp.basic.SnackbarHostState

/** 卡片左右留白，和 ZeroUI 的列表页保持一致。 */
val AghCardModifier: Modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)

/**
 * 顶部「双击切换」手势 —— 比系统默认宽容，且**绝不吞掉单击**。
 *
 * 用户反馈：双击只有顶部正中能触发，其他位置很难成。根因有两个：
 * 1. 热区与页面顶栏重叠，两侧是返回键 / 动作键 —— 它们会消费触摸事件，
 *    而 `detectTapGestures` 的 `waitForUpOrCancellation` 见到「已消费」就把
 *    第一击当取消丢掉，双击永远凑不齐；正中是标题区（无人消费）所以能成。
 * 2. 系统状态栏吃掉上方区域，热区只有 24dp 一条；系统双击窗口 300ms、
 *    落点间距要求也太严，顶边手指容易滚出去。
 *
 * 这里改为：只用**自己的**位移 / 时长判断是不是一次干净的点击，不理会其他节点
 * 的消费；双击窗口放宽到 400ms、两次落点允许相距 100dp；单击 / 滚动 / 长按全部
 * 原样透传 —— 只有确认是「第二次点击」时才消费 down（网页端因此不会连带触发
 * 双击缩放，按钮也不会响应第二击）。
 *
 * 已知副作用：直接在按钮上双击 = 按钮响应第一击 + 触发切换（第一击无法事后撤回）。
 */
suspend fun PointerInputScope.detectReliableDoubleTap(onDoubleTap: () -> Unit) {
    val timeoutMs = 400L
    val doubleTapSlopPx = 100.dp.toPx()
    val touchSlopPx = viewConfiguration.touchSlop
    val maxTapDurationMs = 400L
    awaitEachGesture {
        var lastUpUptime = Long.MIN_VALUE / 2
        var lastUpPos = Offset.Zero
        while (true) {
            val down = awaitFirstDown(requireUnconsumed = false)
            val isSecond =
                down.uptimeMillis - lastUpUptime in 0..timeoutMs &&
                    hypot(
                        (down.position.x - lastUpPos.x).toDouble(),
                        (down.position.y - lastUpPos.y).toDouble(),
                    ) <= doubleTapSlopPx
            if (isSecond) down.consume()
            val startPos = down.position
            var up: PointerInputChange? = null
            var cleanTap = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.previousPressed && !change.pressed) {
                    up = change
                    val moved = hypot(
                        (change.position.x - startPos.x).toDouble(),
                        (change.position.y - startPos.y).toDouble(),
                    )
                    val duration = change.uptimeMillis - down.uptimeMillis
                    cleanTap = moved <= touchSlopPx && duration in 0..maxTapDurationMs
                    break
                }
                if (!change.pressed) break
                val moved = hypot(
                    (change.position.x - startPos.x).toDouble(),
                    (change.position.y - startPos.y).toDouble(),
                )
                if (moved > touchSlopPx) break
            }
            val released = up
            if (isSecond && cleanTap && released != null) {
                if (!released.isConsumed) released.consume()
                lastUpUptime = Long.MIN_VALUE / 2
                onDoubleTap()
            } else if (cleanTap && released != null) {
                lastUpUptime = released.uptimeMillis
                lastUpPos = released.position
            } else {
                lastUpUptime = Long.MIN_VALUE / 2
            }
        }
    }
}

/** 把 VM 的一次性提示转发到当前页的 Snackbar。 */
@Composable
fun SnackbarBridge(vm: AghVm, snackbar: SnackbarHostState) {
    val toast by vm.toast.collectAsStateWithLifecycle()
    LaunchedEffect(toast) {
        toast?.let {
            // 长文本绝不能整段进 snackbar：自检/日志几百行会盖满全屏、只剩底部导航能点
            val brief = if (it.length > 160) it.take(160) + "…" else it
            snackbar.showSnackbar(brief)
            vm.clearToast()
        }
    }
}

/** 连接状态的一句话说明。 */
@Composable
fun connLabel(conn: Conn): String = stringResource(
    when (conn) {
        Conn.INIT -> R.string.conn_init
        Conn.DETECTING -> R.string.conn_detecting
        Conn.OK -> R.string.conn_ok
        Conn.NO_ROOT -> R.string.conn_no_root
        Conn.NO_MODULE -> R.string.conn_no_module
        Conn.NO_PORT -> R.string.conn_no_port
        Conn.ERR -> R.string.conn_err
    },
)

/** 未连通时的提示卡：左侧危险色状态条 + 图标标题 + 可读的多行诊断 + 重试。 */
@Composable
fun ConnBanner(
    conn: Conn,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val danger = ZeroTheme.colors.danger
    Card(modifier = modifier.then(AghCardModifier)) {
        Row(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            // 状态色条：一眼看出这张卡是「出问题了」，比一排灰字醒目得多
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(danger.copy(alpha = 0.85f)),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = androidx.compose.ui.res.painterResource(R.drawable.ic_alert_circle),
                        contentDescription = null,
                        tint = danger,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.conn_failed_title),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZeroTheme.colors.content,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = message.ifBlank { connLabel(conn) },
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = ZeroTheme.colors.contentMuted,
                )
                Spacer(Modifier.height(16.dp))
                com.zeroui.kit.components.TextButton(
                    text = stringResource(R.string.action_retry),
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 一个统计格子：数字重、标签轻 —— 层级差拉大才像「仪表盘」而不是两行灰字。 */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Text(
                text = value,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = ZeroTheme.colors.content,
                maxLines = 1,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = ZeroTheme.colors.contentMuted,
                maxLines = 1,
            )
        }
    }
}

/** 二列排布的统计区。 */
@Composable
fun StatGrid(entries: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (label, value) ->
                    StatTile(label = label, value = value, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** 卡片里的一个快捷操作按钮。 */
@Composable
fun ActionRow(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    com.zeroui.kit.components.ListRow(
        title = text,
        startAction = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (danger) ZeroTheme.colors.danger else ZeroTheme.colors.accent,
                modifier = Modifier.size(22.dp),
            )
        },
        enabled = enabled,
        onClick = if (enabled) onClick else null,
    )
}

/** 排行列表（域名 / 客户端 / 上游）。 */
@Composable
fun TopList(title: String, items: List<Pair<String, Long>>, emptyText: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier.then(AghCardModifier)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZeroTheme.colors.content,
            )
            Spacer(Modifier.height(12.dp))
            if (items.isEmpty()) {
                Text(text = emptyText, fontSize = 14.sp, color = ZeroTheme.colors.contentMuted)
            } else {
                // 换成带横条的排行榜：纯数字看不出「谁占大头」，有横条一眼就看出来了。
                RankBars(
                    items = items,
                    barColor = if (title.contains("拦截")) ZeroTheme.colors.danger else ZeroTheme.colors.accent,
                )
            }
        }
    }
}

/** 卡片里的一行「标签 - 值」。 */
@Composable
fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = ZeroTheme.colors.contentMuted,
        )
        Spacer(Modifier.width(12.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZeroTheme.colors.content,
                maxLines = 1,
            )
        }
    }
}

/** 页面内容统一的内边距：顶栏之下 + 底部导航栏之上。 */
fun aghContentPadding(inner: PaddingValues, extraBottom: Dp = 10.dp): PaddingValues = PaddingValues(
    top = inner.calculateTopPadding() + 6.dp,
    bottom = inner.calculateBottomPadding() + extraBottom,
)
