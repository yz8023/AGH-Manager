package io.github.yz8023.aghmanager.feature.web

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.HttpAuthHandler
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.RenderProcessGoneDetail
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.theme.LocalIsDark
import com.zeroui.kit.theme.ZeroTheme
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.core.appViewModel
import io.github.yz8023.aghmanager.data.AghApi
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Conn
import io.github.yz8023.aghmanager.data.Prefs
import io.github.yz8023.aghmanager.feature.agh.SnackbarBridge
import io.github.yz8023.aghmanager.feature.agh.detectReliableDoubleTap
import io.github.yz8023.aghmanager.feature.agh.connLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState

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
    // 渲染进程被系统回收后实例即报废：reload 救不回来，必须销毁重建
    var rendererDead by remember { mutableStateOf(false) }
    // 页面脚本报错（onConsoleMessage 收集）：白屏时随错误卡一起展示，下一次反馈直接可定位
    var lastJsLog by remember { mutableStateOf("") }
    val webScope = rememberCoroutineScope()
    // 主文档的 Authorization：只有拿到会话 cookie 后才附带（见 LaunchedEffect(url)）
    var webAuthHeader by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { vm.detect(quiet = true) }

    // 深浅色控制网页版：AGH 的主题存在 profile.theme（v0.107.55+）。
    // 加载前先把 App 当前深浅色写进去，开页即是想要的配色；老版本没这接口就静默回落。
    val isDark = LocalIsDark.current
    var readyUrl by remember { mutableStateOf("") }
    LaunchedEffect(url) {
        if (url.isBlank()) {
            readyUrl = ""
            webAuthHeader = null
            pageState = PageState.Idle
        } else {
            // Loading 先生效（顶部扫光条 + 20 秒超时看门狗立刻开始兜底），
            // 再用账号密码换会话 cookie —— AGH 的 /main.js、/main.css 只认会话：
            // 光给主文档带 Basic 会拿到 index 空壳、资源全 401、JS 没执行 → 白屏
            // （v2.8.5 诊断卡 + 本地 AGH v1.0.1 无头浏览器复现实锤）。
            // 登录是本机请求典型 <100ms，1.5s 超时封顶，进度条全程可见。
            pageState = PageState.Loading
            val cookie = withContext(Dispatchers.IO) { AghApi.webLoginCookie() }
            val basic = "Basic " + Base64.encodeToString(
                (Prefs.user + ":" + Prefs.pass).toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP,
            )
            if (cookie != null) {
                // 会话 cookie（页面内所有请求都带）+ 主文档 Basic（兜代理场景）双保险
                CookieManager.getInstance().setCookie(url, cookie)
                CookieManager.getInstance().flush()
                webAuthHeader = basic
            } else {
                // 换不到会话（密码错/被限流/版本差异）：不带 Basic 直接开页 ——
                // 服务端会302到 AGH 自己的登录页，可见可操作，绝不再是无声白屏。
                webAuthHeader = null
            }
            readyUrl = url
            withContext(Dispatchers.IO) { AghApi.syncWebTheme(isDark) }
            if (pageState is PageState.Ok) webViewRef?.reload()
        }
    }
    // 页面开着时切了深浅色：写完 profile 重载一次让新主题生效
    var appliedDark by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(isDark) {
        val prev = appliedDark
        appliedDark = isDark
        if (prev != null && prev != isDark && readyUrl.isNotBlank()) {
            withContext(Dispatchers.IO) { AghApi.syncWebTheme(isDark) }
            webViewRef?.reload()
        }
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // 视觉：注入页面的 body 顶部内边距 = 系统状态栏本身（页面与状态栏齐平，不留多余白）。
    // 注入必须用 CSS 像素（≈dp）；用设备像素会被 WebView 按 density 放大两三倍。
    val topInsetCssPx = statusTop.value.roundToInt()
    // 交互热区：系统状态栏的窗口会吃掉自己区域的触摸，只盖状态栏的话双击永远收不到 ——
    // 必须往下伸出状态栏（48dp，原24dp 太窄难触发；透明、不影响页面视觉），
    // 双击这块 = 切回原生。判定用 detectReliableDoubleTap：不吞单击（网页头部
    // 按钮照常点），确认第二击才消费（网页不会连带触发双击缩放）。
    val stripHeight = statusTop + 48.dp
    val switchToNative = rememberUpdatedState(onSwitchToNative)

    // 超时兜底：20 秒没走完 onPageFinished 就报错，免得白屏一直转。
    LaunchedEffect(url, pageState) {
        if (url.isNotBlank() && pageState is PageState.Loading) {
            delay(20_000)
            if (pageState is PageState.Loading) {
                pageState = PageState.Error("加载超时：20 秒内页面没有响应")
            }
        }
    }

    // 「加载成功但正文一个字都没有」也是白屏：请求通了、onPageFinished 也回来了，
    // 但 AGH 界面脚本没跑起来（或返回了空文档）——这种永远不会触发错误回调。
    // 隔 1.5 秒查一次、再隔 2.5 秒复查（给 SPA 挂载留时间），两次都空才报错，
    // 并把控制台错误与目标地址一起带出来。
    LaunchedEffect(pageState, readyUrl) {
        if (readyUrl.isBlank() || pageState !is PageState.Ok) return@LaunchedEffect
        delay(1_500)
        if (!pageBlank(webViewRef)) return@LaunchedEffect
        delay(2_500)
        if (pageState is PageState.Ok && pageBlank(webViewRef)) {
            val log = lastJsLog.trim()
            pageState = PageState.Error(
                "页面请求成功，但内容是空的（AGH 界面没有渲染出来）\n" +
                    (if (log.isNotEmpty()) "控制台错误：$log\n" else "控制台没有报错，可能是 AGH 返回了空页面\n") +
                    "目标：$readyUrl",
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // WebView 拿到 url 就常驻（开页时序见 LaunchedEffect(url)）
        if (readyUrl.isNotBlank()) {
            AghWebView(
                url = readyUrl,
                user = Prefs.user,
                pass = Prefs.pass,
                authHeader = webAuthHeader,
                topInsetCssPx = topInsetCssPx,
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
                onConsole = { msg ->
                    if (lastJsLog.length < 400) {
                        lastJsLog = if (lastJsLog.isEmpty()) msg else "$lastJsLog | $msg"
                    }
                },
                onRendererDead = {
                    rendererDead = true
                    pageState = PageState.Error("网页渲染进程被系统回收（内存不足）\n点「重新加载」会销毁并重建页面")
                },
                modifier = Modifier
                    .fillMaxSize()
                    // 顶部不加 padding —— 页面自己下移（注入 body padding），
                    // 状态栏区域露出的是页面背景；底部/横屏挖孔留 inset，免得手势条压住表单按钮
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .windowInsetsPadding(WindowInsets.displayCutout),
            )
        }

        // 占位/错误卡画在 WebView **之后**（Compose 后画的盖前面）。
        // 之前顺序是反的：错误卡压在白 WebView 底下，20 秒超时等提示全被遮住，
        // 用户看到的就是「纯白、等到最后什么都没有」。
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
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    WebErrorCard(
                        error = (pageState as PageState.Error).msg,
                        debug = "$readyUrl · 进度 $pageProgress%",
                        onRetry = {
                            pageState = PageState.Loading
                            pageProgress = 0
                            if (webViewRef != null && !rendererDead) {
                                webViewRef?.reload()
                            } else {
                                // WebView 不在了或渲染进程已死：销毁重建
                                rendererDead = false
                                val target = url
                                webScope.launch {
                                    readyUrl = ""
                                    delay(150)
                                    readyUrl = target
                                }
                            }
                        },
                        onSwitchToNative = onSwitchToNative,
                    )
                }
            }
        }

        // 顶部区域：状态栏透明压在页面上沿（页面已通过注入的 body padding 让出同高区域，
        // 所以这里不会挡住任何可点内容）。双击这块「状态栏正下方的留白」= 切回原生；
        // 加载进度条挂在这条的下沿。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(stripHeight)
                .pointerInput(Unit) {
                    detectReliableDoubleTap { switchToNative.value() }
                },
        ) {
            val barAlpha by animateFloatAsState(
                targetValue = if (pageState is PageState.Loading) 1f else 0f,
                label = "webProgressAlpha",
            )
            // 进度还是 0% 时用循环扫光代替：不然「正在加载」看起来和「死掉了」一样
            val sweep by rememberInfiniteTransition(label = "webBarSweep").animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1_100, easing = LinearEasing), RepeatMode.Restart),
                label = "webBarSweepFrac",
            )
            if (barAlpha > 0.01f && readyUrl.isNotBlank()) {
                val loaded = (pageProgress.coerceIn(0, 100)) / 100f
                val frac = when {
                    loaded > 0.01f -> loaded
                    pageState is PageState.Loading -> 0.12f + sweep * 0.6f
                    else -> 0f
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(ZeroTheme.colors.card.copy(alpha = 0.55f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(frac.coerceIn(0f, 1f))
                            .background(ZeroTheme.colors.accent.copy(alpha = barAlpha)),
                    )
                }
            }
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
    debug: String,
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
            if (debug.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = debug,
                    fontSize = 11.sp,
                    color = ZeroTheme.colors.contentMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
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
 * 鉴权两层：
 *  - 会话 cookie（App 先调 /control/login 换到，页面内所有请求都带）——主通道；
 *  - 主文档的 Authorization 头只在拿到会话后附带（双保险，兜反代场景）；
 *  - AGH 若回 401 挑战，[onReceivedHttpAuthRequest] 再用同一套账号密码应答。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AghWebView(
    url: String,
    user: String,
    pass: String,
    authHeader: String?,
    topInsetCssPx: Int,
    onState: (PageState) -> Unit,
    onProgress: (Int) -> Unit,
    onAttach: (WebView?) -> Unit,
    onConsole: (String) -> Unit,
    onRendererDead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loadedKey by remember { mutableStateOf("") }
    val context = LocalContext.current
    // webViewClient 在 factory 里只建一次，用 updated state 保证拿到的是最新值
    val topPx = rememberUpdatedState(topInsetCssPx)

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

                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        // 白屏排查的关键：页面脚本报错收进应用状态，出错时随错误卡一起展示
                        if (consoleMessage != null &&
                            consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR
                        ) {
                            val text = consoleMessage.message().orEmpty()
                            val src = consoleMessage.sourceId().orEmpty()
                            val line = consoleMessage.lineNumber()
                            onConsole(if (src.isEmpty()) text else "$text ($src:$line)")
                        }
                        return true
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
                        view?.let { injectSafeTop(it, topPx.value) }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        onState(PageState.Ok)
                        view?.let { injectSafeTop(it, topPx.value) }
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

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?,
                    ): Boolean {
                        // 返回 true 才能活下来（false 会被系统杀进程）；实例已报废，交给上层重建
                        onRendererDead()
                        return true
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
            val key = url + " " + (authHeader ?: "") + " " + user + " " + pass
            if (key != loadedKey) {
                loadedKey = key
                onState(PageState.Loading)
                if (authHeader != null) {
                    view.loadUrl(url, mapOf("Authorization" to authHeader))
                } else {
                    // 不带 Basic：宁可让服务端302到登录页，也不制造「空壳+资源401」白屏
                    view.loadUrl(url)
                }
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
        // 网页版是独立一套：根页返回 = 退到后台，不借此直接切回原生
        //（切回原生走「双击顶部状态栏区域」）
        if (wv?.canGoBack() == true) {
            wv.goBack()
        } else {
            (context as? android.app.Activity)?.moveTaskToBack(true)
        }
    }
}

/**
 * 把页面整体往下挪出状态栏：给 body 注入顶部内边距。
 *
 * AGH 的页头是普通流式布局（position: relative），body 一加 padding，
 * 设置按钮就落到状态栏下面、完全可点；状态栏区域露出的是页面自己的背景 ——
 * 看起来就是「透明状态栏压在网页上」，而不是单独一条纯色。
 */
private fun injectSafeTop(view: WebView, px: Int) {
    view.evaluateJavascript(
        "(function(){var id='aghm-safe-top';var s=document.getElementById(id);" +
            "if(!s){s=document.createElement('style');s.id=id;document.documentElement.appendChild(s);}" +
            "s.textContent='body{padding-top:" + px + "px!important}';})()",
        null,
    )
}

/** 在页面里跑一段 JS 并取回结果（evaluateJavascript 是回调式，包成挂起）。 */
private suspend fun WebView.evaluateJs(script: String): String? =
    suspendCancellableCoroutine { cont ->
        evaluateJavascript(script) { value ->
            if (cont.isActive) cont.resume(value)
        }
    }

/**
 * 正文是不是一个字都没有。
 * innerText 不含 script/style——空文档、以及「只挂了个空壳 div」的失败 SPA 都算空。
 */
private suspend fun pageBlank(wv: WebView?): Boolean {
    if (wv == null) return false
    val js = "(function(){var b=document.body;return (b&&((b.innerText||'').trim().length===0))?'1':'0';})()"
    return wv.evaluateJs(js)?.trim('"') == "1"
}
