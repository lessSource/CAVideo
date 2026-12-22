package com.account.cavideo.data.engine

import com.account.cavideo.data.model.ParseTree
import com.account.cavideo.data.model.SavedWebParserRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleMapperPlayerPageTest {

    private val pageUrl = "https://www.dakays.com/yun/278588-1-1.html"

    /** 用户给出的播放页解析 JSON */
    private fun sampleRecord(): Map<String, Any?> = mapOf(
        "date" to "",
        "desc" to "剧情简介",
        "director" to "",
        "directorUrl" to "",
        "display" to "video-player",
        "duration" to "",
        "episode" to "第02集",
        "name" to "法医罪影",
        "remark" to "",
        "src" to "https://hn.bfvvs.com/play/e31K9WAb/index.m3u8",
        "type" to "",
        "nextSrc" to "https://hn.bfvvs.com/play/e5y1W5Xe/index.m3u8",
        "url" to "/yun/278588-1-1.html",
        "nextUrl" to "/yun/278588-5-3.html",
        "preUrl" to "/yun/278588-5-1.html",
        "source" to listOf(
            mapOf("name" to "红牛云播", "episode" to listOf(mapOf("name" to "", "url" to "/yun/278588-5-1.html"))),
        ),
    )

    @Test
    fun mapsSamplePlayerPageJson() {
        val info = RuleMapper.mapRecordToPlayerPage(sampleRecord(), pageUrl)
        assertEquals("https://hn.bfvvs.com/play/e31K9WAb/index.m3u8", info.src)
        assertEquals("https://hn.bfvvs.com/play/e5y1W5Xe/index.m3u8", info.nextSrc)
        assertEquals("第02集", info.episode)
        assertEquals("法医罪影", info.name)
        assertEquals("剧情简介", info.desc)
        assertTrue(info.hasPlaybackData)
        assertTrue(RuleMapper.isDirectMediaUrl(info.src))
    }

    @Test
    fun resolvesRelativeUrlsAgainstFinalPlayerPageUrl() {
        val info = RuleMapper.mapRecordToPlayerPage(sampleRecord(), pageUrl)
        assertEquals("https://www.dakays.com/yun/278588-1-1.html", info.url)
        assertEquals("https://www.dakays.com/yun/278588-5-3.html", info.nextUrl)
        assertEquals("https://www.dakays.com/yun/278588-5-1.html", info.preUrl)
        assertEquals("https://www.dakays.com/yun/278588-5-1.html", info.sources.single().episodes.single().url)

        val relativeSrc = RuleMapper.mapRecordToPlayerPage(
            sampleRecord() + mapOf("src" to "../play/a.m3u8", "nextSrc" to "//cdn.example.com/n.m3u8"),
            pageUrl,
        )
        assertEquals("https://www.dakays.com/play/a.m3u8", relativeSrc.src)
        assertEquals("https://cdn.example.com/n.m3u8", relativeSrc.nextSrc)
    }

    @Test
    fun blankEpisodeNamesGetFallbackTitles() {
        val record = sampleRecord() + mapOf(
            "source" to listOf(
                mapOf(
                    "name" to "红牛云播",
                    "episode" to listOf(
                        mapOf("name" to "", "url" to "/yun/278588-5-1.html"),
                        mapOf("name" to "  ", "url" to "/yun/278588-5-2.html"),
                        mapOf("name" to "第03集", "url" to "/yun/278588-5-3.html"),
                    ),
                ),
                mapOf("name" to "", "episode" to listOf(mapOf("name" to "", "url" to "/yun/278588-4-1.html"))),
            ),
        )
        val info = RuleMapper.mapRecordToPlayerPage(record, pageUrl)
        assertEquals(2, info.sources.size)
        assertEquals("红牛云播", info.sources[0].name)
        assertEquals(listOf("第1集", "第2集", "第03集"), info.sources[0].episodes.map { it.name })
        assertTrue(info.sources[1].name.isNotBlank())
        assertEquals(listOf("第1集"), info.sources[1].episodes.map { it.name })
        assertTrue(info.episodes.all { it.name.isNotBlank() })
        assertEquals("https://www.dakays.com/yun/278588-4-1.html", info.sources[1].episodes.single().url)
    }

    @Test
    fun keepsNextAndPreviousWhenSourceMissing() {
        val record = sampleRecord() - "source"
        val info = RuleMapper.mapRecordToPlayerPage(record, pageUrl)
        assertTrue(info.sources.isEmpty())
        assertEquals("https://www.dakays.com/yun/278588-5-3.html", info.nextUrl)
        assertEquals("https://www.dakays.com/yun/278588-5-1.html", info.preUrl)
        assertTrue(info.hasPlaybackData)
    }

    @Test
    fun emptyRecordHasNoPlaybackData() {
        val info = RuleMapper.mapRecordToPlayerPage(mapOf("display" to "video-player"), pageUrl)
        assertTrue(!info.hasPlaybackData)
        assertEquals("", info.src)
    }

    @Test
    fun findsEnabledPlayerRuleInSameGroup() {
        val rules = listOf(
            SavedWebParserRule(id = "d", name = "general-video-detail", tree = ParseTree()),
            SavedWebParserRule(id = "other", name = "other-video-Player", tree = ParseTree()),
            SavedWebParserRule(id = "off", name = "general-video-player-old", tree = ParseTree(), enabled = false),
            SavedWebParserRule(id = "p", name = "general-video-player", tree = ParseTree()),
        )
        assertEquals("p", RuleMapper.findPlayerPageRule(rules, "general")?.id)
        assertEquals("other", RuleMapper.findPlayerPageRule(rules, "other")?.id)
        assertNull(RuleMapper.findPlayerPageRule(rules, "missing"))
        assertNull(RuleMapper.findPlayerPageRule(rules.filter { it.id != "p" }, "general"))
    }
}
