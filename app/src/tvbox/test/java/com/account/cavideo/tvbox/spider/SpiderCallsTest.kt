package com.account.cavideo.tvbox.spider

import com.github.catvod.crawler.Spider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpiderCallsTest {

    private val vods = """{"list":[{"vod_id":"1","vod_name":"n","vod_year":null,"vod_content":"<p>简介</p>"}]}"""

    @Test
    fun fallsBackToHomeVideoContent() {
        val sp = object : Spider() {
            override fun homeContent(filter: Boolean) = """{"class":[{"type_id":"1","type_name":"c"}]}"""
            override fun homeVideoContent() = vods
        }
        val home = SpiderCalls.home(sp)
        assertEquals(1, home.classes.size)
        assertEquals("", home.list.single().vodYear)
        assertEquals("简介", home.list.single().vodContent)
    }

    @Test
    fun toleratesNullAndPassesMutableArgs() {
        var seen = emptyList<String>()
        val sp = object : Spider() {
            override fun categoryContent(tid: String?, pg: String?, filter: Boolean, extend: HashMap<String, String>?): String? = null
            override fun playerContent(flag: String?, id: String?, vipFlags: MutableList<String>): String {
                vipFlags.add("x")
                seen = vipFlags
                return """{"url":"http://a/b.mp4"}"""
            }
        }
        assertTrue(SpiderCalls.category(sp, "1", 1).list.isEmpty())
        SpiderCalls.play(sp, "f", "i", listOf("qq"))
        assertEquals(listOf("qq", "x"), seen)
    }

    @Test
    fun surfacesSpiderMessage() {
        val sp = object : Spider() {
            override fun detailContent(ids: MutableList<String>?) = """{"msg":"请先登录"}"""
        }
        assertEquals("请先登录", runCatching { SpiderCalls.detail(sp, "1") }.exceptionOrNull()?.message)
        assertEquals("加载失败", SpiderCalls.describe(RuntimeException(""), "加载失败"))
        assertEquals("加载失败", SpiderCalls.describe(RuntimeException(), "加载失败"))
    }

    @Test
    fun picksEpisode() {
        val eps = listOf(SpiderEpisode("1", "a"), SpiderEpisode("2", "b"))
        val vod = SpiderVod("id", "n", playFrom = listOf("空", "甲", "乙"), playUrls = listOf(emptyList(), eps, eps))
        assertEquals(PlayPicker.Pick(1, 0), PlayPicker.pick(vod, ""))
        assertEquals(PlayPicker.Pick(2, 1), PlayPicker.pick(vod, PlayPicker.encode("乙", 1)))
        assertEquals(PlayPicker.Pick(2, 1), PlayPicker.pick(vod, PlayPicker.encode("乙", 9)))
        assertEquals(PlayPicker.Pick(1, 0), PlayPicker.pick(vod, PlayPicker.encode("丙", 1)))
        assertNull(PlayPicker.pick(SpiderVod("id", "n"), ""))
    }
}
