package com.account.cavideo.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.ui.player.components.PlayerModeAndActionToolbar
import com.account.cavideo.ui.player.components.PlayerSourceAndEpisodeCard
import com.account.cavideo.ui.player.components.PlayerVideoInfoSection
import com.account.cavideo.ui.player.components.ResolvingPlayerPageBadge
import com.account.cavideo.ui.player.components.SniffedMediaBanner
import com.account.cavideo.ui.player.components.WebModeViewportOverlay
import com.account.cavideo.ui.player.logic.PlaybackMode
import com.account.cavideo.ui.player.logic.PlayerPlaybackLogic
import com.account.cavideo.ui.player.nativeplayer.CAVideoGsyPlayer
import com.account.cavideo.ui.player.nativeplayer.NativePlayerHost
import com.account.cavideo.ui.player.nativeplayer.releaseGsyPlayer
import com.account.cavideo.ui.player.webview.WebViewPlayerWithExtractor
import com.account.cavideo.ui.player.webview.destroyWebViewSafely
import com.account.cavideo.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onEnterMiniPlayer: () -> Unit = onBack,
) {
    val request by viewModel.playerRequest.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    val hostView = LocalView.current
    val configuration = LocalConfiguration.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val req = request ?: run {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("暂无播放任务", color = Color.White)
                Button(onClick = onBack) { Text("返回") }
            }
        }
        return
    }

    val activeEpisodeName = req.episodeName.ifBlank { "正片" }
    val sniffedUrls = remember(req.playUrl, req.pageUrl) { mutableStateListOf<String>() }

    var playbackMode by remember(req.playUrl, settings.preferredPlayerMode) {
        mutableStateOf(PlayerPlaybackLogic.decideInitialMode(req.playUrl, settings.preferredPlayerMode))
    }
    var extractDetail by remember(req.playUrl, req.pageUrl) { mutableStateOf<String?>(null) }
    var webReloadToken by remember { mutableIntStateOf(0) }

    var isFullscreen by remember { mutableStateOf(false) }
    val isLandscape = isFullscreen || configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var showLandscapeOverlay by remember(isLandscape) { mutableStateOf(true) }
    var playbackSpeed by remember { mutableFloatStateOf(settings.defaultPlaybackSpeed) }
    var reverseEpisodes by remember { mutableStateOf(false) }
    var expandDesc by remember { mutableStateOf(false) }

    var activeWebView by remember { mutableStateOf<WebView?>(null) }
    var activeGsyPlayer by remember { mutableStateOf<CAVideoGsyPlayer?>(null) }

    val effectiveUrl = remember(playbackMode, req.playUrl, req.pageUrl, req.videoItem.url, sniffedUrls.firstOrNull()) {
        PlayerPlaybackLogic.resolveUrlForMode(
            mode = playbackMode,
            playUrl = req.playUrl,
            pageUrl = req.pageUrl,
            fallbackVideoUrl = req.videoItem.url,
            sniffedDirectUrl = sniffedUrls.firstOrNull(),
        )
    }

    val statusText = remember(activeEpisodeName, playbackMode, req.isResolvingPlayerPage, extractDetail) {
        PlayerPlaybackLogic.buildStatusText(
            episodeName = activeEpisodeName,
            mode = playbackMode,
            isResolvingPlayerPage = req.isResolvingPlayerPage,
            extractDetail = extractDetail,
        )
    }

    val releaseGsyPlayerSafely: () -> Unit = {
        val gsy = activeGsyPlayer
        activeGsyPlayer = null
        releaseGsyPlayer(
            gsy = gsy,
            videoItem = req.videoItem,
            playUrl = effectiveUrl,
            episodeName = activeEpisodeName,
            onProgressReport = viewModel::updatePlayerProgress,
        )
    }

    LaunchedEffect(playbackMode) {
        if (playbackMode != PlaybackMode.NATIVE) {
            releaseGsyPlayerSafely()
            viewModel.releaseNativePlayer()
        }
    }

    LaunchedEffect(isLandscape, showLandscapeOverlay) {
        if (isLandscape && showLandscapeOverlay) {
            delay(4000L)
            showLandscapeOverlay = false
        }
    }

    DisposableEffect(isFullscreen) {
        activity?.requestedOrientation = if (isFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(isLandscape, activity, hostView) {
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, hostView) else null
        if (controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isLandscape) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val handleDirectExit: () -> Unit = {
        releaseGsyPlayerSafely()
        activeWebView?.let { wv ->
            destroyWebViewSafely(wv)
            activeWebView = null
        }
        viewModel.stopAndClosePlayer()
        onBack()
    }

    val handleMiniWindow: () -> Unit = {
        if (playbackMode == PlaybackMode.NATIVE) {
            val gsyPos = runCatching {
                activeGsyPlayer?.currentPositionWhenPlaying?.toLong() ?: 0L
            }.getOrDefault(0L).coerceAtLeast(0L)
            releaseGsyPlayerSafely()
            viewModel.acquireNativePlayer(
                url = effectiveUrl,
                userAgent = settings.customUserAgent,
                resumePositionMs = gsyPos,
                speed = playbackSpeed,
            )
            isFullscreen = false
            if (viewModel.enterMiniPlayer()) {
                onEnterMiniPlayer()
            } else {
                viewModel.showToast("当前播放尚未就绪，无法切入小窗")
            }
        } else if (sniffedUrls.isNotEmpty()) {
            val direct = sniffedUrls.first()
            activeWebView?.let { wv ->
                destroyWebViewSafely(wv)
                activeWebView = null
            }
            viewModel.acquireNativePlayer(
                url = direct,
                userAgent = settings.customUserAgent,
                speed = playbackSpeed,
            )
            playbackMode = PlaybackMode.NATIVE
            isFullscreen = false
            if (viewModel.enterMiniPlayer()) {
                onEnterMiniPlayer()
            }
        } else if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val entered = runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                activity.enterPictureInPictureMode(params)
            }.getOrDefault(false)
            if (!entered) {
                viewModel.showToast("当前设备不支持网页模式系统画中画，请切换原生播放后使用小窗")
            }
        } else {
            viewModel.showToast("网页模式需嗅探到直链或切换原生播放后使用小窗")
        }
    }

    BackHandler {
        if (activeGsyPlayer?.unlockIfLocked() == true) {
            return@BackHandler
        }
        if (isFullscreen) {
            isFullscreen = false
        } else {
            handleDirectExit()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val inSystemPip = activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode
                if (!inSystemPip && !viewModel.isMiniPlayerActive.value) {
                    runCatching { activeGsyPlayer?.onVideoPause() }
                    viewModel.activeExoPlayer.value?.pause()
                    activeWebView?.onPause()
                }
            } else if (event == Lifecycle.Event.ON_START) {
                runCatching { activeGsyPlayer?.onVideoResume(false) }
                activeWebView?.onResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            releaseGsyPlayerSafely()
            activeWebView?.let { wv ->
                destroyWebViewSafely(wv)
                activeWebView = null
            }
            if (!viewModel.isMiniPlayerActive.value) {
                viewModel.stopAndClosePlayer()
            }
        }
    }

    val playSources = remember(req.playerPage?.sources, req.episodes) {
        val parsed = req.playerPage?.sources.orEmpty().filter { it.episodes.isNotEmpty() }
        if (parsed.isNotEmpty()) {
            parsed
        } else if (req.episodes.isNotEmpty()) {
            req.episodes.groupBy { it.lineName.ifBlank { "默认线路" } }
                .map { (name, eps) -> PlaySource(name = name, episodes = eps) }
        } else {
            emptyList()
        }
    }

    val canPrev = viewModel.canPlayPreviousEpisode()
    val canNext = viewModel.canPlayNextEpisode()

    // ==================== 播放页统一布局（横竖屏共用同一棵组合树） ====================
    // 视频视口始终挂在同一个 Column 的同一个槽位，横竖屏切换时只改变尺寸修饰符，
    // 不销毁重建 CAVideoGsyPlayer / WebView，从而保持播放进度、不重新加载。
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isLandscape) Color.Black else MaterialTheme.colorScheme.background),
    ) {
        Box(
            modifier = if (isLandscape) {
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            } else {
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .statusBarsPadding()
            },
        ) {
            Box(
                modifier = if (isLandscape) {
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black)
                },
            ) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    if (playbackMode == PlaybackMode.NATIVE) {
                        val initialResumeMs = remember(effectiveUrl, req.playUrl) {
                            val miniPos = viewModel.consumeMiniPlayerResumePosition(effectiveUrl)
                            when {
                                miniPos > 0L -> miniPos
                                req.resumePositionMs > 0L && effectiveUrl == req.playUrl -> req.resumePositionMs
                                else -> 0L
                            }
                        }
                        NativePlayerHost(
                            videoItem = req.videoItem,
                            effectiveUrl = effectiveUrl,
                            referer = req.pageUrl,
                            userAgent = settings.customUserAgent,
                            activeEpisodeName = activeEpisodeName,
                            initialResumeMs = initialResumeMs,
                            playbackSpeed = playbackSpeed,
                            isLandscape = isLandscape,
                            canNext = canNext,
                            activeGsyPlayer = activeGsyPlayer,
                            onPlayerChanged = { activeGsyPlayer = it },
                            onBackClick = {
                                if (isLandscape && isFullscreen) isFullscreen = false else handleDirectExit()
                            },
                            onMiniWindowClick = handleMiniWindow,
                            onNextEpisodeClick = { viewModel.playNextEpisode() },
                            onSpeedChange = { playbackSpeed = it },
                            onToggleFullscreenClick = { isFullscreen = !isLandscape },
                            onProgressReport = viewModel::updatePlayerProgress,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        WebViewPlayerWithExtractor(
                            url = effectiveUrl,
                            userAgent = settings.customUserAgent,
                            extractPlayerTag = playbackMode == PlaybackMode.WEB_EXTRACT,
                            reloadToken = webReloadToken,
                            onWebViewBound = { activeWebView = it },
                            onExtractStatus = { _, detail ->
                                if (detail.isNotBlank()) extractDetail = detail
                            },
                            onSniffedMedia = { found ->
                                if (found !in sniffedUrls) {
                                    sniffedUrls.add(0, found)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (sniffedUrls.isNotEmpty()) {
                            SniffedMediaBanner(
                                count = sniffedUrls.size,
                                onSwitchNative = { playbackMode = PlaybackMode.NATIVE },
                            )
                        }
                    }

                    if (req.isResolvingPlayerPage) {
                        ResolvingPlayerPageBadge(isLandscape = isLandscape)
                    }
                }

                WebModeViewportOverlay(
                    title = req.videoItem.name,
                    statusText = statusText,
                    isLandscape = isLandscape,
                    showLandscapeOverlay = showLandscapeOverlay,
                    playbackMode = playbackMode,
                    canPrev = canPrev,
                    canNext = canNext,
                    onShowLandscapeOverlay = { showLandscapeOverlay = true },
                    onBackClick = {
                        if (isLandscape && isFullscreen) isFullscreen = false else handleDirectExit()
                    },
                    onPrevClick = { viewModel.playPreviousEpisode() },
                    onNextClick = { viewModel.playNextEpisode() },
                    onCycleMode = {
                        playbackMode = when (playbackMode) {
                            PlaybackMode.NATIVE -> PlaybackMode.WEB_EXTRACT
                            PlaybackMode.WEB_EXTRACT -> PlaybackMode.WEB_FULL
                            PlaybackMode.WEB_FULL -> PlaybackMode.NATIVE
                        }
                    },
                    onMiniWindowClick = handleMiniWindow,
                    onToggleFullscreen = { isFullscreen = it },
                )
            }
        }

        if (!isLandscape) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "player_video_info") {
                    val desc = (req.playerPage?.desc?.takeIf { it.isNotBlank() } ?: req.videoItem.desc).trim()
                    PlayerVideoInfoSection(
                        videoItem = req.videoItem,
                        activeEpisodeName = activeEpisodeName,
                        playbackMode = playbackMode,
                        desc = desc,
                        expandDesc = expandDesc,
                        onToggleExpandDesc = { expandDesc = !expandDesc },
                    )
                }

                item(key = "player_mode_controls") {
                    PlayerModeAndActionToolbar(
                        playbackMode = playbackMode,
                        playbackSpeed = playbackSpeed,
                        canPrev = canPrev,
                        canNext = canNext,
                        onSelectMode = { playbackMode = it },
                        onReloadWeb = { webReloadToken++ },
                        onPrevEpisode = { viewModel.playPreviousEpisode() },
                        onNextEpisode = { viewModel.playNextEpisode() },
                        onSelectSpeed = { playbackSpeed = it },
                        onMiniWindow = handleMiniWindow,
                        onDirectExit = handleDirectExit,
                    )
                }

                if (playSources.isNotEmpty()) {
                    item(key = "player_sources_episodes") {
                        PlayerSourceAndEpisodeCard(
                            sources = playSources,
                            currentUrl = req.pageUrl.ifBlank { req.playUrl },
                            currentEpisodeName = activeEpisodeName,
                            currentIndex = req.currentEpisodeIndex,
                            episodes = req.episodes,
                            reverseEpisodes = reverseEpisodes,
                            onToggleReverse = { reverseEpisodes = !reverseEpisodes },
                            onSelectEpisode = { ep, idx ->
                                viewModel.switchPlayerToPage(ep.url, ep.name, if (idx >= 0) idx else -1)
                            },
                        )
                    }
                }
            }
        }
    }
}
