package com.account.cavideo.data.model

import com.account.cavideo.data.engine.VideoHomeParser
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class SiteEndpointType(val key: String, val label: String) {
    HOME("home", "首页"),
    CATEGORY("category", "分类"),
    SEARCH("search", "搜索"),
    DETAIL("detail", "详情"),
    PLAYER("player", "播放页"),
    USER_DETAIL("userDetail", "演员详情"),
    MAKER_DETAIL("makerDetail", "制作商详情");

    companion object {
        fun fromKey(key: String?): SiteEndpointType? =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) }
    }
}

enum class SiteParseType(val key: String, val label: String) {
    HTML("html", "HTML"),
    JSON("json", "JSON"),
    MACCMS("maccms", "MacCMS");

    companion object {
        fun fromKey(key: String?): SiteParseType =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: HTML
    }
}

data class JsonParseNode(
    val path: String = "",
    val multiple: Boolean? = null,
    val attachKey: String = "",
    val fields: Map<String, String> = emptyMap(),
    val children: List<JsonParseNode> = emptyList(),
) {
    fun hasRule(): Boolean =
        path.isNotBlank() || fields.isNotEmpty() || children.any { it.hasRule() }

    fun toJson(): JSONObject = JSONObject().apply {
        if (path.isNotBlank()) put("path", path)
        if (multiple != null) put("multiple", multiple)
        if (attachKey.isNotBlank()) put("attachKey", attachKey)
        if (fields.isNotEmpty()) put("fields", JSONObject(fields))
        if (children.isNotEmpty()) {
            put("children", JSONArray().apply { children.forEach { put(it.toJson()) } })
        }
    }

    companion object {
        fun fromJson(obj: JSONObject?): JsonParseNode? {
            if (obj == null) return null
            val path = obj.optString("path", "").trim()
            val multiple: Boolean? = if (obj.has("multiple") && !obj.isNull("multiple")) obj.optBoolean("multiple") else null
            val attachKey = obj.optString("attachKey", "").trim()
            val fieldsObj = obj.optJSONObject("fields")
            val fields = linkedMapOf<String, String>()
            if (fieldsObj != null) {
                val keys = fieldsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = fieldsObj.optString(k, "").trim()
                    if (k.isNotBlank() && v.isNotBlank()) fields[k.trim()] = v
                }
            }
            val childrenArr = obj.optJSONArray("children")
            val children = buildList {
                if (childrenArr != null) {
                    for (i in 0 until childrenArr.length()) {
                        fromJson(childrenArr.optJSONObject(i))?.let { add(it) }
                    }
                }
            }
            val node = JsonParseNode(path = path, multiple = multiple, attachKey = attachKey, fields = fields, children = children)
            return if (node.hasRule() || multiple != null || attachKey.isNotBlank()) node else null
        }
    }
}

data class JsonParseConfig(
    /** V3 统一 JSON 节点树 */
    val tree: JsonParseNode? = null,
    val detailUrlTemplate: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        if (tree != null && tree.hasRule()) put("tree", tree.toJson())
        if (detailUrlTemplate.isNotBlank()) put("detailUrlTemplate", detailUrlTemplate)
    }

    companion object {
        fun defaultFields(): Map<String, String> = linkedMapOf(
            "id" to "vod_id",
            "name" to "vod_name",
            "pic" to "vod_pic",
            "url" to "vod_id",
            "remark" to "vod_remarks",
            "desc" to "vod_content",
            "type" to "type_name",
            "date" to "vod_time",
        )

        fun preset(listPath: String = "list", categoriesPath: String = "class", detailUrlTemplate: String = ""): JsonParseConfig {
            val cleanList = listPath.trim().ifBlank { "list" }
            val cleanCats = categoriesPath.trim()
            val children = buildList {
                add(JsonParseNode(attachKey = "hot", path = cleanList, multiple = true, fields = defaultFields()))
                if (cleanCats.isNotBlank()) {
                    add(JsonParseNode(attachKey = "categories", path = cleanCats, multiple = true, fields = linkedMapOf("name" to "type_name", "id" to "type_id")))
                }
            }
            return JsonParseConfig(
                tree = JsonParseNode(path = "$", multiple = false, children = children),
                detailUrlTemplate = detailUrlTemplate.trim(),
            )
        }

        fun fromJson(obj: JSONObject?): JsonParseConfig {
            if (obj == null) return JsonParseConfig()
            return JsonParseConfig(
                tree = JsonParseNode.fromJson(obj.optJSONObject("tree")),
                detailUrlTemplate = obj.optString("detailUrlTemplate", "").trim(),
            )
        }
    }
}

