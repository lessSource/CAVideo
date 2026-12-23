package com.account.cavideo.data.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class RequestParam(
    val key: String,
    val value: String,
    val enabled: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key)
        put("value", value)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): RequestParam = RequestParam(
            key = obj.optString("key", ""),
            value = obj.optString("value", ""),
            enabled = obj.optBoolean("enabled", true),
        )
    }
}

data class ValueValidateRule(
    val notEmpty: Boolean = false,
    val regex: String = "",
    val deny: List<String> = emptyList(),
    val mustContain: List<String> = emptyList(),
) {
    val isEnabled: Boolean
        get() = notEmpty || regex.isNotBlank() || deny.any { it.isNotBlank() } || mustContain.any { it.isNotBlank() }

    fun toJson(): JSONObject = JSONObject().apply {
        put("notEmpty", notEmpty)
        put("regex", regex)
        put("deny", JSONArray(deny))
        put("mustContain", JSONArray(mustContain))
    }

    companion object {
        fun fromJson(obj: JSONObject?): ValueValidateRule? {
            if (obj == null) return null
            return ValueValidateRule(
                notEmpty = obj.optBoolean("notEmpty", false),
                regex = obj.optString("regex", ""),
                deny = obj.optJSONArray("deny").toStringList(),
                mustContain = obj.optJSONArray("mustContain").toStringList(),
            )
        }
    }
}

data class SelectorRule(
    val selector: String = "",
    val extractType: String = "text", // text, ownText, attr, innerHtml, outerHtml
    val attr: String = "",
    val index: Int? = null,
    val validate: ValueValidateRule? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("selector", selector)
        put("extractType", extractType)
        put("attr", attr)
        if (index != null) put("index", index)
        if (validate != null) put("validate", validate.toJson())
    }

    companion object {
        fun fromJson(obj: JSONObject): SelectorRule = SelectorRule(
            selector = obj.optString("selector", ""),
            extractType = obj.optString("extractType", "text").ifBlank { "text" },
            attr = obj.optString("attr", ""),
            index = if (obj.has("index") && !obj.isNull("index")) obj.optInt("index") else null,
            validate = ValueValidateRule.fromJson(obj.optJSONObject("validate")),
        )
    }
}

data class PositionTargetConfig(
    val index: Int = 0,
    val from: String = "start", // start | end
    val scope: Int? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("index", index)
        put("from", from)
        if (scope != null) put("scope", scope)
    }

    companion object {
        fun fromJson(obj: JSONObject): PositionTargetConfig = PositionTargetConfig(
            index = obj.optInt("index", 0),
            from = obj.optString("from", "start").ifBlank { "start" },
            scope = if (obj.has("scope") && !obj.isNull("scope")) obj.optInt("scope") else null,
        )
    }
}

data class PositionScopeConfig(
    val mode: String = "children", // siblings | children
    val selector: String = "",
    val itemSelector: String = "",
    val groupSize: Int = 0,
    val incomplete: String = "keep", // keep | drop
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("mode", mode)
        put("selector", selector)
        if (itemSelector.isNotBlank()) put("itemSelector", itemSelector)
        if (groupSize > 0) put("groupSize", groupSize)
        put("incomplete", incomplete)
    }

    companion object {
        fun fromJson(obj: JSONObject): PositionScopeConfig = PositionScopeConfig(
            mode = obj.optString("mode", "children").ifBlank { "children" },
            selector = obj.optString("selector", ""),
            itemSelector = obj.optString("itemSelector", ""),
            groupSize = obj.optInt("groupSize", 0),
            incomplete = obj.optString("incomplete", "keep").ifBlank { "keep" },
        )
    }
}

