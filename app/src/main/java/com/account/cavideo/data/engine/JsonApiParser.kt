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

    private const val FIXED_VALUE_PREFIX = ":="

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
        // 默认 list 对不上时，兼容首页接口把推荐放在 data.recommend 的结构。
        val listArr = fixedStructure(config.list) ?: readArrayOrFallback(
            root,
            config.list,
            defaultPath = "list",
            fallbacks = listOf("data.recommend", "recommend", "data.list"),
        )
        val items = parseListFromArray(listArr, config, source, baseUrl)
        // 默认 class 对不上时，兼容首页接口把分类放在 data.categories 的结构。
        val catArr = fixedStructure(config.categories) ?: readArrayOrFallback(
            root,
            config.categories,
            defaultPath = "class",
            fallbacks = listOf("data.categories", "categories"),
        )
        val categories = buildList {
            for (i in 0 until catArr.length()) {
                val obj = catArr.optJSONObject(i) ?: continue
                val name = readStructureScalar(obj, config.categoryName)
                val catId = readStructureScalar(obj, config.categoryId)
                if (name.isBlank()) continue
                // 分类下的作品可能嵌在 videos 或 works 里，首页分类区要展示这些作品。
                val fixedWorks = fixedStructure(config.categoryWorks)
                val worksArr = if (fixedWorks != null) {
                    fixedWorks
                } else if (config.categoryWorks.isNotBlank()) {
                    obj.optJSONArray(config.categoryWorks) ?: JSONArray()
                } else {
                    sequenceOf("videos", "works", "list")
                        .mapNotNull { key -> obj.optJSONArray(key) }
                        .firstOrNull { it.length() > 0 }
                        ?: JSONArray()
                }
                add(
                    VideoHomeCategory(
                        name = name,
                        id = catId,
                        works = parseListFromArray(worksArr, config, source, baseUrl),
                    ),
                )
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
        val arr = fixedStructure(config.list) ?: readArray(root, config.list)
        val itemObj = (0 until arr.length()).firstNotNullOfOrNull { arr.optJSONObject(it) }
            ?: (root as? JSONObject)
            ?: JSONObject()
        val f = config.fields
        fun field(key: String): String = f[key]?.let { readMapped(itemObj, it) }.orEmpty()

        val id = field("id").ifBlank { fallback?.id.orEmpty() }
        val name = field("name").ifBlank { fallback?.name.orEmpty() }
        val picRaw = field("pic")
        val pic = (if (isFixedMapping(f["pic"]) && !looksLikeUrl(picRaw)) picRaw else resolveIfPresent(picRaw, baseUrl))
            .ifBlank { fallback?.pic.orEmpty() }
        val desc = stripHtmlTags(field("desc")).ifBlank { fallback?.desc.orEmpty() }
        val playFrom = readMapped(itemObj, f["playFrom"] ?: "vod_play_from")
        val playUrlRaw = readMapped(itemObj, f["playUrl"] ?: "vod_play_url")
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

    /**
     * 解析详情附加请求的响应：列表里每一项是一条播放线路。
     * 线路名优先用 sourceName 字段（如 site_name）；播放串含 $ 或 # 时按 MacCMS 选集格式解析，
     * 一项里有多组 $$$ 线路时，线路名写成「site_name-组名」。
     */
    fun parseDetailExtraSources(
        rawJson: String,
        extra: com.account.cavideo.data.model.DetailExtraRequest,
        baseUrl: String,
    ): List<PlaySource> {
        val root = parseRoot(rawJson)
        val listPath = extra.list.trim().ifBlank { "data" }
        val list = (readPath(root, listPath) as? JSONArray) ?: (root as? JSONArray) ?: JSONArray()
        val result = mutableListOf<PlaySource>()
        for (i in 0 until list.length()) {
            val obj = list.optJSONObject(i) ?: continue
            val siteName = readString(obj, extra.sourceName.trim().ifBlank { "site_name" })
            val playUrl = readString(obj, extra.playUrl.trim().ifBlank { "vod_play_url" })
            val playFrom = if (extra.playFrom.isBlank()) "" else readString(obj, extra.playFrom.trim())
            if (playUrl.isBlank()) continue
            if (playUrl.contains("$") || playUrl.contains("#")) {
                val parsed = parseMacCmsPlaySources(playFrom, playUrl, baseUrl)
                if (parsed.size == 1) {
                    val only = parsed.first()
                    result.add(if (siteName.isNotBlank()) only.renamed(siteName) else only)
                } else {
                    parsed.forEach { source ->
                        result.add(if (siteName.isNotBlank()) source.renamed("$siteName-${source.name}") else source)
                    }
                }
                continue
            }
            val direct = resolveIfPresent(playUrl, baseUrl)
            if (direct.isBlank()) continue
            val name = siteName.ifBlank { playFrom }.ifBlank { "线路 ${result.size + 1}" }
            result.add(PlaySource(name, listOf(EpisodeItem(name = "正片", url = direct, lineName = name))))
        }
        return result
    }

    private fun PlaySource.renamed(newName: String): PlaySource =
        copy(name = newName, episodes = episodes.map { it.copy(lineName = newName) })

    private fun parseListFromRoot(
        root: Any?,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): List<VideoItem> = parseListFromArray(fixedStructure(config.list) ?: readArray(root, config.list), config, source, baseUrl)

    private fun parseListFromArray(
        arr: JSONArray,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): List<VideoItem> {
        val f = config.fields
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                fun field(key: String): String = f[key]?.let { readMapped(obj, it) }.orEmpty()
                val rawId = field("id")
                val name = field("name")
                val picRaw = field("pic")
                // 固定值不是链接时原样使用
                val pic = if (isFixedMapping(f["pic"]) && !looksLikeUrl(picRaw)) picRaw else resolveIfPresent(picRaw, baseUrl)
                val rawUrl = field("url")
                val resolvedUrl = when {
                    rawUrl.startsWith("http://") || rawUrl.startsWith("https://") || rawUrl.startsWith("/") ->
                        resolveIfPresent(rawUrl, baseUrl)
                    // 固定的详情地址：不被详情 URL 模板覆盖
                    isFixedMapping(f["url"]) && rawUrl.isNotBlank() -> rawUrl
                    usableDetailUrlTemplate(config) && (rawId.isNotBlank() || rawUrl.isNotBlank()) ->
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

    /**
     * 详情 URL 模板应是地址，例如 /detail/${id}。
     * 如果填的是字段名本身（如 vod_id），不能把它当成相对路径拼到域名后面。
     */
    private fun usableDetailUrlTemplate(config: JsonParseConfig): Boolean {
        val tpl = config.detailUrlTemplate.trim()
        if (tpl.isBlank()) return false
        if (tpl.contains('{') || tpl.contains('/') || tpl.contains('?') || tpl.contains(':') || tpl.contains('.')) return true
        val fieldNames = config.fields.values.map { it.trim() }.filter { it.isNotBlank() && !it.startsWith(":=") }
        return tpl !in fieldNames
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

    private fun readArrayOrFallback(
        root: Any?,
        path: String,
        defaultPath: String,
        fallbacks: List<String>,
    ): JSONArray {
        val configured = readArray(root, path)
        if (configured.length() > 0) return configured
        val normalized = path.trim()
        if (normalized.isNotEmpty() && normalized != defaultPath) return configured
        for (fallback in fallbacks) {
            val arr = readArray(root, fallback)
            if (arr.length() > 0) return arr
        }
        return configured
    }

    /**
     * 字段对应的值默认是接口字段路径。
     * 以 ":=" 开头表示固定值（如 ":=国产"），直接返回固定内容；
     * 路径本身以 ":=" 开头时用 "=" 转义（"=:=foo"）。普通路径行为不变。
     */
    private fun readMapped(root: Any?, mapping: String): String {
        if (mapping.startsWith(FIXED_VALUE_PREFIX)) {
            return mapping.substring(FIXED_VALUE_PREFIX.length).trim()
        }
        val path = if (mapping.startsWith("=" + FIXED_VALUE_PREFIX)) mapping.substring(1) else mapping
        return readString(root, path)
    }

    /**
     * JSON 结构字段（list / categories / categoryWorks）的固定值：
     * 以 ":=" 开头时，后面是 JSON 字面量（数组或对象），直接作为结构，不再从接口返回里读取。
     * 数组直接使用；对象当作只有一项的数组。解析失败或不是数组/对象时返回空数组，不抛错。
     * 不是固定值时返回 null，调用方按原来的路径逻辑读取。
     */
    private fun fixedStructure(stored: String): JSONArray? {
        if (!stored.startsWith(FIXED_VALUE_PREFIX)) return null
        val text = stored.substring(FIXED_VALUE_PREFIX.length).trim()
        if (text.isEmpty()) return JSONArray()
        return try {
            when {
                text.startsWith("[") -> JSONArray(text)
                text.startsWith("{") -> JSONArray().put(JSONObject(text))
                else -> JSONArray()
            }
        } catch (_: Exception) {
            JSONArray()
        }
    }

    /** 标量结构字段（categoryName / categoryId）：固定值直接返回，否则按原来的路径逻辑读取 */
    private fun readStructureScalar(obj: JSONObject, stored: String): String {
        if (stored.startsWith(FIXED_VALUE_PREFIX)) {
            return stored.substring(FIXED_VALUE_PREFIX.length).trim()
        }
        val path = if (stored.startsWith("=" + FIXED_VALUE_PREFIX)) stored.substring(1) else stored
        return readString(obj, path)
    }

    private fun isFixedMapping(mapping: String?): Boolean =
        mapping != null && mapping.startsWith(FIXED_VALUE_PREFIX)

    private fun looksLikeUrl(value: String): Boolean =
        value.startsWith("http://") || value.startsWith("https://") || value.startsWith("//") || value.startsWith("/")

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
