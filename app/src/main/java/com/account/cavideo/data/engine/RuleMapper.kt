package com.account.cavideo.data.engine

import com.account.cavideo.data.model.ActorItem
import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.data.model.PlayerPageInfo
import com.account.cavideo.data.model.ResourceItem
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.VideoDetail
import com.account.cavideo.data.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject

object RuleMapper {

    fun mapRecordToVideoItem(
        record: Map<String, Any?>,
        source: SiteSource,
        baseUrl: String,
    ): VideoItem? {
        fun str(key: String): String = (record[key] as? String)?.trim().orEmpty()
        fun urlField(key: String): String {
            val raw = str(key)
            return if (raw.isNotEmpty()) WebParserEngine.resolveUrl(raw, baseUrl) else ""
        }

        val name = str("name").ifBlank { str("title") }
        val pic = urlField("pic").ifBlank { urlField("cover") }.ifBlank { urlField("img") }
        val url = urlField("url").ifBlank { urlField("href") }.ifBlank { urlField("link") }
        if (name.isBlank() && pic.isBlank() && url.isBlank()) return null

        val id = (url.ifBlank { "${source.id}:$name:$pic" }).hashCode().toString()
        val rawStrings = record.entries.mapNotNull { (key, value) ->
            val s = when (value) {
                is String -> value
                is Number, is Boolean -> value.toString()
                is Map<*, *> -> JSONObject(value).toString()
                is List<*> -> JSONArray(value).toString()
                else -> return@mapNotNull null
            }
            s.trim().takeIf { it.isNotEmpty() }?.let { key to it }
        }.toMap()

        return VideoItem(
            id = id,
            name = name.ifBlank { str("number").ifBlank { "" } },
            pic = pic,
            url = url,
            desc = str("desc"),
            date = str("date").ifBlank { str("lastDate") },
            duration = str("duration"),
            remark = str("remark").ifBlank { str("videos") },
            corner = str("corner"),
            type = str("type"),
            number = str("number"),
            maker = str("maker"),
            makerUrl = urlField("makerUrl"),
            brand = str("brand"),
            brandUrl = urlField("brandUrl"),
            series = str("series"),
            seriesUrl = urlField("seriesUrl"),
            director = str("director"),
            directorUrl = urlField("directorUrl"),
            actor = str("actor").ifBlank { str("alias") },
            actorUrl = urlField("actorUrl"),
            sourceRuleId = source.id,
            sourceRuleName = source.name,
            groupLabel = source.id,
            rawFields = rawStrings,
        )
    }

