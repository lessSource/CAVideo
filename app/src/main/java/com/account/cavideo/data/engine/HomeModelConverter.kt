package com.account.cavideo.data.engine

import com.account.cavideo.data.model.ParseTree
import com.account.cavideo.data.model.RuleRole
import com.account.cavideo.data.model.SavedWebParserRule
import com.account.cavideo.data.model.VideoInfoItem
import org.json.JSONArray
import org.json.JSONObject

/** 首页数据源输出的模型类型 */
enum class HomeSourceModel(val label: String) {
    VIDEO_INFO("视频信息"),
    USER_INFO("用户信息"),
    MAKER_INFO("制造商信息"),
    CUSTOM_API("自定义接口"),
    OTHER("其他模型"),
}

/**
 * 转换模型：描述如何把源数据字段转换成「视频信息」字段。
 * - mapping：视频信息字段 -> 源字段 key
 * - fixed：视频信息字段 -> 固定值（固定值优先于映射）
 */
data class HomeConversionModel(
    val mapping: Map<String, String> = emptyMap(),
    val fixed: Map<String, String> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = mapping.values.none { it.isNotBlank() } && fixed.values.none { it.isNotBlank() }

    fun toJson(): JSONObject = JSONObject().apply {
        put("mapping", JSONObject().apply { mapping.forEach { (k, v) -> if (v.isNotBlank()) put(k, v) } })
        put("fixed", JSONObject().apply { fixed.forEach { (k, v) -> if (v.isNotBlank()) put(k, v) } })
    }

    fun toPrettyJson(): String = toJson().toString(2)

    companion object {
        /** 视频信息（VideoInfoItem）的全部字段 */
        val VIDEO_INFO_FIELDS = listOf(
            "name", "pic", "desc", "type", "url", "date", "sort", "duration", "remark", "pageView",
            "maker", "makerUrl", "brand", "brandUrl", "series", "seriesUrl", "director", "directorUrl",
            "actor", "actorUrl",
        )

        val FIELD_LABELS = mapOf(
            "name" to "名称", "pic" to "图片", "desc" to "描述", "type" to "视频类型", "url" to "视频地址",
            "date" to "发布时间", "sort" to "排序", "duration" to "时长", "remark" to "备注", "pageView" to "访问量",
            "maker" to "制造商", "makerUrl" to "制造商地址", "brand" to "厂牌", "brandUrl" to "厂牌地址",
            "series" to "系列", "seriesUrl" to "系列地址", "director" to "导演", "directorUrl" to "导演地址",
            "actor" to "演员", "actorUrl" to "演员地址",
        )

        /**
         * 支持两种写法：
         * 1. {"name":"title","pic":"cover"}
         * 2. {"mapping":{"name":"title"},"fixed":{"type":"电影"}}
         */
        fun parse(raw: String): HomeConversionModel {
            val text = raw.trim()
            require(text.isNotEmpty()) { "转换配置为空" }
            val obj = try {
                JSONObject(text)
            } catch (e: Exception) {
                throw IllegalArgumentException("转换配置不是合法的 JSON 对象")
            }
            val mapping = linkedMapOf<String, String>()
            val fixed = linkedMapOf<String, String>()
            val structured = obj.has("mapping") || obj.has("fixed")
            if (structured) {
                obj.optJSONObject("mapping")?.let { readInto(it, mapping) }
                obj.optJSONObject("fixed")?.let { readInto(it, fixed) }
            } else {
                readInto(obj, mapping)
            }
            val unknown = (mapping.keys + fixed.keys).filter { it !in VIDEO_INFO_FIELDS }
            require(unknown.isEmpty()) { "未知的视频信息字段：" + unknown.joinToString("、") }
            val model = HomeConversionModel(mapping, fixed)
            require(!model.isEmpty) { "至少需要配置一个字段映射或固定值" }
            return model
        }

        private fun readInto(obj: JSONObject, target: MutableMap<String, String>) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.opt(key)
                if (value == null || value == JSONObject.NULL) continue
                if (value is JSONObject || value is JSONArray) {
                    throw IllegalArgumentException("字段「" + key + "」的值必须是字符串")
                }
                val text = value.toString().trim()
                if (text.isNotEmpty()) target[key.trim()] = text
            }
        }

        /** 按源模型给出建议映射，仅作为建议，保存后才生效 */
        fun suggestionFor(model: HomeSourceModel, sourceKeys: Collection<String> = emptyList()): HomeConversionModel {
            val mapping = linkedMapOf<String, String>()
            when (model) {
                HomeSourceModel.USER_INFO -> {
                    mapping["name"] = "name"
                    mapping["pic"] = "pic"
                    mapping["url"] = "url"
                    mapping["desc"] = "desc"
                    mapping["remark"] = "videos"
                    mapping["sort"] = "sort"
                    mapping["pageView"] = "pageView"
                    mapping["actor"] = "name"
                }
                HomeSourceModel.MAKER_INFO -> {
                    mapping["name"] = "name"
                    mapping["pic"] = "pic"
                    mapping["url"] = "url"
                    mapping["desc"] = "desc"
                    mapping["date"] = "lastDate"
                    mapping["remark"] = "videos"
                    mapping["sort"] = "sort"
                    mapping["pageView"] = "pageView"
                    mapping["maker"] = "name"
                }
                else -> {
                    val aliases = mapOf(
                        "name" to listOf("name", "title", "vod_name"),
                        "pic" to listOf("pic", "cover", "poster", "vod_pic", "img"),
                        "url" to listOf("url", "href", "link", "vod_id"),
                        "desc" to listOf("desc", "description", "vod_content", "vod_blurb"),
                        "type" to listOf("type", "type_name"),
                        "date" to listOf("date", "vod_time", "lastDate"),
                        "duration" to listOf("duration", "vod_duration"),
                        "remark" to listOf("remark", "remarks", "vod_remarks", "note"),
                    )
                    for (field in VIDEO_INFO_FIELDS) {
                        val candidates = aliases[field] ?: listOf(field)
                        val hit = candidates.firstOrNull { sourceKeys.isEmpty() || it in sourceKeys }
                        if (hit != null && (sourceKeys.isEmpty() || hit in sourceKeys)) mapping[field] = hit
                    }
                }
            }
            return HomeConversionModel(mapping)
        }
    }
}

