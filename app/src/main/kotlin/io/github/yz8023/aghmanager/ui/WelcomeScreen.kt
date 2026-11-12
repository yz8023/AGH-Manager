package io.github.yz8023.aghmanager.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.Button
import com.zeroui.kit.components.ButtonVariant
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.Icon
import com.zeroui.kit.components.LoadingIndicator
import com.zeroui.kit.components.Text
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.CheckItem
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Lock
import top.yukonga.miuix.kmp.icon.extended.Ok

private const val PAGE_WELCOME = 0
private const val PAGE_CHECK = 1
private const val PAGE_DONE = 2
private const val PAGE_COUNT = 3

/**
 * 首次启动的引导流程，结构照搬 ZeroUI 原版 WelcomeScreen：
 * 横向分页 + 顶部主视觉 + 底部「上一步 / 下一步」按钮条 + 圆点指示器。
 *
 * 第二页会真的去跑环境检查（root / 模块 / 端口 / 进程 / 接口），
 * 不是摆设 —— 哪一项没过，下面那颗按钮就变成「重试」。
 */
@Composable
fun WelcomeScreen(vm: AghVm, onFinish: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val pagerState = rememberPagerState { PAGE_COUNT }

    val checks by vm.checks.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()

    var checkedOnce by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage == PAGE_CHECK && !checkedOnce) {
            checkedOnce = true
            vm.runSetupChecks()
        }
    }

    fun goTo(page: Int) {
        scope.launch { pagerState.animateScrollToPage(page) }
    }

    val page = pagerState.currentPage
    val blocking = page == PAGE_CHECK && (checking || checks.any { !it.ok && it.id != "running" })

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(0.dp),
        ) { index ->
            when (index) {
                PAGE_WELCOME -> WelcomePage()
                PAGE_CHECK -> CheckPage(checks = checks, checking = checking, onRetry = { vm.runSetupChecks() })
                else -> DonePage(checks = checks)
            }
        }

        // 分页指示器
        Row(
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(PAGE_COUNT) { i ->
                val selected = i == page
                val w by animateFloatAsState(
                    targetValue = if (selected) 22f else 7f,
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
                    label = "dot$i",
                )
                Box(
                    modifier = Modifier
                        .height(7.dp)
                        .width(w.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (selected) ZeroTheme.colors.accent else ZeroTheme.colors.outline,
                        ),
                )
            }
        }

        // 底部按钮条
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp, top = 8.dp)) {
            val backWeight by animateFloatAsState(
                targetValue = if (page > 0) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f),
                label = "back",
            )
            if (backWeight > 0.01f) {
                Button(
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.VirtualKey); goTo(page - 1) },
                    modifier = Modifier.weight(backWeight),
                ) {
                    Text("上一步", maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.width(12.dp))
            }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    when {
                        page < PAGE_DONE && blocking -> vm.runSetupChecks()
                        page < PAGE_DONE -> goTo(page + 1)
                        else -> onFinish()
                    }
                },
                variant = ButtonVariant.Primary,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = when {
                        page == PAGE_DONE -> "开始使用"
                        blocking -> if (checking) "检查中…" else "重试检查"
                        else -> "下一步"
                    },
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 第一页

@Composable
private fun WelcomePage() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        HeroBadge()
        Spacer(Modifier.height(28.dp))
        Text(
            text = "AGH 管理器",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "纯原生的 AdGuard Home 管理端\n基于 ZeroUI，Miuix 与 Material 3 双风格",
            fontSize = 14.sp,
            color = ZeroTheme.colors.contentMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        Card {
            FeatureLine("不用再点模块按钮跳浏览器输密码")
            FeatureLine("DNS 查询、拦截、趋势，图表直接看")
            FeatureLine("过滤规则 / DNS / 重写 / 客户端，全都能改")
            FeatureLine("断网了有「紧急恢复网络」兜底")
        }
    }
}

@Composable
private fun FeatureLine(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MiuixIcons.Ok,
            contentDescription = null,
            tint = ZeroTheme.colors.accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun HeroBadge() {
    Box(
        modifier = Modifier
            .size(112.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(ZeroTheme.colors.accentContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MiuixIcons.Lock,
            contentDescription = null,
            tint = ZeroTheme.colors.onAccentContainer,
            modifier = Modifier.size(56.dp),
        )
    }
}

// ---------------------------------------------------------------- 第二页

@Composable
private fun CheckPage(checks: List<CheckItem>, checking: Boolean, onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "环境检查",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            text = "确认这台手机能不能用。哪一项没过，下面会写清楚原因。",
            fontSize = 13.sp,
            color = ZeroTheme.colors.contentMuted,
            modifier = Modifier.padding(top = 6.dp, bottom = 20.dp),
        )

        if (checks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
        } else {
            Card {
                checks.forEachIndexed { i, c ->
                    if (i > 0) com.zeroui.kit.components.HorizontalDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = c.label, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            StatusDot(ok = c.ok, okText = "通过", badText = "未通过")
                        }
                        if (c.detail.isNotBlank()) {
                            Text(
                                text = c.detail,
                                fontSize = 11.sp,
                                color = if (c.ok) ZeroTheme.colors.contentMuted else ZeroTheme.colors.danger,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }
            }
            if (checks.any { !it.ok }) {
                Spacer(Modifier.height(12.dp))
                com.zeroui.kit.components.AccentBanner(
                    text = "有检查项没通过也能进 App（功能会受限），" +
                        "或者现在修好再点「重试检查」。",
                )
            }
            Spacer(Modifier.height(12.dp))
            com.zeroui.kit.components.TextButton(text = "重新检查", onClick = onRetry)
        }
    }
}

// ---------------------------------------------------------------- 第三页

@Composable
private fun DonePage(checks: List<CheckItem>) {
    val passed = checks.count { it.ok }
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(ZeroTheme.colors.accentContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Ok,
                contentDescription = null,
                tint = ZeroTheme.colors.onAccentContainer,
                modifier = Modifier.size(48.dp),
            )
        }
        Spacer(Modifier.height(26.dp))
        Text("一切就绪", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (checks.isEmpty()) {
                "开始管理你的 AdGuard Home"
            } else {
                "环境检查 $passed/${checks.size} 项通过"
            },
            fontSize = 14.sp,
            color = ZeroTheme.colors.contentMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Card {
            FeatureLine("改完配置记得点「重启 AGH」才会生效")
            FeatureLine("真断网了：更多 → 系统运维 → 紧急恢复网络")
            FeatureLine("外观可以随时在 Miuix 和 Material 3 之间切换")
        }
    }
}
