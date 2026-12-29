package com.account.cavideo.tvbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.tvbox.spider.SpiderVod
import com.account.cavideo.ui.components.AppDialog
import com.account.cavideo.ui.components.DialogActionButton
import com.account.cavideo.ui.components.EmptyStateCard
import com.account.cavideo.ui.components.GlassSurface
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.theme.AccentCyan
import com.account.cavideo.util.debugPrint

@Composable
fun TvboxHomeScreen(
    viewModel: TvboxBrowseViewModel,
    onOpenSearch: () -> Unit,
    onOpenManage: () -> Unit,
    onOpenVod: (SpiderVod) -> Unit,
) {
    val hub by viewModel.hub.collectAsState()
    val state by viewModel.browse.collectAsState()
    var showSwitcher by remember { mutableStateOf(false) }
    var siteQuery by remember(hub.loadedUrl) { mutableStateOf("") }
    val sites = hub.allSites
        .filter { it.key !in hub.hiddenKeys && it.type == 3 && it.api.startsWith("csp_") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = sites.isNotEmpty()) { showSwitcher = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
//                        Text("当前资源", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            hub.selectedName.ifBlank { if (hub.hasConfig) "请选择资源" else "未加载配置" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.Rounded.ExpandMore, contentDescription = "切换资源")
                }
            }
            GlassSurface(shape = RoundedCornerShape(16.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clickable(enabled = hub.loadedUrl.isNotBlank() && !hub.configLoading) { viewModel.refresh() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (hub.configLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "刷新",
                            tint = if (hub.loadedUrl.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        )
                    }
                }
            }
            GlassIconButton(Icons.Rounded.Search, "搜索", onOpenSearch)
            GlassIconButton(Icons.Rounded.Settings, "资源管理", onOpenManage)
        }

        if (hub.cleartextConfig) {
            Text(
                "当前配置使用明文 HTTP，传输内容可能被中途替换。",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        hub.configError?.let { err ->
            Text(
                err,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        if (!hub.hasConfig && hub.configLoading) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator()
                Text("正在加载配置…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (!hub.hasConfig) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard(
                    icon = Icons.Rounded.Settings,
                    title = if (hub.configError != null) "配置加载失败" else "还没有加载配置",
                    subtitle = "先到资源管理里填写 TVBox 配置地址并加载",
                    secondaryActionLabel = if (hub.loadedUrl.isNotBlank()) "重试" else null,
                    onSecondaryAction = { viewModel.refresh() },
                    primaryActionLabel = "打开资源管理",
                    onPrimaryAction = onOpenManage,
                )
            }
        } else {
            if (state.classes.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.classes.forEach { cls ->
                        val selected = cls.typeId == state.selectedClassId
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                                )
                                .clickable { viewModel.selectClass(cls.typeId) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                cls.typeName.ifBlank { "全部" },
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // 与主应用一致：多列用纵向占位图，只有 1 列时用横向占位图
                debugPrint(state)
                val columns = ((maxWidth - 32.dp + 10.dp) / (112.dp + 10.dp)).toInt().coerceAtLeast(1)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    state.error?.let { err ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(err, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f).padding(8.dp))
                            Text(
                                "重试",
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !state.loading) { viewModel.retryBrowse() }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                        }
                    }
                    items(state.list, key = { it.vodId + it.vodName }) { vod ->
                        VodCard(vod, portraitPlaceholder = columns > 1) { if (vod.vodId.isNotBlank() || vod.action.isNotBlank()) onOpenVod(vod) }
                    }
                    if (state.pagecount > 1) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            PagerRow(
                                page = state.page,
                                pagecount = state.pagecount,
                                onPrev = { viewModel.loadPage(state.page - 1) },
                                onNext = { viewModel.loadPage(state.page + 1) },
                            )
                        }
                    }
                }
                if (state.loading) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        if (state.list.isEmpty()) {
                        Text(
                            text = "正在加载资源…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "首次进入可能需要准备本地代理",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        }
                    }
                } else if (state.list.isEmpty() && state.error == null && hub.selectedKey.isNotBlank()) {
                    Box(modifier = Modifier.align(Alignment.Center).padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Movie,
                            title = "这个分类暂时没有内容",
                            subtitle = "可以切换上方分类，或换一个资源试试",
                            primaryActionLabel = "重新加载",
                            onPrimaryAction = { viewModel.retryBrowse() },
                        )
                    }
                }
            }
        }
    }

    if (showSwitcher) {
        AppDialog(
            title = "切换资源",
            subtitle = "只显示未隐藏的 type 3 资源，共 " + sites.size + " 个",
            onDismiss = { showSwitcher = false },
            content = {
                val shown = sites.filterByName(siteQuery)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sites.size > 8) {
                        SiteFilterField(siteQuery, { siteQuery = it })
                    }
                    if (sites.isEmpty()) {
                        Text("没有可切换的资源", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (shown.isEmpty()) {
                        Text("没有匹配的资源", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        shown.forEach { site ->
                            val selected = site.key == hub.selectedKey
                            GlassSurface(
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectSite(site.key)
                                        showSwitcher = false
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        site.name.ifBlank { site.key },
                                        modifier = Modifier.weight(1f),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (selected) {
                                        Text("当前", color = AccentCyan, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            actions = {
                DialogActionButton("关闭", onClick = { showSwitcher = false }, modifier = Modifier.fillMaxWidth(), filled = true)
            },
        )
    }
}

@Composable
internal fun GlassIconButton(icon: ImageVector, desc: String, onClick: () -> Unit, enabled: Boolean = true) {
    GlassSurface(shape = RoundedCornerShape(16.dp)) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = desc, tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
        }
    }
}

@Composable
internal fun VodCard(vod: SpiderVod, portraitPlaceholder: Boolean, onClick: () -> Unit) {
    GlassSurface(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(6.dp),
        ) {
            TvboxPoster(
                url = vod.vodPic,
                portraitPlaceholder = portraitPlaceholder,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Text(
                vod.vodName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
            )
            if (vod.vodRemarks.isNotBlank()) {
                Text(
                    vod.vodRemarks,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
internal fun PagerRow(page: Int, pagecount: Int, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "上一页",
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = page > 1, onClick = onPrev)
                .padding(10.dp),
            color = if (page > 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
        Text("  " + page + " / " + pagecount + "  ", style = MaterialTheme.typography.bodyMedium)
        Text(
            "下一页",
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = page < pagecount, onClick = onNext)
                .padding(10.dp),
            color = if (page < pagecount) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
