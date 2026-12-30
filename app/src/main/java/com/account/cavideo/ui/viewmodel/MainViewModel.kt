package com.account.cavideo.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil.annotation.ExperimentalCoilApi
import com.account.cavideo.data.engine.JsHtmlRenderer
import com.account.cavideo.data.engine.RuleMapper
import com.account.cavideo.data.engine.RuleUploadServer
import com.account.cavideo.data.engine.SiteExecutor
import com.account.cavideo.data.engine.SiteRequestBuilder
import com.account.cavideo.data.engine.VideoHomeParser
import com.account.cavideo.data.engine.WebParserEngine
import com.account.cavideo.data.model.ActorItem
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.AppSettings
import com.account.cavideo.data.model.AppThemeMode
import com.account.cavideo.data.model.BackgroundPage
import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.FavoriteItem
import com.account.cavideo.data.model.JsonParseConfig
import com.account.cavideo.data.model.PageBackgroundConfig
import com.account.cavideo.data.model.PlaceholderImageMode
import com.account.cavideo.data.model.PreferredPlayerMode
import com.account.cavideo.data.model.SiteEndpoint
import com.account.cavideo.data.model.SiteListFilter
import com.account.cavideo.data.model.SiteEndpointType
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.SiteSourceBundle
import com.account.cavideo.data.model.resolveCategoryFilters
import com.account.cavideo.data.model.VideoHomeCategory
import com.account.cavideo.data.model.VideoHomeCategoryState
import com.account.cavideo.data.model.VideoHomeFilterConfig
import com.account.cavideo.data.model.VideoHomeFilterOption
import com.account.cavideo.data.model.VideoHomeData
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.data.model.WatchHistoryItem
import com.account.cavideo.data.repository.AppRepository
import com.account.cavideo.ui.player.logic.PlayerPlaybackLogic
import com.account.cavideo.util.debugPrint
import com.shuyu.gsyvideoplayer.GSYVideoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = AppRepository(application)

    private val _sources = MutableStateFlow<List<SiteSource>>(emptyList())
    val sources: StateFlow<List<SiteSource>> = _sources.asStateFlow()

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()
    private var savedSearchSnapshot: SearchUiState? = null

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _detailState = MutableStateFlow(DetailUiState())
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    private val _userProfileState = MutableStateFlow(UserProfileUiState())
    private val _makerProfileState = MutableStateFlow(MakerProfileUiState())
    val makerProfileState: StateFlow<MakerProfileUiState> = _makerProfileState.asStateFlow()
    val userProfileState: StateFlow<UserProfileUiState> = _userProfileState.asStateFlow()

    private val _favorites = MutableStateFlow<List<FavoriteItem>>(emptyList())
    val favorites: StateFlow<List<FavoriteItem>> = _favorites.asStateFlow()

    private val _watchHistory = MutableStateFlow<List<WatchHistoryItem>>(emptyList())
    val watchHistory: StateFlow<List<WatchHistoryItem>> = _watchHistory.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _ruleTestState = MutableStateFlow(RuleTestUiState())
    val ruleTestState: StateFlow<RuleTestUiState> = _ruleTestState.asStateFlow()

    private val _playerRequest = MutableStateFlow<PlayerLaunchRequest?>(null)
    val playerRequest: StateFlow<PlayerLaunchRequest?> = _playerRequest.asStateFlow()

    private val _isMiniPlayerActive = MutableStateFlow(false)
    val isMiniPlayerActive: StateFlow<Boolean> = _isMiniPlayerActive.asStateFlow()

    private val _activeExoPlayer = MutableStateFlow<ExoPlayer?>(null)
    val activeExoPlayer: StateFlow<ExoPlayer?> = _activeExoPlayer.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var activeExoUrl: String = ""
    private var activeExoUserAgent: String = ""
    private var homeJob: Job? = null
    private val categoryJobs = mutableMapOf<String, Job>()
    // 每次首页重新加载都递增；分类请求回来时若代号已变，说明首页已刷新或换源，结果丢弃
    private var homeGeneration = 0
    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var detailHistoryJob: Job? = null
    private var playerPageJob: Job? = null
    private var userProfileJob: Job? = null
    private var makerProfileJob: Job? = null
    private val userProfilePageCache = mutableMapOf<Int, List<VideoItem>>()
    private val makerProfilePageCache = mutableMapOf<Int, List<VideoItem>>()
    private var userProfileLastPage: Int? = null
    private var makerProfileLastPage: Int? = null

    private var uploadServer: RuleUploadServer? = null
    private var uploadPreviousBoundNetwork: Network? = null
    private var uploadProcessBound = false

    data class PcUploadInfo(val urls: List<String>, val emulatorHint: String? = null)

    private val _pcUploadInfo = MutableStateFlow<PcUploadInfo?>(null)
    val pcUploadInfo: StateFlow<PcUploadInfo?> = _pcUploadInfo.asStateFlow()

    private val _pcUploadedSources = MutableStateFlow<List<SiteSource>?>(null)
    val pcUploadedSources: StateFlow<List<SiteSource>?> = _pcUploadedSources.asStateFlow()

    private val _pcUploadStatus = MutableStateFlow("等待电脑上传…")
    val pcUploadStatus: StateFlow<String> = _pcUploadStatus.asStateFlow()

    init {
        JsHtmlRenderer.appContext = application.applicationContext
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch(Dispatchers.IO) {
            val loadedSettings = repo.loadSettings()
            val loadedSources = try { repo.loadSources() } catch (e: Exception) {
                withContext(Dispatchers.Main) { showToast("站点配置读取失败，原文件已保留：${e.message}") }
                return@launch
            }
            val loadedFavs = repo.loadFavorites()
            val loadedHistory = repo.loadHistory()
            val loadedSearchHistory = repo.loadSearchHistory()

            val effectiveHomeId = loadedSettings.homeSourceId
                .takeIf { id -> id.isNotBlank() && loadedSources.any { it.id == id && it.enabled } }
                ?: loadedSources.firstOrNull { it.enabled && (it.hasEndpoint(SiteEndpointType.HOME) || it.hasEndpoint(SiteEndpointType.CATEGORY)) }?.id
                ?: ""

            val effectiveSettings = if (effectiveHomeId != loadedSettings.homeSourceId) {
                loadedSettings.copy(homeSourceId = effectiveHomeId).also { repo.saveSettings(it) }
            } else loadedSettings

            withContext(Dispatchers.Main) {
                _settings.value = effectiveSettings
                _favorites.value = loadedFavs
                _watchHistory.value = loadedHistory
                _searchHistory.value = loadedSearchHistory
                applySourcesList(loadedSources, persist = false)
                syncRuleMode(activeHomeSource()?.mode ?: AppRuleMode.VIDEO)
                if (effectiveHomeId.isNotBlank()) {
                    loadHome(page = 1, append = false)
                }
            }
        }
    }

    fun activeHomeSource(): SiteSource? {
        val id = _settings.value.homeSourceId
        val list = _sources.value
        return list.firstOrNull { it.id == id && it.enabled }
            ?: list.firstOrNull { it.enabled && (it.hasEndpoint(SiteEndpointType.HOME) || it.hasEndpoint(SiteEndpointType.CATEGORY)) }
    }

    fun sourceModeFor(sourceId: String?, fallbackGroupLabel: String? = null): AppRuleMode {
        val key = sourceId?.takeIf { it.isNotBlank() } ?: fallbackGroupLabel.orEmpty()
        val found = _sources.value.firstOrNull { it.id == key || it.name.equals(key, ignoreCase = true) }
        return found?.mode ?: _settings.value.ruleMode
    }

    private fun syncRuleMode(mode: AppRuleMode) {
        if (_settings.value.ruleMode == mode) return
        val updated = _settings.value.copy(ruleMode = mode)
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
    }

    private fun applySourcesList(list: List<SiteSource>, persist: Boolean = true) {
        _sources.value = list
        if (persist) {
            viewModelScope.launch(Dispatchers.IO) {
                try { repo.saveSources(list) } catch (e: Exception) { withContext(Dispatchers.Main) { showToast("站点保存失败：${e.message}") } }
            }
        }
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    // ==================== Home ====================

    fun setHomeSource(sourceId: String) {
        val source = _sources.value.firstOrNull { it.id == sourceId } ?: return
        val updated = _settings.value.copy(homeSourceId = source.id, ruleMode = source.mode)
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
        showToast("已切换首页源：${source.name}")
        // 先清掉上一个站点的内容，切换后立即显示加载中，而不是继续显示旧站点
        if (_homeState.value.selectedSourceId != source.id) {
            _homeState.value = HomeUiState(selectedSourceId = source.id)
        }
        loadHome(page = 1, append = false)
    }

    fun setHomeSourceColumns(sourceId: String, columns: Int?) {
        val map = _settings.value.homeSourceColumns.toMutableMap()
        if (columns == null || columns !in 1..3) map.remove(sourceId) else map[sourceId] = columns
        val updated = _settings.value.copy(homeSourceColumns = map)
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
    }

    private fun cancelCategoryJobs() {
        categoryJobs.values.forEach { it.cancel() }
        categoryJobs.clear()
    }

    fun refreshHome() {
        loadHome(page = 1, append = false)
    }

    fun loadNextHomePage() {
        val state = _homeState.value
        if (state.isLoading || state.isLoadingMore || !state.canLoadMore) return
        // 「全部」页没有分页配置时不请求下一页
        if (state.videoHome != null && !homePagingConfigured(activeHomeSource())) return
        loadHome(page = state.currentPage + 1, append = true)
    }

    /**
     * 首页端点是否配置了分页：显式 paging=false 视为不分页；
     * 否则看首页请求的 path / query / body 里是否有 ${page} / {pg} 这类页码占位符。
     */
    private fun homePagingConfigured(source: SiteSource?): Boolean {
        val ep = source?.endpoint(SiteEndpointType.HOME) ?: return false
        if (!ep.paging) return false
        val req = ep.request
        val texts = listOf(req.path, req.rawBody) + req.query.values + req.body.values
        return texts.any { PAGE_PLACEHOLDER.containsMatchIn(it) }
    }

    private fun loadHome(page: Int, append: Boolean) {
        val source = activeHomeSource()
        if (source == null) {
            homeJob?.cancel()
            cancelCategoryJobs()
            homeGeneration++
            _homeState.value = HomeUiState()
            return
        }
        syncRuleMode(source.mode)
        homeJob?.cancel()
        if (!append) {
            cancelCategoryJobs()
            homeGeneration++
        }
        homeJob = viewModelScope.launch {
            val start = System.currentTimeMillis()
            _homeState.update {
                if (append) it.copy(isLoadingMore = true, error = null)
                else it.copy(
                    selectedSourceId = source.id,
                    isLoading = true,
                    isLoadingMore = false,
                    error = null,
                    currentPage = 1,
                )
            }
            if (append) {
                val generation = homeGeneration
                // 首页（平铺或带分类区块的「全部」）后续页继续用首页端点，避免跑到分类端点
                val res = SiteExecutor.fetchHome(
                    source = source,
                    page = page,
                    userAgent = _settings.value.customUserAgent,
                )
                val elapsed = System.currentTimeMillis() - start
                if (generation != homeGeneration) return@launch
                res.fold(
                    onSuccess = { homeData ->
                        val currentHome = _homeState.value.videoHome
                        if (currentHome != null) {
                            val mergedHome = mergeVideoHomePage(currentHome, homeData)
                            val added = mergedHome.hot.size - currentHome.hot.size +
                                mergedHome.categories.sumOf { it.works.size } -
                                currentHome.categories.sumOf { it.works.size }
                            _homeState.update {
                                it.copy(
                                    videoHome = mergedHome,
                                    items = mergedHome.hot,
                                    currentPage = page,
                                    isLoadingMore = false,
                                    canLoadMore = added > 0,
                                    lastElapsedMs = elapsed,
                                )
                            }
                            return@fold
                        }
                        val newItems = homeData.hot
                        val merged = (_homeState.value.items + newItems).distinctBy { it.url.ifBlank { it.id } }
                        _homeState.update {
                            it.copy(
                                items = merged,
                                currentPage = page,
                                isLoadingMore = false,
                                canLoadMore = newItems.isNotEmpty(),
                                lastElapsedMs = elapsed,
                            )
                        }
                    },
                    onFailure = { e ->
                        _homeState.update { it.copy(isLoadingMore = false, error = e.message ?: "加载失败") }
                    },
                )
                return@launch
            }

            val generation = homeGeneration
            val res = SiteExecutor.fetchHome(source, page = 1, userAgent = _settings.value.customUserAgent)
            if (generation != homeGeneration) return@launch
            val elapsed = System.currentTimeMillis() - start
            res.fold(
                onSuccess = { homeData ->
                    if (homeData.categories.isNotEmpty() || homeData.filters.isNotEmpty()) {
                        val initialStates = homeData.categories.associate { cat ->
                            // 首页分类里带的作品只用于「全部」页预览。
                            // 分类页从空列表开始，等待分类接口返回第一页后再显示并允许继续翻页。
                            cat.name to VideoHomeCategoryState(
                                items = emptyList(),
                                activeUrl = cat.url,
                                hasLoaded = false,
                                canLoadMore = false,
                            )
                        }
                        _homeState.update {
                            it.copy(
                                selectedSourceId = source.id,
                                videoHome = homeData,
                                items = homeData.hot,
                                categoryStates = initialStates,
                                currentPage = 1,
                                isLoading = false,
                                isLoadingMore = false,
                                canLoadMore = !homeData.isEmpty && homePagingConfigured(source),
                                error = if (homeData.isEmpty) "未解析到首页数据" else null,
                                lastElapsedMs = elapsed,
                            )
                        }
                    } else {
                        _homeState.update {
                            it.copy(
                                selectedSourceId = source.id,
                                videoHome = null,
                                items = homeData.hot,
                                categoryStates = emptyMap(),
                                currentPage = 1,
                                isLoading = false,
                                isLoadingMore = false,
                                canLoadMore = homeData.hot.isNotEmpty(),
                                error = if (homeData.hot.isEmpty()) "未解析到列表数据" else null,
                                lastElapsedMs = elapsed,
                            )
                        }
                    }
                },
                onFailure = { e ->
                    _homeState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            error = e.message ?: "首页加载失败",
                            lastElapsedMs = elapsed,
                        )
                    }
                },
            )
        }



    }

    /** 「全部」页的下一页：热门追加到热门，同名分类的作品追加到对应分类，新分类追加在后面，均按地址去重 */
    private fun mergeVideoHomePage(current: VideoHomeData, next: VideoHomeData): VideoHomeData {
        fun key(item: VideoItem) = item.url.ifBlank { item.id }
        val hotKeys = current.hot.mapTo(HashSet()) { key(it) }
        val hot = current.hot + next.hot.filter { hotKeys.add(key(it)) }
        val categories = current.categories.map { cat ->
            val incoming = next.categories.firstOrNull { it.name == cat.name } ?: return@map cat
            val keys = cat.works.mapTo(HashSet()) { key(it) }
            val extra = incoming.works.filter { keys.add(key(it)) }
            if (extra.isEmpty()) cat else cat.copy(works = cat.works + extra)
        }.toMutableList()
        val known = current.categories.mapTo(HashSet()) { it.name }
        categories += next.categories.filter { it.name !in known }
        return current.copy(hot = hot, categories = categories)
    }

    fun loadVideoHomeCategory(categoryName: String, force: Boolean = false, isRefresh: Boolean = false) {
        val home = _homeState.value.videoHome ?: return
        val source = activeHomeSource() ?: return
        val category = home.categories.firstOrNull { it.name == categoryName } ?: return
        val currentState = _homeState.value.categoryStates[categoryName] ?: VideoHomeCategoryState()
        if (!force && !isRefresh && (currentState.isLoading || (currentState.hasLoaded && currentState.items.isNotEmpty()))) return

        val filterConfig = home.filterFor(categoryName)
        val builtUrl = VideoHomeParser.buildFilterUrl(
            baseUrl = source.baseUrl.ifBlank { home.baseUrl },
            category = category,
            filterConfig = filterConfig,
            selectedFilters = currentState.selectedFilters,
            page = 1,
        )
        categoryJobs[categoryName]?.cancel()
        val generation = homeGeneration
        categoryJobs[categoryName] = viewModelScope.launch {
            updateCategoryState(categoryName) {
                it.copy(
                    activeUrl = builtUrl,
                    isLoading = !isRefresh,
                    isRefreshing = isRefresh,
                    isLoadingMore = false,
                    error = null,
                )
            }
            val res = SiteExecutor.fetchCategory(
                source = source,
                categoryId = category.id,
                overrideUrl = builtUrl.takeIf { it.isNotBlank() },
                params = currentState.selectedFilters,
                page = 1,
                userAgent = _settings.value.customUserAgent,
            )
            if (generation != homeGeneration) return@launch
            res.fold(
                onSuccess = { items ->
                    updateCategoryState(categoryName) {
                        it.copy(
                            items = items,
                            activeUrl = builtUrl,
                            isLoading = false,
                            isRefreshing = false,
                            hasLoaded = true,
                            currentPage = 1,
                            canLoadMore = items.isNotEmpty(),
                            error = if (items.isEmpty()) "该分类暂无数据" else null,
                        )
                    }
                },
                onFailure = { e ->
                    updateCategoryState(categoryName) {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            hasLoaded = true,
                            error = e.message ?: "分类加载失败",
                        )
                    }
                },
            )
        }
    }

    fun loadNextVideoHomeCategoryPage(categoryName: String) {
        val home = _homeState.value.videoHome ?: return
        val source = activeHomeSource() ?: return
        val category = home.categories.firstOrNull { it.name == categoryName } ?: return
        val currentState = _homeState.value.categoryStates[categoryName] ?: return
        // 分类第一页还没请求时，不能把首页预览当成第一页去请求下一页
        if (!currentState.hasLoaded) return
        if (currentState.isLoading || currentState.isRefreshing || currentState.isLoadingMore || !currentState.canLoadMore) return

        val nextPage = currentState.currentPage + 1
        val filterConfig = home.filterFor(categoryName)
        val builtUrl = VideoHomeParser.buildFilterUrl(
            baseUrl = source.baseUrl.ifBlank { home.baseUrl },
            category = category,
            filterConfig = filterConfig,
            selectedFilters = currentState.selectedFilters,
            page = nextPage,
        )
        categoryJobs[categoryName]?.cancel()
        val generation = homeGeneration
        categoryJobs[categoryName] = viewModelScope.launch {
            updateCategoryState(categoryName) { it.copy(isLoadingMore = true, error = null) }
            val res = SiteExecutor.fetchCategory(
                source = source,
                categoryId = category.id,
                overrideUrl = builtUrl.takeIf { it.isNotBlank() },
                params = currentState.selectedFilters,
                page = if (builtUrl.isNotBlank()) 1 else nextPage,
                userAgent = _settings.value.customUserAgent,
            )
            if (generation != homeGeneration) return@launch
            res.fold(
                onSuccess = { newItems ->
                    val existingKeys = currentState.items.mapTo(HashSet()) { it.url.ifBlank { it.id } }
                    val unique = newItems.filter { it.url.ifBlank { it.id } !in existingKeys }
                    updateCategoryState(categoryName) {
                        it.copy(
                            items = it.items + unique,
                            currentPage = nextPage,
                            isLoadingMore = false,
                            canLoadMore = unique.isNotEmpty(),
                        )
                    }
                },
                onFailure = {
                    updateCategoryState(categoryName) { it.copy(isLoadingMore = false) }
                },
            )
        }
    }

    fun selectVideoHomeFilter(categoryName: String, paramKey: String, optionId: String) {
        updateCategoryState(categoryName) { state ->
            val updated = state.selectedFilters.toMutableMap()
            if (optionId.isBlank()) updated.remove(paramKey) else updated[paramKey] = optionId
            state.copy(selectedFilters = updated)
        }
        loadVideoHomeCategory(categoryName, force = true)
    }

    private fun updateCategoryState(
        categoryName: String,
        transform: (VideoHomeCategoryState) -> VideoHomeCategoryState,
    ) {
        _homeState.update { state ->
            val next = state.categoryStates.toMutableMap()
            next[categoryName] = transform(next[categoryName] ?: VideoHomeCategoryState())
            state.copy(categoryStates = next)
        }
    }


    // ==================== Search / Unified List ====================

    fun updateSearchQuery(query: String) {
        _searchState.update { it.copy(query = query) }
    }

    fun searchableSources(): List<SiteSource> =
        _sources.value.filter { it.enabled && (
            it.hasEndpoint(SiteEndpointType.SEARCH) ||
                it.hasEndpoint(SiteEndpointType.CATEGORY) ||
                it.lists.isNotEmpty()
            ) }

    fun selectSearchScope(all: Boolean, sourceId: String = "") {
        if (_searchState.value.fixedMode) return
        val source = if (all) null else _sources.value.firstOrNull { it.id == sourceId }
        _searchState.update {
            it.copy(
                searchAllSources = all,
                searchSourceId = if (all) "" else sourceId,
                listTarget = when {
                    all -> "search"
                    source != null -> source.preferredListTarget(it.listTarget)
                    else -> it.listTarget
                },
                selectedSortId = "",
                selectedFilters = emptyMap(),
                overrideUrl = "",
                results = emptyList(),
                hasLoaded = false,
                error = null,
            )
        }
        if (source != null) {
            syncRuleMode(source.mode)
            maybeAutoloadList()
        }
    }

    fun selectListTarget(target: String) {
        if (_searchState.value.fixedMode) return
        _searchState.update {
            it.copy(
                listTarget = target,
                searchAllSources = false,
                selectedSortId = "",
                selectedFilters = emptyMap(),
                overrideUrl = "",
                results = emptyList(),
                hasLoaded = false,
                error = null,
            )
        }
        maybeAutoloadList()
    }

    fun selectSearchSort(optionId: String) {
        _searchState.update { it.copy(selectedSortId = optionId) }
        loadSearchPage(page = 1, append = false)
    }

    fun selectSearchFilter(key: String, optionId: String) {
        _searchState.update { st ->
            val next = st.selectedFilters.toMutableMap()
            if (optionId.isBlank()) next.remove(key) else next[key] = optionId
            if (key == HOME_CATEGORY_KEY) {
                // 切换首页分类：换用该分类的地址与筛选组
                val kept = next.filterKeys { it == HOME_CATEGORY_KEY }
                return@update st.copy(selectedFilters = kept, categoryName = optionId, categoryTypeId = "", overrideUrl = "")
            }
            // 列表筛选里切换了分类维度：以新选的分类为准
            val mapKeys = resolveSearchEndpoint(st)?.categoryFilterMap?.keys.orEmpty()
            val base = if (key.lowercase() in setOf("type", "t", "tid", "category", "cid", "cat") || optionId in mapKeys) {
                st.copy(categoryTypeId = optionId, categoryName = "")
            } else st
            val source = _sources.value.firstOrNull { it.id == st.searchSourceId }
            val ep = resolveSearchEndpoint(st)
            if (source == null || ep == null) return@update base.copy(selectedFilters = next)
            val before = resolvedListFilters(st)
            val after = resolvedListFilters(base.copy(selectedFilters = next))
            if (after == before) return@update base.copy(selectedFilters = next)
            // 切换分类后换用新分类的筛选组，清掉新组里不存在的已选值
            val kept = next.filter { (k, value) ->
                k == key || after.any { g -> g.key == k && (value.isBlank() || g.options.any { it.id == value }) }
            }
            base.copy(selectedFilters = kept)
        }
        loadSearchPage(page = 1, append = false)
    }

    /** 当前列表按分类解析出的筛选组；分类列表没有自带筛选时，使用站点首页的分类筛选配置 */
    fun resolvedListFilters(state: SearchUiState = _searchState.value): List<SiteListFilter> {
        val source = _sources.value.firstOrNull { it.id == state.searchSourceId } ?: return emptyList()
        val ep = resolveSearchEndpoint(state) ?: return emptyList()
        val (id, name) = currentCategoryIdentity(state, ep)
        val own = resolveCategoryFilters(source, ep, id, name)
        if (own.isNotEmpty() || !usesHomeFilters(state, source, ep)) return own
        val configs = source.filters.filter { it.hasOptions }
        val current = homeFilterConfig(state, source) ?: return own
        val groups = current.groups.filter { it.options.isNotEmpty() }
            .map { SiteListFilter(key = it.paramKey, name = it.paramKey, options = it.options) }
        if (configs.size <= 1) return groups
        val categoryRow = SiteListFilter(
            key = HOME_CATEGORY_KEY,
            name = "分类",
            options = configs.map { VideoHomeFilterOption(id = it.key, name = it.key) },
        )
        return listOf(categoryRow) + groups
    }

    private fun usesHomeFilters(state: SearchUiState, source: SiteSource, ep: SiteEndpoint): Boolean =
        effectiveListTarget(state) == "category" && ep.filters.isEmpty() && source.filters.any { it.hasOptions }

    private fun homeFilterConfig(state: SearchUiState, source: SiteSource): VideoHomeFilterConfig? {
        val configs = source.filters.filter { it.hasOptions }
        val name = state.selectedFilters[HOME_CATEGORY_KEY]?.takeIf { it.isNotBlank() } ?: state.categoryName
        return configs.firstOrNull { it.key.equals(name.trim(), ignoreCase = true) } ?: configs.firstOrNull()
    }

    /** 当前分类：优先 categoryTypeId，其次已选筛选里的分类维度，最后分类名称 */
    private fun currentCategoryIdentity(state: SearchUiState, ep: SiteEndpoint): Pair<String, String> {
        val map = ep.categoryFilterMap
        val categoryKeys = setOf("type", "t", "tid", "category", "cid", "cat")
        val selectedCategory = state.selectedFilters.entries.firstOrNull { (k, value) ->
            value.isNotBlank() && (k.lowercase() in categoryKeys || value in map)
        }?.value.orEmpty()
        val id = state.categoryTypeId.ifBlank { selectedCategory }
        val name = state.categoryName.ifBlank {
            ep.filters.firstOrNull { it.key.lowercase() in categoryKeys }
                ?.options?.firstOrNull { it.id == selectedCategory }?.name.orEmpty()
        }
        return id to name
    }

    /** 首页「更多」进入固定列表模式 */
    fun openFixedList(
        sourceId: String,
        title: String,
        listTarget: String = "category",
        overrideUrl: String = "",
        initialFilters: Map<String, String> = emptyMap(),
        categoryTypeId: String = "",
    ) {
        if (!_searchState.value.fixedMode) {
            savedSearchSnapshot = _searchState.value
        }
        val source = _sources.value.firstOrNull { it.id == sourceId }
        if (source != null) syncRuleMode(source.mode)
        val filters = initialFilters.toMutableMap()
        if (categoryTypeId.isNotBlank() && !filters.containsKey("type")) {
            filters["type"] = categoryTypeId
        }
        // 首页带来的筛选只保留在新分类筛选组里仍存在的选项
        if (source != null) {
            val target = SearchUiState(searchAllSources = false, searchSourceId = sourceId, listTarget = listTarget, fixedTitle = title)
            val ep = resolveSearchEndpoint(target)
            if (ep != null) {
                val group = resolveCategoryFilters(source, ep, categoryTypeId, title)
                val kept = filters.filter { (k, value) ->
                    k == "type" || group.any { g -> g.key == k && (value.isBlank() || g.options.any { it.id == value }) }
                }
                filters.clear()
                filters.putAll(kept)
            }
        }
        _searchState.value = SearchUiState(
            fixedMode = true,
            fixedTitle = title,
            searchAllSources = false,
            searchSourceId = sourceId,
            listTarget = listTarget,
            selectedFilters = filters,
            overrideUrl = overrideUrl,
            categoryTypeId = categoryTypeId,
            categoryName = title,
            hasLoaded = false,
        )
        loadSearchPage(page = 1, append = false)
    }

    fun resetSearchToDiscoverMode() {
        _searchState.value = SearchUiState()
    }

    fun executeSearch(keywordOverride: String? = null) {
        val st = _searchState.value
        val ep = resolveSearchEndpoint(st)
        val needsKeyword = ep?.effectiveSearchable(effectiveListTarget(st) == "search") == true
        val kw = (keywordOverride ?: st.query).trim()
        if (needsKeyword && kw.isBlank() && st.listTarget == "search") {
            showToast("请输入搜索关键词")
            return
        }
        if (kw.isNotBlank()) {
            _searchState.update { it.copy(query = kw) }
            val updatedHistory = (listOf(kw) + _searchHistory.value.filter { it != kw }).take(20)
            _searchHistory.value = updatedHistory
            viewModelScope.launch(Dispatchers.IO) { repo.saveSearchHistory(updatedHistory) }
        }
        loadSearchPage(page = 1, append = false)
    }

    fun loadNextSearchPage() {
        val st = _searchState.value
        if (st.isSearching || st.isLoadingMore || !st.canLoadMore) return
        val ep = resolveSearchEndpoint(st)
        if (ep?.paging == false) return
        loadSearchPage(page = st.currentPage + 1, append = true)
    }

    fun reloadSearch() {
        loadSearchPage(page = 1, append = false, refreshing = true)
    }

    private fun maybeAutoloadList() {
        val st = _searchState.value
        if (st.searchAllSources) return
        val ep = resolveSearchEndpoint(st) ?: return
//        val searchable = ep.effectiveSearchable(effectiveListTarget(st) == "search")
        if (st.listTarget != "search") loadSearchPage(page = 1, append = false)
    }

    /** 当前站点实际使用的列表目标：记录的目标在该站点不存在时（如没有搜索的站点仍记着 search），改用站点可用的目标 */
    fun effectiveListTarget(state: SearchUiState = _searchState.value): String {
        if (state.searchAllSources && !state.fixedMode) return "search"
        val source = _sources.value.firstOrNull { it.id == state.searchSourceId } ?: return state.listTarget
        return source.preferredListTarget(state.listTarget)
    }

    fun resolveSearchEndpoint(state: SearchUiState = _searchState.value): SiteEndpoint? {
        val source = if (state.searchAllSources) null
        else _sources.value.firstOrNull { it.id == state.searchSourceId }
        if (source == null) return null
        val target = source.preferredListTarget(state.listTarget)
        return when {
            target.startsWith("list:") ->
                source.list(target.removePrefix("list:"))?.asEndpoint()
            target == "category" ->
                source.endpoint(SiteEndpointType.CATEGORY) ?: source.endpoint(SiteEndpointType.HOME)
            else -> source.endpoint(SiteEndpointType.SEARCH)
        }
    }

    private fun buildListParams(state: SearchUiState, endpoint: SiteEndpoint?): Map<String, String> {
        val params = linkedMapOf<String, String>()
        if (state.query.isNotBlank()) params["keyword"] = state.query.trim()
        val sortCfg = endpoint?.sort
        if (sortCfg != null) {
            val id = state.selectedSortId.ifBlank { sortCfg.options.firstOrNull()?.id.orEmpty() }
            if (id.isNotBlank()) params[sortCfg.param.ifBlank { "sort" }] = id
        }
        state.selectedFilters.forEach { (k, v) -> if (k.isNotBlank()) params[k] = v }
        return params
    }

    private fun loadSearchPage(page: Int, append: Boolean, refreshing: Boolean = false) {
        val state = _searchState.value
        val ua = _settings.value.customUserAgent

        if (state.searchAllSources && !state.fixedMode && state.listTarget == "search") {
            val targets = searchableSources().filter { it.hasEndpoint(SiteEndpointType.SEARCH) }
            if (targets.isEmpty()) {
                _searchState.update {
                    it.copy(error = "没有可用的搜索站点源", isSearching = false, isLoadingMore = false, isRefreshing = false, hasLoaded = true)
                }
                return
            }
            searchJob?.cancel()
            searchJob = viewModelScope.launch {
                _searchState.update {
                    when {
                        refreshing -> it.copy(isRefreshing = true, error = null)
                        append -> it.copy(isLoadingMore = true, error = null)
                        else -> it.copy(isSearching = true, isLoadingMore = false, isRefreshing = false, error = null, currentPage = 1, hasLoaded = true)
                    }
                }
                val results = targets.map { src ->
                    async {
                        SiteExecutor.search(src, state.query, page = page, userAgent = ua)
                    }
                }.awaitAll()
                val collected = results.flatMap { it.getOrDefault(emptyList()) }
                val firstError = results.firstOrNull { it.isFailure }?.exceptionOrNull()?.message
                debugPrint("results")
                debugPrint(results)
                val merged = if (append) {
                    val keys = _searchState.value.results.mapTo(HashSet()) { it.sourceRuleId + ":" + it.url.ifBlank { it.id } }
                    val fresh = collected.filter { it.sourceRuleId + ":" + it.url.ifBlank { it.id } !in keys }
                    _searchState.value.results + fresh
                } else {
                    collected.distinctBy { it.sourceRuleId + ":" + it.url.ifBlank { it.id } }
                }
                val addedCount = if (append) merged.size - _searchState.value.results.size else merged.size
                _searchState.update {
                    it.copy(
                        isSearching = false,
                        isLoadingMore = false,
                        isRefreshing = false,
                        results = merged,
                        currentPage = page,
                        canLoadMore = addedCount > 0,
                        error = if (merged.isEmpty()) (firstError ?: "未找到相关结果") else null,
                    )
                }
            }
            return
        }

        val source = _sources.value.firstOrNull { it.id == state.searchSourceId && it.enabled }
        val endpoint = resolveSearchEndpoint(state)
        if (source == null || endpoint == null) {
            _searchState.update {
                it.copy(error = "没有可用的列表配置", isSearching = false, isLoadingMore = false, isRefreshing = false, hasLoaded = true)
            }
            return
        }

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _searchState.update {
                when {
                    refreshing -> it.copy(isRefreshing = true, error = null)
                    append -> it.copy(isLoadingMore = true, error = null)
                    else -> it.copy(isSearching = true, isLoadingMore = false, isRefreshing = false, error = null, currentPage = 1, hasLoaded = true)
                }
            }
            val params = buildListParams(state, endpoint)
            var requestEndpoint = endpoint
            var override = state.overrideUrl.takeIf { it.isNotBlank() }
            // 分类列表没有首页带来的地址时，按站点首页筛选配置生成分类地址，否则只能请求到分类端点本身
            if (override == null && usesHomeFilters(state, source, endpoint)) {
                val cfg = homeFilterConfig(state, source)
                if (cfg != null) {
                    override = VideoHomeParser.buildFilterUrl(
                        baseUrl = source.baseUrl,
                        category = VideoHomeCategory(name = cfg.key, url = cfg.defaultUrl),
                        filterConfig = cfg,
                        selectedFilters = state.selectedFilters - HOME_CATEGORY_KEY,
                        page = page,
                    ).takeIf { it.isNotBlank() }
                }
            }
            val sortCfg = endpoint.sort
            if (sortCfg != null) {
                val key = sortCfg.param.ifBlank { "sort" }
                val id = params[key]
                if (!id.isNullOrBlank()) {
                    val applied = SiteRequestBuilder.withParam(requestEndpoint, override, key, id)
                    requestEndpoint = applied.first
                    override = applied.second
                }
            }
            val result = SiteExecutor.fetchConfiguredList(
                source = source,
                endpoint = requestEndpoint,
                params = params,
                overrideUrl = override,
                page = page,
                userAgent = ua,
                logLabel = state.listTarget,
            )
            debugPrint("loadSearchPage")

            val collected = result.getOrDefault(emptyList())
            val merged = if (append) {
                val keys = _searchState.value.results.mapTo(HashSet()) { it.sourceRuleId + ":" + it.url.ifBlank { it.id } }
                _searchState.value.results + collected.filter { it.sourceRuleId + ":" + it.url.ifBlank { it.id } !in keys }
            } else {
                collected
            }
            val addedCount = if (append) merged.size - _searchState.value.results.size else merged.size
            val pagingEnabled = endpoint.paging
            _searchState.update {
                it.copy(
                    isSearching = false,
                    isLoadingMore = false,
                    isRefreshing = false,
                    results = merged,
                    currentPage = page,
                    canLoadMore = pagingEnabled && addedCount > 0,
                    error = if (merged.isEmpty()) (result.exceptionOrNull()?.message ?: "未找到相关结果") else null,
                )
            }
        }
    }

    fun removeSearchHistoryItem(keyword: String) {
        val updated = _searchHistory.value.filter { it != keyword }
        _searchHistory.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSearchHistory(updated) }
    }

    fun clearSearchHistory() {
        _searchHistory.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) { repo.saveSearchHistory(emptyList()) }
    }

    // ==================== Maker Profile ====================

    fun openMakerProfile(item: VideoItem) {
        val sourceId = item.sourceRuleId.ifBlank { item.groupLabel }
        val source = _sources.value.firstOrNull { it.id == sourceId }
        if (source != null) syncRuleMode(source.mode)
        _makerProfileState.value = MakerProfileUiState(
            item = item,
            sourceId = sourceId,
            name = item.name,
            pic = item.pic,
            desc = item.desc,
            videos = item.rawFields["videos"] ?: item.rawFields["number"].orEmpty(),
            lastDate = item.rawFields["lastDate"] ?: item.rawFields["time"] ?: item.date,
            isLoading = true,
            sourceName = source?.name.orEmpty(),
        )
        makerProfilePageCache.clear()
        makerProfileLastPage = null
        loadMakerProfile(page = 1)
    }

    fun reloadMakerProfile() {
        loadMakerProfile(page = _makerProfileState.value.currentPage.coerceAtLeast(1), force = true)
    }

    fun previousMakerProfilePage() {
        val page = _makerProfileState.value.currentPage
        if (page <= 1 || _makerProfileState.value.isLoading) return
        loadMakerProfile(page = page - 1)
    }

    fun nextMakerProfilePage() {
        val st = _makerProfileState.value
        if (!st.hasNextPage || st.isLoading) return
        loadMakerProfile(page = st.currentPage + 1)
    }

    private fun loadMakerProfile(page: Int = 1, force: Boolean = false) {
        val st = _makerProfileState.value
        val item = st.item ?: return
        val source = _sources.value.firstOrNull { it.id == st.sourceId }
        val pagingEnabled = source?.endpoint(SiteEndpointType.MAKER_DETAIL)?.paging ?: true
        val cached = if (force) null else makerProfilePageCache[page]
        if (cached != null) {
            _makerProfileState.update {
                it.copy(
                    works = cached,
                    isLoading = false,
                    error = null,
                    currentPage = page,
                    pagingEnabled = pagingEnabled,
                    hasNextPage = makerHasNext(page, cached, pagingEnabled),
                )
            }
            return
        }
        makerProfileJob?.cancel()
        makerProfileJob = viewModelScope.launch {
            if (source == null || !source.hasEndpoint(SiteEndpointType.MAKER_DETAIL)) {
                _makerProfileState.update { it.copy(isLoading = false, error = "当前站点未配置制作商详情规则") }
                return@launch
            }
            if (item.url.isBlank()) {
                _makerProfileState.update { it.copy(isLoading = false, error = "制作商链接为空") }
                return@launch
            }
            val switchingPage = page != st.currentPage && st.works.isNotEmpty()
            _makerProfileState.update { it.copy(isLoading = true, error = null, pagingEnabled = pagingEnabled) }
            SiteExecutor.fetchMakerDetail(source, item.url, _settings.value.customUserAgent, page = page).fold(
                onSuccess = { (finalUrl, first) ->
                    fun str(key: String): String = (first[key] as? String)?.trim().orEmpty()
                    val rawWorks = (first["works"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
                    val works = rawWorks.mapNotNull { RuleMapper.mapRecordToVideoItem(it, source, finalUrl) }
                    val previousWorks = makerProfilePageCache[page - 1] ?: if (page == st.currentPage + 1) st.works else emptyList()
                    if (page > 1 && (works.isEmpty() || sameProfileWorks(works, previousWorks))) {
                        makerProfileLastPage = page - 1
                        _makerProfileState.update {
                            it.copy(
                                isLoading = false,
                                error = null,
                                hasNextPage = false,
                                pagingEnabled = pagingEnabled,
                            )
                        }
                        return@fold
                    }
                    makerProfilePageCache[page] = works
                    _makerProfileState.update {
                        it.copy(
                            name = str("name").ifBlank { it.name },
                            pic = WebParserEngine.resolveUrl(str("pic"), finalUrl).ifBlank { it.pic },
                            desc = str("desc").ifBlank { it.desc },
                            videos = str("videos").ifBlank { str("number") }.ifBlank { it.videos },
                            lastDate = str("lastDate").ifBlank { str("time") }.ifBlank { it.lastDate },
                            works = works,
                            isLoading = false,
                            error = null,
                            currentPage = page,
                            pagingEnabled = pagingEnabled,
                            hasNextPage = makerHasNext(page, works, pagingEnabled),
                        )
                    }
                },
                onFailure = { e ->
                    _makerProfileState.update {
                        it.copy(
                            isLoading = false,
                            error = if (switchingPage) it.error else (e.message ?: "制作商详情加载失败"),
                        )
                    }
                },
            )
        }
    }

    private fun makerHasNext(page: Int, works: List<VideoItem>, pagingEnabled: Boolean): Boolean {
        if (!pagingEnabled || works.isEmpty()) return false
        val last = makerProfileLastPage
        if (last != null && page >= last) return false
        return true
    }

    // ==================== Detail & Actor Profile ====================

    fun openVideoDetail(item: VideoItem, explicitSourceId: String? = null) {
        val targetId = explicitSourceId?.takeIf { it.isNotBlank() }
            ?: item.sourceRuleId.takeIf { it.isNotBlank() }
            ?: item.groupLabel
        val itemSource = _sources.value.firstOrNull { it.id == targetId }
        val source = _sources.value.firstOrNull { it.id == targetId && it.hasEndpoint(SiteEndpointType.DETAIL) }
            ?: itemSource?.let { origin ->
                // 列表源没有详情端点时，优先用同一站点（相同 BaseURL）上配置了详情的源，
                // 避免落到另一个站点的详情页，并把列表项地址当成那个站点的详情地址。
                _sources.value.firstOrNull {
                    it.enabled && it.id != origin.id && it.hasEndpoint(SiteEndpointType.DETAIL) &&
                        sameSiteHost(it.baseUrl, origin.baseUrl)
                }
            }
            ?: _sources.value.firstOrNull { it.enabled && it.hasEndpoint(SiteEndpointType.DETAIL) }
        if (source != null) syncRuleMode(source.mode)

        detailHistoryJob?.cancel()
        detailHistoryJob = viewModelScope.launch {
            delay(3000L)
            recordHistoryEntry(item)
        }

        if (source == null) {
            _detailState.value = DetailUiState(
                baseItem = item,
                detail = null,
                isLoading = false,
                error = "未找到可用的详情端点，请在规则管理中导入站点源 v2",
            )
            return
        }
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _detailState.value = DetailUiState(
                baseItem = item,
                detail = null,
                isLoading = true,
                selectedSourceId = source.id,
            )
            val res = SiteExecutor.fetchDetail(source, item, userAgent = _settings.value.customUserAgent)
            res.fold(
                onSuccess = { detail ->
                    _detailState.update { it.copy(detail = detail, isLoading = false, error = null) }
                },
                onFailure = { e ->
                    _detailState.update { it.copy(isLoading = false, error = e.message ?: "详情加载失败") }
                },
            )
        }
    }

    fun openUserProfile(actor: ActorItem, sourceId: String) {
        val source = _sources.value.firstOrNull { it.id == sourceId }
        if (source != null) syncRuleMode(source.mode)
        _userProfileState.value = UserProfileUiState(
            actor = actor,
            sourceId = sourceId,
            info = actor,
            isLoading = true,
            sourceName = source?.name.orEmpty(),
        )
        userProfilePageCache.clear()
        userProfileLastPage = null
        loadUserProfile(actor, sourceId, page = 1)
    }

    fun reloadUserProfile() {
        val st = _userProfileState.value
        val actor = st.actor ?: return
        loadUserProfile(actor, st.sourceId, page = st.currentPage.coerceAtLeast(1), force = true)
    }

    fun previousUserProfilePage() {
        val st = _userProfileState.value
        val actor = st.actor ?: return
        if (st.currentPage <= 1 || st.isLoading) return
        loadUserProfile(actor, st.sourceId, page = st.currentPage - 1)
    }

    fun nextUserProfilePage() {
        val st = _userProfileState.value
        val actor = st.actor ?: return
        if (!st.hasNextPage || st.isLoading) return
        loadUserProfile(actor, st.sourceId, page = st.currentPage + 1)
    }

    private fun loadUserProfile(actor: ActorItem, sourceId: String, page: Int = 1, force: Boolean = false) {
        val source = _sources.value.firstOrNull { it.id == sourceId }
        val useDetail = source != null && source.hasEndpoint(SiteEndpointType.USER_DETAIL) && actor.url.isNotBlank()
        val pagingEnabled = when {
            useDetail -> source?.endpoint(SiteEndpointType.USER_DETAIL)?.paging ?: true
            source != null && source.hasEndpoint(SiteEndpointType.SEARCH) -> source.endpoint(SiteEndpointType.SEARCH)?.paging ?: true
            else -> false
        }
        val st = _userProfileState.value
        val cached = if (force) null else userProfilePageCache[page]
        if (cached != null) {
            _userProfileState.update {
                it.copy(
                    works = cached,
                    isLoading = false,
                    error = if (cached.isEmpty() && it.fromSearch) "未找到相关作品" else null,
                    currentPage = page,
                    pagingEnabled = pagingEnabled,
                    hasNextPage = userHasNext(page, cached, pagingEnabled),
                )
            }
            return
        }
        userProfileJob?.cancel()
        userProfileJob = viewModelScope.launch {
            val switchingPage = page != st.currentPage && st.works.isNotEmpty()
            if (source != null && source.hasEndpoint(SiteEndpointType.USER_DETAIL) && actor.url.isNotBlank()) {
                _userProfileState.update { it.copy(isLoading = true, error = null, pagingEnabled = pagingEnabled) }
                val res = SiteExecutor.fetchUserDetail(source, actor.url, _settings.value.customUserAgent, page = page)
                res.fold(
                    onSuccess = { (finalUrl, first) ->
                        fun str(key: String): String = (first[key] as? String)?.trim().orEmpty()
                        val info = actor.copy(
                            name = str("name").ifBlank { actor.name },
                            pic = WebParserEngine.resolveUrl(str("pic"), finalUrl).ifBlank { actor.pic },
                            alias = str("alias").ifBlank { actor.alias },
                            desc = str("desc").ifBlank { actor.desc },
                            age = str("age").ifBlank { actor.age },
                            height = str("height").ifBlank { actor.height },
                            bust = str("bust").ifBlank { actor.height },
                            waist = str("waist").ifBlank { actor.height },
                            hip = str("hip").ifBlank { actor.height },
                            videos = str("videos").ifBlank { actor.videos },
                        )
                        val rawWorks = (first["works"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
                        val works = rawWorks.mapNotNull { RuleMapper.mapRecordToVideoItem(it, source, finalUrl) }
                        if (rejectEmptyProfilePage(page, works, userProfilePageCache[page - 1] ?: if (page == st.currentPage + 1) st.works else emptyList())) {
                            userProfileLastPage = page - 1
                            _userProfileState.update {
                                it.copy(isLoading = false, hasNextPage = false, pagingEnabled = pagingEnabled)
                            }
                            return@fold
                        }
                        userProfilePageCache[page] = works
                        _userProfileState.update {
                            it.copy(
                                info = if (page == 1 || it.info == null) info else it.info,
                                works = works,
                                isLoading = false,
                                error = null,
                                fromSearch = false,
                                currentPage = page,
                                pagingEnabled = pagingEnabled,
                                hasNextPage = userHasNext(page, works, pagingEnabled),
                            )
                        }
                    },
                    onFailure = { e ->
                        _userProfileState.update {
                            it.copy(
                                isLoading = false,
                                error = if (switchingPage) it.error else (e.message ?: "演员详情加载失败"),
                            )
                        }
                    },
                )
            } else if (source != null && source.hasEndpoint(SiteEndpointType.SEARCH)) {
                _userProfileState.update { it.copy(isLoading = true, error = null, pagingEnabled = pagingEnabled) }
                val res = SiteExecutor.search(source, actor.name, page = page, userAgent = _settings.value.customUserAgent)
                res.fold(
                    onSuccess = { works ->
                        if (rejectEmptyProfilePage(page, works, userProfilePageCache[page - 1] ?: if (page == st.currentPage + 1) st.works else emptyList())) {
                            userProfileLastPage = page - 1
                            _userProfileState.update {
                                it.copy(isLoading = false, hasNextPage = false, pagingEnabled = pagingEnabled, fromSearch = true)
                            }
                            return@fold
                        }
                        userProfilePageCache[page] = works
                        _userProfileState.update {
                            it.copy(
                                works = works,
                                isLoading = false,
                                error = if (works.isEmpty()) "未找到相关作品" else null,
                                fromSearch = true,
                                currentPage = page,
                                pagingEnabled = pagingEnabled,
                                hasNextPage = userHasNext(page, works, pagingEnabled),
                            )
                        }
                    },
                    onFailure = { e ->
                        _userProfileState.update {
                            it.copy(
                                isLoading = false,
                                error = if (switchingPage) it.error else (e.message ?: "加载失败"),
                                fromSearch = true,
                            )
                        }
                    },
                )
            } else {
                _userProfileState.update { it.copy(isLoading = false, error = "当前站点未配置演员详情或搜索端点") }
            }
        }
    }

    private fun userHasNext(page: Int, works: List<VideoItem>, pagingEnabled: Boolean): Boolean {
        if (!pagingEnabled || works.isEmpty()) return false
        val last = userProfileLastPage
        if (last != null && page >= last) return false
        return true
    }

    private fun rejectEmptyProfilePage(page: Int, works: List<VideoItem>, previousWorks: List<VideoItem>): Boolean {
        return page > 1 && (works.isEmpty() || sameProfileWorks(works, previousWorks))
    }

    private fun sameProfileWorks(a: List<VideoItem>, b: List<VideoItem>): Boolean {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return false
        return a.map { it.url.ifBlank { it.id } } == b.map { it.url.ifBlank { it.id } }
    }

    // ==================== Player & Mini-Player ====================

    private fun playerSourceFor(req: PlayerLaunchRequest): SiteSource? {
        val id = req.playerSourceId.ifBlank { req.videoItem.sourceRuleId.ifBlank { req.videoItem.groupLabel } }
        return _sources.value.firstOrNull { it.id == id && it.enabled && it.hasEndpoint(SiteEndpointType.PLAYER) }
    }

    private fun resolvePlayerPage(pageUrl: String, source: SiteSource, episodeNameHint: String = "") {
        playerPageJob?.cancel()
        playerPageJob = viewModelScope.launch {
            _playerRequest.update { it?.copy(isResolvingPlayerPage = true) }
            val res = SiteExecutor.fetchPlayerPage(source, pageUrl, _settings.value.customUserAgent)
            res.fold(
                onSuccess = { info ->
                    _playerRequest.update { cur ->
                        if (cur == null) null
                        else {
                            val mergedEps = if (info.episodes.isNotEmpty()) info.episodes else cur.episodes
                            val epName = info.episode.ifBlank { episodeNameHint.ifBlank { cur.episodeName } }
                            val idx = PlayerPlaybackLogic.resolveCurrentEpisodeIndex(
                                episodes = mergedEps,
                                pageUrl = pageUrl,
                                playUrl = info.src.ifBlank { cur.playUrl },
                                episodeName = epName,
                                previousIndex = cur.currentEpisodeIndex,
                            )
                            cur.copy(
                                playUrl = info.src.ifBlank { cur.playUrl },
                                episodeName = epName,
                                episodes = mergedEps,
                                currentEpisodeIndex = idx,
                                playerPage = info,
                                pageUrl = pageUrl,
                                isResolvingPlayerPage = false,
                            )
                        }
                    }
                },
                onFailure = {
                    _playerRequest.update { it?.copy(isResolvingPlayerPage = false) }
                },
            )
        }
    }

    fun switchPlayerToPage(pageUrl: String, episodeName: String = "", index: Int = -1) {
        val req = _playerRequest.value ?: return
        if (pageUrl.isBlank()) return
        playerPageJob?.cancel()
        val targetIndex = if (index >= 0) index else PlayerPlaybackLogic.resolveCurrentEpisodeIndex(
            episodes = req.episodes,
            pageUrl = pageUrl,
            episodeName = episodeName,
            previousIndex = -1,
        )
        val targetName = episodeName.ifBlank {
            req.episodes.getOrNull(targetIndex)?.name.orEmpty().ifBlank { req.episodeName }
        }
        _playerRequest.value = req.copy(
            playUrl = pageUrl,
            episodeName = targetName,
            currentEpisodeIndex = targetIndex,
            resumePositionMs = 0L,
            playerPage = if (_duoduoDirect.value?.session == playerSession) req.playerPage else null,
            pageUrl = pageUrl,
            isResolvingPlayerPage = false,
        )
        if (RuleMapper.isDirectMediaUrl(pageUrl)) return
        val source = playerSourceFor(req) ?: return
        resolvePlayerPage(pageUrl, source, episodeName)
    }

    fun canPlayNextEpisode(): Boolean {
        val req = _playerRequest.value ?: return false
        return PlayerPlaybackLogic.resolveNextEpisodeTarget(
            episodes = req.episodes,
            currentIndex = req.currentEpisodeIndex,
            pageUrl = req.pageUrl,
            playUrl = req.playUrl,
            episodeName = req.episodeName,
            nextUrl = req.playerPage?.nextUrl.orEmpty(),
            nextSrc = req.playerPage?.nextSrc.orEmpty(),
        ) != null
    }

    fun canPlayPreviousEpisode(): Boolean {
        val req = _playerRequest.value ?: return false
        return PlayerPlaybackLogic.resolvePreviousEpisodeTarget(
            episodes = req.episodes,
            currentIndex = req.currentEpisodeIndex,
            pageUrl = req.pageUrl,
            playUrl = req.playUrl,
            episodeName = req.episodeName,
            preUrl = req.playerPage?.preUrl.orEmpty(),
        ) != null
    }

    fun playNextEpisode() {
        val req = _playerRequest.value ?: return
        val target = PlayerPlaybackLogic.resolveNextEpisodeTarget(
            episodes = req.episodes,
            currentIndex = req.currentEpisodeIndex,
            pageUrl = req.pageUrl,
            playUrl = req.playUrl,
            episodeName = req.episodeName,
            nextUrl = req.playerPage?.nextUrl.orEmpty(),
            nextSrc = req.playerPage?.nextSrc.orEmpty(),
        ) ?: return
        if (target.directSrc.isNotBlank() && RuleMapper.isDirectMediaUrl(target.directSrc)) {
            playerPageJob?.cancel()
            _playerRequest.value = req.copy(
                playUrl = target.directSrc,
                resumePositionMs = 0L,
                playerPage = null,
                isResolvingPlayerPage = false,
            )
            if (target.metadataPageUrl.isNotBlank()) {
                val source = playerSourceFor(req)
                if (source != null) {
                    _playerRequest.update { it?.copy(pageUrl = target.metadataPageUrl) }
                    resolvePlayerPage(target.metadataPageUrl, source)
                    _playerRequest.update { it?.copy(playUrl = target.directSrc) }
                }
            }
            return
        }
        switchPlayerToPage(target.url, target.episodeName, target.episodeIndex)
    }

    fun playPreviousEpisode() {
        val req = _playerRequest.value ?: return
        val target = PlayerPlaybackLogic.resolvePreviousEpisodeTarget(
            episodes = req.episodes,
            currentIndex = req.currentEpisodeIndex,
            pageUrl = req.pageUrl,
            playUrl = req.playUrl,
            episodeName = req.episodeName,
            preUrl = req.playerPage?.preUrl.orEmpty(),
        ) ?: return
        switchPlayerToPage(target.url, target.episodeName, target.episodeIndex)
    }

    // ==================== 多多影视：直接进入播放页 ====================

    internal var playerSession: Long = 0L
        private set
    private val _duoduoDirect = MutableStateFlow<com.account.cavideo.data.engine.DuoduoDirectState?>(null)
    internal val duoduoDirect: StateFlow<com.account.cavideo.data.engine.DuoduoDirectState?> = _duoduoDirect.asStateFlow()
    private var duoduoDirectJob: Job? = null
    private var launchingDuoduoDirect = false

    fun isDuoduoVideo(item: VideoItem): Boolean {
        val targetId = item.sourceRuleId.ifBlank { item.groupLabel }
        val source = _sources.value.firstOrNull { it.id == targetId }
        return if (source != null) com.account.cavideo.data.engine.DuoduoPlayPages.isDuoduo(source)
        else com.account.cavideo.data.engine.DuoduoPlayPages.isDuoduoItem(item)
    }

    private fun findDuoduoHistory(item: VideoItem): WatchHistoryItem? =
        _watchHistory.value.firstOrNull { h ->
            h.id == item.id && isDuoduoVideo(h.toVideoItem())
        }

    fun openDuoduoDirect(item: VideoItem, explicitHistory: WatchHistoryItem? = null) {
        detailHistoryJob?.cancel()
        detailJob?.cancel()
        duoduoDirectJob?.cancel()
        stopAndClosePlayer()
        playerSession++
        duoduoTransition = true
        val history = explicitHistory ?: findDuoduoHistory(item)
        _duoduoDirect.value = com.account.cavideo.data.engine.DuoduoDirectState(
            session = playerSession,
            item = item,
            history = history,
        )
        loadDuoduoDirect()
    }

    fun retryDuoduoDirect() {
        val state = _duoduoDirect.value ?: return
        if (state.loading) return
        _duoduoDirect.value = state.copy(loading = true, error = null)
        loadDuoduoDirect()
    }

    fun cancelPendingDuoduo(session: Long) {
        val state = _duoduoDirect.value ?: return
        if (state.session == session && playerSession == session && (state.loading || state.error != null)) {
            duoduoDirectJob?.cancel()
            duoduoDirectJob = null
            _duoduoDirect.value = state.copy(loading = false, error = state.error ?: "已取消")
        }
    }

    internal var duoduoTransition: Boolean = false
        private set

    private fun loadDuoduoDirect() {
        val state = _duoduoDirect.value ?: return
        duoduoDirectJob?.cancel()
        val item = state.item
        val dd = com.account.cavideo.data.engine.DuoduoPlayPages
        val targetId = item.sourceRuleId.ifBlank { item.groupLabel }
        val source = _sources.value.firstOrNull {
            it.id == targetId && dd.isDuoduo(it) && it.hasEndpoint(SiteEndpointType.DETAIL)
        } ?: _sources.value.firstOrNull {
            dd.isDuoduo(it) && it.enabled && it.hasEndpoint(SiteEndpointType.DETAIL)
        } ?: _sources.value.firstOrNull {
            dd.isDuoduo(it) && it.hasEndpoint(SiteEndpointType.DETAIL)
        }
        if (source == null) {
            _duoduoDirect.value = state.copy(loading = false, error = "未找到多多影视的详情配置，请在规则管理中检查站点源")
            return
        }
        syncRuleMode(source.mode)
        duoduoDirectJob = viewModelScope.launch {
            val res = SiteExecutor.fetchDetail(source, item, userAgent = _settings.value.customUserAgent)
            if (!isActive || _duoduoDirect.value?.session != state.session || playerSession != state.session) return@launch
            res.fold(
                onSuccess = { detail ->
                    val lines = com.account.cavideo.data.engine.DuoduoDirectSelection.sources(detail)
                    val history = state.history ?: findDuoduoHistory(detail.item)
                    val selection = com.account.cavideo.data.engine.DuoduoDirectSelection.select(lines, history)
                    if (selection == null) {
                        _duoduoDirect.value = state.copy(loading = false, error = "当前影片暂无可播放的线路或剧集")
                    } else {
                        val all = lines.flatMap { it.episodes }
                        val idx = all.indexOfFirst { it == selection.episode }
                        val base = detail.item
                        val sameId = base.id.ifBlank { item.id }
                        val playItem = base.copy(
                            id = sameId.ifBlank { base.id },
                            name = base.name.ifBlank { item.name },
                            pic = base.pic.ifBlank { item.pic },
                            url = base.url.ifBlank { item.url },
                            desc = base.desc.ifBlank { item.desc },
                            sourceRuleId = source.id,
                            sourceRuleName = source.name,
                            groupLabel = source.id,
                        )
                        val ep = selection.episode
                        val resume = if (selection.restoredFromHistory && history != null && _settings.value.autoResumeProgress) {
                            history.positionMs
                        } else 0L
                        launchingDuoduoDirect = true
                        try {
                            launchPlayer(playItem, ep.url, ep.name, all, idx.coerceAtLeast(0))
                        } finally {
                            launchingDuoduoDirect = false
                        }
                        _playerRequest.update {
                            it?.copy(
                                currentEpisodeIndex = idx,
                                resumePositionMs = resume,
                                playerPage = com.account.cavideo.data.model.PlayerPageInfo(
                                    name = playItem.name,
                                    desc = playItem.desc,
                                    sources = lines,
                                ),
                            )
                        }
                        if (history != null && !selection.restoredFromHistory) {
                            recordHistoryEntry(playItem, playUrl = ep.url, episodeName = ep.name, resetPosition = true)
                        }
                        _duoduoDirect.value = state.copy(loading = false, error = null)
                    }
                },
                onFailure = { e ->
                    _duoduoDirect.value = state.copy(loading = false, error = e.message ?: "加载影片失败")
                },
            )
        }
    }

    fun launchPlayer(
        item: VideoItem,
        playUrl: String,
        episodeName: String = "",
        episodes: List<EpisodeItem> = emptyList(),
        currentIndex: Int = 0,
    ) {
        if (!launchingDuoduoDirect) {
            duoduoTransition = _duoduoDirect.value != null
            duoduoDirectJob?.cancel()
            duoduoDirectJob = null
            _duoduoDirect.value = null
            playerSession++
        }
        _isMiniPlayerActive.value = false
        releaseNativePlayer()
        val existingHistory = if (launchingDuoduoDirect) findDuoduoHistory(item) else _watchHistory.value.firstOrNull { it.id == item.id }
        val resumePos = if (_settings.value.autoResumeProgress && existingHistory != null && existingHistory.playUrl == playUrl) {
            existingHistory.positionMs
        } else 0L

        val initialPageUrl = if (playUrl.isNotBlank() && !RuleMapper.isDirectMediaUrl(playUrl)) playUrl else ""
        val resolvedInitialIndex = PlayerPlaybackLogic.resolveCurrentEpisodeIndex(
            episodes = episodes,
            pageUrl = initialPageUrl,
            playUrl = playUrl,
            episodeName = episodeName,
            previousIndex = currentIndex,
        )
        val sourceId = item.sourceRuleId.ifBlank { item.groupLabel }
        val playerSource = if (playUrl.isNotBlank() && !RuleMapper.isDirectMediaUrl(playUrl)) {
            _sources.value.firstOrNull { it.id == sourceId && it.enabled && it.hasEndpoint(SiteEndpointType.PLAYER) }
        } else null
        val playerUa = playerSource?.endpoint(SiteEndpointType.PLAYER)?.request?.userAgent.orEmpty()
            .ifBlank { _settings.value.customUserAgent }

        _playerRequest.value = PlayerLaunchRequest(
            videoItem = item,
            playUrl = playUrl,
            episodeName = episodeName,
            episodes = episodes,
            currentEpisodeIndex = resolvedInitialIndex,
            resumePositionMs = resumePos,
            pageUrl = initialPageUrl,
            playerSourceId = playerSource?.id.orEmpty(),
            webUserAgent = playerUa,
        )
        recordHistoryEntry(item, playUrl = playUrl, episodeName = episodeName)
        playerPageJob?.cancel()
        if (playerSource != null) {
            resolvePlayerPage(playUrl, playerSource, episodeName)
        }
    }

    fun updatePlayerProgress(item: VideoItem, playUrl: String, episodeName: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        recordHistoryEntry(item, playUrl = playUrl, episodeName = episodeName, positionMs = positionMs, durationMs = durationMs)
    }

    @OptIn(UnstableApi::class)
    fun acquireNativePlayer(
        url: String,
        userAgent: String,
        resumePositionMs: Long = 0L,
        speed: Float = 1.0f,
    ): ExoPlayer {
        val existing = _activeExoPlayer.value
        if (existing != null && activeExoUrl == url && activeExoUserAgent == userAgent) {
            existing.playbackParameters = PlaybackParameters(speed)
            return existing
        }
        releaseNativePlayer()
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
        val player = ExoPlayer.Builder(getApplication())
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(url))
                if (resumePositionMs > 0L) seekTo(resumePositionMs)
                playbackParameters = PlaybackParameters(speed)
                prepare()
                playWhenReady = true
            }
        activeExoUrl = url
        activeExoUserAgent = userAgent
        _activeExoPlayer.value = player
        return player
    }

    fun releaseNativePlayer() {
        val player = _activeExoPlayer.value
        _activeExoPlayer.value = null
        activeExoUrl = ""
        activeExoUserAgent = ""
        if (player != null) {
            val req = _playerRequest.value
            val dur = runCatching { player.duration }.getOrDefault(0L)
            val pos = runCatching { player.currentPosition }.getOrDefault(0L)
            if (req != null && dur > 0L) {
                updatePlayerProgress(req.videoItem, req.playUrl, req.episodeName, pos, dur)
            }
            runCatching {
                player.playWhenReady = false
                player.stop()
                player.clearMediaItems()
                player.release()
            }
        }
    }

    fun consumeMiniPlayerResumePosition(targetUrl: String): Long {
        val player = _activeExoPlayer.value ?: return 0L
        val pos = if (activeExoUrl == targetUrl) runCatching { player.currentPosition }.getOrDefault(0L) else 0L
        releaseNativePlayer()
        return pos.coerceAtLeast(0L)
    }

    fun enterMiniPlayer(): Boolean {
        if (_activeExoPlayer.value == null || _playerRequest.value == null) return false
        _isMiniPlayerActive.value = true
        return true
    }

    fun restoreFromMiniPlayer() {
        _isMiniPlayerActive.value = false
    }

    fun stopAndClosePlayer() {
        duoduoDirectJob?.cancel()
        duoduoDirectJob = null
        _duoduoDirect.value = null
        playerPageJob?.cancel()
        _isMiniPlayerActive.value = false
        runCatching { GSYVideoManager.releaseAllVideos() }
        releaseNativePlayer()
        _playerRequest.value = null
    }

    // ==================== Favorites & History ====================

    fun toggleFavorite(item: VideoItem) {
        val exists = _favorites.value.any { it.id == item.id }
        val updated = if (exists) _favorites.value.filter { it.id != item.id }
        else listOf(FavoriteItem.fromVideoItem(item)) + _favorites.value
        _favorites.value = updated
        showToast(if (exists) "已取消收藏" else "已加入追剧收藏")
        viewModelScope.launch(Dispatchers.IO) { repo.saveFavorites(updated) }
    }


    private fun sameSiteHost(left: String, right: String): Boolean {
        fun hostOf(raw: String): String {
            val value = raw.trim()
            if (value.isEmpty()) return ""
            val uri = runCatching { java.net.URI(value) }.getOrNull()
            return uri?.host?.lowercase().orEmpty().ifBlank { value.lowercase() }
        }
        val a = hostOf(left)
        val b = hostOf(right)
        return a.isNotBlank() && a == b
    }

    private fun recordHistoryEntry(
        item: VideoItem,
        playUrl: String = "",
        episodeName: String = "",
        positionMs: Long = 0L,
        durationMs: Long = 0L,
        resetPosition: Boolean = false,
    ) {
        val prev = _watchHistory.value.firstOrNull { it.id == item.id }
        val entry = WatchHistoryItem(
            id = item.id,
            name = item.name,
            pic = item.pic,
            url = item.url,
            playUrl = playUrl.ifBlank { prev?.playUrl.orEmpty() },
            episodeName = episodeName.ifBlank { prev?.episodeName.orEmpty() },
            sourceRuleId = item.sourceRuleId,
            sourceRuleName = item.sourceRuleName,
            groupLabel = item.groupLabel,
            positionMs = if (resetPosition) 0L else if (positionMs > 0L) positionMs else (prev?.positionMs ?: 0L),
            durationMs = if (resetPosition) 0L else if (durationMs > 0L) durationMs else (prev?.durationMs ?: 0L),
            watchedAt = System.currentTimeMillis(),
            date = item.date.ifBlank { prev?.date.orEmpty() },
            type = item.type.ifBlank { prev?.type.orEmpty() },
            duration = item.duration.ifBlank { prev?.duration.orEmpty() },
            desc = item.desc.ifBlank { prev?.desc.orEmpty() },
            remark = item.remark.ifBlank { prev?.remark.orEmpty() },
        )
        val updated = (listOf(entry) + _watchHistory.value.filter { it.id != item.id }).take(100)
        _watchHistory.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveHistory(updated) }
    }

    fun removeHistoryItem(id: String) {
        val updated = _watchHistory.value.filter { it.id != id }
        _watchHistory.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveHistory(updated) }
    }

    fun clearHistory() {
        _watchHistory.value = emptyList()
        showToast("已清空观看历史")
        viewModelScope.launch(Dispatchers.IO) { repo.saveHistory(emptyList()) }
    }

    // ==================== Site Source v2 Management & PC Upload ====================

    fun importSourcesFromJson(rawJson: String, replace: Boolean = false): Result<Int> = runCatching {
        val imported = SiteSourceBundle.parseImportJson(rawJson)
        val next = if (replace) {
            imported
        } else {
            val map = linkedMapOf<String, SiteSource>()
            _sources.value.forEach { map[it.id] = it }
            imported.forEach { map[it.id] = it }
            map.values.toList()
        }
        applySourcesList(next, persist = true)
        ensureValidHomeSource(next)
        showToast(if (replace) "已覆盖导入 ${imported.size} 个站点源" else "已导入 ${imported.size} 个站点源")
        loadHome(page = 1, append = false)
        imported.size
    }.onFailure { err ->
        showToast("导入失败：${err.message ?: "JSON 格式错误"}")
    }

    fun addMacCmsSource(name: String, baseUrl: String, mode: AppRuleMode = AppRuleMode.VIDEO): Result<SiteSource> = runCatching {
        require(baseUrl.trim().startsWith("http")) { "请填写完整的 http(s):// 接口地址" }
        val source = SiteSource.macCmsPreset(name = name, baseUrl = baseUrl, mode = mode)
        upsertSource(source)
        showToast("已添加 MacCMS 站点「${source.name}」")
        source
    }.onFailure { showToast(it.message ?: "添加失败") }

    fun addJsonSource(
        name: String,
        baseUrl: String,
        listPath: String,
        categoriesPath: String,
        detailUrlTemplate: String,
        mode: AppRuleMode = AppRuleMode.VIDEO,
    ): Result<SiteSource> = runCatching {
        require(baseUrl.trim().startsWith("http")) { "请填写完整的 http(s):// 接口地址" }
        val cfg = JsonParseConfig(
            list = listPath.trim().ifBlank { "list" },
            categories = categoriesPath.trim().ifBlank { "class" },
            detailUrlTemplate = detailUrlTemplate.trim(),
        )
        val source = SiteSource.jsonPreset(name = name, baseUrl = baseUrl, jsonConfig = cfg, mode = mode)
        upsertSource(source)
        showToast("已添加 JSON 站点「${source.name}」")
        source
    }.onFailure { showToast(it.message ?: "添加失败") }

    private fun upsertSource(source: SiteSource) {
        val next = _sources.value.filter { it.id != source.id } + source
        applySourcesList(next, persist = true)
        if (_settings.value.homeSourceId.isBlank()) {
            setHomeSource(source.id)
        }
    }

    private fun ensureValidHomeSource(list: List<SiteSource>) {
        val currentId = _settings.value.homeSourceId
        if (currentId.isNotBlank() && list.any { it.id == currentId && it.enabled }) return
        val first = list.firstOrNull { it.enabled && (it.hasEndpoint(SiteEndpointType.HOME) || it.hasEndpoint(SiteEndpointType.CATEGORY)) }
        val updated = _settings.value.copy(
            homeSourceId = first?.id.orEmpty(),
            ruleMode = first?.mode ?: AppRuleMode.VIDEO,
        )
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
    }

    /** 快捷修改站点基础信息（换域名时规则不变）；baseUrl 去掉首尾空白与结尾多余的 / */
    fun updateSiteSourceBasic(sourceId: String, name: String, baseUrl: String, mode: AppRuleMode): Result<Unit> = runCatching {
        val url = baseUrl.trim().let { raw ->
            // 仅域名时去掉尾部斜杠；带路径的接口地址（如 /api.php/provide/vod/）保留原样
            if (raw.substringAfter("://", "").trimEnd('/').contains('/')) raw else raw.trimEnd('/')
        }
        require(url.startsWith("http://") || url.startsWith("https://")) { "请填写以 http:// 或 https:// 开头的完整地址" }
        require(_sources.value.any { it.id == sourceId }) { "站点源不存在" }
        val next = _sources.value.map {
            if (it.id == sourceId) it.copy(name = name.trim().ifBlank { it.name }, baseUrl = url, mode = mode) else it
        }
        applySourcesList(next, persist = true)
        if (_settings.value.homeSourceId == sourceId) {
            syncRuleMode(mode)
            loadHome(page = 1, append = false)
        }
        showToast("已保存站点信息")
    }.onFailure { showToast(it.message ?: "保存失败") }

    /** 复制站点源：新 id、名称加「 副本」，其余规则完整复用，插在原站点之后 */
    fun duplicateSiteSource(sourceId: String) {
        val list = _sources.value
        val index = list.indexOfFirst { it.id == sourceId }
        if (index < 0) return
        val source = list[index]
        var id = source.id + "_copy"
        var n = 2
        while (list.any { it.id == id }) id = source.id + "_copy" + n++
        val copy = source.copy(id = id, name = source.name + " 副本")
        applySourcesList(list.subList(0, index + 1) + copy + list.subList(index + 1, list.size), persist = true)
        showToast("已复制为「${copy.name}」，可用「改域名」换成新地址")
    }

    fun moveSiteSourceToTop(sourceId: String) {
        val list = _sources.value
        val source = list.firstOrNull { it.id == sourceId } ?: return
        if (list.first().id == sourceId) return
        applySourcesList(listOf(source) + list.filter { it.id != sourceId }, persist = true)
    }

    fun moveSiteSourceUp(sourceId: String) {
        val list = _sources.value.toMutableList()
        val index = list.indexOfFirst { it.id == sourceId }
        if (index <= 0) return
        list[index] = list[index - 1].also { list[index - 1] = list[index] }
        applySourcesList(list, persist = true)
    }

    fun toggleSourceEnabled(sourceId: String, enabled: Boolean) {
        val next = _sources.value.map { if (it.id == sourceId) it.copy(enabled = enabled) else it }
        applySourcesList(next, persist = true)
    }

    fun deleteSource(sourceId: String) {
        val next = _sources.value.filter { it.id != sourceId }
        applySourcesList(next, persist = true)
        ensureValidHomeSource(next)
        showToast("已删除站点源")
    }

    fun clearAllSources() {
        applySourcesList(emptyList(), persist = true)
        ensureValidHomeSource(emptyList())
        _homeState.value = HomeUiState()
        showToast("已清空所有站点源")
    }

    fun saveSourceJson(sourceId: String, rawJson: String): Result<Unit> = runCatching {
        val parsed = SiteSourceBundle.parseImportJson(rawJson)
        val incoming = parsed.first()
        val next = _sources.value.map { if (it.id == sourceId) incoming.copy(id = sourceId) else it }
        applySourcesList(next, persist = true)
        showToast("已保存站点源 JSON")
    }.onFailure { showToast("JSON 无效：${it.message ?: "格式错误"}") }

    fun exportAllSourcesJson(): String = repo.exportSourcesJson(_sources.value)

    fun exportCompatibleSourcesJson(): Result<String> = runCatching {
        SiteSourceBundle(version = 2, sources = _sources.value).toJson().toString(2)
    }

    fun exportSingleSourceJson(source: SiteSource): String =
        SiteSourceBundle(version = 3, sources = listOf(source)).toJson().toString(2)

    // ==================== PC LAN Upload ====================

    fun hasLocalNetworkPermission(): Boolean {
        // Android 17（API 37）起，访问局域网需要 ACCESS_LOCAL_NETWORK 运行时权限
        if (Build.VERSION.SDK_INT < 37) return true
        return ContextCompat.checkSelfPermission(
            getApplication(),
            LOCAL_NETWORK_PERMISSION,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    fun onPcUploadLocalNetworkPermissionResult(granted: Boolean) {
        if (granted) startPcUpload()
        else {
            _pcUploadInfo.value = null
            _pcUploadStatus.value = LOCAL_NETWORK_DENIED_STATUS
        }
    }

    fun retryPcUploadIfLocalNetworkGranted() {
        if (_pcUploadStatus.value == LOCAL_NETWORK_DENIED_STATUS && hasLocalNetworkPermission()) {
            startPcUpload()
        }
    }

    fun startPcUpload(): Boolean {
        stopPcUploadServerOnly()
        if (!hasLocalNetworkPermission()) {
            _pcUploadInfo.value = null
            _pcUploadStatus.value = LOCAL_NETWORK_DENIED_STATUS
            return true
        }
        val server = RuleUploadServer { fileName, text -> handlePcUpload(fileName, text) }
        return try {
            bindUploadProcessToLan()
            val port = server.start()
            uploadServer = server
            val urls = RuleUploadServer.lanAddresses().map { "http://$it:$port" }
            val emulator = Build.FINGERPRINT.startsWith("generic") ||
                Build.FINGERPRINT.contains("emulator", true) ||
                Build.MODEL.contains("sdk", true) ||
                Build.PRODUCT.contains("sdk", true)
            val hint = "如果在模拟器中运行，可在电脑执行 adb reverse tcp:$port tcp:$port，然后访问 http://127.0.0.1:$port"
            _pcUploadInfo.value = PcUploadInfo(urls, if (emulator || urls.isEmpty()) hint else null)
            _pcUploadStatus.value = "等待电脑上传站点源 v2 / v3 JSON…"
            true
        } catch (e: Exception) {
            server.stop()
            restoreUploadProcessNetwork()
            showToast("无法启动上传服务：${e.message ?: ""}")
            false
        }
    }

    private fun connectivityManager(): ConnectivityManager? =
        getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private fun bindUploadProcessToLan() {
        val cm = connectivityManager() ?: return
        val networks = cm.allNetworks.filter { n ->
            val caps = cm.getNetworkCapabilities(n) ?: return@filter false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.sortedByDescending { n ->
            cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        if (networks.isEmpty()) return
        val previous = runCatching { cm.boundNetworkForProcess }.getOrNull()
        for (network in networks) {
            if (runCatching { cm.bindProcessToNetwork(network) }.getOrDefault(false)) {
                uploadPreviousBoundNetwork = previous
                uploadProcessBound = true
                return
            }
        }
        Log.w("RuleUploadServer", "bindProcessToNetwork failed")
    }

    private fun restoreUploadProcessNetwork() {
        if (!uploadProcessBound) return
        uploadProcessBound = false
        val previous = uploadPreviousBoundNetwork
        uploadPreviousBoundNetwork = null
        runCatching { connectivityManager()?.bindProcessToNetwork(previous) }
    }

    private fun handlePcUpload(fileName: String, text: String): RuleUploadServer.UploadOutcome {
        return runCatching { SiteSourceBundle.parseImportJson(text) }.fold(
            onSuccess = { list ->
                _pcUploadedSources.value = list
                _pcUploadStatus.value = "已收到「${fileName.ifBlank { "站点源文件" }}」，共 ${list.size} 个站点源"
                RuleUploadServer.UploadOutcome(true, "已收到 ${list.size} 个站点源。")
            },
            onFailure = { err ->
                val reason = err.message ?: "无法解析"
                _pcUploadStatus.value = "上传失败：$reason"
                RuleUploadServer.UploadOutcome(false, reason)
            },
        )
    }

    fun applyPcUploadedSources(imported: List<SiteSource>, replace: Boolean = true) {
        val next = if (replace) imported else {
            val map = linkedMapOf<String, SiteSource>()
            _sources.value.forEach { map[it.id] = it }
            imported.forEach { map[it.id] = it }
            map.values.toList()
        }
        applySourcesList(next, persist = true)
        ensureValidHomeSource(next)
        _pcUploadedSources.value = null
        showToast("已导入 ${imported.size} 个站点源")
        loadHome(page = 1, append = false)
    }

    fun consumePcUploadedSources() {
        _pcUploadedSources.value = null
    }

    private fun stopPcUploadServerOnly() {
        uploadServer?.stop()
        uploadServer = null
        restoreUploadProcessNetwork()
    }

    fun stopPcUpload() {
        stopPcUploadServerOnly()
        _pcUploadInfo.value = null
        _pcUploadedSources.value = null
    }

    // ==================== Endpoint Debugger (RuleTestScreen) ====================

    fun openRuleTest(sourceId: String = "") {
        val source = _sources.value.firstOrNull { it.id == sourceId } ?: _sources.value.firstOrNull()
        val firstEp = source?.endpoints?.keys?.firstOrNull() ?: SiteEndpointType.HOME
        _ruleTestState.value = RuleTestUiState(
            sourceId = source?.id.orEmpty(),
            endpointType = firstEp,
            keyword = "",
            page = "1",
            customUrl = "",
            isRunning = false,
            result = null,
        )
    }

    fun updateRuleTestState(transform: (RuleTestUiState) -> RuleTestUiState) {
        _ruleTestState.update(transform)
    }

    fun runRuleTest() {
        val state = _ruleTestState.value
        val source = _sources.value.firstOrNull { it.id == state.sourceId } ?: return
        val page = state.page.trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
        viewModelScope.launch {
            _ruleTestState.update { it.copy(isRunning = true, result = null) }
            val result = SiteExecutor.testEndpoint(
                source = source,
                endpointType = state.endpointType,
                keyword = state.keyword,
                page = page,
                customUrl = state.customUrl,
                userAgent = _settings.value.customUserAgent,
            )
            _ruleTestState.update { it.copy(isRunning = false, result = result) }
        }
    }

    // ==================== Settings & Backgrounds ====================

    fun updatePlaceholderImageMode(mode: PlaceholderImageMode) {
        val updated = _settings.value.copy(placeholderImageMode = mode)
        _settings.value = updated
        repo.saveSettings(updated)
    }

    fun updateThemeMode(mode: AppThemeMode) {
        val updated = _settings.value.copy(themeMode = mode)
        _settings.value = updated
        repo.saveSettings(updated)
    }

    fun updatePlayerSettings(
        preferredMode: PreferredPlayerMode = _settings.value.preferredPlayerMode,
        defaultSpeed: Float = _settings.value.defaultPlaybackSpeed,
        autoResume: Boolean = _settings.value.autoResumeProgress,
        customUa: String = _settings.value.customUserAgent,
    ) {
        val updated = _settings.value.copy(
            preferredPlayerMode = preferredMode,
            defaultPlaybackSpeed = defaultSpeed,
            autoResumeProgress = autoResume,
            customUserAgent = customUa.ifBlank { AppSettings.DEFAULT_UA },
        )
        _settings.value = updated
        repo.saveSettings(updated)
        showToast("设置已保存")
    }

    fun updateGlobalBackground(config: PageBackgroundConfig) {
        val previous = _settings.value.globalBackground.imagePath
        val updated = _settings.value.copy(globalBackground = config.copy(followGlobal = false))
        _settings.value = updated
        repo.saveSettings(updated)
        if (previous.isNotBlank() && previous != config.imagePath) {
            repo.deleteBackgroundImageIfUnused(previous, updated)
        }
    }

    fun updatePageBackground(page: BackgroundPage, config: PageBackgroundConfig) {
        val previous = _settings.value.pageBackgrounds[page.key]?.imagePath.orEmpty()
        val pages = _settings.value.pageBackgrounds.toMutableMap()
        pages[page.key] = config
        val updated = _settings.value.copy(pageBackgrounds = pages)
        _settings.value = updated
        repo.saveSettings(updated)
        if (previous.isNotBlank() && previous != config.imagePath) {
            repo.deleteBackgroundImageIfUnused(previous, updated)
        }
    }

    fun importBackgroundImage(uri: Uri, onDone: (String?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val path = repo.importBackgroundImage(uri)
            withContext(Dispatchers.Main) {
                if (path == null) showToast("背景图片保存失败")
                onDone(path)
            }
        }
    }

    fun resetBackground(page: BackgroundPage?) {
        if (page == null) updateGlobalBackground(PageBackgroundConfig(followGlobal = false))
        else updatePageBackground(page, PageBackgroundConfig(followGlobal = true))
        showToast("已恢复默认背景")
    }

    @OptIn(ExperimentalCoilApi::class)
    fun storageContext(): Context = getApplication()

    fun backgroundFiles(): List<File> = repo.backgroundFiles()

    fun usedBackgroundPaths(settings: AppSettings): Set<String> = repo.usedBackgroundPaths(settings)

    fun deleteUnusedBackgroundFiles(): Long = repo.deleteUnusedBackgroundFiles(_settings.value)

    override fun onCleared() {
        detailJob?.cancel()
        detailHistoryJob?.cancel()
        stopAndClosePlayer()
        stopPcUploadServerOnly()
        super.onCleared()
    }

    companion object {
        private val PAGE_PLACEHOLDER = Regex("""[$]?[{](page|pg)[}]""")
        /** 搜索页分类列表里选择首页分类的筛选键，不作为请求参数 */
        const val HOME_CATEGORY_KEY = "__category"
        const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
        const val LOCAL_NETWORK_DENIED_STATUS =
            "上传失败：CAVideo 没有「本地网络」权限，电脑无法访问手机上的上传页。请点「去设置」允许「本地网络」，返回后会自动重试"
    }
}
