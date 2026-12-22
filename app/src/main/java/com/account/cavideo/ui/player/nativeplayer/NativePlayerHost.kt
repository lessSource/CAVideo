package com.account.cavideo.ui.player.nativeplayer

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.account.cavideo.data.model.VideoItem
import com.shuyu.gsyvideoplayer.GSYVideoManager
import kotlinx.coroutines.delay

internal fun releaseGsyPlayer(
    gsy: CAVideoGsyPlayer?,
    videoItem: VideoItem,
    playUrl: String,
    episodeName: String,
    onProgressReport: (VideoItem, String, String, Long, Long) -> Unit,
) {
    if (gsy != null) {
        val dur = runCatching { gsy.duration.toLong() }.getOrDefault(0L)
        val pos = runCatching { gsy.currentPositionWhenPlaying.toLong() }.getOrDefault(0L)
        if (dur > 0L) {
            onProgressReport(videoItem, playUrl, episodeName, pos, dur)
        }
        runCatching { gsy.onVideoPause() }
        runCatching { gsy.release() }
    }
    runCatching { GSYVideoManager.releaseAllVideos() }
}

@Composable
internal fun NativePlayerHost(
    videoItem: VideoItem,
    effectiveUrl: String,
    referer: String,
    userAgent: String,
    activeEpisodeName: String,
    initialResumeMs: Long,
    playbackSpeed: Float,
    isLandscape: Boolean,
    canNext: Boolean,
    activeGsyPlayer: CAVideoGsyPlayer?,
    onPlayerChanged: (CAVideoGsyPlayer?) -> Unit,
    onBackClick: () -> Unit,
    onMiniWindowClick: () -> Unit,
    onNextEpisodeClick: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onToggleFullscreenClick: () -> Unit,
    onProgressReport: (VideoItem, String, String, Long, Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(playbackSpeed, activeGsyPlayer) {
        activeGsyPlayer?.applySpeed(playbackSpeed)
    }

    LaunchedEffect(activeGsyPlayer, videoItem.id, effectiveUrl, activeEpisodeName) {
        while (true) {
            delay(5000L)
            val gsy = activeGsyPlayer ?: continue
            val dur = runCatching { gsy.duration.toLong() }.getOrDefault(0L)
            val pos = runCatching { gsy.currentPositionWhenPlaying.toLong() }.getOrDefault(0L)
            if (dur > 0L) {
                onProgressReport(videoItem, effectiveUrl, activeEpisodeName, pos, dur)
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            CAVideoGsyPlayer(ctx).also { player ->
                onPlayerChanged(player)
            }
        },
        update = { gsy ->
            if (activeGsyPlayer !== gsy) {
                onPlayerChanged(gsy)
            }
            gsy.onBackClick = onBackClick
            gsy.onMiniWindowClick = onMiniWindowClick
            gsy.onNextEpisodeClick = onNextEpisodeClick
            gsy.onSpeedChange = onSpeedChange
            gsy.onToggleFullscreenClick = onToggleFullscreenClick
            gsy.setLandscapeUi(isLandscape)
            gsy.bindEpisodeMeta(
                title = videoItem.name,
                episodeName = activeEpisodeName,
                canNext = canNext,
            )
            gsy.loadSource(
                url = effectiveUrl,
                title = videoItem.name,
                userAgent = userAgent,
                referer = referer,
                resumePositionMs = initialResumeMs,
                speed = playbackSpeed,
            )
        },
        onRelease = { gsy ->
            runCatching { gsy.onVideoPause() }
            runCatching { gsy.release() }
            if (activeGsyPlayer === gsy) {
                onPlayerChanged(null)
            }
        },
        modifier = modifier.fillMaxSize(),
    )
}
