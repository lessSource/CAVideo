package com.account.cavideo.data.engine

import com.account.cavideo.data.model.AppSettings
import com.account.cavideo.data.model.SiteEndpoint
import com.account.cavideo.data.model.SiteParseType
import com.account.cavideo.data.model.SiteSource
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class BuiltSiteRequest(
    val url: String,
    val method: String,
    val headers: Map<String, String>,
    val body: Map<String, String>,
    val rawBody: String,
    val contentType: String,
    val userAgent: String,
    val executeJs: Boolean,
    val waitSeconds: Int,
)

/**
 * 站点源 v2 统一请求构建器：
 * - 统一对 path / query / body / headers 做 ${var} 与 {var} 变量替换
 * - 相对 path 自动拼接 source.baseUrl
 * - page > 1 且模板未包含页码占位符时，兜底替换或追加分页参数
 */
object SiteRequestBuilder {

    /** 需要 JSON 响应时补上的 Accept；默认网页 Accept（与 WorkBench 一致）由 WebParserHttpClient 发送 */
    const val ACCEPT_JSON = "application/json,text/plain,*/*;q=0.8"

    private val templateVarRegex = Regex("""\$?\{([a-zA-Z0-9_]+)\}""")

    fun build(
        source: SiteSource,
        endpoint: SiteEndpoint,
        params: Map<String, String> = emptyMap(),
        overrideUrl: String? = null,
        page: Int = 1,
        defaultUserAgent: String = AppSettings.DEFAULT_UA,
    ): BuiltSiteRequest {
        val req = endpoint.request
        val safePage = page.coerceAtLeast(1)
        val vars = linkedMapOf<String, String>().apply {
            putAll(params)
            // ${wd} 与 ${keyword} 等价
            params["keyword"]?.let { if (!params.containsKey("wd")) put("wd", it) }
            put("page", safePage.toString())
            put("pg", safePage.toString())
        }

        var hadPagePlaceholder = false
        fun substitute(raw: String): String {
            if (raw.isEmpty()) return raw
            return templateVarRegex.replace(raw) { match ->
                val key = match.groupValues[1]
                if (key == "page" || key == "pg") {
                    hadPagePlaceholder = true
                    return@replace safePage.toString()
                }
                vars[key] ?: match.value
            }
        }

        val unresolved = Regex("""\$?\{[a-zA-Z0-9_]+\}""")
        val rawTemplate = if (!overrideUrl.isNullOrBlank()) overrideUrl.trim() else req.path.trim()
        // 首页筛选地址已由 VideoHomeParser 处理过可选片段，这里没有占位符时原样返回
        val prepared = applyOptionalSegments(rawTemplate) { key ->
            if (key == "page" || key == "pg") safePage.toString() else vars[key].orEmpty()
        }
        val resolvedBase = resolveUrl(
            rawPath = clearUnresolved(encodePathValues(substitute(prepared)), unresolved),
            baseUrl = source.baseUrl.trim(),
        )

        val substitutedQuery = linkedMapOf<String, String>()
        req.query.forEach { (k, v) ->
            if (k.isBlank()) return@forEach
            // 覆盖 URL（分类 / 筛选地址）里已有的同名参数优先，其余端点 query 仍补上
            if (!overrideUrl.isNullOrBlank() && Regex("[?&]" + Regex.escape(k.trim()) + "=").containsMatchIn(resolvedBase)) return@forEach
            substitutedQuery[k.trim()] = substitute(v)
        }

        val substitutedBody = linkedMapOf<String, String>()
        req.body.forEach { (k, v) ->
            if (k.isNotBlank()) substitutedBody[k.trim()] = substitute(v)
        }
        val substitutedRawBody = substitute(req.rawBody)

        val headers = linkedMapOf<String, String>()
        source.headers.forEach { (k, v) -> if (k.isNotBlank()) headers[k.trim()] = substitute(v) }
        req.headers.forEach { (k, v) -> if (k.isNotBlank()) headers[k.trim()] = substitute(v) }
        // 未显式写 Accept 时：accept 为 json，或未指定且解析类型是 JSON / MacCMS，则请求 JSON 响应
        if (headers.keys.none { it.equals("Accept", ignoreCase = true) }) {
            val wantsJson = when (req.accept) {
                "json" -> true
                "html" -> false
                else -> endpoint.parse.type != SiteParseType.HTML
            }
            if (wantsJson) headers["Accept"] = ACCEPT_JSON
        }

        // 未提供的变量按空值处理；查询串里因此变空的参数随后去掉，路径占位与 MacCMS 横杠保持原样
        var finalUrl = collapsePathSlashes(dropEmptyPlaceholderQuery(
            appendQuery(resolvedBase, substitutedQuery.mapValues { it.value.replace(unresolved, "") }),
        ))
        if (safePage > 1 && !hadPagePlaceholder) {
            val defaultPageKey = if (endpoint.parse.type == SiteParseType.MACCMS) "pg" else "page"
            finalUrl = injectFallbackPage(finalUrl, safePage, defaultPageKey)
        }

        val ua = req.userAgent.trim().ifBlank { defaultUserAgent }.ifBlank { AppSettings.DEFAULT_UA }
        return BuiltSiteRequest(
            url = finalUrl,
            method = req.method.uppercase().ifBlank { "GET" },
            headers = headers,
            body = substitutedBody,
            rawBody = substitutedRawBody,
            contentType = req.contentType,
            userAgent = ua,
            executeJs = req.executeJs,
            waitSeconds = req.waitSeconds,
        )
    }