data class SiteParse(
    val type: SiteParseType = SiteParseType.HTML,
    val rule: ParseTree? = null,
    val json: JsonParseConfig? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("type", type.key)
        if (type == SiteParseType.HTML && rule != null) put("rule", rule.toJson())
        if (type == SiteParseType.JSON && json != null) put("json", json.toJson())
    }

    companion object {
        fun fromJson(obj: JSONObject?): SiteParse {
            if (obj == null) return SiteParse()
            val type = SiteParseType.fromKey(obj.optString("type", "html"))
            return SiteParse(
                type = type,
                rule = obj.optJSONObject("rule")?.let { ParseTree.fromJson(it) },
                json = if (type == SiteParseType.JSON) JsonParseConfig.fromJson(obj.optJSONObject("json")) else null,
            )
        }
    }
}

data class SiteRequest(
    val method: String = "GET",
    val path: String = "/",
    val query: Map<String, String> = emptyMap(),
    val body: Map<String, String> = emptyMap(),
    val rawBody: String = "",
    val contentType: String = "application/x-www-form-urlencoded",
    val headers: Map<String, String> = emptyMap(),
    val userAgent: String = "",
    val executeJs: Boolean = false,
    val waitSeconds: Int = 10,
    /** 期望的响应类型："json" / "html"；为空时按解析类型决定（JSON、MacCMS 用 JSON，其余用网页 HTML） */
    val accept: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("method", method.uppercase().ifBlank { "GET" })
        put("path", path.ifBlank { "/" })
        if (query.isNotEmpty()) put("query", JSONObject(query))
        if (body.isNotEmpty()) put("body", JSONObject(body))
        else if (rawBody.isNotBlank()) put("body", rawBody)
        if (method.uppercase() !in setOf("GET", "HEAD") && contentType.isNotBlank()) {
            put("contentType", contentType)
        }
        if (headers.isNotEmpty()) put("headers", JSONObject(headers))
        if (userAgent.isNotBlank()) put("userAgent", userAgent)
        if (accept.isNotBlank()) put("accept", accept)
        if (executeJs) {
            put("executeJs", true)
            if (waitSeconds != 10) put("waitSeconds", waitSeconds)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject?): SiteRequest {
            if (obj == null) return SiteRequest()
            val bodyVal = obj.opt("body")
            val bodyMap = if (bodyVal is JSONObject) jsonToStringMap(bodyVal) else emptyMap()
            val rawBody = if (bodyVal is String) bodyVal else ""
            return SiteRequest(
                method = obj.optString("method", "GET").uppercase().ifBlank { "GET" },
                path = obj.optString("path", "/").trim().ifBlank { "/" },
                query = jsonToStringMap(obj.optJSONObject("query")),
                body = bodyMap,
                rawBody = rawBody,
                contentType = obj.optString("contentType", "application/x-www-form-urlencoded"),
                headers = jsonToStringMap(obj.optJSONObject("headers")),
                userAgent = obj.optString("userAgent", "").trim(),
                accept = obj.optString("accept", "").trim().lowercase(),
                executeJs = obj.optBoolean("executeJs", false),
                waitSeconds = obj.optInt("waitSeconds", 10).coerceIn(0, 60),
            )
        }
    }
}


data class SharedParseRule(
    val key: String,
    val name: String = "",
    val parse: SiteParse = SiteParse(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key)
        if (name.isNotBlank()) put("name", name)
        put("parse", parse.toJson())
    }

    companion object {
        fun fromJson(obj: JSONObject): SharedParseRule {
            val key = obj.optString("key", "").trim()
            require(key.isNotBlank()) { "共享规则缺少 key" }
            return SharedParseRule(
                key = key,
                name = obj.optString("name", "").trim(),
                parse = SiteParse.fromJson(obj.optJSONObject("parse")),
            )
        }
    }
}

data class ListSortConfig(
    val param: String = "sort",
    val options: List<VideoHomeFilterOption> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("param", param.ifBlank { "sort" })
        if (options.isNotEmpty()) {
            put("options", JSONArray(options.map { it.toJson() }))
        }
    }

    companion object {
        fun fromJson(obj: JSONObject?): ListSortConfig? {
            if (obj == null) return null
            val options = parseFilterOptions(obj.optJSONArray("options"))
            val param = obj.optString("param", "sort").trim().ifBlank { "sort" }
            if (options.isEmpty() && !obj.has("param")) return null
            return ListSortConfig(param = param, options = options)
        }
    }
}