data class FieldRule(
    val selectors: List<SelectorRule> = emptyList(),
    val trim: Boolean = true,
    val regex: String = "",
    val replace: Map<String, String> = emptyMap(),
    val postProcessor: String = "",
    val defaultValue: String = "",
    val remark: String = "",
    val validate: ValueValidateRule? = null,
    val positions: List<PositionTargetConfig> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("selectors", JSONArray(selectors.map { it.toJson() }))
        put("trim", trim)
        put("regex", regex)
        put("replace", JSONObject().apply {
            replace.forEach { (k, v) -> put(k, v) }
        })
        put("postProcessor", postProcessor)
        put("defaultValue", defaultValue)
        put("remark", remark)
        if (validate != null) put("validate", validate.toJson())
        if (positions.isNotEmpty()) {
            put("position", JSONArray(positions.map { it.toJson() }))
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): FieldRule {
            val selectorsArr = obj.optJSONArray("selectors")
            val selectors = buildList {
                if (selectorsArr != null) {
                    for (i in 0 until selectorsArr.length()) {
                        selectorsArr.optJSONObject(i)?.let { add(SelectorRule.fromJson(it)) }
                    }
                }
            }
            val replaceMap = linkedMapOf<String, String>()
            obj.optJSONObject("replace")?.let { rep ->
                val keys = rep.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    replaceMap[k] = rep.optString(k, "")
                }
            }
            val posList = buildList {
                val posObj = obj.optJSONObject("position")
                val posArr = obj.optJSONArray("position")
                if (posObj != null) {
                    add(PositionTargetConfig.fromJson(posObj))
                } else if (posArr != null) {
                    for (i in 0 until posArr.length()) {
                        posArr.optJSONObject(i)?.let { add(PositionTargetConfig.fromJson(it)) }
                    }
                }
            }
            return FieldRule(
                selectors = selectors,
                trim = obj.optBoolean("trim", true),
                regex = obj.optString("regex", ""),
                replace = replaceMap,
                postProcessor = obj.optString("postProcessor", ""),
                defaultValue = obj.optString("defaultValue", ""),
                remark = obj.optString("remark", ""),
                validate = ValueValidateRule.fromJson(obj.optJSONObject("validate")),
                positions = posList,
            )
        }
    }
}

data class ParseTree(
    val attachKey: String? = null,
    val attachContainers: List<String>? = null,
    val matchMode: String = "nested", // nested | first | index
    val scope: String = "root", // root | current
    val containers: List<String> = emptyList(),
    val itemSelectors: List<String> = emptyList(),
    val requireds: List<String> = emptyList(),
    val isArr: Boolean = true,
    val fields: Map<String, FieldRule> = emptyMap(),
    val childrens: List<ParseTree> = emptyList(),
    val positionScopes: List<PositionScopeConfig> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        if (attachKey != null) put("attachKey", attachKey) else put("attachKey", JSONObject.NULL)
        if (attachContainers != null) put("attachContainers", JSONArray(attachContainers)) else put("attachContainers", JSONObject.NULL)
        put("matchMode", matchMode)
        put("scope", scope)
        put("containers", JSONArray(containers))
        put("itemSelectors", JSONArray(itemSelectors))
        put("requireds", JSONArray(requireds))
        put("isArr", isArr)
        put("fields", JSONObject().apply {
            fields.forEach { (k, v) -> put(k, v.toJson()) }
        })
        if (childrens.isNotEmpty()) {
            put("childrens", JSONArray(childrens.map { it.toJson() }))
        }
        if (positionScopes.isNotEmpty()) {
            put("positionScopes", JSONArray(positionScopes.map { it.toJson() }))
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): ParseTree {
            val fieldsMap = linkedMapOf<String, FieldRule>()
            obj.optJSONObject("fields")?.let { fObj ->
                val keys = fObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    fObj.optJSONObject(k)?.let { fieldsMap[k] = FieldRule.fromJson(it) }
                }
            }
            val childArr = obj.optJSONArray("childrens") ?: obj.optJSONArray("children")
            val children = buildList {
                if (childArr != null) {
                    for (i in 0 until childArr.length()) {
                        childArr.optJSONObject(i)?.let { add(fromJson(it)) }
                    }
                }
            }
            val posScopesArr = obj.optJSONArray("positionScopes")
            val posScopes = buildList {
                if (posScopesArr != null) {
                    for (i in 0 until posScopesArr.length()) {
                        posScopesArr.optJSONObject(i)?.let { add(PositionScopeConfig.fromJson(it)) }
                    }
                }
            }
            val itemSels = obj.optJSONArray("itemSelectors").toStringList()
            val containers = obj.optJSONArray("containers").toStringList()
            val attachKey = if (obj.has("attachKey") && !obj.isNull("attachKey")) {
                obj.optString("attachKey", "").ifBlank { null }
            } else null
            val attachContainers = if (obj.has("attachContainers") && !obj.isNull("attachContainers")) {
                obj.optJSONArray("attachContainers")?.toStringList()
            } else null
            val defaultIsArr = if (obj.has("isArr") && !obj.isNull("isArr")) {
                obj.optBoolean("isArr", true)
            } else {
                itemSels.isNotEmpty() || containers.size != 1
            }
            return ParseTree(
                attachKey = attachKey,
                attachContainers = attachContainers,
                matchMode = obj.optString("matchMode", "nested").ifBlank { "nested" },
                scope = obj.optString("scope", "root").ifBlank { "root" },
                containers = containers,
                itemSelectors = itemSels,
                requireds = obj.optJSONArray("requireds").toStringList(),
                isArr = defaultIsArr,
                fields = fieldsMap,
                childrens = children,
                positionScopes = posScopes,
            )
        }
    }
}

