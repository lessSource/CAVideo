package com.account.cavideo.data.engine

import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.VideoHomeCategory
import com.account.cavideo.data.model.VideoHomeData
import com.account.cavideo.data.model.VideoHomeFilterConfig
import com.account.cavideo.data.model.VideoHomeFilterGroup
import com.account.cavideo.data.model.VideoHomeFilterOption
import com.account.cavideo.data.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject

object VideoHomeParser {

    private val placeholderRegex = Regex("""\$?\{([^}]+)\}""")
    private val fullLayoutValues = setOf("full", "wide", "banner", "single")

    fun isVideoHomeRecord(record: Map<String, Any?>): Boolean {
        val display = str(record["display"])
        if (display.equals("video-home", ignoreCase = true)) return true
        return record["hot"] is List<*> || record["categories"] is List<*>
    }

    fun parseFromRecords(
        records: List<Map<String, Any?>>,
        baseUrl: String,
        source: SiteSource? = null,
    ): VideoHomeData? {
        val record = records.firstOrNull { isVideoHomeRecord(it) } ?: return null
        val rootFirstFull = parseBool(record["firstFull"])
        val rootHotFirstFull = parseBool(record["hotFirstFull"])
            ?: parseBool(record["hotSingleFirst"])
            ?: rootFirstFull
        val rootCategoryFirstFull = parseBool(record["categoryFirstFull"]) ?: rootFirstFull

        val hotMaps = asMapList(record["hot"])
        val hotList = hotMaps.mapNotNull { mapVideoItem(it, baseUrl, source) }
        val hotFirstFull = rootHotFirstFull ?: isFirstItemFull(hotMaps.firstOrNull())

        val categories = asMapList(record["categories"]).mapNotNull { cat ->
            val name = str(cat["name"]).ifBlank { str(cat["title"]) }
            if (name.isBlank()) return@mapNotNull null
            val rawUrl = str(cat["url"]).ifBlank { str(cat["href"]) }
            val resolvedUrl = if (rawUrl.isNotBlank()) WebParserEngine.resolveUrl(rawUrl, baseUrl) else ""
            val workMaps = asMapList(cat["works"])
            val works = workMaps.mapNotNull { work -> mapVideoItem(work, baseUrl, source) }
            val catFlag = parseBool(cat["firstFull"])
                ?: parseBool(cat["singleFirst"])
                ?: rootCategoryFirstFull
            VideoHomeCategory(
                name = name,
                id = str(cat["id"]).ifBlank { str(cat["type_id"]) },
                url = resolvedUrl,
                works = works,
                firstFull = catFlag ?: isFirstItemFull(workMaps.firstOrNull()),
            )
        }
        val parsedFilters = parseFilters(record["filter"])
        val mergedFilters = source?.filters?.takeIf { it.isNotEmpty() } ?: parsedFilters
        val data = VideoHomeData(
            baseUrl = baseUrl,
            hot = hotList,
            hotFirstFull = hotFirstFull,
            categories = categories,
            filters = mergedFilters,
        )
        return if (data.isEmpty) null else data
    }

    fun parseFromJson(
        rawJson: String,
        baseUrl: String,
        source: SiteSource? = null,
    ): VideoHomeData? {
        val text = rawJson.trim().removePrefix("\uFEFF")
        if (!text.startsWith("{")) return null
        val obj = runCatching { JSONObject(text) }.getOrNull() ?: return null
        return parseFromRecords(listOf(jsonObjectToMap(obj)), baseUrl, source)
    }

    fun buildFilterUrl(
        baseUrl: String,
        category: VideoHomeCategory,
        filterConfig: VideoHomeFilterConfig?,
        selectedFilters: Map<String, String>,
        page: Int = 1,
    ): String {
        val selectedFilters = withDefaultSelections(filterConfig, selectedFilters)
        val hasSelection = selectedFilters.values.any { it.isNotBlank() }
        val template = filterConfig?.urlTemplate?.trim().orEmpty()
        val defaultRaw = filterConfig?.defaultUrl?.trim()?.ifBlank { category.url.trim() } ?: category.url.trim()
        fun valueOf(key: String) = if (key == "page" || key == "pg") page.toString() else selectedFilters[key].orEmpty()
        // 先处理可选块 [..] 与空的 /key/${key} 段，再替换占位符
        fun prepare(template: String) = SiteRequestBuilder.applyOptionalSegments(template, ::valueOf)
        val raw = when {
            !hasSelection && page <= 1 -> prepare(defaultRaw)
            !hasSelection && hasPagePlaceholder(defaultRaw) -> prepare(defaultRaw)
            template.isNotBlank() && (hasSelection || hasPagePlaceholder(template)) -> {
                val filled = placeholderRegex.replace(prepare(template)) { match ->
                    val key = match.groupValues[1].trim()
                    when {
                        key == "page" || key == "pg" -> page.toString()
                        else -> selectedFilters[key].orEmpty()
                    }
                }
                if (page > 1 && !hasPagePlaceholder(template)) appendPageParam(filled, page) else filled
            }
            page > 1 -> appendPageParam(prepare(defaultRaw), page)
            else -> prepare(defaultRaw)
        }.replace("\${page}", page.toString()).replace("{page}", page.toString())
            .replace("\${pg}", page.toString()).replace("{pg}", page.toString())
        // 空占位符留下的连续斜杠合并（协议后的 // 不动）
        val q = raw.indexOf('?').let { if (it < 0) raw.length else it }
        val schemeEnd = raw.indexOf("://").let { if (it < 0) 0 else it + 3 }
        val collapsed = if (schemeEnd > q) raw else raw.substring(0, schemeEnd) + raw.substring(schemeEnd, q).replace(Regex("/{2,}"), "/") + raw.substring(q)
        val cleaned = dropEmptyQueryParams(collapsed)
        return if (cleaned.isBlank()) "" else WebParserEngine.resolveUrl(SiteRequestBuilder.encodePathValues(cleaned), baseUrl)
    }

