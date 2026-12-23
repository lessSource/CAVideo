package com.account.cavideo.util

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.util.IdentityHashMap

/** 调试用格式化打印：DebugLog.d(data, "标签") 或顶层 debugPrint(data, "标签") */
fun debugPrint(data: Any?, label: String = "", tag: String = DebugLog.DEFAULT_TAG) = DebugLog.d(data, label, tag)

object DebugLog {
    const val DEFAULT_TAG = "CAVideoDebug"

    /** 输出开关 */
    var enabled: Boolean = true

    private const val MAX_CHUNK = 3500
    private const val MAX_DEPTH = 20

    fun d(data: Any?, label: String = "", tag: String = DEFAULT_TAG) = print(false, data, label, null, tag)

    fun e(data: Any?, label: String = "", throwable: Throwable? = null, tag: String = DEFAULT_TAG) =
        print(true, data, label, throwable, tag)

    private fun print(error: Boolean, data: Any?, label: String, throwable: Throwable?, tag: String) {
        if (!enabled) return
        val title = if (label.isBlank()) tag else "$tag · $label"
        val body = format(data) + (throwable?.let { "\n" + Log.getStackTraceString(it) } ?: "")
        val text = "┌── $title\n$body\n└── $title"
        splitChunks(text).forEach { chunk ->
            // JVM 单元测试里 android.util.Log 不可用时退回标准输出
            runCatching { if (error) Log.e(tag, chunk) else Log.d(tag, chunk) }.onFailure { println(chunk) }
        }
    }

    /** 把任意数据格式化成带 2 空格缩进的多行文本 */
    fun format(data: Any?): String = formatValue(data, 0, IdentityHashMap())

    private fun formatValue(data: Any?, depth: Int, seen: IdentityHashMap<Any, Boolean>): String {
        val pad = "  ".repeat(depth)
        val childPad = "  ".repeat(depth + 1)
        return when (data) {
            null -> "null"
            is String -> formatString(data)
            is Number, is Boolean, is Char -> data.toString()
            is JSONObject -> data.toString(2)
            is JSONArray -> data.toString(2)
            is Map<*, *> -> {
                if (data.isEmpty()) return "{}"
                if (depth >= MAX_DEPTH || seen.put(data, true) != null) return "{…}"
                val body = data.entries.joinToString(",\n") { (k, v) ->
                    childPad + formatKey(k) + ": " + formatValue(v, depth + 1, seen)
                }
                seen.remove(data)
                "{\n$body\n$pad}"
            }
            is Iterable<*> -> formatList(data.toList(), depth, seen)
            is Array<*> -> formatList(data.toList(), depth, seen)
            else -> prettyToString(data.toString())
        }
    }

    private fun formatKey(key: Any?): String = when (key) {
        is JSONObject, is JSONArray, is Map<*, *>, is Iterable<*> -> formatValue(key, 0, IdentityHashMap())
        else -> key?.toString() ?: "null"
    }

    private fun formatList(list: List<*>, depth: Int, seen: IdentityHashMap<Any, Boolean>): String {
        if (list.isEmpty()) return "[]"
        if (depth >= MAX_DEPTH || seen.put(list, true) != null) return "[…]"
        val childPad = "  ".repeat(depth + 1)
        val body = list.joinToString(",\n") { childPad + formatValue(it, depth + 1, seen) }
        seen.remove(list)
        return "[\n$body\n${"  ".repeat(depth)}]"
    }

    private fun formatString(text: String): String {
        val trimmed = text.trim()
        return when {
            trimmed.startsWith("{") && trimmed.endsWith("}") ->
                runCatching { JSONObject(trimmed).toString(2) }.getOrDefault(text)
            trimmed.startsWith("[") && trimmed.endsWith("]") ->
                runCatching { JSONArray(trimmed).toString(2) }.getOrDefault(text)
            else -> text
        }
    }

    /** 把 data class 的单行 toString() 按括号层级展开成多行，忽略引号内的括号与逗号 */
    internal fun prettyToString(text: String): String {
        if (text.none { it == '(' || it == '[' || it == '{' }) return text
        val out = StringBuilder()
        var depth = 0
        var inQuotes = false
        var i = 0
        fun newline() = out.append('\n').append("  ".repeat(depth))
        fun nextNonSpace(from: Int): Char? = (from until text.length).firstOrNull { !text[it].isWhitespace() }?.let { text[it] }
        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes -> {
                    out.append(c)
                    if (c == '\\' && i + 1 < text.length) out.append(text[++i])
                    else if (c == '"') inQuotes = false
                }
                c == '"' -> { inQuotes = true; out.append(c) }
                c == '(' || c == '[' || c == '{' -> {
                    out.append(c)
                    val close = when (c) { '(' -> ')'; '[' -> ']'; else -> '}' }
                    if (nextNonSpace(i + 1) != close) { depth++; newline() }
                }
                c == ')' || c == ']' || c == '}' -> {
                    val prev = out.trimEnd().lastOrNull()
                    if (prev != '(' && prev != '[' && prev != '{') { depth = (depth - 1).coerceAtLeast(0); newline() }
                    out.append(c)
                }
                c == ',' -> {
                    out.append(c)
                    newline()
                    while (i + 1 < text.length && text[i + 1] == ' ') i++
                }
                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }

    /** 超过单条日志上限时按换行边界分段；单行过长时再按长度切开 */
    internal fun splitChunks(text: String, max: Int = MAX_CHUNK): List<String> {
        if (text.length <= max) return listOf(text)
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (line in text.split('\n')) {
            var rest = line
            while (rest.length > max) {
                if (current.isNotEmpty()) { chunks += current.toString(); current.clear() }
                chunks += rest.substring(0, max)
                rest = rest.substring(max)
            }
            val extra = if (current.isEmpty()) rest.length else rest.length + 1
            if (current.length + extra > max) { chunks += current.toString(); current.clear() }
            if (current.isNotEmpty()) current.append('\n')
            current.append(rest)
        }
        if (current.isNotEmpty()) chunks += current.toString()
        return chunks
    }
}
