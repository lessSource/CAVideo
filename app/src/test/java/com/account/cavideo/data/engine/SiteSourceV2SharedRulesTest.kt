package com.account.cavideo.data.engine

import com.account.cavideo.data.model.ListLayoutType
import com.account.cavideo.data.model.ListSortConfig
import com.account.cavideo.data.model.SharedParseRule
import com.account.cavideo.data.model.SiteEndpoint
import com.account.cavideo.data.model.SiteEndpointType
import com.account.cavideo.data.model.SiteListEndpoint
import com.account.cavideo.data.model.SiteListFilter
import com.account.cavideo.data.model.SiteParse
import com.account.cavideo.data.model.SiteParseType
import com.account.cavideo.data.model.SiteRequest
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.SiteSourceBundle
import com.account.cavideo.data.model.VideoHomeFilterOption
import com.account.cavideo.data.model.AppRuleMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SiteSourceV2SharedRulesTest {

    @Test
    fun importResolvesRuleKeyAndLists() {
        val json = """
        {
          "version": 2,
          "rules": [
            { "key": "stui-list", "name": "列表", "parse": { "type": "html", "rule": { "list": "ul li" } } },
            { "key": "maccms", "name": "MacCMS", "parse": { "type": "maccms" } }
          ],
          "sources": [
            {
              "id": "demo",
              "name": "Demo",
              "baseUrl": "https://example.com",
              "mode": "video",
              "enabled": true,
              "headers": {},
              "endpoints": {
                "search": {
                  "request": { "method": "GET", "path": "/search", "query": { "wd": "${'$'}{keyword}", "page": "${'$'}{page}" } },
                  "ruleKey": "stui-list",
                  "searchable": true,
                  "sort": { "param": "sort", "options": [{ "id": "popular", "name": "热门" }] },
                  "filters": [{ "key": "year", "name": "年份", "options": [{ "id": "2026", "name": "2026" }] }]
                },
                "detail": {
                  "request": { "method": "GET", "path": "/detail/${'$'}{id}" },
                  "ruleKey": "maccms"
                }
              },
              "lists": [
                {
                  "key": "hot",
                  "title": "热门榜",
                  "request": { "method": "GET", "path": "/hot", "query": { "page": "${'$'}{page}" } },
                  "ruleKey": "stui-list",
                  "layout": "detail_list",
                  "searchable": false
                }
              ]
            }
          ]
        }
        """.trimIndent()

        val sources = SiteSourceBundle.parseImportJson(json)
        assertEquals(1, sources.size)
        val src = sources[0]
        val search = src.endpoint(SiteEndpointType.SEARCH)!!
        assertEquals("stui-list", search.ruleKey)
        assertEquals(SiteParseType.HTML, search.parse.type)
        assertEquals(true, search.searchable)
        assertEquals("sort", search.sort?.param)
        assertEquals(1, search.filters.size)
        assertEquals("year", search.filters[0].key)
        assertEquals(1, src.lists.size)
        assertEquals("hot", src.lists[0].key)
        assertEquals(ListLayoutType.VIDEO_LIST_SINGLE, ListLayoutType.fromKey(src.lists[0].layout, AppRuleMode.VIDEO))

        val exported = SiteSourceBundle(version = 2, sources = sources).toJson(embedParse = false).toString()
        assertTrue(exported.contains("\"rules\""))
        assertTrue(exported.contains("\"ruleKey\""))
        assertFalse(exported.contains("\"parse\":{\"type\":\"html\"")) // endpoints should not embed parse when ruleKey present
        val reimported = SiteSourceBundle.parseImportJson(exported)
        assertEquals(SiteParseType.HTML, reimported[0].endpoint(SiteEndpointType.SEARCH)!!.parse.type)
    }

    @Test
    fun missingRuleKeyThrowsClearError() {
        val json = """
        {
          "version": 2,
          "rules": [],
          "sources": [{
            "id": "x", "name": "x", "baseUrl": "https://x.com", "mode": "video", "enabled": true, "headers": {},
            "endpoints": {
              "search": {
                "request": { "method": "GET", "path": "/s" },
                "ruleKey": "missing-key"
              }
            }
          }]
        }
        """.trimIndent()
        try {
            SiteSourceBundle.parseImportJson(json)
            fail("expected error")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("missing-key"))
        }
    }

    @Test
    fun requestBuilderSubstitutesSortAndFilters() {
        val source = SiteSource(
            id = "demo",
            name = "demo",
            baseUrl = "https://example.com",
        )
        val ep = SiteEndpoint(
            request = SiteRequest(
                method = "GET",
                path = "/list",
                query = linkedMapOf(
                    "sort" to "${'$'}{sort}",
                    "year" to "${'$'}{year}",
                    "wd" to "${'$'}{keyword}",
                    "page" to "${'$'}{page}",
                ),
            ),
            ruleKey = "r1",
            parse = SiteParse(type = SiteParseType.HTML),
            sort = ListSortConfig("sort", listOf(VideoHomeFilterOption("popular", "热门"))),
            filters = listOf(SiteListFilter("year", "年份", listOf(VideoHomeFilterOption("2026", "2026")))),
        )
        val built = SiteRequestBuilder.build(
            source = source,
            endpoint = ep,
            params = mapOf("keyword" to "仙逆", "sort" to "popular", "year" to "2026"),
            page = 2,
        )
        assertTrue(built.url.contains("sort=popular"))
        assertTrue(built.url.contains("year=2026"))
        assertTrue(built.url.contains("wd=") || built.url.contains("keyword=") || built.url.contains("%"))
        assertTrue(built.url.contains("page=2"))
    }
}
