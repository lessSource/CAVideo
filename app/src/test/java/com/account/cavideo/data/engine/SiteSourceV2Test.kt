package com.account.cavideo.data.engine

import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.JsonParseConfig
import com.account.cavideo.data.model.SiteEndpoint
import com.account.cavideo.data.model.SiteEndpointType
import com.account.cavideo.data.model.SiteParse
import com.account.cavideo.data.model.SiteParseType
import com.account.cavideo.data.model.SiteRequest
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.SiteSourceBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteSourceV2Test {

    @Test
    fun bundleAndSingleSourceV2RoundTrip() {
        val mac = SiteSource.macCmsPreset(name = "测试采集", baseUrl = "https://api.example.com/api.php/provide/vod/")
        val bundleJson = SiteSourceBundle(version = 2, sources = listOf(mac)).toJson().toString(2)
        val parsed = SiteSourceBundle.parseImportJson(bundleJson)
        assertEquals(1, parsed.size)
        assertEquals("测试采集", parsed[0].name)
        assertEquals(AppRuleMode.VIDEO, parsed[0].mode)
        assertEquals(SiteParseType.MACCMS, parsed[0].primaryParseType)
        assertTrue(parsed[0].hasEndpoint(SiteEndpointType.HOME))
        assertTrue(parsed[0].hasEndpoint(SiteEndpointType.SEARCH))
        assertTrue(parsed[0].hasEndpoint(SiteEndpointType.DETAIL))

        // Single source import
        val singleJson = mac.toJson().apply { put("version", 2) }.toString()
        val parsedSingle = SiteSourceBundle.parseImportJson(singleJson)
        assertEquals(1, parsedSingle.size)
        assertEquals(mac.id, parsedSingle[0].id)
    }

    @Test
    fun requestBuilderSubstitutesTemplatesAndFallbackPage() {
        val source = SiteSource(
            id = "pbkan",
            name = "pbkan",
            baseUrl = "https://www.pbkan.com",
            headers = mapOf("Referer" to "https://www.pbkan.com/"),
        )
        val searchEp = SiteEndpoint(
            request = SiteRequest(
                method = "GET",
                path = "/search.html",
                query = linkedMapOf("wd" to "\${keyword}", "page" to "\${page}"),
            ),
            parse = SiteParse(type = SiteParseType.HTML),
        )
        val built = SiteRequestBuilder.build(
            source = source,
            endpoint = searchEp,
            params = mapOf("keyword" to "仙逆"),
            page = 2,
        )
        assertTrue(built.url.startsWith("https://www.pbkan.com/search.html?"))
        assertTrue(built.url.contains("page=2"))
        assertEquals("https://www.pbkan.com/", built.headers["Referer"])

        // Fallback pagination when no ${page} placeholder exists
        val noPageEp = SiteEndpoint(
            request = SiteRequest(method = "GET", path = "/list/1.html"),
            parse = SiteParse(type = SiteParseType.HTML),
        )
        val builtPage3 = SiteRequestBuilder.build(source = source, endpoint = noPageEp, page = 3)
        assertEquals("https://www.pbkan.com/list/1.html?page=3", builtPage3.url)
    }

    @Test
    fun jsonApiParserParsesMacCmsHomeListAndMultiSourceDetail() {
        val source = SiteSource.macCmsPreset("DemoMac", "https://vod.example.com/api.php/provide/vod/")
        val homeJson = """
        {
          "class": [
            { "type_id": 1, "type_name": "电影" },
            { "type_id": 2, "type_name": "连续剧" }
          ],
          "list": [
            {
              "vod_id": 1001,
              "vod_name": "流浪地球",
              "vod_pic": "/img/earth.jpg",
              "vod_remarks": "HD",
              "type_name": "电影",
              "vod_time": "2026-01-01"
            }
          ]
        }
        """.trimIndent()

        val home = JsonApiParser.parseMacCmsHome(homeJson, source, source.baseUrl)
        assertEquals(2, home.categories.size)
        assertEquals("1", home.categories[0].id)
        assertEquals("电影", home.categories[0].name)
        assertEquals(1, home.hot.size)
        assertEquals("流浪地球", home.hot[0].name)
        assertEquals("https://vod.example.com/img/earth.jpg", home.hot[0].pic)
        assertEquals("https://vod.example.com/api.php/provide/vod/?ac=detail&ids=1001", home.hot[0].url)

        val detailJson = """
        {
          "list": [
            {
              "vod_id": 1001,
              "vod_name": "流浪地球",
              "vod_pic": "https://cdn.example.com/earth.jpg",
              "vod_content": "<p>太阳即将毁灭</p>",
              "vod_play_from": "qq${"$$$"}m3u8",
              "vod_play_url": "第1集${"$"}https://a.example.com/1.m3u8#第2集${"$"}https://a.example.com/2.m3u8${"$$$"}HD${"$"}https://b.example.com/hd.m3u8"
            }
          ]
        }
        """.trimIndent()

        val detail = JsonApiParser.parseMacCmsDetail(detailJson, source, source.baseUrl)
        assertEquals("流浪地球", detail.item.name)
        assertEquals("太阳即将毁灭", detail.item.desc)
        assertEquals(2, detail.sources.size)
        assertEquals("qq", detail.sources[0].name)
        assertEquals(2, detail.sources[0].episodes.size)
        assertEquals("https://a.example.com/1.m3u8", detail.sources[0].episodes[0].url)
        assertEquals("m3u8", detail.sources[1].name)
        assertEquals(1, detail.sources[1].episodes.size)
        assertEquals("https://a.example.com/1.m3u8", detail.playUrl)
    }

    @Test
    fun jsonApiParserSupportsCustomNestedDotPaths() {
        val cfg = JsonParseConfig(
            list = "data.items",
            categories = "data.tabs",
            categoryName = "title",
            categoryId = "cid",
            fields = mapOf(
                "id" to "meta.id",
                "name" to "meta.title",
                "pic" to "cover.url",
                "url" to "meta.id",
                "remark" to "badge",
            ),
            detailUrlTemplate = "/vod/detail/\${id}.json",
        )
        val source = SiteSource.jsonPreset("CustomAPI", "https://api.custom.dev", cfg)
        val raw = """
        {
          "data": {
            "tabs": [{ "cid": "c9", "title": "动漫" }],
            "items": [
              { "meta": { "id": "42", "title": "凡人修仙传" }, "cover": { "url": "/c/42.png" }, "badge": "更新至100集" }
            ]
          }
        }
        """.trimIndent()

        val home = JsonApiParser.parseCustomHome(raw, cfg, source, source.baseUrl)
        assertEquals(1, home.categories.size)
        assertEquals("c9", home.categories[0].id)
        assertEquals(1, home.hot.size)
        assertEquals("凡人修仙传", home.hot[0].name)
        assertEquals("https://api.custom.dev/c/42.png", home.hot[0].pic)
        assertEquals("https://api.custom.dev/vod/detail/42.json", home.hot[0].url)
    }
}
