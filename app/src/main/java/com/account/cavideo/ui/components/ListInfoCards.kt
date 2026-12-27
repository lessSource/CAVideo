package com.account.cavideo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.account.cavideo.data.model.ListItemKind
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.data.model.listItemKind
import com.account.cavideo.util.debugPrint
import org.json.JSONArray
import org.json.JSONException

/** 用户列表项，对应 Vue 的 UserInfoItem：圆形头像、名字（别名）、作品数 */
@Composable
fun UserInfoCard(
    item: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alias = item.rawFields["alias"].orEmpty()
    val videos = item.rawFields["videos"] ?: item.rawFields["number"].orEmpty()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (item.pic.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = item.pic,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                    loading = {
                        ImagePlaceholder(
                            Modifier.matchParentSize(),
                            portraitContainer = false
                        )
                    },
                    error = {
                        ImagePlaceholder(
                            Modifier.matchParentSize(),
                            portraitContainer = false
                        )
                    },
                )
            } else {
                ImagePlaceholder(Modifier.matchParentSize(), portraitContainer = false)
            }
        }
        Text(
            text = item.name.ifBlank { "未命名" } + if (alias.isNotBlank() && alias != item.name) "（$alias）" else "",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (videos.isNotBlank()) {
            Text(
                text = videos,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}


/** 制作商列表项，对应 Vue 的 MakerInfoItem：图片、名称、最近更新、简介、作品数 */
@Composable
fun MakerInfoCard(
    item: VideoItem,
    onClick: () -> Unit,
    onWorkClick: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lastDate = item.rawFields["lastDate"] ?: item.rawFields["time"] ?: item.date
    val videos = item.rawFields["videos"] ?: item.rawFields["number"].orEmpty()
    val works = parseWorks(item.rawFields["works"], item)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {


        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SubcomposeAsyncImage(
                model = item.pic.ifBlank { null },
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(width = 88.dp, height = 64.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface),
                loading = {
                    ImagePlaceholder(
                        Modifier.matchParentSize(),
                        portraitContainer = false
                    )
                },
                error = { ImagePlaceholder(Modifier.matchParentSize(), portraitContainer = false) },
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name.ifBlank { "" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (lastDate.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = lastDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                if (item.desc.isNotBlank()) {
                    Text(
                        text = item.desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (videos.isNotBlank()) {
                    Text(
                        text = videos,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (works.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                works.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { work ->
                            PosterVideoCard(
                                item = work,
                                onClick = { onWorkClick(work) },   // 关键：传当前 work
                                aspectRatio = 3f / 4f,
                                videoLayout = true,
                                portraitPlaceholder = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        // 奇数个时补一个占位，保持对齐
                        if (rowItems.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

private fun parseWorks(raw: String?, parent: VideoItem): List<VideoItem> {
    if (raw.isNullOrBlank()) return emptyList()
    // works 本身不带来源，打开详情时沿用外面这条制作商的来源。
    val parentSourceId = parent.sourceRuleId.ifBlank { parent.groupLabel }
    val parentGroup = parent.groupLabel.ifBlank { parentSourceId }
    return try {
        val arr = JSONArray(raw)
        List(arr.length()) { i ->
            val o = arr.optJSONObject(i)
                ?: return@List VideoItem(id = "", name = "")
            VideoItem(
                id = o.optString("name"),
                name = o.optString("name"),
                url = o.optString("url"),
                pic = o.optString("pic"),
                sourceRuleId = parentSourceId,
                sourceRuleName = parent.sourceRuleName,
                groupLabel = parentGroup,
            )
        }
    } catch (e: JSONException) {
        emptyList()
    }
}

private fun itemKey(item: VideoItem): String =
    item.sourceRuleId + ":" + item.url.ifBlank { item.id } + ":" + item.name
