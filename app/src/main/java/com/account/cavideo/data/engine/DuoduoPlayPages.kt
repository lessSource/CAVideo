package com.account.cavideo.data.engine

import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.data.model.SiteEndpointType
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.VideoDetail
import com.account.cavideo.data.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder

/**
 * 多多影视站内播放：
 * 站内线路（decode_status 为 1 或 2）的选集不是播放地址，而是加密 token，或第三方网页地址。
 * 这里不解码，而是按官网路由改写成站内播放页
 *   {站点根地址}/play/{vod_id}#sid={原始线路标识}&nid={该线路内从 1 开始的集序号}
 * 交给现有 WebView 提取播放。站外直链（decode_status 为 0 的 m3u8 等）保持原样，继续原生播放。
 *
 * sid：主详情线路用 vod_play_from 原始标识（如 BBA）；附加接口 search_aggregate 的线路用 site_key
 * （如 site_1792431400_co），与官网前端一致。
 */
object DuoduoPlayPages {
    const val SOURCE_ID = "duoduo"
    private const val SOURCE_NAME = "多多影视"

    /** 多多影视详情请求配置的桌面 UA；Android UA 打开播放页会被前端跳到 /app.html。 */
    const val DESKTOP_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val PLAY_PAGE_REGEX = Regex("""^https?://[^/]+/play/[^/?#]+#sid=[^&]+&nid=\d+""", RegexOption.IGNORE_CASE)

    fun isDuoduo(source: SiteSource): Boolean =
        source.id.trim().equals(SOURCE_ID, ignoreCase = true) || source.name.trim() == SOURCE_NAME

    fun isDuoduoItem(item: VideoItem): Boolean =
        item.sourceRuleId.trim().equals(SOURCE_ID, ignoreCase = true) ||
            item.groupLabel.trim().equals(SOURCE_ID, ignoreCase = true) ||
            item.sourceRuleName.trim() == SOURCE_NAME

    /** 是否为多多影视站内播放页（带 #sid=&nid=）。 */
    fun isDuoduoPlayPage(url: String): Boolean = PLAY_PAGE_REGEX.containsMatchIn(url.trim())

    /**
     * 旧版本观看历史里保存的错误地址：token 被当成相对路径拼到了详情接口目录下，
     * 形如 {host}/api.php/web/vod/<token>，请求必然 404。能还原时按历史线路和集数续播，否则在播放页使用默认线路。
     */
    fun isLegacyBrokenHistoryUrl(sourceRuleId: String, groupLabel: String, sourceRuleName: String, playUrl: String): Boolean {
        val duoduo = sourceRuleId.trim().equals(SOURCE_ID, ignoreCase = true) ||
            groupLabel.trim().equals(SOURCE_ID, ignoreCase = true) ||
            sourceRuleName.trim() == SOURCE_NAME
        if (!duoduo) return false
        val url = playUrl.trim()
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return false
        val path = runCatching { URI(url).path.orEmpty() }.getOrDefault("")
        val marker = "/api.php/web/vod/"
        val idx = path.indexOf(marker)
        if (idx < 0) return false
        val tail = path.substring(idx + marker.length)
        return tail.isNotBlank() && !tail.startsWith("get_detail")
    }

    /** 多多影视 WebView 使用的 UA：优先详情端点配置的 UA，否则用桌面 Chrome UA。 */
    fun webUserAgent(sources: List<SiteSource>): String {
        val configured = sources.firstOrNull { isDuoduo(it) }
            ?.endpoint(SiteEndpointType.DETAIL)?.request?.userAgent?.trim().orEmpty()
        return configured.ifBlank { DESKTOP_UA }
    }

    fun siteRoot(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return runCatching {
            val uri = URI(trimmed)
            if (uri.scheme != null && uri.rawAuthority != null) "${uri.scheme}://${uri.rawAuthority}" else trimmed
        }.getOrDefault(trimmed)
    }

    fun buildPlayPageUrl(root: String, vodId: String, sid: String, nid: Int): String {
        val encodedSid = URLEncoder.encode(sid.trim(), "UTF-8").replace("+", "%20")
        return "$root/play/${vodId.trim()}#sid=$encodedSid&nid=$nid"
    }

