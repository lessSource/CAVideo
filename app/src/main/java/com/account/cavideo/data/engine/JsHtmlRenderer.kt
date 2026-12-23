package com.account.cavideo.data.engine

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 用系统 WebView 执行页面 JS 后再取 HTML，对齐 WorkBench 无头浏览器的 executeJs 行为。
 * 由 MainViewModel 注入 Application Context。
 */
object JsHtmlRenderer {

    data class Request(
        val url: String,
        val userAgent: String,
        val waitSeconds: Int = 10,
        val headers: Map<String, String> = emptyMap(),
    )

    @Volatile
    var appContext: Context? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    suspend fun fetch(request: Request): WebParserHttpClient.HttpFetchResult {
        val ctx = appContext?.applicationContext
            ?: throw IllegalStateException("JS 渲染未初始化")
        val waitMs = normalizeWaitSeconds(request.waitSeconds) * 1000L
        val timeoutMs = waitMs + 20_000L
        val started = System.currentTimeMillis()
        return withTimeout(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val finished = AtomicBoolean(false)
                fun complete(result: Result<WebParserHttpClient.HttpFetchResult>) {
                    if (!finished.compareAndSet(false, true)) return
                    result.fold(
                        onSuccess = { cont.resume(it) },
                        onFailure = { cont.resumeWithException(it) },
                    )
                }
                mainHandler.post {
                    val webView = try {
                        createWebView(ctx, request.userAgent)
                    } catch (e: Exception) {
                        complete(Result.failure(e))
                        return@post
                    }
                    val chunks = HtmlChunks { html ->
                        // onChunk 在 JavaBridge 线程回调，WebView 只能在主线程访问。
                        mainHandler.post {
                            val finalUrl = webView.url?.takeIf { it.isNotBlank() && it != "about:blank" }
                                ?: request.url
                            destroyQuietly(webView)
                            if (html.isBlank()) {
                                complete(Result.failure(IllegalStateException("JS 渲染后页面为空")))
                            } else {
                                complete(
                                    Result.success(
                                        WebParserHttpClient.HttpFetchResult(
                                            finalUrl = finalUrl,
                                            statusCode = 200,
                                            html = html,
                                            htmlBytes = html.toByteArray(Charsets.UTF_8).size,
                                            elapsedMs = System.currentTimeMillis() - started,
                                        ),
                                    ),
                                )
                            }
                        }
                    }
                    webView.addJavascriptInterface(chunks, "CAHtmlChunks")
                    cont.invokeOnCancellation {
                        mainHandler.post { destroyQuietly(webView) }
                    }
                    val extractRunnable = Runnable {
                        if (!cont.isActive || finished.get()) {
                            destroyQuietly(webView)
                            return@Runnable
                        }
                        webView.evaluateJavascript(OUTER_HTML_JS, null)
                    }
                    webView.webViewClient = object : WebViewClient() {
                        private val scheduled = AtomicBoolean(false)
                        private fun scheduleExtract() {
                            if (!scheduled.compareAndSet(false, true)) return
                            mainHandler.postDelayed(extractRunnable, waitMs)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            scheduleExtract()
                        }

                        override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                            mainHandler.removeCallbacks(extractRunnable)
                            if (view != null) destroyQuietly(view)
                            complete(Result.failure(IllegalStateException("JS 渲染进程已退出")))
                            return true
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onReceivedError(
                            view: WebView?,
                            errorCode: Int,
                            description: String?,
                            failingUrl: String?,
                        ) {
                            super.onReceivedError(view, errorCode, description, failingUrl)
                            if (finished.get()) return
                            if (failingUrl == null || failingUrl == request.url || failingUrl == view?.url) {
                                mainHandler.removeCallbacks(extractRunnable)
                                destroyQuietly(webView)
                                complete(
                                    Result.failure(
                                        IllegalStateException(description?.ifBlank { null } ?: "JS 渲染加载失败"),
                                    ),
                                )
                            }
                        }
                    }
                    val headerMap = LinkedHashMap<String, String>()
                    request.headers.forEach { (k, v) -> if (k.isNotBlank()) headerMap[k] = v }
                    if (!headerMap.keys.any { it.equals("Referer", true) }) {
                        refererOf(request.url)?.let { headerMap["Referer"] = it }
                    }
                    try {
                        if (headerMap.isEmpty()) webView.loadUrl(request.url)
                        else webView.loadUrl(request.url, headerMap)
                    } catch (e: Exception) {
                        destroyQuietly(webView)
                        complete(Result.failure(e))
                    }
                }
            }
        }
    }

    fun normalizeWaitSeconds(raw: Int): Int = raw.coerceIn(0, 60)

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(context: Context, userAgent: String): WebView {
        return WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.blockNetworkImage = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.userAgentString = userAgent.ifBlank { settings.userAgentString }
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            // 未加入窗口的 WebView 默认没有尺寸，懒加载和按可见性渲染的内容不会出现。
            measure(
                View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2200, View.MeasureSpec.EXACTLY),
            )
            layout(0, 0, 1280, 2200)
            onResume()
            resumeTimers()
        }
    }

    private fun destroyQuietly(webView: WebView) {
        runCatching {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.webViewClient = WebViewClient()
            webView.destroy()
        }
    }

    private fun refererOf(url: String): String? = runCatching {
        val uri = android.net.Uri.parse(url)
        val scheme = uri.scheme ?: return null
        val host = uri.host ?: return null
        "$scheme://$host/"
    }.getOrNull()

    private class HtmlChunks(private val onDone: (String) -> Unit) {
        private val parts = ArrayList<String>()
        private val seen = ArrayList<Boolean>()
        private var received = 0
        private val done = AtomicBoolean(false)

        @JavascriptInterface
        fun onChunk(index: Int, total: Int, chunk: String) {
            if (done.get() || total <= 0 || index !in 0 until total) return
            val html: String
            synchronized(this) {
                if (parts.size != total) {
                    parts.clear()
                    seen.clear()
                    repeat(total) {
                        parts.add("")
                        seen.add(false)
                    }
                    received = 0
                }
                if (!seen[index]) {
                    seen[index] = true
                    received++
                }
                parts[index] = chunk
                if (received < total) return
                html = parts.joinToString("")
            }
            if (done.compareAndSet(false, true)) onDone(html)
        }
    }

    private const val OUTER_HTML_JS =
        "(function(){try{var html=document.documentElement?document.documentElement.outerHTML:(document.body?document.body.outerHTML:'');var size=120000;var total=Math.max(1,Math.ceil(html.length/size));for(var i=0;i<total;i++){CAHtmlChunks.onChunk(i,total,html.substr(i*size,size));}}catch(e){try{CAHtmlChunks.onChunk(0,1,'');}catch(_){}}})()"
}
