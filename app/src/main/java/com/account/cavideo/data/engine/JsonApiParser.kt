package com.account.cavideo.data.engine

import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.JsonParseConfig
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.VideoDetail
import com.account.cavideo.data.model.VideoHomeCategory
import com.account.cavideo.data.model.VideoHomeData
import com.account.cavideo.data.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * 站点源 v2 JSON 接口解析器：
 * - 支持 "json" 自定义点路径映射
 * - 支持 "maccms" 苹果 CMS 标准 JSON 采集接口零配置解析
 */
object JsonApiParser {

    private val macCmsConfig = JsonParseConfig(
        list = "list",
        categories = "class",
        categoryName = "type_name",
        categoryId = "type_id",
        fields = linkedMapOf(
            "id" to "vod_id",
            "name" to "vod_name",
            "pic" to "vod_pic",
            "url" to "vod_id",
            "remark" to "vod_remarks",
            "desc" to "vod_content",
            "type" to "type_name",
            "date" to "vod_time",
            "duration" to "vod_duration",
        ),
        detailUrlTemplate = "?ac=detail&ids=\${id}",
    )

    fun parseMacCmsHome(rawJson: String, source: SiteSource, baseUrl: String): VideoHomeData =
        parseCustomHome(rawJson, macCmsConfig, source, baseUrl)

    fun parseMacCmsList(rawJson: String, source: SiteSource, baseUrl: String): List<VideoItem> =
        parseCustomList(rawJson, macCmsConfig, source, baseUrl)

    fun parseMacCmsDetail(
        rawJson: String,
        source: SiteSource,
        baseUrl: String,
        fallback: VideoItem? = null,
    ): VideoDetail {
        val root = parseRoot(rawJson)
        val list = readArray(root, "list")
        val itemObj = (0 until list.length()).firstNotNullOfOrNull { list.optJSONObject(it) }
            ?: (root as? JSONObject)
            ?: JSONObject()

        val id = readString(itemObj, "vod_id").ifBlank { fallback?.id.orEmpty() }
        val name = readString(itemObj, "vod_name").ifBlank { fallback?.name.orEmpty() }
        val pic = resolveIfPresent(readString(itemObj, "vod_pic"), baseUrl).ifBlank { fallback?.pic.orEmpty() }
        val remark = readString(itemObj, "vod_remarks").ifBlank { fallback?.remark.orEmpty() }
        val type = readString(itemObj, "type_name").ifBlank { fallback?.type.orEmpty() }
        val date = readString(itemObj, "vod_time").ifBlank { fallback?.date.orEmpty() }
        val duration = readString(itemObj, "vod_duration").ifBlank { fallback?.duration.orEmpty() }
        val desc = stripHtmlTags(readString(itemObj, "vod_content").ifBlank { readString(itemObj, "vod_blurb") })
            .ifBlank { fallback?.desc.orEmpty() }

        val actors = readString(itemObj, "vod_actor")
        val directors = readString(itemObj, "vod_director")
        val area = readString(itemObj, "vod_area")
        val year = readString(itemObj, "vod_year")
        val extraMeta = buildList {
            if (type.isNotBlank()) add("分类" to type)
            if (area.isNotBlank()) add("地区" to area)
            if (year.isNotBlank()) add("年份" to year)
            if (directors.isNotBlank()) add("导演" to directors)
            if (actors.isNotBlank()) add("主演" to actors)
            if (date.isNotBlank()) add("更新时间" to date)
        }

        val sources = parseMacCmsPlaySources(
            playFrom = readString(itemObj, "vod_play_from"),
            playUrl = readString(itemObj, "vod_play_url"),
            baseUrl = baseUrl,
        )
        val episodes = sources.flatMap { it.episodes }
        val firstPlay = episodes.firstOrNull()?.url.orEmpty()
        val detailUrl = fallback?.url?.ifBlank { buildDetailUrl(source, macCmsConfig, id, baseUrl) }
            ?: buildDetailUrl(source, macCmsConfig, id, baseUrl)

        val item = (fallback ?: VideoItem(id = id, name = name, pic = pic, url = detailUrl)).copy(
            id = id.ifBlank { fallback?.id.orEmpty() },
            name = name.ifBlank { fallback?.name.orEmpty() },
            pic = pic,
            url = detailUrl,
            desc = desc,
            date = date,
            type = type,
            duration = duration,
            remark = remark,
            director = directors.ifBlank { fallback?.director.orEmpty() },
            actor = actors.ifBlank { fallback?.actor.orEmpty() },
            sourceRuleId = source.id,
            sourceRuleName = source.name,
            groupLabel = source.id,
        )

        return VideoDetail(
            item = item,
            detailRuleName = source.name,
            playUrl = firstPlay,
            episodes = episodes,
            sources = sources,
            extraMeta = extraMeta,
        )
    }