enum class RuleRole(val label: String) {
    HOME("首页"),
    VIDEO_LIST("视频列表"),
    VIDEO_DETAIL("视频详情"),
    SEARCH("搜索"),
    USER_LIST("演员列表"),
    USER_DETAIL("演员详情"),
    MAKER_LIST("厂商列表"),
    MAKER_DETAIL("厂商详情"),
    GENERAL("通用规则"),
}

data class SavedWebParserRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sourceFileName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val url: String = "",
    val method: String = "GET",
    val body: String = "",
    val contentType: String = "application/x-www-form-urlencoded",
    val paramPlacement: String = "query", // query | body
    val queryParams: List<RequestParam> = emptyList(),
    val headers: List<RequestParam> = emptyList(),
    val userAgent: String = "",
    val executeJs: Boolean = false,
    val waitSeconds: Int = 10,
    val enabled: Boolean = true,
    val tree: ParseTree,
) {
    val isHomeRule: Boolean
        get() = name.trim().lowercase().let { it.endsWith("-home") || it.endsWith("home") }

    val ruleMode: AppRuleMode
        get() = AppRuleMode.fromPrefix(groupLabel)

    val groupLabel: String
        get() {
            val idx = name.indexOf('-')
            if (idx < 0) return "其他"
            val prefix = name.substring(0, idx).trim()
            return prefix.ifEmpty { "其他" }
        }

    val role: RuleRole
        get() {
            val lower = name.lowercase()
            return when {
                isHomeRule -> RuleRole.HOME
                lower.contains("search") || name.contains("搜索") -> RuleRole.SEARCH
                lower.contains("video-detail") || lower.contains("视频详情") -> RuleRole.VIDEO_DETAIL
                lower.contains("video-list") || lower.contains("视频列表") -> RuleRole.VIDEO_LIST
                lower.contains("user-detail") || lower.contains("演员详情") -> RuleRole.USER_DETAIL
                lower.contains("user-list") || lower.contains("演员列表") -> RuleRole.USER_LIST
                lower.contains("maker-detail") || lower.contains("厂商详情") -> RuleRole.MAKER_DETAIL
                lower.contains("maker-list") || lower.contains("厂商列表") -> RuleRole.MAKER_LIST
                lower.contains("detail") || name.contains("详情") -> RuleRole.VIDEO_DETAIL
                lower.contains("list") || name.contains("列表") -> RuleRole.VIDEO_LIST
                else -> RuleRole.GENERAL
            }
        }

    val isListCapable: Boolean
        get() = role == RuleRole.VIDEO_LIST ||
            role == RuleRole.USER_LIST ||
            role == RuleRole.MAKER_LIST ||
            role == RuleRole.SEARCH ||
            (role == RuleRole.GENERAL && (tree.itemSelectors.isNotEmpty() || tree.isArr))

    val hasParsableFields: Boolean
        get() = tree.fields.values.any { f -> f.selectors.any { it.selector.isNotBlank() || it.extractType != "text" } } ||
            tree.childrens.isNotEmpty() ||
            tree.positionScopes.isNotEmpty()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("sourceFileName", sourceFileName)
        put("createdAt", createdAt)
        put("updatedAt", updatedAt)
        put("url", url)
        put("method", method)
        put("body", body)
        put("contentType", contentType)
        put("paramPlacement", paramPlacement)
        put("queryParams", JSONArray(queryParams.map { it.toJson() }))
        put("headers", JSONArray(headers.map { it.toJson() }))
        put("userAgent", userAgent)
        put("executeJs", executeJs)
        put("waitSeconds", waitSeconds)
        put("enabled", enabled)
        put("tree", tree.toJson())
    }

    companion object {
        fun fromJson(obj: JSONObject, fallbackName: String = "导入规则"): SavedWebParserRule {
            val treeObj = obj.optJSONObject("tree") ?: obj
            val method = obj.optString("method", "GET").uppercase().ifBlank { "GET" }
            val contentType = obj.optString("contentType", "application/x-www-form-urlencoded")
                .ifBlank { "application/x-www-form-urlencoded" }
            val placement = obj.optString("paramPlacement", "").ifBlank {
                if (method == "POST" || method == "PUT" || method == "PATCH") "body" else "query"
            }
            val qParams = buildList {
                val arr = obj.optJSONArray("queryParams")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { add(RequestParam.fromJson(it)) }
                    }
                }
            }
            val hdrs = buildList {
                val arr = obj.optJSONArray("headers")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { add(RequestParam.fromJson(it)) }
                    }
                }
            }
            val now = System.currentTimeMillis()
            val name = obj.optString("name", "").trim().ifBlank {
                obj.optString("sourceFileName", "").removeSuffix(".json").trim().ifBlank { fallbackName }
            }
            return SavedWebParserRule(
                id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                name = name,
                sourceFileName = obj.optString("sourceFileName", ""),
                createdAt = obj.optLong("createdAt", now),
                updatedAt = obj.optLong("updatedAt", now),
                url = obj.optString("url", ""),
                method = method,
                body = obj.optString("body", ""),
                contentType = contentType,
                paramPlacement = placement,
                queryParams = qParams,
                headers = hdrs,
                userAgent = obj.optString("userAgent", "").trim(),
                executeJs = obj.optBoolean("executeJs", false),
                waitSeconds = obj.optInt("waitSeconds", 10),
                enabled = obj.optBoolean("enabled", true),
                tree = ParseTree.fromJson(treeObj),
            )
        }

        fun parseImportJson(rawJson: String, fallbackName: String = "导入规则"): List<SavedWebParserRule> {
            val trimmed = rawJson.trim()
            require(trimmed.isNotEmpty()) { "规则 JSON 内容为空" }
            return if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { add(fromJson(it, "$fallbackName-${i + 1}")) }
                    }
                }
            } else {
                val obj = JSONObject(trimmed)
                val rulesArr = obj.optJSONArray("rules")
                if (rulesArr != null) {
                    buildList {
                        for (i in 0 until rulesArr.length()) {
                            rulesArr.optJSONObject(i)?.let { add(fromJson(it, "$fallbackName-${i + 1}")) }
                        }
                    }
                } else {
                    listOf(fromJson(obj, fallbackName))
                }
            }
        }
    }
}

data class WebParserLogEntry(
    val level: String,
    val path: String,
    val event: String,
    val message: String,
    val selector: String? = null,
    val count: Int? = null,
)

data class WebParserRunResult(
    val finalUrl: String,
    val statusCode: Int,
    val elapsedMs: Long,
    val htmlBytes: Int,
    val records: List<Map<String, Any?>>,
    val logs: List<WebParserLogEntry>,
    val error: String? = null,
)

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return buildList {
        for (i in 0 until length()) {
            val s = optString(i, "")
            if (s.isNotEmpty()) add(s)
        }
    }
}