/** 列表/搜索端点上的筛选（与首页 filters 职责分离） */
data class SiteListFilter(
    val key: String,
    val name: String = "",
    val options: List<VideoHomeFilterOption> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key)
        if (name.isNotBlank()) put("name", name)
        if (options.isNotEmpty()) put("options", JSONArray(options.map { it.toJson() }))
    }

    companion object {
        fun fromJson(obj: JSONObject): SiteListFilter? {
            val key = obj.optString("key", "").trim()
            if (key.isBlank()) return null
            return SiteListFilter(
                key = key,
                name = obj.optString("name", "").trim().ifBlank { key },
                options = parseFilterOptions(obj.optJSONArray("options")),
            )
        }
    }
}

enum class ListLayoutType {
    /** 用户列表：网格，每行三格 */
    USER_GRID,

    /** 视频列表：网格，一列 */
    VIDEO_GRID_1,

    /** 视频列表：网格，两列 */
    VIDEO_GRID_2,

    /** 单列图文列表 */
    VIDEO_LIST_SINGLE;

    companion object {
        fun fromKey(raw: String?, mode: AppRuleMode): ListLayoutType {
            val key = raw?.trim()?.lowercase().orEmpty()
            return when (key) {
                // 新命名
                "user_grid", "user" -> USER_GRID
                "video_grid_1", "video_1" -> VIDEO_GRID_1
                "video_grid_2", "video_2" -> VIDEO_GRID_2
                "video_list_single", "video_single", "detail_list", "list" -> VIDEO_LIST_SINGLE

                // 旧命名兼容（历史配置/旧前端）
                "portrait_grid", "portrait", "video" -> VIDEO_GRID_2   // 旧竖版 3 列 → 现两列（按需调整）
                "landscape_grid", "landscape", "browse" -> VIDEO_GRID_2
                "featured_grid", "featured", "hero" -> VIDEO_GRID_1

                // 兜底：BROWSE 默认两列，其余默认一列（按你的业务调整）
                else -> if (mode == AppRuleMode.BROWSE) VIDEO_GRID_2 else VIDEO_GRID_1
            }
        }
    }
}

/**
 * 详情附加请求：详情页除主详情接口外，再请求一个返回播放线路的接口，
 * 把附加接口的线路追加到主详情线路后面。附加请求失败不影响主详情。
 */
data class DetailExtraRequest(
    val request: SiteRequest = SiteRequest(),
    /** 附加响应里的线路列表路径 */
    val list: String = "data",
    /** 线路名称字段 */
    val sourceName: String = "site_name",
    /** 播放串字段（MacCMS 格式 name$url#name$url$$$...） */
    val playUrl: String = "vod_play_url",
    /** 播放串内多组线路时的线路名字段；为空时不读取 */
    val playFrom: String = "vod_play_from",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("request", request.toJson())
        put("list", list.ifBlank { "data" })
        put("sourceName", sourceName.ifBlank { "site_name" })
        put("playUrl", playUrl.ifBlank { "vod_play_url" })
        put("playFrom", playFrom) // An explicit empty value disables the mapping.
    }

    companion object {
        fun fromJson(obj: JSONObject?): DetailExtraRequest? {
            if (obj == null) return null
            val request = SiteRequest.fromJson(obj.optJSONObject("request"))
            if (request.path.isBlank() || request.path == "/") {
                // 兼容直接把请求字段写在 extraRequest 上的写法
                val flatPath = obj.optString("path", "").trim()
                if (flatPath.isBlank()) return null
                return DetailExtraRequest(
                    request = SiteRequest.fromJson(obj),
                    list = obj.optString("list", "data").trim().ifBlank { "data" },
                    sourceName = obj.optString("sourceName", "site_name").trim().ifBlank { "site_name" },
                    playUrl = obj.optString("playUrl", "vod_play_url").trim().ifBlank { "vod_play_url" },
                    playFrom = if (obj.has("playFrom")) obj.optString("playFrom", "").trim() else "vod_play_from",
                )
            }
            return DetailExtraRequest(
                request = request,
                list = obj.optString("list", "data").trim().ifBlank { "data" },
                sourceName = obj.optString("sourceName", "site_name").trim().ifBlank { "site_name" },
                playUrl = obj.optString("playUrl", "vod_play_url").trim().ifBlank { "vod_play_url" },
                playFrom = if (obj.has("playFrom")) obj.optString("playFrom", "").trim() else "vod_play_from",
            )
        }
    }
}