    /** 去掉查询串里值为空的参数（未选的可选筛选项）；路径占位与 MacCMS 横杠分隔不动 */
    private fun dropEmptyQueryParams(url: String): String {
        val q = url.indexOf('?')
        if (q < 0) return url
        val kept = url.substring(q + 1).split('&').filter { part ->
            val eq = part.indexOf('=')
            part.isNotEmpty() && (eq < 0 || eq < part.length - 1)
        }
        val path = url.substring(0, q)
        return if (kept.isEmpty()) path else path + "?" + kept.joinToString("&")
    }


    private fun hasPagePlaceholder(url: String): Boolean =
        url.contains("{page}") || url.contains("{pg}")

    private fun appendPageParam(url: String, page: Int): String = when {
        Regex("[?&]page=\\d*").containsMatchIn(url) -> url.replace(Regex("([?&]page=)\\d*")) { it.groupValues[1] + page }
        Regex("[?&]pg=\\d*").containsMatchIn(url) -> url.replace(Regex("([?&]pg=)\\d*")) { it.groupValues[1] + page }
        Regex("[?&]p=\\d*").containsMatchIn(url) -> url.replace(Regex("([?&]p=)\\d*")) { it.groupValues[1] + page }
        url.contains("?") -> "$url&page=$page"
        else -> "$url?page=$page"
    }

    fun parseFilters(raw: Any?): List<VideoHomeFilterConfig> {
        val entries: List<Map<String, Any?>> = when (raw) {
            is String -> {
                val trimmed = raw.trim()
                if (!trimmed.startsWith("[")) emptyList()
                else runCatching { jsonArrayToList(JSONArray(trimmed)) }.getOrDefault(emptyList())
                    .mapNotNull { asMap(it) }
            }
            is JSONArray -> jsonArrayToList(raw).mapNotNull { asMap(it) }
            is List<*> -> raw.mapNotNull { asMap(it) }
            else -> emptyList()
        }
        return entries.mapNotNull { entry ->
            val key = str(entry["key"])
            if (key.isBlank()) return@mapNotNull null
            val defaultUrl = str(entry["default"])
            val urlTemplate = str(entry["url"])
            val groups = parseFilterGroups(entry["filter"], urlTemplate)
            VideoHomeFilterConfig(
                key = key,
                defaultUrl = defaultUrl,
                urlTemplate = urlTemplate,
                groups = groups,
            )
        }
    }

    private fun parseFilterGroups(raw: Any?, urlTemplate: String): List<VideoHomeFilterGroup> {
        return when (raw) {
            is Map<*, *> -> raw.entries.mapNotNull { (k, v) ->
                val paramKey = str(k)
                if (paramKey.isBlank()) return@mapNotNull null
                val options = parseFilterOptions(v)
                if (options.isEmpty()) null else VideoHomeFilterGroup(paramKey = paramKey, options = options)
            }
            is JSONObject -> parseFilterGroups(jsonObjectToMap(raw), urlTemplate)
            is List<*> -> {
                val options = parseFilterOptions(raw)
                if (options.isEmpty()) emptyList()
                else {
                    val paramKey = placeholderRegex.find(urlTemplate)?.groupValues?.getOrNull(1)?.trim()
                        ?.ifBlank { "type" } ?: "type"
                    listOf(VideoHomeFilterGroup(paramKey = paramKey, options = options))
                }
            }
            is JSONArray -> parseFilterGroups(jsonArrayToList(raw), urlTemplate)
            else -> emptyList()
        }
    }

    private fun parseFilterOptions(raw: Any?): List<VideoHomeFilterOption> {
        val items: List<*> = when (raw) {
            is List<*> -> raw
            is JSONArray -> jsonArrayToList(raw)
            else -> return emptyList()
        }
        return items.mapNotNull { item ->
            when (item) {
                // 字符串简写："2026" 表示 id 与 name 都是 "2026"
                is String, is Number -> str(item).takeIf { it.isNotBlank() }?.let { VideoHomeFilterOption(id = it, name = it) }
                else -> {
                    val map = asMap(item) ?: return@mapNotNull null
                    val id = str(map["id"])
                    val name = str(map["name"]).ifBlank { str(map["label"]) }.ifBlank { id }
                    // 允许 { "id": "", "name": "全部" }
                    if (id.isBlank() && name.isBlank()) null else VideoHomeFilterOption(id = id, name = name)
                }
            }
        }
    }

