package io.github.yz8023.aghmanager.feature.web

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.view.ViewGroup
import android.webkit.HttpAuthHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.Prefs
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.connLabel
import com.zeroui.kit.components.Icon
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back

/** 网页加载状态：驱动顶部进度条和错误遮罩。 */
private sealed interface PageState {
    data object Idle : PageState
    data object Loading : PageState
    data object Ok : PageState
    data class Error(val msg: String) : PageState
}

/**
 * 网页版：直接把 AGH 自带的网页端塞进 WebView。
 *
 * 按用户要求「原始的网页，直接套网页，不需要进行其他的样式」——
 * 这里**没有注入任何 CSS / JS，也不改 DOM**，就是原样加载 AGH 自己的界面。
 *
 * 针对「加载与端口读取异常很容易进不去」的修复：
 *  - 顶部细进度条：onProgressChanged 实时反馈，不再白屏干等；
 *  - 页面级错误遮罩：主框架 onReceivedError / 20s 超时都给出原因 + 重试；
 *  - 连接卡片区分「没 root / 端口不对 / 密码错」，长文案可滚动不溢出；
 *  - 外链甩给浏览器（旧版吞掉外链，点了没反应）。
 */
@Composable
fun WebScreen(onSwitchToNative: () -> Unit) {
    val vm = appViewModel { AghVm() }
    val conn by vm.conn.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val url by vm.webUrl.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    SnackbarBridge(vm, snackbar)

    var pageState by remember { mutableStateOf<PageState>(PageState.Idle) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(Unit) { vm.detect(quiet = true) }

    // 超时兜底：20 秒没走完 onPageFinished 就报错，免得白屏一直转。
    LaunchedEffect(url, pageState) {
        if (url.isNotBlank() && pageState is PageState.Loading) {
            delay(20_000)
            if (pageState is PageState.Loading) {
                pageState = PageState.Error("加载超时：20 秒内页面没有响应")
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            url.isBlank() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    WebConnectCard(
                        conn = conn,
                        busy = busy,
                        message = message,
                        onRetry = { vm.detect() },
                        onSwitchToNative = onSwitchToNative,
                    )
                }
            }
            pageState is PageState.Error -> {
                // 错误遮罩盖在 WebView 上面，重试直接 reload，不重建 WebView
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    WebErrorCard(
                        error = (pageState as PageState.Error).msg,
                        onRetry = {
                            val wv = webViewRef
                            if (wv != null) {
                                pageState = PageState.Loading
                                pageProgress = 0
                                wv.reload()
                            } else {
                                vm.detect()
                            }
                        },
                        onSwitchToNative = onSwitchToNative,
                    )
                }
            }
        }

        // WebView 拿到 url 就常驻
        if (url.isNotBlank()) {
            AghWebView(
                url = url,
                user = Prefs.user,
                pass = Prefs.pass,
                onExit = onSwitchToNative,
                onState = { state ->
                    when (state) {
                        is PageState.Loading -> {
                            pageState = PageState.Loading
                            pageProgress = 0
                        }
                        is PageState.Ok -> {
                            pageState = PageState.Ok
                            pageProgress = 100
                        }
                        is PageState.Error -> pageState = state
                        PageState.Idle -> Unit
                    }
                },
                onProgress = { pageProgress = it },
                onAttach = { webViewRef = it },
                modifier = Modifier
                    .fillMaxSize()
                    // 整页下移避开状态栏：AGH 网页左上角的设置按钮之前被状态栏压住点不到
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        // 顶部细进度条：只在加载中出现
        val barAlpha by animateFloatAsState(
            targetValue = if (pageState is PageState.Loading) 1f else 0f,
            label = "webProgressAlpha",
        )
        if (barAlpha > 0.01f && url.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // 进度条也移到状态栏之下，贴着系统栏后面看不见
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(ZeroTheme.colors.card.copy(alpha = 0.55f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((pageProgress.coerceIn(0, 100)) / 100f)
                        .background(ZeroTheme.colors.accent.copy(alpha = barAlpha)),
                )
            }
        }

        // 右下角悬浮：切回原生。网页里没有返回入口，没有它进去就出不来。
        // 图标 + 描边让它在任何网页底色上都清晰可辨。
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                // 手势条 / 三键导航之上再留 28dp，悬浮胶囊不被导航条压住
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(end = 16.dp, bottom = 28.dp)
                .clip(RoundedCornerShape(50))
                .background(ZeroTheme.colors.card.copy(alpha = 0.94f))
                .border(
                    width = 1.dp,
                    color = ZeroTheme.colors.outline.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(50),
                )
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onSwitchToNative,
                )
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MiuixIcons.Back,
                contentDescription = null,
                tint = ZeroTheme.colors.accent,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.web_switch_native),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = ZeroTheme.colors.content,
            )
        }

        SnackbarHost(
            snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp),
        )
    }
}