data class SiteEndpoint(
    val request: SiteRequest = SiteRequest(),
    val ruleKey: String = "",
    val parse: SiteParse = SiteParse(),
    val layout: String = "",
    val searchable: Boolean? = null,
    val paging: Boolean = true,
    val sort: ListSortConfig? = null,
    val filters: List<SiteListFilter> = emptyList(),
    val categoryFilterMap: Map<String, String> = emptyMap(),
    val defaultFilterGroup: String = "",
    /**
     * 详情页背后大图的来源。空、detail、default：用详情返回的 pic（详情没给图时仍用列表传入的图）。
     * 其他值（如 list）：直接用打开详情时列表传过来的 pic。
     */
    val backdropPic: String = "",
    /** 详情附加请求；为空时详情只请求主接口 */
    val extraRequest: DetailExtraRequest? = null,
) {
    fun effectiveSearchable(defaultSearchable: Boolean): Boolean = searchable ?: defaultSearchable

    /** 背后大图是否直接使用列表传入的 pic。 */
    val useListBackdropPic: Boolean
        get() {
            val key = backdropPic.trim().lowercase()
            return key.isNotEmpty() && key != "detail" && key != "default"
        }

    fun toJson(embedParse: Boolean = true): JSONObject = JSONObject().apply {
        put("request", request.toJson())
        if (ruleKey.isNotBlank()) put("ruleKey", ruleKey)
        if (embedParse || ruleKey.isBlank()) put("parse", parse.toJson())
        if (layout.isNotBlank()) put("layout", layout)
        if (searchable != null) put("searchable", searchable)
        if (!paging) put("paging", false)
        if (sort != null) put("sort", sort.toJson())
        if (filters.isNotEmpty()) put("filters", JSONArray(filters.map { it.toJson() }))
        if (categoryFilterMap.isNotEmpty()) put("categoryFilterMap", JSONObject(categoryFilterMap))
        if (defaultFilterGroup.isNotBlank()) put("defaultFilterGroup", defaultFilterGroup)
        if (backdropPic.isNotBlank()) put("backdropPic", backdropPic)
        if (extraRequest != null) put("extraRequest", extraRequest.toJson())
    }

    companion object {
        fun fromJson(
            obj: JSONObject,
            rules: Map<String, SharedParseRule> = emptyMap()
        ): SiteEndpoint {
            val ruleKey = obj.optString("ruleKey", "").trim()
            val parse = resolveParse(ruleKey, obj.optJSONObject("parse"), rules, "端点")
            return SiteEndpoint(
                request = SiteRequest.fromJson(obj.optJSONObject("request")),
                ruleKey = ruleKey,
                parse = parse,
                layout = obj.optString("layout", "").trim(),
                searchable = if (obj.has("searchable")) obj.optBoolean("searchable") else null,
                paging = obj.optBoolean("paging", true),
                sort = ListSortConfig.fromJson(obj.optJSONObject("sort")),
                filters = parseListFilters(obj.optJSONArray("filters")),
                categoryFilterMap = jsonToStringMap(obj.optJSONObject("categoryFilterMap")),
                defaultFilterGroup = obj.optString("defaultFilterGroup", "").trim(),
                backdropPic = obj.optString("backdropPic", "").trim(),
                extraRequest = DetailExtraRequest.fromJson(obj.optJSONObject("extraRequest")),
            )
        }
    }
}

