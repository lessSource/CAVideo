package com.account.cavideo.ui.player

import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.data.model.PreferredPlayerMode
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPlaybackLogicTest {

    @Test
    fun autoModeUsesNativeForDirectMediaAndWebExtractForWebpage() {
        assertEquals(
            PlaybackMode.NATIVE,
            PlayerPlaybackLogic.decideInitialMode(
                "https://cdn.example.com/hls/ep1/index.m3u8",
                PreferredPlayerMode.AUTO,
            ),
        )
        assertEquals(
            PlaybackMode.NATIVE,
            PlayerPlaybackLogic.decideInitialMode(
                "https://cdn.example.com/video/movie.mp4?token=abc",
                PreferredPlayerMode.AUTO,
            ),
        )
        assertEquals(
            PlaybackMode.WEB_EXTRACT,
            PlayerPlaybackLogic.decideInitialMode(
                "https://site.example.com/play/12345-1-1.html",
                PreferredPlayerMode.AUTO,
            ),
        )
    }

    @Test
    fun explicitUserPreferenceOverridesAutoDecision() {
        assertEquals(
            PlaybackMode.NATIVE,
            PlayerPlaybackLogic.decideInitialMode(
                "https://site.example.com/play/12345.html",
                PreferredPlayerMode.NATIVE,
            ),
        )
        assertEquals(
            PlaybackMode.WEB_EXTRACT,
            PlayerPlaybackLogic.decideInitialMode(
                "https://cdn.example.com/hls/ep1/index.m3u8",
                PreferredPlayerMode.WEBVIEW,
            ),
        )
    }

    @Test
    fun resolveUrlForModePicksDirectUrlForNativeAndWebPageForWebModes() {
        val direct = "https://cdn.example.com/live/stream.m3u8"
        val page = "https://site.example.com/play/12345-1-1.html"
        val detail = "https://site.example.com/detail/12345.html"

        assertEquals(
            direct,
            PlayerPlaybackLogic.resolveUrlForMode(
                mode = PlaybackMode.NATIVE,
                playUrl = direct,
                pageUrl = page,
                fallbackVideoUrl = detail,
            ),
        )
        assertEquals(
            page,
            PlayerPlaybackLogic.resolveUrlForMode(
                mode = PlaybackMode.WEB_EXTRACT,
                playUrl = direct,
                pageUrl = page,
                fallbackVideoUrl = detail,
            ),
        )
        assertEquals(
            page,
            PlayerPlaybackLogic.resolveUrlForMode(
                mode = PlaybackMode.WEB_FULL,
                playUrl = direct,
                pageUrl = page,
                fallbackVideoUrl = detail,
            ),
        )
    }

    @Test
    fun resolveUrlForNativeFallsBackToSniffedDirectUrlWhenPlayUrlIsWebpage() {
        val page = "https://site.example.com/play/12345.html"
        val sniffed = "https://cdn.example.com/sniffed/video.m3u8"

        assertEquals(
            sniffed,
            PlayerPlaybackLogic.resolveUrlForMode(
                mode = PlaybackMode.NATIVE,
                playUrl = page,
                pageUrl = page,
                sniffedDirectUrl = sniffed,
            ),
        )
    }

    @Test
    fun statusTextFormatsCleanlyWithoutDuplicateSeparators() {
        val text = PlayerPlaybackLogic.buildStatusText(
            episodeName = "第3集",
            mode = PlaybackMode.WEB_EXTRACT,
            isResolvingPlayerPage = true,
            extractDetail = "已提取 <video> 标签",
        )
        assertEquals("第3集 · 正在解析播放页 · 已提取 <video> 标签", text)
        assertTrue(!text.contains("·  ·"))
    }

    @Test
    fun extractionAndStopScriptsContainExpectedHooks() {
        val extract = PlayerPlaybackLogic.buildPlayerTagExtractScript()
        assertTrue(extract.contains("CAPlayerBridge"))
        assertTrue(extract.contains("data-ca-player-target"))
        assertTrue(extract.contains("MutationObserver"))

        val restore = PlayerPlaybackLogic.buildRestoreFullPageScript()
        assertTrue(restore.contains("ca-player-extract-style"))

        val stop = PlayerPlaybackLogic.buildStopMediaScript()
        assertTrue(stop.contains("list[i].pause()"))
        assertTrue(stop.contains("about:blank"))
    }

    @Test
    fun enteringEpisode6LocksIndexTo5AndNextGoesToEpisode7() {
        val eps = (1..10).map { n ->
            EpisodeItem(
                name = "第${n}集",
                url = "https://site.example.com/play/100-1-${n}.html",
                lineName = "线路1",
            )
        }
        val sources = listOf(PlaySource(name = "线路1", episodes = eps))

        // 即使历史/初始索引错误传成 0 或 URL 协议/斜杠略有差异，也必须精准定位到第 6 集（索引 5）
        val resolvedIdx = PlayerPlaybackLogic.resolveCurrentEpisodeIndex(
            episodes = eps,
            pageUrl = "http://site.example.com/play/100-1-6.html/",
            playUrl = "https://cdn.example.com/hls/ep6.m3u8",
            episodeName = "第6集",
            previousIndex = 0,
        )
        assertEquals(5, resolvedIdx)

        // 选集 UI 只高亮唯一一集：(sourceIdx=0, epIdx=5)，绝不会同时高亮第 1 集
        val (srcIdx, epIdx) = PlayerPlaybackLogic.resolveActiveSourceAndEpisode(
            sources = sources,
            currentUrl = "http://site.example.com/play/100-1-6.html/",
            currentEpisodeName = "第6集",
            flatEpisodes = eps,
            currentFlatIndex = resolvedIdx,
        )
        assertEquals(0, srcIdx)
        assertEquals(5, epIdx)

        // 点下一集 -> 第 7 集（索引 6），而不是第 2 集（索引 1）
        val next = PlayerPlaybackLogic.resolveNextEpisodeTarget(
            episodes = eps,
            currentIndex = resolvedIdx,
            pageUrl = "http://site.example.com/play/100-1-6.html/",
            episodeName = "第6集",
        )
        assertNotNull(next)
        assertEquals(6, next!!.episodeIndex)
        assertEquals("第7集", next.episodeName)
        assertEquals("https://site.example.com/play/100-1-7.html", next.url)

        // 点上一集 -> 第 5 集（索引 4）
        val prev = PlayerPlaybackLogic.resolvePreviousEpisodeTarget(
            episodes = eps,
            currentIndex = resolvedIdx,
            pageUrl = "http://site.example.com/play/100-1-6.html/",
            episodeName = "第6集",
        )
        assertNotNull(prev)
        assertEquals(4, prev!!.episodeIndex)
        assertEquals("第5集", prev.episodeName)
    }

    @Test
    fun unmatchedEpisodeDoesNotForceResetToZero() {
        val eps = listOf(
            EpisodeItem(name = "第1集", url = "https://site.example.com/play/1.html"),
            EpisodeItem(name = "第2集", url = "https://site.example.com/play/2.html"),
        )
        val idx = PlayerPlaybackLogic.resolveCurrentEpisodeIndex(
            episodes = eps,
            pageUrl = "https://site.example.com/play/999.html",
            episodeName = "番外",
            previousIndex = -1,
        )
        assertEquals(-1, idx)

        val (_, activeEpIdx) = PlayerPlaybackLogic.resolveActiveSourceAndEpisode(
            sources = listOf(PlaySource(name = "默认", episodes = eps)),
            currentUrl = "https://site.example.com/play/999.html",
            currentEpisodeName = "番外",
        )
        assertEquals(-1, activeEpIdx)
    }

    @Test
    fun pureExtractScriptFillsVideoOrIframeAndPurgesNoise() {
        val script = PlayerPlaybackLogic.buildPlayerTagExtractScript()
        assertTrue(script.contains("100vw"))
        assertTrue(script.contains("100vh"))
        assertTrue(script.contains("position: fixed") || script.contains("position:fixed"))
        assertTrue(script.contains("stylesheet"))
        assertTrue(script.contains("purgeNoise") || script.contains("script"))
        assertTrue(script.contains("纯净"))
        assertTrue(script.contains("MutationObserver"))
        assertTrue(script.contains("__caPlayerPureMode"))
        assertTrue(script.contains("playsinline"))
        assertTrue(script.contains("object-fit"))
    }

    @Test
    fun restoreScriptClearsPureModeAndSuggestsReloadPath() {
        val script = PlayerPlaybackLogic.buildRestoreFullPageScript()
        assertTrue(script.contains("__caPlayerPureMode"))
        assertTrue(script.contains("ca-player-extract-style"))
        assertTrue(script.contains("data-ca-keep"))
    }

    @Test
    fun formatPlaybackTimeCoversMinutesAndHours() {
        assertEquals("0:00", PlayerPlaybackLogic.formatPlaybackTime(0))
        assertEquals("0:00", PlayerPlaybackLogic.formatPlaybackTime(-10))
        assertEquals("0:05", PlayerPlaybackLogic.formatPlaybackTime(5_000))
        assertEquals("1:01", PlayerPlaybackLogic.formatPlaybackTime(61_000))
        assertEquals("1:01:01", PlayerPlaybackLogic.formatPlaybackTime(3_661_000))
    }

    @Test
    fun cyclePlaybackSpeedRotatesKnownSteps() {
        assertEquals(1.0f, PlayerPlaybackLogic.cyclePlaybackSpeed(0.75f))
        assertEquals(1.25f, PlayerPlaybackLogic.cyclePlaybackSpeed(1.0f))
        assertEquals(1.5f, PlayerPlaybackLogic.cyclePlaybackSpeed(1.25f))
        assertEquals(2.0f, PlayerPlaybackLogic.cyclePlaybackSpeed(1.5f))
        assertEquals(0.75f, PlayerPlaybackLogic.cyclePlaybackSpeed(2.0f))
        assertEquals(1.0f, PlayerPlaybackLogic.cyclePlaybackSpeed(1.11f))
    }

    @Test
    fun buildEpisodeProgressLabelShowsCurrentIndex() {
        assertEquals("暂无剧集", PlayerPlaybackLogic.buildEpisodeProgressLabel(0, -1))
        assertEquals("共 24 集 · 当前第 6 集", PlayerPlaybackLogic.buildEpisodeProgressLabel(24, 5))
        assertEquals("共 12 集", PlayerPlaybackLogic.buildEpisodeProgressLabel(12, -1))
    }
}

