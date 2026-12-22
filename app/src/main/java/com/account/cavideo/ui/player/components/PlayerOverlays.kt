package com.account.cavideo.ui.player.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.ui.player.logic.PlaybackMode
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentIndigo

@Composable
internal fun BoxScope.SniffedMediaBanner(
    count: Int,
    onSwitchNative: () -> Unit,
) {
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
                text = "已嗅探到 $count 个直链",
                style = MaterialTheme.typography.labelMedium,
                color = AccentEmerald,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = AccentIndigo,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onSwitchNative),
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

@Composable
internal fun BoxScope.ResolvingPlayerPageBadge(isLandscape: Boolean) {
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

@Composable
internal fun BoxScope.WebModeViewportOverlay(
    title: String,
    statusText: String,
    isLandscape: Boolean,
    showLandscapeOverlay: Boolean,
    playbackMode: PlaybackMode,
    canPrev: Boolean,
    canNext: Boolean,
    onShowLandscapeOverlay: () -> Unit,
    onBackClick: () -> Unit,
    onPrevClick: () -> Unit,
    onNextClick: () -> Unit,
    onCycleMode: () -> Unit,
    onMiniWindowClick: () -> Unit,
    onToggleFullscreen: (Boolean) -> Unit,
) {
    if (playbackMode == PlaybackMode.NATIVE) return

    if (isLandscape) {
        if (!showLandscapeOverlay) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .displayCutoutPadding()
                    .padding(top = 12.dp, end = 14.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onShowLandscapeOverlay),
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
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "退出全屏", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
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
                    IconButton(onClick = onPrevClick) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一集", tint = Color.White)
                    }
                }
                if (canNext) {
                    IconButton(onClick = onNextClick) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "下一集", tint = Color.White)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AccentIndigo.copy(alpha = 0.85f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onCycleMode),
                ) {
                    Text(
                        text = playbackMode.shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
                IconButton(onClick = onMiniWindowClick) {
                    Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "小窗播放", tint = Color.White)
                }
                IconButton(onClick = { onToggleFullscreen(false) }) {
                    Icon(Icons.Rounded.FullscreenExit, contentDescription = "退出全屏", tint = Color.White)
                }
            }
        }
    } else {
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
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "退出播放", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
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
            IconButton(onClick = onMiniWindowClick) {
                Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "小窗播放", tint = Color.White)
            }
            IconButton(onClick = { onToggleFullscreen(true) }) {
                Icon(Icons.Rounded.Fullscreen, contentDescription = "全屏播放", tint = Color.White)
            }
        }
    }
}