data class SiteListEndpoint(
    val key: String,
    val title: String,
    val request: SiteRequest = SiteRequest(),
    val ruleKey: String = "",
    val parse: SiteParse = SiteParse(),
    val layout: String = "",
    val searchable: Boolean = false,
    val paging: Boolean = true,
    val sort: ListSortConfig? = null,
    val filters: List<SiteListFilter> = emptyList(),
    val categoryFilterMap: Map<String, String> = emptyMap(),
    val defaultFilterGroup: String = "",
) {
    fun asEndpoint(): SiteEndpoint = SiteEndpoint(
        request = request,
        ruleKey = ruleKey,
        parse = parse,
        layout = layout,
        searchable = searchable,
        paging = paging,
        sort = sort,
        filters = filters,
        categoryFilterMap = categoryFilterMap,
        defaultFilterGroup = defaultFilterGroup,
    )

    fun toJson(embedParse: Boolean = true): JSONObject = JSONObject().apply {
        put("key", key)
        put("title", title)
        put("request", request.toJson())
        if (ruleKey.isNotBlank()) put("ruleKey", ruleKey)
        if (embedParse || ruleKey.isBlank()) put("parse", parse.toJson())
        if (layout.isNotBlank()) put("layout", layout)
        if (searchable) put("searchable", true)
        if (!paging) put("paging", false)
        if (sort != null) put("sort", sort.toJson())
        if (filters.isNotEmpty()) put("filters", JSONArray(filters.map { it.toJson() }))
        if (categoryFilterMap.isNotEmpty()) put("categoryFilterMap", JSONObject(categoryFilterMap))
        if (defaultFilterGroup.isNotBlank()) put("defaultFilterGroup", defaultFilterGroup)
    }

    companion object {
        fun fromJson(
            obj: JSONObject,
            rules: Map<String, SharedParseRule> = emptyMap()
        ): SiteListEndpoint? {
            val key = obj.optString("key", "").trim()
            if (key.isBlank()) return null
            val ruleKey = obj.optString("ruleKey", "").trim()
            val parse = resolveParse(ruleKey, obj.optJSONObject("parse"), rules, "列表「$key」")
            return SiteListEndpoint(
                key = key,
                title = obj.optString("title", "").trim().ifBlank { key },
                request = SiteRequest.fromJson(obj.optJSONObject("request")),
                ruleKey = ruleKey,
                parse = parse,
                layout = obj.optString("layout", "").trim(),
                searchable = obj.optBoolean("searchable", false),
                paging = obj.optBoolean("paging", true),
                sort = ListSortConfig.fromJson(obj.optJSONObject("sort")),
                filters = parseListFilters(obj.optJSONArray("filters")),
                categoryFilterMap = jsonToStringMap(obj.optJSONObject("categoryFilterMap")),
                defaultFilterGroup = obj.optString("defaultFilterGroup", "").trim(),
            )
        }
    }
}

