package com.account.cavideo.data.engine

import com.account.cavideo.data.model.ParseTree
import com.account.cavideo.data.model.SavedWebParserRule
import com.account.cavideo.data.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleMapperPlaySourceTest {

    private val baseUrl = "https://www.dakays.com/html/278588.html"
    private val rule = SavedWebParserRule(id = "detail", name = "打卡视频详情", tree = ParseTree())
    private val fallback = VideoItem(id = "1", name = "法医罪影", url = baseUrl)

    private fun episodes(prefix: String, count: Int): List<Map<String, Any?>> =
        (1..count).map { i ->
            mapOf("name" to "第" + i.toString().padStart(2, '0') + "集", "url" to "/yun/278588-$prefix-$i.html")
        }

    /** 用户给出的解析结果示例结构 */
    private fun sampleRecord(): Map<String, Any?> = mapOf(
        "brand" to "",
        "display" to "video-detail",
        "name" to "法医罪影",
        "pic" to "https://snzypic.vip/upload/vod/20261219-1/e05887d5068a14a72e2b7ed5cb6ac264.jpg",
        "url" to "",
        "source" to listOf(
            mapOf("name" to "红牛云播", "episode" to episodes("5", 16)),
            mapOf("name" to "天堂云播", "episode" to episodes("4", 16)),
        ),
    )

    @Test
    fun parsesNestedSourceAndEpisodeFromSample() {
        val detail = RuleMapper.mapRecordToVideoDetail(fallback, sampleRecord(), rule, baseUrl)

        assertEquals(2, detail.sources.size)
        assertEquals("红牛云播", detail.sources[0].name)
        assertEquals("天堂云播", detail.sources[1].name)
        assertEquals(16, detail.sources[0].episodes.size)
        assertEquals(16, detail.sources[1].episodes.size)

        val first = detail.sources[0].episodes[0]
        assertEquals("第01集", first.name)
        assertEquals("https://www.dakays.com/yun/278588-5-1.html", first.url)
        assertEquals("红牛云播", first.lineName)
        assertEquals("https://www.dakays.com/yun/278588-4-2.html", detail.sources[1].episodes[1].url)

        // 合并后的 episodes 保留全部源的全部剧集，并带上所属播放源名称
        assertEquals(32, detail.episodes.size)
        assertEquals(listOf("红牛云播", "天堂云播"), detail.episodes.map { it.lineName }.distinct())
        assertEquals("https://www.dakays.com/yun/278588-5-1.html", detail.playUrl)
    }

    @Test
    fun doesNotTreatSourceNameAsEpisode() {
        val sources = RuleMapper.parsePlaySources(sampleRecord(), baseUrl, fallback.url)
        assertTrue(sources.flatMap { it.episodes }.none { it.name == "红牛云播" || it.name == "天堂云播" })
    }

    @Test
    fun supportsAlternateEpisodeKeysAndAbsoluteUrls() {
        val record = mapOf(
            "sources" to listOf(
                mapOf(
                    "name" to "线路A",
                    "episodes" to listOf(
                        mapOf("title" to "第1集", "href" to "https://cdn.example.com/a1.m3u8"),
                        "/play/a2",
                    ),
                ),
            ),
        )
        val sources = RuleMapper.parsePlaySources(record, baseUrl)
        assertEquals(1, sources.size)
        assertEquals("线路A", sources[0].name)
        assertEquals(2, sources[0].episodes.size)
        assertEquals("第1集", sources[0].episodes[0].name)
        assertEquals("https://cdn.example.com/a1.m3u8", sources[0].episodes[0].url)
        assertEquals("第2集", sources[0].episodes[1].name)
        assertEquals("https://www.dakays.com/play/a2", sources[0].episodes[1].url)
    }

    @Test
    fun keepsFlatEpisodeListsGroupedByLine() {
        val record = mapOf(
            "episodes" to listOf(
                mapOf("name" to "第1集", "url" to "/e/1", "line" to "线路1"),
                mapOf("name" to "第1集", "url" to "/e/2", "line" to "线路2"),
            ),
        )
        val detail = RuleMapper.mapRecordToVideoDetail(fallback, record, rule, baseUrl)
        assertEquals(listOf("线路1", "线路2"), detail.sources.map { it.name })
        assertEquals(2, detail.episodes.size)
    }

    @Test
    fun returnsEmptyWhenNoSourceOrEpisodes() {
        val record = mapOf("display" to "video-detail", "name" to "法医罪影", "url" to "")
        val detail = RuleMapper.mapRecordToVideoDetail(fallback, record, rule, baseUrl)
        assertTrue(detail.sources.isEmpty())
        assertTrue(detail.episodes.isEmpty())

        val emptySource = RuleMapper.mapRecordToVideoDetail(
            fallback,
            mapOf("name" to "法医罪影", "source" to emptyList<Any>()),
            rule,
            baseUrl,
        )
        assertTrue(emptySource.sources.isEmpty())
    }
}
