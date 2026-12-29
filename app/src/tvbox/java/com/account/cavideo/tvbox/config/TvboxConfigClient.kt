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
        loadWithFallback(userAgent.ifBlank { AppSettings.DEFAULT_UA }) { ua -> fetch(url, ua).parsed() }
    }

    /**
     * 先用 okhttp UA 请求：多数 TVBox 配置源只对 okhttp 返回真正的配置，对浏览器 UA 返回网页。
     * 失败或解析不出配置时，再用自定义 UA 试一次。两次都失败时把两个原因都报出来。
     */
    internal fun <T> loadWithFallback(fallbackUa: String, attempt: (String) -> T): T {
        val primary = try {
            return attempt(TVBOX_UA)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            e
        }
        if (fallbackUa.isBlank() || fallbackUa == TVBOX_UA) throw primary
        try {
            return attempt(fallbackUa)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val a = reason(primary)
            val b = reason(e)
            val merged = TvboxConfigException(
                if (a == b) a else a + "（备用 UA 重试也失败：" + b + "）",
            )
            merged.initCause(primary)
            merged.addSuppressed(e)
            throw merged
        }
    }

    private fun reason(e: Throwable): String = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName

    private class Fetched(val bytes: ByteArray, val finalUrl: String) {
        fun parsed(): Loaded {
            val decoded = TvboxConfigParser.decode(bytes, finalUrl)
            return Loaded(
                config = decoded.config,
                rawJson = decoded.json,
                finalUrl = finalUrl,
                cleartext = TvboxNetGuard.isCleartextHttp(finalUrl),
            )
        }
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

    internal const val TVBOX_UA = "okhttp/4.12.0"
}