data class SiteSource(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val baseUrl: String = "",
    val mode: AppRuleMode = AppRuleMode.VIDEO,
    val enabled: Boolean = true,
    val headers: Map<String, String> = emptyMap(),
    val filters: List<VideoHomeFilterConfig> = emptyList(),
    val endpoints: Map<SiteEndpointType, SiteEndpoint> = emptyMap(),
    val lists: List<SiteListEndpoint> = emptyList(),
    val filterGroups: Map<String, List<SiteListFilter>> = emptyMap(),
) {
    fun hasEndpoint(type: SiteEndpointType): Boolean = endpoints.containsKey(type)

    fun endpoint(type: SiteEndpointType): SiteEndpoint? = endpoints[type]

    fun list(key: String): SiteListEndpoint? =
        lists.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }

    fun isListTargetAvailable(target: String): Boolean = when {
        target.startsWith("list:") -> list(target.removePrefix("list:")) != null
        target == "category" -> hasEndpoint(SiteEndpointType.CATEGORY) || hasEndpoint(
            SiteEndpointType.HOME
        )

        else -> hasEndpoint(SiteEndpointType.SEARCH)
    }

    /** 当前目标在本站点不可用时，按 搜索 → 第一个独立列表 → 分类 选择 */
    fun preferredListTarget(current: String): String = when {
        isListTargetAvailable(current) -> current
        hasEndpoint(SiteEndpointType.SEARCH) -> "search"
        lists.isNotEmpty() -> "list:" + lists.first().key
        hasEndpoint(SiteEndpointType.CATEGORY) || hasEndpoint(SiteEndpointType.HOME) -> "category"
        else -> current
    }

    val primaryParseType: SiteParseType
        get() = endpoints.values.firstOrNull()?.parse?.type
            ?: lists.firstOrNull()?.parse?.type
            ?: SiteParseType.HTML

    fun referencedRuleKeys(): Set<String> = buildSet {
        endpoints.values.forEach { if (it.ruleKey.isNotBlank()) add(it.ruleKey) }
        lists.forEach { if (it.ruleKey.isNotBlank()) add(it.ruleKey) }
    }

    fun collectSharedRules(): List<SharedParseRule> {
        val out = linkedMapOf<String, SharedParseRule>()
        fun put(ruleKey: String, parse: SiteParse, fallbackName: String) {
            val key = ruleKey.ifBlank { return }
            if (key !in out) out[key] =
                SharedParseRule(key = key, name = fallbackName, parse = parse)
        }
        endpoints.forEach { (type, ep) -> put(ep.ruleKey, ep.parse, type.label) }
        lists.forEach { list -> put(list.ruleKey, list.parse, list.title) }
        return out.values.toList()
    }

    fun toJson(embedParse: Boolean = true): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("baseUrl", baseUrl)
        put("mode", if (mode == AppRuleMode.BROWSE) "browse" else "video")
        put("enabled", enabled)
        put("headers", JSONObject(headers))
        if (filters.isNotEmpty()) {
            put("filters", JSONArray(filters.map { it.toJson() }))
        }
        val epObj = JSONObject()
        endpoints.forEach { (type, ep) -> epObj.put(type.key, ep.toJson(embedParse)) }
        put("endpoints", epObj)
        if (lists.isNotEmpty()) {
            put("lists", JSONArray(lists.map { it.toJson(embedParse) }))
        }
        if (filterGroups.isNotEmpty()) {
            val groupsObj = JSONObject()
            filterGroups.forEach { (key, group) ->
                groupsObj.put(
                    key,
                    JSONArray(group.map { it.toJson() })
                )
            }
            put("filterGroups", groupsObj)
        }
    }

    companion object {
        fun fromJson(
            obj: JSONObject,
            rules: Map<String, SharedParseRule> = emptyMap()
        ): SiteSource {
            val rawName = obj.optString("name", "").trim()
            val rawId = obj.optString("id", "").trim()
            val id = rawId.ifBlank { rawName.ifBlank { UUID.randomUUID().toString() } }
            val name = rawName.ifBlank { id }
            val epObj = obj.optJSONObject("endpoints")
            val endpoints = linkedMapOf<SiteEndpointType, SiteEndpoint>()
            if (epObj != null) {
                val keys = epObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val type = SiteEndpointType.fromKey(key) ?: continue
                    val item = epObj.optJSONObject(key) ?: continue
                    endpoints[type] = SiteEndpoint.fromJson(item, rules)
                }
            }
            val lists = buildList {
                val arr = obj.optJSONArray("lists") ?: return@buildList
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { SiteListEndpoint.fromJson(it, rules)?.let(::add) }
                }
            }
            // 导出的站点源没有 makerDetail 端点；若共享规则里带了「<站点>-maker-detail」，直接作为制作商详情端点
            if (SiteEndpointType.MAKER_DETAIL !in endpoints) {
                val wanted = setOf("$id-maker-detail".lowercase(), "$name-maker-detail".lowercase())
                val makerRule = rules.values.firstOrNull {
                    it.key.lowercase() in wanted || it.name.lowercase() in wanted
                }
                if (makerRule != null) {
                    endpoints[SiteEndpointType.MAKER_DETAIL] = SiteEndpoint(ruleKey = makerRule.key, parse = makerRule.parse)
                }
            }
            val filters = VideoHomeParser.parseFilters(obj.opt("filters") ?: obj.opt("filter"))
            return SiteSource(
                id = id,
                name = name,
                baseUrl = obj.optString("baseUrl", "").trim(),
                mode = AppRuleMode.fromKey(obj.optString("mode", "video")),
                enabled = obj.optBoolean("enabled", true),
                headers = jsonToStringMap(obj.optJSONObject("headers")),
                filters = filters,
                endpoints = endpoints,
                lists = lists,
                filterGroups = parseFilterGroups(obj.optJSONObject("filterGroups")),
            )
        }

        /** 苹果 CMS 标准 JSON 采集接口零配置站点源 */
        fun macCmsPreset(
            name: String,
            baseUrl: String,
            mode: AppRuleMode = AppRuleMode.VIDEO,
            id: String = name.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_")
                .ifBlank { UUID.randomUUID().toString() },
        ): SiteSource {
            val cleanBase = baseUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
            val parse = SiteParse(type = SiteParseType.MACCMS)
            val ruleKey = "maccms"
            return SiteSource(
                id = id,
                name = name.trim().ifBlank { "MacCMS 站点" },
                baseUrl = cleanBase,
                mode = mode,
                enabled = true,
                endpoints = linkedMapOf(
                    SiteEndpointType.HOME to SiteEndpoint(
                        request = SiteRequest(
                            path = "",
                            query = linkedMapOf("ac" to "videolist", "pg" to "\${page}")
                        ),
                        ruleKey = ruleKey,
                        parse = parse,
                    ),
                    SiteEndpointType.CATEGORY to SiteEndpoint(
                        request = SiteRequest(
                            path = "",
                            query = linkedMapOf(
                                "ac" to "videolist",
                                "t" to "\${type}",
                                "pg" to "\${page}"
                            )
                        ),
                        ruleKey = ruleKey,
                        parse = parse,
                    ),
                    SiteEndpointType.SEARCH to SiteEndpoint(
                        request = SiteRequest(
                            path = "",
                            query = linkedMapOf(
                                "ac" to "videolist",
                                "wd" to "\${keyword}",
                                "pg" to "\${page}"
                            )
                        ),
                        ruleKey = ruleKey,
                        parse = parse,
                        searchable = true,
                    ),
                    SiteEndpointType.DETAIL to SiteEndpoint(
                        request = SiteRequest(
                            path = "",
                            query = linkedMapOf("ac" to "detail", "ids" to "\${id}")
                        ),
                        ruleKey = ruleKey,
                        parse = parse,
                    ),
                ),
            )
        }

        /** 自定义 JSON 接口站点源预设 */
        fun jsonPreset(
            name: String,
            baseUrl: String,
            jsonConfig: JsonParseConfig,
            mode: AppRuleMode = AppRuleMode.VIDEO,
            id: String = name.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_")
                .ifBlank { UUID.randomUUID().toString() },
        ): SiteSource {
            val parse = SiteParse(type = SiteParseType.JSON, json = jsonConfig)
            val ruleKey = "json-$id"
            return SiteSource(
                id = id,
                name = name.trim().ifBlank { "JSON 站点" },
                baseUrl = baseUrl.trim(),
                mode = mode,
                enabled = true,
                endpoints = linkedMapOf(
                    SiteEndpointType.HOME to SiteEndpoint(
                        request = SiteRequest(path = ""),
                        ruleKey = ruleKey,
                        parse = parse
                    ),
                    SiteEndpointType.CATEGORY to SiteEndpoint(
                        request = SiteRequest(path = ""),
                        ruleKey = ruleKey,
                        parse = parse
                    ),
                    SiteEndpointType.SEARCH to SiteEndpoint(
                        request = SiteRequest(
                            path = "",
                            query = linkedMapOf("wd" to "\${keyword}", "pg" to "\${page}")
                        ),
                        ruleKey = ruleKey,
                        parse = parse,
                        searchable = true,
                    ),
                    SiteEndpointType.DETAIL to SiteEndpoint(
                        request = SiteRequest(path = jsonConfig.detailUrlTemplate.ifBlank { "" }),
                        ruleKey = ruleKey,
                        parse = parse,
                    ),
                ),
            )
        }
    }
}

