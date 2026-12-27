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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import java.time.LocalDate
import java.time.Period
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.String

/** 详情页点击演员/用户后打开的用户页：用户信息 + 作品列表（两列平铺） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserProfileScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDetail: (VideoItem) -> Unit,
) {
    val state by viewModel.userProfileState.collectAsState()
    val videoLayout = viewModel.sourceModeFor(state.sourceId) == AppRuleMode.VIDEO
    val isVip = state.sourceId == "vip"
    val actor = state.actor
    debugPrint(state.info, "state")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding(),
        // 外层不再统一留出系统导航栏高度，这里自行避开底部手势条/导航栏
//            .navigationBarsPadding(),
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
                    text = state.info?.name?.ifBlank { null } ?: actor?.name ?: "用户",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (state.fromSearch) "按名字搜索到的相关作品" else "用户信息与作品",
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
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = if (showPager) 96.dp else 32.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        val info = state.info ?: actor
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (info != null && info.pic.isNotBlank()) {
                                        SubcomposeAsyncImage(
                                            model = info.pic,
                                            contentDescription = info.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                            loading = {
                                                ImagePlaceholder(
                                                    modifier = Modifier.fillMaxSize(),
                                                    portraitContainer = false
                                                )
                                            },
                                            error = {
                                                ImagePlaceholder(
                                                    modifier = Modifier.fillMaxSize(),
                                                    portraitContainer = false
                                                )
                                            },
                                        )
                                    } else {
                                        ImagePlaceholder(
                                            modifier = Modifier.fillMaxSize(),
                                            portraitContainer = false
                                        )
                                    }
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = info?.name.orEmpty(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (info != null && info.alias.isNotBlank() && info.alias != info.name) {
                                        Text(
                                            text = info.alias,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val tags = if (info == null) emptyList() else listOf(
                                        info.age.takeIf { it.isNotBlank() }?.let { "生日 " + it },
                                        info.age.takeIf { it.isNotBlank() }
                                            ?.let { "年龄 " + calcAge(it) },
                                        info.bust.takeIf { it.isNotBlank() }?.let { "胸围 " + it },
                                        info.hip.takeIf { it.isNotBlank() }?.let { "臀围 " + it },
                                        info.waist.takeIf { it.isNotBlank() }?.let { "腰围 " + it },
                                        info.height.takeIf { it.isNotBlank() }
                                            ?.let { "身高 " + it },
                                        info.videos.takeIf { it.isNotBlank() }
                                            ?.let { "作品 " + it },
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

                    val desc = (state.info ?: actor)?.desc.orEmpty()
                    if (desc.isNotBlank()) {
                        item {
                            var descExpanded by rememberSaveable(desc) { mutableStateOf(false) }
                            var descOverflow by rememberSaveable(desc) { mutableStateOf(false) }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = if (descExpanded) Int.MAX_VALUE else 3,
                                        overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { result ->
                                            if (!descExpanded) {
                                                descOverflow = result.hasVisualOverflow
                                            }
                                        },
                                    )
                                    if (descOverflow || descExpanded) {
                                        Text(
                                            text = if (descExpanded) "收起" else "展开",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .align(Alignment.End)
                                                .clickable { descExpanded = !descExpanded }
                                                .padding(top = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "作品",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            val info = state.info ?: actor
                            val worksCountText = info?.videos
                                ?.takeIf { it.isNotBlank() }
                                ?: state.works.size.takeIf { it > 0 }?.toString()

                            if (worksCountText != null) {
                                Text(
                                    text = worksCountText,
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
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
                                    OutlinedButton(
                                        onClick = { viewModel.reloadUserProfile() },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("重新加载")
                                    }
                                }
                            }
                        }
                    } else {
                        val rows = state.works.chunked(if (isVip) 2 else 1)
                        items(rows.size) { rowIndex ->
                            val row = rows[rowIndex]
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                row.forEach { work ->
                                    PosterVideoCard(
                                        item = work,
                                        onClick = { onOpenDetail(work) },
                                        modifier = if (isVip) Modifier.weight(1f) else Modifier,
                                        videoLayout = videoLayout,
                                        portraitPlaceholder = isVip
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
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        .fillMaxWidth()
                        .height(55.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(
                            10.dp,
                            Alignment.CenterHorizontally
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val canPrev = state.currentPage > 1 && !state.isLoading
                        val canNext = state.hasNextPage && !state.isLoading
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(percent = 50))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (canPrev) 0.08f else 0.04f))
                                .clickable(enabled = canPrev) { viewModel.previousUserProfilePage() }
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
                                .clickable(enabled = canNext) { viewModel.nextUserProfilePage() }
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


fun calcAge(birthStr: String): Int? {
    // 1. 完整日期 yyyy年M月d日
    runCatching {
        LocalDate.parse(birthStr, DateTimeFormatter.ofPattern("yyyy年M月d日"))
    }.getOrNull()?.let {
        return Period.between(it, LocalDate.now()).years
    }

    // 2. 只有年月 yyyy年M月，按当月 1 日算
    runCatching {
        YearMonth.parse(birthStr, DateTimeFormatter.ofPattern("yyyy年M月"))
    }.getOrNull()?.let {
        val birth = it.atDay(1)
        return Period.between(birth, LocalDate.now()).years
    }

    // 3. 只有年份 yyyy年，按 1 月 1 日算
    Regex("""(\d{4})""").find(birthStr)?.groupValues?.get(1)?.toIntOrNull()?.let {
        return LocalDate.now().year - it
    }

    return null
}