object HomeModelConverter {

    private val userMarkers = setOf("alias", "age", "bust", "waist", "hip", "height")
    private val makerMarkers = setOf("lastDate")
    private val videoMarkers = setOf("duration", "type", "maker", "brand", "series", "director", "actor", "number")

    fun fieldKeys(tree: ParseTree): Set<String> {
        val keys = linkedSetOf<String>()
        fun walk(t: ParseTree) {
            keys += t.fields.keys
            t.childrens.forEach { walk(it) }
        }
        walk(tree)
        return keys
    }

    /**
     * 判断规则输出的模型。
     * 优先看规则输出字段 key：含 lastDate 视为制造商信息；含 alias/age/bust/waist/hip/height
     * 且角色不是视频详情的视为用户信息。视频详情本身会带演员的 age/alias 等字段，所以视频详情仍按视频信息处理。
     * 字段 key 无法区分时，再按规则角色判断。
     */
    fun detectRuleModel(rule: SavedWebParserRule): HomeSourceModel {
        val keys = fieldKeys(rule.tree)
        val role = rule.role
        if (keys.any { it in makerMarkers }) return HomeSourceModel.MAKER_INFO
        if (role != RuleRole.VIDEO_DETAIL && keys.any { it in userMarkers }) return HomeSourceModel.USER_INFO
        return when (role) {
            RuleRole.HOME, RuleRole.VIDEO_LIST, RuleRole.VIDEO_DETAIL, RuleRole.SEARCH -> HomeSourceModel.VIDEO_INFO
            RuleRole.USER_LIST, RuleRole.USER_DETAIL -> HomeSourceModel.USER_INFO
            RuleRole.MAKER_LIST, RuleRole.MAKER_DETAIL -> HomeSourceModel.MAKER_INFO
            // 名称无法判断角色的通用规则：输出字段里有视频信息特有字段时视为视频信息
            RuleRole.GENERAL -> if (keys.any { it in videoMarkers }) HomeSourceModel.VIDEO_INFO else HomeSourceModel.OTHER
        }
    }

