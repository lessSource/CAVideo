package com.account.cavideo.data.engine

import com.account.cavideo.data.model.DetailExtraRequest
import com.account.cavideo.data.model.JsonParseConfig
import com.account.cavideo.data.model.JsonParseNode
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuoduoPlayPagesTest {
    private val detailJson = javaClass.getResource("/duoduo/detail.json")!!.readText()
    private val aggJson = javaClass.getResource("/duoduo/agg.json")!!.readText()
    private val duoduo = SiteSource(id = "duoduo", name = "多多影视", baseUrl = "https://sffuserewedrwerwerwe.top")
    private val detailUrl = "https://sffuserewedrwerwerwe.top/api.php/web/vod/get_detail?vod_id=171184"
    private val config = JsonParseConfig(
        tree = JsonParseNode(
            path = "data",
            multiple = false,
            fields = mapOf("id" to "vod_id", "name" to "vod_name", "playFrom" to "vod_play_from", "playUrl" to "vod_play_url"),
        ),
    )
    private val extra = DetailExtraRequest(list = "data", sourceName = "site_name", playUrl = "vod_play_url", playFrom = "vod_play_from")

    @Test
    fun detailInSiteLinesBecomePlayPages() {
        val parsed = JsonApiParser.parseCustomDetail(detailJson, config, duoduo, detailUrl, VideoItem(id = "171184", name = ""))
        assertTrue(parsed.sources.first().episodes.first().url.contains("/api.php/web/vod/"))
        val rewritten = DuoduoPlayPages.rewriteDetail(parsed, duoduo, detailJson)
        assertEquals(listOf("CO4K", "qsvip", "BBA"), rewritten.sources.map { it.name })
        rewritten.sources.forEach { src ->
            src.episodes.forEachIndexed { i, ep ->
                assertEquals("https://sffuserewedrwerwerwe.top/play/171184#sid=${src.name}&nid=${i + 1}", ep.url)
            }
        }
        assertEquals("https://sffuserewedrwerwerwe.top/play/171184#sid=CO4K&nid=1", rewritten.playUrl)
        assertEquals(rewritten.sources.flatMap { it.episodes }, rewritten.episodes)
    }

    @Test
    fun extraAggregateKeepsExternalM3u8AndRewritesInSiteWithSiteKey() {
        val parsed = JsonApiParser.parseDetailExtraSources(aggJson, extra, "https://sffuserewedrwerwerwe.top/api.php/web/internal/search_aggregate?vod_id=171184")
        val rewritten = DuoduoPlayPages.rewriteExtraSources(parsed, duoduo, extra, aggJson, "171184")
        assertEquals(parsed.size, rewritten.size)
        val byName = rewritten.associateBy { it.name }
        assertEquals("https://sffuserewedrwerwerwe.top/play/171184#sid=site_1792431400_co&nid=1", byName.getValue("CO蓝光").episodes[0].url)
        assertEquals("https://sffuserewedrwerwerwe.top/play/171184#sid=site_1792431400_mgtv&nid=4", byName.getValue("芒果").episodes[3].url)
        val jisu = byName.getValue("站外-极速").episodes
        assertEquals(parsed.first { it.name == "站外-极速" }.episodes, jisu)
        assertTrue(jisu.all { it.url.endsWith(".m3u8") })
    }

    @Test
    fun otherSitesUntouched() {
        val other = duoduo.copy(id = "general", name = "片吧影视")
        val parsed = JsonApiParser.parseCustomDetail(detailJson, config, other, detailUrl, VideoItem(id = "171184", name = ""))
        assertEquals(parsed, DuoduoPlayPages.rewriteDetail(parsed, other, detailJson))
        val extraParsed = JsonApiParser.parseDetailExtraSources(aggJson, extra, detailUrl)
        assertEquals(extraParsed, DuoduoPlayPages.rewriteExtraSources(extraParsed, other, extra, aggJson, "171184"))
    }

    @Test
    fun legacyHistoryDetection() {
        assertTrue(DuoduoPlayPages.isLegacyBrokenHistoryUrl("duoduo", "duoduo", "多多影视", "https://sffuserewedrwerwerwe.top/api.php/web/vod/CO4K_xsxJn3QYjThJtQCyMAsuf1NBCVC4DEmkERUKKB2WKmlosrsFsvxPuePwA6gju2K3YnHH6xlt45sYLE7i6NgfmA%3D%3D"))
        assertFalse(DuoduoPlayPages.isLegacyBrokenHistoryUrl("duoduo", "duoduo", "多多影视", "https://vv.jisuzyv.com/play/e0RX7Qvb/index.m3u8"))
        assertFalse(DuoduoPlayPages.isLegacyBrokenHistoryUrl("duoduo", "duoduo", "多多影视", "https://sffuserewedrwerwerwe.top/play/171184#sid=BBA&nid=1"))
        assertFalse(DuoduoPlayPages.isLegacyBrokenHistoryUrl("general", "general", "片吧影视", "https://x.top/api.php/web/vod/abc"))
        assertTrue(DuoduoPlayPages.isDuoduoPlayPage("https://sffuserewedrwerwerwe.top/play/171184#sid=BBA&nid=1"))
    }
}