    fun parseCustomHome(
        rawJson: String,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): VideoHomeData {
        val root = parseRoot(rawJson)
        val items = parseListFromRoot(root, config, source, baseUrl)
        val catArr = readArray(root, config.categories)
        val categories = buildList {
            for (i in 0 until catArr.length()) {
                val obj = catArr.optJSONObject(i) ?: continue
                val name = readString(obj, config.categoryName)
                val catId = readString(obj, config.categoryId)
                if (name.isBlank()) continue
                add(VideoHomeCategory(name = name, id = catId))
            }
        }
        return VideoHomeData(
            baseUrl = baseUrl,
            hot = items,
            categories = categories,
            filters = source.filters,
        )
    }

    fun parseCustomList(
        rawJson: String,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): List<VideoItem> = parseListFromRoot(parseRoot(rawJson), config, source, baseUrl)

    fun parseCustomDetail(
        rawJson: String,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
        fallback: VideoItem? = null,
    ): VideoDetail {
        val root = parseRoot(rawJson)
        val arr = readArray(root, config.list)
        val itemObj = (0 until arr.length()).firstNotNullOfOrNull { arr.optJSONObject(it) }
            ?: (root as? JSONObject)
            ?: JSONObject()
        val f = config.fields
        fun field(key: String): String = f[key]?.let { readString(itemObj, it) }.orEmpty()

        val id = field("id").ifBlank { fallback?.id.orEmpty() }
        val name = field("name").ifBlank { fallback?.name.orEmpty() }
        val pic = resolveIfPresent(field("pic"), baseUrl).ifBlank { fallback?.pic.orEmpty() }
        val desc = stripHtmlTags(field("desc")).ifBlank { fallback?.desc.orEmpty() }
        val playFrom = readString(itemObj, f["playFrom"] ?: "vod_play_from")
        val playUrlRaw = readString(itemObj, f["playUrl"] ?: "vod_play_url")
        val sources = if (playUrlRaw.contains("$") || playUrlRaw.contains("#")) {
            parseMacCmsPlaySources(playFrom, playUrlRaw, baseUrl)
        } else {
            val direct = resolveIfPresent(playUrlRaw, baseUrl)
            if (direct.isNotBlank()) listOf(PlaySource("默认线路", listOf(EpisodeItem("正片", direct, "默认线路"))))
            else emptyList()
        }
        val episodes = sources.flatMap { it.episodes }

        val item = (fallback ?: VideoItem(id = id, name = name, pic = pic, url = fallback?.url.orEmpty())).copy(
            id = id,
            name = name,
            pic = pic,
            desc = desc,
            date = field("date").ifBlank { fallback?.date.orEmpty() },
            type = field("type").ifBlank { fallback?.type.orEmpty() },
            duration = field("duration").ifBlank { fallback?.duration.orEmpty() },
            remark = field("remark").ifBlank { fallback?.remark.orEmpty() },
            sourceRuleId = source.id,
            sourceRuleName = source.name,
            groupLabel = source.id,
        )

        return VideoDetail(
            item = item,
            detailRuleName = source.name,
            playUrl = episodes.firstOrNull()?.url.orEmpty(),
            episodes = episodes,
            sources = sources,
        )
    }

