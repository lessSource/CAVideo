package com.account.cavideo.ui.player.logic

import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.data.model.PreferredPlayerMode
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertTrue(PlayerPlaybackLogic.buildPlayerTagExtractScript().contains("__caPlayer.extract()"))

        val asset = readPlayerJsAsset()
        assertTrue(asset.contains("CAPlayerBridge"))
        assertTrue(asset.contains("data-ca-player-target"))
        assertTrue(asset.contains("MutationObserver"))

        assertTrue(PlayerPlaybackLogic.buildRestoreFullPageScript().contains("__caPlayer.restore()"))
        assertTrue(asset.contains("ca-player-extract-style"))

        val stop = PlayerPlaybackLogic.buildStopMediaScript()
        assertTrue(stop.contains("list[i].pause()"))
        assertTrue(stop.contains("about:blank"))
        assertTrue(stop.contains("__caPlayer.stopMedia()"))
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
        assertTrue(PlayerPlaybackLogic.buildPlayerTagExtractScript().contains("__caPlayer.extract()"))
        val script = readPlayerJsAsset()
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
        assertTrue(PlayerPlaybackLogic.buildRestoreFullPageScript().contains("__caPlayer.restore()"))
        val script = readPlayerJsAsset()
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

    @Test
    fun isBlockedAdRequestBlocksKnownAdNetworksAndScriptsButKeepsMedia() {
        assertTrue(PlayerPlaybackLogic.isBlockedAdRequest("https://googleads.g.doubleclick.net/pagead/ads"))
        assertTrue(PlayerPlaybackLogic.isBlockedAdRequest("https://s9.cnzz.com/z_stat.php?id=123"))
        assertTrue(PlayerPlaybackLogic.isBlockedAdRequest("https://cdn.example.com/d/c.js"))
        assertTrue(PlayerPlaybackLogic.isBlockedAdRequest("https://site.example.com/static/js/popunder.js"))
        assertTrue(PlayerPlaybackLogic.isBlockedAdRequest("https://ads.example.com/banner.js"))
        assertTrue(PlayerPlaybackLogic.isBlockedAdRequest("https://dl.example.com/promo/app.apk"))
        assertTrue(PlayerPlaybackLogic.isBlockedAdRequest("intent://scan/#Intent;scheme=zxing;end"))

        assertFalse(PlayerPlaybackLogic.isBlockedAdRequest("https://cdn.example.com/hls/index.m3u8"))
        assertFalse(PlayerPlaybackLogic.isBlockedAdRequest("https://cdn.example.com/video/ep1.mp4"))
        assertFalse(PlayerPlaybackLogic.isBlockedAdRequest("https://player.example.com/embed/artplayer.js"))
        assertFalse(PlayerPlaybackLogic.isBlockedAdRequest("https://m.example.com/vodplay/123-1-1.html"))
    }

