package com.account.cavideo.ui.viewmodel

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.annotation.ExperimentalCoilApi
import com.account.cavideo.data.repository.AppRepository
import com.account.cavideo.data.engine.HomeApiParser
import com.account.cavideo.data.engine.HomeConversionModel
import com.account.cavideo.data.engine.HomeModelConverter
import com.account.cavideo.data.engine.HomeSourceModel
import com.account.cavideo.data.engine.RuleImportMerger
import com.account.cavideo.data.engine.RuleMapper
import com.account.cavideo.ui.player.logic.PlayerPlaybackLogic
import com.account.cavideo.data.engine.RuleUploadServer
import com.account.cavideo.data.engine.VideoHomeParser
import com.account.cavideo.data.engine.SearchRuleCapabilities
import com.account.cavideo.data.engine.WebParserEngine
import com.account.cavideo.data.engine.JsHtmlRenderer
import com.account.cavideo.data.engine.WebParserHttpClient
import com.account.cavideo.data.model.ActorItem
import com.account.cavideo.data.model.RuleRole
import com.account.cavideo.data.model.AppSettings
import com.account.cavideo.data.model.HomeDataSourceConfig
import com.account.cavideo.data.model.HomeDataSourceMode
import com.account.cavideo.data.model.BackgroundPage
import com.account.cavideo.data.model.PageBackgroundConfig
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.AppThemeMode
import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.FavoriteItem
import com.account.cavideo.data.model.PlaceholderImageMode
import com.account.cavideo.data.model.PreferredPlayerMode
import com.account.cavideo.data.model.SavedWebParserRule
import com.account.cavideo.data.model.SiteRuleGroup
import com.account.cavideo.data.model.VideoDetail
import com.account.cavideo.data.model.VideoHomeCategoryState
import com.account.cavideo.data.model.VideoHomeData
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.data.model.WatchHistoryItem
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import com.shuyu.gsyvideoplayer.GSYVideoManager
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.account.cavideo.util.debugPrint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import okhttp3.Request
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = AppRepository(application)

    private val _rules = MutableStateFlow<List<SavedWebParserRule>>(emptyList())
    val rules: StateFlow<List<SavedWebParserRule>> = _rules.asStateFlow()

    private val _siteGroups = MutableStateFlow<List<SiteRuleGroup>>(emptyList())
    val siteGroups: StateFlow<List<SiteRuleGroup>> = _siteGroups.asStateFlow()

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _detailState = MutableStateFlow(DetailUiState())
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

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
    private var activeExoUrl: String = ""
    private var activeExoUserAgent: String = ""

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        JsHtmlRenderer.appContext = getApplication()
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch(Dispatchers.IO) {
            val loadedRules = repo.loadRules()
            val loadedFavs = repo.loadFavorites()
            val loadedHist = repo.loadHistory()
            val loadedSearchHist = repo.loadSearchHistory()
            val loadedSettings = repo.loadSettings()

            _settings.value = loadedSettings
            _favorites.value = loadedFavs
            _watchHistory.value = loadedHist
            _searchHistory.value = loadedSearchHist
            applyRulesList(loadedRules, persist = false)
            syncRuleMode(homeRuleMode())

            loadHomeFromConfig(page = 1, append = false)
        }
    }

    /** 首页数据源对应的类型：规则数据源按该规则的站点前缀，接口或未配置时为视频类型 */
    private fun homeRuleMode(): AppRuleMode {
        val source = _settings.value.homeDataSource
        if (source.mode != HomeDataSourceMode.RULE) return AppRuleMode.VIDEO
        return _rules.value.firstOrNull { it.id == source.ruleId }?.ruleMode ?: AppRuleMode.VIDEO
    }

    private fun syncRuleMode(mode: AppRuleMode) {
        if (_settings.value.ruleMode == mode) return
        val updated = _settings.value.copy(ruleMode = mode)
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
    }

    private fun applyRulesList(list: List<SavedWebParserRule>, persist: Boolean = true) {
        val previousNames = _rules.value.associate { it.id to it.name }
        _rules.value = list
        _siteGroups.value = RuleMapper.groupRules(list)
        if (list.associate { it.id to it.name } != previousNames) syncRuleMode(homeRuleMode())
        if (persist) {
            viewModelScope.launch(Dispatchers.IO) { repo.saveRules(list) }
        }
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    // ==================== Home ====================

    /** columns 为 null 表示跟随默认 */
    fun setHomeRuleColumns(ruleId: String, columns: Int?) {
        if (ruleId.isBlank()) return
        val map = _settings.value.homeRuleColumns.toMutableMap()
        if (columns == null) map.remove(ruleId) else map[ruleId] = columns.coerceIn(1, 3)
        val updated = _settings.value.copy(homeRuleColumns = map)
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
    }

    /** columns 为 null 表示跟随默认（2 列） */
    fun setHomeApiColumns(columns: Int?) {
        val updated = _settings.value.copy(homeApiColumns = columns?.coerceIn(1, 3) ?: 0)
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
    }

    private fun savedRuleConversion(ruleId: String): HomeConversionModel? {
        val raw = _settings.value.homeRuleConversions[ruleId] ?: return null
        return runCatching { HomeConversionModel.parse(raw) }.getOrNull()
    }

    private fun savedApiConversion(): HomeConversionModel? {
        val raw = _settings.value.homeApiConversion
        if (raw.isBlank()) return null
        return runCatching { HomeConversionModel.parse(raw) }.getOrNull()
    }

    fun homeRuleModel(rule: SavedWebParserRule): HomeSourceModel = HomeModelConverter.detectRuleModel(rule)

    fun homeRuleFieldKeys(rule: SavedWebParserRule): Set<String> = HomeModelConverter.fieldKeys(rule.tree)

    fun saveHomeRuleConversion(ruleId: String, raw: String): Result<Unit> = runCatching {
        require(ruleId.isNotBlank()) { "请先选择规则" }
        val model = HomeConversionModel.parse(raw)
        val map = _settings.value.homeRuleConversions.toMutableMap()
        map[ruleId] = model.toJson().toString()
        val updated = _settings.value.copy(homeRuleConversions = map)
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
        reloadHomeIfRuleSourceChanged()
        showToast("转换模型已保存")
    }.onFailure { showToast("转换模型无效：" + (it.message ?: "格式错误")) }

    fun clearHomeRuleConversion(ruleId: String) {
        val map = _settings.value.homeRuleConversions.toMutableMap()
        map.remove(ruleId)
        val updated = _settings.value.copy(homeRuleConversions = map)
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
        reloadHomeIfRuleSourceChanged()
        showToast("已清除该规则的转换模型")
    }

    fun saveHomeApiConversion(raw: String): Result<Unit> = runCatching {
        val model = HomeConversionModel.parse(raw)
        val updated = _settings.value.copy(homeApiConversion = model.toJson().toString())
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
        if (_settings.value.homeDataSource.mode == HomeDataSourceMode.API) loadHomeFromConfig(page = 1, append = false)
        showToast("转换模型已保存")
    }.onFailure { showToast("转换模型无效：" + (it.message ?: "格式错误")) }

    fun clearHomeApiConversion() {
        val updated = _settings.value.copy(homeApiConversion = "")
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
        if (_settings.value.homeDataSource.mode == HomeDataSourceMode.API) loadHomeFromConfig(page = 1, append = false)
        showToast("已清除接口的转换模型")
    }

    /** 拉取接口原始记录的字段 key，用于「自动匹配」建议 */
    suspend fun previewApiFieldKeys(config: HomeDataSourceConfig): Result<Set<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val (_, _, records) = requestHomeApiRaw(config)
            records.flatMap { it.keys }.toCollection(linkedSetOf())
        }
    }

    private val categoryJobs = mutableMapOf<String, kotlinx.coroutines.Job>()

    private fun cancelCategoryJobs() {
        categoryJobs.values.forEach { it.cancel() }
        categoryJobs.clear()
    }

    fun saveHomeDataSource(config: HomeDataSourceConfig) {
        val selectedRule = if (config.mode == HomeDataSourceMode.RULE) {
            _rules.value.firstOrNull { it.id == config.ruleId }
        } else {
            null
        }
        if (config.mode == HomeDataSourceMode.RULE && (selectedRule == null || !selectedRule.isHomeRule)) {
            showToast("首页数据源只支持后缀为 home 的规则")
            return
        }
        cancelCategoryJobs()
        val ruleMode = selectedRule?.ruleMode ?: AppRuleMode.VIDEO
        val updated = _settings.value.copy(homeDataSource = config, ruleMode = ruleMode)
        _settings.value = updated
        viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
        _homeState.update {
            it.copy(items = emptyList(), videoHome = null, categoryStates = emptyMap(), currentPage = 1, error = null)
        }
        loadHomeFromConfig(page = 1, append = false)
        showToast("首页数据源已保存")
    }

    private fun reloadHomeIfRuleSourceChanged() {
        if (_settings.value.homeDataSource.mode == HomeDataSourceMode.RULE) {
            loadHomeFromConfig(page = 1, append = false)
        }
    }

    fun refreshHome() {
        println("11111")
        cancelCategoryJobs()
        loadHomeFromConfig(page = 1, append = false)
    }

    fun loadNextHomePage() {
        val state = _homeState.value
        if (state.isLoading || state.isLoadingMore || !state.canLoadMore) return
        if (!_settings.value.homeDataSource.isConfigured) return
        loadHomeFromConfig(page = state.currentPage + 1, append = true)
    }

    private fun loadHomeFromConfig(page: Int, append: Boolean) {
        val config = _settings.value.homeDataSource
        when (config.mode) {
            HomeDataSourceMode.NONE -> {
                _homeState.update {
                    it.copy(items = emptyList(), videoHome = null, categoryStates = emptyMap(), isLoading = false, isLoadingMore = false, error = null, currentPage = 1, needsConversion = false)
                }
            }
            HomeDataSourceMode.RULE -> {
                val rule = _rules.value.firstOrNull { it.id == config.ruleId && it.enabled }
                if (rule == null) {
                    _homeState.update {
                        it.copy(
                            items = emptyList(),
                            isLoading = false,
                            isLoadingMore = false,
                            error = "首页指定的规则不存在或已停用，请重新配置首页数据源",
                            needsConversion = false,
                        )
                    }
                } else if (HomeModelConverter.ruleNeedsConversion(rule) && savedRuleConversion(rule.id) == null) {
                    _homeState.update {
                        it.copy(
                            items = emptyList(),
                            isLoading = false,
                            isLoadingMore = false,
                            error = null,
                            needsConversion = true,
                            selectedRuleId = rule.id,
                        )
                    }
                } else {
                    _homeState.update { it.copy(selectedRuleId = rule.id, selectedGroupLabel = rule.groupLabel, needsConversion = false) }
                    fetchHomeRule(rule, page, append)
                }
            }
            HomeDataSourceMode.API -> {
                if (savedApiConversion() == null) {
                    _homeState.update {
                        it.copy(items = emptyList(), isLoading = false, isLoadingMore = false, error = null, needsConversion = true)
                    }
                } else {
                    _homeState.update { it.copy(needsConversion = false) }
                    fetchHomeApi(config, page, append)
                }
            }
        }
    }

    private fun fetchHomeRule(rule: SavedWebParserRule, page: Int, append: Boolean) {
        viewModelScope.launch {
            _homeState.update {
                if (append) it.copy(isLoadingMore = true, error = null)
                else it.copy(isLoading = true, error = null)
            }
            val (reqUrl, reqParams) = RuleMapper.buildPagedRequest(rule, page)
            val result = WebParserHttpClient.runRule(
                rule = rule,
                overrideUrl = reqUrl,
                overrideParams = reqParams,
                userAgent = _settings.value.customUserAgent,
            )
            if (result.error != null) {
                _homeState.update {
                    it.copy(isLoading = false, isLoadingMore = false, error = result.error)
                }
                return@launch
            }
            if (!append) {
                val videoHome = VideoHomeParser.parseFromRecords(result.records, result.finalUrl, rule, _rules.value)
                if (videoHome != null) {
                    applyVideoHome(videoHome, result.elapsedMs)
                    return@launch
                }
            }
            // 转换由外部（首页数据源配置）传入：有保存的转换模型就按它转换，否则按原生视频信息读取
            val conversion = savedRuleConversion(rule.id)
            val mapped = HomeModelConverter.convert(
                result.records, conversion, result.finalUrl, rule.id, rule.name, rule.groupLabel,
            )
            applyHomeItems(mapped, page, append, result.elapsedMs, "未解析到内容（HTTP " + result.statusCode + "），可在规则测试中查看解析日志")
        }
    }

    private fun fetchHomeApi(config: HomeDataSourceConfig, page: Int, append: Boolean) {
        viewModelScope.launch {
            _homeState.update {
                if (append) it.copy(isLoadingMore = true, error = null)
                else it.copy(isLoading = true, error = null)
            }
            val result = runCatching {
                val start = System.currentTimeMillis()
                val (body, url) = withContext(Dispatchers.IO) { fetchHomeApiBody(config, page) }
                val videoHome = if (!append) VideoHomeParser.parseFromJson(body, url, null, _rules.value) else null
                if (videoHome != null) {
                    Triple(videoHome, emptyList<VideoItem>(), System.currentTimeMillis() - start)
                } else {
                    val records = HomeApiParser.parseRawRecords(body, config.listPath)
                    val items = HomeModelConverter.convert(records, savedApiConversion(), url, "", "自定义接口")
                    if (items.isEmpty()) throw IllegalStateException("接口请求成功，但转换后没有得到视频信息")
                    Triple(null, items, System.currentTimeMillis() - start)
                }
            }
            result.onSuccess { (videoHome, items, elapsed) ->
                if (videoHome != null) {
                    applyVideoHome(videoHome, elapsed)
                } else {
                    applyHomeItems(items, page, append, elapsed, "接口请求成功，但没有解析到视频条目")
                }
            }.onFailure { err ->
                _homeState.update {
                    it.copy(isLoading = false, isLoadingMore = false, error = err.message ?: "接口请求失败")
                }
            }
        }
    }

    private fun applyVideoHome(videoHome: VideoHomeData, elapsed: Long) {
        _homeState.update { state ->
            state.copy(
                items = emptyList(),
                videoHome = videoHome,
                categoryStates = emptyMap(),
                currentPage = 1,
                isLoading = false,
                isLoadingMore = false,
                lastElapsedMs = elapsed,
                error = null,
            )
        }
    }

    /** 加载分类第 1 页：首次进入、切换筛选或下拉刷新 */
    fun loadVideoHomeCategory(categoryName: String, force: Boolean = false, isRefresh: Boolean = false) {
        val videoHome = _homeState.value.videoHome ?: return
        val category = videoHome.categories.firstOrNull { it.name == categoryName } ?: return
        val filterConfig = videoHome.filterFor(category.name)
        val existing = _homeState.value.categoryStates[category.name]
        val selectedFilters = existing?.selectedFilters.orEmpty()
        val targetUrl = VideoHomeParser.buildFilterUrl(videoHome.baseUrl, category, filterConfig, selectedFilters)
        if (!force && existing != null && existing.hasLoaded && existing.activeUrl == targetUrl && existing.error == null) {
            return
        }
        if (targetUrl.isBlank()) {
            updateCategoryState(category.name) {
                it.copy(
                    items = category.works, activeUrl = "", isLoading = false, isRefreshing = false,
                    isLoadingMore = false, hasLoaded = true, error = null, currentPage = 1, canLoadMore = false,
                )
            }
            return
        }
        val homeRule = _rules.value.firstOrNull { it.id == _settings.value.homeDataSource.ruleId }
        val targetRule = VideoHomeParser.resolveCategoryRule(category, homeRule, _rules.value)
        if (targetRule == null) {
            updateCategoryState(category.name) {
                it.copy(isLoading = false, isRefreshing = false, hasLoaded = true, error = "未找到可用的解析规则")
            }
            return
        }
        categoryJobs[category.name]?.cancel()
        val ua = _settings.value.customUserAgent
        categoryJobs[category.name] = viewModelScope.launch {
            updateCategoryState(category.name) { prev ->
                prev.copy(
                    items = if (prev.hasLoaded) prev.items else category.works,
                    activeUrl = targetUrl,
                    isLoading = !isRefresh,
                    isRefreshing = isRefresh,
                    isLoadingMore = false,
                    error = null,
                )
            }
            val result = WebParserHttpClient.runRule(
                rule = targetRule,
                overrideUrl = targetUrl,
                overrideParams = emptyList(),
                userAgent = ua,
            )
            if (result.error != null) {
                updateCategoryState(category.name) {
                    it.copy(isLoading = false, isRefreshing = false, hasLoaded = true, error = result.error)
                }
                return@launch
            }
            val mapped = mapCategoryRecords(result.records, targetRule, result.finalUrl)
            updateCategoryState(category.name) {
                it.copy(
                    items = mapped,
                    activeUrl = targetUrl,
                    isLoading = false,
                    isRefreshing = false,
                    hasLoaded = true,
                    currentPage = 1,
                    canLoadMore = mapped.isNotEmpty(),
                    error = if (mapped.isEmpty()) "当前分类暂无内容" else null,
                )
            }
        }
    }

    /** 上拉加载分类下一页，直到返回为空或没有新增 */
    fun loadNextVideoHomeCategoryPage(categoryName: String) {
        val videoHome = _homeState.value.videoHome ?: return
        val category = videoHome.categories.firstOrNull { it.name == categoryName } ?: return
        val state = _homeState.value.categoryStates[category.name] ?: return
        if (!state.canLoadMore || state.isLoading || state.isRefreshing || state.isLoadingMore) return
        val nextPage = state.currentPage + 1
        val targetUrl = VideoHomeParser.buildFilterUrl(
            videoHome.baseUrl, category, videoHome.filterFor(category.name), state.selectedFilters, nextPage,
        )
        val homeRule = _rules.value.firstOrNull { it.id == _settings.value.homeDataSource.ruleId }
        val targetRule = VideoHomeParser.resolveCategoryRule(category, homeRule, _rules.value) ?: return
        if (targetUrl.isBlank()) return
        val ua = _settings.value.customUserAgent
        categoryJobs[category.name]?.cancel()
        categoryJobs[category.name] = viewModelScope.launch {
            updateCategoryState(category.name) { it.copy(isLoadingMore = true) }
            val result = WebParserHttpClient.runRule(
                rule = targetRule,
                overrideUrl = targetUrl,
                overrideParams = emptyList(),
                userAgent = ua,
            )
            if (result.error != null) {
                // 加载更多失败：保留已有列表
                updateCategoryState(category.name) { it.copy(isLoadingMore = false) }
                return@launch
            }
            val mapped = mapCategoryRecords(result.records, targetRule, result.finalUrl)
            updateCategoryState(category.name) { prev ->
                val seen = prev.items.mapTo(HashSet()) { it.url.ifBlank { it.id } }
                val added = mapped.filter { seen.add(it.url.ifBlank { it.id }) }
                prev.copy(
                    items = prev.items + added,
                    currentPage = nextPage,
                    isLoadingMore = false,
                    canLoadMore = mapped.isNotEmpty() && added.isNotEmpty(),
                )
            }
        }
    }

    private fun mapCategoryRecords(
        records: List<Map<String, Any?>>,
        rule: SavedWebParserRule,
        finalUrl: String,
    ): List<VideoItem> {
        val mapped = records.mapNotNull { RuleMapper.mapRecordToVideoItem(it, rule, finalUrl) }
        if (mapped.isNotEmpty()) return mapped
        val nested = VideoHomeParser.parseFromRecords(records, finalUrl, rule, _rules.value) ?: return mapped
        return (nested.hot + nested.categories.flatMap { it.works }).distinctBy { it.id }
    }

    fun selectVideoHomeFilter(categoryName: String, paramKey: String, optionId: String) {
        updateCategoryState(categoryName) { prev ->
            val next = prev.selectedFilters.toMutableMap()
            val trimmed = optionId.trim()
            if (trimmed.isEmpty() || next[paramKey] == trimmed) {
                next.remove(paramKey)
            } else {
                next[paramKey] = trimmed
            }
            prev.copy(selectedFilters = next)
        }
        loadVideoHomeCategory(categoryName, force = true)
    }

    private fun updateCategoryState(categoryName: String, transform: (VideoHomeCategoryState) -> VideoHomeCategoryState) {
        _homeState.update { state ->
            val current = state.categoryStates[categoryName] ?: VideoHomeCategoryState()
            state.copy(categoryStates = state.categoryStates + (categoryName to transform(current)))
        }
    }

    private fun applyHomeItems(mapped: List<VideoItem>, page: Int, append: Boolean, elapsed: Long, emptyMessage: String) {
        _homeState.update { state ->
            val merged = if (append) (state.items + mapped).distinctBy { it.id } else mapped
            val added = merged.size - state.items.size
            state.copy(
                items = merged,
                canLoadMore = if (append) mapped.isNotEmpty() && added > 0 else merged.isNotEmpty(),
                videoHome = if (append) state.videoHome else null,
                categoryStates = if (append) state.categoryStates else emptyMap(),
                currentPage = if (mapped.isNotEmpty()) page else state.currentPage,
                isLoading = false,
                isLoadingMore = false,
                lastElapsedMs = elapsed,
                error = if (merged.isEmpty()) emptyMessage else null,
            )
        }
    }

    suspend fun testHomeDataSource(config: HomeDataSourceConfig): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            when (config.mode) {
                HomeDataSourceMode.NONE -> throw IllegalArgumentException("请先选择数据源类型")
                HomeDataSourceMode.RULE -> {
                    val rule = _rules.value.firstOrNull { it.id == config.ruleId }
                        ?: throw IllegalArgumentException("请选择一条规则")
                    require(rule.isHomeRule) { "首页数据源只支持后缀为 home 的规则" }
                    val (reqUrl, reqParams) = RuleMapper.buildPagedRequest(rule, 1)
                    val result = WebParserHttpClient.runRule(rule, reqUrl, reqParams, _settings.value.customUserAgent)
                    if (result.error != null) throw IllegalStateException(result.error)
                    val videoHome = VideoHomeParser.parseFromRecords(result.records, result.finalUrl, rule, _rules.value)
                    if (videoHome != null) {
                        val count = videoHome.hot.size + videoHome.categories.sumOf { it.works.size }
                        if (count > 0) count else videoHome.categories.size
                    } else {
                        val mapped = result.records.mapNotNull { RuleMapper.mapRecordToVideoItem(it, rule, result.finalUrl) }
                        if (mapped.isEmpty()) throw IllegalStateException("规则请求成功，但没有解析到视频条目")
                        mapped.size
                    }
                }
                HomeDataSourceMode.API -> {
                    require(config.apiUrl.isNotBlank()) { "请填写接口地址" }
                    val conversion = savedApiConversion()
                    if (conversion == null) {
                        val count = requestHomeApiRaw(config).third.size
                        if (count == 0) throw IllegalStateException("接口请求成功，但没有解析到列表")
                        count
                    } else {
                        requestHomeApi(config, 1, conversion).first.size
                    }
                }
            }
        }
    }

    private suspend fun requestHomeApiRaw(config: HomeDataSourceConfig): Triple<String, String, List<Map<String, Any?>>> {
        val (body, url) = fetchHomeApiBody(config, 1)
        return Triple(url, body, HomeApiParser.parseRawRecords(body, config.listPath))
    }

    private fun fetchHomeApiBody(config: HomeDataSourceConfig, page: Int): Pair<String, String> {
        val url = config.apiUrl.trim().replace("{page}", page.toString())
        require(url.startsWith("http://") || url.startsWith("https://")) { "接口地址需要以 http:// 或 https:// 开头" }
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", _settings.value.customUserAgent.ifBlank { AppSettings.DEFAULT_UA })
            .header("Accept", "application/json,text/plain,*/*")
        config.apiHeaders.lines().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim()
                val value = line.substring(idx + 1).trim()
                if (key.isNotEmpty()) builder.header(key, value)
            }
        }
        val method = config.apiMethod.uppercase().ifBlank { "GET" }
        if (method == "POST") {
            val bodyText = config.apiBody.replace("{page}", page.toString())
            val trimmed = bodyText.trim()
            val media = if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                "application/json; charset=utf-8"
            } else {
                "application/x-www-form-urlencoded"
            }
            builder.post(bodyText.toRequestBody(media.toMediaTypeOrNull()))
        } else {
            builder.get()
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
        val body = client.newCall(builder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP " + resp.code)
            text
        }
        return body to url
    }

    private suspend fun requestHomeApi(config: HomeDataSourceConfig, page: Int, conversion: HomeConversionModel?): Pair<List<VideoItem>, Long> {
        val start = System.currentTimeMillis()
        val (body, url) = fetchHomeApiBody(config, page)
        val records = HomeApiParser.parseRawRecords(body, config.listPath)
        val items = HomeModelConverter.convert(records, conversion, url, "", "自定义接口")
        if (items.isEmpty()) throw IllegalStateException("接口请求成功，但转换后没有得到视频信息")
        return items to (System.currentTimeMillis() - start)
    }

    // ==================== Search ====================

    fun updateSearchQuery(query: String) {
        _searchState.update { it.copy(query = query) }
    }

    private var searchJob: kotlinx.coroutines.Job? = null
    private var searchSerial = 0

    /** 当前搜索范围对应的规则。选中单条规则时就是它；分组或全部时取各组的搜索规则（排除首页 home 规则）。 */
    fun searchScopeRules(scope: SearchUiState = _searchState.value): List<SavedWebParserRule> {
        val enabled = _rules.value.filter { it.enabled && !it.isHomeRule }
        val allGroups = _siteGroups.value
        return when {
            scope.searchRuleId.isNotBlank() -> enabled.filter { it.id == scope.searchRuleId }
            scope.searchGroupLabel.isNotBlank() -> {
                val group = allGroups.firstOrNull { it.label == scope.searchGroupLabel }
                listOfNotNull(
                    group?.searchRule?.takeIf { !it.isHomeRule }
                        ?: group?.rules?.firstOrNull { it.enabled && !it.isHomeRule && it.isListCapable },
                )
            }
            else -> allGroups.mapNotNull { it.searchRule?.takeIf { r -> !r.isHomeRule } }
                .ifEmpty { enabled.filter { it.isListCapable } }
        }
    }

    fun selectSearchScope(all: Boolean, ruleId: String = "", groupLabel: String = "") {
        val current = _searchState.value
        if (current.searchAllSources == all && current.searchRuleId == ruleId && current.searchGroupLabel == groupLabel) return
        searchJob?.cancel()
        searchSerial++
        val single = ruleId.isNotBlank()
        val rule = if (single) _rules.value.firstOrNull { it.id == ruleId && !it.isHomeRule } else null
        if (single && rule == null) return
        val keepKeyword = rule == null || SearchRuleCapabilities.hasSearchField(rule)
        _searchState.value = current.copy(
            searchAllSources = all,
            searchRuleId = ruleId,
            searchGroupLabel = groupLabel,
            query = if (keepKeyword) current.query else "",
            isSearching = false,
            isLoadingMore = false,
            results = emptyList(),
            error = null,
            currentPage = 1,
            canLoadMore = false,
            hasLoaded = false,
        )
        syncRuleMode(
            when {
                rule != null -> rule.ruleMode
                groupLabel.isNotBlank() -> AppRuleMode.fromPrefix(groupLabel)
                else -> AppRuleMode.VIDEO
            },
        )
        if (rule != null && !SearchRuleCapabilities.hasSearchField(rule)) {
            loadSearchPage(page = 1, append = false)
        } else if (keepKeyword && current.query.isNotBlank() && rule != null) {
            loadSearchPage(page = 1, append = false)
        }
    }

    fun executeSearch(keywordOverride: String? = null) {
        val kw = (keywordOverride ?: _searchState.value.query).trim()
        val scope = _searchState.value
        val single = scope.searchRuleId.isNotBlank()
        val rule = if (single) _rules.value.firstOrNull { it.id == scope.searchRuleId } else null
        if (rule != null && !SearchRuleCapabilities.hasSearchField(rule)) {
            loadSearchPage(page = 1, append = false)
            return
        }
        if (kw.isEmpty()) return
        _searchState.update { it.copy(query = kw) }
        val updatedHistory = (listOf(kw) + _searchHistory.value.filter { it != kw }).take(20)
        _searchHistory.value = updatedHistory
        viewModelScope.launch(Dispatchers.IO) { repo.saveSearchHistory(updatedHistory) }
        loadSearchPage(page = 1, append = false)
    }

    fun loadNextSearchPage() {
        val state = _searchState.value
        if (state.isSearching || state.isLoadingMore || !state.canLoadMore) return
        loadSearchPage(page = state.currentPage + 1, append = true)
    }

    fun reloadSearch() {
        loadSearchPage(page = 1, append = false)
    }

    private fun loadSearchPage(page: Int, append: Boolean) {
        searchJob?.cancel()
        val serial = ++searchSerial
        searchJob = viewModelScope.launch {
            val scope = _searchState.value
            val targets = searchScopeRules(scope)
            if (targets.isEmpty()) {
                _searchState.update {
                    it.copy(isSearching = false, isLoadingMore = false, results = emptyList(), hasLoaded = true, error = "尚未导入可用的规则")
                }
                return@launch
            }
            val single = scope.searchRuleId.isNotBlank()
            val kw = scope.query.trim()
            _searchState.update {
                if (append) it.copy(isLoadingMore = true)
                else it.copy(isSearching = true, error = null, results = emptyList(), currentPage = 1, canLoadMore = false)
            }
            val ua = _settings.value.customUserAgent
            val outcomes = withContext(Dispatchers.IO) {
                targets.map { rule ->
                    async {
                        val keyword = if (SearchRuleCapabilities.hasSearchField(rule)) kw else ""
                        val (url, params) = SearchRuleCapabilities.buildRequest(rule, keyword, page)
                        val res = WebParserHttpClient.runRule(rule, url, params, ua)
                        Triple(rule, res.error, res.records.mapNotNull { rec ->
                            RuleMapper.mapRecordToVideoItem(rec, rule, res.finalUrl)
                        })
                    }
                }.awaitAll()
            }
            if (serial != searchSerial) return@launch
            val fetched = outcomes.flatMap { it.third }
            val errors = outcomes.mapNotNull { it.second }
            _searchState.update { state ->
                val merged = if (append) {
                    val seen = state.results.map { it.sourceRuleId + ":" + it.id }.toHashSet()
                    state.results + fetched.filter { (it.sourceRuleId + ":" + it.id) !in seen }
                } else fetched
                val added = if (append) merged.size - state.results.size else fetched.size
                val paged = single && SearchRuleCapabilities.supportsPaging(targets.first())
                val error = when {
                    merged.isNotEmpty() -> null
                    errors.isNotEmpty() -> "请求失败：" + errors.first()
                    kw.isNotBlank() && targets.any { SearchRuleCapabilities.hasSearchField(it) } -> "未搜索到与「" + kw + "」相关的结果"
                    else -> "没有解析到内容"
                }
                state.copy(
                    isSearching = false,
                    isLoadingMore = false,
                    results = merged,
                    currentPage = if (!append || added > 0) page else state.currentPage,
                    canLoadMore = paged && fetched.isNotEmpty() && added > 0,
                    hasLoaded = true,
                    error = if (append) null else error,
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

    // ==================== Detail ====================

    private val _userProfileState = MutableStateFlow(UserProfileUiState())
    val userProfileState: StateFlow<UserProfileUiState> = _userProfileState.asStateFlow()

    /** 详情页点击演员/用户：优先用同分组的用户详情规则打开用户页，否则用同分组搜索规则按名字查找 */
    fun openUserProfile(actor: ActorItem, groupLabel: String) {
        _userProfileState.value = UserProfileUiState(actor = actor, groupLabel = groupLabel, isLoading = true)
        loadUserProfile(actor, groupLabel)
    }

    fun reloadUserProfile() {
        val state = _userProfileState.value
        val actor = state.actor ?: return
        _userProfileState.value = state.copy(isLoading = true, error = null)
        loadUserProfile(actor, state.groupLabel)
    }

    private fun loadUserProfile(actor: ActorItem, groupLabel: String) {
        viewModelScope.launch {
            val enabled = _rules.value.filter { it.enabled }
            val group = _siteGroups.value.firstOrNull { it.label == groupLabel }
            val groupRules = group?.rules?.filter { it.enabled }.orEmpty()
            fun pick(role: RuleRole): SavedWebParserRule? =
                groupRules.firstOrNull { it.role == role } ?: enabled.firstOrNull { it.role == role }
            val userRule = if (actor.url.isNotBlank()) pick(RuleRole.USER_DETAIL) else null
            if (userRule != null) {
                val res = WebParserHttpClient.runRule(
                    rule = userRule,
                    overrideUrl = actor.url,
                    userAgent = _settings.value.customUserAgent,
                )
                val first = res.records.firstOrNull()
                if (res.error == null && first != null) {
                    fun str(key: String): String = (first[key] as? String)?.trim().orEmpty()
                    val info = actor.copy(
                        name = str("name").ifBlank { actor.name },
                        pic = WebParserEngine.resolveUrl(str("pic"), res.finalUrl).ifBlank { actor.pic },
                        alias = str("alias").ifBlank { actor.alias },
                        desc = str("desc").ifBlank { actor.desc },
                        age = str("age").ifBlank { actor.age },
                        height = str("height").ifBlank { actor.height },
                        measure = str("measure").ifBlank { actor.measure },
                        videos = str("videos").ifBlank { actor.videos },
                    )
                    val works = RuleMapper.mapRecordToVideoDetail(
                        VideoItem(id = actor.name, name = actor.name, groupLabel = groupLabel),
                        first,
                        userRule,
                        res.finalUrl,
                    ).relatedWorks
                    _userProfileState.update {
                        it.copy(
                            info = info,
                            works = works,
                            isLoading = false,
                            ruleName = userRule.name,
                            fromSearch = false,
                            error = if (works.isEmpty()) "用户详情规则「" + userRule.name + "」没有解析到作品" else null,
                        )
                    }
                    return@launch
                }
            }
            val searchRule = if (actor.name.isNotBlank()) pick(RuleRole.SEARCH) else null
            if (searchRule != null) {
                val (reqUrl, reqParams) = RuleMapper.buildSearchRequest(searchRule, actor.name)
                val res = WebParserHttpClient.runRule(
                    rule = searchRule,
                    overrideUrl = reqUrl,
                    overrideParams = reqParams,
                    userAgent = _settings.value.customUserAgent,
                )
                val works = if (res.error == null) {
                    res.records.mapNotNull { RuleMapper.mapRecordToVideoItem(it, searchRule, res.finalUrl) }
                        .map { it.copy(groupLabel = it.groupLabel.ifBlank { groupLabel }) }
                } else emptyList()
                _userProfileState.update {
                    it.copy(
                        works = works,
                        isLoading = false,
                        ruleName = searchRule.name,
                        fromSearch = true,
                        error = when {
                            res.error != null -> "搜索失败：" + res.error
                            works.isEmpty() -> "没有搜索到「" + actor.name + "」的相关作品"
                            else -> null
                        },
                    )
                }
                return@launch
            }
            _userProfileState.update {
                it.copy(
                    isLoading = false,
                    error = if (actor.url.isBlank()) "该用户没有链接，且没有可用的搜索规则" else "没有可用的用户详情规则或搜索规则",
                )
            }
        }
    }

    private var detailJob: Job? = null
    private var detailHistoryJob: Job? = null


    private fun absoluteRuleUrl(raw: String, fallbackBase: String): String {
        val value = raw.trim()
        if (value.isEmpty()) return value
        if (value.startsWith("http://", true) || value.startsWith("https://", true) || value.startsWith("magnet:", true)) {
            return value
        }
        return WebParserEngine.resolveUrl(value, fallbackBase)
    }

    private fun ruleRequestUa(rule: SavedWebParserRule): String =
        rule.userAgent.trim().ifBlank { _settings.value.customUserAgent }

    fun openVideoDetail(item: VideoItem, explicitDetailRuleId: String? = null) {
        detailJob?.cancel()
        detailHistoryJob?.cancel()
        syncRuleMode(AppRuleMode.fromPrefix(item.groupLabel))
        val group = _siteGroups.value.firstOrNull { it.label == item.groupLabel }
        val detailRule = explicitDetailRuleId?.let { id -> _rules.value.firstOrNull { it.id == id } }
            ?: group?.detailRule
            ?: _rules.value.firstOrNull { it.enabled && it.role.name.contains("DETAIL") }
        _detailState.value = DetailUiState(
            baseItem = item,
            detail = VideoDetail(item = item, playUrl = item.url),
            isLoading = detailRule != null && item.url.isNotBlank(),
            selectedDetailRuleId = detailRule?.id.orEmpty(),
        )

        // 延迟到页面滑入动画（260ms）结束后再写历史，避免首帧触发整页重组
        detailHistoryJob = viewModelScope.launch {
            delay(280L)
            recordHistoryEntry(item, playUrl = item.url)
        }

        if (detailRule != null && item.url.isNotBlank()) {
            fetchVideoDetail(item, detailRule)
        }
    }

    private fun fetchVideoDetail(item: VideoItem, detailRule: SavedWebParserRule) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            val detailUrl = absoluteRuleUrl(item.url, detailRule.url)
            val res = WebParserHttpClient.runRule(
                rule = detailRule,
                overrideUrl = detailUrl,
                userAgent = ruleRequestUa(detailRule),
            )
            if (res.error != null) {
                _detailState.update {
                    it.copy(
                        isLoading = false,
                        error = "详情解析失败：${res.error}",
                    )
                }
                return@launch
            }
            val first = res.records.firstOrNull()
            if (first == null) {
                _detailState.update {
                    it.copy(
                        isLoading = false,
                        error = "详情规则未提取到字段，可直接点击播放进入网页模式",
                    )
                }
                return@launch
            }
            val mapped = withContext(Dispatchers.Default) {
                RuleMapper.mapRecordToVideoDetail(item, first, detailRule, res.finalUrl)
            }
            _detailState.update {
                it.copy(
                    detail = mapped,
                    isLoading = false,
                    error = null,
                )
            }
        }
    }

    // ==================== Player ====================

    private var playerPageJob: Job? = null

    /**
     * 用播放页规则请求 [pageUrl] 并解析。成功则用 src 播放、用 episode 更新当前集标题、
     * 保存 nextSrc / nextUrl / preUrl 与 source；没有规则、请求或解析失败、或没有解析出可用内容时，
     * 保持当前（原有流程的）播放内容不变。
     */
    private fun resolvePlayerPage(pageUrl: String, rule: SavedWebParserRule, episodeNameHint: String = "") {
        playerPageJob?.cancel()
        _playerRequest.update { it?.copy(isResolvingPlayerPage = true, pageUrl = pageUrl, playerPageRuleId = rule.id, webUserAgent = ruleRequestUa(rule)) }
        playerPageJob = viewModelScope.launch {
            val res = runCatching {
                WebParserHttpClient.runRule(
                    rule = rule,
                    overrideUrl = absoluteRuleUrl(pageUrl, rule.url),
                    userAgent = ruleRequestUa(rule),
                )
            }.getOrNull()
            val record = if (res == null || res.error != null) null else res.records.firstOrNull()
            val info = record?.let { RuleMapper.mapRecordToPlayerPage(it, res?.finalUrl?.ifBlank { pageUrl } ?: pageUrl) }
            _playerRequest.update { cur ->
                if (cur == null || cur.pageUrl != pageUrl) return@update cur
                if (info == null || !info.hasPlaybackData) {
                    return@update cur.copy(isResolvingPlayerPage = false)
                }
                val playbackUrl = info.src.ifBlank { pageUrl }
                val mergedEpisodes = info.episodes.ifEmpty { cur.episodes }
                val resolvedEpName = info.episode.ifBlank { episodeNameHint.ifBlank { cur.episodeName } }
                val resolvedIndex = PlayerPlaybackLogic.resolveCurrentEpisodeIndex(
                    episodes = mergedEpisodes,
                    pageUrl = pageUrl,
                    playUrl = playbackUrl,
                    infoUrl = info.url,
                    episodeName = resolvedEpName,
                    previousIndex = cur.currentEpisodeIndex,
                )
                cur.copy(
                    playUrl = playbackUrl,
                    episodeName = resolvedEpName,
                    episodes = mergedEpisodes,
                    currentEpisodeIndex = resolvedIndex,
                    playerPage = info,
                    isResolvingPlayerPage = false,
                    resumePositionMs = if (playbackUrl == cur.playUrl) cur.resumePositionMs else 0L,
                )
            }
        }
    }

    private fun playerPageRuleFor(req: PlayerLaunchRequest): SavedWebParserRule? {
        if (req.playerPageRuleId.isNotBlank()) {
            _rules.value.firstOrNull { it.id == req.playerPageRuleId && it.enabled }?.let { return it }
        }
        return RuleMapper.findPlayerPageRule(_rules.value, req.videoItem.groupLabel)
    }

    /** 切换到某个播放页 / 剧集地址：先按原有流程打开该地址，再尝试用播放页规则解析。 */
    fun switchPlayerToPage(pageUrl: String, episodeName: String = "", index: Int = -1) {
        val req = _playerRequest.value ?: return
        if (pageUrl.isBlank()) return
        playerPageJob?.cancel()
        val targetIndex = if (index >= 0) {
            index
        } else {
            PlayerPlaybackLogic.resolveCurrentEpisodeIndex(
                episodes = req.episodes,
                pageUrl = pageUrl,
                episodeName = episodeName,
                previousIndex = -1,
            )
        }
        val targetName = episodeName.ifBlank {
            req.episodes.getOrNull(targetIndex)?.name.orEmpty().ifBlank { req.episodeName }
        }
        _playerRequest.value = req.copy(
            playUrl = pageUrl,
            episodeName = targetName,
            currentEpisodeIndex = targetIndex,
            resumePositionMs = 0L,
            playerPage = null,
            pageUrl = pageUrl,
            isResolvingPlayerPage = false,
        )
        if (RuleMapper.isDirectMediaUrl(pageUrl)) return
        val rule = playerPageRuleFor(req) ?: return
        resolvePlayerPage(pageUrl, rule, episodeName)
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

    /** 下一集：按真实定位到的当前集索引跳到下一集，并与播放页 nextUrl / nextSrc 对齐。 */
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
                val rule = playerPageRuleFor(req)
                if (rule != null) {
                    _playerRequest.update { it?.copy(pageUrl = target.metadataPageUrl) }
                    resolvePlayerPage(target.metadataPageUrl, rule)
                    _playerRequest.update { it?.copy(playUrl = target.directSrc) }
                }
            }
            return
        }
        switchPlayerToPage(target.url, target.episodeName, target.episodeIndex)
    }

    /** 上一集：按真实定位到的当前集索引跳到上一集，并与播放页 preUrl 对齐。 */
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

    fun launchPlayer(
        item: VideoItem,
        playUrl: String,
        episodeName: String = "",
        episodes: List<EpisodeItem> = emptyList(),
        currentIndex: Int = 0,
    ) {
        _isMiniPlayerActive.value = false
        releaseNativePlayer()
        val existingHistory = _watchHistory.value.firstOrNull { it.id == item.id }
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
        val playerRule = if (playUrl.isNotBlank() && !RuleMapper.isDirectMediaUrl(playUrl)) {
            RuleMapper.findPlayerPageRule(_rules.value, item.groupLabel)
        } else null
        _playerRequest.value = PlayerLaunchRequest(
            videoItem = item,
            playUrl = playUrl,
            episodeName = episodeName,
            episodes = episodes,
            currentEpisodeIndex = resolvedInitialIndex,
            resumePositionMs = resumePos,
            pageUrl = initialPageUrl,
            playerPageRuleId = playerRule?.id.orEmpty(),
            webUserAgent = playerRule?.let { ruleRequestUa(it) }.orEmpty(),
        )
        recordHistoryEntry(item, playUrl = playUrl, episodeName = episodeName)
        playerPageJob?.cancel()
        // 点击某一集进入播放：同站点组有启用的播放页规则时，用它解析当前集页面。
        // 已经是直链（历史记录续播等）时保持原有流程。
        if (playerRule != null) {
            resolvePlayerPage(playUrl, playerRule, episodeName)
        }
    }

    fun updatePlayerProgress(item: VideoItem, playUrl: String, episodeName: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        recordHistoryEntry(item, playUrl = playUrl, episodeName = episodeName, positionMs = positionMs, durationMs = durationMs)
    }

    /**
     * 获取或准备原生 ExoPlayer（仅在原生播放或小窗播放期间存活）。
     * 若当前已持有同 URL 的播放器实例（例如从小窗恢复到播放页），直接复用实现无缝续播。
     */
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
                if (resumePositionMs > 0L) {
                    seekTo(resumePositionMs)
                }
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
                updatePlayerProgress(
                    item = req.videoItem,
                    playUrl = req.playUrl,
                    episodeName = req.episodeName,
                    positionMs = pos,
                    durationMs = dur,
                )
            }
            runCatching {
                player.playWhenReady = false
                player.stop()
                player.clearMediaItems()
                player.release()
            }
        }
    }

    /**
     * 从悬浮小窗恢复完整播放页时：读取小窗 ExoPlayer 当前播放进度并立即释放它，
     * 交给播放页内的 GSYVideoPlayer 无缝续播且杜绝双声道。
     */
    fun consumeMiniPlayerResumePosition(targetUrl: String): Long {
        val player = _activeExoPlayer.value ?: return 0L
        val pos = if (activeExoUrl == targetUrl) {
            runCatching { player.currentPosition }.getOrDefault(0L)
        } else {
            0L
        }
        releaseNativePlayer()
        return pos.coerceAtLeast(0L)
    }

    /** 切换到应用内悬浮小窗（仅原生播放启用，保持 ExoPlayer 存活）。 */
    fun enterMiniPlayer(): Boolean {
        if (_activeExoPlayer.value == null || _playerRequest.value == null) return false
        _isMiniPlayerActive.value = true
        return true
    }

    /** 从应用内悬浮小窗恢复到完整播放页。 */
    fun restoreFromMiniPlayer() {
        _isMiniPlayerActive.value = false
    }

    /** 直接退出播放并彻底停止、销毁所有播放资源（ExoPlayer 与解析任务）。 */
    fun stopAndClosePlayer() {
        playerPageJob?.cancel()
        _isMiniPlayerActive.value = false
        runCatching { GSYVideoManager.releaseAllVideos() }
        releaseNativePlayer()
        _playerRequest.value = null
    }

    // ==================== Favorites & History ====================

    fun toggleFavorite(item: VideoItem) {
        val exists = _favorites.value.any { it.id == item.id }
        val updated = if (exists) {
            _favorites.value.filter { it.id != item.id }
        } else {
            listOf(FavoriteItem.fromVideoItem(item)) + _favorites.value
        }
        _favorites.value = updated
        showToast(if (exists) "已取消收藏" else "已加入追剧收藏")
        viewModelScope.launch(Dispatchers.IO) { repo.saveFavorites(updated) }
    }

    private fun recordHistoryEntry(
        item: VideoItem,
        playUrl: String = "",
        episodeName: String = "",
        positionMs: Long = 0L,
        durationMs: Long = 0L,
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
            positionMs = if (positionMs > 0L) positionMs else (prev?.positionMs ?: 0L),
            durationMs = if (durationMs > 0L) durationMs else (prev?.durationMs ?: 0L),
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

    // ==================== Rule Management & Testing ====================

    private fun parseRulesOrThrow(rawJson: String, sourceName: String): List<SavedWebParserRule> {
        val text = rawJson.trim().removePrefix("\uFEFF")
        require(text.isNotEmpty()) { "内容为空" }
        require(text.startsWith("[") || text.startsWith("{")) { "不是规则 JSON（内容不是 JSON 数组或对象）" }
        val parsed = try {
            SavedWebParserRule.parseImportJson(text, sourceName)
        } catch (e: Exception) {
            throw IllegalArgumentException("JSON 格式错误，无法解析")
        }
        val valid = parsed.filter { it.tree.fields.isNotEmpty() || it.tree.childrens.isNotEmpty() || it.tree.containers.isNotEmpty() }
        require(valid.isNotEmpty()) { "没有找到有效的规则，请确认是 WorkBench 导出的规则 JSON" }
        return valid
    }

    /** 解析待覆盖的 WorkBench 规则文件；失败时返回原因，不改变现有规则 */
    fun parseWorkbenchRulesForReplace(rawJson: String): Result<List<SavedWebParserRule>> =
        runCatching { parseRulesOrThrow(rawJson, "WorkBench规则") }

    /** 用导入的规则覆盖当前规则库，并迁移按规则 id 保存的首页设置 */
    data class PcUploadInfo(val urls: List<String>, val emulatorHint: String?)

    private var uploadServer: RuleUploadServer? = null
    private val _pcUploadInfo = MutableStateFlow<PcUploadInfo?>(null)
    val pcUploadInfo: StateFlow<PcUploadInfo?> = _pcUploadInfo.asStateFlow()
    private val _pcUploadedRules = MutableStateFlow<List<SavedWebParserRule>?>(null)
    /** 电脑上传并校验通过、等待用户在手机上确认覆盖的规则 */
    val pcUploadedRules: StateFlow<List<SavedWebParserRule>?> = _pcUploadedRules.asStateFlow()
    private val _pcUploadStatus = MutableStateFlow("等待电脑上传…")
    val pcUploadStatus: StateFlow<String> = _pcUploadStatus.asStateFlow()

    /** Android 17 起，targetSdk 37 的应用需要「本地网络」运行时权限才能访问局域网 */
    fun hasLocalNetworkPermission(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 37) return true
        return androidx.core.content.ContextCompat.checkSelfPermission(
            getApplication<Application>(),
            android.Manifest.permission.ACCESS_LOCAL_NETWORK,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    /** 系统权限弹框的结果：允许后启动手机上的上传服务，拒绝则提示去系统设置开启 */
    fun onPcUploadLocalNetworkPermissionResult(granted: Boolean) {
        if (granted || hasLocalNetworkPermission()) {
            startPcUpload()
        } else {
            stopPcUploadServerOnly()
            _pcUploadInfo.value = null
            _pcUploadStatus.value = LOCAL_NETWORK_DENIED_STATUS
        }
    }

    /** 从系统设置返回时调用：如果用户已开启本地网络权限，启动手机上的上传服务 */
    fun retryPcUploadIfLocalNetworkGranted() {
        if (_pcUploadStatus.value == LOCAL_NETWORK_DENIED_STATUS && hasLocalNetworkPermission()) {
            startPcUpload()
        }
    }

    fun startPcUpload(): Boolean {
        stopPcUploadServerOnly()
        if (!hasLocalNetworkPermission()) {
            // 没有本地网络权限时，系统会拦截局域网连接，先不启动上传服务，提示用户授权
            _pcUploadInfo.value = null
            _pcUploadStatus.value = LOCAL_NETWORK_DENIED_STATUS
            return true
        }
        val server = RuleUploadServer { fileName, text -> handlePcUpload(fileName, text) }
        return try {
            // 先把本进程绑定到 Wi-Fi，再启动服务，让监听 socket 及其接入的连接带上 Wi-Fi 的网络标记
            bindUploadProcessToLan()
            val port = server.start()
            uploadServer = server
            val urls = RuleUploadServer.lanAddresses().map { "http://" + it + ":" + port }
            val emulator = android.os.Build.FINGERPRINT.startsWith("generic") ||
                android.os.Build.FINGERPRINT.contains("emulator", true) ||
                android.os.Build.MODEL.contains("sdk", true) ||
                android.os.Build.PRODUCT.contains("sdk", true)
            val hint = "如果在模拟器中运行，可在电脑执行 adb reverse tcp:" + port + " tcp:" + port +
                "，然后访问 http://127.0.0.1:" + port
            _pcUploadInfo.value = PcUploadInfo(urls, if (emulator || urls.isEmpty()) hint else null)
            _pcUploadStatus.value = "等待电脑上传…"
            true
        } catch (e: Exception) {
            server.stop()
            restoreUploadProcessNetwork()
            showToast("无法启动上传服务：" + (e.message ?: ""))
            false
        }
    }

    private var uploadPreviousBoundNetwork: android.net.Network? = null
    private var uploadProcessBound = false

    private fun connectivityManager(): android.net.ConnectivityManager? =
        getApplication<Application>().getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager

    /**
     * 上传服务运行期间，把本进程绑定到 Wi-Fi（或以太网）。
     * 小米等设备上，未绑定网络的监听 socket 接入局域网连接后，回复可能因缺少网络标记被路由规则丢弃，
     * 电脑表现为连接成功但一直无响应。进程绑定后，之后创建的 socket 会带上该网络的标记。
     */
    private fun bindUploadProcessToLan() {
        val cm = connectivityManager() ?: return
        val networks = cm.allNetworks.filter { n ->
            val caps = cm.getNetworkCapabilities(n) ?: return@filter false
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
        }.sortedByDescending { n ->
            cm.getNetworkCapabilities(n)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        if (networks.isEmpty()) return
        val previous = runCatching { cm.boundNetworkForProcess }.getOrNull()
        for (network in networks) {
            val ok = runCatching { cm.bindProcessToNetwork(network) }.getOrDefault(false)
            if (ok) {
                uploadPreviousBoundNetwork = previous
                uploadProcessBound = true
                android.util.Log.i("RuleUploadServer", "upload process bound to " + network)
                return
            }
        }
        android.util.Log.w("RuleUploadServer", "bindProcessToNetwork failed")
    }

    private fun restoreUploadProcessNetwork() {
        if (!uploadProcessBound) return
        uploadProcessBound = false
        val cm = connectivityManager() ?: return
        runCatching { cm.bindProcessToNetwork(uploadPreviousBoundNetwork) }
        uploadPreviousBoundNetwork = null
    }

    private fun handlePcUpload(fileName: String, text: String): RuleUploadServer.UploadOutcome {
        val parsed = parseWorkbenchRulesForReplace(text)
        return parsed.fold(
            onSuccess = { list ->
                _pcUploadedRules.value = list
                _pcUploadStatus.value = "已收到「" + fileName.ifBlank { "规则文件" } + "」，共 " + list.size + " 条规则"
                RuleUploadServer.UploadOutcome(true, "已收到 " + list.size + " 条规则。")
            },
            onFailure = { err ->
                val reason = err.message ?: "无法解析"
                _pcUploadStatus.value = "上传失败：" + reason + "，现有规则未改变"
                RuleUploadServer.UploadOutcome(false, reason)
            },
        )
    }

    companion object {
        const val LOCAL_NETWORK_DENIED_STATUS =
            "上传失败：CAVideo 没有「本地网络」权限，电脑无法访问手机上的上传页。请到系统设置 → 应用 → CAVideo → 权限，允许「本地网络」（附近的设备），返回后会自动重试"
    }

    fun consumePcUploadedRules() {
        _pcUploadedRules.value = null
    }

    private fun stopPcUploadServerOnly() {
        uploadServer?.stop()
        uploadServer = null
        restoreUploadProcessNetwork()
    }

    fun stopPcUpload() {
        stopPcUploadServerOnly()
        _pcUploadInfo.value = null
        _pcUploadedRules.value = null
    }

    override fun onCleared() {
        detailJob?.cancel()
        detailHistoryJob?.cancel()
        stopAndClosePlayer()
        stopPcUploadServerOnly()
        super.onCleared()
    }

    fun replaceRulesWithWorkbench(imported: List<SavedWebParserRule>) {
        if (imported.isEmpty()) {
            showToast("文件中没有有效规则，未做修改")
            return
        }
        val oldCount = _rules.value.size
        val result = RuleImportMerger.replace(_rules.value, imported)
        val settings = _settings.value
        val mapping = result.idMapping
        val source = settings.homeDataSource
        val newSource = if (source.ruleId.isNotBlank() && mapping[source.ruleId] != null && mapping[source.ruleId] != source.ruleId) {
            source.copy(ruleId = mapping.getValue(source.ruleId))
        } else source
        val updated = settings.copy(
            homeDataSource = newSource,
            homeRuleColumns = RuleImportMerger.remapKeys(settings.homeRuleColumns, mapping),
            homeRuleConversions = RuleImportMerger.remapKeys(settings.homeRuleConversions, mapping),
        )
        if (updated != settings) {
            _settings.value = updated
            viewModelScope.launch(Dispatchers.IO) { repo.saveSettings(updated) }
        }
        applyRulesList(result.rules, persist = true)
        val kept = if (newSource.mode == HomeDataSourceMode.RULE) {
            if (result.rules.any { it.id == newSource.ruleId }) "，首页数据源规则已保留" else "，首页数据源规则在新文件中不存在"
        } else ""
        showToast("已用 WorkBench 文件覆盖规则：原 " + oldCount + " 条，现 " + result.rules.size + " 条" + kept)
        reloadHomeIfRuleSourceChanged()
    }

    /** 文件导入 / 剪贴板导入：新增合并，不覆盖已有规则 */
    fun importRulesFromJson(rawJson: String, sourceName: String = "自定义规则"): Result<Int> {
        return runCatching {
            val imported = parseRulesOrThrow(rawJson, sourceName)
            val merged = RuleImportMerger.merge(_rules.value, imported)
            applyRulesList(merged.rules, persist = true)
            showToast(
                sourceName + "完成：新增 " + merged.added + " 条，更新 " + merged.updated +
                    " 条，未变化 " + merged.unchanged + " 条",
            )
            reloadHomeIfRuleSourceChanged()
            imported.size
        }.onFailure { err ->
            showToast(sourceName + "失败：" + (err.message ?: "JSON 格式错误") + "，现有规则未改变")
        }
    }

    fun toggleRuleEnabled(ruleId: String, enabled: Boolean) {
        val updated = _rules.value.map { if (it.id == ruleId) it.copy(enabled = enabled) else it }
        applyRulesList(updated, persist = true)
    }

    fun deleteRule(ruleId: String) {
        val updated = _rules.value.filter { it.id != ruleId }
        applyRulesList(updated, persist = true)
        showToast("已删除规则")
    }

    fun setAllRulesEnabled(enabled: Boolean) {
        if (_rules.value.isEmpty()) return
        applyRulesList(_rules.value.map { it.copy(enabled = enabled, updatedAt = System.currentTimeMillis()) }, persist = true)
        showToast(if (enabled) "已启用全部规则" else "已停用全部规则")
    }

    fun setGroupEnabled(groupLabel: String, enabled: Boolean) {
        val updated = _rules.value.map {
            if (it.groupLabel == groupLabel) it.copy(enabled = enabled, updatedAt = System.currentTimeMillis()) else it
        }
        applyRulesList(updated, persist = true)
        showToast(if (enabled) "已启用「$groupLabel」分组" else "已停用「$groupLabel」分组")
    }

    fun clearAllRules() {
        applyRulesList(emptyList(), persist = true)
        showToast("已清空所有规则")
    }

    fun cloneRule(ruleId: String) {
        val source = _rules.value.firstOrNull { it.id == ruleId } ?: return
        val now = System.currentTimeMillis()
        val cloned = source.copy(
            id = UUID.randomUUID().toString(),
            name = (source.name + " 副本").take(80),
            createdAt = now,
            updatedAt = now,
        )
        applyRulesList(listOf(cloned) + _rules.value, persist = true)
        showToast("已克隆「${source.name}」")
    }

    fun updateRuleDetails(
        ruleId: String,
        name: String,
        url: String,
        method: String,
        enabled: Boolean,
        executeJs: Boolean,
        userAgent: String,
    ) {
        val updated = _rules.value.map {
            if (it.id == ruleId) {
                it.copy(
                    name = name.trim().ifBlank { it.name },
                    url = url.trim(),
                    method = method.uppercase().ifBlank { it.method },
                    enabled = enabled,
                    executeJs = executeJs,
                    userAgent = userAgent.trim(),
                    updatedAt = System.currentTimeMillis(),
                )
            } else it
        }
        applyRulesList(updated, persist = true)
        showToast("已保存规则修改")
    }

    fun saveRuleJson(ruleId: String, rawJson: String): Result<Unit> {
        return runCatching {
            val parsed = SavedWebParserRule.parseImportJson(rawJson, "规则编辑")
            require(parsed.isNotEmpty()) { "JSON 中没有可保存的规则" }
            val incoming = parsed.first()
            val updated = _rules.value.map {
                if (it.id == ruleId) {
                    incoming.copy(
                        id = ruleId,
                        name = incoming.name.ifBlank { it.name },
                        createdAt = it.createdAt,
                        updatedAt = System.currentTimeMillis(),
                    )
                } else it
            }
            applyRulesList(updated, persist = true)
            showToast("已按 JSON 保存规则")
        }.onFailure { err ->
            showToast("JSON 无效：${err.message ?: "格式错误"}")
        }
    }

    fun previewImportCount(rawJson: String): Result<Int> {
        return runCatching {
            val imported = SavedWebParserRule.parseImportJson(rawJson, "导入预览")
            require(imported.isNotEmpty()) { "没有识别到规则" }
            imported.size
        }
    }

    fun exportAllRulesJson(): String = repo.exportRulesJson(_rules.value)

    fun exportSingleRuleJson(rule: SavedWebParserRule): String = rule.toJson().toString(2)

    fun openRuleTest(ruleId: String) {
        val rule = _rules.value.firstOrNull { it.id == ruleId } ?: return
        syncRuleMode(rule.ruleMode)
        _ruleTestState.value = RuleTestUiState(
            ruleId = rule.id,
            customUrl = rule.url,
            isRunning = false,
            result = null,
        )
    }

    fun updateRuleTestUrl(url: String) {
        _ruleTestState.update { it.copy(customUrl = url) }
    }

    fun runRuleTest() {
        val state = _ruleTestState.value
        val rule = _rules.value.firstOrNull { it.id == state.ruleId } ?: return
        viewModelScope.launch {
            _ruleTestState.update { it.copy(isRunning = true) }
            val result = WebParserHttpClient.runRule(
                rule = rule,
                overrideUrl = state.customUrl.ifBlank { rule.url },
                userAgent = _settings.value.customUserAgent,
            )
            _ruleTestState.update { it.copy(isRunning = false, result = result) }
        }
    }

    // ==================== Settings ====================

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
        showToast("播放器设置已保存")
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
        if (page == null) {
            updateGlobalBackground(PageBackgroundConfig(followGlobal = false))
        } else {
            updatePageBackground(page, PageBackgroundConfig(followGlobal = true))
        }
        showToast("已恢复默认背景")
    }

    @OptIn(ExperimentalCoilApi::class)
    fun storageContext(): Context = getApplication()

    fun backgroundFiles(): List<File> = repo.backgroundFiles()

    fun usedBackgroundPaths(settings: AppSettings): Set<String> = repo.usedBackgroundPaths(settings)

    fun deleteUnusedBackgroundFiles(): Long = repo.deleteUnusedBackgroundFiles(_settings.value)

}