/** 连接阶段（还没拿到 url）的占位卡：旋转进度环 + 可滚动诊断文案。 */
@Composable
private fun WebConnectCard(
    conn: Conn,
    busy: Boolean,
    message: String,
    onRetry: () -> Unit,
    onSwitchToNative: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "webSpin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "webSpinAngle",
    )

    Card(modifier = modifier.padding(horizontal = 24.dp).fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (busy || conn == Conn.DETECTING) {
                // 颜色必须在 composable 上下文取出：Canvas 的 DrawScope 不是 composable
                val accent = ZeroTheme.colors.accent
                Canvas(modifier = Modifier.size(40.dp)) {
                    drawArc(
                        color = accent.copy(alpha = 0.18f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = accent,
                        startAngle = angle,
                        sweepAngle = 280f,
                        useCenter = false,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            Text(
                text = stringResource(R.string.web_loading_title),
                fontSize = 17.sp,
                color = ZeroTheme.colors.content,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            // 诊断文案可能很长（root / 模块 / 端口排查步骤），限高可滚动，避免顶出屏幕
            val detail = if (busy || conn == Conn.DETECTING) {
                stringResource(R.string.web_loading)
            } else {
                message.ifBlank { connLabel(conn) }
            }
            Box(modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp)) {
                Text(
                    text = detail,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = ZeroTheme.colors.contentMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                )
            }
            Spacer(Modifier.height(18.dp))
            TextButton(
                text = stringResource(R.string.action_retry),
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            TextButton(
                text = stringResource(R.string.web_back_native),
                onClick = onSwitchToNative,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 页面加载失败的占位卡。 */
@Composable
private fun WebErrorCard(
    error: String,
    onRetry: () -> Unit,
    onSwitchToNative: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.padding(horizontal = 24.dp).fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.web_load_failed),
                fontSize = 17.sp,
                color = ZeroTheme.colors.content,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp)) {
                Text(
                    text = error,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = ZeroTheme.colors.contentMuted,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                )
            }
            Spacer(Modifier.height(18.dp))
            TextButton(
                text = stringResource(R.string.web_reload),
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            TextButton(
                text = stringResource(R.string.web_back_native),
                onClick = onSwitchToNative,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * AGH 的网页端。
 *
 * 鉴权两条入口都给上：初始请求带 Authorization 头；
 * AGH 若回 401，[onReceivedHttpAuthRequest] 再用同一套账号密码应答。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AghWebView(
    url: String,
    user: String,
    pass: String,
    onExit: () -> Unit,
    onState: (PageState) -> Unit,
    onProgress: (Int) -> Unit,
    onAttach: (WebView?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loadedKey by remember { mutableStateOf("") }
    val context = LocalContext.current

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                    mediaPlaybackRequiresUserGesture = true
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onProgress(newProgress)
                        if (newProgress >= 100) onState(PageState.Ok)
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun onReceivedHttpAuthRequest(
                        view: WebView,
                        handler: HttpAuthHandler,
                        host: String,
                        realm: String,
                    ) {
                        handler.proceed(user, pass)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                        onState(PageState.Loading)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        onState(PageState.Ok)
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError,
                    ) {
                        if (request.isForMainFrame) {
                            onState(
                                PageState.Error(
                                    "网页加载失败（" + error.errorCode + "）：" + error.description + "\n" +
                                        "常见原因：AGH 服务没起来、网页端口变了、或账号密码不对。",
                                ),
                            )
                        }
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        val host = request.url?.host
                        return if (host == "127.0.0.1" || host == "localhost") {
                            false
                        } else {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(request.url?.toString())),
                                )
                            }
                            true
                        }
                    }
                }
            }
        },
        update = { view ->
            webView = view
            onAttach(view)
            val key = url + " " + user + " " + pass
            if (key != loadedKey) {
                loadedKey = key
                onState(PageState.Loading)
                val basic = "Basic " + Base64.encodeToString(
                    (user + ":" + pass).toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP,
                )
                view.loadUrl(url, mapOf("Authorization" to basic))
            }
        },
        onRelease = { view ->
            webView = null
            onAttach(null)
            loadedKey = ""
            view.destroy()
        },
        modifier = modifier,
    )

    BackHandler(enabled = webView != null) {
        val wv = webView
        if (wv?.canGoBack() == true) wv.goBack() else onExit()
    }
}
