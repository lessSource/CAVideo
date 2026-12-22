package com.account.cavideo.data.engine

import com.account.cavideo.data.engine.HomeApiParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeApiParserTest {

    @Test
    fun parseAppleCmsListAndAutoDetectNestedData() {
        val cms = """
        {
          "code": 1,
          "list": [
            {
              "vod_id": 101,
              "vod_name": "示例影片",
              "vod_pic": "/cover/101.jpg",
              "vod_remarks": "更新至 3 集",
              "vod_play_url": "https://cdn.example.com/1.m3u8",
              "vod_content": "简介",
              "vod_year": "2024",
              "vod_area": "中国",
              "vod_actor": "演员甲",
              "type_name": "剧情"
            }
          ]
        }
        """.trimIndent()

        val items = HomeApiParser.parse(cms, "", "https://cms.example.com/api.php/provide/vod/")
        assertEquals(1, items.size)
        assertEquals("示例影片", items[0].name)
        assertEquals("https://cms.example.com/cover/101.jpg", items[0].pic)
        assertEquals("更新至 3 集", items[0].remark)
        assertEquals("简介", items[0].desc)
        assertEquals("剧情", items[0].type)
        assertEquals("演员甲", items[0].actor)
        assertEquals("2024", items[0].rawFields["year"])
        assertEquals("中国", items[0].rawFields["area"])
        assertTrue(items[0].rawFields["playUrl"].orEmpty().contains("m3u8"))

        val nested = """
        {"data":{"items":[{"title":"Nested","poster":"https://img.example.com/a.jpg","url":"https://example.com/v/1"}]}}
        """.trimIndent()
        val nestedItems = HomeApiParser.parse(nested, "", "https://example.com/")
        assertEquals("Nested", nestedItems.single().name)
        assertEquals("https://img.example.com/a.jpg", nestedItems.single().pic)

        val explicit = """
        {"payload":{"rows":[{"name":"Path","cover":"https://img.example.com/b.jpg"}]}}
        """.trimIndent()
        val pathItems = HomeApiParser.parse(explicit, "payload.rows", "https://example.com/")
        assertEquals("Path", pathItems.single().name)
    }
}
