package com.account.cavideo.data.engine

import com.account.cavideo.data.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * 解析首页自定义接口返回的 JSON。
 * 支持指定列表路径，也支持自动识别常见列表字段，并兼容苹果 CMS 的视频字段命名。
 */
object HomeApiParser {

    private val autoPaths = listOf(
        "list",
        "data",
        "data.list",
        "data.items",
        "items",
        "records",
        "data.records",
        "result.list",
    )

    /** 返回列表中的原始记录，交给外部转换模型转换成视频信息 */
    fun parseRawRecords(raw: String, listPath: String): List<Map<String, Any?>> {
        val text = raw.trim().removePrefix("\uFEFF")
        require(text.isNotEmpty()) { "接口返回内容为空" }
        val root: Any = when {
            text.startsWith("[") -> JSONArray(text)
            text.startsWith("{") -> JSONObject(text)
            else -> throw IllegalArgumentException("接口返回的不是 JSON")
        }
        val array = if (listPath.isNotBlank()) {
            findArray(root, listPath.trim())
                ?: throw IllegalArgumentException("在路径「" + listPath.trim() + "」没有找到列表")
        } else {
            autoDetect(root) ?: throw IllegalArgumentException("没有识别到列表，可填写 JSON 列表路径")
        }
        val records = mutableListOf<Map<String, Any?>>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val map = linkedMapOf<String, Any?>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.opt(key)
                map[key] = if (value == null || value == JSONObject.NULL) "" else if (value is JSONObject || value is JSONArray) "" else value.toString()
            }
            records += map
        }
        return records
    }

    fun parse(raw: String, listPath: String, baseUrl: String, sourceName: String = "自定义接口"): List<VideoItem> {
        val text = raw.trim().removePrefix("\uFEFF")
        require(text.isNotEmpty()) { "接口返回内容为空" }
        val root: Any = when {
            text.startsWith("[") -> JSONArray(text)
            text.startsWith("{") -> JSONObject(text)
            else -> throw IllegalArgumentException("接口返回的不是 JSON")
        }

        val array = if (listPath.isNotBlank()) {
            findArray(root, listPath.trim())
                ?: throw IllegalArgumentException("在路径「" + listPath.trim() + "」没有找到列表")
        } else {
            autoDetect(root) ?: throw IllegalArgumentException("没有识别到视频列表，可填写 JSON 列表路径")
        }

        val items = mutableListOf<VideoItem>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            mapItem(obj, baseUrl, sourceName)?.let { items += it }
        }
        return items
    }

    private fun autoDetect(root: Any): JSONArray? {
        if (root is JSONArray) return root
        for (path in autoPaths) {
            val found = findArray(root, path)
            if (found != null && found.length() > 0 && looksLikeItemList(found)) return found
        }
        // 再向下找一层任意数组
        if (root is JSONObject) {
            val keys = root.keys()
            while (keys.hasNext()) {
                val value = root.opt(keys.next())
                if (value is JSONArray && value.length() > 0 && looksLikeItemList(value)) return value
                if (value is JSONObject) {
                    val inner = value.keys()
                    while (inner.hasNext()) {
                        val nested = value.opt(inner.next())
                        if (nested is JSONArray && nested.length() > 0 && looksLikeItemList(nested)) return nested
                    }
                }
            }
        }
        return null
    }

    private fun looksLikeItemList(array: JSONArray): Boolean {
        for (i in 0 until minOf(array.length(), 3)) {
            if (array.optJSONObject(i) != null) return true
        }
        return false
    }

    private fun findArray(root: Any, path: String): JSONArray? {
        var current: Any? = root
        for (segment in path.split('.').map { it.trim() }.filter { it.isNotEmpty() }) {
            current = when (current) {
                is JSONObject -> current.opt(segment)
                is JSONArray -> segment.toIntOrNull()?.let { current.opt(it) }
                else -> null
            }
            if (current == null || current == JSONObject.NULL) return null
        }
        return current as? JSONArray
    }

    private fun text(obj: JSONObject, vararg keys: String): String {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.opt(key) ?: continue
            val str = when (value) {
                is String -> value
                is Number -> value.toString()
                else -> continue
            }.trim()
            if (str.isNotEmpty() && str != "null") return str
        }
        return ""
    }

    private fun resolve(url: String, baseUrl: String): String {
        if (url.isBlank()) return ""
        if (url.startsWith("http://") || url.startsWith("https://")) return url
        if (url.startsWith("//")) {
            val scheme = runCatching { URI(baseUrl).scheme }.getOrNull() ?: "https"
            return scheme + ":" + url
        }
        return runCatching { URI(baseUrl).resolve(url).toString() }.getOrDefault(url)
    }

    private fun mapItem(obj: JSONObject, baseUrl: String, sourceName: String): VideoItem? {
        val name = text(obj, "vod_name", "name", "title")
        val pic = resolve(text(obj, "vod_pic", "vod_pic_thumb", "pic", "cover", "poster", "img", "image", "thumb"), baseUrl)
        val url = resolve(text(obj, "url", "href", "link", "detailUrl", "detail_url", "vod_url"), baseUrl)
            .ifBlank { text(obj, "vod_id", "id") }
        if (name.isBlank() && pic.isBlank() && url.isBlank()) return null
        val id = text(obj, "vod_id", "id").ifBlank { (url.ifBlank { name + pic }).hashCode().toString() }
        return VideoItem(
            id = "api:" + id,
            name = name.ifBlank { "未命名视频" },
            pic = pic,
            url = url,
            desc = text(obj, "vod_content", "vod_blurb", "desc", "description", "content", "intro"),
            date = text(obj, "vod_time", "date", "year_date"),
            duration = text(obj, "vod_duration", "duration"),
            remark = text(obj, "vod_remarks", "remarks", "note", "remark"),
            type = text(obj, "type_name", "type", "vod_class"),
            number = text(obj, "number", "vod_serial"),
            actor = text(obj, "vod_actor", "actor", "actors"),
            director = text(obj, "vod_director", "director"),
            sourceRuleId = "",
            sourceRuleName = sourceName,
            groupLabel = text(obj, "type_name", "type"),
            rawFields = buildMap {
                put("year", text(obj, "vod_year", "year"))
                put("area", text(obj, "vod_area", "area"))
                put("playUrl", text(obj, "vod_play_url", "playUrl", "play_url"))
            }.filterValues { it.isNotBlank() },
        )
    }
}
