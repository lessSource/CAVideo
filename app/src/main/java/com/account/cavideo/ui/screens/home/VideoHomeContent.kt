package com.account.cavideo.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.account.cavideo.data.engine.VideoHomeParser
import com.account.cavideo.data.model.VideoHomeCategory
import com.account.cavideo.data.model.VideoHomeCategoryState
import com.account.cavideo.data.model.VideoHomeData
import com.account.cavideo.data.model.VideoHomeFilterConfig
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.ui.components.BouncyOverscrollBox
import com.account.cavideo.ui.components.ImagePlaceholder
import com.account.cavideo.ui.components.PosterVideoCard
import kotlinx.coroutines.launch

@Composable
fun VideoHomeContent(
    videoHome: VideoHomeData,
    categoryStates: Map<String, VideoHomeCategoryState>,
    columns: Int,
    videoLayout: Boolean,
    onOpenDetail: (VideoItem) -> Unit,
    onEnsureCategoryLoaded: (String) -> Unit,
    onRefreshCategory: (String) -> Unit,
    onLoadMoreCategory: (String) -> Unit,
    onRefreshHome: () -> Unit,
    homeRefreshing: Boolean,
    onLoadMoreHome: () -> Unit,
    homeLoadingMore: Boolean,
    homeCanLoadMore: Boolean,
    homePage: Int,
    onSelectFilter: (categoryName: String, paramKey: String, optionId: String) -> Unit,
    onOpenCategoryMore: (categoryName: String, categoryId: String, categoryUrl: String) -> Unit,
) {
    val tabs = remember(videoHome) { listOf("全部") + videoHome.categories.map { it.name } }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    val tabRowState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // 只加载已落定的分类页；滑动或点击跨页经过的中间页不发请求，避免过渡帧里密集更新状态
    LaunchedEffect(pagerState, videoHome) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            videoHome.categories.getOrNull(page - 1)?.let { onEnsureCategoryLoaded(it.name) }
        }
    }

    // 顶部 Tab 跟随目标页，点击后立即高亮
    val selectedTab by remember { derivedStateOf { pagerState.targetPage } }
    LaunchedEffect(selectedTab, tabs.size) {
        if (selectedTab in tabs.indices) tabRowState.animateScrollToItem(selectedTab)
    }

    // 相邻页平滑切换；跨多页直接跳转，避免动画滚过中间每一页并逐页组合列表
    suspend fun switchTo(index: Int) {
        if (kotlin.math.abs(index - pagerState.currentPage) > 1) pagerState.scrollToPage(index)
        else pagerState.animateScrollToPage(index)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            state = tabRowState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(tabs, key = { idx, title -> "$idx:$title" }) { index, title ->
                val selected = selectedTab == index
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        )
                        .clickable {
                            scope.launch { switchTo(index) }
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { page ->
                if (page == 0) "overview" else videoHome.categories.getOrNull(page - 1)?.let { "$page:${it.name}" } ?: "page:$page"
            },
        ) { page ->
            if (page == 0) {
                VideoHomeOverviewPage(
                    videoHome = videoHome,
                    columns = columns,
                    videoLayout = videoLayout,
                    onOpenDetail = onOpenDetail,
                    onOpenCategoryMore = { categoryName, categoryId, categoryUrl ->
                        val targetIdx = videoHome.categories.indexOfFirst {
                            it.name == categoryName || (categoryId.isNotBlank() && it.id == categoryId)
                        }
                        if (targetIdx >= 0) {
                            scope.launch { switchTo(targetIdx + 1) }
                        } else {
                            onOpenCategoryMore(categoryName, categoryId, categoryUrl)
                        }
                    },
                    refreshing = homeRefreshing,
                    onRefresh = onRefreshHome,
                    onLoadMore = onLoadMoreHome,
                    loadingMore = homeLoadingMore,
                    canLoadMore = homeCanLoadMore,
                    currentPage = homePage,
                )
            } else {
                val category = videoHome.categories.getOrNull(page - 1)
                if (category != null) {
                    VideoHomeCategoryPage(
                        category = category,
                        filterConfig = videoHome.filterFor(category.name),
                        state = categoryStates[category.name],
                        columns = columns,
                        videoLayout = videoLayout,
                        onOpenDetail = onOpenDetail,
                        onRetry = { onRefreshCategory(category.name) },
                        onRefresh = { onRefreshCategory(category.name) },
                        onLoadMore = { onLoadMoreCategory(category.name) },
                        onSelectFilter = { paramKey, optionId ->
                            onSelectFilter(category.name, paramKey, optionId)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoHomeOverviewPage(
    videoHome: VideoHomeData,
    columns: Int,
    videoLayout: Boolean,
    onOpenDetail: (VideoItem) -> Unit,
    onOpenCategoryMore: (categoryName: String, categoryId: String, categoryUrl: String) -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    loadingMore: Boolean,
    canLoadMore: Boolean,
    currentPage: Int,
) {
    val gridState = rememberLazyGridState()
    LaunchedEffect(gridState, canLoadMore) {
        if (!canLoadMore) return@LaunchedEffect
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }.collect { nearEnd -> if (nearEnd) onLoadMore() }
    }
    BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
      PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
      ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (videoHome.hot.isNotEmpty()) {
                item(key = "header-hot", span = { GridItemSpan(columns) }) {
                    SectionHeader(title = "热门")
                }
                videoHomeSectionItems(
                    prefix = "hot",
                    items = videoHome.hot,
                    firstFull = videoHome.hotFirstFull,
                    columns = columns,
                    videoLayout = videoLayout,
                    onOpenDetail = onOpenDetail,
                )
            }

            videoHome.categories.forEachIndexed { catIndex, category ->
                item(key = "header-cat-$catIndex-${category.name}", span = { GridItemSpan(columns) }) {
                    SectionHeader(
                        title = category.name,
                        actionLabel = "更多",
                        onAction = { onOpenCategoryMore(category.name, category.id, category.url) },
                    )
                }
                if (category.works.isNotEmpty()) {
                    videoHomeSectionItems(
                        prefix = "cat:$catIndex",
                        items = category.works,
                        firstFull = category.firstFull,
                        columns = columns,
                        videoLayout = videoLayout,
                        onOpenDetail = onOpenDetail,
                    )
                }
            }

            if (loadingMore || (!canLoadMore && currentPage > 1)) {
                item(key = "paging-overview", span = { GridItemSpan(columns) }) {
                    HomePagingFooter(
                        loadingMore = loadingMore,
                        endText = if (!loadingMore) "没有更多了" else null,
                    )
                }
            }
        }
        ScrollToTopButton(gridState)
      }
    }
}

@Composable
private fun VideoHomeCategoryPage(
    category: VideoHomeCategory,
    filterConfig: VideoHomeFilterConfig?,
    state: VideoHomeCategoryState?,
    columns: Int,
    videoLayout: Boolean,
    onOpenDetail: (VideoItem) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSelectFilter: (paramKey: String, optionId: String) -> Unit,
) {
    val displayItems = state?.items.orEmpty()
    // 分类第一页尚未加载时显示加载中，而不是先闪一下「暂无内容」
    val awaitingLoad = displayItems.isEmpty() && state?.hasLoaded != true && state?.error == null
    val selectedFilters = state?.selectedFilters.orEmpty()
    val gridState = rememberLazyGridState()
    val canLoadMore = state?.canLoadMore == true
    LaunchedEffect(gridState, canLoadMore) {
        if (!canLoadMore) return@LaunchedEffect
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }.collect { nearEnd -> if (nearEnd) onLoadMore() }
    }

    BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
      PullToRefreshBox(
        isRefreshing = state?.isRefreshing == true,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
      ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (filterConfig != null && filterConfig.hasOptions) {
                item(key = "filters-${category.name}", span = { GridItemSpan(columns) }) {
                    VideoHomeFilterBar(
                        categoryName = category.name,
                        filterConfig = filterConfig,
                        selectedFilters = selectedFilters,
                        onSelectFilter = onSelectFilter,
                    )
                }
            }

            if (state?.isLoading == true && state.isRefreshing.not() && displayItems.isNotEmpty()) {
                item(key = "loading-bar-${category.name}", span = { GridItemSpan(columns) }) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(RoundedCornerShape(999.dp)),
                    )
                }
            }

            when {
                (state?.isLoading == true || awaitingLoad) && displayItems.isEmpty() -> {
                    item(key = "loading-${category.name}", span = { GridItemSpan(columns) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        }
                    }
                }

                state?.error != null && displayItems.isEmpty() -> {
                    item(key = "error-${category.name}", span = { GridItemSpan(columns) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = state.error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(12.dp)) {
                                Text("重试")
                            }
                        }
                    }
                }

                displayItems.isEmpty() -> {
                    item(key = "empty-${category.name}", span = { GridItemSpan(columns) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "当前分类暂无内容",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                else -> {
                    videoHomeSectionItems(
                        prefix = "catpage:${category.name}",
                        items = displayItems,
                        firstFull = category.firstFull,
                        columns = columns,
                        videoLayout = videoLayout,
                        onOpenDetail = onOpenDetail,
                    )
                    if (state != null && displayItems.isNotEmpty() && (state.isLoadingMore || (!state.canLoadMore && state.hasLoaded && state.currentPage > 1))) {
                        item(key = "paging-${category.name}", span = { GridItemSpan(columns) }) {
                            HomePagingFooter(
                                loadingMore = state.isLoadingMore,
                                endText = if (!state.isLoadingMore) "没有更多了" else null,
                            )
                        }
                    }
                }
            }
        }
        ScrollToTopButton(gridState)
      }
    }
}

