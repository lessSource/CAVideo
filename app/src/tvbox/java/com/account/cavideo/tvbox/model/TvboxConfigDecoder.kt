package com.account.cavideo.tvbox.model

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Base64

/** TVBox 配置的外层解码与 JSON 清洗。 */
internal object TvboxConfigDecoder {

    /** 图片隐写配置的标记：8 位随机字符 + "**"，后面是 Base64。 */
    private val BASE64_MARK = Regex("[A-Za-z0-9]{8}[*][*]")

    /** 取出 "**" 之后的 Base64 内容；按字节扫描，避免前面的图片二进制干扰。可能有多个候选。 */
    fun decodeBase64Payloads(bytes: ByteArray): List<String> {
        val latin = String(bytes, Charsets.ISO_8859_1)
        if (!latin.contains("**")) return emptyList()
        val out = ArrayList<String>()
        var tried = 0
        for (m in BASE64_MARK.findAll(latin)) {
            if (tried++ >= 8) break
            val clean = StringBuilder()
            var i = m.range.last + 1
            while (i < latin.length) {
                val c = latin[i++]
                when {
                    c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '+' || c == '/' -> clean.append(c)
                    c == '-' -> clean.append('+')
                    c == '_' -> clean.append('/')
                    c.isWhitespace() -> Unit
                    else -> break
                }
            }
            if (clean.length < 8) continue
            if (clean.length % 4 == 1) clean.setLength(clean.length - 1)
            val decoded = runCatching { Base64.getDecoder().decode(clean.toString()) }.getOrNull() ?: continue
            out.add(String(decoded, Charsets.UTF_8).removePrefix("\uFEFF"))
        }
        return out
    }

    /** 去掉字符串外的 // 与 /* */ 注释，以及对象、数组末尾多余的逗号。 */
    fun clean(text: String): String {
        val sb = StringBuilder(text.length)
        val n = text.length
        var i = 0
        var inString = false
        while (i < n) {
            val c = text[i]
            if (inString) {
                sb.append(c)
                if (c == '\\' && i + 1 < n) {
                    sb.append(text[i + 1])
                    i += 2
                    continue
                }
                if (c == '"') inString = false
                i++
                continue
            }
            when {
                c == '"' -> { inString = true; sb.append(c); i++ }
                c == '/' && i + 1 < n && text[i + 1] == '/' -> {
                    while (i < n && text[i] != '\n' && text[i] != '\r') i++
                }
                c == '/' && i + 1 < n && text[i + 1] == '*' -> {
                    val end = text.indexOf("*/", i + 2)
                    i = if (end < 0) n else end + 2
                    sb.append(' ')
                }
                c == '}' || c == ']' -> {
                    var k = sb.length - 1
                    while (k >= 0 && sb[k].isWhitespace()) k--
                    if (k >= 0 && sb[k] == ',') sb.deleteCharAt(k)
                    sb.append(c); i++
                }
                else -> { sb.append(c); i++ }
            }
        }
        return sb.toString()
    }

    /** 找出从 [start] 处 '{' 开始、括号配平的对象结尾（不含）。找不到返回 -1。 */
    fun objectEnd(text: String, start: Int): Int {
        var depth = 0
        var inString = false
        var i = start
        while (i < text.length) {
            val c = text[i]
            if (inString) {
                if (c == '\\') i++ else if (c == '"') inString = false
            } else when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) return i + 1 }
            }
            i++
        }
        return -1
    }

    private val RELATIVE = Regex("""(:\s*")(\.{1,2})/""")

    /** 把以 "./" 或 "../" 开头的字符串值展开成相对配置地址的绝对地址。 */
    fun resolveRelative(json: String, baseUrl: String): String {
        if (baseUrl.isBlank() || (!json.contains("\"./") && !json.contains("\"../"))) return json
        val base = baseUrl.toHttpUrlOrNull() ?: return json
        fun dir(rel: String): String? = base.resolve(rel)?.toString()?.substringBefore('?')?.substringBefore('#')
        val here = dir("./") ?: return json
        val up = dir("../") ?: return json
        return RELATIVE.replace(json) { it.groupValues[1] + if (it.groupValues[2] == "..") up else here }
    }
}
