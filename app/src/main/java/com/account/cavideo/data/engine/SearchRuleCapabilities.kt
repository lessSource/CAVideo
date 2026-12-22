package com.account.cavideo.data.engine

import com.account.cavideo.data.model.RequestParam
import com.account.cavideo.data.model.SavedWebParserRule
import java.net.URLEncoder

/**
 * 搜索页规则能力判断与请求构造。
 *
 * 搜索字段：规则的请求参数（queryParams）、URL 或请求体里出现关键词参数
 * （wd、keyword、keyboard、q、s、search、key、query、kw），或 {keyword} 占位符。
 *
 * 分页：请求参数里有页码参数（page、p、pg、pagenum、pageindex），
 * URL / 请求体里有 {page} 或 page= 之类的页码参数，或 URL 路径里有页码段
 * （如 /page/2、/page-2.html），或路径文件名是「数字-数字-…」形式（如 /nvyouku/1-0-0-0-0-0.html，第一段为页码）。
 */
object SearchRuleCapabilities {

    private val searchKeys = setOf("wd", "keyword", "keyboard", "q", "s", "search", "key", "query", "kw")
    private val pageKeys = setOf("page", "p", "pg", "pagenum", "pageindex")

    private val urlSearchQuery = Regex("[?&](wd|keyword|keyboard|q|search|query|kw)=", RegexOption.IGNORE_CASE)
    private val bodySearchPair = Regex("(^|[&{,\\s\"'])(wd|keyword|keyboard|q|search|query|kw)(\"|')?\\s*[=:]", RegexOption.IGNORE_CASE)
    private val urlPageQuery = Regex("[?&](page|pg|pagenum|pageindex)=", RegexOption.IGNORE_CASE)
    private val bodyPagePair = Regex("(^|[&{\\s\"'])(page|pg|pagenum|pageindex)(\"|')?\\s*[=:]", RegexOption.IGNORE_CASE)
    private val pathPageSegment = Regex("/page[-/](\\d+)", RegexOption.IGNORE_CASE)
    private val dashPageFile = Regex("/(\\d+)((?:-\\d+)+\\.html?)$", RegexOption.IGNORE_CASE)

    private fun encode(value: String): String =
        runCatching { URLEncoder.encode(value, "UTF-8") }.getOrDefault(value)

    fun hasSearchField(rule: SavedWebParserRule): Boolean {
        if (rule.queryParams.any { it.key.trim().lowercase() in searchKeys }) return true
        val url = rule.url
        if (url.contains("{keyword}", true) || url.contains("{wd}", true)) return true
        if (urlSearchQuery.containsMatchIn(url)) return true
        val body = rule.body
        if (body.contains("{keyword}", true)) return true
        if (body.isNotBlank() && bodySearchPair.containsMatchIn(body)) return true
        return false
    }

    fun supportsPaging(rule: SavedWebParserRule): Boolean {
        if (rule.queryParams.any { it.key.trim().lowercase() in pageKeys }) return true
        val url = rule.url
        if (url.contains("{page}", true) || rule.body.contains("{page}", true)) return true
        if (urlPageQuery.containsMatchIn(url)) return true
        if (rule.body.isNotBlank() && bodyPagePair.containsMatchIn(rule.body)) return true
        val path = url.substringBefore('?').substringBefore('#')
        if (pathPageSegment.containsMatchIn(path)) return true
        if (dashPageFile.containsMatchIn(path)) return true
        return false
    }

    private fun replaceKeywordInUrl(url: String, keyword: String): String {
        val encoded = encode(keyword)
        if (url.contains("{keyword}", true)) return url.replace("{keyword}", encoded, ignoreCase = true)
        if (url.contains("{wd}", true)) return url.replace("{wd}", encoded, ignoreCase = true)
        return Regex("([?&](?:wd|keyword|keyboard|q|search|query|kw)=)[^&#]*", RegexOption.IGNORE_CASE)
            .replace(url) { m -> m.groupValues[1] + encoded }
    }

    private fun replacePageInUrl(url: String, page: Int): String {
        var out = url
        if (out.contains("{page}", true)) return out.replace("{page}", page.toString(), ignoreCase = true)
        if (urlPageQuery.containsMatchIn(out)) {
            return Regex("([?&](?:page|pg|pagenum|pageindex)=)\\d*", RegexOption.IGNORE_CASE)
                .replace(out) { it.groupValues[1] + page }
        }
        val qIndex = out.indexOf('?').let { if (it < 0) out.length else it }
        val path = out.substring(0, qIndex)
        val rest = out.substring(qIndex)
        if (pathPageSegment.containsMatchIn(path)) {
            return pathPageSegment.replace(path) { m -> m.value.replace(m.groupValues[1], page.toString()) } + rest
        }
        if (dashPageFile.containsMatchIn(path)) {
            return dashPageFile.replace(path) { m -> "/" + page + m.groupValues[2] } + rest
        }
        return out
    }

    /**
     * 构造请求。keyword 为空表示不带关键词（直接访问列表）。
     * 返回 url 与请求参数。
     */
    fun buildRequest(rule: SavedWebParserRule, keyword: String, page: Int): Pair<String, List<RequestParam>> {
        val kw = keyword.trim()
        val useKeyword = kw.isNotEmpty() && hasSearchField(rule)
        var params = rule.queryParams
        var url = rule.url

        if (useKeyword) {
            val keyParam = params.firstOrNull { it.key.trim().lowercase() in searchKeys }
            if (keyParam != null) {
                params = params.map { if (it === keyParam) it.copy(value = kw, enabled = true) else it }
            } else {
                url = replaceKeywordInUrl(url, kw)
            }
        }

        if (page > 1 && supportsPaging(rule)) {
            val pageParam = params.firstOrNull { it.key.trim().lowercase() in pageKeys }
            if (pageParam != null) {
                params = params.map { if (it === pageParam) it.copy(value = page.toString(), enabled = true) else it }
            } else {
                url = replacePageInUrl(url, page)
            }
        }
        return url to params
    }
}
