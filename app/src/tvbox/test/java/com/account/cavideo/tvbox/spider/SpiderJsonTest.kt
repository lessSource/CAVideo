package com.account.cavideo.tvbox.spider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpiderJsonTest {

    @Test
    fun parsesHomeAndDetail() {
        val home = SpiderJson.home(
            """{"class":[{"type_id":"1","type_name":"电影"}],"list":[{"vod_id":"a","vod_name":"片","vod_pic":"http://p","vod_remarks":"HD"}]}""",
        )
        assertEquals(1, home.classes.size)
        assertEquals("电影", home.classes[0].typeName)
        assertEquals("a", home.list[0].vodId)

        val detail = SpiderJson.detail(
            """{"list":[{"vod_id":"a","vod_name":"片","vod_play_from":"线1${'$'}${'$'}${'$'}线2","vod_play_url":"第1集${'$'}http://u1#第2集${'$'}http://u2${'$'}${'$'}${'$'}正片${'$'}http://u3"}]}""",
        )!!
        assertEquals(listOf("线1", "线2"), detail.playFrom)
        assertEquals(2, detail.playUrls[0].size)
        assertEquals("http://u1", detail.playUrls[0][0].url)
        assertEquals("http://u3", detail.playUrls[1][0].url)
    }

    @Test
    fun parsesPlay() {
        val play = SpiderJson.play("""{"parse":0,"url":"https://x.com/a.m3u8","header":{"User-Agent":"ua"}}""")
        assertEquals(0, play.parse)
        assertEquals("https://x.com/a.m3u8", play.url)
        assertTrue(play.headerJson.contains("User-Agent"))
        assertTrue(ParseResolver.looksDirect(play.url))
    }

    @Test
    fun md5Stable() {
        assertEquals("098f6bcd4621d373cade4e832627b4f6", com.account.cavideo.tvbox.security.TvboxNetGuard.md5("test".toByteArray()))
    }
}
