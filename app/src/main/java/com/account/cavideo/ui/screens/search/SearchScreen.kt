package com.account.cavideo.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.ListLayoutType
import com.account.cavideo.data.model.SiteEndpoint
import com.account.cavideo.data.model.SiteEndpointType
import com.account.cavideo.data.model.SiteListFilter
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.ui.components.BouncyOverscrollBox
import com.account.cavideo.ui.components.EmptyStateCard
import com.account.cavideo.ui.components.ShimmerVideoGrid
import com.account.cavideo.ui.components.VideoListGrid
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.viewmodel.MainViewModel
import com.account.cavideo.util.debugPrint

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDetail: (VideoItem) -> Unit,
    onOpenRuleManager: () -> Unit,
) {
    val searchState by viewModel.searchState.collectAsState()
    val history by viewModel.searchHistory.collectAsState()
    val sources by viewModel.sources.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val enabledRules = viewModel.searchableSources()
    var showRulePicker by remember { mutableStateOf(false) }

    val fixedMode = searchState.fixedMode
    val singleSource =
        if (!searchState.searchAllSources && searchState.searchSourceId.isNotBlank()) {
            sources.firstOrNull { it.id == searchState.searchSourceId }
        } else null
    val endpoint: SiteEndpoint? = viewModel.resolveSearchEndpoint(searchState)
    val listTarget = viewModel.effectiveListTarget(searchState)
    val searchable = when {
        searchState.searchAllSources && !fixedMode -> true
        endpoint != null -> endpoint.effectiveSearchable(listTarget == "search")
        else -> true
    }
    val showSort = endpoint?.sort?.options?.isNotEmpty() == true
    val listFilters = remember(searchState, sources) { viewModel.resolvedListFilters(searchState) }
    val showFilters = listFilters.isNotEmpty()
    val paging = endpoint?.paging != false

    val layout = ListLayoutType.fromKey(endpoint?.layout, singleSource?.mode ?: AppRuleMode.VIDEO)
    val scopeName = when {
        fixedMode -> searchState.fixedTitle.ifBlank { singleSource?.name ?: "列表" }
        singleSource != null -> singleSource.name
        else -> "全部搜索站点"
    }

    LaunchedEffect(fixedMode, searchState.searchSourceId, searchState.listTarget) {
        if (!fixedMode && !searchState.searchAllSources && !searchable && !searchState.hasLoaded && !searchState.isSearching) {
            viewModel.reloadSearch()
        }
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
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                if (fixedMode) viewModel.resetSearchToDiscoverMode()
                onBack()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            if (!searchable) {
                Text(
                    text = scopeName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { viewModel.reloadSearch() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "重新加载")
                }
            } else if (searchable) {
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
                    Text(
                        "搜索",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (enabledRules.isEmpty() && !fixedMode) {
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

        if (!fixedMode || showSort || showFilters) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!fixedMode) {
                    LabeledRow("站点") {
                        SearchScopeButton(
                            text = if (searchState.searchAllSources || searchState.searchSourceId.isBlank()) "全部搜索站点" else scopeName,
                            detail = if (searchState.searchAllSources) "全部" else (singleSource?.mode?.label
                                ?: "站点"),
                            onClick = { showRulePicker = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (singleSource != null) {
                        val targets = listTargets(singleSource)
                        if (targets.size > 1) {
                            LabeledRow("类型") {
                                ChipRow(
                                    options = targets,
                                    selected = listTarget,
                                    onSelect = { viewModel.selectListTarget(it) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                if (showSort && endpoint?.sort != null) {
                    LabeledRow("排序") {
                        ChipRow(
                            options = endpoint.sort!!.options.map { it.id to it.name },
                            selected = searchState.selectedSortId.ifBlank { endpoint.sort!!.options.firstOrNull()?.id.orEmpty() },
                            onSelect = { viewModel.selectSearchSort(it) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (showFilters && endpoint != null) {
                    listFilters.forEach { filter ->
                        val homeCategory = filter.key == MainViewModel.HOME_CATEGORY_KEY
                        // 只显示配置里的选项，不再自动加「全部」；未选择时默认高亮第一个选项
                        val picked = searchState.selectedFilters[filter.key]
                        val current = if (homeCategory) {
                            picked?.takeIf { it.isNotBlank() } ?: searchState.categoryName
                        } else picked ?: filter.options.firstOrNull()?.id.orEmpty()
                        LabeledRow(filter.name.ifBlank { "筛选" }) {
                            ChipRow(
                                options = filter.options.map { it.id to it.name },
                                selected = if (homeCategory) {
                                    current.ifBlank { searchState.categoryName }.let { picked ->
                                        if (filter.options.any { it.id == picked }) picked else filter.options.firstOrNull()?.id.orEmpty()
                                    }
                                } else current,
                                onSelect = { viewModel.selectSearchFilter(filter.key, it) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        when {
            searchState.isSearching && searchState.results.isEmpty() -> {

                debugPrint("layout")
                debugPrint(layout)

                val (columns, count, aspectRatio) = when (layout) {
                    ListLayoutType.USER_GRID -> Triple(3, 12, 4f / 3f)
                    ListLayoutType.VIDEO_GRID_2 -> Triple(2, 6, 3f / 4f)
                    ListLayoutType.VIDEO_LIST_SINGLE -> Triple(1, 12, 16f / 3f)
                    else -> Triple(1, 3, 4f / 3f)  // VIDEO_GRID_1
                }
                ShimmerVideoGrid(columns, count, aspectRatio , Modifier.fillMaxSize())
            }

            searchState.results.isNotEmpty() -> {
                BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
                    PullToRefreshBox(
                        isRefreshing = searchState.isRefreshing,
                        onRefresh = { viewModel.reloadSearch() },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        VideoListGrid(
                            items = searchState.results,
                            layout = layout,
                            onOpenDetail = onOpenDetail,
                            onLoadMore = if (paging) ({ viewModel.loadNextSearchPage() }) else null,
                            footer = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        searchState.isLoadingMore -> {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(
                                                        16.dp
                                                    ), strokeWidth = 2.dp
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    "正在加载更多…",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        !searchState.canLoadMore && paging -> {
                                            Text(
                                                "没有更多了",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }

            searchState.error != null -> {
                EmptyStateCard(
                    icon = Icons.Rounded.SearchOff,
                    title = if (searchable) "未找到匹配内容" else "没有加载到内容",
                    subtitle = searchState.error ?: "",
                    primaryActionLabel = "重新加载",
                    onPrimaryAction = {
                        if (searchable && searchState.query.isNotBlank()) viewModel.executeSearch()
                        else viewModel.reloadSearch()
                    },
                )
            }

            !searchable -> {
                EmptyStateCard(
                    icon = Icons.Rounded.ListAlt,
                    title = "尚未加载",
                    subtitle = "当前列表无需搜索词，可直接加载",
                    primaryActionLabel = "加载列表",
                    onPrimaryAction = { viewModel.reloadSearch() },
                )
            }

            else -> {
                if (history.isNotEmpty() && searchable) {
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
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("搜索历史", style = MaterialTheme.typography.titleSmall)
                            }
                            TextButton(onClick = { viewModel.clearSearchHistory() }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("清空")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                    EmptyStateCard(
                        icon = Icons.Rounded.Search,
                        title = "输入关键词开始搜索",
                        subtitle = "可切换站点与列表类型；部分列表支持排序和筛选。",
                    )
                }
            }
        }
    }

    if (showRulePicker && !fixedMode) {
        SearchRulePickerSheet(
            sources = enabledRules,
            selectedSourceId = if (searchState.searchAllSources) "" else searchState.searchSourceId,
            onSelectAll = {
                viewModel.selectSearchScope(all = true)
                showRulePicker = false
            },
            onSelectSource = { id ->
                viewModel.selectSearchScope(all = false, sourceId = id)
                showRulePicker = false
            },
            onDismiss = { showRulePicker = false },
        )
    }
}

private fun listTargets(source: SiteSource): List<Pair<String, String>> = buildList {
    if (source.hasEndpoint(SiteEndpointType.SEARCH)) add("search" to "搜索")
//    if (source.hasEndpoint(SiteEndpointType.CATEGORY) || source.hasEndpoint(SiteEndpointType.HOME)) add("category" to "分类")
    source.lists.forEach { add("list:" + it.key to it.title) }
}

/** 左侧固定宽度标签 + 右侧内容，站点、类型、排序、筛选按行对齐 */
@Composable
private fun LabeledRow(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(56.dp),
        )
        content()
    }
}

@Composable
private fun ChipRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        lazyItems(options, key = { it.first }) { (id, label) ->
            val active = selected == id
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    )
                    .clickable { onSelect(id) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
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
    val borderColor =
        if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(
            alpha = 0.55f
        )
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
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "清除",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
