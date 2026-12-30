package com.account.cavideo.data.model

import org.json.JSONArray
import org.json.JSONObject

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
    val selectorMode: String = "firstNonEmpty",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("selectors", JSONArray(selectors.map { it.toJson() }))
        if (selectorMode != "firstNonEmpty") put("selectorMode", selectorMode)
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
                selectorMode = obj.optString("selectorMode", "firstNonEmpty"),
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

data class WebParserLogEntry(
    val level: String,
    val path: String,
    val event: String,
    val message: String,
    val selector: String? = null,
    val count: Int? = null,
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
