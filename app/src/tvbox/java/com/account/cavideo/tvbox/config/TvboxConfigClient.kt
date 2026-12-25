package com.account.cavideo.tvbox.config

import com.account.cavideo.data.model.AppSettings
import com.account.cavideo.tvbox.model.TvboxConfig
import com.account.cavideo.tvbox.model.TvboxConfigException
import com.account.cavideo.tvbox.model.TvboxConfigParser
import com.account.cavideo.tvbox.security.TvboxNetGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object TvboxConfigClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    data class Loaded(
        val config: TvboxConfig,
        val rawJson: String,
        val finalUrl: String,
        val cleartext: Boolean,
    )

    fun normalizeUrl(input: String): String {
        val url = input.trim()
        return if (url.startsWith("http://", true) || url.startsWith("https://", true)) url else "http://" + url
    }

    suspend fun load(input: String, userAgent: String): Loaded = withContext(Dispatchers.IO) {
        val normalized = normalizeUrl(input)
        val safe = try {
            TvboxNetGuard.requireHttpUrl(normalized, "配置地址")
        } catch (e: IllegalArgumentException) {
            throw TvboxConfigException(e.message ?: "配置地址不合法")
        }
        val url = safe.toHttpUrlOrNull() ?: throw TvboxConfigException("地址格式不正确")
        val first = runCatching { fetch(url, userAgent.ifBlank { AppSettings.DEFAULT_UA }).parsed() }
        first.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it }
        if (first.isSuccess) return@withContext first.getOrThrow()
        runCatching { fetch(url, TVBOX_UA).parsed() }.getOrElse { throw first.exceptionOrNull()!! }
    }

    private class Fetched(val bytes: ByteArray, val finalUrl: String) {
        fun parsed() = Loaded(
            config = TvboxConfigParser.parse(bytes),
            rawJson = String(bytes, Charsets.UTF_8),
            finalUrl = finalUrl,
            cleartext = TvboxNetGuard.isCleartextHttp(finalUrl),
        )
    }

    private fun fetch(url: okhttp3.HttpUrl, userAgent: String): Fetched {
        // 跟随跳转后的最终 URL 也必须是 http/https
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        return client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw TvboxConfigException("请求失败：HTTP " + resp.code)
            val finalUrl = resp.request.url.toString()
            try {
                TvboxNetGuard.requireHttpUrl(finalUrl, "配置最终地址")
            } catch (e: IllegalArgumentException) {
                throw TvboxConfigException(e.message ?: "配置最终地址不合法")
            }
            val body = resp.body ?: throw TvboxConfigException("响应为空")
            val bytes = try {
                TvboxNetGuard.readBodyLimited(body, TvboxNetGuard.MAX_CONFIG_BYTES)
            } catch (e: Exception) {
                throw TvboxConfigException(e.message ?: "读取配置失败")
            }
            Fetched(bytes, finalUrl)
        }
    }

    private const val TVBOX_UA = "okhttp/4.12.0"
}