    fun ruleNeedsConversion(rule: SavedWebParserRule): Boolean = detectRuleModel(rule) != HomeSourceModel.VIDEO_INFO

    /** 把一条源记录转换成视频信息。没有转换配置时按视频信息字段原样读取。 */
    fun convertRecord(
        record: Map<String, Any?>,
        conversion: HomeConversionModel?,
        baseUrl: String,
        sourceId: String = "",
        sourceName: String = "",
        groupLabel: String = "",
    ): VideoInfoItem? {
        fun raw(key: String): String {
            val value = record[key] ?: return ""
            return when (value) {
                is String -> value.trim()
                is Number, is Boolean -> value.toString()
                else -> ""
            }
        }
        fun pick(field: String): String {
            if (conversion == null) return raw(field)
            conversion.fixed[field]?.takeIf { it.isNotBlank() }?.let { return it }
            val from = conversion.mapping[field]?.takeIf { it.isNotBlank() } ?: return ""
            return raw(from)
        }
        fun url(field: String): String {
            val value = pick(field)
            return if (value.isNotEmpty()) WebParserEngine.resolveUrl(value, baseUrl) else ""
        }

        val name = pick("name").ifBlank { if (conversion == null) raw("title") else "" }
        val pic = url("pic").ifBlank { if (conversion == null) url("cover").ifBlank { url("img") } else "" }
        val link = url("url").ifBlank { pick("url") }.ifBlank {
            if (conversion == null) url("href").ifBlank { url("link") } else ""
        }
        if (name.isBlank() && pic.isBlank() && link.isBlank()) return null
        val id = (link.ifBlank { sourceId + ":" + name + ":" + pic }).hashCode().toString()
        return VideoInfoItem(
            id = id,
            name = name.ifBlank { if (conversion == null) raw("number") else "" }.ifBlank { "未命名视频" },
            pic = pic,
            url = link,
            desc = pick("desc"),
            type = pick("type"),
            date = pick("date").ifBlank { if (conversion == null) raw("lastDate") else "" },
            duration = pick("duration"),
            remark = pick("remark").ifBlank { if (conversion == null) raw("videos") else "" },
            maker = pick("maker"),
            makerUrl = url("makerUrl"),
            brand = pick("brand"),
            brandUrl = url("brandUrl"),
            series = pick("series"),
            seriesUrl = url("seriesUrl"),
            director = pick("director"),
            directorUrl = url("directorUrl"),
            actor = pick("actor").ifBlank { if (conversion == null) raw("alias") else "" },
            actorUrl = url("actorUrl"),
            sourceRuleId = sourceId,
            sourceRuleName = sourceName,
            groupLabel = groupLabel,
            corner = if (conversion == null) raw("corner") else "",
            number = if (conversion == null) raw("number") else "",
            rawFields = record.entries
                .filter { it.value is String && (it.value as String).isNotBlank() }
                .associate { it.key to (it.value as String).trim() } +
                listOf("sort", "pageView").mapNotNull { f -> pick(f).takeIf { it.isNotBlank() }?.let { f to it } },
        )
    }

    fun convert(
        records: List<Map<String, Any?>>,
        conversion: HomeConversionModel?,
        baseUrl: String,
        sourceId: String = "",
        sourceName: String = "",
        groupLabel: String = "",
    ): List<VideoInfoItem> = records.mapNotNull { convertRecord(it, conversion, baseUrl, sourceId, sourceName, groupLabel) }
}
