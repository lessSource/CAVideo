package com.account.cavideo.ui.screens

import com.account.cavideo.ui.components.BouncyOverscrollBox

import com.account.cavideo.ui.components.pageRootBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.account.cavideo.data.model.ActorItem
import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.ui.components.ImageGalleryDialog
import com.account.cavideo.ui.components.PosterVideoCard
import com.account.cavideo.ui.components.StatusPill
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel

private val DetailCardShape = RoundedCornerShape(18.dp)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onPlay: (VideoItem, String, String, List<EpisodeItem>, Int) -> Unit,
    onOpenRelated: (VideoItem) -> Unit,
    onOpenActor: (ActorItem, String) -> Unit = { _, _ -> },
) {
    val detailState by viewModel.detailState.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val history by viewModel.watchHistory.collectAsState()
    val clipboard = LocalClipboardManager.current

    val detail = detailState.detail
    val item = detail?.item ?: detailState.baseItem
    if (item == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pageRootBackground()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("未选择视频", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = onBack, modifier = Modifier.height(48.dp), shape = RoundedCornerShape(14.dp)) {
                    Text("返回")
                }
            }
        }
        return
    }

    val context = LocalContext.current
    val isFav = remember(favorites, item.id) { favorites.any { it.id == item.id } }
    val watched = remember(history, item.id) { history.firstOrNull { it.id == item.id } }
    val canResume = watched != null && watched.positionMs > 0L
    var expandDesc by remember { mutableStateOf(false) }
    var reverseEpisodes by remember { mutableStateOf(false) }
    var expandEpisodes by remember { mutableStateOf(false) }
    var lightboxIndex by remember { mutableStateOf<Int?>(null) }
    var expandResources by remember { mutableStateOf(false) }

    // 播放源：优先使用详情解析出的 sources；旧数据只有 episodes 时按线路名分组
    val playSources = remember(detail?.sources, detail?.episodes) {
        val parsed = detail?.sources.orEmpty()
        if (parsed.isNotEmpty()) {
            parsed
        } else {
            detail?.episodes.orEmpty()
                .groupBy { it.lineName }
                .map { (line, eps) -> PlaySource(name = line, episodes = eps) }
        }
    }
    var selectedSourceIndex by remember(playSources) { mutableStateOf(0) }
    val safeSourceIndex = selectedSourceIndex.coerceIn(0, (playSources.size - 1).coerceAtLeast(0))
    val currentLineEpisodes = remember(playSources, safeSourceIndex, reverseEpisodes) {
        val list = playSources.getOrNull(safeSourceIndex)?.episodes.orEmpty()
        if (reverseEpisodes) list.reversed() else list
    }

    val targetPlayUrl = detail?.playUrl?.takeIf { it.isNotBlank() } ?: item.url
    val playMain: () -> Unit = {
        if (targetPlayUrl.isNotBlank()) {
            val eps = detail?.episodes.orEmpty()
            onPlay(item, targetPlayUrl, eps.firstOrNull()?.name ?: "正片", eps, 0)
        } else {
            viewModel.showToast("当前条目暂无可播放链接")
        }
    }
    val resumePlay: () -> Unit = {
        val h = watched
        val eps = detail?.episodes.orEmpty()
        val idx = if (h != null) eps.indexOfFirst { it.name == h.episodeName && it.url == h.playUrl } else -1
        if (h != null && idx >= 0) {
            onPlay(item, eps[idx].url, eps[idx].name, eps, idx)
        } else if (h != null && h.playUrl.isNotBlank() && eps.isEmpty()) {
            onPlay(item, h.playUrl, h.episodeName.ifBlank { "正片" }, eps, 0)
        } else {
            playMain()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground(),
    ) {
        BouncyOverscrollBox(modifier = Modifier.fillMaxSize().padding(bottom = 76.dp).navigationBarsPadding()) {
        LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                // Immersive Soft Header + Poster (low-res decode avoids GPU blur jank during enter animation)
                item(key = "detail_header") {
                    val backdropRequest = remember(item.pic, context) {
                        ImageRequest.Builder(context)
                            .data(item.pic)
                            .size(72, 96)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .build()
                    }
                    val posterRequest = remember(item.pic, context) {
                        ImageRequest.Builder(context)
                            .data(item.pic)
                            .size(256, 360)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                    ) {
                        if (item.pic.isNotBlank()) {
                            AsyncImage(
                                model = backdropRequest,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Black.copy(alpha = 0.4f),
                                        0.55f to MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                        1.0f to MaterialTheme.colorScheme.background,
                                    )
                                ),
                        )

                        // Top bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.35f)),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "返回",
                                    tint = Color.White,
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (item.url.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(item.url))
                                            viewModel.showToast("已复制原网页链接")
                                        },
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.35f)),
                                    ) {
                                        Icon(Icons.Rounded.Link, contentDescription = "复制链接", tint = Color.White)
                                    }
                                }
                                IconButton(
                                    onClick = { viewModel.toggleFavorite(item) },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.35f)),
                                ) {
                                    Icon(
                                        if (isFav) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = "收藏",
                                        tint = if (isFav) AccentRose else Color.White,
                                    )
                                }
                            }
                        }

                        // Poster + Title overlay
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Surface(
                                modifier = Modifier
                                    .width(112.dp)
                                    .height(156.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shadowElevation = 6.dp,
                            ) {
                                if (item.pic.isNotBlank()) {
                                    AsyncImage(
                                        model = posterRequest,
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            Spacer(Modifier.width(14.dp))

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (item.groupLabel.isNotBlank()) {
                                        StatusPill(text = item.groupLabel)
                                    }
                                    if (item.displayBadge.isNotBlank()) {
                                        StatusPill(
                                            text = item.displayBadge,
                                            backgroundColor = AccentRose.copy(alpha = 0.18f),
                                            textColor = AccentRose,
                                        )
                                    }
                                    if (item.date.isNotBlank()) {
                                        StatusPill(
                                            text = item.date,
                                            backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                                            textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (canResume && watched != null) {
                                    val pct = (watched.progressFraction * 100).toInt()
                                    Text(
                                        text = "上次看到 " + watched.episodeName.ifBlank { "正片" } +
                                            if (pct > 0) " · " + pct + "%" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                // Loading / Error banner
                if (detailState.isLoading) {
                    item {
                        DetailCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "正在加载详情…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else if (detailState.error != null) {
                    item {
                        DetailCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = AccentRose,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = detailState.error ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Metadata Info
                if (detail != null && detail.extraMeta.isNotEmpty()) {
                    item {
                        DetailCard {
                            DetailSectionTitle("影片信息")
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                detail.extraMeta.forEach { (label, value) ->
                                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.width(76.dp).padding(top = 2.dp),
                                        )
                                        Text(
                                            text = value,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Synopsis
                if (item.desc.isNotBlank()) {
                    item {
                        DetailCard {
                            DetailSectionTitle("剧情简介")
                            Text(
                                text = item.desc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (expandDesc) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { expandDesc = !expandDesc },
                            )
                            if (item.desc.length > 60) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { expandDesc = !expandDesc }
                                        .heightIn(min = 36.dp)
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (expandDesc) "收起" else "展开全部",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Icon(
                                        if (expandDesc) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Episodes / Sources
                if (detail != null && playSources.isNotEmpty()) {
                    item {
                        DetailCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DetailSectionTitle("播放源与播放集", count = playSources.sumOf { it.episodes.size })
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { reverseEpisodes = !reverseEpisodes },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (reverseEpisodes) "倒序" else "正序", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                            Text(
                                text = "播放源",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(playSources.size) { sourceIndex ->
                                    val source = playSources[sourceIndex]
                                    val selected = sourceIndex == safeSourceIndex
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable {
                                                selectedSourceIndex = sourceIndex
                                                expandEpisodes = false
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (selected) AccentIndigo else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        ) {
                                            Text(
                                                text = source.name.ifBlank { "播放源${sourceIndex + 1}" } + " · " + source.episodes.size,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            )
                                        }
                                    }
                                }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "播放集" + (playSources.getOrNull(safeSourceIndex)?.name?.takeIf { it.isNotBlank() }?.let { " · " + it } ?: ""),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                            if (currentLineEpisodes.isEmpty()) {
                                Text(
                                    text = "该播放源暂无播放集",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                            val many = currentLineEpisodes.size > 16
                            val visibleEpisodes = remember(currentLineEpisodes, expandEpisodes) {
                                if (many && !expandEpisodes) currentLineEpisodes.take(16) else currentLineEpisodes
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                visibleEpisodes.forEachIndexed { idx, ep ->
                                        val isCurrent = watched != null && watched.episodeName == ep.name &&
                                            (watched.playUrl.isBlank() || watched.playUrl == ep.url)
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .border(
                                                    if (isCurrent) 1.5.dp else 0.8.dp,
                                                    if (isCurrent) AccentIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                                    RoundedCornerShape(12.dp),
                                                )
                                                .clickable {
                                                    if (ep.url.isNotBlank()) {
                                                        onPlay(item, ep.url, ep.name, currentLineEpisodes, idx)
                                                    } else {
                                                        viewModel.showToast("该剧集暂无可播放链接")
                                                    }
                                                },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isCurrent) AccentIndigo.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .heightIn(min = 44.dp)
                                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = ep.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isCurrent) AccentIndigo else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                    }
                                }
                            }
                            if (many) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { expandEpisodes = !expandEpisodes }
                                        .heightIn(min = 40.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (expandEpisodes) "收起剧集" else "展开全部 " + currentLineEpisodes.size + " 集",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Icon(
                                        if (expandEpisodes) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Actors (users)
                if (detail != null && detail.actors.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            Box(Modifier.padding(horizontal = 16.dp)) {
                                DetailSectionTitle("相关演员", count = detail.actors.size)
                            }
                            Spacer(Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = detail.actors,
                                    key = { actor -> actor.url.ifBlank { actor.name } },
                                ) { actor ->
                                    val actorImgReq = remember(actor.pic, context) {
                                        ImageRequest.Builder(context)
                                            .data(actor.pic)
                                            .size(144, 144)
                                            .precision(Precision.INEXACT)
                                            .crossfade(false)
                                            .build()
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(76.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onOpenActor(actor, item.groupLabel) }
                                            .padding(vertical = 6.dp, horizontal = 4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(58.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (actor.pic.isNotBlank()) {
                                                AsyncImage(
                                                    model = actorImgReq,
                                                    contentDescription = actor.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            } else {
                                                Icon(Icons.Rounded.Person, contentDescription = null)
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = actor.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Preview Gallery (preview)
                if (detail != null && detail.previews.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            Box(Modifier.padding(horizontal = 16.dp)) {
                                DetailSectionTitle("剧照预览", count = detail.previews.size)
                            }
                            Spacer(Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(
                                    count = detail.previews.size,
                                    key = { idx -> "${idx}_${detail.previews[idx]}" },
                                ) { imgIndex ->
                                    val imgUrl = detail.previews[imgIndex]
                                    val previewReq = remember(imgUrl, context) {
                                        ImageRequest.Builder(context)
                                            .data(imgUrl)
                                            .size(360, 225)
                                            .precision(Precision.INEXACT)
                                            .crossfade(false)
                                            .build()
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(170.dp)
                                            .aspectRatio(16f / 10f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable { lightboxIndex = imgIndex },
                                    ) {
                                        AsyncImage(
                                            model = previewReq,
                                            contentDescription = "剧照",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Resources / Magnet Links (resource)
                if (detail != null && detail.resources.isNotEmpty()) {
                    item {
                        DetailCard {
                            DetailSectionTitle("扩展资源", count = detail.resources.size)
                            val manyResources = detail.resources.size > 5
                            val visibleResources = remember(detail.resources, expandResources) {
                                if (manyResources && !expandResources) detail.resources.take(5) else detail.resources
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                            visibleResources.forEach { res ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (res.url.isNotBlank()) {
                                                clipboard.setText(AnnotatedString(res.url))
                                                viewModel.showToast("已复制资源链接")
                                            }
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .heightIn(min = 52.dp)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = res.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val meta = listOf(res.size, res.date, res.type).filter { it.isNotBlank() }.joinToString(" · ")
                                            if (meta.isNotBlank()) {
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            Icons.Rounded.ContentCopy,
                                            contentDescription = "复制",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                            }
                            if (manyResources) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { expandResources = !expandResources }
                                        .heightIn(min = 40.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (expandResources) "收起" else "展开全部 " + detail.resources.size + " 条",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Icon(
                                        if (expandResources) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Related Works (works) - lazily composed per row to avoid frame drops on detail load
                if (detail != null && detail.relatedWorks.isNotEmpty()) {
                    val relatedRows = detail.relatedWorks.chunked(2)
                    item(key = "related_header") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                        ) {
                            DetailSectionTitle("相关推荐", count = detail.relatedWorks.size)
                        }
                    }
                    items(
                        items = relatedRows,
                        key = { row -> "related_" + row.joinToString("_") { it.id.ifBlank { it.url } } },
                    ) { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { work ->
                                PosterVideoCard(
                                    item = work,
                                    onClick = { onOpenRelated(work) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 底部固定操作栏
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { viewModel.toggleFavorite(item) },
                    modifier = Modifier.height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        if (isFav) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = null,
                        tint = if (isFav) AccentRose else MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (isFav) "已收藏" else "追剧")
                }
                Button(
                    onClick = if (canResume) resumePlay else playMain,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentIndigo),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (canResume) "继续播放" + (watched?.episodeName?.takeIf { it.isNotBlank() }?.let { " · " + it } ?: "")
                        else "立即播放",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val galleryIndex = lightboxIndex
        if (galleryIndex != null && detail != null && detail.previews.isNotEmpty()) {
            ImageGalleryDialog(
                images = detail.previews,
                initialIndex = galleryIndex,
                onDismiss = { lightboxIndex = null },
            )
        }
    }
}

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = DetailCardShape,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun DetailSectionTitle(title: String, count: Int? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(AccentIndigo),
        )
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (count != null) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
