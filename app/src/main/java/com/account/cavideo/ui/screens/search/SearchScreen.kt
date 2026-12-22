package com.account.cavideo.ui.screens.search

import com.account.cavideo.ui.components.BouncyOverscrollBox

import com.account.cavideo.ui.components.pageRootBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.engine.SearchRuleCapabilities
import com.account.cavideo.data.model.VideoItem
import androidx.compose.foundation.shape.CircleShape
import com.account.cavideo.ui.components.EmptyStateCard
import com.account.cavideo.ui.components.PosterVideoCard
import com.account.cavideo.ui.components.ShimmerVideoGrid
import com.account.cavideo.ui.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDetail: (VideoItem) -> Unit,
    onOpenRuleManager: () -> Unit,
) {
    val searchState by viewModel.searchState.collectAsState()
    val history by viewModel.searchHistory.collectAsState()
    val rules by viewModel.rules.collectAsState()
    val groups by viewModel.siteGroups.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val enabledRules = rules.filter { it.enabled }

    val singleRule = if (searchState.searchRuleId.isNotBlank()) {
        enabledRules.firstOrNull { it.id == searchState.searchRuleId }
    } else null
    val directMode = singleRule != null && !SearchRuleCapabilities.hasSearchField(singleRule)
    val paged = singleRule != null && SearchRuleCapabilities.supportsPaging(singleRule)
    val scopeName = when {
        singleRule != null -> singleRule.name
        searchState.searchGroupLabel.isNotBlank() -> searchState.searchGroupLabel + " 分组"
        else -> "全部已启用规则"
    }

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
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            if (directMode) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.ListAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "该规则没有搜索字段，已直接加载列表",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { viewModel.reloadSearch() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "重新加载")
                }
            } else {
                CapsuleSearchField(
                    value = searchState.query,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    onSearch = {
                        keyboard?.hide()
                        viewModel.executeSearch()
                    },
                    onClear = { viewModel.updateSearchQuery("") },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable {
                            keyboard?.hide()
                            viewModel.executeSearch()
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("搜索", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (enabledRules.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.Search,
                title = "还没有可用的规则",
                subtitle = "搜索页使用已启用的规则。导入或启用规则后，就可以在这里搜索或直接浏览列表。",
                primaryActionLabel = "去规则管理",
                onPrimaryAction = onOpenRuleManager,
                modifier = Modifier.padding(16.dp),
            )
            return@Column
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchScopeChip(
                text = "全部搜索规则",
                selected = searchState.searchRuleId.isBlank() && searchState.searchGroupLabel.isBlank(),
                onClick = { viewModel.selectSearchScope(all = true) },
            )
            groups.forEach { group ->
                val groupEnabled = group.rules.filter { it.enabled }
                if (groupEnabled.isNotEmpty()) {
                    SearchScopeChip(
                        text = group.label,
                        badge = groupEnabled.size.toString(),
                        selected = searchState.searchGroupLabel == group.label && searchState.searchRuleId.isBlank(),
                        onClick = { viewModel.selectSearchScope(all = false, groupLabel = group.label) },
                    )
                    groupEnabled.forEach { rule ->
                        val searchable = SearchRuleCapabilities.hasSearchField(rule)
                        val rulePaged = SearchRuleCapabilities.supportsPaging(rule)
                        SearchScopeChip(
                            text = rule.name,
                            badge = (if (searchable) "搜索" else "列表") + if (rulePaged) " · 分页" else "",
                            selected = searchState.searchRuleId == rule.id,
                            onClick = { viewModel.selectSearchScope(all = false, ruleId = rule.id) },
                        )
                    }
                }
            }
        }

        if (singleRule != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CapabilityTag(if (directMode) "无搜索字段 · 直接访问" else "支持搜索")
                CapabilityTag(if (paged) "支持分页" else "不分页")
                Text(
                    singleRule.groupLabel + " · " + singleRule.role.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        when {
            searchState.isSearching -> {
                ShimmerVideoGrid(columns = 2)
            }

            searchState.results.isNotEmpty() -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = scopeName + " · " + searchState.results.size + " 条",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (paged) {
                        Text(
                            text = "第 " + searchState.currentPage + " 页",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(searchState.results, key = { it.sourceRuleId + ":" + it.id }) { item ->
                            PosterVideoCard(
                                item = item,
                                onClick = { onOpenDetail(item) },
                            )
                        }
                        if (paged) {
                            item(span = { GridItemSpan(2) }) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        searchState.isLoadingMore -> CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp,
                                        )
                                        searchState.canLoadMore -> OutlinedButton(
                                            onClick = { viewModel.loadNextSearchPage() },
                                            shape = RoundedCornerShape(999.dp),
                                        ) {
                                            Text("加载下一页（第 " + (searchState.currentPage + 1) + " 页）")
                                        }
                                        else -> Text(
                                            "没有更多了",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            searchState.error != null -> {
                EmptyStateCard(
                    icon = Icons.Rounded.SearchOff,
                    title = if (directMode) "没有加载到内容" else "未找到匹配内容",
                    subtitle = searchState.error ?: "",
                    primaryActionLabel = "重新加载",
                    onPrimaryAction = { if (directMode) viewModel.reloadSearch() else viewModel.executeSearch() },
                )
            }

            directMode -> {
                EmptyStateCard(
                    icon = Icons.Rounded.ListAlt,
                    title = "尚未加载",
                    subtitle = "这条规则没有搜索字段，可以直接访问列表",
                    primaryActionLabel = "加载列表",
                    onPrimaryAction = { viewModel.reloadSearch() },
                )
            }

            else -> {
                if (history.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("搜索历史", style = MaterialTheme.typography.titleSmall)
                            }
                            TextButton(onClick = { viewModel.clearSearchHistory() }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("清空")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            history.forEach { kw ->
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        keyboard?.hide()
                                        viewModel.executeSearch(kw)
                                    },
                                    label = { Text(kw) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "删除",
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable { viewModel.removeSearchHistoryItem(kw) },
                                        )
                                    },
                                )
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Search,
                            title = "输入关键词开始搜索",
                            subtitle = "当前范围：" + scopeName + "。没有搜索字段的规则可以在上方选择后直接浏览列表。",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityTag(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun CapsuleSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderColor = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(21.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(if (focused) 1.4.dp else 0.8.dp, borderColor, RoundedCornerShape(21.dp))
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            interactionSource = interaction,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            "输入片名、番号、演员搜索…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "清除", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun SearchScopeChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    badge: String? = null,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .border(
                0.7.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (badge != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                badge,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