    fun mapRecordToVideoDetail(
        fallback: VideoItem,
        record: Map<String, Any?>,
        source: SiteSource,
        baseUrl: String,
    ): VideoDetail {
        val parsedItem = mapRecordToVideoItem(record, source, baseUrl)
        val mergedItem = if (parsedItem != null) {
            fallback.copy(
                name = parsedItem.name.ifBlank { fallback.name },
                pic = parsedItem.pic.ifBlank { fallback.pic },
                url = parsedItem.url.ifBlank { fallback.url },
                desc = parsedItem.desc.ifBlank { fallback.desc },
                date = parsedItem.date.ifBlank { fallback.date },
                duration = parsedItem.duration.ifBlank { fallback.duration },
                remark = parsedItem.remark.ifBlank { fallback.remark },
                type = parsedItem.type.ifBlank { fallback.type },
                number = parsedItem.number.ifBlank { fallback.number },
                maker = parsedItem.maker.ifBlank { fallback.maker },
                makerUrl = parsedItem.makerUrl.ifBlank { fallback.makerUrl },
                brand = parsedItem.brand.ifBlank { fallback.brand },
                brandUrl = parsedItem.brandUrl.ifBlank { fallback.brandUrl },
                series = parsedItem.series.ifBlank { fallback.series },
                seriesUrl = parsedItem.seriesUrl.ifBlank { fallback.seriesUrl },
                director = parsedItem.director.ifBlank { fallback.director },
                directorUrl = parsedItem.directorUrl.ifBlank { fallback.directorUrl },
                actor = parsedItem.actor.ifBlank { fallback.actor },
                actorUrl = parsedItem.actorUrl.ifBlank { fallback.actorUrl },
                rawFields = fallback.rawFields + parsedItem.rawFields,
            )
        } else fallback

        val actors = extractMapList(record["users"]).mapNotNull { m ->
            val aName = (m["name"] as? String)?.trim().orEmpty()
            if (aName.isBlank()) null
            else ActorItem(
                name = aName,
                pic = WebParserEngine.resolveUrl((m["pic"] as? String).orEmpty(), baseUrl),
                url = WebParserEngine.resolveUrl((m["url"] as? String).orEmpty(), baseUrl),
                alias = (m["alias"] as? String)?.trim().orEmpty(),
                desc = (m["desc"] as? String)?.trim().orEmpty(),
                age = (m["age"] as? String)?.trim().orEmpty(),
                height = (m["height"] as? String)?.trim().orEmpty(),
                bust = (m["bust"] as? String)?.trim().orEmpty(),
                hip = (m["hip"] as? String)?.trim().orEmpty(),
                waist = (m["waist"] as? String)?.trim().orEmpty(),
                videos = (m["videos"] as? String)?.trim().orEmpty(),
            )
        }

        val previews = extractMapList(record["preview"]).mapNotNull { m ->
            val p = (m["pic"] as? String)?.trim().orEmpty()
            if (p.isBlank()) null else WebParserEngine.resolveUrl(p, baseUrl)
        }.distinct()

        val works = extractMapList(record["works"]).mapNotNull { m ->
            mapRecordToVideoItem(m, source, baseUrl)?.copy(groupLabel = fallback.groupLabel)
        }

        val resources = extractMapList(record["resource"]).mapNotNull { m ->
            val rName = (m["name"] as? String)?.trim().orEmpty()
            val rUrl = WebParserEngine.resolveUrl((m["url"] as? String).orEmpty(), baseUrl)
            if (rName.isBlank() && rUrl.isBlank()) null
            else ResourceItem(
                name = rName.ifBlank { "资源链接" },
                url = rUrl,
                size = (m["sizes"] as? String)?.trim().orEmpty().ifBlank { (m["size"] as? String)?.trim().orEmpty() },
                date = (m["date"] as? String)?.trim().orEmpty(),
                type = (m["type"] as? String)?.trim().orEmpty(),
            )
        }

        val sources = parsePlaySources(record, baseUrl, fallback.url)
        val episodes = sources.flatMap { it.episodes }

        val playUrl = listOf(
            (record["playUrl"] as? String).orEmpty(),
            (record["videoUrl"] as? String).orEmpty(),
            episodes.firstOrNull()?.url.orEmpty(),
            mergedItem.url,
        ).firstOrNull { it.isNotBlank() }?.let { WebParserEngine.resolveUrl(it, baseUrl) }.orEmpty()

        val extraMeta = buildList {
            if (mergedItem.number.isNotBlank()) add("番号/编号" to mergedItem.number)
            if (mergedItem.date.isNotBlank()) add("发布时间" to mergedItem.date)
            if (mergedItem.duration.isNotBlank()) add("时长" to mergedItem.duration)
            if (mergedItem.type.isNotBlank()) add("分类" to mergedItem.type)
            if (mergedItem.director.isNotBlank()) add("导演" to mergedItem.director)
            if (mergedItem.maker.isNotBlank()) add("制作商" to mergedItem.maker)
            if (mergedItem.brand.isNotBlank()) add("厂牌" to mergedItem.brand)
            if (mergedItem.series.isNotBlank()) add("系列" to mergedItem.series)
        }

        return VideoDetail(
            item = mergedItem,
            detailRuleName = source.name,
            playUrl = playUrl,
            episodes = episodes,
            sources = sources,
            actors = actors,
            previews = previews,
            relatedWorks = works,
            resources = resources,
            extraMeta = extraMeta,
        )
    }

    fun isDirectMediaUrl(url: String): Boolean {
        val lower = url.lowercase().substringBefore('?')
        return lower.endsWith(".m3u8") ||
            lower.endsWith(".mp4") ||
            lower.endsWith(".webm") ||
            lower.endsWith(".mkv") ||
            lower.endsWith(".mov") ||
            lower.endsWith(".flv") ||
            lower.endsWith(".ts") ||
            lower.contains(".m3u8")
    }

    private val SOURCE_KEYS = listOf("source", "sources", "playSource", "playSources", "lines")
    private val EPISODE_LIST_KEYS = listOf("episode", "episodes", "items", "list", "playlist", "urls")
    private val FLAT_EPISODE_KEYS = listOf("episodes", "playlist", "episode")

    private fun text(value: Any?): String = when (value) {
        is String -> value.trim()
        is Number -> value.toString()
        else -> ""
    }

    /** 播放源下的剧集数组；没有嵌套剧集数组时返回 null（表示这是扁平的剧集条目）。 */
    private fun nestedEpisodeList(source: Map<String, Any?>): List<Any?>? {
        for (key in EPISODE_LIST_KEYS) {
            val v = source[key]
            if (v is List<*>) return v
        }
        return null
    }

