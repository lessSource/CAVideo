package com.account.cavideo.data.engine

import com.account.cavideo.data.engine.HomeApiParser
import com.account.cavideo.data.engine.HomeConversionModel
import com.account.cavideo.data.engine.HomeModelConverter
import com.account.cavideo.data.engine.HomeSourceModel
import com.account.cavideo.data.model.FieldRule
import com.account.cavideo.data.model.ParseTree
import com.account.cavideo.data.model.SavedWebParserRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeModelConverterTest {

    private fun rule(name: String, vararg keys: String) = SavedWebParserRule(
        id = name,
        name = name,
        tree = ParseTree(fields = keys.associateWith { FieldRule() }),
    )

    private fun child(name: String, vararg keys: String) = SavedWebParserRule(
        id = name,
        name = name,
        tree = ParseTree(childrens = listOf(ParseTree(fields = keys.associateWith { FieldRule() }))),
    )

    @Test
    fun videoRulesAreNativeVideoInfo() {
        assertEquals(HomeSourceModel.VIDEO_INFO, HomeModelConverter.detectRuleModel(rule("vip-video-list", "name", "pic", "url", "date")))
        assertEquals(HomeSourceModel.VIDEO_INFO, HomeModelConverter.detectRuleModel(rule("vip-search", "name", "pic", "url", "visitor")))
        assertEquals(HomeSourceModel.VIDEO_INFO, HomeModelConverter.detectRuleModel(rule("打开视频列表", "name", "pic", "url", "corner")))
        assertFalse(HomeModelConverter.ruleNeedsConversion(rule("bt-list", "name", "url")))
    }

    @Test
    fun videoDetailWithActorFieldsStaysVideoInfo() {
        val detail = child("whats-video-detail", "name", "pic", "url", "age", "alias", "height", "actor")
        assertEquals(HomeSourceModel.VIDEO_INFO, HomeModelConverter.detectRuleModel(detail))
    }

    @Test
    fun userAndMakerRulesNeedConversion() {
        assertEquals(HomeSourceModel.USER_INFO, HomeModelConverter.detectRuleModel(rule("vip-user-list", "name", "pic", "url", "age", "alias")))
        assertEquals(HomeSourceModel.USER_INFO, HomeModelConverter.detectRuleModel(rule("whats-user-detail", "name", "alias")))
        assertEquals(HomeSourceModel.MAKER_INFO, HomeModelConverter.detectRuleModel(rule("vip-maker-list", "name", "pic", "lastDate", "videos")))
        assertEquals(HomeSourceModel.MAKER_INFO, HomeModelConverter.detectRuleModel(rule("whats-maker-detail", "name", "lastDate")))
        assertTrue(HomeModelConverter.ruleNeedsConversion(rule("vip-user-list", "name", "age")))
        assertTrue(HomeModelConverter.ruleNeedsConversion(rule("vip-maker-list", "name", "lastDate")))
    }

    @Test
    fun generalRuleWithVideoFieldsIsVideoInfo() {
        assertEquals(HomeSourceModel.VIDEO_INFO, HomeModelConverter.detectRuleModel(rule("test-网页", "name", "pic", "url", "duration", "maker")))
    }

    @Test
    fun roleDecidesWhenFieldKeysAreAmbiguous() {
        assertEquals(HomeSourceModel.USER_INFO, HomeModelConverter.detectRuleModel(rule("vip-user-list", "name", "pic", "url")))
        assertEquals(HomeSourceModel.MAKER_INFO, HomeModelConverter.detectRuleModel(rule("厂商列表", "name", "pic")))
        assertEquals(HomeSourceModel.OTHER, HomeModelConverter.detectRuleModel(rule("自定义规则", "foo", "bar")))
        assertTrue(HomeModelConverter.ruleNeedsConversion(rule("自定义规则", "foo")))
    }

    @Test
    fun parseSimpleAndStructuredConversion() {
        val simple = HomeConversionModel.parse("""{"name":"title","pic":"cover"}""")
        assertEquals("title", simple.mapping["name"])
        assertEquals("cover", simple.mapping["pic"])
        val full = HomeConversionModel.parse("""{"mapping":{"name":"n"},"fixed":{"type":"电影"}}""")
        assertEquals("n", full.mapping["name"])
        assertEquals("电影", full.fixed["type"])
    }

    @Test
    fun parseRejectsInvalidConversion() {
        listOf(
            "",
            "not json",
            "[1,2]",
            """{"unknown":"x"}""",
            """{"name":{"a":"b"}}""",
            """{"mapping":{}}""",
        ).forEach { raw ->
            assertTrue("should reject: " + raw, runCatching { HomeConversionModel.parse(raw) }.isFailure)
        }
    }

    @Test
    fun convertMapsSourceFieldsToVideoInfo() {
        val conversion = HomeConversionModel.parse("""{"mapping":{"name":"title","pic":"cover","url":"link","remark":"note"},"fixed":{"type":"电影"}}""")
        val records = listOf<Map<String, Any?>>(
            mapOf("title" to "影片A", "cover" to "/img/a.jpg", "link" to "/v/a", "note" to "HD", "type" to "ignored"),
        )
        val out = HomeModelConverter.convert(records, conversion, "https://example.com/list", "r1", "规则", "分组")
        assertEquals(1, out.size)
        val item = out[0]
        assertEquals("影片A", item.name)
        assertEquals("https://example.com/img/a.jpg", item.pic)
        assertEquals("https://example.com/v/a", item.url)
        assertEquals("HD", item.remark)
        assertEquals("电影", item.type)
        assertEquals("分组", item.groupLabel)
        assertEquals("r1", item.sourceRuleId)
    }

    @Test
    fun userSuggestionMapsVideosToRemark() {
        val suggestion = HomeConversionModel.suggestionFor(HomeSourceModel.USER_INFO)
        assertEquals("videos", suggestion.mapping["remark"])
        val records = listOf<Map<String, Any?>>(mapOf("name" to "演员", "pic" to "p.jpg", "url" to "u", "videos" to "120"))
        val item = HomeModelConverter.convert(records, suggestion, "https://a.com/").single()
        assertEquals("演员", item.name)
        assertEquals("120", item.remark)
    }

    @Test
    fun makerSuggestionMapsLastDate() {
        val suggestion = HomeConversionModel.suggestionFor(HomeSourceModel.MAKER_INFO)
        assertEquals("lastDate", suggestion.mapping["date"])
        val records = listOf<Map<String, Any?>>(mapOf("name" to "厂商", "lastDate" to "2026-01-01"))
        assertEquals("2026-01-01", HomeModelConverter.convert(records, suggestion, "https://a.com/").single().date)
    }

    @Test
    fun autoMatchSuggestionUsesApiAliases() {
        val suggestion = HomeConversionModel.suggestionFor(
            HomeSourceModel.CUSTOM_API,
            listOf("vod_name", "vod_pic", "vod_id", "vod_remarks", "other"),
        )
        assertEquals("vod_name", suggestion.mapping["name"])
        assertEquals("vod_pic", suggestion.mapping["pic"])
        assertEquals("vod_id", suggestion.mapping["url"])
        assertEquals("vod_remarks", suggestion.mapping["remark"])
        assertNull(suggestion.mapping["duration"])
    }

    @Test
    fun nativeVideoInfoReadsFieldsDirectlyAndDropsEmpty() {
        val records = listOf<Map<String, Any?>>(
            mapOf("title" to "T", "cover" to "c.jpg", "href" to "/h", "corner" to "新"),
            mapOf("desc" to "只有描述"),
        )
        val out = HomeModelConverter.convert(records, null, "https://e.com/")
        assertEquals(1, out.size)
        assertEquals("T", out[0].name)
        assertEquals("https://e.com/c.jpg", out[0].pic)
        assertEquals("https://e.com/h", out[0].url)
        assertEquals("新", out[0].corner)
    }

    @Test
    fun apiRawRecordsKeepSourceKeys() {
        val raw = """{"code":1,"list":[{"vod_name":"A","vod_pic":"a.jpg","vod_id":12},{"vod_name":"B"}]}"""
        val records = HomeApiParser.parseRawRecords(raw, "")
        assertEquals(2, records.size)
        assertEquals("A", records[0]["vod_name"])
        assertEquals("12", records[0]["vod_id"])
        assertTrue("vod_pic" in records[0].keys)
    }
}
