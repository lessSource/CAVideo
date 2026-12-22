package com.account.cavideo.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLabel
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.account.cavideo.data.engine.RuleMapper
import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.ui.components.StatusPill
import com.account.cavideo.ui.player.PlaybackMode
import com.account.cavideo.ui.player.PlayerPlaybackLogic
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.mutableLongStateOf
import androidx.media3.common.Player

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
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
    var showSpeedMenu by remember { mutableStateOf(false) }
    var reverseEpisodes by remember { mutableStateOf(false) }
    var expandDesc by remember { mutableStateOf(false) }

    // 跟踪当前 WebView 实例，确保退出或切模式时可同步立即销毁
    var activeWebView by remember { mutableStateOf<WebView?>(null) }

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

    // 切离原生模式时立即释放 ExoPlayer，防止原生与网页双声道重叠
    LaunchedEffect(playbackMode) {
        if (playbackMode != PlaybackMode.NATIVE) {
            viewModel.releaseNativePlayer()
        }
    }

    // 横屏浮层自动隐藏
    LaunchedEffect(isLandscape, showLandscapeOverlay) {
        if (isLandscape && showLandscapeOverlay) {
            delay(4000L)
            showLandscapeOverlay = false
        }
    }

    // 屏幕方向控制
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

    // 横屏/全屏沉浸式隐藏系统栏，退出时恢复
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

    // 直接退出并彻底销毁播放器（WebView + ExoPlayer）
    val handleDirectExit: () -> Unit = {
        activeWebView?.let { wv ->
            destroyWebViewSafely(wv)
            activeWebView = null
        }
        viewModel.stopAndClosePlayer()
        onBack()
    }

    // 切入小窗播放：原生模式走应用内可拖动悬浮小窗；网页模式若有嗅探直链则转原生小窗，否则尝试系统画中画
    val handleMiniWindow: () -> Unit = {
        if (playbackMode == PlaybackMode.NATIVE) {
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

    // 系统返回键：全屏时先退全屏，否则直接退出并销毁播放器
    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            handleDirectExit()
        }
    }

    // 退到后台（非系统 PiP 且非应用内小窗）时暂停媒体；离开页面且未进小窗时兜底销毁
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val inSystemPip = activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode
                if (!inSystemPip && !viewModel.isMiniPlayerActive.value) {
                    viewModel.activeExoPlayer.value?.pause()
                    activeWebView?.onPause()
                }
            } else if (event == Lifecycle.Event.ON_START) {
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
            activeWebView?.let { wv ->
                destroyWebViewSafely(wv)
                activeWebView = null
            }
            if (!viewModel.isMiniPlayerActive.value) {
                viewModel.stopAndClosePlayer()
            }
        }
    }

    // 准备播放源列表（优先播放页规则解析出的 sources，其次回退 req.episodes）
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

    val videoSurface: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            modifier = boxModifier.background(Color.Black),
        ) {
            if (playbackMode == PlaybackMode.NATIVE) {
                val exoPlayer = remember(effectiveUrl, settings.customUserAgent) {
                    val resume = if (req.resumePositionMs > 0L && effectiveUrl == req.playUrl) req.resumePositionMs else 0L
                    viewModel.acquireNativePlayer(
                        url = effectiveUrl,
                        userAgent = settings.customUserAgent,
                        resumePositionMs = resume,
                        speed = playbackSpeed,
                    )
                }

                LaunchedEffect(playbackSpeed, exoPlayer) {
                    viewModel.setNativePlaybackSpeed(playbackSpeed)
                }

                LaunchedEffect(exoPlayer, req.videoItem.id, effectiveUrl, activeEpisodeName) {
                    while (true) {
                        delay(5000L)
                        val dur = exoPlayer.duration
                        val pos = exoPlayer.currentPosition
                        if (dur > 0L) {
                            viewModel.updatePlayerProgress(
                                item = req.videoItem,
                                playUrl = effectiveUrl,
                                episodeName = activeEpisodeName,
                                positionMs = pos,
                                durationMs = dur,
                            )
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            keepScreenOn = true
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                    },
                    onRelease = { view ->
                        view.player = null
                    },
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
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xEE141923),
                        shadowElevation = 8.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "已嗅探到 ${sniffedUrls.size} 个直链",
                                style = MaterialTheme.typography.labelMedium,
                                color = AccentEmerald,
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = AccentIndigo,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { playbackMode = PlaybackMode.NATIVE },
                            ) {
                                Text(
                                    text = "切换原生播放",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (req.isResolvingPlayerPage) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (isLandscape) 52.dp else 44.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xCC0D1117),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = AccentIndigo,
                        )
                        Text(
                            text = "正在解析播放页直链…",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }

    if (isLandscape) {
        // ==================== 横屏 / 全屏沉浸式布局 ====================
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            videoSurface(Modifier.fillMaxSize())

            // 浮层隐藏时，在右上角安全区保留一个轻量呼出按钮，避免遮挡画面且随时可呼出控制栏
            if (!showLandscapeOverlay) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .displayCutoutPadding()
                        .padding(top = 12.dp, end = 14.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { showLandscapeOverlay = true },
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Black.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "显示控制栏",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "控制",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                }
            }

            // 横屏顶部浮层控制栏（避让刘海屏/挖孔，不挤压视频、不与底部进度条重叠）
            AnimatedVisibility(
                visible = showLandscapeOverlay,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.82f),
                                1f to Color.Transparent,
                            )
                        )
                        .displayCutoutPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = {
                            if (isFullscreen) isFullscreen = false else handleDirectExit()
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "退出全屏", tint = Color.White)
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = req.videoItem.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (canPrev) {
                        IconButton(onClick = { viewModel.playPreviousEpisode() }) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一集", tint = Color.White)
                        }
                    }
                    if (canNext) {
                        IconButton(onClick = { viewModel.playNextEpisode() }) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "下一集", tint = Color.White)
                        }
                    }

                    if (playbackMode == PlaybackMode.NATIVE) {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showSpeedMenu = true },
                            ) {
                                Text(
                                    text = "${playbackSpeed}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                )
                            }
                            SpeedDropdownMenu(
                                expanded = showSpeedMenu,
                                currentSpeed = playbackSpeed,
                                onDismiss = { showSpeedMenu = false },
                                onSelect = {
                                    playbackSpeed = it
                                    showSpeedMenu = false
                                },
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }

                    // 横屏快速切换播放方式
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AccentIndigo.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                playbackMode = when (playbackMode) {
                                    PlaybackMode.NATIVE -> PlaybackMode.WEB_EXTRACT
                                    PlaybackMode.WEB_EXTRACT -> PlaybackMode.WEB_FULL
                                    PlaybackMode.WEB_FULL -> PlaybackMode.NATIVE
                                }
                            },
                    ) {
                        Text(
                            text = playbackMode.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }

                    IconButton(onClick = handleMiniWindow) {
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "小窗播放", tint = Color.White)
                    }

                    IconButton(onClick = { isFullscreen = false }) {
                        Icon(Icons.Rounded.FullscreenExit, contentDescription = "退出全屏", tint = Color.White)
                    }
                }
            }
        }
        return
    }

    // ==================== 竖屏现代播放页布局 ====================
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // 顶部状态栏纯黑安全区 + 16:9 沉浸播放区
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .statusBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black),
            ) {
                videoSurface(Modifier.fillMaxSize())

                // 顶部叠加半透明工具栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.78f),
                                1f to Color.Transparent,
                            )
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = handleDirectExit) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "退出播放",
                            tint = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = req.videoItem.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = handleMiniWindow) {
                        Icon(
                            Icons.Rounded.PictureInPictureAlt,
                            contentDescription = "小窗播放",
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = { isFullscreen = true }) {
                        Icon(
                            Icons.Rounded.Fullscreen,
                            contentDescription = "全屏播放",
                            tint = Color.White,
                        )
                    }
                }
            }
        }

        // 下方现代卡片式控制与选集区
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. 播放方式切换 & 快捷操作卡片
            item(key = "player_mode_controls") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "播放方式",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (playbackMode != PlaybackMode.NATIVE) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { webReloadToken++ }
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "刷新网页",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "刷新",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }

                        // 三模式分段切换条
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ModeSegmentChip(
                                label = PlaybackMode.NATIVE.label,
                                icon = Icons.Rounded.PlayCircle,
                                selected = playbackMode == PlaybackMode.NATIVE,
                                onClick = { playbackMode = PlaybackMode.NATIVE },
                                modifier = Modifier.weight(1f),
                            )
                            ModeSegmentChip(
                                label = PlaybackMode.WEB_EXTRACT.label,
                                icon = Icons.Rounded.VideoLabel,
                                selected = playbackMode == PlaybackMode.WEB_EXTRACT,
                                onClick = { playbackMode = PlaybackMode.WEB_EXTRACT },
                                modifier = Modifier.weight(1f),
                            )
                            ModeSegmentChip(
                                label = PlaybackMode.WEB_FULL.label,
                                icon = Icons.Rounded.Language,
                                selected = playbackMode == PlaybackMode.WEB_FULL,
                                onClick = { playbackMode = PlaybackMode.WEB_FULL },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // 快捷控制行：上一集 / 下一集 / 倍速 / 小窗 / 退出播放
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            QuickActionChip(
                                icon = Icons.Rounded.SkipPrevious,
                                label = "上一集",
                                enabled = canPrev,
                                onClick = { viewModel.playPreviousEpisode() },
                            )
                            QuickActionChip(
                                icon = Icons.Rounded.SkipNext,
                                label = "下一集",
                                enabled = canNext,
                                onClick = { viewModel.playNextEpisode() },
                            )
                            if (playbackMode == PlaybackMode.NATIVE) {
                                Box {
                                    QuickActionChip(
                                        icon = Icons.Rounded.Speed,
                                        label = "${playbackSpeed}x 倍速",
                                        enabled = true,
                                        onClick = { showSpeedMenu = true },
                                    )
                                    SpeedDropdownMenu(
                                        expanded = showSpeedMenu,
                                        currentSpeed = playbackSpeed,
                                        onDismiss = { showSpeedMenu = false },
                                        onSelect = {
                                            playbackSpeed = it
                                            showSpeedMenu = false
                                        },
                                    )
                                }
                            }
                            QuickActionChip(
                                icon = Icons.Rounded.PictureInPictureAlt,
                                label = "小窗播放",
                                enabled = true,
                                accent = AccentIndigo,
                                onClick = handleMiniWindow,
                            )
                            QuickActionChip(
                                icon = Icons.Rounded.Close,
                                label = "退出播放",
                                enabled = true,
                                accent = AccentRose,
                                onClick = handleDirectExit,
                            )
                        }
                    }
                }
            }

            // 2. 播放源与选集卡片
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

            // 3. 影片简介卡片
            item(key = "player_video_info") {
                val desc = req.playerPage?.desc?.takeIf { it.isNotBlank() } ?: req.videoItem.desc
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = req.videoItem.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusPill(
                                text = activeEpisodeName,
                                backgroundColor = AccentIndigo.copy(alpha = 0.16f),
                                textColor = AccentIndigo,
                            )
                            if (req.videoItem.groupLabel.isNotBlank()) {
                                StatusPill(text = req.videoItem.groupLabel)
                            }
                            if (req.videoItem.displayBadge.isNotBlank()) {
                                StatusPill(
                                    text = req.videoItem.displayBadge,
                                    backgroundColor = AccentRose.copy(alpha = 0.16f),
                                    textColor = AccentRose,
                                )
                            }
                            if (req.videoItem.date.isNotBlank()) {
                                StatusPill(
                                    text = req.videoItem.date,
                                    backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (desc.isNotBlank()) {
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (expandDesc) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { expandDesc = !expandDesc },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSegmentChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) AccentIndigo else Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QuickActionChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    accent: Color? = null,
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        accent != null -> accent
        else -> MaterialTheme.colorScheme.onSurface
    }
    val bgColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        accent != null -> accent.copy(alpha = 0.13f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(15.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SpeedDropdownMenu(
    expanded: Boolean,
    currentSpeed: Float,
    onDismiss: () -> Unit,
    onSelect: (Float) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
            DropdownMenuItem(
                text = { Text("${spd}x${if (spd == currentSpeed) " ✓" else ""}") },
                onClick = { onSelect(spd) },
            )
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerSourceAndEpisodeCard(
    sources: List<PlaySource>,
    currentUrl: String,
    currentEpisodeName: String,
    currentIndex: Int,
    episodes: List<EpisodeItem>,
    reverseEpisodes: Boolean,
    onToggleReverse: () -> Unit,
    onSelectEpisode: (EpisodeItem, Int) -> Unit,
) {
    val resolvedActive = remember(sources, currentUrl, currentEpisodeName, episodes, currentIndex) {
        PlayerPlaybackLogic.resolveActiveSourceAndEpisode(
            sources = sources,
            currentUrl = currentUrl,
            currentEpisodeName = currentEpisodeName,
            flatEpisodes = episodes,
            currentFlatIndex = currentIndex,
        )
    }
    val resolvedSourceIdx = resolvedActive.first.coerceIn(0, sources.lastIndex)
    val resolvedEpisodeIdxInSource = resolvedActive.second
    var selectedSource by remember(sources, currentUrl, resolvedSourceIdx) { mutableIntStateOf(resolvedSourceIdx) }
    val safeSource = selectedSource.coerceIn(0, sources.lastIndex)
    val sourceEpisodes = sources[safeSource].episodes
    val activeEpisodes = remember(sourceEpisodes, reverseEpisodes) {
        val indexed = sourceEpisodes.mapIndexed { origIdx, ep -> origIdx to ep }
        if (reverseEpisodes) indexed.reversed() else indexed
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(15.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(AccentIndigo),
                    )
                    Text(
                        text = "选集",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${activeEpisodes.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (activeEpisodes.size > 1) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleReverse)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            Icons.Rounded.SwapVert,
                            contentDescription = "倒序",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = if (reverseEpisodes) "正序" else "倒序",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (sources.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sources.forEachIndexed { idx, src ->
                        val selected = idx == safeSource
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedSource = idx },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) AccentIndigo else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        ) {
                            Text(
                                text = src.name.ifBlank { "播放源${idx + 1}" },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                activeEpisodes.forEach { (origIdx, ep) ->
                    val active = safeSource == resolvedSourceIdx && origIdx == resolvedEpisodeIdxInSource
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (active) 1.5.dp else 0.8.dp,
                                color = if (active) AccentEmerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable(enabled = ep.url.isNotBlank()) {
                                val flatIndex = PlayerPlaybackLogic.resolveCurrentEpisodeIndex(
                                    episodes = episodes,
                                    pageUrl = ep.url,
                                    episodeName = ep.name,
                                )
                                onSelectEpisode(ep, if (flatIndex >= 0) flatIndex else origIdx)
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) AccentEmerald.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    ) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = ep.name.ifBlank { "第${origIdx + 1}集" },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) AccentEmerald else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private class CAPlayerJsBridge(
    private val onStatus: (String, String) -> Unit,
) {
    @JavascriptInterface
    fun onExtractStatus(status: String?, detail: String?) {
        onStatus(status.orEmpty(), detail.orEmpty())
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun WebViewPlayerWithExtractor(
    url: String,
    userAgent: String,
    extractPlayerTag: Boolean,
    reloadToken: Int,
    onWebViewBound: (WebView?) -> Unit,
    onExtractStatus: (String, String) -> Unit,
    onSniffedMedia: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedUrl by remember { mutableStateOf("") }
    var lastReloadToken by remember { mutableIntStateOf(reloadToken) }
    var currentExtractFlag by remember { mutableStateOf(extractPlayerTag) }

    var wasPureExtracted by remember { mutableStateOf(extractPlayerTag) }

    LaunchedEffect(extractPlayerTag, webViewRef) {
        currentExtractFlag = extractPlayerTag
        val wv = webViewRef ?: return@LaunchedEffect
        if (extractPlayerTag) {
            wasPureExtracted = true
            wv.evaluateJavascript(PlayerPlaybackLogic.buildPlayerTagExtractScript(), null)
        } else {
            wv.evaluateJavascript(PlayerPlaybackLogic.buildRestoreFullPageScript(), null)
            if (wasPureExtracted) {
                wasPureExtracted = false
                wv.reload()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                destroyWebViewSafely(wv)
                webViewRef = null
                onWebViewBound(null)
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    userAgentString = userAgent
                }
                addJavascriptInterface(
                    CAPlayerJsBridge { status, detail ->
                        post { onExtractStatus(status, detail) }
                    },
                    "CAPlayerBridge",
                )
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString().orEmpty()
                        if (RuleMapper.isDirectMediaUrl(reqUrl)) {
                            post { onSniffedMedia(reqUrl) }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                        super.onPageFinished(view, finishedUrl)
                        if (currentExtractFlag && view != null) {
                            view.evaluateJavascript(PlayerPlaybackLogic.buildPlayerTagExtractScript(), null)
                        }
                    }
                }
                webViewRef = this
                onWebViewBound(this)
                lastLoadedUrl = url
                loadUrl(url)
            }
        },
        update = { webView ->
            webViewRef = webView
            onWebViewBound(webView)
            if (lastLoadedUrl != url) {
                lastLoadedUrl = url
                webView.loadUrl(url)
            } else if (lastReloadToken != reloadToken) {
                lastReloadToken = reloadToken
                webView.reload()
            }
        },
        onRelease = { webView ->
            destroyWebViewSafely(webView)
            if (webViewRef === webView) {
                webViewRef = null
                onWebViewBound(null)
            }
        },
        modifier = modifier,
    )
}

/**
 * 彻底停止并销毁 WebView，防止退出播放页或切换播放模式后网页音视频在后台继续播放。
 */
private fun destroyWebViewSafely(webView: WebView) {
    runCatching {
        webView.evaluateJavascript(PlayerPlaybackLogic.buildStopMediaScript(), null)
    }
    runCatching {
        webView.stopLoading()
        webView.onPause()
        webView.loadUrl("about:blank")
        webView.clearHistory()
        webView.removeJavascriptInterface("CAPlayerBridge")
        webView.removeAllViews()
        webView.destroy()
    }
}


/**
 * 现代流媒体风格自定义原生播放器控制器：
 * - 顶部渐变遮罩栏：返回、标题+集数、小窗、倍速胶囊（横屏避让刘海）
 * - 中央：半透明磨砂圆形播放/暂停 + 快退10s/快进10s + 缓冲指示
 * - 底部渐变遮罩栏：可拖拽细长进度条（含缓冲进度）、播放/暂停、下一集、倍速、全屏切换
 */
@Composable
private fun NativePlayerControllerOverlay(
    player: androidx.media3.exoplayer.ExoPlayer,
    title: String,
    episodeName: String,
    isLandscape: Boolean,
    canNext: Boolean,
    playbackSpeed: Float,
    onBack: () -> Unit,
    onMiniWindow: () -> Unit,
    onNextEpisode: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    var isBuffering by remember(player) { mutableStateOf(player.playbackState == Player.STATE_BUFFERING) }
    var positionMs by remember(player) { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var bufferedMs by remember(player) { mutableLongStateOf(player.bufferedPosition.coerceAtLeast(0L)) }
    var durationMs by remember(player) { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var showSpeedStrip by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                val dur = player.duration
                if (dur > 0L) durationMs = dur
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(player) {
        while (true) {
            if (!isSeeking) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
                bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
                val dur = player.duration
                if (dur > 0L) durationMs = dur
            }
            delay(300L)
        }
    }

    LaunchedEffect(visible, interactionTick, isPlaying, isSeeking, showSpeedStrip) {
        if (visible && isPlaying && !isSeeking && !showSpeedStrip) {
            delay(4000L)
            visible = false
        }
    }

    val touchBump = { interactionTick++ }
    val tapInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = tapInteraction,
                indication = null,
            ) {
                showSpeedStrip = false
                visible = !visible
                if (visible) interactionTick++
            },
    ) {
        if (isBuffering) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.52f),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(14.dp).size(30.dp),
                    color = AccentIndigo,
                    strokeWidth = 3.dp,
                )
            }
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.78f),
                                1f to Color.Transparent,
                            )
                        )
                        .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier)
                        .padding(horizontal = if (isLandscape) 14.dp else 6.dp, vertical = if (isLandscape) 10.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isLandscape) "退出全屏" else "返回",
                            tint = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = if (isLandscape) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (episodeName.isNotBlank()) {
                            Text(
                                text = episodeName,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                touchBump()
                                showSpeedStrip = !showSpeedStrip
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "${playbackSpeed}x",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                    IconButton(onClick = { touchBump(); onMiniWindow() }) {
                        Icon(
                            Icons.Rounded.PictureInPictureAlt,
                            contentDescription = "小窗播放",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                if (!isBuffering) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 36.dp else 22.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(if (isLandscape) 48.dp else 40.dp)
                                .clip(CircleShape)
                                .clickable {
                                    touchBump()
                                    val target = (player.currentPosition - 10_000L).coerceAtLeast(0L)
                                    player.seekTo(target)
                                    positionMs = target
                                },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.42f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Replay10, contentDescription = "快退10秒", tint = Color.White, modifier = Modifier.size(if (isLandscape) 26.dp else 22.dp))
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(if (isLandscape) 64.dp else 54.dp)
                                .clip(CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                .clickable {
                                    touchBump()
                                    if (player.isPlaying) player.pause() else player.play()
                                },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.52f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (isPlaying) "暂停" else "播放", tint = Color.White, modifier = Modifier.size(if (isLandscape) 36.dp else 30.dp))
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(if (isLandscape) 48.dp else 40.dp)
                                .clip(CircleShape)
                                .clickable {
                                    touchBump()
                                    val maxPos = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                                    val target = (player.currentPosition + 10_000L).coerceAtMost(maxPos)
                                    player.seekTo(target)
                                    positionMs = target
                                },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.42f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Forward10, contentDescription = "快进10秒", tint = Color.White, modifier = Modifier.size(if (isLandscape) 26.dp else 22.dp))
                            }
                        }
                    }
                }

                if (showSpeedStrip) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier)
                            .padding(top = if (isLandscape) 54.dp else 46.dp, end = 12.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xEE111622),
                        shadowElevation = 8.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                val selected = kotlin.math.abs(spd - playbackSpeed) < 0.01f
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable {
                                            touchBump()
                                            onSpeedChange(spd)
                                            showSpeedStrip = false
                                        },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (selected) AccentIndigo else Color.Transparent,
                                ) {
                                    Text(
                                        text = "${spd}x",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                val displayPos = if (isSeeking) seekPreviewMs else positionMs
                val safeDur = durationMs.coerceAtLeast(1L)
                val progressFraction = (displayPos.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                val bufferedFraction = (bufferedMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.84f),
                            )
                        )
                        .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier)
                        .padding(horizontal = if (isLandscape) 16.dp else 10.dp, vertical = if (isLandscape) 10.dp else 6.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(26.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.22f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(bufferedFraction)
                                    .height(3.dp)
                                    .background(Color.White.copy(alpha = 0.45f)),
                            )
                        }
                        Slider(
                            value = progressFraction,
                            onValueChange = { frac ->
                                touchBump()
                                isSeeking = true
                                seekPreviewMs = (frac * durationMs).toLong().coerceAtLeast(0L)
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    player.seekTo(seekPreviewMs)
                                    positionMs = seekPreviewMs
                                }
                                isSeeking = false
                                touchBump()
                            },
                            enabled = durationMs > 0L,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = AccentIndigo,
                                inactiveTrackColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = {
                                touchBump()
                                if (player.isPlaying) player.pause() else player.play()
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (isPlaying) "暂停" else "播放", tint = Color.White, modifier = Modifier.size(22.dp))
                        }

                        if (canNext) {
                            IconButton(
                                onClick = { touchBump(); onNextEpisode() },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "下一集", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }

                        Text(
                            text = "${PlayerPlaybackLogic.formatPlaybackTime(displayPos)} / ${PlayerPlaybackLogic.formatPlaybackTime(durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.padding(start = 4.dp),
                        )

                        Spacer(Modifier.weight(1f))

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    touchBump()
                                    onSpeedChange(PlayerPlaybackLogic.cyclePlaybackSpeed(playbackSpeed))
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "${playbackSpeed}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }

                        IconButton(
                            onClick = { touchBump(); onToggleFullscreen() },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = if (isLandscape) "退出全屏" else "全屏播放",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

