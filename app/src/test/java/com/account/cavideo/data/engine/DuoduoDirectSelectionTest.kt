package com.account.cavideo.data.engine

import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.data.model.VideoDetail
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.data.model.WatchHistoryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuoduoDirectSelectionTest {
    private val external = PlaySource("站外-极速", listOf(EpisodeItem("第1集", "https://cdn.example/1.m3u8", "站外-极速")))
    private val co = PlaySource("CO4K", (1..4).map {
        EpisodeItem(it.toString(), "https://new.example/play/171184#sid=CO4K&nid=" + it, "CO4K")
    })
    private val bba = PlaySource("BBA", (1..4).map {
        EpisodeItem(it.toString(), "https://new.example/play/171184#sid=BBA&nid=" + it, "BBA")
    })
    private val sources = listOf(external, co, bba)

    private fun history(url: String, episode: String = "") =
        WatchHistoryItem(id = "171184", name = "test", pic = "", url = "", playUrl = url, episodeName = episode, sourceRuleId = "duoduo")

    @Test fun defaultsToFirstInSiteEpisode() {
        val result = DuoduoDirectSelection.select(sources, null)!!
        assertEquals(co.episodes[0], result.episode)
        assertFalse(result.restoredFromHistory)
    }

    @Test fun restoresCurrentAndExternalHistory() {
        assertEquals(external.episodes[0], DuoduoDirectSelection.select(sources, history(external.episodes[0].url))!!.episode)
        val changedDomain = history("https://old.example/play/171184#sid=BBA&nid=4", "4")
        assertEquals(bba.episodes[3], DuoduoDirectSelection.select(sources, changedDomain)!!.episode)
    }

    @Test fun legacyHistoryRestoresAvailableInformationOrDefaults() {
        val legacy = history("https://old.example/api.php/web/vod/BBA_token%3D%3D", "第4集")
        val restored = DuoduoDirectSelection.select(sources, legacy)!!
        assertEquals(bba.episodes[3], restored.episode)
        assertTrue(restored.restoredFromHistory)

        val unknown = DuoduoDirectSelection.select(sources, history("https://old.example/api.php/web/vod/unknown"))!!
        assertEquals(co.episodes[0], unknown.episode)
        assertFalse(unknown.restoredFromHistory)
    }

    @Test fun emptyDetailHasNoSelection() {
        val empty = DuoduoDirectSelection.sources(VideoDetail(item = VideoItem(id = "1", name = "")))
        assertNull(DuoduoDirectSelection.select(empty, null))
    }
}
