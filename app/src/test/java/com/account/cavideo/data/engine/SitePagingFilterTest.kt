package com.account.cavideo.data.engine

import com.account.cavideo.data.model.SiteEndpoint
import com.account.cavideo.data.model.SiteParse
import com.account.cavideo.data.model.SiteParseType
import com.account.cavideo.data.model.SiteRequest
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.VideoHomeCategory
import com.account.cavideo.data.model.VideoHomeFilterConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class SitePagingFilterTest {

    private val source = SiteSource(id = "s", name = "s", baseUrl = "https://a.com")

    private fun endpoint(path: String, query: Map<String, String> = emptyMap(), type: SiteParseType = SiteParseType.HTML) =
        SiteEndpoint(request = SiteRequest(path = path, query = query), parse = SiteParse(type = type))

    private fun build(ep: SiteEndpoint, params: Map<String, String> = emptyMap(), overrideUrl: String? = null, page: Int = 1) =
        SiteRequestBuilder.build(source, ep, params = params, overrideUrl = overrideUrl, page = page).url

    @Test
    fun queryPagingPlaceholders() {
        assertEquals("https://a.com/list?page=1", build(endpoint("/list", mapOf("page" to "\${page}"))))
        assertEquals("https://a.com/list?page=3", build(endpoint("/list", mapOf("page" to "\${page}")), page = 3))
        assertEquals("https://a.com/list?pg=2", build(endpoint("/list", mapOf("pg" to "\${pg}")), page = 2))
        assertEquals("https://a.com/list?type=5&page=2", build(endpoint("/list?type=\${type}&page=\${page}"), mapOf("type" to "5"), page = 2))
    }

    @Test
    fun queryPagingFallbackWhenNoPlaceholder() {
        assertEquals("https://a.com/list", build(endpoint("/list")))
        assertEquals("https://a.com/list?page=2", build(endpoint("/list"), page = 2))
        assertEquals("https://a.com/list?a=1&page=2", build(endpoint("/list?a=1"), page = 2))
        assertEquals("https://a.com/list?page=4", build(endpoint("/list?page=1"), page = 4))
        assertEquals("https://a.com/api?pg=2", build(endpoint("/api", type = SiteParseType.MACCMS), page = 2))
    }

    @Test
    fun pathPagingPlaceholders() {
        assertEquals("https://a.com/sort/1/page/1", build(endpoint("/sort/1/page/\${page}")))
        assertEquals("https://a.com/sort/1/page/2", build(endpoint("/sort/1/page/\${page}"), page = 2))
        assertEquals("https://a.com/vod/list/5/page/3.html", build(endpoint("/vod/list/\${type}/page/\${page}.html"), mapOf("type" to "5"), page = 3))
    }

    @Test
    fun customFilterKeysInjectIntoPathQueryAndEndpointQuery() {
        val params = mapOf("area" to "大陆", "lang" to "国语", "sort" to "hits")
        assertEquals(
            "https://a.com/show/大陆--国语---hits.html",
            build(endpoint("/show/\${area}--\${lang}---\${sort}.html"), params),
        )
        assertEquals(
            "https://a.com/list?area=%E5%A4%A7%E9%99%86&sort=hits",
            build(endpoint("/list", mapOf("area" to "\${area}", "sort" to "\${sort}")), params),
        )
        // 覆盖 URL 中的自定义筛选占位符也会被替换
        assertEquals(
            "https://a.com/list?lang=国语",
            build(endpoint("/list"), params, overrideUrl = "/list?lang=\${lang}"),
        )
    }

    @Test
    fun emptyOptionalQueryFiltersAreDroppedButPathDashesKept() {
        assertEquals(
            "https://a.com/list?type=5&page=2",
            build(endpoint("/list?type=\${type}&year=\${year}&page=\${page}"), mapOf("type" to "5"), page = 2),
        )
        assertEquals(
            "https://a.com/list?type=5",
            build(endpoint("/list", mapOf("type" to "\${type}", "year" to "\${year}")), mapOf("type" to "5")),
        )
        assertEquals(
            "https://a.com/class/5--------2---.html",
            build(endpoint("/class/\${type}-\${address}-------\${page}---\${year}.html"), mapOf("type" to "5"), page = 2),
        )
    }

    @Test
    fun overrideUrlKeepsEndpointQueryUnlessAlreadyPresent() {
        val ep = endpoint("/list", mapOf("area" to "\${area}"))
        assertEquals("https://a.com/sort/1.html?area=b", build(ep, mapOf("area" to "b"), overrideUrl = "/sort/1.html"))
        assertEquals("https://a.com/sort/1.html?area=c", build(ep, mapOf("area" to "b"), overrideUrl = "/sort/1.html?area=c"))
    }

    @Test
    fun filterUrlPathPagingAndCustomKeys() {
        val cat = VideoHomeCategory(name = "电影", url = "/sort/1/page/1")
        val base = "https://a.com"
        val cfg = VideoHomeFilterConfig(
            key = "电影",
            defaultUrl = "/sort/1/page/\${page}",
            urlTemplate = "/show/\${area}-------\${page}---\${lang}.html",
        )
        // default 自带路径页码：第 1 页与翻页都沿用 default
        assertEquals("https://a.com/sort/1/page/1", VideoHomeParser.buildFilterUrl(base, cat, cfg, emptyMap(), 1))
        assertEquals("https://a.com/sort/1/page/2", VideoHomeParser.buildFilterUrl(base, cat, cfg, emptyMap(), 2))
        // 选了筛选：走模板，自定义 key 注入
        assertEquals(
            "https://a.com/show/大陆-------3---国语.html",
            VideoHomeParser.buildFilterUrl(base, cat, cfg, mapOf("area" to "大陆", "lang" to "国语"), 3),
        )

        // default 不带页码，url 模板为路径分页
        val cfg2 = VideoHomeFilterConfig(key = "电影", defaultUrl = "/sort/1.html", urlTemplate = "/sort/1/page/\${page}")
        assertEquals("https://a.com/sort/1.html", VideoHomeParser.buildFilterUrl(base, cat, cfg2, emptyMap(), 1))
        assertEquals("https://a.com/sort/1/page/2", VideoHomeParser.buildFilterUrl(base, cat, cfg2, emptyMap(), 2))

        // 查询参数分页，未选的 year 被去掉
        val cfg3 = VideoHomeFilterConfig(key = "电影", defaultUrl = "/list", urlTemplate = "/list?type=\${type}&year=\${year}&page=\${page}")
        assertEquals("https://a.com/list?type=5&page=2", VideoHomeParser.buildFilterUrl(base, cat, cfg3, mapOf("type" to "5"), 2))

        // 未提供的占位符按空值处理：路径里的 MacCMS 横杠保留
        val cfg4 = VideoHomeFilterConfig(key = "电影", defaultUrl = "", urlTemplate = "/vod/\${type}/page/\${page}")
        assertEquals("https://a.com/vod/page/2", VideoHomeParser.buildFilterUrl(base, cat, cfg4, emptyMap(), 2))
    }

    @Test
    fun pathKeySegmentAutoRemovedWhenEmpty() {
        val tpl = "/vod/show/id/\${type}/year/\${year}/page/\${page}.html"
        assertEquals("https://a.com/vod/show/id/1/year/2026/page/2.html", build(endpoint(tpl), mapOf("type" to "1", "year" to "2026"), page = 2))
        assertEquals("https://a.com/vod/show/id/1/page/2.html", build(endpoint(tpl), mapOf("type" to "1"), page = 2))
        // 段名与占位符不同名时不自动删段
        assertEquals("https://a.com/vod/show/id/.html", build(endpoint("/vod/show/id/\${type}.html")))
    }

    @Test
    fun optionalBlocksDropWholeBlockWhenPlaceholdersEmpty() {
        assertEquals("https://a.com/vod/show/id/1/year/2026.html", build(endpoint("/vod/show/id/1[/year/\${year}].html"), mapOf("year" to "2026")))
        assertEquals("https://a.com/vod/show/id/1.html", build(endpoint("/vod/show/id/1[/year/\${year}].html")))
        assertEquals("https://a.com/vod/1---2026.html", build(endpoint("/vod/1[---\${year}].html"), mapOf("year" to "2026")))
        assertEquals("https://a.com/vod/1.html", build(endpoint("/vod/1[---\${year}].html")))
        assertEquals("https://a.com/sort/1/page/3.html", build(endpoint("/sort/1[/page/\${page}].html"), page = 3))
        assertEquals("https://a.com/list", build(endpoint("/list[?year=\${year}]")))
        assertEquals("https://a.com/list?year=2026", build(endpoint("/list[?year=\${year}]"), mapOf("year" to "2026")))
    }

    @Test
    fun dashPlaceholderKeepsDashesUnlessOptionalBlock() {
        assertEquals("https://a.com/vodshow/1--------2---.html", build(endpoint("/vodshow/\${type}-\${area}-------\${page}---\${year}.html"), mapOf("type" to "1"), page = 2))
        assertEquals("https://a.com/vodshow/1--------2.html", build(endpoint("/vodshow/\${type}-\${area}-------\${page}[---\${year}].html"), mapOf("type" to "1"), page = 2))
    }

    @Test
    fun queryParamRemovedWhenEmpty() {
        assertEquals("https://a.com/list?type=1&year=2026", build(endpoint("/list?type=\${type}&year=\${year}"), mapOf("type" to "1", "year" to "2026")))
        assertEquals("https://a.com/list?type=1", build(endpoint("/list?type=\${type}&year=\${year}"), mapOf("type" to "1")))
        assertEquals("https://a.com/list?year=2026", build(endpoint("/list?year=\${year}&type=\${type}"), mapOf("year" to "2026")))
        assertEquals("https://a.com/list", build(endpoint("/list?year=\${year}")))
    }

    @Test
    fun emptySlashSeparatedFiltersCollapse() {
        assertEquals("https://a.com/vod/show/id/1/2026", build(endpoint("/vod/show/id/1/\${type}/\${address}/\${year}"), mapOf("year" to "2026")))
    }

    @Test
    fun searchKeywordAndPagingStyles() {
        val kw = mapOf("keyword" to "abc")
        assertEquals("https://a.com/s?wd=abc&page=2", build(endpoint("/s", mapOf("wd" to "\${wd}", "page" to "\${page}")), kw, page = 2))
        assertEquals("https://a.com/s?wd=abc&page=1", build(endpoint("/s?wd=\${keyword}&page=\${page}"), kw))
        assertEquals("https://a.com/vodsearch/abc----------2---.html", build(endpoint("/vodsearch/\${keyword}----------\${page}---.html"), kw, page = 2))
        assertEquals("https://a.com/search/wd/abc/page/1.html", build(endpoint("/search/wd/\${keyword}[/page/\${page}].html"), kw))
        assertEquals("https://a.com/search/wd/abc/page/3.html", build(endpoint("/search/wd/\${keyword}[/page/\${page}].html"), kw, page = 3))
        assertEquals("https://a.com/search/wd/a%20b.html", build(endpoint("/search/wd/\${keyword}.html"), mapOf("keyword" to "a b")))
    }

    @Test
    fun filterUrlOptionalSegmentsAndEmptyPathKeys() {
        val cat = VideoHomeCategory(name = "电影", url = "/vod/show/id/1")
        val base = "https://a.com"
        val cfg = VideoHomeFilterConfig(key = "电影", defaultUrl = "/vod/show/id/1", urlTemplate = "/vod/show/id/1/\${type}[/year/\${year}][/page/\${page}].html")
        assertEquals("https://a.com/vod/show/id/1/class/喜剧/year/2026/page/2.html", VideoHomeParser.buildFilterUrl(base, cat, cfg, mapOf("type" to "class/喜剧", "year" to "2026"), 2))
        assertEquals("https://a.com/vod/show/id/1/class/喜剧/page/1.html", VideoHomeParser.buildFilterUrl(base, cat, cfg, mapOf("type" to "class/喜剧"), 1))

        val cfg2 = VideoHomeFilterConfig(key = "电影", defaultUrl = "/vod/show/id/1", urlTemplate = "/vod/show/id/1/year/\${year}/page/\${page}.html")
        assertEquals("https://a.com/vod/show/id/1/page/2.html", VideoHomeParser.buildFilterUrl(base, cat, cfg2, mapOf("type" to "x"), 2))
        assertEquals("https://a.com/vod/show/id/1/year/2026/page/2.html", VideoHomeParser.buildFilterUrl(base, cat, cfg2, mapOf("year" to "2026"), 2))

        // default 里的筛选占位符由 SiteRequestBuilder 替换；空值留下的连续斜杠在那里合并
        val built = VideoHomeParser.buildFilterUrl(base, cat, VideoHomeFilterConfig(key = "电影", defaultUrl = "/vod/show/id/1/\${type}/\${address}/\${year}"), mapOf("year" to "2026"), 1)
        assertEquals("https://a.com/vod/show/id/1/2026", build(endpoint("/x"), mapOf("year" to "2026"), overrideUrl = built))
    }
}