    /**
     * 把参数写进请求：模板（路径 / query / body / 覆盖地址）里已有 ${key} 占位符时交给变量替换；
     * 否则覆盖已有的同名固定参数（如 query 里写死的 sort=popular），都没有时按请求方式追加到 query 或表单 body。
     */
    fun withParam(
        endpoint: SiteEndpoint,
        overrideUrl: String?,
        key: String,
        value: String,
    ): Pair<SiteEndpoint, String?> {
        val req = endpoint.request
        val placeholder = Regex("""\$?\{""" + Regex.escape(key) + """\}""")
        val templates = listOf(req.path, req.rawBody, overrideUrl.orEmpty()) + req.query.values + req.body.values
        if (templates.any { placeholder.containsMatchIn(it) }) return endpoint to overrideUrl

        fun replaceInUrl(url: String): String? {
            val q = url.indexOf('?')
            if (q < 0) return null
            var found = false
            val query = url.substring(q + 1).split('&').joinToString("&") { part ->
                if (part.substringBefore('=') == key) {
                    found = true
                    "$key=$value"
                } else part
            }
            return if (found) url.substring(0, q + 1) + query else null
        }

        if (!overrideUrl.isNullOrBlank()) {
            replaceInUrl(overrideUrl)?.let { return endpoint to it }
        }
        if (req.query.containsKey(key)) {
            return endpoint.copy(request = req.copy(query = req.query + (key to value))) to overrideUrl
        }
        if (req.body.containsKey(key)) {
            return endpoint.copy(request = req.copy(body = req.body + (key to value))) to overrideUrl
        }
        val post = req.method.equals("POST", ignoreCase = true)
        val next = if (post && req.rawBody.isBlank()) {
            req.copy(body = req.body + (key to value))
        } else {
            req.copy(query = req.query + (key to value))
        }
        return endpoint.copy(request = next) to overrideUrl
    }

    /** 未提供的变量按空值处理；路径占位与 MacCMS 横杠保持原样，查询串中变空的参数由 dropEmptyPlaceholderQuery 去掉 */
    private fun clearUnresolved(raw: String, unresolved: Regex): String {
        val q = raw.indexOf('?')
        if (q < 0) return raw.replace(unresolved, "")
        val query = raw.substring(q + 1).split('&').joinToString("&") { part ->
            val eq = part.indexOf('=')
            if (eq < 0) part else part.substring(0, eq + 1) + part.substring(eq + 1).replace(unresolved, "")
        }
        return raw.substring(0, q).replace(unresolved, "") + "?" + query
    }