data class SiteSourceBundle(
    val version: Int = 3,
    val rules: List<SharedParseRule> = emptyList(),
    val sources: List<SiteSource> = emptyList(),
) {
    fun toJson(embedParse: Boolean = false): JSONObject {
        require(version == 3) { "仅支持站点源 v3 格式（version: 3）" }
        val shared = rules.associateByTo(linkedMapOf()) { it.key }
        val seenKeys = sources.flatMap { it.referencedRuleKeys() }.toSet() + shared.keys
        val encoded = JSONArray()
        for (source in sources) {
            fun localKey(key: String, parse: SiteParse, fallback: String): String {
                val base = key.trim().ifBlank {
                    val slug = fallback.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "rule" }
                    "${source.id}_$slug"
                }
                val existing = shared[base]
                if (existing == null) {
                    shared[base] = SharedParseRule(key = base, name = fallback.ifBlank { base }, parse = parse)
                    return base
                }
                if (existing.parse == parse) return base
                var n = 2
                while (shared.containsKey("${base}_$n") || seenKeys.contains("${base}_$n")) n++
                val unique = "${base}_$n"
                shared[unique] = SharedParseRule(key = unique, name = fallback.ifBlank { unique }, parse = parse)
                return unique
            }
            val prepared = source.copy(
                endpoints = source.endpoints.mapValues { (type, e) -> e.copy(ruleKey = localKey(e.ruleKey, e.parse, type.label)) },
                lists = source.lists.map { e -> e.copy(ruleKey = localKey(e.ruleKey, e.parse, e.title)) },
            )
            encoded.put(prepared.toJson(embedParse))
        }
        val flat = JSONObject().put("version", 3).put("sources", encoded)
        flat.put("rules", JSONArray(shared.values.map { it.toJson() }))
        return SiteSourceV3.encode(flat)
    }

    companion object {
        fun parseImportJson(rawJson: String): List<SiteSource> {
            val text = rawJson.trim().removePrefix("\uFEFF")
            require(text.isNotEmpty()) { "JSON 内容为空" }
            require(text.startsWith("{")) { "不是有效的站点源 v3 JSON 对象" }
            val input = JSONObject(text)
            require(input.optInt("version", 0) == 3) { "仅支持站点源 v3 格式（version: 3）" }
            val root = SiteSourceV3.decode(input)
            val rules = parseSharedRules(root.optJSONArray("rules"))
            val arr = root.optJSONArray("sources")
                ?: throw IllegalArgumentException("不是有效的站点源 v3 JSON（缺少 sources）")
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(SiteSource.fromJson(it, rules)) }
                }
            }.also {
                require(it.isNotEmpty()) { "未解析到任何站点源" }
            }
        }

        fun parseSharedRules(arr: JSONArray?): Map<String, SharedParseRule> {
            if (arr == null) return emptyMap()
            val out = linkedMapOf<String, SharedParseRule>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rule = SharedParseRule.fromJson(obj)
                out[rule.key] = rule
            }
            return out
        }
    }
}

