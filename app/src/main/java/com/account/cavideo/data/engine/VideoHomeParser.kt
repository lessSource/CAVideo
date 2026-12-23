package com.account.cavideo.data.engine

import com.account.cavideo.data.model.SavedWebParserRule
import com.account.cavideo.data.model.VideoHomeCategory
import com.account.cavideo.data.model.VideoHomeData
import com.account.cavideo.data.model.VideoHomeFilterConfig
import com.account.cavideo.data.model.VideoHomeFilterGroup
import com.account.cavideo.data.model.VideoHomeFilterOption
import com.account.cavideo.data.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject

object VideoHomeParser {

    private val placeholderRegex = Regex("""\$\{([^}]+)\}""")
    private val fullLayoutValues = setOf("full", "wide", "banner", "single")

    fun isVideoHomeRecord(record: Map<String, Any?>): Boolean {
        val display = str(record["display"])
        if (display.equals("video-home", ignoreCase = true)) return true
        return record["hot"] is List<*> || record["categories"] is List<*>
    }

    fun parseFromRecords(
        records: List<Map<String, Any?>>,
        baseUrl: String,
        homeRule: SavedWebParserRule? = null,
        allRules: List<SavedWebParserRule> = emptyList(),
    ): VideoHomeData? {
        val record = records.firstOrNull { isVideoHomeRecord(it) } ?: return null
        val rootFirstFull = parseBool(record["firstFull"])
        val rootHotFirstFull = parseBool(record["hotFirstFull"])
            ?: parseBool(record["hotSingleFirst"])
            ?: rootFirstFull
        val rootCategoryFirstFull = parseBool(record["categoryFirstFull"]) ?: rootFirstFull

        val hotMaps = asMapList(record["hot"])
        val hotList = hotMaps.mapNotNull { mapVideoItem(it, baseUrl, homeRule) }
        val hotFirstFull = rootHotFirstFull ?: isFirstItemFull(hotMaps.firstOrNull())

        val categories = asMapList(record["categories"]).mapNotNull { cat ->
            val name = str(cat["name"]).ifBlank { str(cat["title"]) }
            if (name.isBlank()) return@mapNotNull null
            val rawUrl = str(cat["url"]).ifBlank { str(cat["href"]) }
            val resolvedUrl = if (rawUrl.isNotBlank()) WebParserEngine.resolveUrl(rawUrl, baseUrl) else ""
            val ruleName = str(cat["rule"])
            val workRule = findRuleByName(ruleName, allRules) ?: homeRule
            val workMaps = asMapList(cat["works"])
            val works = workMaps.mapNotNull { work -> mapVideoItem(work, baseUrl, workRule) }
            val catFlag = parseBool(cat["firstFull"])
                ?: parseBool(cat["singleFirst"])
                ?: rootCategoryFirstFull
            VideoHomeCategory(
                name = name,
                url = resolvedUrl,
                ruleName = ruleName,
                works = works,
                firstFull = catFlag ?: isFirstItemFull(workMaps.firstOrNull()),
            )
        }
        val filters = parseFilters(record["filter"])
        val data = VideoHomeData(
            baseUrl = baseUrl,
            hot = hotList,
            hotFirstFull = hotFirstFull,
            categories = categories,
            filters = filters,
        )
        return if (data.isEmpty) null else data
    }

    fun parseFromJson(
        rawJson: String,
        baseUrl: String,
        homeRule: SavedWebParserRule? = null,
        allRules: List<SavedWebParserRule> = emptyList(),
    ): VideoHomeData? {
        val text = rawJson.trim().removePrefix("\uFEFF")
        if (!text.startsWith("{")) return null
        val obj = runCatching { JSONObject(text) }.getOrNull() ?: return null
        return parseFromRecords(listOf(jsonObjectToMap(obj)), baseUrl, homeRule, allRules)
    }

    fun findRuleByName(ruleName: String, rules: List<SavedWebParserRule>): SavedWebParserRule? {
        val target = ruleName.trim()
        if (target.isEmpty()) return null
        return rules.firstOrNull { it.enabled && it.name.trim().equals(target, ignoreCase = true) }
            ?: rules.firstOrNull { it.name.trim().equals(target, ignoreCase = true) }
    }

    fun resolveCategoryRule(
        category: VideoHomeCategory,
        homeRule: SavedWebParserRule?,
        allRules: List<SavedWebParserRule>,
    ): SavedWebParserRule? = findRuleByName(category.ruleName, allRules) ?: homeRule