/** 列表底部的加载更多 / 已到底提示 */
@Composable
internal fun HomePagingFooter(loadingMore: Boolean, endText: String?) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loadingMore) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("正在加载更多…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (endText != null) {
            Text(endText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun LazyGridScope.videoHomeSectionItems(
    prefix: String,
    items: List<VideoItem>,
    firstFull: Boolean,
    columns: Int,
    videoLayout: Boolean,
    onOpenDetail: (VideoItem) -> Unit,
) {
    if (items.isEmpty()) return
    val gridItems = if (firstFull) {
        val first = items.first()
        item(key = "$prefix:featured:${first.id}", span = { GridItemSpan(columns) }) {
            FeaturedHomeVideoCard(item = first, onClick = { onOpenDetail(first) })
        }
        items.drop(1)
    } else {
        items
    }
    itemsIndexed(gridItems, key = { idx, item -> "$prefix:$idx:${item.id}" }) { _, item ->
        PosterVideoCard(item = item, onClick = { onOpenDetail(item) }, videoLayout = videoLayout, portraitPlaceholder = columns > 1)
    }
}

@Composable
private fun FeaturedHomeVideoCard(
    item: VideoItem,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val badge = item.type.ifBlank { item.remark }.ifBlank { item.corner }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)),
        ) {
            if (item.pic.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.pic)
                        .crossfade(true)
                        .build(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = {
                        ImagePlaceholder(modifier = Modifier.fillMaxSize(), portraitContainer = false)
                    },
                    error = {
                        ImagePlaceholder(modifier = Modifier.fillMaxSize(), portraitContainer = false)
                    },
                )
            } else {
                ImagePlaceholder(modifier = Modifier.fillMaxSize(), portraitContainer = false)
            }
            if (badge.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.desc.isNotBlank()) {
                Text(
                    text = item.desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun VideoHomeFilterBar(
    categoryName: String,
    filterConfig: VideoHomeFilterConfig,
    selectedFilters: Map<String, String>,
    onSelectFilter: (paramKey: String, optionId: String) -> Unit,
) {
    val groups = filterConfig.groups.filter { it.options.isNotEmpty() }
    val collapsible = groups.size > 1
    // 每个分类各自记住折叠状态，默认展开；只有一组筛选时不显示折叠入口
    var collapsed by rememberSaveable(categoryName) { mutableStateOf(false) }

    // 外层不用 spacedBy：AnimatedVisibility 收起动画结束、节点移除时，外部间距会突然消失导致末尾跳动
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
    ) {
        if (collapsible) {
            // 头部栏固定在筛选区顶部，展开 / 收起按钮位置不变
            val summary = groups.joinToString(" / ") { group ->
                val id = VideoHomeParser.effectiveSelection(group, selectedFilters)
                group.options.firstOrNull { it.id == id }?.name ?: group.options.firstOrNull()?.name.orEmpty()
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { collapsed = !collapsed }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "筛选 · $summary",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (collapsed) "展开 ▾" else "收起 ▴",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
        AnimatedVisibility(
            visible = !collapsible || !collapsed,
            enter = expandVertically(
                animationSpec = tween(200, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = tween(160)),
            exit = shrinkVertically(
                animationSpec = tween(200, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = tween(150)),
        ) {
            // 头部栏与筛选行之间的间距放在动画内部，收起时随高度一起平滑缩到 0
            Column(
                modifier = Modifier.padding(top = if (collapsible) 6.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                groups.forEach { group ->
                    val currentId = VideoHomeParser.effectiveSelection(group, selectedFilters)
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // 只显示配置里的选项：需要「全部」时由配置自己提供（如 { "id": "", "name": "全部" }）
                        items(group.options, key = { opt -> "${group.paramKey}:${opt.id}:${opt.name}" }) { option ->
                            val selected = currentId == option.id
                            FilterChipItem(
                                label = option.name,
                                selected = selected,
                                onClick = { onSelectFilter(group.paramKey, option.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 列表向下滚动一段后浮现的回到顶部按钮，需放在 Box 内 */
@Composable
internal fun BoxScope.ScrollToTopButton(gridState: LazyGridState) {
    val visible by remember { derivedStateOf { gridState.firstVisibleItemIndex >= 4 } }
    val scope = rememberCoroutineScope()
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            // 避开悬浮玻璃底栏：系统导航栏 + 底栏底部间距 10dp + 底栏高 60dp + 间距 16dp
            .navigationBarsPadding()
            .padding(end = 16.dp, bottom = 66.dp),
        enter = fadeIn() + scaleIn(initialScale = 0.8f),
        exit = fadeOut() + scaleOut(targetScale = 0.8f),
    ) {
        SmallFloatingActionButton(
            onClick = { scope.launch { gridState.animateScrollToItem(0) } },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "回到顶部")
        }
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
