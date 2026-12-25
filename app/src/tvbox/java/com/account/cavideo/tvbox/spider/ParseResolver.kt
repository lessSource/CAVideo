package com.account.cavideo.tvbox.spider

import com.account.cavideo.tvbox.model.TvboxParse
import com.account.cavideo.tvbox.security.TvboxNetGuard
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** 用配置里的 parses 解析非直链播放地址 */
object ParseResolver {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    data class Result(val url: String, val headerJson: String = "")

    fun resolve(play: SpiderPlay, parses: List<TvboxParse>): Result {
        if (play.parse == 0 && play.url.isNotBlank() && looksDirect(play.url)) {
            return Result(play.url, play.headerJson)
        }
        if (play.urls.isNotEmpty()) {
            val first = play.urls.first().second
            if (looksDirect(first)) return Result(first, play.headerJson)
        }
        val target = play.url.ifBlank { play.urls.firstOrNull()?.second.orEmpty() }
        if (target.isBlank()) throw IllegalStateException("播放地址为空")
        if (play.parse == 0 && looksDirect(target)) return Result(target, play.headerJson)

        val jx = play.jx.trim()
        val candidates = buildList {
            if (jx.startsWith("http")) add(TvboxParse("jx", 1, jx))
            addAll(parses.filter { it.url.startsWith("http") })
        }
        if (candidates.isEmpty()) {
            if (looksDirect(target)) return Result(target, play.headerJson)
            throw IllegalStateException("需要解析但配置里没有可用的 parses")
        }
        var lastError: Exception? = null
        for (p in candidates) {
            try {
                return callParse(p, target)
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("解析失败")
    }

    private fun callParse(parse: TvboxParse, url: String): Result {
        val safeTarget = TvboxNetGuard.requireHttpUrl(url, "待解析播放地址")
        val encoded = URLEncoder.encode(safeTarget, "UTF-8")
        val join = if (parse.url.contains("?")) "&" else "?"
        val parseUrl = TvboxNetGuard.requireHttpUrl(parse.url, "解析地址")
        val full = parseUrl + join + "url=" + encoded
        val req = Request.Builder().url(full).header("User-Agent", "okhttp/4.12.0").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("解析 HTTP " + resp.code)
            val body = resp.body?.string().orEmpty()
            val parsed = parseResponse(body)
            if (parsed.url.isBlank()) throw IllegalStateException("解析结果没有 url")
            return parsed
        }
    }

    private fun parseResponse(body: String): Result {
        val text = body.trim()
        if (text.startsWith("http")) return Result(text.lineSequence().first().trim())
        val obj = runCatching { JSONObject(text) }.getOrNull()
            ?: throw IllegalStateException("解析返回不是 JSON")
        val url = obj.optString("url").ifBlank {
            obj.optJSONArray("url")?.optString(1).orEmpty()
        }
        val header = obj.optJSONObject("header")?.toString().orEmpty()
        return Result(url, header)
    }

    fun looksDirect(url: String): Boolean {
        val u = url.lowercase()
        return u.startsWith("http") && (
            u.contains(".m3u8") || u.contains(".mp4") || u.contains(".mkv") ||
                u.contains(".flv") || u.contains(".ts") || u.contains("/m3u8")
            )
    }
}
