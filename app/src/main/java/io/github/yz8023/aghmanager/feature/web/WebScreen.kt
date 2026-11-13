package io.github.yz8023.aghmanager.feature.web

import android.annotation.SuppressLint
import android.util.Base64
import android.view.ViewGroup
import android.webkit.HttpAuthHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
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
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState

/**
 * 网页版：直接把 AGH 自带的网页端塞进 WebView。
 *
 * 按用户要求「原始的网页，直接套网页，不需要进行其他的样式」——
 * 所以这里**没有注入任何 CSS / JS，也不改 DOM**，就是原样加载 AGH 自己的界面。
 * 唯一多出来的东西是右下角一颗很小的悬浮按钮，用来切回原生界面；
 * 没有它的话进去就出不来了（返回键在网页里是后退，退到首页也还在网页里）。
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

    LaunchedEffect(Unit) { vm.detect() }

    Box(modifier = Modifier.fillMaxSize()) {
        if (url.isNotBlank()) {
            AghWebView(
                url = url,
                user = Prefs.user,
                pass = Prefs.pass,
                onExit = onSwitchToNative,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                WebLoadingCard(
                    conn = conn,
                    busy = busy,
                    message = message,
                    onRetry = vm::detect,
                    onSwitchToNative = onSwitchToNative,
                )
            }
        }

        // 右下角唯一的「外来物」：切回原生。不给网页本身加任何样式。
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 28.dp)
                .clip(RoundedCornerShape(50))
                .background(ZeroTheme.colors.card.copy(alpha = 0.92f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onSwitchToNative,
                )
                .padding(horizontal = 15.dp, vertical = 9.dp),
        ) {
            Text(
                text = stringResource(R.string.web_switch_native),
                fontSize = 13.sp,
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

/** 连不上时的占位卡。 */
@Composable
private fun WebLoadingCard(
    conn: Conn,
    busy: Boolean,
    message: String,
    onRetry: () -> Unit,
    onSwitchToNative: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.padding(horizontal = 24.dp).fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.web_loading_title),
                fontSize = 17.sp,
                color = ZeroTheme.colors.content,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (busy) {
                    stringResource(R.string.web_loading)
                } else {
                    message.ifBlank { connLabel(conn) }
                },
                fontSize = 13.sp,
                color = ZeroTheme.colors.contentMuted,
            )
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

/**
 * AGH 的网页端。
 *
 * 两条鉴权入口都给上：初始请求带 Authorization 头；
 * AGH 若回了 401，[onReceivedHttpAuthRequest] 再用同一套账号密码应答。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AghWebView(
    url: String,
    user: String,
    pass: String,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loadedKey by remember { mutableStateOf("") }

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
                    // 网页端是自适应的，给它正常的手机视口
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                }
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun onReceivedHttpAuthRequest(
                        view: WebView,
                        handler: HttpAuthHandler,
                        host: String,
                        realm: String,
                    ) {
                        handler.proceed(user, pass)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        // 只让本机 AGH 留在 WebView 里，外链甩给浏览器
                        val host = request.url?.host
                        return !(host == "127.0.0.1" || host == "localhost")
                    }
                }
            }
        },
        // AndroidView 的 update 保证在 view 建好之后跑，
        // 拿它做「url / 凭据变了才重新加载」，避免每次重组都 reload。
        update = { view ->
            webView = view
            val key = "$url\u0000$user\u0000$pass"
            if (key != loadedKey) {
                loadedKey = key
                val basic = "Basic " + Base64.encodeToString(
                    "$user:$pass".toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP,
                )
                view.loadUrl(url, mapOf("Authorization" to basic))
            }
        },
        onRelease = { view ->
            webView = null
            loadedKey = ""
            view.destroy()
        },
        modifier = modifier,
    )

    // 返回键先在网页里后退，退到头了再回原生界面
    BackHandler(enabled = webView != null) {
        val wv = webView
        if (wv?.canGoBack() == true) wv.goBack() else onExit()
    }
}
