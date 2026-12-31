package com.account.cavideo.data.engine

import com.account.cavideo.data.model.SiteSourceBundle
import com.account.cavideo.data.model.VideoHomeCategory
import com.account.cavideo.data.model.VideoHomeFilterConfig
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SiteProtocolV3Test {
    private fun bundle(sourceExtra: String) = JSONObject(
        """{"version":3,"rules":[{"key":"r","parse":{"type":"maccms"}}],"sources":[{"id":"duoduo","baseUrl":"https://example.invalid","endpoints":{"home":{"ruleKey":"r"}},SOURCE}]}"""
            .replace("SOURCE", sourceExtra)
    )

    private val pooled = """
        "filterPool": {
          "sort": [{"id":"hits","name":"人气"},{"id":"time","name":"最新"}],
          "year": ["2026","2025",{"id":"","name":"全部"}]
        },
        "filters": [
          {"key":"电影","default":"/f?sort=hits","url":"/f?sort=SORT&year=YEAR","filter":{"type":["动作","喜剧"],"year":"@year","sort":"@sort"}},
          {"key":"剧集","default":"/f?sort=hits","url":"/f?sort=SORT&year=YEAR","filter":{"type":["爱情"],"year":"@year","sort":"@sort"}}
        ]
    """.replace("SORT", "$" + "{sort}").replace("YEAR", "$" + "{year}")

    @Test fun filterPoolReferencesAndStringOptionsDecode() {
        val source = SiteSourceBundle.parseImportJson(bundle(pooled).toString()).single()
        assertEquals(listOf("电影", "剧集"), source.filters.map { it.key })
        val movie = source.filters[0]
        assertEquals(setOf("type", "year", "sort"), movie.groups.map { it.paramKey }.toSet())
        assertEquals(listOf("动作", "喜剧"), movie.groups.first { it.paramKey == "type" }.options.map { it.id })
        assertEquals(listOf("动作", "喜剧"), movie.groups.first { it.paramKey == "type" }.options.map { it.name })
        val year = movie.groups.first { it.paramKey == "year" }.options
        assertEquals(listOf("2026", "2025", ""), year.map { it.id })
        assertEquals(listOf("2026", "2025", "全部"), year.map { it.name })
        assertEquals(listOf("hits", "time"), movie.groups.first { it.paramKey == "sort" }.options.map { it.id })
        assertEquals(listOf("人气", "最新"), movie.groups.first { it.paramKey == "sort" }.options.map { it.name })
        assertEquals(year, source.filters[1].groups.first { it.paramKey == "year" }.options)
    }

    @Test fun filterPoolRoundTripEncodeKeepsPoolAndShorthand() {
        val sources = SiteSourceBundle.parseImportJson(bundle(pooled).toString())
        val saved = SiteSourceBundle(version = 3, sources = sources).toJson()
        val site = saved.getJSONArray("sources").getJSONObject(0)
        val pool = site.getJSONObject("filterPool")
        assertTrue(pool.has("sort"))
        assertTrue(pool.has("year"))
        assertEquals("2026", pool.getJSONArray("year").get(0))
        val all = pool.getJSONArray("year").getJSONObject(2)
        assertEquals("", all.getString("id"))
        assertEquals("全部", all.getString("name"))
        assertEquals("hits", pool.getJSONArray("sort").getJSONObject(0).getString("id"))
        val movie = site.getJSONArray("filters").getJSONObject(0).getJSONObject("filter")
        assertEquals("@year", movie.getString("year"))
        assertEquals("@sort", movie.getString("sort"))
        assertEquals("动作", movie.getJSONArray("type").get(0))
        // 再次导入结果一致
        assertEquals(sources, SiteSourceBundle.parseImportJson(saved.toString()))
    }

    @Test fun identicalInlineDimensionsArePooledOnEncode() {
        val inline = """
          "filters": [
            {"key":"电影","filter":{"sort":[{"id":"hits","name":"人气"}],"year":[{"id":"2026","name":"2026"}]}},
            {"key":"剧集","filter":{"sort":[{"id":"hits","name":"人气"}],"year":[{"id":"2025","name":"2025"}]}}
          ]
        """
        val sources = SiteSourceBundle.parseImportJson(bundle(inline).toString())
        val site = SiteSourceBundle(version = 3, sources = sources).toJson().getJSONArray("sources").getJSONObject(0)
        assertEquals("@sort", site.getJSONArray("filters").getJSONObject(1).getJSONObject("filter").getString("sort"))
        assertEquals("2026", site.getJSONArray("filters").getJSONObject(0).getJSONObject("filter").getJSONArray("year").get(0))
        assertEquals(1, site.getJSONObject("filterPool").length())
    }

    @Test fun missingPoolReferenceReportsPath() {
        val bad = """"filterPool": {"sort": ["hits"]}, "filters": [{"key":"电影","filter":{"year":"@missing"}}]"""
        val error = runCatching { SiteSourceBundle.parseImportJson(bundle(bad).toString()) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty(), error?.message.orEmpty().contains("sources[0].filters[0].filter.year：找不到筛选池定义：missing"))
    }

    @Test fun emptyIdAllOptionSurvivesAndBuildsUrl() {
        val cfg = """"filters": [{"key":"电影","default":"/list","url":"/list?type=TYPE&sort=SORT","filter":{"type":[{"id":"","name":"全部"},"动作"],"sort":[{"id":"hits","name":"人气"},{"id":"time","name":"最新"}]}}]"""
            .replace("TYPE", "$" + "{type}").replace("SORT", "$" + "{sort}")
        val source = SiteSourceBundle.parseImportJson(bundle(cfg).toString()).single()
        val filter = source.filters.single()
        val type = filter.groups.first { it.paramKey == "type" }
        val sort = filter.groups.first { it.paramKey == "sort" }
        assertEquals(listOf("", "动作"), type.options.map { it.id })
        assertEquals("全部", type.options[0].name)
        // 未选择时默认高亮第一个选项：type 是「全部」，sort 是「人气」
        assertEquals("", VideoHomeParser.effectiveSelection(type, emptyMap()))
        assertEquals("hits", VideoHomeParser.effectiveSelection(sort, emptyMap()))
        val cat = VideoHomeCategory(name = "电影", url = "/list")
        // 选了「全部」(id 为空) 后改排序：type 仍为空，sort 用所选值
        assertEquals(
            "https://example.invalid/list?sort=time",
            VideoHomeParser.buildFilterUrl("https://example.invalid", cat, filter, mapOf("type" to "", "sort" to "time")),
        )
        // 只选了类型：未选的 sort 使用第一个选项 hits
        assertEquals(
            "https://example.invalid/list?type=动作&sort=hits",
            VideoHomeParser.buildFilterUrl("https://example.invalid", cat, filter, mapOf("type" to "动作")),
        )
        // 保存后再导入，「全部」仍在
        val again = SiteSourceBundle.parseImportJson(SiteSourceBundle(version = 3, sources = listOf(source)).toJson().toString()).single()
        assertEquals(listOf("", "动作"), again.filters.single().groups.first { it.paramKey == "type" }.options.map { it.id })
    }

    @Test fun homeRuleStringOptionsParse() {
        val parsed = VideoHomeParser.parseFilters(JSONArray("""[{"key":"电影","url":"/c","filter":{"year":["2026",{"id":"","name":"全部"}]}}]"""))
        val options = parsed.single().groups.single().options
        assertEquals(listOf("2026", ""), options.map { it.id })
        assertEquals(listOf("2026", "全部"), options.map { it.name })
        assertNotNull(parsed.single() as VideoHomeFilterConfig?)
    }

    private val areaPool = """"filterPool": {"area": [{"id":"","name":"全部"}, "中国大陆", "日本", "美国", "印度", "德国"]}"""

    private fun areaIds(filter: String): List<String> {
        val source = SiteSourceBundle.parseImportJson(bundle(areaPool + """, "filters": [{"key":"电影","filter":{"area":""" + filter + "}}]").toString()).single()
        return source.filters.single().groups.single().options.map { it.id }
    }

    private fun failure(extra: String): String =
        runCatching { SiteSourceBundle.parseImportJson(bundle(extra).toString()) }.exceptionOrNull()?.message.orEmpty()

    @Test fun subsetRefExcludeKeepsPoolOrder() {
        assertEquals(listOf("", "中国大陆", "日本", "美国"), areaIds("""{"ref":"area","exclude":["印度","德国"]}"""))
    }

    @Test fun subsetRefPickKeepsPoolOrder() {
        assertEquals(listOf("", "日本", "美国"), areaIds("""{"ref":"@area","pick":["美国","","日本"]}"""))
    }

    @Test fun subsetRefPickThenExcludeThenAdd() {
        assertEquals(listOf("中国大陆", "日本", "港台", ""), areaIds("""{"ref":"area","pick":["日本","中国大陆","印度"],"exclude":["印度"],"add":["港台",{"id":"","name":"其他"}]}"""))
        val source = SiteSourceBundle.parseImportJson(bundle(areaPool + """, "filters": [{"key":"电影","filter":{"area":{"ref":"area","pick":["日本"],"add":[{"id":"","name":"其他"}]}}}]""").toString()).single()
        assertEquals(listOf("日本", "其他"), source.filters.single().groups.single().options.map { it.name })
    }

    @Test fun subsetRefOrderPlacesAddedOptionsBeforePoolOptions() {
        assertEquals(listOf("", "日本", "中国大陆"), areaIds("""{"ref":"area","pick":["日本","中国大陆"],"add":[{"id":"","name":"推荐"}],"order":[{"add":0},"日本","中国大陆"]}"""))
        assertEquals(listOf("美国", "", "日本"), areaIds("""{"ref":"area","pick":["日本","美国"],"add":[{"id":"","name":"推荐"}],"order":["美国",{"add":0}]}"""))
        // 没有 order 时保持原规则：池内顺序 + 追加项在最后
        assertEquals(listOf("中国大陆", "日本", ""), areaIds("""{"ref":"area","pick":["日本","中国大陆"],"add":[{"id":"","name":"推荐"}]}"""))
    }

    @Test fun subsetRefErrorsArePathScoped() {
        val missing = failure(areaPool + """, "filters": [{"key":"电影","filter":{"area":{"ref":"missing","pick":["日本"]}}}]""")
        assertTrue(missing, missing.contains("sources[0].filters[0].filter.area.ref：找不到筛选池定义：missing"))
        val noRef = failure(areaPool + """, "filters": [{"key":"电影","filter":{"area":{"pick":["日本"]}}}]""")
        assertTrue(noRef, noRef.contains("sources[0].filters[0].filter.area.ref"))
        val badPick = failure(areaPool + """, "filters": [{"key":"电影","filter":{"area":{"ref":"area","pick":"日本"}}}]""")
        assertTrue(badPick, badPick.contains("sources[0].filters[0].filter.area.pick：应为字符串数组"))
        val badItem = failure(areaPool + """, "filters": [{"key":"电影","filter":{"area":{"ref":"area","exclude":[true]}}}]""")
        assertTrue(badItem, badItem.contains("sources[0].filters[0].filter.area.exclude[0]：应为字符串"))
        val unknown = failure(areaPool + """, "filters": [{"key":"电影","filter":{"area":{"ref":"area","only":["日本"]}}}]""")
        assertTrue(unknown, unknown.contains("sources[0].filters[0].filter.area.only：未知配置项"))
    }
}
