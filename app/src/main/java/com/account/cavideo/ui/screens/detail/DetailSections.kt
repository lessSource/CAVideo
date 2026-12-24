package com.account.cavideo.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.data.model.WatchHistoryItem
import com.account.cavideo.ui.components.GlassSurface
import com.account.cavideo.ui.components.ImagePlaceholder
import com.account.cavideo.ui.components.StatusPill
import com.account.cavideo.ui.components.rememberPlaceholderPainter
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose

private val DetailCardShape = RoundedCornerShape(18.dp)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailHeroHeader(
    item: VideoItem,
    isFav: Boolean,
    canResume: Boolean,
    watched: WatchHistoryItem?,
    onBack: () -> Unit,
    onCopyLink: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val context = LocalContext.current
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
                        val backdropPlaceholder = rememberPlaceholderPainter(portraitContainer = false)
                        val posterPlaceholder = rememberPlaceholderPainter(portraitContainer = true)
                        if (item.pic.isNotBlank()) {
                            AsyncImage(
                                model = backdropRequest,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                placeholder = backdropPlaceholder,
                                error = backdropPlaceholder,
                                fallback = backdropPlaceholder,
                            )
                        } else {
                            ImagePlaceholder(modifier = Modifier.fillMaxSize(), portraitContainer = false)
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
                                            onCopyLink()
                                        },
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.35f)),
                                    ) {
                                        Icon(Icons.Rounded.Link, contentDescription = "复制链接", tint = Color.White)
                                    }
                                }
                                IconButton(
                                    onClick = { onToggleFavorite() },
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
                            verticalAlignment = Alignment.Top,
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
                                        placeholder = posterPlaceholder,
                                        error = posterPlaceholder,
                                        fallback = posterPlaceholder,
                                    )
                                } else {
                                    ImagePlaceholder(modifier = Modifier.fillMaxSize(), portraitContainer = true)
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

@Composable
internal fun BoxScope.DetailBottomActionBar(
    isFav: Boolean,
    canResume: Boolean,
    watchedEpisodeName: String?,
    onToggleFavorite: () -> Unit,
    onPlayClick: () -> Unit,
) {
    // 与底部导航栏同款的悬浮玻璃胶囊
    GlassSurface(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp)
            .fillMaxWidth()
            .height(55.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable { onToggleFavorite() }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (isFav) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = null,
                    tint = if (isFav) AccentRose else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(4.dp))
                Text(if (isFav) "已收藏" else "追剧", color = MaterialTheme.colorScheme.onSurface)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(percent = 50))
                    .background(AccentIndigo.copy(alpha = 0.88f))
                    .clickable { onPlayClick() }
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (canResume) "继续播放" + (watchedEpisodeName?.takeIf { it.isNotBlank() }?.let { " · " + it } ?: "")
                    else "立即播放",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun DetailCard(content: @Composable () -> Unit) {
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
internal fun DetailSectionTitle(title: String, count: Int? = null) {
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
