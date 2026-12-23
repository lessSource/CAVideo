package com.account.cavideo.data.engine

import com.account.cavideo.data.model.ParseTree
import com.account.cavideo.data.model.RuleRole
import com.account.cavideo.data.model.SavedWebParserRule
import com.account.cavideo.data.model.VideoHomeCategory
import com.account.cavideo.data.model.VideoHomeFilterConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoHomeParserTest {

    private fun rule(name: String, id: String = name) = SavedWebParserRule(
        id = id,
        name = name,
        url = "https://pbkan.com/",
        tree = ParseTree(),
    )

    private val sampleJson = """
        {
            "display": "video-home",
            "filter": "[{\"key\":\"电影\",\"default\":\"/sort/1.html\",\"url\":\"/class/${'$'}{type}-${'$'}{address}----------${'$'}{year}.html\",\"filter\":{\"type\":[{\"id\":5,\"name\":\"动作\"},{\"id\":6,\"name\":\"喜剧\"}],\"address\":[],\"year\":[]}},{\"key\":\"动漫\",\"default\":\"/sort/3.html\",\"url\":\"/class/${'$'}{type}-${'$'}{address}----------${'$'}{year}.html\",\"filter\":[{\"id\":\"\",\"name\":\"动作\"}]}]",
            "hot": [
                {
                    "desc": "孟子义 李昀锐",
                    "name": "尚公主",
                    "pic": "/upload/vod/20261203-1/06aac69d6e59308e431334907616f168.jpg",
                    "type": "全40集",
                    "url": "/html/245510.html"
                }
            ],
            "categories": [
                {
                    "name": "电影",
                    "url": "/sort/1.html",
                    "rule": "general-video-list",
                    "works": [
                        {
                            "desc": "",
                            "name": "小婉",
                            "pic": "https://img.picbf.com/upload/vod/20260904-1/89c2692d326dcd7cdb2176bb397c8b9f.webp",
                            "type": "更新至高清",
                            "url": "/html/241194.html"
                        }
                    ]
                },
                {
                    "name": "动漫",
                    "url": "/sort/2.html",
                    "rule": "missing-rule",
                    "works": [
                        {
                            "desc": "",
                            "name": "你却爱着一个他",
                            "pic": "https://p.bfvp26.com/upload/vod/20261008-1/ae2ee8f5e6212fe90b878b511776ef93.webp",
                            "type": "已完结",
                            "url": "/html/244117.html"
                        }
                    ]
                }
            ]
        }
    """.trimIndent()

    @Test
    fun homeRuleSuffixDetection() {
        assertTrue(rule("general-video-home").isHomeRule)
        assertTrue(rule("pbkan-home").isHomeRule)
        assertTrue(rule("siteHOME").isHomeRule)
        assertEquals(RuleRole.HOME, rule("general-video-home").role)
        assertFalse(rule("general-video-list").isHomeRule)
        assertFalse(rule("general-video-search").isHomeRule)
        assertFalse(rule("home-search").isHomeRule)
    }

    @Test
    fun parseVideoHomeWithMapAndListFiltersAndRelativeUrls() {
        val homeRule = rule("general-video-home", id = "r-home")
        val listRule = rule("general-video-list", id = "r-list")
        val parsed = VideoHomeParser.parseFromJson(
            rawJson = sampleJson,
            baseUrl = "https://pbkan.com/",
            homeRule = homeRule,
            allRules = listOf(homeRule, listRule),
        )
        assertNotNull(parsed)
        parsed!!

        // Default: 2 columns (no full-width first item)
        assertFalse(parsed.hotFirstFull)
        assertFalse(parsed.categories[0].firstFull)
        assertFalse(parsed.categories[1].firstFull)

        // hot + relative URL resolution
        assertEquals(1, parsed.hot.size)
        assertEquals("尚公主", parsed.hot[0].name)
        assertEquals("https://pbkan.com/upload/vod/20261203-1/06aac69d6e59308e431334907616f168.jpg", parsed.hot[0].pic)
        assertEquals("https://pbkan.com/html/245510.html", parsed.hot[0].url)
        assertEquals("r-home", parsed.hot[0].sourceRuleId)

        // categories + rule resolution
        assertEquals(2, parsed.categories.size)
        val movie = parsed.categories[0]
        assertEquals("电影", movie.name)
        assertEquals("https://pbkan.com/sort/1.html", movie.url)
        assertEquals("r-list", movie.works[0].sourceRuleId)
        assertEquals("https://pbkan.com/html/241194.html", movie.works[0].url)
        assertEquals(listRule, VideoHomeParser.resolveCategoryRule(movie, homeRule, listOf(homeRule, listRule)))

        val anime = parsed.categories[1]
        assertEquals("r-home", anime.works[0].sourceRuleId)
        assertEquals(homeRule, VideoHomeParser.resolveCategoryRule(anime, homeRule, listOf(homeRule, listRule)))

        // Map filter skips empty address/year groups
        val movieFilter = parsed.filterFor("电影")
        assertNotNull(movieFilter)
        assertEquals(1, movieFilter!!.groups.size)
        assertEquals("type", movieFilter.groups[0].paramKey)
        assertEquals(listOf("5" to "动作", "6" to "喜剧"), movieFilter.groups[0].options.map { it.id to it.name })

        // List filter derives paramKey from first placeholder
        val animeFilter = parsed.filterFor("动漫")
        assertNotNull(animeFilter)
        assertEquals(1, animeFilter!!.groups.size)
        assertEquals("type", animeFilter.groups[0].paramKey)
        assertEquals(listOf("" to "动作"), animeFilter.groups[0].options.map { it.id to it.name })
    }

    @Test
    fun parseFirstFullFlagsOnRootCategoryAndFirstItem() {
        val json = """
            {
                "display": "video-home",
                "hotFirstFull": true,
                "hot": [
                    { "name": "头图热剧", "url": "/h1.html" },
                    { "name": "热剧2", "url": "/h2.html" }
                ],
                "categories": [
                    {
                        "name": "电影",
                        "firstFull": true,
                        "works": [{ "name": "电影1", "url": "/m1.html" }]
                    },
                    {
                        "name": "动漫",
                        "works": [{ "name": "动漫头图", "url": "/a1.html", "layout": "wide" }]
                    },
                    {
                        "name": "综艺",
                        "works": [{ "name": "综艺1", "url": "/v1.html" }]
                    }
                ]
            }
        """.trimIndent()
        val parsed = VideoHomeParser.parseFromJson(json, "https://pbkan.com/")!!
        assertTrue(parsed.hotFirstFull)
        assertTrue(parsed.categories[0].firstFull)
        assertTrue(parsed.categories[1].firstFull)
        assertFalse(parsed.categories[2].firstFull)
    }

    @Test
    fun buildFilterUrlUsesDefaultOrSubstitutesTemplate() {
        val parsed = VideoHomeParser.parseFromJson(sampleJson, "https://pbkan.com/")!!
        val movie = parsed.categories[0]
        val movieFilter = parsed.filterFor("电影")!!
        val anime = parsed.categories[1]
        val animeFilter = parsed.filterFor("动漫")!!

        assertEquals(
            "https://pbkan.com/sort/1.html",
            VideoHomeParser.buildFilterUrl(parsed.baseUrl, movie, movieFilter, emptyMap()),
        )
        assertEquals(
            "https://pbkan.com/sort/3.html",
            VideoHomeParser.buildFilterUrl(parsed.baseUrl, anime, animeFilter, emptyMap()),
        )
        assertEquals(
            "https://pbkan.com/class/5-----------.html",
            VideoHomeParser.buildFilterUrl(parsed.baseUrl, movie, movieFilter, mapOf("type" to "5")),
        )
        assertEquals(
            "https://pbkan.com/class/6-大陆----------2026.html",
            VideoHomeParser.buildFilterUrl(
                parsed.baseUrl,
                movie,
                movieFilter,
                mapOf("type" to "6", "address" to "大陆", "year" to "2026"),
            ),
        )
        assertNull(VideoHomeParser.parseFromJson("""{"name":"plain"}""", "https://pbkan.com/"))
    }

    @Test
    fun buildFilterUrlSupportsPagingTemplates() {
        val movie = VideoHomeCategory(name = "电影", url = "https://pbkan.com/sort/1.html")
        val base = "https://pbkan.com/"
        val paged = VideoHomeFilterConfig(
            key = "电影",
            defaultUrl = "/sort/1.html",
            urlTemplate = "/class/${'$'}{type}---------${'$'}{page}---.html",
        )
        // 第 1 页未筛选：默认地址
        assertEquals("https://pbkan.com/sort/1.html", VideoHomeParser.buildFilterUrl(base, movie, paged, emptyMap(), 1))
        // 未筛选翻页：模板含页码占位符，筛选项为空
        assertEquals("https://pbkan.com/class/---------2---.html", VideoHomeParser.buildFilterUrl(base, movie, paged, emptyMap(), 2))
        // 已筛选：替换筛选参数与页码
        assertEquals("https://pbkan.com/class/5---------3---.html", VideoHomeParser.buildFilterUrl(base, movie, paged, mapOf("type" to "5"), 3))

        // {page} 写法
        val brace = VideoHomeFilterConfig(key = "电影", defaultUrl = "/sort/1-{page}.html", urlTemplate = "")
        assertEquals("https://pbkan.com/sort/1-1.html", VideoHomeParser.buildFilterUrl(base, movie, brace, emptyMap(), 1))
        assertEquals("https://pbkan.com/sort/1-4.html", VideoHomeParser.buildFilterUrl(base, movie, brace, emptyMap(), 4))

        // 没有占位符：兜底追加 page 参数
        val plain = VideoHomeFilterConfig(key = "电影", defaultUrl = "/sort/1.html", urlTemplate = "/class/${'$'}{type}.html")
        assertEquals("https://pbkan.com/sort/1.html?page=2", VideoHomeParser.buildFilterUrl(base, movie, plain, emptyMap(), 2))
        assertEquals("https://pbkan.com/class/5.html?page=3", VideoHomeParser.buildFilterUrl(base, movie, plain, mapOf("type" to "5"), 3))
        val query = VideoHomeCategory(name = "电影", url = "https://pbkan.com/list?page=1&x=2")
        assertEquals("https://pbkan.com/list?page=6&x=2", VideoHomeParser.buildFilterUrl(base, query, null, emptyMap(), 6))
    }
}
