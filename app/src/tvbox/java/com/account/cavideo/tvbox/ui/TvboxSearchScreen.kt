package com.account.cavideo.tvbox.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.ui.components.GlassSurface
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.theme.AccentCyan

/** 同名影片在多个资源里的搜索结果合并成一组，组内每个来源单独可点。 */
private data class SearchGroup(val name: String, val hits: List<SearchHit>)

private fun groupHits(hits: List<SearchHit>): List<SearchGroup> =
    hits.groupBy { it.vod.vodName.trim() }.map { (name, list) -> SearchGroup(name, list) }

@Composable
fun TvboxSearchScreen(
    viewModel: TvboxBrowseViewModel,
    onBack: () -> Unit,
    onOpenDetail: (siteKey: String, vodId: String) -> Unit,
) {
    val hub by viewModel.hub.collectAsState()
    val state by viewModel.search.collectAsState()
    val sites = hub.allSites
        .filter { it.key !in hub.hiddenKeys && it.type == 3 && it.api.startsWith("csp_") }
    val selectedCount = sites.count { it.key in state.selectedKeys }
    var query by remember(state.query) { mutableStateOf(state.query) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val submit = {
        focusManager.clearFocus()
        pickerOpen = false
        viewModel.runSearch(query)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onBack)
                    .padding(6.dp),
            )
            Text("搜索", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        GlassSurface(
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) Text("输入关键词", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            inner()
                        }
                    },
                )
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(enabled = !state.loading) { submit() }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("搜索", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // 搜索范围：一行显示已选数量，展开后在竖向列表里勾选
        GlassSurface(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { pickerOpen = !pickerOpen }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "搜索范围 · 已选 " + selectedCount + "/" + sites.size + " 个资源",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val names = sites.filter { it.key in state.selectedKeys }.joinToString("、") { it.name.ifBlank { it.key } }
                        Text(
                            when {
                                sites.isEmpty() -> "没有可搜索的资源"
                                selectedCount == 0 -> "未选择时只搜索当前资源" + hub.selectedName.let { if (it.isBlank()) "" else "「" + it + "」" }
                                else -> names
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        if (pickerOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (pickerOpen) "收起" else "选择资源",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (pickerOpen) {
                    SourcePicker(
                        sites = sites,
                        selectedKeys = state.selectedKeys,
                        currentKey = hub.selectedKey,
                        onToggle = { viewModel.toggleSearchSite(it) },
                        onSelectAll = { viewModel.setSearchSites(sites.map { it.key }.toSet()) },
                        onSelectCurrent = {
                            viewModel.setSearchSites(sites.filter { it.key == hub.selectedKey }.map { it.key }.toSet())
                        },
                        onClear = { viewModel.setSearchSites(emptySet()) },
                    )
                }
            }
        }

        val groups = remember(state.hits) { groupHits(state.hits) }
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp, top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (state.query.isNotBlank() && (state.loading || state.searched)) {
                    item { SearchStatus(state, groups.size) }
                }
                state.error?.let { err ->
                    item { Text(err, color = MaterialTheme.colorScheme.error) }
                }
                if (state.failedSites.isNotEmpty() && !state.loading) {
                    item {
                        Text(
                            state.failedSites.size.toString() + " 个资源搜索失败：" + state.failedSites.joinToString("、"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                items(groups, key = { it.name }) { group ->
                    SearchGroupCard(group, onOpenDetail)
                }
            }
        }
    }
}

@Composable
private fun SearchStatus(state: SearchState, groupCount: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.loading) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
                "正在搜索 " + state.searchedCount + " 个资源…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (state.hits.isEmpty()) {
            Text(
                "没有找到「" + state.query + "」相关的结果",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val sources = state.hits.map { it.siteKey }.distinct().size
            Text(
                "找到 " + groupCount + " 部 · 来自 " + sources + " 个资源",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SourcePicker(
    sites: List<com.account.cavideo.tvbox.model.TvboxSite>,
    selectedKeys: Set<String>,
    currentKey: String,
    onToggle: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSelectCurrent: () -> Unit,
    onClear: () -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf("") }
    val shown = sites.filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) || it.key.contains(filter.trim(), ignoreCase = true) }
    Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction("全选", onSelectAll)
            SmallAction("只选当前资源", onSelectCurrent)
            SmallAction("清空", onClear)
        }
        if (sites.size > 8) {
            Spacer(Modifier.height(8.dp))
            BasicTextField(
                value = filter,
                onValueChange = { filter = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                decorationBox = { inner ->
                    Box {
                        if (filter.isEmpty()) Text("筛选资源名称", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    }
                },
            )
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
            if (shown.isEmpty()) {
                item { Text("没有匹配的资源", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp)) }
            }
            items(shown, key = { it.key }) { site ->
                val selected = site.key in selectedKeys
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggle(site.key) }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) AccentCyan else MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(Icons.Rounded.Check, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        site.name.ifBlank { site.key },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (site.key == currentKey) {
                        Text("当前", style = MaterialTheme.typography.labelSmall, color = AccentCyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallAction(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchGroupCard(group: SearchGroup, onOpenDetail: (String, String) -> Unit) {
    val first = group.hits.first()
    val poster = group.hits.firstOrNull { it.vod.vodPic.isNotBlank() }?.vod?.vodPic
    GlassSurface(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // 搜索结果是 1 列列表，按主应用规则用横向占位图
            TvboxPoster(
                url = poster,
                portraitPlaceholder = false,
                modifier = Modifier
                    .size(width = 64.dp, height = 90.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(enabled = first.vod.vodId.isNotBlank()) { onOpenDetail(first.siteKey, first.vod.vodId) },
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(group.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    if (group.hits.size > 1) group.hits.size.toString() + " 个资源有此片，点来源进入对应详情" else "来源",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.hits.forEach { hit ->
                        val label = hit.siteName + if (hit.vod.vodRemarks.isNotBlank()) " · " + hit.vod.vodRemarks else ""
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(AccentCyan.copy(alpha = 0.16f))
                                .clickable(enabled = hit.vod.vodId.isNotBlank()) { onOpenDetail(hit.siteKey, hit.vod.vodId) }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = AccentCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
