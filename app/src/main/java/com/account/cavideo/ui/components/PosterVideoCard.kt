package com.account.cavideo.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose
import java.util.Locale

/**
 * 按 Vue WorkBench 的 AppPreviewVideo 卡片还原：
 * 卡片圆角 10px、内边距 8px、1px 边框；图片圆角 6px，按图片自身比例展示；
 * 四角角标：左上 date、右上 type、左下 name、右下 duration；
 * 图片下方依次是 desc（最多 3 行）与 remark。
 * 点击图片查看大图，点击卡片其它区域进入详情。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterVideoCard(
    item: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    aspectRatio: Float = 0f,
    progress: Float? = null,
    onDelete: (() -> Unit)? = null,
) {
    var previewVisible by remember { mutableStateOf(false) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cardColor = if (dark) Color(0xFF151922) else Color(0xFFFCFCFD)
    val borderColor = if (dark) Color(0xFF2A3140) else Color(0xFFE3E7EF)
    val textColor = if (dark) Color(0xFFE8EBF2) else Color(0xFF1B2330)
    val mutedColor = if (dark) Color(0xFF97A0B2) else Color(0xFF6C7585)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(cardColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            val imageModifier = Modifier
                .fillMaxWidth()
                .then(if (aspectRatio > 0f) Modifier.aspectRatio(aspectRatio) else Modifier)
                .combinedClickable(
                    onClick = {
                        if (item.pic.isNotBlank()) previewVisible = true else onClick()
                    },
                    onLongClick = {
                        if (item.pic.isNotBlank()) previewVisible = true
                    },
                )
            if (item.pic.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = item.pic,
                    contentDescription = item.name,
                    contentScale = ContentScale.FillWidth,
                    modifier = imageModifier,
                    loading = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    },
                    error = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("暂无封面", color = mutedColor, fontSize = 12.sp)
                        }
                    },
                )
            } else {
                Box(
                    modifier = imageModifier.aspectRatio(16f / 9f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("暂无封面", color = mutedColor, fontSize = 12.sp)
                }
            }

            if (item.date.isNotBlank()) {
                VueCorner(item.date, Alignment.TopStart)
            }
            if (item.type.isNotBlank()) {
                VueCorner(item.type, Alignment.TopEnd, background = Color(0xFFB36400))
            }
            if (item.name.isNotBlank()) {
                VueCorner(
                    item.name,
                    Alignment.BottomStart,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, end = if (item.duration.isNotBlank()) 58.dp else 6.dp, bottom = 6.dp),
                    placed = true,
                )
            }
            if (item.duration.isNotBlank()) {
                VueCorner(item.duration, Alignment.BottomEnd)
            }
            if (onDelete != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = if (item.type.isNotBlank()) 28.dp else 6.dp, end = 6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "删除",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        if (progress != null && progress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(borderColor),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }

        if (item.desc.isNotBlank()) {
            Text(
                text = item.desc,
                color = textColor,
                fontSize = 12.sp,
                lineHeight = 17.4.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (item.remark.isNotBlank()) {
            Text(
                text = item.remark,
                color = mutedColor,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }

    if (previewVisible) {
        ImageLightboxDialog(
            imageUrl = item.pic,
            onDismiss = { previewVisible = false },
        )
    }
}

@Composable
private fun BoxScope.VueCorner(
    text: String,
    alignment: Alignment,
    background: Color = Color.Black.copy(alpha = 0.55f),
    modifier: Modifier = Modifier,
    placed: Boolean = false,
) {
    val placement = if (placed) {
        modifier
    } else {
        Modifier
            .align(alignment)
            .padding(6.dp)
    }
    Text(
        text = text,
        color = Color.White,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = placement
            .clip(RoundedCornerShape(3.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
