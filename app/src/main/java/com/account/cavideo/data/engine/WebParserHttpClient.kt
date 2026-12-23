package com.account.cavideo.data.engine

import com.account.cavideo.data.model.AppSettings
import com.account.cavideo.data.model.RequestParam
import com.account.cavideo.data.model.SavedWebParserRule
import com.account.cavideo.data.model.WebParserRunResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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

    suspend fun fetchRuleHtml(
        rule: SavedWebParserRule,
        overrideUrl: String? = null,
        overrideParams: List<RequestParam>? = null,
        userAgent: String = AppSettings.DEFAULT_UA,
    ): HttpFetchResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val rawUrl = (overrideUrl?.takeIf { it.isNotBlank() } ?: rule.url).trim()
        require(rawUrl.isNotEmpty()) { "规则请求地址为空" }

        val effectiveUa = rule.userAgent.trim().ifBlank { userAgent }.ifBlank { AppSettings.DEFAULT_UA }
        val headerMap = linkedMapOf<String, String>()
        rule.headers.filter { it.enabled && it.key.isNotBlank() }.forEach { h ->
            headerMap[h.key.trim()] = h.value
        }

        // 开启「需要 JS 渲染」时，用 WebView 执行页面脚本后再取 HTML（对齐 WorkBench Playwright）。
        if (rule.executeJs) {
            if (JsHtmlRenderer.appContext == null) {
                throw IllegalStateException("规则需要 JS 渲染，但渲染器尚未就绪")
            }
            // POST 等带 body 的请求仍走 HTTP；JS 渲染目前覆盖页面抓取主路径（GET）。
            val method = rule.method.uppercase().ifBlank { "GET" }
            val useBody = method in setOf("POST", "PUT", "PATCH") && rule.paramPlacement != "query"
            if (!useBody) {
                val params = (overrideParams ?: rule.queryParams).filter { it.enabled && it.key.isNotBlank() }
                val urlWithQuery = if (params.isNotEmpty()) {
                    val parsed = rawUrl.toHttpUrlOrNull()
                    if (parsed != null) {
                        val builder = parsed.newBuilder()
                        params.forEach { p -> builder.setQueryParameter(p.key.trim(), p.value) }
                        builder.build().toString()
                    } else rawUrl
                } else rawUrl
                return@withContext JsHtmlRenderer.fetch(
                    JsHtmlRenderer.Request(
                        url = urlWithQuery,
                        userAgent = effectiveUa,
                        waitSeconds = rule.waitSeconds,
                        headers = headerMap,
                    ),
                )
            }
        }

        val params = (overrideParams ?: rule.queryParams).filter { it.enabled && it.key.isNotBlank() }
        val method = rule.method.uppercase().ifBlank { "GET" }
        val useBody = method in setOf("POST", "PUT", "PATCH") && rule.paramPlacement != "query"

        val finalRequestUrl = if (!useBody && params.isNotEmpty()) {
            val parsed = rawUrl.toHttpUrlOrNull()
            if (parsed != null) {
                val builder = parsed.newBuilder()
                params.forEach { p ->
                    builder.setQueryParameter(p.key.trim(), p.value)
                }
                builder.build().toString()
            } else rawUrl
        } else rawUrl

        val reqBuilder = Request.Builder()
            .url(finalRequestUrl)
            .header("User-Agent", effectiveUa)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")

        rule.headers.filter { it.enabled && it.key.isNotBlank() }.forEach { h ->
            reqBuilder.header(h.key.trim(), h.value)
        }

        if (useBody) {
            val body = when {
                rule.contentType.contains("json", ignoreCase = true) -> {
                    val jsonStr = if (params.isNotEmpty()) {
                        JSONObject().apply {
                            params.forEach { p -> put(p.key.trim(), p.value) }
                        }.toString()
                    } else rule.body
                    jsonStr.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
                }
                params.isNotEmpty() -> {
                    FormBody.Builder().apply {
                        params.forEach { p -> add(p.key.trim(), p.value) }
                    }.build()
                }
                else -> {
                    rule.body.toRequestBody((rule.contentType.ifBlank { "application/x-www-form-urlencoded" }).toMediaTypeOrNull())
                }
            }
            reqBuilder.method(method, body)
        } else {
            reqBuilder.get()
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            val charset = detectCharset(resp.header("Content-Type"), bytes)
            val html = String(bytes, charset)
            val elapsed = System.currentTimeMillis() - start
            HttpFetchResult(
                finalUrl = resp.request.url.toString(),
                statusCode = resp.code,
                html = html,
                htmlBytes = bytes.size,
                elapsedMs = elapsed,
            )
        }
    }

    suspend fun runRule(
        rule: SavedWebParserRule,
        overrideUrl: String? = null,
        overrideParams: List<RequestParam>? = null,
        userAgent: String = AppSettings.DEFAULT_UA,
    ): WebParserRunResult {
        return try {
            val fetch = fetchRuleHtml(rule, overrideUrl, overrideParams, userAgent)
            val outcome = WebParserEngine.parseHtml(fetch.html, rule.tree, fetch.finalUrl)
            WebParserRunResult(
                finalUrl = fetch.finalUrl,
                statusCode = fetch.statusCode,
                elapsedMs = fetch.elapsedMs,
                htmlBytes = fetch.htmlBytes,
                records = outcome.records,
                logs = outcome.logs,
                error = outcome.error,
            )
        } catch (e: Exception) {
            WebParserRunResult(
                finalUrl = overrideUrl ?: rule.url,
                statusCode = 0,
                elapsedMs = 0L,
                htmlBytes = 0,
                records = emptyList(),
                logs = emptyList(),
                error = e.message ?: "网络请求失败",
            )
        }
    }

    private fun detectCharset(contentType: String?, bytes: ByteArray): Charset {
        if (contentType != null) {
            val m = Regex("""charset=([\\w-]+)""", RegexOption.IGNORE_CASE).find(contentType)
            val name = m?.groupValues?.getOrNull(1)
            if (!name.isNullOrBlank()) {
                runCatching { return Charset.forName(name) }
            }
        }
        val head = String(bytes, 0, minOf(bytes.size, 2048), Charsets.ISO_8859_1)
        val metaMatch = Regex("""charset=["']?([\\w-]+)""", RegexOption.IGNORE_CASE).find(head)
        val metaName = metaMatch?.groupValues?.getOrNull(1)
        if (!metaName.isNullOrBlank()) {
            runCatching { return Charset.forName(metaName) }
        }
        return Charsets.UTF_8
    }
}