    /**
     * 处理路径里的可选片段（在变量替换之前调用）：
     * - 可选块 [..]：块内含占位符且全部为空时整块删除，否则去掉方括号保留内容
     * - 自动剔除：/key/${key} 在 key 为空时整段删除（如 /year/${year}）
     * 不带方括号的 --- 横杠占位保持原样
     */
    internal fun applyOptionalSegments(raw: String, valueOf: (String) -> String): String {
        if (!raw.contains('[') && !raw.contains('{')) return raw
        val withoutEmptyBlocks = optionalBlockRegex.replace(raw) { m ->
            val inner = m.groupValues[1]
            val keys = templateVarRegex.findAll(inner).map { it.groupValues[1] }.toList()
            if (keys.isNotEmpty() && keys.all { valueOf(it).isBlank() }) "" else inner
        }
        return emptyKeySegmentRegex.replace(withoutEmptyBlocks) { m ->
            // 只在路径段名与占位符同名时自动剔除，避免误删 /id/${type} 这类固定前缀
            if (m.groupValues[1].equals(m.groupValues[2], ignoreCase = true) && valueOf(m.groupValues[2]).isBlank()) "" else m.value
        }
    }

    private val optionalBlockRegex = Regex("""\[([^\[\]]*)\]""")
    private val emptyKeySegmentRegex = Regex("""/([A-Za-z_][A-Za-z0-9_]*)/\$?\{([A-Za-z0-9_]+)\}(?=$|[/?#.])""")

    /** 路径里因空占位符产生的连续斜杠合并为一个（如 /${address}/${year} 中 address 为空），不动 \/\/ 协议部分 */
    private fun collapsePathSlashes(url: String): String {
        val q = url.indexOf('?').let { if (it < 0) url.length else it }
        val schemeEnd = url.indexOf("://").let { if (it < 0) 0 else it + 3 }
        if (schemeEnd > q) return url
        return url.substring(0, schemeEnd) + url.substring(schemeEnd, q).replace(Regex("/{2,}"), "/") + url.substring(q)
    }

    /** 路径中的空格编码为 %20，避免相对地址解析失败；其余字符保持原样 */
    internal fun encodePathValues(url: String): String = if (url.contains(' ')) url.replace(" ", "%20") else url

    internal fun resolveUrl(rawPath: String, baseUrl: String): String {
        val path = rawPath.trim()
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        if (baseUrl.isBlank()) return path
        if (path.isEmpty()) return baseUrl
        if (path.startsWith("?")) {
            return if (baseUrl.contains("?")) "$baseUrl&${path.removePrefix("?")}" else "$baseUrl$path"
        }
        return WebParserEngine.resolveUrl(path, baseUrl)
    }

    private fun appendQuery(url: String, query: Map<String, String>): String {
        if (query.isEmpty() || url.isBlank()) return url
        val parsed = url.toHttpUrlOrNull()
        if (parsed != null) {
            val builder = parsed.newBuilder()
            query.forEach { (k, v) -> builder.setQueryParameter(k, v) }
            return builder.build().toString()
        }
        val sep = if (url.contains("?")) "&" else "?"
        val encoded = query.entries.joinToString("&") { (k, v) -> "$k=$v" }
        return "$url$sep$encoded"
    }

    /** 去掉查询串里值为空的参数（未选的可选筛选项），路径中的占位与 MacCMS 横杠分隔保持原样 */
    private fun dropEmptyPlaceholderQuery(url: String): String {
        val q = url.indexOf('?')
        if (q < 0) return url
        val kept = url.substring(q + 1).split('&').filter { part ->
            val eq = part.indexOf('=')
            part.isNotEmpty() && (eq < 0 || eq < part.length - 1)
        }
        val path = url.substring(0, q)
        return if (kept.isEmpty()) path else path + "?" + kept.joinToString("&")
    }

    private fun injectFallbackPage(url: String, page: Int, defaultKey: String): String {
        val pageRegex = Regex("([?&](?:page|pg|p)=)\\d*")
        return when {
            pageRegex.containsMatchIn(url) -> pageRegex.replace(url) { it.groupValues[1] + page }
            url.contains("?") -> "$url&$defaultKey=$page"
            else -> "$url?$defaultKey=$page"
        }
    }
}