    fun buildFilterUrl(
        baseUrl: String,
        category: VideoHomeCategory,
        filterConfig: VideoHomeFilterConfig?,
        selectedFilters: Map<String, String>,
        page: Int = 1,
    ): String {
        val hasSelection = selectedFilters.values.any { it.isNotBlank() }
        val template = filterConfig?.urlTemplate?.trim().orEmpty()
        val defaultRaw = filterConfig?.defaultUrl?.trim()?.ifBlank { category.url.trim() } ?: category.url.trim()
        val raw = when {
            !hasSelection && page <= 1 -> defaultRaw
            // 未选筛选翻页时，默认地址自带页码占位符则沿用默认地址
            !hasSelection && hasPagePlaceholder(defaultRaw) -> defaultRaw
            template.isNotBlank() && (hasSelection || hasPagePlaceholder(template)) -> {
                val filled = placeholderRegex.replace(template) { match ->
                    val key = match.groupValues[1].trim()
                    if (key == "page") page.toString() else selectedFilters[key].orEmpty()
                }
                if (page > 1 && !hasPagePlaceholder(template)) appendPageParam(filled, page) else filled
            }
            page > 1 -> appendPageParam(defaultRaw, page)
            else -> defaultRaw
        }.replace("{page}", page.toString())
        return if (raw.isBlank()) "" else WebParserEngine.resolveUrl(raw, baseUrl)
    }

    private fun hasPagePlaceholder(url: String): Boolean = url.contains("{page}")

    /** 模板没有页码占位符时的兜底分页：替换已有 page=/p= 参数，否则追加 ?page= / &page= */
    private fun appendPageParam(url: String, page: Int): String = when {
        Regex("[?&]page=\\d*").containsMatchIn(url) -> url.replace(Regex("([?&]page=)\\d*")) { it.groupValues[1] + page }
        Regex("[?&]p=\\d*").containsMatchIn(url) -> url.replace(Regex("([?&]p=)\\d*")) { it.groupValues[1] + page }
        url.contains("?") -> "$url&page=$page"
        else -> "$url?page=$page"
    }

    internal fun parseFilters(raw: Any?): List<VideoHomeFilterConfig> {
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
        return asMapList(raw).mapNotNull { item ->
            val name = str(item["name"]).ifBlank { str(item["label"]) }
            if (name.isBlank()) return@mapNotNull null
            VideoHomeFilterOption(id = str(item["id"]), name = name)
        }
    }

    private fun isFirstItemFull(item: Map<String, Any?>?): Boolean {
        if (item == null) return false
        if (parseBool(item["fullWidth"]) == true) return true
        if (parseBool(item["featured"]) == true) return true
        if (parseBool(item["singleRow"]) == true) return true
        if (parseBool(item["isIndex"]) == true) return true
        if (str(item["span"]) == "1" || str(item["columns"]) == "1") return true
        return str(item["layout"]).lowercase() in fullLayoutValues
    }

    private fun parseBool(value: Any?): Boolean? = when (value) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> when (value.trim().lowercase()) {
            "true", "1", "yes", "on" -> true
            "false", "0", "no", "off" -> false
            else -> null
        }
        else -> null
    }

    private fun mapVideoItem(
        map: Map<String, Any?>,
        baseUrl: String,
        rule: SavedWebParserRule?,
    ): VideoItem? {
        val name = str(map["name"]).ifBlank { str(map["title"]) }
        val pic = resolveField(map, baseUrl, "pic", "cover", "img")
        val url = resolveField(map, baseUrl, "url", "href", "link")
        if (name.isBlank() && pic.isBlank() && url.isBlank()) return null

        val sourceRuleId = rule?.id.orEmpty()
        val id = (url.ifBlank { "$sourceRuleId:$name:$pic" }).hashCode().toString()
        val rawStrings = map.entries
            .mapNotNull { (k, v) ->
                val s = str(v)
                if (k.isNotBlank() && s.isNotBlank()) k to s else null
            }
            .toMap()

        return VideoItem(
            id = id,
            name = name.ifBlank { str(map["number"]).ifBlank { "未命名视频" } },
            pic = pic,
            url = url,
            desc = str(map["desc"]),
            date = str(map["date"]).ifBlank { str(map["lastDate"]) },
            duration = str(map["duration"]),
            remark = str(map["remark"]).ifBlank { str(map["videos"]) },
            corner = str(map["corner"]),
            type = str(map["type"]),
            number = str(map["number"]),
            sourceRuleId = sourceRuleId,
            sourceRuleName = rule?.name.orEmpty(),
            groupLabel = rule?.groupLabel.orEmpty(),
            rawFields = rawStrings,
        )
    }

    private fun resolveField(map: Map<String, Any?>, baseUrl: String, vararg keys: String): String {
        for (key in keys) {
            val raw = str(map[key])
            if (raw.isNotEmpty()) return WebParserEngine.resolveUrl(raw, baseUrl)
        }
        return ""
    }

    private fun str(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        is String -> value.trim()
        is Number, is Boolean -> value.toString().trim()
        else -> ""
    }

    private fun asMap(value: Any?): Map<String, Any?>? = when (value) {
        is Map<*, *> -> value.entries.associate { (k, v) -> k.toString() to v }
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
