package com.account.cavideo.tvbox.model

import org.json.JSONArray
import org.json.JSONObject

data class TvboxSite(
    val key: String,
    val name: String,
    val type: Int,
    val api: String,
    val ext: String = "",
    val jar: String = "",
    val raw: String,
) {
    val typeLabel: String
        get() = when (type) {
            0 -> "XML"
            1 -> "JSON"
            2 -> "API"
            3 -> "Spider"
            4 -> "JS"
            else -> "未知"
        }
}

data class TvboxDepot(val name: String, val url: String)

data class TvboxParse(
    val name: String,
    val type: Int,
    val url: String,
)

data class TvboxConfig(
    val spider: String = "",
    val sites: List<TvboxSite> = emptyList(),
    val depots: List<TvboxDepot> = emptyList(),
    val parses: List<TvboxParse> = emptyList(),
    /** 除 sites 外各顶层数组字段的数量，按配置里的顺序 */
    val sections: List<Pair<String, Int>> = emptyList(),
) {
    val isDepot: Boolean get() = sites.isEmpty() && depots.isNotEmpty()
}

class TvboxConfigException(message: String) : Exception(message)

object TvboxConfigParser {

    fun parse(bytes: ByteArray): TvboxConfig {
        val text = String(bytes, Charsets.UTF_8).removePrefix("﻿")
        val root = findJsonObject(text) ?: throw TvboxConfigException(
            if (looksEncrypted(bytes, text)) "暂不支持加密的 TVBox 配置" else "返回内容不是 TVBox 配置 JSON",
        )
        return fromJson(root)
    }

    private fun fromJson(root: JSONObject): TvboxConfig {
        val sites = root.optJSONArray("sites")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val extVal = o.opt("ext")
                    val ext = when (extVal) {
                        null, JSONObject.NULL -> ""
                        is String -> extVal
                        else -> extVal.toString()
                    }
                    add(
                        TvboxSite(
                            key = o.optString("key"),
                            name = o.optString("name"),
                            type = o.optInt("type", -1),
                            api = o.optString("api"),
                            ext = ext,
                            jar = o.optString("jar"),
                            raw = o.toString(2),
                        ),
                    )
                }
            }
        }.orEmpty()
        val depots = root.optJSONArray("urls")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url")
                    if (url.isNotBlank()) add(TvboxDepot(o.optString("name").ifBlank { url }, url))
                }
            }
        }.orEmpty()
        val parses = root.optJSONArray("parses")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url")
                    if (url.isNotBlank()) {
                        add(TvboxParse(o.optString("name").ifBlank { "解析" }, o.optInt("type", 0), url))
                    }
                }
            }
        }.orEmpty()
        if (!root.has("sites") && depots.isEmpty() && !root.has("lives") && !root.has("parses")) {
            throw TvboxConfigException("JSON 里没有 sites、lives 或 parses，不是 TVBox 配置")
        }
        val sections = buildList {
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = root.opt(k)
                if (k != "sites" && v is JSONArray) add(k to v.length())
            }
        }
        return TvboxConfig(
            spider = root.optString("spider"),
            sites = sites,
            depots = depots,
            parses = parses,
            sections = sections,
        )
    }

    private fun findJsonObject(text: String): JSONObject? {
        val trimmed = text.trim()
        runCatching { return JSONObject(trimmed) }
        var start = text.indexOf('{')
        var attempts = 0
        while (start >= 0 && attempts < 50) {
            val end = text.lastIndexOf('}')
            if (end > start) {
                runCatching { return JSONObject(text.substring(start, end + 1)) }
            }
            attempts++
            start = text.indexOf('{', start + 1)
        }
        return null
    }

    private fun looksEncrypted(bytes: ByteArray, text: String): Boolean {
        val head = text.trimStart().take(16)
        val jpeg = bytes.size > 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        if (jpeg && !text.trimStart().startsWith("{")) return true
        if (head.startsWith("2423") || head.startsWith("efbb")) return true
        return false
    }
}
