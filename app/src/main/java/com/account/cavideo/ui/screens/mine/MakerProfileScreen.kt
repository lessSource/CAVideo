package com.account.cavideo.ui.screens.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.ui.components.BouncyOverscrollBox
import com.account.cavideo.ui.components.GlassSurface
import com.account.cavideo.ui.components.ImagePlaceholder
import com.account.cavideo.ui.components.PosterVideoCard
import com.account.cavideo.ui.components.StatusPill
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.viewmodel.MainViewModel
import com.account.cavideo.util.debugPrint

/** 搜索列表点击制作商后打开的制作商页：制作商信息 + 作品列表（两列平铺） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MakerProfileScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDetail: (VideoItem) -> Unit,
) {
    val state by viewModel.makerProfileState.collectAsState()
    val videoLayout = viewModel.sourceModeFor(state.sourceId) == AppRuleMode.VIDEO
    // 与演员详情一致：vip 来源两列，其余单列
    val isVip = state.sourceId == "vip"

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
                    text = state.name.ifBlank { "制作商" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "制作商信息与作品",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        val showPager = state.pagingEnabled && (state.works.isNotEmpty() || state.currentPage > 1)
        val listState = rememberLazyListState()
        LaunchedEffect(state.currentPage) {
            listState.scrollToItem(0)
        }
        Box(modifier = Modifier.fillMaxSize()) {
        BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (showPager) 96.dp else 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    val info = state
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (info.pic.isNotBlank()) {
                                    SubcomposeAsyncImage(
                                        model = info.pic,
                                        contentDescription = info.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                        loading = { ImagePlaceholder(modifier = Modifier.fillMaxSize(), portraitContainer = false) },
                                        error = { ImagePlaceholder(modifier = Modifier.fillMaxSize(), portraitContainer = false) },
                                    )
                                } else {
                                    ImagePlaceholder(modifier = Modifier.fillMaxSize(), portraitContainer = false)
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = info.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val tags = listOf(
                                    info.lastDate.takeIf { it.isNotBlank() },
                                    info.videos.takeIf { it.isNotBlank() }?.let { "作品 " + it },
                                ).filterNotNull()
                                if (tags.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        tags.forEach { StatusPill(text = it) }
                                    }
                                }
                            }
                        }
                    }
                }

                val desc = state.desc
                if (desc.isNotBlank()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("作品", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        val worksCountText = state.videos
                            .takeIf { it.isNotBlank() }
                            ?: state.works.size.takeIf { it > 0 }?.toString()

                        if (worksCountText != null) {
                            Text(
                                worksCountText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (state.sourceName.isNotBlank()) {
                            Text(
                                "· " + state.sourceName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (state.isLoading) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("正在加载作品…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else if (state.works.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    state.error ?: "没有找到作品",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(onClick = { viewModel.reloadMakerProfile() }, shape = RoundedCornerShape(12.dp)) {
                                    Text("重新加载")
                                }
                            }
                        }
                    }
                } else {
                    val rows = state.works.chunked(if (isVip) 2 else 1)
                    items(rows.size) { rowIndex ->
                        val row = rows[rowIndex]
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { work ->
                                PosterVideoCard(
                                    item = work,
                                    onClick = {
                                        onOpenDetail(work) },
                                    modifier = if (isVip) Modifier.weight(1f) else Modifier,
                                    videoLayout = videoLayout,
                                    portraitPlaceholder = isVip,
                                )
                            }
                            if (row.size == 1 && isVip) Spacer(Modifier.weight(1f))
                        }
                    }

                }
            }
        }
        if (showPager) {
            GlassSurface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    .fillMaxWidth()
                    .height(55.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val canPrev = state.currentPage > 1 && !state.isLoading
                    val canNext = state.hasNextPage && !state.isLoading
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(percent = 50))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (canPrev) 0.08f else 0.04f))
                            .clickable(enabled = canPrev) { viewModel.previousMakerProfilePage() }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "上一页",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canPrev) 1f else 0.38f),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(percent = 50))
                            .background(AccentIndigo.copy(alpha = 0.88f))
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "第 ${state.currentPage} 页",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(percent = 50))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (canNext) 0.08f else 0.04f))
                            .clickable(enabled = canNext) { viewModel.nextMakerProfilePage() }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "下一页",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canNext) 1f else 0.38f),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        }
    }
}
