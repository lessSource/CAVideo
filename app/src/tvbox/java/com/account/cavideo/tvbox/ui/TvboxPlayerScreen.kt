package com.account.cavideo.tvbox.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.account.cavideo.R
import com.account.cavideo.tvbox.spider.SpiderEpisode
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentIndigo
import org.json.JSONObject

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 影视仓自用播放页。
 * 竖屏：视频按 16:9 放在上半部分，标题、线路、选集在下方；横屏：视频全屏，选集从右侧滑出。
 * 横竖屏共用同一棵组合树，视频视图不重建，切换时保持进度。
 */
@OptIn(UnstableApi::class)
@Composable
fun TvboxPlayerScreen(
    viewModel: TvboxBrowseViewModel,
    url: String,
    headerJson: String,
    title: String,
    onBack: () -> Unit,
    onSwitchEpisode: (flag: String, episodes: List<SpiderEpisode>, index: Int, title: String) -> Unit,
) {
    val play by viewModel.play.collectAsState()
    val detail by viewModel.detail.collectAsState()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val hostView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentUrl by remember { mutableStateOf(url) }
    var currentHeaders by remember { mutableStateOf(headerJson) }
    var currentTitle by remember { mutableStateOf(title) }
    var showEpisodes by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var ended by remember { mutableStateOf(false) }
    var retryToken by remember { mutableIntStateOf(0) }
    // null 跟随传感器；true 强制横屏；false 强制竖屏
    var forcedLandscape by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var reverseEpisodes by rememberSaveable { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val playerView = remember { arrayOfNulls<PlayerView>(1) }
    val playerHolder = remember { arrayOfNulls<ViewGroup>(1) }

    LaunchedEffect(play.playUrl) {
        val next = play.playUrl
        if (!next.isNullOrBlank() && next != currentUrl) {
            currentUrl = next
            currentHeaders = play.headerJson
            currentTitle = play.title.ifBlank { currentTitle }
            viewModel.consumePlayUrl()
        }
    }

    val headers = remember(currentHeaders) { parseHeaders(currentHeaders) }
    val player = remember(currentUrl, currentHeaders) {
        val factory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(headers)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
            .build()
            .also {
                it.setMediaItem(tvboxMediaItem(currentUrl))
                it.prepare()
                it.playWhenReady = true
            }
    }
    DisposableEffect(player) {
        playbackError = null
        ended = false
        onDispose { player.release() }
    }
    LaunchedEffect(player, retryToken) {
        if (retryToken > 0) {
            playbackError = null
            player.setMediaItem(tvboxMediaItem(currentUrl))
            player.prepare()
            player.playWhenReady = true
        }
    }

    val vodName = currentTitle.substringBefore(" · ")
    val episodes = play.episodes
    val hasNext = play.episodeIndex + 1 < episodes.size
    val latestNext by rememberUpdatedState(hasNext)
    val playNext: () -> Unit = {
        val index = play.episodeIndex + 1
        if (index < episodes.size) {
            showEpisodes = false
            onSwitchEpisode(play.flag, episodes, index, vodName + " · " + episodes[index].name)
        }
    }
    val latestPlayNext by rememberUpdatedState(playNext)

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playbackError = "播放失败：" + (error.localizedMessage ?: error.errorCodeName)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) playbackError = null
                ended = playbackState == Player.STATE_ENDED
                if (playbackState == Player.STATE_ENDED && latestNext && !leaving) latestPlayNext()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // 播放期间保持亮屏；退到后台暂停
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
            // 应用仍在前台而本页暂停，说明是导航返回，不是退到后台
            val navigatingAway = (activity as? androidx.lifecycle.LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true
            if (event == Lifecycle.Event.ON_PAUSE && (leaving || navigatingAway)) {
                detachPlayerView(playerView[0], playerHolder)
            }
            if (event == Lifecycle.Event.ON_RESUME && !leaving) restorePlayerView(playerView[0], playerHolder[0], player)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 全屏按钮强制横竖屏；离开页面时恢复
    DisposableEffect(forcedLandscape) {
        forcedLandscape?.let {
            activity?.requestedOrientation =
                if (it) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
        onDispose { }
    }
    DisposableEffect(Unit) {
        val previous = activity?.requestedOrientation
        onDispose {
            if (previous != null) activity.requestedOrientation = previous
        }
    }
    DisposableEffect(landscape, activity, hostView) {
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, hostView) else null
        if (controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (landscape) controller.hide(WindowInsetsCompat.Type.systemBars())
            else controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // 返回时立刻停掉声音，并把视频视图从视图树里摘掉。
    // 只设 GONE 不够：Compose 的 AndroidView 在退出过渡期间仍可能把画面画在上一页上面。
    fun leave() {
        if (leaving) return
        leaving = true
        player.playWhenReady = false
        player.pause()
        player.stop()
        player.clearVideoSurface()
        detachPlayerView(playerView[0], playerHolder)
        onBack()
    }
    BackHandler {
        when {
            showEpisodes -> showEpisodes = false
            landscape -> forcedLandscape = false
            else -> leave()
        }
    }

    val lines = detail.vod?.playFrom.orEmpty()
    val switchEpisode: (String, List<SpiderEpisode>, Int) -> Unit = { flag, eps, index ->
        showEpisodes = false
        onSwitchEpisode(flag, eps, index, vodName + " · " + eps[index].name)
    }
    val switchLine: (Int) -> Unit = { index ->
        val name = lines.getOrNull(index).orEmpty()
        val eps = detail.vod?.playUrls?.getOrNull(index).orEmpty()
        if (name.isNotBlank() && name != play.flag && eps.isNotEmpty()) {
            viewModel.selectPlayFrom(index)
            switchEpisode(name, eps, play.episodeIndex.coerceIn(0, eps.lastIndex))
        }
    }
    val shownError = play.error ?: playbackError

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                when {
                    leaving -> Modifier
                    landscape -> Modifier.background(Color.Black)
                    else -> Modifier.pageRootBackground()
                },
            ),
    ) {
        // 返回过渡期间这一页仍可能留在组合里。整页内容和背景都去掉，避免整页盖在上一页上。
        if (!leaving) {
        Box(
            modifier = if (landscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth().statusBarsPadding(),
        ) {
            Box(
                modifier = (if (landscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    .background(Color.Black),
            ) {
                if (!leaving) {
                    AndroidView(
                        factory = { ctx ->
                            // 布局里指定 texture_view：TextureView 跟随页面一起移动和消失，不会像 SurfaceView 那样残留
                            (LayoutInflater.from(ctx).inflate(R.layout.tvbox_player_view, null) as PlayerView).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                setShowNextButton(false)
                                setShowPreviousButton(false)
                                setControllerHideOnTouch(true)
                                controllerShowTimeoutMs = 3500
                                setControllerVisibilityListener(
                                    PlayerView.ControllerVisibilityListener { visibility ->
                                        controlsVisible = visibility == View.VISIBLE
                                    },
                                )
                                this.player = player
                                playerView[0] = this
                            }
                        },
                        update = { view ->
                            if (!leaving) view.player = player
                            view.setFullscreenButtonState(landscape)
                            view.setFullscreenButtonClickListener { toFullscreen -> forcedLandscape = toFullscreen }
                        },
                        onRelease = {
                            detachPlayerView(it, playerHolder)
                            playerView[0] = null
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // 顶部：返回、标题、选集。跟随控制条一起显示和隐藏
                if (controlsVisible || shownError != null || play.loading) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            tint = Color.White,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.Black.copy(alpha = 0.35f))
                                .clickable { if (landscape) forcedLandscape = false else leave() }
                                .padding(8.dp),
                        )
                        Text(
                            currentTitle,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                        )
                        if (landscape && episodes.size > 1) {
                            Text(
                                "选集",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .clickable { showEpisodes = !showEpisodes }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                if (play.loading) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(color = Color.White)
                        Text("正在获取播放地址…", color = Color.White, style = MaterialTheme.typography.bodySmall)
                    }
                } else if (shownError != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            shownError,
                            color = Color(0xFFFF8A80),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OverlayButton("重试") {
                                if (playbackError != null && play.error == null) retryToken++
                                else onSwitchEpisode(play.flag, episodes, play.episodeIndex, currentTitle)
                            }
                            if (hasNext) OverlayButton("下一集", onClick = playNext)
                        }
                    }
                } else if (ended && !hasNext && episodes.isNotEmpty()) {
                    Text(
                        "已播放完毕",
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.5f))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                if (landscape && showEpisodes && episodes.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f))
                            .clickable { showEpisodes = false },
                    )
                    LandscapeEpisodePanel(
                        lines = lines,
                        currentFlag = play.flag,
                        episodes = episodes,
                        selectedIndex = play.episodeIndex,
                        reverse = reverseEpisodes,
                        onToggleReverse = { reverseEpisodes = !reverseEpisodes },
                        onSelectLine = switchLine,
                        onSelect = { switchEpisode(play.flag, episodes, it) },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .widthIn(max = 340.dp)
                            .fillMaxWidth(0.5f)
                            .background(Color(0xF0121212)),
                    )
                }
            }
        }

        if (!landscape) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pageRootBackground(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                vodName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val episodeName = episodes.getOrNull(play.episodeIndex)?.name
                            val sub = listOfNotNull(detail.siteName.takeIf { it.isNotBlank() }, episodeName).joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (hasNext) {
                            Row(
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(enabled = !play.loading, onClick = playNext)
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("下一集", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                shownError?.let { err -> item { Text(err, color = MaterialTheme.colorScheme.error) } }
                item {
                    EpisodeSection(
                        lines = lines,
                        currentFlag = play.flag,
                        episodes = episodes,
                        selectedIndex = play.episodeIndex,
                        reverse = reverseEpisodes,
                        enabled = !play.loading,
                        onToggleReverse = { reverseEpisodes = !reverseEpisodes },
                        onSelectLine = switchLine,
                        onSelect = { switchEpisode(play.flag, episodes, it) },
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun OverlayButton(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
    )
}

@Composable
private fun SectionTitle(text: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(15.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(AccentIndigo),
            )
            Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        trailing?.invoke()
    }
}

@Composable
private fun ReverseToggle(reverse: Boolean, light: Boolean, onToggle: () -> Unit) {
    val color = if (light) Color.White else MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(Icons.Rounded.SwapVert, contentDescription = "倒序", modifier = Modifier.size(14.dp), tint = color)
        Text(if (reverse) "正序" else "倒序", style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun LineRow(lines: List<String>, currentFlag: String, enabled: Boolean, dark: Boolean, onSelectLine: (Int) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        lines.forEachIndexed { index, name ->
            val selected = name == currentFlag
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            selected -> AccentIndigo
                            dark -> Color.White.copy(alpha = 0.12f)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        },
                    )
                    .clickable(enabled = enabled && !selected) { onSelectLine(index) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    name.ifBlank { "线路" + (index + 1) },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected || dark) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EpisodeChip(name: String, active: Boolean, enabled: Boolean, dark: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    active -> AccentEmerald.copy(alpha = if (dark) 0.28f else 0.16f)
                    dark -> Color.White.copy(alpha = 0.12f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                },
            )
            .border(
                width = if (active) 1.5.dp else 0.8.dp,
                color = if (active) AccentEmerald else if (dark) Color.Transparent else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(enabled = enabled && !active, onClick = onClick)
            .heightIn(min = 38.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = if (active) AccentEmerald else if (dark) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodeFlow(
    episodes: List<SpiderEpisode>,
    selectedIndex: Int,
    reverse: Boolean,
    enabled: Boolean,
    dark: Boolean,
    onSelect: (Int) -> Unit,
) {
    val indexed = remember(episodes, reverse) {
        val list = episodes.indices.map { it }
        if (reverse) list.reversed() else list
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        indexed.forEach { index ->
            EpisodeChip(
                name = episodes[index].name.ifBlank { "第" + (index + 1) + "集" },
                active = index == selectedIndex,
                enabled = enabled,
                dark = dark,
            ) { onSelect(index) }
        }
    }
}

/** 竖屏下方的选集卡片：样式与主应用播放页的选集卡片一致。 */
@Composable
private fun EpisodeSection(
    lines: List<String>,
    currentFlag: String,
    episodes: List<SpiderEpisode>,
    selectedIndex: Int,
    reverse: Boolean,
    enabled: Boolean,
    onToggleReverse: () -> Unit,
    onSelectLine: (Int) -> Unit,
    onSelect: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionTitle(
            if (episodes.isEmpty()) "选集" else "选集 " + (selectedIndex + 1).coerceAtMost(episodes.size) + "/" + episodes.size,
        ) {
            if (episodes.size > 1) ReverseToggle(reverse, light = false, onToggle = onToggleReverse)
        }
        if (lines.size > 1) LineRow(lines, currentFlag, enabled, dark = false, onSelectLine = onSelectLine)
        if (episodes.isEmpty()) {
            Text("没有可切换的剧集", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            EpisodeFlow(episodes, selectedIndex, reverse, enabled, dark = false, onSelect = onSelect)
        }
    }
}

/** 横屏右侧选集面板。 */
@Composable
private fun LandscapeEpisodePanel(
    lines: List<String>,
    currentFlag: String,
    episodes: List<SpiderEpisode>,
    selectedIndex: Int,
    reverse: Boolean,
    onToggleReverse: () -> Unit,
    onSelectLine: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "选集 " + (selectedIndex + 1) + "/" + episodes.size,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (episodes.size > 1) ReverseToggle(reverse, light = true, onToggle = onToggleReverse)
        }
        if (lines.size > 1) LineRow(lines, currentFlag, enabled = true, dark = true, onSelectLine = onSelectLine)
        EpisodeFlow(episodes, selectedIndex, reverse, enabled = true, dark = true, onSelect = onSelect)
        Spacer(Modifier.height(8.dp))
    }
}

/** 立刻从父容器移除播放视图，避免返回过渡期间画面还留在上一页上。 */
private fun detachPlayerView(view: PlayerView?, holder: Array<ViewGroup?>) {
    if (view == null) return
    view.player = null
    view.visibility = View.GONE
    (view.parent as? ViewGroup)?.let {
        holder[0] = it
        it.removeView(view)
    }
}

private fun restorePlayerView(view: PlayerView?, holder: ViewGroup?, player: Player) {
    if (view == null || holder == null || view.parent != null) return
    holder.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    view.visibility = View.VISIBLE
    view.player = player
}

private fun parseHeaders(json: String): Map<String, String> {
    if (json.isBlank()) return emptyMap()
    return runCatching {
        val obj = JSONObject(json)
        buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, obj.optString(k))
            }
        }
    }.getOrDefault(emptyMap())
}

/**
 * 本地代理地址的路径是 /proxy，m3u8 只出现在参数里，ExoPlayer 按路径判断会当成普通文件，
 * 用 Progressive 方式读取播放列表就会报 UnrecognizedInputFormatException。这里按地址里的 m3u8 标记指定 HLS。
 */
internal fun tvboxMediaItem(url: String): MediaItem {
    val builder = MediaItem.Builder().setUri(url)
    if (tvboxUrlLooksHls(url)) builder.setMimeType(MimeTypes.APPLICATION_M3U8)
    return builder.build()
}

internal fun tvboxUrlLooksHls(url: String): Boolean {
    val decoded = runCatching { java.net.URLDecoder.decode(url, "UTF-8") }.getOrDefault(url)
    if (decoded.contains("m3u8", ignoreCase = true)) return true
    val query = decoded.substringAfter('?', "")
    if (query.isEmpty()) return false
    return query.split('&').any { pair ->
        val value = pair.substringAfter('=', "")
        if (value.length < 8) return@any false
        val text = runCatching {
            String(android.util.Base64.decode(value, android.util.Base64.DEFAULT), Charsets.UTF_8)
        }.getOrDefault("")
        text.contains("m3u8", ignoreCase = true)
    }
}
