package com.account.cavideo.data.engine

import com.account.cavideo.data.model.FieldRule
import com.account.cavideo.data.model.ParseTree
import com.account.cavideo.data.model.SelectorRule
import com.account.cavideo.data.model.ValueValidateRule
import com.account.cavideo.data.model.WebParserLogEntry
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * Full Kotlin/Jsoup port of Vue WorkBench's web-parser-engine.ts & webParserTree.ts.
 */
object WebParserEngine {

    private const val MAX_TREE_DEPTH = 20
    private const val MAX_LOGS = 2000

    data class ParseOutcome(
        val records: List<Map<String, Any?>>,
        val logs: List<WebParserLogEntry>,
        val error: String? = null,
    )

    private class Trace(val logs: MutableList<WebParserLogEntry>, val path: String) {
        fun child(segment: String): Trace = Trace(logs, "$path$segment")
    }

    fun parseHtml(html: String, tree: ParseTree, baseUrl: String = ""): ParseOutcome {
        val logs = mutableListOf<WebParserLogEntry>()
        val trace = Trace(logs, "$")
        log(trace, "start", "开始解析网页内容")

        return try {
            val doc: Document = Jsoup.parse(html, baseUrl)
            val resolvedBase = resolveDocumentBase(doc, baseUrl)
            val result = parseNode(doc, doc, tree, 0, resolvedBase, trace)
            val records: List<Map<String, Any?>> = when (result) {
                is List<*> -> result.filterIsInstance<Map<String, Any?>>()
                is Map<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    listOf(result as Map<String, Any?>)
                }
                else -> emptyList()
            }
            ParseOutcome(records = records, logs = logs)
        } catch (e: Exception) {
            log(trace, "error", "解析异常：${e.message ?: "未知错误"}", "error")
            ParseOutcome(records = emptyList(), logs = logs, error = e.message ?: "解析失败")
        }
    }

    private fun log(
        trace: Trace?,
        event: String,
        message: String,
        level: String = "info",
        selector: String? = null,
        count: Int? = null,
    ) {
        if (trace == null) return
        if (trace.logs.size >= MAX_LOGS) return
        if (trace.logs.size == MAX_LOGS - 1) {
            trace.logs.add(
                WebParserLogEntry("warn", "$", "truncated", "日志达到 2000 条上限，后续明细已省略")
            )
            return
        }
        trace.logs.add(
            WebParserLogEntry(
                level = level,
                path = trace.path.take(500),
                event = event,
                message = message,
                selector = selector?.take(160),
                count = count,
            )
        )
    }

    private fun resolveDocumentBase(doc: Document, pageUrl: String): String {
        val baseHref = doc.selectFirst("base[href]")?.attr("href")?.trim().orEmpty()
        if (baseHref.isNotEmpty()) {
            return resolveUrl(baseHref, pageUrl)
        }
        return pageUrl
    }

    fun resolveUrl(raw: String, baseUrl: String): String {
        val value = raw.trim()
        if (value.isEmpty() || baseUrl.isEmpty()) return value
        if (value.startsWith("http://", true) || value.startsWith("https://", true) || value.startsWith("magnet:", true)) {
            return value
        }
        if (value.startsWith("//")) {
            val scheme = runCatching { URI(baseUrl).scheme }.getOrNull() ?: "https"
            return "$scheme:$value"
        }
        return runCatching {
            val base = URI(baseUrl)
            // Android 的 URI.resolve 在 base 没有路径时不会补 "/"，
            // 相对地址 vod_id 会变成 https://hostvod_id。桌面 Java 会补上斜杠。
            val basePath = base.path.orEmpty()
            val relativePath = !value.startsWith("/") && !value.startsWith("?") && !value.startsWith("#")
            if (basePath.isEmpty() && relativePath && base.scheme != null && base.rawAuthority != null) {
                val resolved = base.resolve("/$value").toString()
                resolved
            } else {
                base.resolve(value).toString()
            }
        }.getOrDefault(value)
    }

    private fun isSelfSelector(selector: String): Boolean {
        val s = selector.trim()
        return s.isEmpty() || s == ":root"
    }

    private fun selectAll(base: Element, selector: String, trace: Trace?): List<Element> {
        val s = selector.trim()
        if (isSelfSelector(s)) return listOf(base)
        return try {
            val elements = base.select(s).toList()
            log(
                trace,
                "selector",
                "选择器命中 ${elements.size} 个元素",
                if (elements.isNotEmpty()) "info" else "warn",
                s,
                elements.size,
            )
            elements
        } catch (e: Exception) {
            log(trace, "selector-error", "选择器无效：$s (${e.message})", "error", s)
            emptyList()
        }
    }

    private fun resolveItems(base: Element, containers: List<String>, trace: Trace?): List<Element> {
        val valid = containers.map { it.trim() }.filter { it.isNotEmpty() }
        if (valid.isEmpty()) return listOf(base)
        val out = mutableListOf<Element>()
        for (sel in valid) {
            out.addAll(selectAll(base, sel, trace))
        }
        return out
    }

    private fun listSelectors(tree: ParseTree): List<String> =
        tree.containers.map { it.trim() }.filter { it.isNotEmpty() }

    private fun attachSelectors(tree: ParseTree): List<String> =
        (tree.attachContainers ?: tree.containers).map { it.trim() }.filter { it.isNotEmpty() }

    private fun parseNode(
        root: Document,
        element: Element,
        tree: ParseTree,
        depth: Int,
        baseUrl: String,
        trace: Trace?,
    ): Any? {
        if (depth > MAX_TREE_DEPTH) {
            throw IllegalStateException("规则树嵌套过深")
        }
        if (tree.positionScopes.isNotEmpty()) {
            return parsePositionMapping(root, element, tree, depth, baseUrl, trace)
        }

        val ranges = resolveItems(element, listSelectors(tree), trace)
        val itemSelectors = tree.itemSelectors.map { it.trim() }.filter { it.isNotEmpty() }
        log(
            trace,
            "containers",
            "搜索范围命中 ${ranges.size} 个；每条记录：${if (itemSelectors.isNotEmpty()) itemSelectors.joinToString(" | ") else "容器本身"}；输出：${if (tree.isArr) "数组" else "单条"}",
            if (ranges.isNotEmpty()) "info" else "warn",
            (listSelectors(tree) + itemSelectors).joinToString(" | ").ifBlank { null },
            ranges.size,
        )

        val resultList = mutableListOf<Map<String, Any?>>()
        var expandedCount = 0
        var droppedCount = 0
        val recordTree = if (itemSelectors.isNotEmpty()) remapFieldsForItemSelectors(tree, itemSelectors) else tree

        fun consume(itemEl: Element, index: Int, activeTree: ParseTree, itemTrace: Trace?) {
            val values = parseItem(root, itemEl, index, activeTree, depth, baseUrl, itemTrace)
            if (values != null) resultList.add(values) else droppedCount += 1
        }

        if (itemSelectors.isNotEmpty()) {
            val combinedSelector = itemSelectors.joinToString(", ")
            val records = mutableListOf<Element>()
            for (range in ranges) {
                records.addAll(selectAll(range, combinedSelector, trace))
            }
            expandedCount = records.size
            log(
                trace,
                "expand",
                "按每条记录选择器展开为 ${records.size} 项",
                if (records.isNotEmpty()) "info" else "warn",
                itemSelectors.joinToString(" | "),
                records.size,
            )
            records.forEachIndexed { idx, itemEl ->
                consume(itemEl, idx, recordTree, trace?.child("[$idx]"))
            }
        } else {
            ranges.forEachIndexed { idx, itemEl ->
                val itemTrace = trace?.child("[$idx]")
                val expanded = expandListWrapper(itemEl, tree, depth, itemTrace)
                if (expanded != null) {
                    expandedCount += expanded.first.size
                    expanded.first.forEachIndexed { itemIdx, listItem ->
                        consume(listItem, itemIdx, expanded.second, itemTrace?.child(".items[$itemIdx]"))
                    }
                } else {
                    expandedCount += 1
                    consume(itemEl, idx, tree, itemTrace)
                }
            }
        }

        val emitted = if (tree.isArr) resultList.size else minOf(1, resultList.size)
        val summaryLevel = if (droppedCount > 0 || (expandedCount > 0 && emitted == 0)) "warn" else "info"
        log(
            trace,
            "summary",
            "节点摘要：容器 ${ranges.size} → 展开 $expandedCount → 丢弃 $droppedCount → 输出 $emitted",
            summaryLevel,
            count = emitted,
        )
        return if (tree.isArr) resultList else resultList.firstOrNull()
    }

    private fun parseItem(
        root: Document,
        itemEl: Element,
        index: Int,
        tree: ParseTree,
        depth: Int,
        baseUrl: String,
        trace: Trace?,
    ): Map<String, Any?>? {
        val values = linkedMapOf<String, Any?>()
        for ((key, fieldRule) in tree.fields) {
            val fieldTrace = trace?.child(".fields[\"$key\"]")
            values[key] = parseField(itemEl, fieldRule, baseUrl, fieldTrace)
        }
        return finalizeRecord(root, itemEl, index, tree, depth, values, tree.fields, baseUrl, trace)
    }

    private fun finalizeRecord(
        root: Document,
        itemEl: Element,
        index: Int,
        tree: ParseTree,
        depth: Int,
        values: MutableMap<String, Any?>,
        fieldRules: Map<String, FieldRule>,
        baseUrl: String,
        trace: Trace?,
    ): Map<String, Any?>? {
        for ((key, fieldRule) in fieldRules) {
            // 对象 / 数组值（postProcessor: "json"）只有为空对象 / 空数组时才算空。
            val value = values[key]
            val blank = if (value is String || value == null) (value as? String).orEmpty().trim().isEmpty() else isEmptyResult(value)
            if (fieldRule.validate?.notEmpty == true && blank) {
                log(trace?.child(".fields[\"$key\"]"), "drop", "字段不能为空，整条记录已丢弃", "warn")
                return null
            }
        }
        if (tree.requireds.isNotEmpty()) {
            val missing = tree.requireds.filter { key -> isMissingRequiredValue(values[key]) }
            if (missing.isNotEmpty()) {
                log(trace, "drop", "必填字段缺失，整条记录已丢弃：${missing.joinToString("、")}", "warn")
                return null
            }
        }

        for (child in tree.childrens) {
            val childKey = child.attachKey?.trim().orEmpty()
            if (childKey.isEmpty()) {
                log(trace, "rule", "子节点没有挂载名称，已跳过", "warn")
                continue
            }
            if (values.containsKey(childKey)) {
                log(trace, "rule", "子节点挂载名称与已有字段冲突，已跳过：$childKey", "warn")
                continue
            }
            val childEl = resolveChildElement(root, itemEl, index, child) ?: continue
            val childTrace = trace?.child("[\"$childKey\"]")
            val childResult = parseNode(root, childEl, child, depth + 1, baseUrl, childTrace)
            if (childResult != null && !isEmptyResult(childResult)) {
                values[childKey] = childResult
            }
        }
        return values
    }

    private fun resolveChildElement(
        root: Document,
        itemEl: Element,
        index: Int,
        child: ParseTree,
    ): Element? {
        val base: Element = if (child.scope == "current") itemEl else root
        return when (child.matchMode) {
            "nested" -> base
            "first" -> resolveItems(base, attachSelectors(child), null).firstOrNull()
            "index" -> resolveItems(base, attachSelectors(child), null).getOrNull(index)
            else -> base
        }
    }

    private fun isEmptyResult(result: Any?): Boolean = when (result) {
        is Collection<*> -> result.isEmpty()
        is Map<*, *> -> result.isEmpty()
        else -> false
    }

    /** 必填字段缺失：字符串为空、值为 null，或对象 / 数组为空。 */
    private fun isMissingRequiredValue(value: Any?): Boolean = when (value) {
        null -> true
        is String -> value.isEmpty()
        is Map<*, *> -> value.isEmpty()
        is Collection<*> -> value.isEmpty()
        else -> false
    }

    private fun parseField(
        itemEl: Element,
        rule: FieldRule,
        baseUrl: String,
        trace: Trace?,
    ): Any? {
        if (rule.selectorMode == "firstNonEmpty") return finalizeFieldValue(readFieldRaw(itemEl, rule, baseUrl, trace), rule, trace)
        val all = mutableListOf<Any?>()
        for (sel in rule.selectors) {
            val elements = if (isSelfSelector(sel.selector)) listOf(itemEl) else selectAll(itemEl, sel.selector, trace)
            val candidates = sel.index?.takeIf { it >= 0 }?.let { listOfNotNull(elements.getOrNull(it)) } ?: elements
            for (target in candidates) {
                val raw = extractRaw(target, sel, baseUrl)
                val valid = !raw.isNullOrEmpty() && isValueValid(raw, sel.validate ?: rule.validate)
                if (rule.selectorMode == "firstMatch") return finalizeFieldValue(if (valid) raw.orEmpty() else "", rule, trace)
                if (valid) all.add(finalizeFieldValue(raw.orEmpty(), rule, trace))
            }
        }
        return if (rule.selectorMode == "all") all else finalizeFieldValue("", rule, trace)
    }

    /** 统一处理默认值、后处理和字段日志。postProcessor 为 "json" 时返回解析出的对象 / 数组。 */
    private fun finalizeFieldValue(raw: String, rule: FieldRule, trace: Trace?): Any? {
        val value = if (raw.isEmpty()) rule.defaultValue else raw
        val processed = applyFieldPostProcess(value, rule)
        if (rule.postProcessor == "json") {
            var parsed = if (processed.isBlank()) null else parseEmbeddedJson(processed)
            // 内容本身已是合法 JSON（字符串里含 \" 转义引号）时，先反转义会破坏它；此时改用未反转义的文本再解析一次。
            if (parsed == null && processed.isNotBlank()) {
                val rawProcessed = applyFieldPostProcess(value, rule, decodeEscapes = false)
                parsed = parseEmbeddedJson(rawProcessed)
            }
            if (parsed != null) {
                val size = when (parsed) {
                    is Map<*, *> -> parsed.size
                    is Collection<*> -> parsed.size
                    else -> 0
                }
                log(trace, "field", "字段已解析为 JSON " + (if (parsed is List<*>) "数组" else "对象") + "，共 ${size} 项", "info", count = size)
                return parsed
            }
            log(
                trace,
                "field",
                if (processed.isEmpty()) "字段最终为空" else "字段内容未能解析为 JSON 对象或数组，已保留文本，长度 ${processed.length}",
                "warn",
                count = processed.length,
            )
            return processed
        }
        log(
            trace,
            "field",
            if (processed.isNotEmpty()) "字段完成，长度 ${processed.length}" else "字段最终为空",
            if (processed.isNotEmpty()) "info" else "warn",
            count = processed.length,
        )
        return processed
    }

    /**
     * 从文本中找出第一个完整的 JSON 对象或数组（跳过 var player_data= 这类前缀和结尾的 ;），
     * 正确跳过字符串里的括号与转义引号。解析成功返回 Map / List，失败返回 null。
     */
    private fun parseEmbeddedJson(text: String): Any? {
        parseJsonContainer(text.trim())?.let { return it }
        var start = 0
        while (start < text.length) {
            val open = text[start]
            if (open != '{' && open != '[') {
                start++
                continue
            }
            val end = findJsonSegmentEnd(text, start)
            if (end > start) {
                parseJsonContainer(text.substring(start, end + 1))?.let { return it }
            }
            start++
        }
        return null
    }

    private fun findJsonSegmentEnd(text: String, start: Int): Int {
        val stack = ArrayDeque<Char>()
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{', '[' -> stack.addLast(c)
                '}', ']' -> {
                    val expected = if (c == '}') '{' else '['
                    if (stack.isEmpty() || stack.removeLast() != expected) return -1
                    if (stack.isEmpty()) return i
                }
            }
        }
        return -1
    }

    private fun parseJsonContainer(segment: String): Any? {
        return try {
            when {
                segment.startsWith("{") -> jsonToKotlin(JSONObject(segment))
                segment.startsWith("[") -> jsonToKotlin(JSONArray(segment))
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun jsonToKotlin(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> {
            val map = linkedMapOf<String, Any?>()
            val keys = value.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = jsonToKotlin(value.opt(k))
            }
            map
        }
        is JSONArray -> (0 until value.length()).map { jsonToKotlin(value.opt(it)) }
        else -> value
    }

    private fun readFieldRaw(
        itemEl: Element,
        rule: FieldRule,
        baseUrl: String,
        trace: Trace?,
    ): String {
        for (selector in rule.selectors) {
            val merged = if (selector.validate != null) selector else selector.copy(validate = rule.validate)
            val hit = readSelector(itemEl, merged, baseUrl, trace)
            if (!hit.isNullOrEmpty()) return hit
        }
        return ""
    }

    private fun readSelector(
        element: Element,
        rule: SelectorRule,
        baseUrl: String,
        trace: Trace?,
    ): String? {
        val elements = if (isSelfSelector(rule.selector)) {
            listOf(element)
        } else {
            selectAll(element, rule.selector, trace)
        }
        if (elements.isEmpty()) return null

        val idx = rule.index
        if (idx != null && idx >= 0) {
            val target = elements.getOrNull(idx) ?: run {
                log(trace, "selector-index", "指定索引 $idx 超出命中范围", "warn", rule.selector)
                return null
            }
            val value = extractRaw(target, rule, baseUrl) ?: return null
            if (rule.validate != null && !isValueValid(value, rule.validate)) {
                log(trace, "validation", "候选值校验失败", "warn", rule.selector)
                return null
            }
            return value
        }

        for (target in elements) {
            val value = extractRaw(target, rule, baseUrl) ?: continue
            if (rule.validate != null && !isValueValid(value, rule.validate)) {
                continue
            }
            if (value.isEmpty()) continue
            return value
        }
        return null
    }

    /** Jsoup 的 text()/ownText() 对 <script>/<style> 始终返回空，内容在 data() 里。 */
    private fun isScriptOrStyle(target: Element): Boolean {
        val tag = target.tagName()
        return tag.equals("script", ignoreCase = true) || tag.equals("style", ignoreCase = true)
    }

    private fun textOf(target: Element, ownText: Boolean): String {
        val raw = when {
            isScriptOrStyle(target) -> target.data()
            ownText -> target.ownText()
            else -> target.text()
        }
        return raw.replace(Regex("\\s+"), " ").trim()
    }

    private fun extractRaw(target: Element, rule: SelectorRule, baseUrl: String): String? {
        return when (rule.extractType) {
            "ownText" -> textOf(target, ownText = true)
            "text" -> textOf(target, ownText = false)
            "innerHtml" -> target.html().ifEmpty { if (isScriptOrStyle(target)) target.data() else "" }
            "outerHtml" -> target.outerHtml()
            "attr" -> {
                if (rule.attr.isEmpty()) {
                    if (rule.selector.isNotEmpty()) null else target.outerHtml()
                } else if (rule.attr.startsWith("abs:")) {
                    val attrName = rule.attr.removePrefix("abs:")
                    val rel = target.attr(attrName)
                    val resolved = resolveUrl(rel, baseUrl)
                    resolved.ifEmpty { rel }
                } else {
                    target.attr(rule.attr)
                }
            }
            else -> textOf(target, ownText = false)
        }
    }

    private fun isValueValid(value: String, rule: ValueValidateRule?): Boolean {
        if (rule == null || !rule.isEnabled) return true
        val v = value.trim()
        if (rule.notEmpty && v.isEmpty()) return false
        if (rule.regex.isNotEmpty()) {
            val regex = compileRegex(rule.regex) ?: return false
            if (!regex.containsMatchIn(v)) return false
        }
        if (rule.deny.any { it.isNotEmpty() && v.contains(it) }) return false
        if (!rule.mustContain.all { it.isEmpty() || v.contains(it) }) return false
        return true
    }

    private fun applyFieldPostProcess(raw: String, rule: FieldRule, decodeEscapes: Boolean = true): String {
        var value = raw
        if (rule.trim) value = value.trim()
        // "unescape" 在正则之前执行，解码后的内容才能被字段正则直接匹配。
        // "json" 同样先解码；字段正则（如有）先截取，再由 finalizeFieldValue 解析成对象。
        if (rule.postProcessor == "unescape" || (rule.postProcessor == "json" && decodeEscapes)) value = unescapeJsonEscapes(value)
        if (rule.regex.isNotEmpty()) {
            val matches = matchAllAttribute(value, rule.regex)
            if (matches.isNotEmpty()) value = matches.first()
        }
        for ((pattern, target) in rule.replace) {
            val regex = compileRegex(pattern) ?: continue
            value = regex.replace(value) { mr ->
                target.replace("$0", mr.value)
            }
        }
        if (rule.postProcessor == "metaLine") {
            value = parseMetaLine(value)
        }
        if (rule.trim) value = value.trim()
        return value
    }

    /**
     * 解码 JSON / JavaScript 字符串转义：\" \/ \\ \n \t \r \b \f \uXXXX。
     * 无法识别的转义保留原样。
     */
    private fun unescapeJsonEscapes(value: String): String {
        if (!value.contains('\\')) return value
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c != '\\' || i + 1 >= value.length) {
                out.append(c)
                i++
                continue
            }
            val n = value[i + 1]
            if (n == 'u' && i + 5 < value.length) {
                val hex = value.substring(i + 2, i + 6)
                val code = if (hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) hex.toInt(16) else -1
                if (code >= 0) {
                    out.append(code.toChar())
                    i += 6
                    continue
                }
            }
            when (n) {
                '"' -> out.append('"')
                '/' -> out.append('/')
                '\\' -> out.append('\\')
                'n' -> out.append('\n')
                't' -> out.append('\t')
                'r' -> out.append('\r')
                'b' -> out.append('\b')
                'f' -> out.append('\u000C')
                else -> out.append(c).append(n)
            }
            i += 2
        }
        return out.toString()
    }

    private fun parseMetaLine(value: String): String {
        val list = value.split("·").map { it.trim() }.toMutableList()
        if (list.size < 3) return value
        list.removeAt(0)
        if (list.firstOrNull() == "0") list.removeAt(0)
        val result = list.toMutableList()
        val types = list.lastOrNull()
        if (types != null) {
            result.addAll(types.split(" ").filter { it.isNotEmpty() })
        }
        return result.joinToString("·")
    }

    private fun unwrapRegex(pattern: String): String {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .replace("\\/", "/")
            .replace("\\\"", "\"")
            .replace("&quot;", "\"")
    }

    private fun compileRegex(pattern: String): Regex? {
        val src = unwrapRegex(pattern)
        if (src.isEmpty()) return null
        return runCatching { Regex(src) }.getOrNull()
    }

    private fun matchAllAttribute(value: String, pattern: String): List<String> {
        val regex = compileRegex(pattern) ?: return emptyList()
        return regex.findAll(value).map { match ->
            if (match.groupValues.size > 1) match.groupValues[1] else match.value
        }.toList()
    }

    private fun remapFieldsForItemSelectors(tree: ParseTree, itemSelectors: List<String>): ParseTree {
        val normalized = itemSelectors.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (normalized.isEmpty()) return tree
        val remapped = tree.fields.mapValues { (_, field) ->
            if (field.selectors.size != 1) field
            else {
                val sel = field.selectors[0]
                if (sel.selector.trim() in normalized) {
                    field.copy(selectors = listOf(sel.copy(selector = "")))
                } else field
            }
        }
        return tree.copy(fields = remapped)
    }

    private fun expandListWrapper(
        item: Element,
        tree: ParseTree,
        depth: Int,
        trace: Trace?,
    ): Pair<List<Element>, ParseTree>? {
        if (depth <= 1 || !tree.isArr || tree.scope != "current" || tree.matchMode != "nested") return null
        val tag = item.tagName().lowercase()
        if (tag != "ul" && tag != "ol" || tree.childrens.isNotEmpty()) return null
        if (tree.fields.isEmpty()) return null

        var repeated: List<Element>? = null
        val itemFields = linkedMapOf<String, FieldRule>()
        for ((key, field) in tree.fields) {
            if (field.selectors.size != 1) return null
            val sel = field.selectors[0]
            if (isSelfSelector(sel.selector) || sel.index != null) return null
            val targets = selectAll(item, sel.selector, trace)
            if (targets.isEmpty() || targets.any { it.tagName().lowercase() != "li" || it.parent() != item }) return null
            if (repeated != null && repeated != targets) return null
            repeated = targets
            itemFields[key] = field.copy(selectors = listOf(sel.copy(selector = "")))
        }
        return repeated?.let { it to tree.copy(fields = itemFields) }
    }

    private fun parsePositionMapping(
        root: Document,
        element: Element,
        tree: ParseTree,
        depth: Int,
        baseUrl: String,
        trace: Trace?,
    ): Any? {
        val resultList = mutableListOf<Map<String, Any?>>()
        tree.positionScopes.forEachIndexed { scopeIdx, scope ->
            val fieldsForScope = tree.fields.mapNotNull { (key, rule) ->
                val chosen = rule.positions.firstOrNull { it.scope == scopeIdx }
                    ?: rule.positions.firstOrNull { it.scope == null }
                    ?: return@mapNotNull null
                Triple(key, chosen, rule)
            }
            val groups: List<Pair<Element, List<Element>>> = if (scope.mode == "siblings") {
                val nodes = selectAll(element, scope.selector, trace)
                val size = scope.groupSize.coerceAtLeast(1)
                nodes.chunked(size).mapNotNull { chunk ->
                    if (chunk.size < size && scope.incomplete == "drop") null
                    else chunk.firstOrNull()?.let { it to chunk }
                }
            } else {
                val containers = selectAll(element, scope.selector, trace)
                containers.mapNotNull { container ->
                    val children = if (scope.itemSelector.isBlank()) {
                        container.children().toList()
                    } else {
                        container.children().filter { it.`is`(scope.itemSelector) }
                    }
                    container to children
                }
            }
            groups.forEachIndexed { gIdx, (anchor, nodes) ->
                val values = linkedMapOf<String, Any?>()
                for ((key, posCfg, fieldRule) in fieldsForScope) {
                    val targetIdx = if (posCfg.from == "end") nodes.size - 1 - posCfg.index else posCfg.index
                    val targetEl = nodes.getOrNull(targetIdx)
                    val selfRule = if (fieldRule.selectors.isEmpty()) {
                        fieldRule.copy(selectors = listOf(SelectorRule(selector = "", extractType = "text")))
                    } else fieldRule
                    values[key] = if (targetEl != null) {
                        parseField(targetEl, selfRule, baseUrl, trace?.child("[$gIdx].fields[\"$key\"]"))
                    } else {
                        if (selfRule.selectorMode == "all") emptyList<String>() else finalizeFieldValue("", selfRule, trace?.child("[$gIdx].fields[\"$key\"]"))
                    }
                }
                val finalized = finalizeRecord(root, anchor, gIdx, tree, depth, values, tree.fields, baseUrl, trace?.child("[$gIdx]"))
                if (finalized != null) resultList.add(finalized)
            }
        }
        return if (tree.isArr) resultList else resultList.firstOrNull()
    }
}
