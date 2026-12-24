package com.account.cavideo.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.SiteEndpointType
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.defaultSourceColumns
import com.account.cavideo.ui.components.EmptyStateCard
import com.account.cavideo.ui.components.GlassSurface
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.screens.rules.DomainStrip
import com.account.cavideo.ui.screens.rules.EditSourceBasicDialog
import com.account.cavideo.ui.screens.rules.ParseTypeBadge
import com.account.cavideo.ui.screens.rules.SourcePill
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeSourceSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val sources by viewModel.sources.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val homeCandidates = sources.filter {
        it.enabled && (it.hasEndpoint(SiteEndpointType.HOME) || it.hasEndpoint(SiteEndpointType.CATEGORY))
    }
    // 直接读已订阅的 settings，选中状态才会随切换立即刷新
    val activeSource = sources.firstOrNull { it.id == settings.homeSourceId && it.enabled }
        ?: viewModel.activeHomeSource()
    var domainSource by remember { mutableStateOf<SiteSource?>(null) }
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding()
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
                Text("首页站点源", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "选择首页展示的站点，点击域名可快捷改域名",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        if (homeCandidates.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.Public,
                title = "暂无可用的首页站点源",
                subtitle = "请先在「我的 → 站点源管理」中导入 WorkBench 导出的 Site Source v2 JSON，或新增一个 MacCMS / JSON 站点源。",
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { CurrentHomeHero(activeSource, onEditDomain = { domainSource = it }) }

            if (activeSource != null && activeSource.mode == AppRuleMode.BROWSE) {
                item {
                    val savedCol = settings.homeSourceColumns[activeSource.id]
                    val autoCol = defaultSourceColumns(activeSource.name)
                    GlassSurface(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "浏览模式首页列数（${activeSource.name}）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            ColumnSegment(
                                labels = listOf("默认 ${autoCol} 列", "1 列", "2 列", "3 列"),
                                selectedIndex = savedCol ?: 0,
                                onSelect = { viewModel.setHomeSourceColumns(activeSource.id, if (it == 0) null else it) },
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "可用首页站点 · ${homeCandidates.size}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp, top = 4.dp),
                )
            }

            items(homeCandidates, key = { it.id }) { source ->
                HomeCandidateCard(
                    source = source,
                    selected = activeSource?.id == source.id,
                    onSelect = { viewModel.setHomeSource(source.id) },
                    onEditDomain = { domainSource = source },
                )
            }
        }
    }

    domainSource?.let { src ->
        EditSourceBasicDialog(
            source = src,
            onSave = { name, url, mode -> viewModel.updateSiteSourceBasic(src.id, name, url, mode) },
            onDismiss = { domainSource = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurrentHomeHero(source: SiteSource?, onEditDomain: (SiteSource) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(AccentIndigo.copy(alpha = 0.26f), AccentRose.copy(alpha = 0.16f))))
            .border(
                0.8.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), scheme.outline.copy(alpha = 0.3f))),
                shape,
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Brush.linearGradient(listOf(AccentIndigo, AccentRose))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Home, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("当前首页源", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Text(
                    source?.name ?: "尚未选择首页站点",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (source == null) {
            Text(
                "从下方列表选择一个站点作为首页。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SourcePill(source.primaryParseType.label, scheme.primary, scheme.primary.copy(alpha = 0.14f))
                SourcePill(source.mode.label)
                source.endpoints.keys.forEach { SourcePill(it.label, outlined = true) }
            }
            DomainStrip(source.baseUrl, onClick = { onEditDomain(source) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeCandidateCard(
    source: SiteSource,
    selected: Boolean,
    onSelect: () -> Unit,
    onEditDomain: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (selected) Modifier
                    .background(scheme.primary.copy(alpha = 0.12f))
                    .border(1.2.dp, scheme.primary.copy(alpha = 0.75f), shape)
                else Modifier,
            ),
    ) {
        GlassSurface(shape = shape, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelect)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ParseTypeBadge(source.primaryParseType)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        source.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            source.baseUrl.ifBlank { "未设置域名" },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "改域名",
                            tint = scheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onEditDomain)
                                .padding(3.dp)
                                .size(14.dp),
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SourcePill(source.mode.label)
                        if (source.hasEndpoint(SiteEndpointType.CATEGORY)) SourcePill("分类", outlined = true)
                        if (source.filters.isNotEmpty()) {
                            SourcePill("筛选 ${source.filters.size}", scheme.tertiary, scheme.tertiary.copy(alpha = 0.14f))
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) scheme.primary else Color.Transparent)
                        .then(if (selected) Modifier else Modifier.border(1.4.dp, scheme.outline, RoundedCornerShape(999.dp))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Icon(Icons.Rounded.Check, contentDescription = "当前首页源", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ColumnSegment(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) scheme.primary else Color.Transparent)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Color.White else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