    /**
     * 改写主详情线路。detailJson 为详情接口原始响应（读取顶层 vodplayer 的 decode_status）。
     */
    fun rewriteDetail(detail: VideoDetail, source: SiteSource, detailJson: String, vodIdHint: String = ""): VideoDetail {
        if (!isDuoduo(source) || detail.sources.isEmpty()) return detail
        val root = siteRoot(source.baseUrl)
        val vodId = detail.item.id.trim().ifBlank { vodIdHint.trim() }
        if (root.isBlank() || vodId.isBlank() || vodId.startsWith("http")) return detail
        val decodeByFrom = readVodPlayerDecodeStatus(detailJson)
        val newSources = detail.sources.map { src ->
            // 主详情线路名就是 vod_play_from 原始标识
            val sid = src.name.trim()
            val status = decodeByFrom[sid]
            rewriteSource(src, root, vodId, sid, status)
        }
        return detail.withSources(newSources)
    }

    /**
     * 改写附加接口（search_aggregate）线路。extraSources 为 JsonApiParser.parseDetailExtraSources 的结果，
     * 这里按同样的规则重新遍历原始响应，把每条结果线路对应回原始项，取 site_key 作为 sid。
     */
    fun rewriteExtraSources(
        extraSources: List<PlaySource>,
        source: SiteSource,
        extra: com.account.cavideo.data.model.DetailExtraRequest,
        extraJson: String,
        vodId: String,
    ): List<PlaySource> {
        if (!isDuoduo(source) || extraSources.isEmpty()) return extraSources
        val root = siteRoot(source.baseUrl)
        val id = vodId.trim()
        if (root.isBlank() || id.isBlank() || id.startsWith("http")) return extraSources
        val origins = extraOrigins(extraJson, extra)
        if (origins.size != extraSources.size) return extraSources
        return extraSources.mapIndexed { i, src ->
            val origin = origins[i]
            val sid = origin.siteKey.ifBlank { origin.playFrom }.ifBlank { origin.siteName }
            rewriteSource(src, root, id, sid, origin.decodeStatus)
        }
    }

    private fun rewriteSource(src: PlaySource, root: String, vodId: String, sid: String, decodeStatus: String?): PlaySource {
        if (sid.isBlank()) return src
        val episodes = src.episodes.mapIndexed { index, ep ->
            if (needsPlayPage(ep.url, decodeStatus)) {
                ep.copy(url = buildPlayPageUrl(root, vodId, sid, index + 1))
            } else ep
        }
        return if (episodes == src.episodes) src else src.copy(episodes = episodes)
    }

    private fun needsPlayPage(url: String, decodeStatus: String?): Boolean {
        val u = url.trim()
        if (u.isBlank() || isDuoduoPlayPage(u)) return false
        if (RuleMapper.isDirectMediaUrl(u)) return false
        return when (decodeStatus) {
            "0" -> false
            "1", "2" -> true
            // 没有 decode_status 时：token 被拼成了详情接口目录下的地址，或根本不是 http 链接
            else -> (!u.startsWith("http://", true) && !u.startsWith("https://", true)) ||
                runCatching { URI(u).path.orEmpty().contains("/api.php/web/vod/") }.getOrDefault(false)
        }
    }

