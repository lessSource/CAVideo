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
import com.account.cavideo.data.model.VideoItem
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 可扩展列表分发器：按 [ListLayoutType] 渲染网格或单列。
 * 新增样式时只需加枚举值与对应卡片分支。
 */
@Composable
fun VideoListGrid(
    items: List<VideoItem>,
    layout: ListLayoutType,
    onOpenDetail: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
    onLoadMore: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    listState: LazyListState = rememberLazyListState(),
) {
    when (layout) {
        ListLayoutType.DETAIL_LIST -> {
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
                items(items, key = { itemKey(it) }) { item ->
                    DetailListCard(item = item, onClick = { onOpenDetail(item) })
                }
                if (footer != null) {
                    item(key = "footer") { footer() }
                }
            }
        }
        else -> {
            val columns = when (layout) {
                ListLayoutType.PORTRAIT_GRID -> 3
                ListLayoutType.LANDSCAPE_GRID -> 2
                ListLayoutType.FEATURED_GRID -> 2
                ListLayoutType.DETAIL_LIST -> 1
            }
            val videoLayout = layout == ListLayoutType.PORTRAIT_GRID
            val aspect = when (layout) {
                ListLayoutType.PORTRAIT_GRID -> 3f / 4f
                ListLayoutType.FEATURED_GRID -> 16f / 9f
                else -> 16f / 9f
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
                ) { item ->
                    if (layout == ListLayoutType.FEATURED_GRID) {
                        HeroVideoCard(item = item, onClick = { onOpenDetail(item) })
                    } else {
                        PosterVideoCard(
                            item = item,
                            onClick = { onOpenDetail(item) },
                            aspectRatio = aspect,
                            videoLayout = videoLayout,
                            portraitPlaceholder = columns > 1,
                        )
                    }
                }
                if (footer != null) {
                    item(key = "footer", span = { GridItemSpan(columns) }) { footer() }
                }
            }
        }
    }
}

private fun itemKey(item: VideoItem): String =
    item.sourceRuleId + ":" + item.url.ifBlank { item.id } + ":" + item.name
