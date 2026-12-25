package com.account.cavideo.data.engine

import com.account.cavideo.data.model.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit

object WebParserHttpClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    data class HttpFetchResult(
        val finalUrl: String,
        val statusCode: Int,
        val html: String,
        val htmlBytes: Int,
        val elapsedMs: Long,
    )

    suspend fun fetchBuiltRequest(built: BuiltSiteRequest): HttpFetchResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val rawUrl = built.url.trim()
        require(rawUrl.isNotEmpty()) { "请求地址为空" }

        val effectiveUa = built.userAgent.trim().ifBlank { AppSettings.DEFAULT_UA }
        val method = built.method.uppercase().ifBlank { "GET" }
        val useBody = method in setOf("POST", "PUT", "PATCH")

        if (built.executeJs && !useBody) {
            if (JsHtmlRenderer.appContext == null) {
                throw IllegalStateException("规则需要 JS 渲染，但渲染器尚未就绪")
            }
            return@withContext JsHtmlRenderer.fetch(
                JsHtmlRenderer.Request(
                    url = rawUrl,
                    userAgent = effectiveUa,
                    waitSeconds = built.waitSeconds,
                    headers = built.headers,
                ),
            )
        }

        val reqBuilder = Request.Builder()
            .url(rawUrl)
            .header("User-Agent", effectiveUa)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,text/plain;q=0.8,*/*;q=0.1")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")

        built.headers.forEach { (k, v) ->
            if (k.isNotBlank()) reqBuilder.header(k.trim(), v)
        }

        if (useBody) {
            val body = when {
                built.contentType.contains("json", ignoreCase = true) -> {
                    val jsonStr = if (built.body.isNotEmpty()) {
                        JSONObject(built.body).toString()
                    } else built.rawBody
                    jsonStr.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
                }
                built.body.isNotEmpty() -> {
                    FormBody.Builder().apply {
                        built.body.forEach { (k, v) -> add(k.trim(), v) }
                    }.build()
                }
                else -> {
                    built.rawBody.toRequestBody(
                        built.contentType.ifBlank { "application/x-www-form-urlencoded" }.toMediaTypeOrNull(),
                    )
                }
            }
            reqBuilder.method(method, body)
        } else {
            reqBuilder.get()
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            val charset = detectCharset(resp.header("Content-Type"), bytes)
            val text = String(bytes, charset)
            HttpFetchResult(
                finalUrl = resp.request.url.toString(),
                statusCode = resp.code,
                html = text,
                htmlBytes = bytes.size,
                elapsedMs = System.currentTimeMillis() - start,
            )
        }
    }

    private fun detectCharset(contentType: String?, bytes: ByteArray): Charset {
        val headerCharset = contentType
            ?.let { Regex("charset=([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE).find(it)?.groupValues?.getOrNull(1) }
        if (!headerCharset.isNullOrBlank()) {
            runCatching { return Charset.forName(headerCharset) }
        }
        val head = String(bytes.copyOfRange(0, minOf(bytes.size, 2048)), Charsets.ISO_8859_1)
        val metaCharset = Regex("charset=['\"]?([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE)
            .find(head)?.groupValues?.getOrNull(1)
        if (!metaCharset.isNullOrBlank()) {
            runCatching { return Charset.forName(metaCharset) }
        }
        return Charsets.UTF_8
    }
}