    private fun readVodPlayerDecodeStatus(detailJson: String): Map<String, String> {
        val root = runCatching { JSONObject(detailJson.trim().removePrefix("\uFEFF")) }.getOrNull() ?: return emptyMap()
        val arr = root.optJSONArray("vodplayer") ?: return emptyMap()
        val map = HashMap<String, String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val from = obj.optString("from", "").trim()
            if (from.isBlank()) continue
            map[from] = normalizeStatus(obj.opt("decode_status")) ?: "0"
        }
        return map
    }

    private data class ExtraOrigin(
        val siteKey: String,
        val siteName: String,
        val playFrom: String,
        val decodeStatus: String?,
    )

    /** 复刻 parseDetailExtraSources 的产出顺序，得到每条结果线路对应的原始项。 */
    private fun extraOrigins(extraJson: String, extra: com.account.cavideo.data.model.DetailExtraRequest): List<ExtraOrigin> {
        val text = extraJson.trim().removePrefix("\uFEFF")
        val root: Any = runCatching { if (text.startsWith("[")) JSONArray(text) else JSONObject(text) }.getOrNull() ?: return emptyList()
        val listPath = extra.list.trim().ifBlank { "data" }
        val list = (JsonApiParser.readPath(root, listPath) as? JSONArray) ?: (root as? JSONArray) ?: JSONArray()
        val result = mutableListOf<ExtraOrigin>()
        for (i in 0 until list.length()) {
            val obj = list.optJSONObject(i) ?: continue
            val siteName = obj.optString(extra.sourceName.trim().ifBlank { "site_name" }, "").trim()
            val playUrl = obj.optString(extra.playUrl.trim().ifBlank { "vod_play_url" }, "").trim()
            val playFrom = if (extra.playFrom.isBlank()) "" else obj.optString(extra.playFrom.trim(), "").trim()
            if (playUrl.isBlank()) continue
            val siteKey = obj.optString("site_key", "").trim()
            val status = normalizeStatus(obj.opt("decode_status"))
                ?: if (siteKey.isNotBlank() && DECODE_SUFFIXES.any { siteKey.lowercase().endsWith("_$it") }) "1" else "0"
            val origin = ExtraOrigin(siteKey, siteName, playFrom, status)
            if (playUrl.contains("$") || playUrl.contains("#")) {
                val groups = countParsedGroups(playUrl)
                repeat(groups) { result.add(origin) }
                continue
            }
            result.add(origin)
        }
        return result
    }

    private val DECODE_SUFFIXES = listOf("qq", "qiyi", "youku", "mgtv", "bilibili")

    private fun countParsedGroups(playUrl: String): Int {
        val groups = playUrl.split("\$\$\$")
        return groups.count { group ->
            group.split("#").any { entry ->
                val trimmed = entry.trim()
                if (trimmed.isEmpty()) return@any false
                val parts = trimmed.split("$", limit = 2)
                val rawUrl = if (parts.size == 2) parts[1].trim() else parts[0].trim()
                rawUrl.isNotBlank()
            }
        }
    }

    private fun normalizeStatus(value: Any?): String? = when (value) {
        null, JSONObject.NULL -> null
        is Number -> value.toInt().toString().takeIf { it == "0" || it == "1" || it == "2" }
        is String -> value.trim().takeIf { it == "0" || it == "1" || it == "2" }
        else -> null
    }

    private fun VideoDetail.withSources(newSources: List<PlaySource>): VideoDetail {
        if (newSources == sources) return this
        val newEpisodes = newSources.flatMap { it.episodes }
        val firstOld = sources.firstOrNull()?.episodes?.firstOrNull()?.url.orEmpty()
        val newPlayUrl = if (playUrl.isBlank() || playUrl == firstOld) {
            newEpisodes.firstOrNull()?.url.orEmpty().ifBlank { playUrl }
        } else {
            // playUrl 指向某一集时，换成同一位置改写后的地址
            val idx = sources.flatMap { it.episodes }.indexOfFirst { it.url == playUrl }
            if (idx >= 0) newEpisodes.getOrNull(idx)?.url ?: playUrl else playUrl
        }
        return copy(sources = newSources, episodes = newEpisodes, playUrl = newPlayUrl)
    }
}

data class DuoduoSelection(
    val episode: com.account.cavideo.data.model.EpisodeItem,
    val restoredFromHistory: Boolean = false,
)

data class DuoduoDirectState(
    val session: Long,
    val item: com.account.cavideo.data.model.VideoItem,
    val history: com.account.cavideo.data.model.WatchHistoryItem?,
    val loading: Boolean = true,
    val error: String? = null,
)

object DuoduoDirectSelection {
    fun sources(detail: com.account.cavideo.data.model.VideoDetail): List<com.account.cavideo.data.model.PlaySource> {
        val raw = detail.sources.ifEmpty {
            detail.episodes.groupBy { it.lineName }.map { (name, eps) ->
                com.account.cavideo.data.model.PlaySource(name = name, episodes = eps)
            }
        }
        val result = raw.mapIndexedNotNull { index, src ->
            val name = src.name.ifBlank { src.episodes.firstOrNull()?.lineName.orEmpty() }
                .ifBlank { "线路 " + (index + 1) }
            val eps = src.episodes.filter { it.url.isNotBlank() }.map { it.copy(lineName = name) }
            if (eps.isEmpty()) null else com.account.cavideo.data.model.PlaySource(name, eps)
        }
        if (result.isNotEmpty()) return result
        return if (detail.playUrl.isNotBlank()) {
            listOf(com.account.cavideo.data.model.PlaySource(
                "默认线路",
                listOf(com.account.cavideo.data.model.EpisodeItem("正片", detail.playUrl, "默认线路")),
            ))
        } else emptyList()
    }

