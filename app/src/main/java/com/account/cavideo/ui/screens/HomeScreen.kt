package com.account.cavideo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.ui.components.BouncyOverscrollBox
import com.account.cavideo.ui.components.EmptyStateCard
import com.account.cavideo.ui.components.HeroVideoCard
import com.account.cavideo.ui.components.PosterVideoCard
import com.account.cavideo.ui.components.ShimmerVideoGrid
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.viewmodel.MainViewModel

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit,
    onOpenDetail: (VideoItem) -> Unit,
    onOpenRuleManager: () -> Unit,
    onOpenHomeSourceSettings: () -> Unit,
) {
    val homeState by viewModel.homeState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val rules by viewModel.rules.collectAsState()
    val configured = settings.homeDataSource.isConfigured
    val sourceLabel = when (settings.homeDataSource.mode) {
        com.account.cavideo.data.model.HomeDataSourceMode.RULE ->
            rules.firstOrNull { it.id == settings.homeDataSource.ruleId }?.name ?: "规则已失效"
        com.account.cavideo.data.model.HomeDataSourceMode.API -> "自定义接口"
        com.account.cavideo.data.model.HomeDataSourceMode.NONE -> "未配置数据源"
    }

    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    // 首页列数由「首页数据源」里的手动设置决定，未设置时按规则默认值（whats 开头 1 列，其余 2 列）
    val columns = settings.homeColumnsFor(rules).coerceAtLeast(1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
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
                        text = sourceLabel,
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

            homeState.needsConversion -> {
                EmptyStateCard(
                    icon = Icons.Rounded.Tune,
                    title = "当前数据源需要配置转换模型后才能在首页显示",
                    subtitle = "首页只显示「视频信息」模型的列表。其他规则或自定义接口需要先在首页数据源中配置转换模型。",
                    primaryActionLabel = "去配置转换模型",
                    onPrimaryAction = onOpenHomeSourceSettings,
                )
            }

            homeState.isLoading && homeState.items.isEmpty() -> {
                ShimmerVideoGrid(columns = columns)
            }

            homeState.error != null && homeState.items.isEmpty() -> {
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
                BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(homeState.items, key = { it.id }) { item ->
                            PosterVideoCard(item = item, onClick = { onOpenDetail(item) })
                        }
                        item(span = { GridItemSpan(columns) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (homeState.isLoadingMore) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                                } else {
                                    OutlinedButton(
                                        onClick = { viewModel.loadNextHomePage() },
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Text("加载下一页（第 " + (homeState.currentPage + 1) + " 页）")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
