package com.account.cavideo.data.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryFilterGroupTest {

    private fun filter(key: String) = JSONObject()
        .put("key", key)
        .put("name", key)
        .put("options", org.json.JSONArray().put(JSONObject().put("id", "").put("name", "全部")))

    private val json = JSONObject(
        """
        {
          "id": "s",
          "name": "s",
          "filterGroups": {
            "vod-common": [ { "key": "area", "name": "地区", "options": [] } ],
            "anime-filter": [ { "key": "year", "name": "年份", "options": [] } ]
          },
          "endpoints": {
            "category": {
              "request": { "path": "/list" },
              "parse": {},
              "filters": [ { "key": "lang", "name": "语言", "options": [] } ],
              "categoryFilterMap": { "1": "vod-common", "2": "vod-common", "4": "anime-filter", "动漫": "anime-filter" },
              "defaultFilterGroup": "vod-common"
            },
            "search": { "request": { "path": "/search" }, "parse": {} }
          },
          "lists": [
            {
              "key": "rank",
              "title": "排行",
              "request": { "path": "/rank" },
              "parse": {},
              "filters": [ { "key": "plain", "options": [] } ]
            }
          ]
        }
        """.trimIndent(),
    )

    @Test
    fun sharedAndDistinctGroupsResolveByCategoryId() {
        val source = SiteSource.fromJson(json)
        val category = source.endpoint(SiteEndpointType.CATEGORY)!!
        assertEquals("area", resolveCategoryFilters(source, category, "1", "").single().key)
        assertEquals("area", resolveCategoryFilters(source, category, "2", "").single().key)
        assertEquals("year", resolveCategoryFilters(source, category, "4", "").single().key)
    }

    @Test
    fun categoryNameMatchesWhenIdMissing() {
        val source = SiteSource.fromJson(json)
        val category = source.endpoint(SiteEndpointType.CATEGORY)!!
        assertEquals("year", resolveCategoryFilters(source, category, "", "动漫").single().key)
    }

    @Test
    fun unmatchedCategoryUsesDefaultGroup() {
        val source = SiteSource.fromJson(json)
        val category = source.endpoint(SiteEndpointType.CATEGORY)!!
        assertEquals("area", resolveCategoryFilters(source, category, "99", "其他").single().key)
    }

    @Test
    fun withoutMappingFallsBackToEndpointFilters() {
        val source = SiteSource.fromJson(json)
        val list = source.list("rank")!!.asEndpoint()
        assertEquals("plain", resolveCategoryFilters(source, list, "1", "").single().key)
    }

    @Test
    fun roundTripKeepsGroupsAndMapping() {
        val source = SiteSource.fromJson(json)
        val again = SiteSource.fromJson(source.toJson())
        assertEquals(source.filterGroups.keys, again.filterGroups.keys)
        val category = again.endpoint(SiteEndpointType.CATEGORY)!!
        assertEquals("anime-filter", category.categoryFilterMap["4"])
        assertEquals("vod-common", category.defaultFilterGroup)
        assertEquals("year", resolveCategoryFilters(again, category, "4", "").single().key)
    }
}