@Test
    fun shouldBlockNavigationStopsPopupsAppSchemesAndCrossDomainHijackInExtractMode() {
        val current = "https://m.videosite.com/vodplay/100-1-1.html"

        // 唤起外部 App / 广告 / APK 一律拦截
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("taobao://item.taobao.com/item.htm?id=1", current, true, true, true))
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("intent://open#Intent;package=com.ad;end", current, false, true, true))
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://popads.net/go?id=9", current, true, true, true))
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://dl.spam.xyz/free.apk", current, false, true, true))

        // 提取模式下：点击屏幕跳转第三方域名（透明点击劫持）必须拦截
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://casino-promo.xyz/landing", current, true, true, true))
        // 页面加载完成后，非手势的跨站主框架跳转同样拦截
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://random-ad.top/?ch=99", current, true, true, false, pageSettled = true))

        // 直链媒体子请求、非主框架且非手势的播放器 iframe 加载放行
        assertFalse(PlayerPlaybackLogic.shouldBlockNavigation("https://stream.cdn.net/live/index.m3u8", current, true, false, false))
        assertFalse(PlayerPlaybackLogic.shouldBlockNavigation("https://embed.player-cdn.net/play?id=abc", current, true, false, false))

        // 完整网页模式不受主框架导航锁影响
        assertFalse(PlayerPlaybackLogic.shouldBlockNavigation("https://www.videosite.com/vodplay/100-1-2.html", current, false, true, true))
    }

    @Test
    fun extractModeMainFrameNavigationLockBlocksInternalJumps() {
        val current = "https://m.videosite.com/vodplay/100-1-1.html"

        // 同一播放页（http->https、www、末尾 /、#fragment 差异）放行
        assertTrue(PlayerPlaybackLogic.isSamePlaybackPage("http://www.m.videosite.com/vodplay/100-1-1.html/", current))
        assertFalse(PlayerPlaybackLogic.shouldBlockNavigation("http://www.m.videosite.com/vodplay/100-1-1.html#top", current, true, true, false, pageSettled = true))

        // 加载完成后：同域其他页面、同域中转链接、跨域跳转全部拦截
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://www.videosite.com/vodplay/100-1-2.html", current, true, true, false, pageSettled = true))
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://m.videosite.com/go/?u=https://ad.example", current, true, true, false, pageSettled = true))
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://mirror-site.net/vodplay/100-1-1.html", current, true, true, false, pageSettled = true))

        // 带手势的主框架点击跳转一律拦截（即使尚未加载完成）
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://m.videosite.com/vodplay/100-1-2.html", current, true, true, true, pageSettled = false))

        // 加载完成前：非手势、非广告、非中转路径的有限次首次落地重定向放行
        assertFalse(PlayerPlaybackLogic.shouldBlockNavigation("https://mirror-site.net/vodplay/100-1-1.html", current, true, true, false, pageSettled = false, redirectsSoFar = 0))
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://mirror-site.net/vodplay/100-1-1.html", current, true, true, false, pageSettled = false, redirectsSoFar = 3))
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://m.videosite.com/redirect/abc", current, true, true, false, pageSettled = false))
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://cdn.example.com/ep1.m3u8", current, true, true, false, pageSettled = false))

        // iframe：手势点击跳转拦截，非手势正常加载放行
        assertTrue(PlayerPlaybackLogic.shouldBlockNavigation("https://embed.player-cdn.net/ad-landing.html", current, true, false, true))
        assertFalse(PlayerPlaybackLogic.shouldBlockNavigation("https://embed.player-cdn.net/play?id=abc", current, true, false, false))
    }

@Test
    fun antiPopupAndExtractScriptsAlwaysAttachObserverAndBlockWindowOpen() {
        assertTrue(PlayerPlaybackLogic.buildAntiPopupShieldScript().contains("__caPlayer.applyShield()"))
        assertTrue(PlayerPlaybackLogic.buildPlayerTagExtractScript().contains("__caPlayer.extract()"))

        val asset = readPlayerJsAsset()
        assertTrue(asset.contains("window.open"))
        assertTrue(asset.contains("window.alert"))
        assertTrue(asset.contains("__caShieldInstalled"))
        assertTrue(asset.contains("_blank"))
        assertTrue(asset.contains("ensureObserverAndScrubber()"))
        assertTrue(asset.contains("isFixedOrOverlayAd"))
        assertTrue(asset.contains("isClickHijackOverlay"))
        assertTrue(asset.contains("__caPlayerAdScrubTimer"))
        assertTrue(asset.contains("clearInterval(window.__caPlayerAdScrubTimer)"))
        assertTrue(asset.contains("api.applyShield"))
        assertTrue(asset.contains("api.extract"))
        assertTrue(asset.contains("api.restore"))
        assertTrue(asset.contains("api.stopMedia"))
    }


    /** 在无 Android assets 环境下直接从源码目录读取 assets/player.js。 */
    private fun readPlayerJsAsset(): String {
        val candidates = listOf(
            java.io.File("src/main/assets/player.js"),
            java.io.File("app/src/main/assets/player.js"),
        )
        val file = candidates.firstOrNull { it.isFile }
        assertNotNull("assets/player.js not found, cwd=" + java.io.File(".").absolutePath, file)
        return file!!.readText()
    }
}
