package com.account.cavideo.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.ui.theme.LocalDarkTheme


/**
 * 按 Vue WorkBench 的 AppPreviewVideo 卡片还原：
 * 点击图片查看大图，点击卡片其它区域进入详情。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HeroVideoCard(
    item: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    onDelete: (() -> Unit)? = null,
) {
    val dark = LocalDarkTheme.current
    val cardColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    val borderColor =
        if (dark) Color(0xFF2A3140).copy(alpha = 0.3f) else Color(0xFFE3E7EF).copy(alpha = 0.3f)
    val textColor = if (dark) Color(0xFFE8EBF2) else Color(0xFF1B2330)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(cardColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            val imageModifier = Modifier
                .fillMaxWidth()
                .then(Modifier.aspectRatio(1f))
                .combinedClickable(
                    onClick = {
                        onClick()
                    },
                )
            val placeholderModifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
            if (item.pic.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = item.pic,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = imageModifier,
                    loading = {
                        ImagePlaceholder(
                            modifier = placeholderModifier,
                        )
                    },
                    error = {
                        ImagePlaceholder(
                            modifier = placeholderModifier,
                        )
                    },
                )
            } else {
                ImagePlaceholder(
                    modifier = placeholderModifier,
                )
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

        Text(
            text = item.name,
            color = textColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            minLines = 1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )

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
    }
}