    /**
     * 未选择的维度按该维度第一个选项处理：排序等没有「全部」的维度默认选中第一项；
     * 需要「全部」的维度由配置把 { "id": "", "name": "全部" } 放在第一项。
     */
    fun withDefaultSelections(
        filterConfig: VideoHomeFilterConfig?,
        selectedFilters: Map<String, String>,
    ): Map<String, String> {
        val groups = filterConfig?.groups ?: return selectedFilters
        // 完全没有选择时沿用分类的 default 地址
        if (groups.isEmpty() || selectedFilters.isEmpty()) return selectedFilters
        val out = LinkedHashMap(selectedFilters)
        groups.forEach { group ->
            if (group.paramKey !in out) group.options.firstOrNull()?.let { out[group.paramKey] = it.id }
        }
        return out
    }

    /** 当前维度应高亮的选项 id：已选择时用所选值（包括空字符串），未选择时用第一个选项 */
    fun effectiveSelection(group: VideoHomeFilterGroup, selectedFilters: Map<String, String>): String =
        if (selectedFilters.containsKey(group.paramKey)) selectedFilters[group.paramKey].orEmpty()
        else group.options.firstOrNull()?.id.orEmpty()

    private fun isFirstItemFull(item: Map<String, Any?>?): Boolean {
        if (item == null) return false
        parseBool(item["full"])?.let { return it }
        parseBool(item["firstFull"])?.let { return it }
        parseBool(item["single"])?.let { return it }
        val layout = str(item["layout"]).ifBlank { str(item["span"]) }.lowercase()
        return layout in fullLayoutValues
    }

    private fun parseBool(value: Any?): Boolean? = when (value) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> when (value.trim().lowercase()) {
            "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> null
        }
        else -> null
    }

    private fun mapVideoItem(
        map: Map<String, Any?>,
        baseUrl: String,
        source: SiteSource?,
    ): VideoItem? {
        val name = str(map["name"]).ifBlank { str(map["title"]) }
        val url = resolveField(map, baseUrl, "url", "href", "link")
        val pic = resolveField(map, baseUrl, "pic", "img", "image", "cover", "poster", "thumb")
        if (name.isBlank() && url.isBlank() && pic.isBlank()) return null

        val sourceId = source?.id.orEmpty()
        val sourceName = source?.name.orEmpty()
        val id = str(map["id"]).ifBlank {
            if (url.isNotBlank()) "${sourceId}_" + url.hashCode() else "${sourceId}_" + name.hashCode()
        }
        return VideoItem(
            id = id,
            name = name.ifBlank { url },
            pic = pic,
            url = url,
            date = str(map["date"]).ifBlank { str(map["time"]) },
            type = str(map["type"]).ifBlank { str(map["category"]).ifBlank { str(map["tag"]) } },
            duration = str(map["duration"]),
            desc = str(map["desc"]).ifBlank { str(map["description"]).ifBlank { str(map["intro"]) } },
            remark = str(map["remark"]).ifBlank { str(map["status"]).ifBlank { str(map["badge"]) } },
            sourceRuleId = sourceId,
            sourceRuleName = sourceName,
            groupLabel = sourceId,
        )
    }

    private fun resolveField(map: Map<String, Any?>, baseUrl: String, vararg keys: String): String {
        for (key in keys) {
            val v = str(map[key])
            if (v.isNotBlank()) return WebParserEngine.resolveUrl(v, baseUrl)
        }
        return ""
    }

    private fun str(value: Any?): String = when (value) {
        null -> ""
        is String -> value.trim()
        is Number, is Boolean -> value.toString()
        else -> ""
    }

    @Suppress("UNCHECKED_CAST")
    private fun asMap(value: Any?): Map<String, Any?>? = when (value) {
        is Map<*, *> -> value as? Map<String, Any?>
        is JSONObject -> jsonObjectToMap(value)
        else -> null
    }

    private fun asMapList(value: Any?): List<Map<String, Any?>> = when (value) {
        is List<*> -> value.mapNotNull { asMap(it) }
        is JSONArray -> jsonArrayToList(value).mapNotNull { asMap(it) }
        else -> emptyList()
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val out = linkedMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            out[key] = unwrapJson(obj.opt(key))
        }
        return out
    }

    private fun jsonArrayToList(arr: JSONArray): List<Any?> =
        (0 until arr.length()).map { unwrapJson(arr.opt(it)) }

    private fun unwrapJson(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> jsonObjectToMap(value)
        is JSONArray -> jsonArrayToList(value)
        else -> value
    }
}