    /**
     * 解析苹果 CMS 标准选集格式：
     * vod_play_from: "qq$$$m3u8"
     * vod_play_url:  "第1集$https://a.m3u8#第2集$https://b.m3u8$$$HD$https://c.m3u8"
     */
    fun parseMacCmsPlaySources(playFrom: String, playUrl: String, baseUrl: String): List<PlaySource> {
        if (playUrl.isBlank()) return emptyList()
        val sourceNames = playFrom.split("\$\$\$").map { it.trim() }
        val sourceGroups = playUrl.split("\$\$\$")
        return sourceGroups.mapIndexedNotNull { idx, group ->
            val lineName = sourceNames.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: "线路 ${idx + 1}"
            val episodes = group.split("#").mapNotNull { entry ->
                val trimmed = entry.trim()
                if (trimmed.isEmpty()) return@mapNotNull null
                val parts = trimmed.split("$", limit = 2)
                val (epName, rawUrl) = if (parts.size == 2) {
                    parts[0].trim().ifBlank { "正片" } to parts[1].trim()
                } else {
                    "正片" to parts[0].trim()
                }
                if (rawUrl.isBlank()) return@mapNotNull null
                EpisodeItem(name = epName, url = resolveIfPresent(rawUrl, baseUrl), lineName = lineName)
            }
            if (episodes.isEmpty()) return@mapIndexedNotNull null
            PlaySource(name = lineName, episodes = episodes)
        }
    }

    private fun parseListFromRoot(
        root: Any?,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): List<VideoItem> {
        val arr = readArray(root, config.list)
        val f = config.fields
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                fun field(key: String): String = f[key]?.let { readString(obj, it) }.orEmpty()
                val rawId = field("id")
                val name = field("name")
                val pic = resolveIfPresent(field("pic"), baseUrl)
                val rawUrl = field("url")
                val resolvedUrl = when {
                    rawUrl.startsWith("http://") || rawUrl.startsWith("https://") || rawUrl.startsWith("/") ->
                        resolveIfPresent(rawUrl, baseUrl)
                    config.detailUrlTemplate.isNotBlank() && (rawId.isNotBlank() || rawUrl.isNotBlank()) ->
                        buildDetailUrl(source, config, rawId.ifBlank { rawUrl }, baseUrl)
                    rawUrl.isNotBlank() -> rawUrl
                    else -> ""
                }
                if (name.isBlank() && resolvedUrl.isBlank()) continue
                add(
                    VideoItem(
                        id = rawId.ifBlank { "${source.id}_${resolvedUrl.hashCode()}" },
                        name = name.ifBlank { resolvedUrl },
                        pic = pic,
                        url = resolvedUrl,
                        date = field("date"),
                        type = field("type"),
                        duration = field("duration"),
                        desc = stripHtmlTags(field("desc")),
                        remark = field("remark"),
                        sourceRuleId = source.id,
                        sourceRuleName = source.name,
                        groupLabel = source.id,
                    ),
                )
            }
        }
    }

    private fun buildDetailUrl(
        source: SiteSource,
        config: JsonParseConfig,
        id: String,
        baseUrl: String,
    ): String {
        if (id.isBlank()) return ""
        val tpl = config.detailUrlTemplate.trim()
        if (tpl.isBlank()) return id
        val filled = tpl.replace("\${id}", id).replace("{id}", id)
        return SiteRequestBuilder.resolveUrl(filled, source.baseUrl.ifBlank { baseUrl })
    }

    private fun parseRoot(rawJson: String): Any {
        val text = rawJson.trim().removePrefix("\uFEFF")
        require(text.startsWith("{") || text.startsWith("[")) { "接口返回的不是有效 JSON" }
        return if (text.startsWith("[")) JSONArray(text) else JSONObject(text)
    }

    internal fun readPath(root: Any?, path: String): Any? {
        if (root == null) return null
        val clean = path.trim()
        if (clean.isEmpty() || clean == "$") return root
        var current: Any? = root
        for (segment in clean.split(".")) {
            if (segment.isBlank()) continue
            current = when (current) {
                is JSONObject -> current.opt(segment)
                is JSONArray -> segment.toIntOrNull()?.let { idx -> current.opt(idx) }
                else -> null
            }
            if (current == null || current == JSONObject.NULL) return null
        }
        return current
    }

    private fun readArray(root: Any?, path: String): JSONArray =
        (readPath(root, path) as? JSONArray) ?: JSONArray()

    private fun readString(root: Any?, path: String): String {
        val value = readPath(root, path) ?: return ""
        return when (value) {
            is String -> value.trim()
            is Number, is Boolean -> value.toString()
            else -> ""
        }
    }

    private fun resolveIfPresent(raw: String, baseUrl: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return WebParserEngine.resolveUrl(trimmed, baseUrl)
    }

    private fun stripHtmlTags(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
}
