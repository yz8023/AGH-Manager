package io.github.yz8023.aghmanager.feature.agh

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