    private fun parseEpisode(
        raw: Any?,
        index: Int,
        lineName: String,
        baseUrl: String,
        fallbackUrl: String,
    ): EpisodeItem? {
        if (raw is String) {
            val url = raw.trim()
            if (url.isBlank()) return null
            return EpisodeItem(name = "第${index + 1}集", url = WebParserEngine.resolveUrl(url, baseUrl), lineName = lineName)
        }
        val m = raw as? Map<*, *> ?: return null
        val name = text(m["name"]).ifBlank { text(m["title"]) }.ifBlank { "第${index + 1}集" }
        val rawUrl = listOf("url", "href", "link", "playUrl")
            .map { text(m[it]) }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val url = when {
            rawUrl.isNotBlank() -> WebParserEngine.resolveUrl(rawUrl, baseUrl)
            else -> fallbackUrl
        }
        if (url.isBlank() && text(m["name"]).isBlank() && text(m["title"]).isBlank()) return null
        return EpisodeItem(name = name, url = url, lineName = lineName)
    }

    /**
     * 解析视频详情里的播放源与播放集。
     *
     * 主要结构（source 为播放源数组，每个源下 episode 为播放集数组）：
     * "source": [{ "name": "红牛云播", "episode": [{ "name": "第01集", "url": "/yun/278588-5-1.html" }] }]
     *
     * 兼容：source 直接是扁平剧集数组 [{ name, url, line }]，或 episodes / playlist 扁平数组。
     * 剧集相对地址按详情页地址补全；剧集本身没有地址时沿用旧逻辑回退到详情条目地址。
     */
    fun parsePlaySources(
        record: Map<String, Any?>,
        baseUrl: String,
        fallbackUrl: String = "",
    ): List<PlaySource> {
        val result = mutableListOf<PlaySource>()
        val flat = mutableListOf<EpisodeItem>()

        val sourceKey = SOURCE_KEYS.firstOrNull { record[it] is List<*> || record[it] is Map<*, *> }
        if (sourceKey != null) {
            extractMapList(record[sourceKey]).forEachIndexed { sIdx, m ->
                val nested = nestedEpisodeList(m)
                if (nested != null) {
                    val sourceName = text(m["name"]).ifBlank { text(m["title"]) }.ifBlank { "播放源${sIdx + 1}" }
                    val eps = nested.mapIndexedNotNull { eIdx, e ->
                        parseEpisode(e, eIdx, sourceName, baseUrl, fallbackUrl)
                    }
                    if (eps.isNotEmpty() || text(m["name"]).isNotBlank()) {
                        result.add(PlaySource(name = sourceName, episodes = eps))
                    }
                } else {
                    val lineName = text(m["line"]).ifBlank { "默认线路" }
                    parseEpisode(m, flat.size, lineName, baseUrl, fallbackUrl)?.let { flat.add(it) }
                }
            }
            // source 为字符串数组等非对象列表时忽略
        }

        if (result.isEmpty()) {
            for (key in FLAT_EPISODE_KEYS) {
                val list = record[key] as? List<*> ?: continue
                list.forEach { e ->
                    val lineName = ((e as? Map<*, *>)?.let { text(it["line"]) }).orEmpty().ifBlank { "默认线路" }
                    parseEpisode(e, flat.size, lineName, baseUrl, fallbackUrl)?.let { flat.add(it) }
                }
            }
        }

        if (flat.isNotEmpty()) {
            flat.groupBy { it.lineName }.forEach { (line, eps) -> result.add(PlaySource(name = line, episodes = eps)) }
        }
        return result
    }

    private fun extractMapList(value: Any?): List<Map<String, Any?>> {
        return when (value) {
            is List<*> -> value.filterIsInstance<Map<String, Any?>>()
            is Map<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                listOf(value as Map<String, Any?>)
            }
            else -> emptyList()
        }
    }

    fun mapRecordToPlayerPage(record: Map<String, Any?>, baseUrl: String): PlayerPageInfo {
        fun abs(key: String): String {
            val raw = text(record[key])
            return if (raw.isEmpty()) "" else WebParserEngine.resolveUrl(raw, baseUrl)
        }
        val pageUrl = abs("url")
        // episode 在播放页里是当前集标题（字符串）；若是数组则交给 parsePlaySources 当作剧集列表。
        val episodeTitle = if (record["episode"] is List<*>) "" else text(record["episode"])
        val sources = parsePlaySources(record, baseUrl, pageUrl).map { source ->
            source.copy(
                episodes = source.episodes.mapIndexed { idx, ep ->
                    if (ep.name.isBlank()) ep.copy(name = "第" + (idx + 1) + "集") else ep
                },
            )
        }
        return PlayerPageInfo(
            src = abs("src"),
            nextSrc = abs("nextSrc"),
            url = pageUrl,
            nextUrl = abs("nextUrl"),
            preUrl = abs("preUrl"),
            episode = episodeTitle,
            name = text(record["name"]).ifBlank { text(record["title"]) },
            desc = text(record["desc"]),
            sources = sources,
        )
    }
}

