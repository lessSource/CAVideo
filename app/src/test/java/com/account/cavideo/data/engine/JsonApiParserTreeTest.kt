package com.account.cavideo.data.engine

import com.account.cavideo.data.model.JsonParseConfig
import com.account.cavideo.data.model.JsonParseNode
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.VideoHomeFilterConfig
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonApiParserTreeTest {

    private val source = SiteSource(
        id = "duoduo",
        name = "多多",
        baseUrl = "https://duoduo.example.com",
        filters = listOf(VideoHomeFilterConfig(key = "电影", defaultUrl = "/movies")),
    )

    private val rankingJson = """
        {
          "code": "200",
          "msg": "success",
          "data": {
            "rankings": [
              {
                "type_en": "Movie",
                "type_id": "1",
                "type_name": "电影",
                "videos": [
                  {
                    "vod_id": "170367",
                    "vod_name": "复仇者联盟5",
                    "vod_pic": "https://img.example.com/a.jpg",
                    "vod_remarks": "HD",
                    "vod_content": "<p>科幻</p>"
                  },
                  {
                    "vod_id": "170368",
                    "vod_name": "沙丘3",
                    "vod_pic": "/img/b.jpg",
                    "vod_remarks": "预告"
                  }
                ]
              },
              {
                "type_en": "TV",
                "type_id": "2",
                "type_name": "电视剧",
                "videos": [
                  {
                    "vod_id": "200001",
                    "vod_name": "三体2",
                    "vod_pic": "https://img.example.com/c.jpg",
                    "vod_remarks": "更新至10集"
                  }
                ]
              }
            ]
          }
        }
    """.trimIndent()

    @Test
    fun readPathFlattensWildcardArrays() {
        val root = JSONObject(rankingJson)
        val flattened = JsonApiParser.readPath(root, "data.rankings[].videos") as? JSONArray
        assertNotNull(flattened)
        assertEquals(3, flattened!!.length())
        assertEquals("复仇者联盟5", flattened.getJSONObject(0).getString("vod_name"))
        assertEquals("三体2", flattened.getJSONObject(2).getString("vod_name"))

        val names = JsonApiParser.readPath(root, "data.rankings[].type_name") as? JSONArray
        assertEquals(2, names!!.length())
        assertEquals("电影", names.getString(0))
        assertEquals("电视剧", names.getString(1))
    }

    @Test
    fun parseCustomListSupportsGroupedRankingTree() {
        val config = JsonParseConfig(
            detailUrlTemplate = "/detail/\${id}",
            tree = JsonParseNode(
                path = "data.rankings",
                multiple = true,
                fields = linkedMapOf("id" to "type_id", "name" to "type_name", "type" to "type_name"),
                children = listOf(
                    JsonParseNode(
                        attachKey = "works",
                        path = "videos",
                        multiple = true,
                        fields = linkedMapOf(
                            "id" to "vod_id",
                            "name" to "vod_name",
                            "pic" to "vod_pic",
                            "url" to "vod_id",
                            "remark" to "vod_remarks",
                            "desc" to "vod_content",
                        ),
                    ),
                ),
            ),
        )

        val items = JsonApiParser.parseCustomList(rankingJson, config, source, source.baseUrl)
        assertEquals(3, items.size)
        assertEquals("170367", items[0].id)
        assertEquals("复仇者联盟5", items[0].name)
        assertEquals("电影", items[0].type)
        assertEquals("https://duoduo.example.com/detail/170367", items[0].url)
        assertEquals("科幻", items[0].desc)
        assertEquals("https://duoduo.example.com/img/b.jpg", items[1].pic)
        assertEquals("电视剧", items[2].type)
    }

    @Test
    fun parseCustomListSupportsFlattenedWildcardTree() {
        val config = JsonParseConfig(
            detailUrlTemplate = "/vod/\${id}",
            tree = JsonParseNode(
                path = "data.rankings[].videos",
                multiple = true,
                fields = linkedMapOf(
                    "id" to "vod_id",
                    "name" to "vod_name",
                    "pic" to "vod_pic",
                    "url" to "vod_id",
                ),
            ),
        )

        val items = JsonApiParser.parseCustomList(rankingJson, config, source, source.baseUrl)
        assertEquals(3, items.size)
        assertEquals(listOf("复仇者联盟5", "沙丘3", "三体2"), items.map { it.name })
        assertEquals("https://duoduo.example.com/vod/200001", items[2].url)
    }

    @Test
    fun parseCustomHomeSupportsTreeAndKeepsSourceFilters() {
        val homeJson = """
            {
              "data": {
                "recommend": [{"vod_id": "1", "vod_name": "热门片", "vod_pic": "/1.jpg"}],
                "categories": [
                  {
                    "type_id": "10",
                    "type_name": "动漫",
                    "videos": [{"vod_id": "2", "vod_name": "海贼王", "vod_pic": "/2.jpg"}]
                  }
                ]
              }
            }
        """.trimIndent()
        val config = JsonParseConfig(
            detailUrlTemplate = "/v/\${id}",
            tree = JsonParseNode(
                path = "$",
                multiple = false,
                children = listOf(
                    JsonParseNode(
                        attachKey = "hot",
                        path = "data.recommend",
                        multiple = true,
                        fields = linkedMapOf("id" to "vod_id", "name" to "vod_name", "pic" to "vod_pic", "url" to "vod_id"),
                    ),
                    JsonParseNode(
                        attachKey = "categories",
                        path = "data.categories",
                        multiple = true,
                        fields = linkedMapOf("id" to "type_id", "name" to "type_name"),
                        children = listOf(
                            JsonParseNode(
                                attachKey = "works",
                                path = "videos",
                                multiple = true,
                                fields = linkedMapOf("id" to "vod_id", "name" to "vod_name", "pic" to "vod_pic", "url" to "vod_id"),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val home = JsonApiParser.parseCustomHome(homeJson, config, source, source.baseUrl)
        assertEquals(1, home.hot.size)
        assertEquals("热门片", home.hot[0].name)
        assertEquals(1, home.categories.size)
        assertEquals("动漫", home.categories[0].name)
        assertEquals(1, home.categories[0].works.size)
        assertEquals("海贼王", home.categories[0].works[0].name)
        assertEquals(1, home.filters.size)
    }

    @Test
    fun parseCustomDetailSupportsNestedSourcesAndEpisodesTree() {
        val detailJson = """
            {
              "data": {
                "vod_id": "99",
                "vod_name": "测试剧集",
                "vod_pic": "/poster.jpg",
                "vod_content": "<b>简介</b>",
                "sources": [
                  {
                    "name": "蓝光线路",
                    "episodes": [
                      {"name": "第1集", "url": "/play/99-1.m3u8"},
                      {"name": "第2集", "url": "https://cdn.example.com/99-2.m3u8"}
                    ]
                  }
                ]
              }
            }
        """.trimIndent()
        val config = JsonParseConfig(
            tree = JsonParseNode(
                path = "data",
                multiple = false,
                fields = linkedMapOf(
                    "id" to "vod_id",
                    "name" to "vod_name",
                    "pic" to "vod_pic",
                    "desc" to "vod_content",
                ),
                children = listOf(
                    JsonParseNode(
                        attachKey = "sources",
                        path = "sources",
                        multiple = true,
                        fields = linkedMapOf("name" to "name"),
                        children = listOf(
                            JsonParseNode(
                                attachKey = "episodes",
                                path = "episodes",
                                multiple = true,
                                fields = linkedMapOf("name" to "name", "url" to "url"),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val detail = JsonApiParser.parseCustomDetail(detailJson, config, source, source.baseUrl)
        assertEquals("99", detail.item.id)
        assertEquals("测试剧集", detail.item.name)
        assertEquals("简介", detail.item.desc)
        assertEquals(1, detail.sources.size)
        assertEquals("蓝光线路", detail.sources[0].name)
        assertEquals(2, detail.sources[0].episodes.size)
        assertEquals("https://duoduo.example.com/play/99-1.m3u8", detail.sources[0].episodes[0].url)
        assertEquals("https://cdn.example.com/99-2.m3u8", detail.sources[0].episodes[1].url)
    }

    @Test
    fun jsonParseConfigTreeRoundTripsAndLegacyFlatRemainsCompatible() {
        val original = JsonParseConfig(
            detailUrlTemplate = "/d/\${id}",
            tree = JsonParseNode(
                path = "data.rankings",
                multiple = true,
                fields = linkedMapOf("name" to "type_name"),
                children = listOf(
                    JsonParseNode(attachKey = "works", path = "videos", multiple = true, fields = linkedMapOf("name" to "vod_name")),
                ),
            ),
        )
        val roundTripped = JsonParseConfig.fromJson(original.toJson())
        assertNotNull(roundTripped.tree)
        assertEquals("data.rankings", roundTripped.tree!!.path)
        assertEquals(true, roundTripped.tree!!.multiple)
        assertEquals("works", roundTripped.tree!!.children[0].attachKey)
        assertEquals("/d/\${id}", roundTripped.detailUrlTemplate)

    }

    @Test
    fun parseCustomListFlattensThreeLevelRootCategoriesWorksTree() {
        val rankingJson = """
            {
              "code": 200,
              "data": {
                "rankings": [
                  {
                    "type_id": "1",
                    "type_name": "电影",
                    "videos": [
                      {"vod_id": "101", "vod_name": "电影榜一", "vod_pic": "/m1.jpg", "vod_content": "简介1"}
                    ]
                  },
                  {
                    "type_id": "2",
                    "type_name": "剧集",
                    "videos": [
                      {"vod_id": "201", "vod_name": "剧集榜一", "vod_pic": "/t1.jpg", "vod_content": "简介2"}
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val config = JsonParseConfig(
            detailUrlTemplate = "/detail/{id}",
            tree = JsonParseNode(
                path = "$",
                multiple = false,
                children = listOf(
                    JsonParseNode(
                        attachKey = "categories",
                        path = "data.rankings",
                        multiple = true,
                        fields = linkedMapOf("name" to "type_name", "id" to "type_id"),
                        children = listOf(
                            JsonParseNode(
                                attachKey = "works",
                                path = "videos",
                                multiple = true,
                                fields = linkedMapOf(
                                    "id" to "vod_id",
                                    "name" to "vod_name",
                                    "pic" to "vod_pic",
                                    "url" to "vod_id",
                                    "remark" to "vod_content",
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val items = JsonApiParser.parseCustomList(rankingJson, config, source, source.baseUrl)
        assertEquals(2, items.size)
        assertEquals("101", items[0].id)
        assertEquals("电影榜一", items[0].name)
        assertEquals("电影", items[0].type)
        assertEquals("https://duoduo.example.com/detail/101", items[0].url)
        assertEquals("201", items[1].id)
        assertEquals("剧集榜一", items[1].name)
        assertEquals("剧集", items[1].type)
    }
}