    fun select(
        sources: List<com.account.cavideo.data.model.PlaySource>,
        history: com.account.cavideo.data.model.WatchHistoryItem?,
    ): DuoduoSelection? {
        if (sources.isEmpty()) return null
        val inSite = sources.firstOrNull { src -> src.episodes.any { DuoduoPlayPages.isDuoduoPlayPage(it.url) } }
        val defaultSource = inSite ?: sources.first()
        val fallback = DuoduoSelection(defaultSource.episodes.first())
        if (history == null) return fallback
        val url = history.playUrl.trim()
        val epName = history.episodeName.trim()
        if (url.isEmpty() && epName.isEmpty()) return fallback

        if (url.isNotEmpty()) {
            for (src in sources) {
                val exact = src.episodes.firstOrNull { it.url.trim() == url }
                if (exact != null) return DuoduoSelection(exact, true)
            }
        }

        if (DuoduoPlayPages.isDuoduoPlayPage(url)) {
            val sid = fragmentParam(url, "sid")
            val nid = fragmentParam(url, "nid")
            val sameLine = sources.firstOrNull { src ->
                src.episodes.any { DuoduoPlayPages.isDuoduoPlayPage(it.url) && fragmentParam(it.url, "sid") == sid }
            }
            if (sameLine != null) {
                val same = sameLine.episodes.firstOrNull { fragmentParam(it.url, "nid") == nid }
                if (same != null) return DuoduoSelection(same, true)
                findEpisode(sameLine, epName)?.let { return DuoduoSelection(it, true) }
                return DuoduoSelection(sameLine.episodes.first())
            }
            return restoreEpisode(defaultSource, epName) ?: fallback
        }

        if (DuoduoPlayPages.isLegacyBrokenHistoryUrl("duoduo", "duoduo", "", url)) {
            val path = runCatching { java.net.URI(url).path.orEmpty() }.getOrDefault(url)
            val token = path.substringAfter("/api.php/web/vod/")
            val prefix = token.substringBefore("_", "").trim()
            val legacyLine = if (prefix.isNotEmpty()) {
                sources.filter { it.name.trim().equals(prefix, ignoreCase = true) }.singleOrNull()
            } else null
            // 旧记录没有保存线路名；能从 token 前缀和集名还原就还原，否则回到第一条站内线路。
            val line = legacyLine ?: defaultSource
            return restoreEpisode(line, epName) ?: DuoduoSelection(line.episodes.first())
        }

        // 站外直链仍可原生播放；附加线路请求失败时也保留历史里的直链。
        if ((url.startsWith("http://", true) || url.startsWith("https://", true)) &&
            RuleMapper.isDirectMediaUrl(url)
        ) {
            return DuoduoSelection(
                com.account.cavideo.data.model.EpisodeItem(epName.ifBlank { "正片" }, url),
                true,
            )
        }

        return restoreEpisode(defaultSource, epName) ?: fallback
    }

    private fun restoreEpisode(
        source: com.account.cavideo.data.model.PlaySource,
        name: String,
    ): DuoduoSelection? = findEpisode(source, name)?.let { DuoduoSelection(it, true) }

    private fun findEpisode(
        source: com.account.cavideo.data.model.PlaySource,
        name: String,
    ): com.account.cavideo.data.model.EpisodeItem? {
        if (name.isBlank()) return null
        source.episodes.firstOrNull { it.name.trim() == name.trim() }?.let { return it }
        val n = number(name) ?: return null
        return source.episodes.filter { number(it.name) == n }.singleOrNull()
    }

    private fun number(name: String): Int? =
        Regex("""^(?:第)?\s*(\d+)\s*(?:集|话|期)?$""").matchEntire(name.trim())?.groupValues?.get(1)?.toIntOrNull()

    private fun fragmentParam(url: String, key: String): String {
        val fragment = url.substringAfter("#", "")
        val part = fragment.split("&").firstOrNull { it.startsWith(key + "=") }.orEmpty()
        val value = part.substringAfter("=", "")
        return runCatching { java.net.URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    }
}
