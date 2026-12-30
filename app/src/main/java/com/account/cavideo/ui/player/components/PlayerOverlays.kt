package com.account.cavideo.ui.player.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import com.account.cavideo.ui.components.ImagePlaceholder
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import com.account.cavideo.ui.theme.AccentIndigo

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

    if (!showLandscapeOverlay) {
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .then(if (isLandscape) Modifier.safeDrawingPadding() else Modifier)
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
                        0f to Color.Black.copy(alpha = if (isLandscape) 0.82f else 0.78f),
                        1f to Color.Transparent,
                    )
                )
                .then(if (isLandscape) Modifier.safeDrawingPadding() else Modifier)
                .padding(
                    horizontal = if (isLandscape) 16.dp else 4.dp,
                    vertical = if (isLandscape) 12.dp else 4.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = if (isLandscape) "退出全屏" else "退出播放",
                    tint = Color.White,
                )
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
            if (isLandscape && canPrev) {
                IconButton(onClick = onPrevClick) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一集", tint = Color.White)
                }
            }
            if (isLandscape && canNext) {
                IconButton(onClick = onNextClick) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "下一集", tint = Color.White)
                }
            }
            if (isLandscape) {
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
            }
            IconButton(onClick = onMiniWindowClick) {
                Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "小窗播放", tint = Color.White)
            }
            IconButton(onClick = { onToggleFullscreen(!isLandscape) }) {
                Icon(
                    if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = if (isLandscape) "退出全屏" else "全屏播放",
                    tint = Color.White,
                )
            }
        }
    }
}

/** 提取或网页加载失败时覆盖视频区域，复用项目统一占位图。 */
@Composable
internal fun BoxScope.ExtractionFailureOverlay(
    title: String,
    message: String,
    onRetry: () -> Unit,
    onViewFullPage: (() -> Unit)?,
) {
    BoxWithConstraints(
        modifier = Modifier
            .matchParentSize()
            .background(Color(0xFF111827))
            .pointerInput(Unit) {
                // 阻止点击穿透到下方失败的网页。
                detectTapGestures(onTap = {})
            },
        contentAlignment = Alignment.Center,
    ) {
        val large = maxHeight > 320.dp
        val availableWidth = maxWidth
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (large) 24.dp else 14.dp),
        ) {
            ImagePlaceholder(
                modifier = Modifier
                    .width(if (large) 220.dp else (availableWidth * 0.30f).coerceIn(72.dp, 140.dp))
                    .aspectRatio(783f / 587f)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Fit,
                portraitContainer = false,
            )
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(if (large) 12.dp else 6.dp),
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    style = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = message,
                    color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentIndigo,
                            contentColor = Color.White,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    ) {
                        Text("重试", maxLines = 1)
                    }
                    if (onViewFullPage != null) {
                        TextButton(
                            onClick = onViewFullPage,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text("查看原网页", color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
