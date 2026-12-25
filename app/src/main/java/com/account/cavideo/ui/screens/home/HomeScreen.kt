package com.account.cavideo.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.ui.components.BouncyOverscrollBox
import com.account.cavideo.ui.components.EmptyStateCard
import com.account.cavideo.ui.components.PosterVideoCard
import com.account.cavideo.ui.components.ShimmerVideoGrid
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.viewmodel.MainViewModel
import com.account.cavideo.util.debugPrint

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit,
    onOpenFixedList: (sourceId: String, title: String, listTarget: String, overrideUrl: String, categoryTypeId: String, initialFilters: Map<String, String>) -> Unit,
    onOpenDetail: (VideoItem) -> Unit,
    onOpenRuleManager: () -> Unit,
    onOpenHomeSourceSettings: () -> Unit,
) {
    val homeState by viewModel.homeState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val sources by viewModel.sources.collectAsState()
    val homeSource = viewModel.activeHomeSource()
    val configured = homeSource != null
    val sourceLabel = homeSource?.name ?: "未配置站点源"
    val ruleMode = homeSource?.mode ?: AppRuleMode.VIDEO
    val videoLayout = ruleMode == AppRuleMode.VIDEO
    val columns = if (videoLayout) 2 else settings.homeColumnsFor(sources).coerceAtLeast(1)

    Column(modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding(),
    ) {
        Row(modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "发现",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = sourceLabel + " · " + ruleMode.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onOpenSearch) {
                Icon(Icons.Rounded.Search, contentDescription = "搜索")
            }
            IconButton(onClick = onOpenHomeSourceSettings) {
                Icon(Icons.Rounded.Tune, contentDescription = "首页数据源设置")
            }
            IconButton(onClick = { viewModel.refreshHome() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新")
            }
        }

        when {
            !configured -> {
                EmptyStateCard(
                    icon = Icons.Rounded.Tune,
                    title = "还没有配置首页数据源",
                    subtitle = "首页内容来自你指定的一条规则，或一个自定义接口。规则搜索请到搜索页使用。",
                    primaryActionLabel = "去配置首页数据源",
                    onPrimaryAction = onOpenHomeSourceSettings,
                )
            }

            homeState.isLoading && homeState.items.isEmpty() && homeState.videoHome == null -> {
                val aspectRatio = if (columns > 1) 3f / 4f else 4f / 3f
                ShimmerVideoGrid(columns = columns, aspectRatio = aspectRatio)
            }

            homeState.error != null && homeState.items.isEmpty() && homeState.videoHome == null -> {
                EmptyStateCard(
                    icon = Icons.Rounded.CloudOff,
                    title = "内容加载失败",
                    subtitle = homeState.error ?: "请检查网络或首页数据源配置",
                    primaryActionLabel = "重新加载",
                    onPrimaryAction = { viewModel.refreshHome() },
                    secondaryActionLabel = "修改首页数据源",
                    onSecondaryAction = onOpenHomeSourceSettings,
                )
            }

            homeState.videoHome != null -> {
                VideoHomeContent(
                    videoHome = homeState.videoHome!!,
                    categoryStates = homeState.categoryStates,
                    columns = columns,
                    videoLayout = videoLayout,
                    onOpenDetail = onOpenDetail,
                    onEnsureCategoryLoaded = { viewModel.loadVideoHomeCategory(it) },
                    onRefreshCategory = { viewModel.loadVideoHomeCategory(it, force = true, isRefresh = true) },
                    onLoadMoreCategory = { viewModel.loadNextVideoHomeCategoryPage(it) },
                    onRefreshHome = { viewModel.refreshHome() },
                    homeRefreshing = homeState.isLoading,
                    onLoadMoreHome = { viewModel.loadNextHomePage() },
                    homeLoadingMore = homeState.isLoadingMore,
                    homeCanLoadMore = homeState.canLoadMore,
                    homePage = homeState.currentPage,
                    onSelectFilter = { cat, key, id -> viewModel.selectVideoHomeFilter(cat, key, id) },
                    onOpenCategoryMore = { name, id, url ->
                        val sourceId = homeSource?.id.orEmpty()
                        val catState = homeState.categoryStates[name]
                        // 带首页筛选模板（含占位符）进入，列表页改筛选 / 翻页时才能按当前选择重新生成地址
                        val home = homeState.videoHome
                        val cfg = home?.filterFor(name)
                        val cat = home?.categories?.firstOrNull { it.name == name }
                        val template = when {
                            cfg != null && cfg.urlTemplate.contains('{') -> cfg.urlTemplate
                            cfg != null && cfg.defaultUrl.contains('{') -> cfg.defaultUrl
                            cat != null && cat.url.contains('{') -> cat.url
                            else -> ""
                        }
                        val overrideUrl = template.ifBlank { catState?.activeUrl?.takeIf { it.isNotBlank() } ?: url }
                        val filters = catState?.selectedFilters.orEmpty()
                        onOpenFixedList(sourceId, name, "category", overrideUrl, id, filters)
                    },
                )
            }

            homeState.items.isEmpty() -> {
                EmptyStateCard(
                    icon = Icons.Rounded.Tune,
                    title = "当前数据源暂无内容",
                    subtitle = "可以刷新重试，或更换首页数据源",
                    primaryActionLabel = "刷新",
                    onPrimaryAction = { viewModel.refreshHome() },
                    secondaryActionLabel = "修改首页数据源",
                    onSecondaryAction = onOpenHomeSourceSettings,
                )
            }

            else -> {
                val gridState = rememberLazyGridState()
                LaunchedEffect(gridState) {
                    snapshotFlow {
                        val info = gridState.layoutInfo
                        val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
                    }.collect { nearEnd -> if (nearEnd) viewModel.loadNextHomePage() }
                }
                BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
                  PullToRefreshBox(
                    isRefreshing = homeState.isLoading,
                    onRefresh = { viewModel.refreshHome() },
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
                        items(homeState.items, key = { it.id }) { item ->
                            debugPrint(columns)
                            PosterVideoCard(item = item, onClick = { onOpenDetail(item) }, videoLayout = videoLayout, portraitPlaceholder = columns > 1)
                        }
                        if (homeState.isLoadingMore || !homeState.canLoadMore) {
                            item(span = { GridItemSpan(columns) }) {
                                HomePagingFooter(
                                    loadingMore = homeState.isLoadingMore,
                                    endText = if (!homeState.isLoadingMore) "没有更多了" else null,
                                )
                            }
                        }
                    }
                    ScrollToTopButton(gridState)
                  }
                }
            }
        }
    }
}
