package com.account.cavideo.ui.viewmodel

import com.account.cavideo.data.engine.SiteTestResult
import com.account.cavideo.data.model.ActorItem
import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlayerPageInfo
import com.account.cavideo.data.model.SiteEndpointType
import com.account.cavideo.data.model.VideoDetail
import com.account.cavideo.data.model.VideoHomeCategoryState
import com.account.cavideo.data.model.VideoHomeData
import com.account.cavideo.data.model.VideoItem

data class PlayerLaunchRequest(
    val videoItem: VideoItem,
    val playUrl: String,
    val episodeName: String = "",
    val episodes: List<EpisodeItem> = emptyList(),
    val currentEpisodeIndex: Int = 0,
    val resumePositionMs: Long = 0L,
    val playerPage: PlayerPageInfo? = null,
    val pageUrl: String = "",
    val playerSourceId: String = "",
    val isResolvingPlayerPage: Boolean = false,
    val webUserAgent: String = "",
)

data class HomeUiState(
    val selectedSourceId: String = "",
    val items: List<VideoItem> = emptyList(),
    val videoHome: VideoHomeData? = null,
    val categoryStates: Map<String, VideoHomeCategoryState> = emptyMap(),
    val currentPage: Int = 1,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
    val error: String? = null,
    val lastElapsedMs: Long = 0L,
)

/**
 * 统一搜索/列表页状态。
 * - 搜索模式：fixedMode=false，可切换站点与 search/category/lists
 * - 固定列表模式：首页「更多」进入，隐藏站点选择与搜索框（除非 searchable）
 */
data class SearchUiState(
    val fixedMode: Boolean = false,
    val fixedTitle: String = "",
    val query: String = "",
    val searchAllSources: Boolean = true,
    val searchSourceId: String = "",
    /** "search" | "category" | "list:<key>" */
    val listTarget: String = "search",
    val selectedSortId: String = "",
    val selectedFilters: Map<String, String> = emptyMap(),
    val overrideUrl: String = "",
    val categoryTypeId: String = "",
    val categoryName: String = "",
    val isSearching: Boolean = false,
    val isRefreshing: Boolean = false,
    val results: List<VideoItem> = emptyList(),
    val error: String? = null,
    val currentPage: Int = 1,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
    val hasLoaded: Boolean = false,
)

data class UserProfileUiState(
    val actor: ActorItem? = null,
    val sourceId: String = "",
    val info: ActorItem? = null,
    val works: List<VideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val sourceName: String = "",
    val fromSearch: Boolean = false,
    val currentPage: Int = 1,
    val hasNextPage: Boolean = false,
    val pagingEnabled: Boolean = true,
)

data class MakerProfileUiState(
    val item: VideoItem? = null,
    val sourceId: String = "",
    val name: String = "",
    val pic: String = "",
    val desc: String = "",
    val videos: String = "",
    val lastDate: String = "",
    val works: List<VideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val sourceName: String = "",
    val currentPage: Int = 1,
    val hasNextPage: Boolean = false,
    val pagingEnabled: Boolean = true,
)

data class DetailUiState(
    val baseItem: VideoItem? = null,
    val detail: VideoDetail? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val selectedSourceId: String = "",
)

data class RuleTestUiState(
    val sourceId: String = "",
    val endpointType: SiteEndpointType = SiteEndpointType.HOME,
    val keyword: String = "",
    val page: String = "1",
    val customUrl: String = "",
    val isRunning: Boolean = false,
    val result: SiteTestResult? = null,
)