private fun resolveParse(
    ruleKey: String,
    parseObj: JSONObject?,
    rules: Map<String, SharedParseRule>,
    label: String,
): SiteParse {
    if (ruleKey.isNotBlank()) {
        val shared = rules[ruleKey]
        if (shared != null) return shared.parse
        if (parseObj != null) return SiteParse.fromJson(parseObj)
        throw IllegalArgumentException("找不到共享规则 ruleKey=$ruleKey（$label）")
    }
    if (parseObj != null) return SiteParse.fromJson(parseObj)
    throw IllegalArgumentException("$label 缺少 ruleKey 或 parse")
}

private fun parseFilterOptions(arr: JSONArray?): List<VideoHomeFilterOption> {
    if (arr == null) return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val item = arr.opt(i) ?: continue
            when (item) {
                is JSONObject -> {
                    val id = item.optString("id", "").trim()
                    val name = item.optString("name", "").trim().ifBlank { id }
                    if (id.isNotBlank() || name.isNotBlank()) add(VideoHomeFilterOption(id = id, name = name))
                }

                is String -> {
                    val id = item.trim()
                    if (id.isNotBlank()) add(VideoHomeFilterOption(id = id, name = id))
                }

                is Number -> {
                    val id = item.toString()
                    add(VideoHomeFilterOption(id = id, name = id))
                }
            }
        }
    }
}

private fun parseListFilters(arr: JSONArray?): List<SiteListFilter> {
    if (arr == null) return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { SiteListFilter.fromJson(it)?.let(::add) }
        }
    }
}

private fun jsonToStringMap(obj: JSONObject?): Map<String, String> {
    if (obj == null) return emptyMap()
    val out = linkedMapOf<String, String>()
    val keys = obj.keys()
    while (keys.hasNext()) {
        val k = keys.next().trim()
        if (k.isBlank()) continue
        val v = obj.opt(k)
        out[k] = if (v == null || v == JSONObject.NULL) "" else v.toString()
    }
    return out
}

private fun parseFilterGroups(obj: JSONObject?): Map<String, List<SiteListFilter>> {
    if (obj == null) return emptyMap()
    val out = linkedMapOf<String, List<SiteListFilter>>()
    val keys = obj.keys()
    while (keys.hasNext()) {
        val key = keys.next().trim()
        if (key.isNotBlank()) out[key] = parseListFilters(obj.optJSONArray(key))
    }
    return out
}

/** 按当前分类解析列表筛选：categoryFilterMap 命中（先分类 ID，再分类名）→ defaultFilterGroup → 端点自身 filters。 */
fun resolveCategoryFilters(
    source: SiteSource,
    endpoint: SiteEndpoint,
    categoryId: String,
    categoryName: String,
): List<SiteListFilter> {
    val map = endpoint.categoryFilterMap
    val groupKey = categoryId.trim().takeIf { it.isNotBlank() }?.let { id -> map[id] }
        ?: categoryName.trim().takeIf { it.isNotBlank() }?.let { name ->
            map.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        }
    source.filterGroups[groupKey]?.let { return it }
    source.filterGroups[endpoint.defaultFilterGroup]?.let { return it }
    return endpoint.filters
}
