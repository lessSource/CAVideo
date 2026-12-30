package com.account.cavideo.ui.player.webview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Message
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebViewClient
import android.webkit.WebResourceError
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.account.cavideo.ui.player.logic.PlayerPlaybackLogic
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

private class CAPlayerJsBridge(
    private val onStatus: (String, String) -> Unit,
    private val onEvent: (String, Double, Double, Boolean) -> Unit,
) {
    @JavascriptInterface
    fun onExtractStatus(status: String?, detail: String?) {
        onStatus(status.orEmpty(), detail.orEmpty())
    }

    @JavascriptInterface
    fun onVideoEvent(event: String?, currentTime: Double, duration: Double, paused: Boolean) {
        onEvent(event.orEmpty(), currentTime, duration, paused)
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
internal fun WebViewPlayerWithExtractor(
    url: String,
    userAgent: String,
    extractPlayerTag: Boolean,
    reloadToken: Int,
    onWebViewBound: (WebView?) -> Unit,
    onExtractStatus: (String, String) -> Unit,
    onVideoEvent: (String, Double, Double, Boolean) -> Unit = { _, _, _, _ -> },
    onExtractionDisplayStatus: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedUrl by remember { mutableStateOf("") }
    var lastReloadToken by remember { mutableIntStateOf(reloadToken) }
    val extractFlagRef = remember { AtomicBoolean(extractPlayerTag) }
    // 导航锁基准：App 主动 loadUrl 的播放页地址（只在 App 主动加载时更新，不被页面内部跳转改写）
    val requestedPageUrlRef = remember { AtomicReference(url) }
    // 当前播放页是否已加载完成；完成后主框架的任何非同页跳转都会被锁死
    val pageSettledRef = remember { AtomicBoolean(false) }
    // 加载完成前允许的首次落地重定向计数
    val initialRedirectCountRef = remember { AtomicInteger(0) }
    // assets/player.js 内容缓存
    val playerJsRef = remember { AtomicReference("") }

    var wasPureExtracted by remember { mutableStateOf(extractPlayerTag) }
    // WebView 的 factory 只执行一次，切集后仍要把状态交给当前页面。
    val currentDisplayStatus by rememberUpdatedState(onExtractionDisplayStatus)

    LaunchedEffect(extractPlayerTag, webViewRef) {
        extractFlagRef.set(extractPlayerTag)
        val wv = webViewRef ?: return@LaunchedEffect
        if (extractPlayerTag) {
            wasPureExtracted = true
            injectPlayerJs(wv, playerJsRef.get())
            wv.evaluateJavascript(PlayerPlaybackLogic.buildAntiPopupShieldScript(), null)
            wv.evaluateJavascript(PlayerPlaybackLogic.buildPlayerTagExtractScript(), null)
        } else {
            wv.evaluateJavascript(PlayerPlaybackLogic.buildRestoreFullPageScript(), null)
            if (wasPureExtracted) {
                wasPureExtracted = false
                wv.reload()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                destroyWebViewSafely(wv)
                webViewRef = null
                onWebViewBound(null)
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                playerJsRef.set(loadPlayerJsAsset(ctx))
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(true)
                    userAgentString = userAgent
                }
                addJavascriptInterface(
                    CAPlayerJsBridge(
                        onStatus = { status, detail ->
                            post {
                                onExtractStatus(status, detail)
                                currentDisplayStatus(status)
                            }
                        },
                        onEvent = { event, currentTime, duration, paused ->
                            post { onVideoEvent(event, currentTime, duration, paused) }
                        },
                    ),
                    "CAPlayerBridge",
                )
                webChromeClient = object : WebChromeClient() {
                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?,
                    ): Boolean {
                        // 彻底吞掉 window.open / target="_blank" 弹窗（含跨源 iframe 弹窗），不劫持主 WebView
                        return false
                    }

                    override fun onJsAlert(
                        view: WebView?,
                        url: String?,
                        message: String?,
                        result: JsResult?,
                    ): Boolean {
                        if (extractFlagRef.get()) {
                            result?.cancel()
                            return true
                        }
                        return super.onJsAlert(view, url, message, result)
                    }

                    override fun onJsConfirm(
                        view: WebView?,
                        url: String?,
                        message: String?,
                        result: JsResult?,
                    ): Boolean {
                        if (extractFlagRef.get()) {
                            result?.cancel()
                            return true
                        }
                        return super.onJsConfirm(view, url, message, result)
                    }

                    override fun onJsPrompt(
                        view: WebView?,
                        url: String?,
                        message: String?,
                        defaultValue: String?,
                        result: JsPromptResult?,
                    ): Boolean {
                        if (extractFlagRef.get()) {
                            result?.cancel()
                            return true
                        }
                        return super.onJsPrompt(view, url, message, defaultValue, result)
                    }

                    override fun onJsBeforeUnload(
                        view: WebView?,
                        url: String?,
                        message: String?,
                        result: JsResult?,
                    ): Boolean {
                        result?.confirm()
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val targetUrl = request?.url?.toString().orEmpty()
                        val isMainFrame = request?.isForMainFrame ?: true
                        val blocked = PlayerPlaybackLogic.shouldBlockNavigation(
                            targetUrl = targetUrl,
                            currentPageUrl = requestedPageUrlRef.get(),
                            extractPlayerTag = extractFlagRef.get(),
                            isForMainFrame = isMainFrame,
                            hasGesture = request?.hasGesture() ?: false,
                            pageSettled = pageSettledRef.get(),
                            redirectsSoFar = initialRedirectCountRef.get(),
                        )
                        if (!blocked && isMainFrame && extractFlagRef.get() &&
                            !PlayerPlaybackLogic.isSamePlaybackPage(targetUrl, requestedPageUrlRef.get())
                        ) {
                            // 记录加载完成前放行的首次落地重定向
                            initialRedirectCountRef.incrementAndGet()
                        }
                        return blocked
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString().orEmpty()
                        if (PlayerPlaybackLogic.isBlockedAdRequest(reqUrl, requestedPageUrlRef.get())) {
                            return WebResourceResponse(
                                PlayerPlaybackLogic.emptyResponseMimeTypeForUrl(reqUrl),
                                "utf-8",
                                ByteArrayInputStream(ByteArray(0)),
                            )
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageStarted(view: WebView?, startedUrl: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, startedUrl, favicon)
                        pageSettledRef.set(false)
                        if (view != null) {
                            injectPlayerJs(view, playerJsRef.get())
                            if (extractFlagRef.get()) {
                                view.evaluateJavascript(PlayerPlaybackLogic.buildAntiPopupShieldScript(), null)
                            }
                        }
                    }

                    override fun onPageCommitVisible(view: WebView?, commitUrl: String?) {
                        super.onPageCommitVisible(view, commitUrl)
                        if (view != null) {
                            injectPlayerJs(view, playerJsRef.get())
                            if (extractFlagRef.get()) {
                                view.evaluateJavascript(PlayerPlaybackLogic.buildAntiPopupShieldScript(), null)
                                view.evaluateJavascript(PlayerPlaybackLogic.buildPlayerTagExtractScript(), null)
                            }
                        }
                    }

                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                        super.onPageFinished(view, finishedUrl)
                        if (!finishedUrl.isNullOrBlank() && finishedUrl != "about:blank") {
                            pageSettledRef.set(true)
                        }
                        if (view != null) {
                            injectPlayerJs(view, playerJsRef.get())
                            if (extractFlagRef.get()) {
                                view.evaluateJavascript(PlayerPlaybackLogic.buildAntiPopupShieldScript(), null)
                                view.evaluateJavascript(PlayerPlaybackLogic.buildPlayerTagExtractScript(), null)
                            }
                        }
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request?.isForMainFrame == true &&
                            error?.description?.toString()?.contains("ERR_ABORTED") != true &&
                            view != null && webViewRef === view
                        ) {
                            currentDisplayStatus("load_error")
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?,
                    ) {
                        super.onReceivedHttpError(view, request, errorResponse)
                        if (request?.isForMainFrame == true &&
                            (errorResponse?.statusCode ?: 0) >= 400 &&
                            view != null && webViewRef === view
                        ) {
                            currentDisplayStatus("load_error")
                        }
                    }

                    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                        // 渲染进程 OOM/崩溃时吞掉，避免连带杀掉整个 App。
                        if (view != null) {
                            destroyWebViewSafely(view)
                            if (webViewRef === view) {
                                webViewRef = null
                                onWebViewBound(null)
                            }
                        }
                        onExtractStatus("渲染崩溃", "网页渲染进程已退出，请重试或切换播放模式")
                        currentDisplayStatus("渲染崩溃")
                        return true
                    }
                }
                webViewRef = this
                onWebViewBound(this)
                lastLoadedUrl = url
                requestedPageUrlRef.set(url)
                pageSettledRef.set(false)
                initialRedirectCountRef.set(0)
                loadUrl(url)
            }
        },
        update = { webView ->
            webViewRef = webView
            onWebViewBound(webView)
            if (lastLoadedUrl != url) {
                val previousUrl = lastLoadedUrl
                lastLoadedUrl = url
                requestedPageUrlRef.set(url)
                pageSettledRef.set(false)
                initialRedirectCountRef.set(0)
                webView.loadUrl(url)
                // 多多影视站内播放页切集只改 #sid=&nid= 片段；只改片段时 WebView 不会重新加载文档，
                // 页面也不会重新读取选集，这里强制重新加载。
                if (previousUrl.isNotBlank() &&
                    previousUrl.substringBefore('#') == url.substringBefore('#') &&
                    url.substringAfter('#', "").startsWith("sid=")
                ) {
                    webView.reload()
                }
            } else if (lastReloadToken != reloadToken) {
                lastReloadToken = reloadToken
                requestedPageUrlRef.set(lastLoadedUrl)
                pageSettledRef.set(false)
                initialRedirectCountRef.set(0)
                webView.reload()
            }
        },
        onRelease = { webView ->
            destroyWebViewSafely(webView)
            if (webViewRef === webView) {
                webViewRef = null
                onWebViewBound(null)
            }
        },
        modifier = modifier,
    )
}

/** 从 assets/player.js 读取网页播放器脚本（提取标签、防弹窗、防内部跳转、去广告）。 */
private fun loadPlayerJsAsset(context: Context): String =
    runCatching {
        context.assets.open(PlayerPlaybackLogic.PLAYER_JS_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrDefault("")

/** 注入 assets/player.js；脚本自身幂等，重复注入不会重复安装监听。 */
private fun injectPlayerJs(webView: WebView, playerJs: String) {
    if (playerJs.isBlank()) return
    runCatching {
        webView.evaluateJavascript(playerJs, null)
        webView.evaluateJavascript(PlayerPlaybackLogic.buildWatchVideoEventsScript(), null)
    }
}

/**
 * 彻底停止并销毁 WebView，防止退出播放页或切换播放模式后网页音视频在后台继续播放。
 */
internal fun destroyWebViewSafely(webView: WebView) {
    runCatching {
        webView.evaluateJavascript(PlayerPlaybackLogic.buildStopMediaScript(), null)
    }
    runCatching {
        webView.stopLoading()
        webView.onPause()
        webView.loadUrl("about:blank")
        webView.clearHistory()
        webView.removeJavascriptInterface("CAPlayerBridge")
        webView.removeAllViews()
        webView.destroy()
    }
}

