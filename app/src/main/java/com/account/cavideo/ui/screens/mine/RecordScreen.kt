package com.account.cavideo.ui.screens.mine

import com.account.cavideo.ui.components.BouncyOverscrollBox

import com.account.cavideo.ui.components.pageRootBackground
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.data.model.WatchHistoryItem
import com.account.cavideo.ui.components.EmptyStateCard
import com.account.cavideo.ui.components.PosterVideoCard
import com.account.cavideo.ui.viewmodel.MainViewModel

/**
 * Inspired by CAFiction's CARecordMagicViewController (历史 + 收藏).
 */
@Composable
fun RecordScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDetail: (VideoItem) -> Unit,
    onResumePlay: (WatchHistoryItem) -> Unit,
) {
    val history by viewModel.watchHistory.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding()
            // 外层不再统一留出系统导航栏高度，这里自行避开底部手势条/导航栏
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "记录",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "观看历史与我的收藏",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selectedTab == 0 && history.isNotEmpty()) {
                TextButton(onClick = { viewModel.clearHistory() }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("清空历史")
                }
            }
        }

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                label = { Text("观看历史 (${history.size})") },
            )
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                label = { Text("我的收藏 (${favorites.size})") },
            )
        }

        Spacer(Modifier.height(8.dp))

        if (selectedTab == 0) {
            if (history.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.History,
                    title = "暂无观看历史",
                    subtitle = "浏览视频详情或播放影片后，这里会自动记录进度，支持一键续播",
                )
            } else {
                BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(history, key = { it.id }) { item ->
                            Column {
                                PosterVideoCard(
                                    item = item.toVideoItem(),
                                    onClick = { onOpenDetail(item.toVideoItem()) },
                                    progress = if (item.durationMs > 0L) item.progressFraction else null,
                                    onDelete = { viewModel.removeHistoryItem(item.id) },
                                    videoLayout = viewModel.sourceModeFor(item.sourceRuleId, item.groupLabel) == AppRuleMode.VIDEO,
                                )
                                if (item.playUrl.isNotBlank()) {
                                    Text(
                                        text = "继续播放" + if (item.episodeName.isNotBlank()) " · " + item.episodeName else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(top = 4.dp, start = 4.dp)
                                            .clickable { onResumePlay(item) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (favorites.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.BookmarkBorder,
                    title = "还没有收藏的影片",
                    subtitle = "在视频详情页点击「收藏/追剧」即可加入片单",
                )
            } else {
                BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(favorites, key = { it.id }) { fav ->
                            PosterVideoCard(
                                item = fav.toVideoItem(),
                                onClick = { onOpenDetail(fav.toVideoItem()) },
                                videoLayout = viewModel.sourceModeFor(fav.sourceRuleId, fav.groupLabel) == AppRuleMode.VIDEO,
                            )
                        }
                    }
                }
            }
        }
    }
}

