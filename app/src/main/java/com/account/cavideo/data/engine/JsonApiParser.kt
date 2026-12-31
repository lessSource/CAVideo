package com.account.cavideo.data.engine

import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.JsonParseConfig
import com.account.cavideo.data.model.JsonParseNode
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

    private val macCmsFields = linkedMapOf(
        "id" to "vod_id",
        "name" to "vod_name",
        "pic" to "vod_pic",
        "url" to "vod_id",
        "remark" to "vod_remarks",
        "desc" to "vod_content",
        "type" to "type_name",
        "date" to "vod_time",
        "duration" to "vod_duration",
    )

    private val macCmsHomeConfig = JsonParseConfig(
        tree = JsonParseNode(
            path = "$",
            multiple = false,
            children = listOf(
                JsonParseNode(attachKey = "hot", path = "list", multiple = true, fields = macCmsFields),
                JsonParseNode(attachKey = "categories", path = "class", multiple = true, fields = linkedMapOf("name" to "type_name", "id" to "type_id")),
            ),
        ),
        detailUrlTemplate = "?ac=detail&ids=\${id}",
    )

    private val macCmsListConfig = JsonParseConfig(
        tree = JsonParseNode(path = "list", multiple = true, fields = macCmsFields),
        detailUrlTemplate = "?ac=detail&ids=\${id}",
    )

    private val macCmsConfig = macCmsListConfig

    fun parseMacCmsHome(rawJson: String, source: SiteSource, baseUrl: String): VideoHomeData =
        parseCustomHome(rawJson, macCmsHomeConfig, source, baseUrl)

    fun parseMacCmsList(rawJson: String, source: SiteSource, baseUrl: String): List<VideoItem> =
        parseCustomList(rawJson, macCmsListConfig, source, baseUrl)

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
        val tree = config.tree?.takeIf { it.hasRule() }
            ?: return VideoHomeData(baseUrl = baseUrl, filters = source.filters)
        return parseHomeFromTree(parseRoot(rawJson), tree, config, source, baseUrl)
    }

    fun parseCustomList(
        rawJson: String,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): List<VideoItem> {
        val tree = config.tree?.takeIf { it.hasRule() } ?: return emptyList()
        return parseListFromTree(parseRoot(rawJson), tree, config, source, baseUrl)
    }

    fun parseCustomDetail(
        rawJson: String,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
        fallback: VideoItem? = null,
    ): VideoDetail {
        val tree = config.tree?.takeIf { it.hasRule() }
        if (tree != null) {
            return parseDetailFromTree(parseRoot(rawJson), tree, config, source, baseUrl, fallback)
        }
        val item = (fallback ?: VideoItem(id = "", name = "", pic = "", url = "")).copy(
            sourceRuleId = source.id,
            sourceRuleName = source.name,
            groupLabel = source.id,
        )
        return VideoDetail(item = item, detailRuleName = source.name)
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

    /**
     * 详情 URL 模板应是地址，例如 /detail/${id}。
     * 如果填的是字段名本身（如 vod_id），不能把它当成相对路径拼到域名后面。
     */
    private fun usableDetailUrlTemplate(config: JsonParseConfig, fields: Map<String, String>): Boolean {
        val tpl = config.detailUrlTemplate.trim()
        if (tpl.isBlank()) return false
        if (tpl.contains('{') || tpl.contains('/') || tpl.contains('?') || tpl.contains(':') || tpl.contains('.')) return true
        val fieldNames = fields.values.map { it.trim() }.filter { it.isNotBlank() && !it.startsWith(":=") }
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
        val segments = clean.split('.').filter { it.isNotEmpty() }
        return readSegments(root, segments, 0)
    }

    private fun readSegments(current: Any?, segments: List<String>, index: Int): Any? {
        if (current == null || current === JSONObject.NULL) return null
        if (index >= segments.size) return current
        val segment = segments[index]

        // 通配数组展开：如 rankings[] 或 []，将每个元素的剩余路径结果扁平合并到 JSONArray
        if (segment.endsWith("[]")) {
            val prop = segment.dropLast(2)
            val target: Any? = if (prop.isEmpty()) {
                current
            } else {
                when (current) {
                    is JSONObject -> if (current.isNull(prop)) null else current.opt(prop)
                    is JSONArray -> prop.toIntOrNull()?.let { idx ->
                        if (idx in 0 until current.length() && !current.isNull(idx)) current.opt(idx) else null
                    }
                    else -> null
                }
            }
            val arr = target as? JSONArray ?: return null
            val collected = JSONArray()
            for (i in 0 until arr.length()) {
                if (arr.isNull(i)) continue
                val sub = readSegments(arr.opt(i), segments, index + 1) ?: continue
                if (sub is JSONArray) {
                    for (j in 0 until sub.length()) {
                        if (!sub.isNull(j)) collected.put(sub.opt(j))
                    }
                } else if (sub !== JSONObject.NULL) {
                    collected.put(sub)
                }
            }
            return collected
        }

        // 支持 prop[0] 下标语法
        val bracketIdx = segment.indexOf('[')
        if (bracketIdx > 0 && segment.endsWith(']')) {
            val prop = segment.substring(0, bracketIdx)
            val idx = segment.substring(bracketIdx + 1, segment.length - 1).toIntOrNull()
            if (idx != null && current is JSONObject && !current.isNull(prop)) {
                val arr = current.opt(prop) as? JSONArray
                val elem = if (arr != null && idx in 0 until arr.length() && !arr.isNull(idx)) arr.opt(idx) else null
                return readSegments(elem, segments, index + 1)
            }
            return null
        }

        val next = when (current) {
            is JSONObject -> if (current.isNull(segment)) null else current.opt(segment)
            is JSONArray -> segment.toIntOrNull()?.let { idx ->
                if (idx in 0 until current.length() && !current.isNull(idx)) current.opt(idx) else null
            }
            else -> null
        }
        return readSegments(next, segments, index + 1)
    }

    // ---- JSON 节点树求值（方案 A） ----

    private val treeUrlKeys = setOf("url", "href", "link", "playUrl", "videoUrl")
    private val treePicKeys = setOf("pic", "cover", "img", "backdrop")
    private val treeGroupChildKeys = listOf("works", "videos", "items", "list")

    internal fun parseTree(
        root: Any?,
        node: JsonParseNode,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): List<Map<String, Any?>> {
        val evaluated = evaluateTreeNodeValue(root, node, config, source, baseUrl) ?: return emptyList()
        @Suppress("UNCHECKED_CAST")
        return when (evaluated) {
            is List<*> -> evaluated.filterIsInstance<Map<String, Any?>>()
            is Map<*, *> -> listOf(evaluated as Map<String, Any?>)
            else -> emptyList()
        }
    }

    private fun resolveNodeTarget(context: Any?, path: String): Any? {
        val raw = path.trim()
        if (raw.isEmpty() || raw == "$") return context
        if (raw.startsWith(FIXED_VALUE_PREFIX)) {
            val text = raw.removePrefix(FIXED_VALUE_PREFIX).trim()
            return when {
                text.startsWith("[") -> runCatching { JSONArray(text) }.getOrNull()
                text.startsWith("{") -> runCatching { JSONObject(text) }.getOrNull()
                else -> null
            }
        }
        val cleanPath = if (raw.startsWith("=:=")) raw.removePrefix("=") else raw
        return readPath(context, cleanPath)
    }

    private fun evaluateTreeNodeValue(
        context: Any?,
        node: JsonParseNode,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): Any? {
        val target = resolveNodeTarget(context, node.path)
            ?: return if (node.multiple == true) emptyList<Map<String, Any?>>() else null

        val treatAsArray = node.multiple ?: (target is JSONArray)
        if (treatAsArray) {
            val list = when (target) {
                is JSONArray -> (0 until target.length()).mapNotNull { target.optJSONObject(it) }
                is JSONObject -> listOf(target)
                else -> emptyList()
            }
            return list.mapNotNull { obj ->
                val rec = evaluateTreeObject(obj, node, config, source, baseUrl)
                rec.takeIf { it.isNotEmpty() }
            }
        }

        val singleObj = when (target) {
            is JSONObject -> target
            is JSONArray -> (0 until target.length()).firstNotNullOfOrNull { target.optJSONObject(it) }
            else -> null
        } ?: return null
        val rec = evaluateTreeObject(singleObj, node, config, source, baseUrl)
        return rec.takeIf { it.isNotEmpty() }
    }

    private fun evaluateTreeObject(
        obj: JSONObject,
        node: JsonParseNode,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): Map<String, Any?> {
        val record = linkedMapOf<String, Any?>()
        val fields = node.fields

        for ((rawKey, rawMapping) in fields) {
            val key = rawKey.trim()
            val mapping = rawMapping.trim()
            if (key.isBlank() || mapping.isBlank()) continue
            var value = readMapped(obj, mapping)
            if (value.isBlank()) continue

            when {
                key == "desc" -> value = stripHtmlTags(value)
                key in treePicKeys -> {
                    if (!(isFixedMapping(mapping) && !looksLikeUrl(value))) {
                        value = resolveIfPresent(value, baseUrl)
                    }
                }
                key in treeUrlKeys -> {
                    value = when {
                        looksLikeUrl(value) -> resolveIfPresent(value, baseUrl)
                        isFixedMapping(mapping) -> value
                        key == "url" && usableDetailUrlTemplate(config, fields) ->
                            buildDetailUrl(source, config, value, baseUrl)
                        else -> value
                    }
                }
            }
            if (value.isNotBlank()) record[key] = value
        }

        if (!record.containsKey("url") && record["id"] is String) {
            val idVal = (record["id"] as String).trim()
            if (idVal.isNotBlank() && usableDetailUrlTemplate(config, fields)) {
                val built = buildDetailUrl(source, config, idVal, baseUrl)
                if (built.isNotBlank()) record["url"] = built
            }
        }

        for (child in node.children) {
            val attachKey = child.attachKey.trim()
            if (attachKey.isBlank()) continue
            val childVal = evaluateTreeNodeValue(obj, child, config, source, baseUrl)
            if (childVal != null) {
                record[attachKey] = childVal
            }
        }

        return record
    }

    private fun parseHomeFromTree(
        root: Any,
        tree: JsonParseNode,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): VideoHomeData {
        val records = parseTree(root, tree, config, source, baseUrl)
        VideoHomeParser.parseFromRecords(records, baseUrl, source)?.let { return it }

        // 兼容顶层节点直接产出分组数组（如排行榜 data.rankings -> works/videos）
        val hasGrouped = records.any { rec -> treeGroupChildKeys.any { rec[it] is List<*> } }
        if (hasGrouped) {
            val normalized = records.map { rec ->
                if (rec["works"] is List<*>) rec
                else {
                    val altKey = treeGroupChildKeys.firstOrNull { rec[it] is List<*> }
                    if (altKey != null) rec + ("works" to rec[altKey]) else rec
                }
            }
            VideoHomeParser.parseFromRecords(listOf(mapOf("categories" to normalized)), baseUrl, source)?.let {
                return it
            }
        }

        val hot = records.mapNotNull { mapTreeRecordToVideoItem(it, source, baseUrl) }
        return VideoHomeData(
            baseUrl = baseUrl,
            hot = hot,
            categories = emptyList(),
            filters = source.filters,
        )
    }

    private val treeListContainerKeys = listOf(
        "works", "videos", "items", "list",
        "categories", "sections", "groups", "rankings", "tabs", "hot",
    )

    private fun parseListFromTree(
        root: Any,
        tree: JsonParseNode,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
    ): List<VideoItem> {
        val records = parseTree(root, tree, config, source, baseUrl)
        return buildList {
            for (rec in records) {
                collectTreeVideoItems(rec, inheritedType = "", source = source, baseUrl = baseUrl, out = this)
            }
        }
    }

    private fun collectTreeVideoItems(
        rec: Map<String, Any?>,
        inheritedType: String,
        source: SiteSource,
        baseUrl: String,
        out: MutableList<VideoItem>,
    ) {
        val containerKeys = treeListContainerKeys.filter { key ->
            val list = rec[key] as? List<*>
            list != null && list.any { it is Map<*, *> }
        }
        if (containerKeys.isNotEmpty()) {
            val groupType = (rec["type"] as? String)?.trim().orEmpty()
                .ifBlank { (rec["name"] as? String)?.trim().orEmpty() }
                .ifBlank { (rec["title"] as? String)?.trim().orEmpty() }
                .ifBlank { inheritedType }
            for (key in containerKeys) {
                val children = (rec[key] as? List<*>).orEmpty()
                for (entry in children) {
                    @Suppress("UNCHECKED_CAST")
                    val childMap = entry as? Map<String, Any?> ?: continue
                    collectTreeVideoItems(childMap, groupType, source, baseUrl, out)
                }
            }
            return
        }
        val enriched = if (inheritedType.isNotBlank() && (rec["type"] as? String).isNullOrBlank()) {
            rec + ("type" to inheritedType)
        } else rec
        mapTreeRecordToVideoItem(enriched, source, baseUrl)?.let { out.add(it) }
    }

    private fun mapTreeRecordToVideoItem(
        record: Map<String, Any?>,
        source: SiteSource,
        baseUrl: String,
    ): VideoItem? {
        val mapped = RuleMapper.mapRecordToVideoItem(record, source, baseUrl) ?: return null
        val explicitId = (record["id"] as? String)?.trim().orEmpty()
        return if (explicitId.isNotBlank()) mapped.copy(id = explicitId) else mapped
    }

    private fun parseDetailFromTree(
        root: Any,
        tree: JsonParseNode,
        config: JsonParseConfig,
        source: SiteSource,
        baseUrl: String,
        fallback: VideoItem?,
    ): VideoDetail {
        val records = parseTree(root, tree, config, source, baseUrl)
        val record = records.firstOrNull().orEmpty()
        val id = (record["id"] as? String)?.trim().orEmpty().ifBlank { fallback?.id.orEmpty() }
        val name = (record["name"] as? String)?.trim().orEmpty().ifBlank { fallback?.name.orEmpty() }
        val pic = (record["pic"] as? String)?.trim().orEmpty().ifBlank { fallback?.pic.orEmpty() }
        val url = (record["url"] as? String)?.trim().orEmpty().ifBlank { fallback?.url.orEmpty() }
        val baseFallback = (fallback ?: VideoItem(id = id, name = name, pic = pic, url = url)).copy(
            id = id.ifBlank { fallback?.id.orEmpty() },
            sourceRuleId = source.id,
            sourceRuleName = source.name,
            groupLabel = source.id,
        )
        val detail = RuleMapper.mapRecordToVideoDetail(baseFallback, record, source, baseUrl)
        val fixedItem = if (id.isNotBlank()) detail.item.copy(id = id) else detail.item
        if (detail.sources.isNotEmpty()) {
            return detail.copy(item = fixedItem)
        }
        val playUrlStr = (record["playUrl"] as? String).orEmpty().ifBlank { (record["vod_play_url"] as? String).orEmpty() }
        val playFromStr = (record["playFrom"] as? String).orEmpty().ifBlank { (record["vod_play_from"] as? String).orEmpty() }
        if (playUrlStr.isNotBlank()) {
            val macSources = parseMacCmsPlaySources(playFromStr, playUrlStr, baseUrl)
            val eps = macSources.flatMap { it.episodes }
            return detail.copy(
                item = fixedItem,
                sources = macSources,
                episodes = eps,
                playUrl = eps.firstOrNull()?.url.orEmpty(),
            )
        }
        return detail.copy(item = fixedItem)
    }

    private fun readArray(root: Any?, path: String): JSONArray =
        (readPath(root, path) as? JSONArray) ?: JSONArray()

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
