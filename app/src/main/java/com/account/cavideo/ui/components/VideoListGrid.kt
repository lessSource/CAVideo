package com.account.cavideo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.ListLayoutType
import com.account.cavideo.data.model.ListItemKind
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.data.model.listItemKind
import com.account.cavideo.util.debugPrint
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 列表分发器：容器按 [ListLayoutType] 决定单列或网格列数，每一项再按自身 display（[ListItemKind]）选择卡片。
 * 新增列表项类型时只需加枚举值与 [ListItemCard] 里的卡片分支。
 */
@Composable
fun VideoListGrid(
    items: List<VideoItem>,
    layout: ListLayoutType,
    onOpenDetail: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = 8.dp,
        bottom = 92.dp
    ),
    onLoadMore: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    listState: LazyListState = rememberLazyListState(),
) {
    when (layout) {
        ListLayoutType.VIDEO_LIST_SINGLE -> {
            if (onLoadMore != null) {
                LaunchedEffect(listState, items.size) {
                    snapshotFlow {
                        val info = listState.layoutInfo
                        val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                        last >= (info.totalItemsCount - 3).coerceAtLeast(0)
                    }.distinctUntilChanged().collect { nearEnd ->
                        if (nearEnd) onLoadMore()
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = modifier.fillMaxSize(),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items,  key = { itemKey(it) }) { item ->
                    ListItemCard(
                        item,
                        layout,
                        aspectRatio = 4f / 3f,
                        videoLayout = false,
                        columns = 1,
                        onOpenDetail
                    )
                }
                if (footer != null) {
                    item(key = "footer") { footer() }
                }
            }
        }

        else -> {
            val columns = when (layout) {
                ListLayoutType.USER_GRID -> 3
                ListLayoutType.VIDEO_GRID_1 -> 1
                ListLayoutType.VIDEO_GRID_2 -> 2
                ListLayoutType.VIDEO_LIST_SINGLE -> 1
            }
            debugPrint("layout")
            debugPrint(layout)
            val videoLayout = layout == ListLayoutType.VIDEO_GRID_2
            val aspect = when (layout) {
                // 竖向海报 / 竖版网格：3:4
                ListLayoutType.VIDEO_GRID_2 -> 3f / 4f
                // 用户网格（每行三格）：按你的卡片比例，示例给 3:4；若用户头像是方形/圆形，改 1f
                ListLayoutType.USER_GRID -> 3f / 4f
                // 视频一列：横图 16:9 或 4:3，按卡片设计定
                ListLayoutType.VIDEO_GRID_1 -> 4f / 3f
                // 单列图文走 LazyColumn 分支，这里其实用不到；给个兜底
                ListLayoutType.VIDEO_LIST_SINGLE -> 4f / 3f
            }
            if (onLoadMore != null) {
                LaunchedEffect(gridState, items.size) {
                    snapshotFlow {
                        val info = gridState.layoutInfo
                        val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                        last >= (info.totalItemsCount - columns * 2).coerceAtLeast(0)
                    }.distinctUntilChanged().collect { nearEnd ->
                        if (nearEnd) onLoadMore()
                    }
                }
            }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns),
                modifier = modifier.fillMaxSize(),
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(
                    items = items,
                    key = { itemKey(it) },
                    span = { item ->
                        if (item.listItemKind == ListItemKind.MAKER) GridItemSpan(maxLineSpan) else GridItemSpan(
                            1
                        )
                    },
                ) { item ->
                    ListItemCard(item, layout, aspect, videoLayout, columns, onOpenDetail)
                }
                if (footer != null) {
                    item(key = "footer", span = { GridItemSpan(columns) }) { footer() }
                }
            }
        }
    }
}

@Composable
private fun ListItemCard(
    item: VideoItem,
    layout: ListLayoutType,
    aspectRatio: Float,
    videoLayout: Boolean,
    columns: Int,
    onOpenDetail: (VideoItem) -> Unit,
) {
    val onClick = { onOpenDetail(item) }
    when (item.listItemKind) {
        ListItemKind.USER -> UserInfoCard(item = item, onClick = onClick)
        ListItemKind.MAKER -> MakerInfoCard(
            item = item,
            onClick = onClick,
            onWorkClick = { work ->
                onOpenDetail(work)
            },
        )
        ListItemKind.VIDEO -> when (layout) {
            ListLayoutType.VIDEO_LIST_SINGLE -> DetailListCard(item = item, onClick = onClick)
            ListLayoutType.USER_GRID -> HeroVideoCard(item = item, onClick = onClick)
            else -> PosterVideoCard(
                item = item,
                onClick = onClick,
                aspectRatio = aspectRatio,
                videoLayout = videoLayout,
                portraitPlaceholder = columns > 1,
            )
        }
    }
}

private fun itemKey(item: VideoItem): String =
    item.sourceRuleId + ":" + item.url.ifBlank { item.id } + ":" + item.name
