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
    /** indexs=1：片单类站点，点影片应去其他资源搜索，而不是打开详情 */
    val index: Boolean = false,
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
    val flags: List<String> = emptyList(),
) {
    val isDepot: Boolean get() = sites.isEmpty() && depots.isNotEmpty()
}

class TvboxConfigException(message: String) : Exception(message)

object TvboxConfigParser {

    private val CONFIG_KEYS = listOf("sites", "urls", "lives", "parses", "storeHouse")

    /** 解析结果，以及解码、清洗后可直接缓存的 JSON 文本。 */
    class Decoded(val config: TvboxConfig, val json: String)

    fun parse(bytes: ByteArray): TvboxConfig = decode(bytes, "").config

    /** [baseUrl] 是配置的最终地址，用来展开 "./"、"../" 相对路径。 */
    fun decode(bytes: ByteArray, baseUrl: String): Decoded {
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        var source: String? = null
        var found: JSONObject? = null
        var otherJson = false

        // 明文 JSON 优先；正文里偶然出现的 "**" 不能影响它
        val plainFirst = looksLikePlainJson(text)
        if (plainFirst) {
            val cleaned = TvboxConfigDecoder.clean(text)
            found = findJsonObject(cleaned)
            if (found != null) source = cleaned
            else otherJson = parseWhole(cleaned) != null
        }
        if (found == null) {
            for (payload in TvboxConfigDecoder.decodeBase64Payloads(bytes)) {
                val cleaned = TvboxConfigDecoder.clean(payload)
                found = findJsonObject(cleaned)
                if (found != null) {
                    source = cleaned
                    break
                }
            }
        }
        if (found == null && !plainFirst) {
            found = findJsonObject(text)
            if (found != null) source = ""
        }
        if (found == null) {
            throw TvboxConfigException(
                when {
                    otherJson -> "JSON 里没有 sites、lives 或 parses，不是 TVBox 配置"
                    looksEncrypted(bytes, text) -> "暂不支持加密的 TVBox 配置"
                    else -> "返回内容不是 TVBox 配置 JSON"
                },
            )
        }
        var root: JSONObject = found
        val original = source.orEmpty()
        val resolved = TvboxConfigDecoder.resolveRelative(original, baseUrl)
        if (resolved != original) root = findJsonObject(resolved) ?: root
        val json = if (resolved.isNotEmpty() && parseWhole(resolved) != null) resolved.trim() else root.toString()
        return Decoded(fromJson(root), json)
    }

    private fun looksLikePlainJson(text: String): Boolean {
        val head = text.trimStart()
        return head.startsWith("{") || head.startsWith("//") || head.startsWith("/*")
    }

    /** Android 的 org.json 会把 / 转义成 \/，部分爬虫按原样匹配 ext 里的地址，这里还原。 */
    internal fun extString(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        is String -> value.trim()
        else -> unescapeSlashes(value.toString())
    }

    internal fun unescapeSlashes(json: String): String {
        if (!json.contains("\\/")) return json
        val sb = StringBuilder(json.length)
        var i = 0
        while (i < json.length) {
            val c = json[i]
            if (c == '\\' && i + 1 < json.length) {
                val next = json[i + 1]
                if (next == '/') sb.append('/') else sb.append(c).append(next)
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun fromJson(root: JSONObject): TvboxConfig {
        val sites = root.optJSONArray("sites")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val ext = extString(o.opt("ext"))
                    add(
                        TvboxSite(
                            key = o.optString("key"),
                            name = o.optString("name"),
                            type = o.optInt("type", -1),
                            api = o.optString("api"),
                            ext = ext,
                            jar = o.optString("jar"),
                            raw = o.toString(2),
                            index = o.optInt("indexs", 0) == 1,
                        ),
                    )
                }
            }
        }.orEmpty()
        val depots = buildList {
            root.optJSONArray("urls")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url")
                    if (url.isNotBlank()) add(TvboxDepot(o.optString("name").ifBlank { url }, url))
                }
            }
            root.optJSONArray("storeHouse")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("sourceUrl")
                    if (url.isNotBlank()) add(TvboxDepot(o.optString("sourceName").ifBlank { url }, url))
                }
            }
        }
        val flags = root.optJSONArray("flags")?.let { arr ->
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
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
            flags = flags,
        )
    }

    private fun isConfig(o: JSONObject): Boolean = CONFIG_KEYS.any { o.opt(it) is JSONArray }

    private fun parseWhole(text: String): JSONObject? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{")) return null
        return runCatching { JSONObject(trimmed) }.getOrNull()
    }

    /** 只接受带 TVBox 配置字段的对象，跳过网页里的 CSS/JS 花括号片段。 */
    private fun findJsonObject(text: String): JSONObject? {
        parseWhole(text)?.let { if (isConfig(it)) return it }
        if (CONFIG_KEYS.none { text.contains(it) }) return null
        var start = text.indexOf('{')
        var attempts = 0
        val lastEnd = text.lastIndexOf('}')
        while (start >= 0 && start < lastEnd && attempts < 50) {
            val end = TvboxConfigDecoder.objectEnd(text, start)
            val slice = text.substring(start, if (end > 0) end else lastEnd + 1)
            if (CONFIG_KEYS.any { slice.contains(it) }) {
                attempts++
                accept(slice)?.let { return it }
                accept(TvboxConfigDecoder.clean(slice))?.let { return it }
                if (end > 0 && end <= lastEnd) {
                    accept(TvboxConfigDecoder.clean(text.substring(start, lastEnd + 1)))?.let { return it }
                }
            }
            start = text.indexOf('{', start + 1)
        }
        return null
    }

    private fun accept(slice: String): JSONObject? =
        runCatching { JSONObject(slice) }.getOrNull()?.takeIf { isConfig(it) }

    private fun looksEncrypted(bytes: ByteArray, text: String): Boolean {
        val head = text.trimStart().take(16)
        val jpeg = bytes.size > 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        if (jpeg && !text.trimStart().startsWith("{")) return true
        if (head.startsWith("2423") || head.startsWith("efbb")) return true
        return false
    }
}
