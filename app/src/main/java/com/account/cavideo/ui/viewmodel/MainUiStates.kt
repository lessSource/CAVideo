package com.account.cavideo.ui.viewmodel

import com.account.cavideo.data.model.WebParserRunResult
import com.account.cavideo.data.model.ActorItem
import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlayerPageInfo
import com.account.cavideo.data.model.VideoDetail
import com.account.cavideo.data.model.VideoItem

data class PlayerLaunchRequest(
    val videoItem: VideoItem,
    val playUrl: String,
    val episodeName: String = "",
    val episodes: List<EpisodeItem> = emptyList(),
    val currentEpisodeIndex: Int = 0,
    val resumePositionMs: Long = 0L,
    /** 播放页规则解析出的数据；为 null 表示未使用播放页规则（沿用原有播放流程）。 */
    val playerPage: PlayerPageInfo? = null,
    /** 当前播放页地址（切集时用于按播放页规则继续解析）。 */
    val pageUrl: String = "",
    val playerPageRuleId: String = "",
    val isResolvingPlayerPage: Boolean = false,
)

data class HomeUiState(
    val needsConversion: Boolean = false,
    val selectedGroupLabel: String = "",
    val selectedRuleId: String = "",
    val items: List<VideoItem> = emptyList(),
    val currentPage: Int = 1,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val lastElapsedMs: Long = 0L,
)

data class SearchUiState(
    val query: String = "",
    val searchAllSources: Boolean = true,
    val searchRuleId: String = "",
    val searchGroupLabel: String = "",
    val isSearching: Boolean = false,
    val results: List<VideoItem> = emptyList(),
    val error: String? = null,
    /** 当前结果对应的页码 */
    val currentPage: Int = 1,
    val isLoadingMore: Boolean = false,
    /** 分页规则是否还可能有下一页 */
    val canLoadMore: Boolean = false,
    /** 是否已经发起过一次请求（用于区分初始状态与空结果） */
    val hasLoaded: Boolean = false,
)

data class UserProfileUiState(
    val actor: ActorItem? = null,
    val groupLabel: String = "",
    val info: ActorItem? = null,
    val works: List<VideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val ruleName: String = "",
    val fromSearch: Boolean = false,
)

data class DetailUiState(
    val baseItem: VideoItem? = null,
    val detail: VideoDetail? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val selectedDetailRuleId: String = "",
)

data class RuleTestUiState(
    val ruleId: String = "",
    val customUrl: String = "",
    val isRunning: Boolean = false,
    val result: WebParserRunResult? = null,
)

