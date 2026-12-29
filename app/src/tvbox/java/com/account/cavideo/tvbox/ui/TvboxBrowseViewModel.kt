package com.account.cavideo.tvbox.ui

import android.util.Log
import com.account.cavideo.tvbox.config.TvboxPresets
import com.account.cavideo.tvbox.spider.PlayPicker
import com.account.cavideo.tvbox.spider.SpiderCalls
import kotlinx.coroutines.ensureActive
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.account.cavideo.data.repository.AppRepository
import com.account.cavideo.tvbox.config.TvboxConfigClient
import com.account.cavideo.tvbox.config.TvboxConfigStore
import com.account.cavideo.tvbox.model.TvboxConfig
import com.account.cavideo.tvbox.model.TvboxConfigParser
import com.account.cavideo.tvbox.model.TvboxSite
import com.account.cavideo.tvbox.model.TvboxSiteVisibility
import com.account.cavideo.tvbox.security.SpiderTrustRequiredException
import com.account.cavideo.tvbox.security.TvboxNetGuard
import com.account.cavideo.tvbox.spider.JarSpiderLoader
import com.account.cavideo.tvbox.spider.ParseResolver
import com.account.cavideo.tvbox.spider.SpiderClass
import com.account.cavideo.tvbox.spider.SpiderEpisode
import com.account.cavideo.tvbox.spider.SpiderJson
import com.account.cavideo.tvbox.spider.SpiderVod
import com.github.catvod.crawler.Spider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HubState(
    val url: String = "",
    val loadedUrl: String = "",
    val connections: List<String> = emptyList(),
    val hasConfig: Boolean = false,
    val allSites: List<TvboxSite> = emptyList(),
    val hiddenKeys: Set<String> = emptySet(),
    val selectedKey: String = "",
    val selectedName: String = "",
    val configLoading: Boolean = false,
    val configError: String? = null,
    val cleartextConfig: Boolean = false,
)

data class BrowseState(
    val siteKey: String = "",
    val siteName: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val classes: List<SpiderClass> = emptyList(),
    val selectedClassId: String = "",
    val list: List<SpiderVod> = emptyList(),
    val page: Int = 1,
    val pagecount: Int = 1,
)

data class SearchHit(
    val siteKey: String,
    val siteName: String,
    val vod: SpiderVod,
)

data class SearchState(
    val query: String = "",
    val selectedKeys: Set<String> = emptySet(),
    val loading: Boolean = false,
    val error: String? = null,
    val hits: List<SearchHit> = emptyList(),
    val searched: Boolean = false,
    val searchedCount: Int = 0,
    val failedSites: List<String> = emptyList(),
)

data class DetailState(
    val loading: Boolean = false,
    val error: String? = null,
    val vod: SpiderVod? = null,
    val selectedFrom: Int = 0,
    val siteName: String = "",
    /** 列表里的影片信息，详情返回前先用来显示标题和海报 */
    val preview: SpiderVod? = null,
)

data class PlayResolveState(
    val loading: Boolean = false,
    val error: String? = null,
    val playUrl: String? = null,
    val headerJson: String = "",
    val title: String = "",
    val episodes: List<SpiderEpisode> = emptyList(),
    val episodeIndex: Int = 0,
    val flag: String = "",
)

data class TrustPending(
    val jarUrl: String,
    val sha256: String,
    val previousSha256: String?,
    val cleartext: Boolean,
    val siteKey: String,
    val fromSearch: Boolean = false,
    val detailVodId: String? = null,
)


class TvboxBrowseViewModel(application: Application) : AndroidViewModel(application) {

    private val store = TvboxConfigStore(application)
    private val repo = AppRepository(application)
    private val loader = JarSpiderLoader(application)

    private var config: TvboxConfig? = null
    private var site: TvboxSite? = null
    private var spider: Spider? = null

    /** 播放页用的爬虫。与首页分开，从搜索结果播放不会冲掉首页状态。 */
    private var playSpider: Spider? = null
    private var playTarget: Pair<String, SpiderVod>? = null

    private val _hub = MutableStateFlow(HubState())
    val hub: StateFlow<HubState> = _hub.asStateFlow()

    private val _browse = MutableStateFlow(BrowseState())
    val browse: StateFlow<BrowseState> = _browse.asStateFlow()

    private val _search = MutableStateFlow(SearchState())
    val search: StateFlow<SearchState> = _search.asStateFlow()

    private val _detail = MutableStateFlow(DetailState())
    val detail: StateFlow<DetailState> = _detail.asStateFlow()

    private val _play = MutableStateFlow(PlayResolveState())
    val play: StateFlow<PlayResolveState> = _play.asStateFlow()

    private val _trust = MutableStateFlow<TrustPending?>(null)
    val trust: StateFlow<TrustPending?> = _trust.asStateFlow()

    private var listJob: Job? = null
    private var searchJob: Job? = null
    private var siteJob: Job? = null
    private var configJob: Job? = null
    private var detailJob: Job? = null
    private var playJob: Job? = null

    /** 当前连接；选中/隐藏/搜索记录都按它区分 */
    private var current = ""

    /** 切换连接时加一，旧连接尚未完成的请求结果据此丢弃 */
    private var generation = 0

    val visibleType3: List<TvboxSite>
        get() = TvboxSiteVisibility.visibleSites(_hub.value.allSites, _hub.value.hiddenKeys)
            .filter { it.type == 3 && it.api.startsWith("csp_") }

    init {
        viewModelScope.launch { bootstrap() }
    }

    private suspend fun bootstrap() {
        val (connections, saved) = withContext(Dispatchers.IO) { store.loadConnections() to store.loadCurrent() }
        _hub.update { it.copy(connections = connections) }
        if (saved.isNotBlank()) activate(saved, fetch = false)
    }

    fun onUrlChange(url: String) {
        _hub.update { it.copy(url = url) }
    }

    /** 加载输入框里的地址：成功后保存为连接并切为当前连接 */
    fun loadConfig(input: String = _hub.value.url) {
        val url = input.trim()
        if (url.isEmpty()) {
            _hub.update { it.copy(configError = "请输入 TVBox 配置地址") }
            return
        }
        activate(url, fetch = true)
    }

    fun usePreset(url: String) {
        val target = TvboxPresets.resolve(url, _hub.value.connections)
        if (target in _hub.value.connections) switchConnection(target) else loadConfig(target)
    }

    fun switchConnection(url: String) {
        if (url == current && (_hub.value.hasConfig || _hub.value.configLoading)) return
        activate(url, fetch = false)
    }

    fun removeConnection(url: String) {
        viewModelScope.launch(Dispatchers.IO) { store.removeConnection(url) }
        _hub.update { it.copy(connections = it.connections - url) }
        if (url != current) return
        val next = _hub.value.connections.firstOrNull()
        if (next != null) {
            activate(next, fetch = false)
        } else {
            resetConnection("")
            viewModelScope.launch(Dispatchers.IO) { store.saveCurrent("") }
        }
    }

    /** 首页刷新：重新拉取当前连接的配置，再重新加载当前资源的当前分类 */
    fun refresh() {
        if (current.isBlank()) {
            _hub.update { it.copy(configError = "请先在资源管理里加载配置") }
            return
        }
        if (_hub.value.configLoading) return
        val gen = generation
        val url = current
        val before = _browse.value
        _hub.update { it.copy(configLoading = true, configError = null) }
        _browse.update { it.copy(loading = true, error = null) }
        configJob = viewModelScope.launch {
            val result = fetchConfig(url)
            if (gen != generation) return@launch
            result.fold(
                onSuccess = { loaded ->
                    withContext(Dispatchers.IO) { store.saveConfig(url, loaded.rawJson) }
                    if (gen != generation) return@launch
                    // 刷新期间用户可能换了资源，以刷新完成时的选择为准
                    val keepSite = _hub.value.selectedKey
                    val same = keepSite == before.siteKey
                    applyConfig(
                        loaded.config,
                        keepSite,
                        if (same) before.selectedClassId else null,
                        if (same) before.page else 1,
                    )
                    _hub.update { it.copy(configLoading = false, cleartextConfig = loaded.cleartext) }
                },
                onFailure = { e ->
                    if (e is CancellationException) throw e
                    val message = "刷新失败：" + (e.message ?: "未知错误")
                    _hub.update { it.copy(configLoading = false, configError = message) }
                    val busy = isBrowsing()
                    val key = _hub.value.selectedKey
                    // 首页原本没内容也没在加载：用已缓存的配置重新打开资源
                    val reload = !busy && config != null && key.isNotBlank() && _browse.value.list.isEmpty()
                    _browse.update { TvboxStates.afterRefreshFailed(before, it, busy, reload, message) }
                    if (reload) {
                        if (spider != null && _browse.value.classes.isNotEmpty() && before.error == null) {
                            loadPage(_browse.value.page)
                        } else {
                            openSite(key)
                        }
                    }
                },
            )
        }
    }

    private fun isBrowsing(): Boolean = siteJob?.isActive == true || listJob?.isActive == true

    /** 首页出错或为空时的重试。 */
    fun retryBrowse() {
        val cfg = config
        if (cfg == null) {
            refresh()
            return
        }
        val state = _browse.value
        val key = state.siteKey.ifBlank { _hub.value.selectedKey }
        if (key.isBlank()) {
            applyConfig(cfg, "")
        } else if (spider != null && site?.key == key && state.classes.isNotEmpty()) {
            loadPage(state.page)
        } else {
            openSite(key)
        }
    }

    private suspend fun fetchConfig(url: String) = runCatching {
        TvboxConfigClient.load(url, withContext(Dispatchers.IO) { repo.loadSettings().customUserAgent })
    }

    /** 切到某个连接：先清掉上一个连接的全部状态，再显示这个连接自己的缓存，必要时联网加载 */
    private fun activate(url: String, fetch: Boolean) {
        resetConnection(url)
        val gen = generation
        configJob = viewModelScope.launch {
            withContext(Dispatchers.IO) { store.saveCurrent(url) }
            val hidden = withContext(Dispatchers.IO) { store.loadHiddenSiteKeys(url) }
            val preferred = withContext(Dispatchers.IO) { store.loadSelectedSiteKey(url) }
            val searchKeys = withContext(Dispatchers.IO) { store.loadSearchSiteKeys(url) }
            val cached = withContext(Dispatchers.IO) { store.loadConfigText(url) }
                ?.let { runCatching { TvboxConfigParser.parse(it.toByteArray(Charsets.UTF_8)) }.getOrNull() }
            if (gen != generation) return@launch
            _hub.update { it.copy(hiddenKeys = hidden, cleartextConfig = TvboxNetGuard.isCleartextHttp(url)) }
            _search.update { it.copy(selectedKeys = searchKeys) }
            if (cached != null) applyConfig(cached, preferred)
            if (cached != null && !fetch) {
                _hub.update { it.copy(configLoading = false) }
                return@launch
            }
            val result = fetchConfig(url)
            if (gen != generation) return@launch
            result.fold(
                onSuccess = { loaded ->
                    withContext(Dispatchers.IO) {
                        store.saveConfig(url, loaded.rawJson)
                        store.addConnection(url)
                    }
                    if (gen != generation) return@launch
                    applyConfig(loaded.config, _hub.value.selectedKey.ifBlank { preferred })
                    _hub.update {
                        it.copy(
                            configLoading = false,
                            connections = if (url in it.connections) it.connections else it.connections + url,
                            cleartextConfig = loaded.cleartext || TvboxNetGuard.isCleartextHttp(url),
                        )
                    }
                },
                onFailure = { e ->
                    if (e is CancellationException) throw e
                    _hub.update { it.copy(configLoading = false, configError = e.message ?: "加载失败") }
                },
            )
        }
    }

    private fun resetConnection(url: String) {
        generation++
        configJob?.cancel()
        siteJob?.cancel()
        listJob?.cancel()
        searchJob?.cancel()
        detailJob?.cancel()
        playJob?.cancel()
        current = url
        config = null
        site = null
        spider = null
        playSpider = null
        playTarget = null
        _trust.value = null
        _hub.update {
            HubState(url = url, loadedUrl = url, connections = it.connections, configLoading = url.isNotBlank())
        }
        _browse.value = BrowseState()
        _search.value = SearchState()
        _detail.value = DetailState()
        _play.value = PlayResolveState()
    }

    private fun applyConfig(
        cfg: TvboxConfig,
        preferred: String,
        keepClass: String? = null,
        keepPage: Int = 1,
    ) {
        val oldSpider = config?.spider
        config = cfg
        val hidden = _hub.value.hiddenKeys
        val pick = TvboxSiteVisibility.pickSelected(cfg.sites, hidden, preferred)
        _hub.update {
            it.copy(
                hasConfig = true,
                allSites = cfg.sites,
                selectedKey = pick?.key.orEmpty(),
                selectedName = pick?.name?.ifBlank { pick.key }.orEmpty(),
                configError = null,
            )
        }
        val kept = _search.value.selectedKeys
            .filter { key -> cfg.sites.any { it.key == key && it.key !in hidden } }
            .toSet()
        _search.update { it.copy(selectedKeys = kept.ifEmpty { pick?.let { setOf(it.key) }.orEmpty() }) }
        if (pick == null) {
            siteJob?.cancel()
            listJob?.cancel()
            spider = null
            site = null
            val message = if (cfg.isDepot) "这是多仓配置，暂不支持直接展开，请填写其中一个子仓地址"
            else "没有可显示的 type 3 资源，请在资源管理里取消隐藏"
            _browse.update { BrowseState(error = message) }
            return
        }
        val conn = current
        viewModelScope.launch(Dispatchers.IO) { store.saveSelectedSiteKey(conn, pick.key) }
        if (keepClass != null && pick.key == preferred && spider != null && site == pick &&
            oldSpider == cfg.spider && _browse.value.classes.isNotEmpty() && siteJob?.isActive != true
        ) {
            _browse.update { it.copy(selectedClassId = keepClass) }
            loadPage(keepPage)
        } else {
            openSite(pick.key)
        }
    }

    fun selectSite(siteKey: String) {
        if (siteKey == _hub.value.selectedKey && spider != null) return
        val conn = current
        viewModelScope.launch(Dispatchers.IO) { store.saveSelectedSiteKey(conn, siteKey) }
        val name = _hub.value.allSites.firstOrNull { it.key == siteKey }?.name.orEmpty()
        _hub.update { it.copy(selectedKey = siteKey, selectedName = name.ifBlank { siteKey }) }
        openSite(siteKey)
    }

    fun setSiteHidden(siteKey: String, hide: Boolean) {
        val next = TvboxSiteVisibility.toggleHidden(_hub.value.hiddenKeys, siteKey, hide)
        _hub.update { it.copy(hiddenKeys = next) }
        val conn = current
        viewModelScope.launch(Dispatchers.IO) { store.saveHiddenSiteKeys(conn, next) }
        if (hide && siteKey == _hub.value.selectedKey) {
            val pick = TvboxSiteVisibility.pickSelected(_hub.value.allSites, next, "")
            if (pick != null) selectSite(pick.key)
            else {
                siteJob?.cancel()
                listJob?.cancel()
                spider = null
                site = null
                _browse.update { BrowseState(error = "没有可显示的资源") }
                _hub.update { it.copy(selectedKey = "", selectedName = "") }
            }
        }
    }

    fun openSite(siteKey: String) {
        siteJob?.cancel()
        listJob?.cancel()
        // 旧资源的爬虫不能留着给新资源用
        spider = null
        site = null
        val gen = generation
        val name = _hub.value.allSites.firstOrNull { it.key == siteKey }?.let { it.name.ifBlank { it.key } }.orEmpty()
        _browse.value = BrowseState(siteKey = siteKey, siteName = name, loading = true)
        siteJob = viewModelScope.launch {
            try {
                ensureConfig()
                val cfg = config!!
                val s = cfg.sites.firstOrNull { it.key == siteKey }
                    ?: throw IllegalStateException("配置里找不到站点 " + siteKey)
                if (s.type != 3) throw IllegalStateException("暂只支持 type 3 Spider")
                site = s
                val jar = s.jar.ifBlank { cfg.spider }
                if (jar.isBlank()) throw IllegalStateException("配置没有 spider jar 地址")
                val sp = withContext(Dispatchers.IO) {
                    loader.getOrCreate(s.key, s.api, s.ext, jar)
                }
                if (gen != generation) return@launch
                spider = sp
                val home = withContext(Dispatchers.IO) { SpiderCalls.home(sp) }
                var list = TvboxStates.dedupe(home.list)
                var pagecount = 1
                val firstClass = home.classes.firstOrNull()?.typeId.orEmpty()
                var error: String? = null
                if (list.isEmpty() && home.classes.isNotEmpty()) {
                    try {
                        val page = withContext(Dispatchers.IO) { SpiderCalls.category(sp, firstClass, 1) }
                        list = TvboxStates.dedupe(page.list)
                        pagecount = page.pagecount.coerceAtLeast(1)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        // 第一个分类失败时仍保留分类栏，方便换别的分类
                        Log.e(TAG, "category failed site=" + siteKey + " tid=" + firstClass, e)
                        error = SpiderCalls.describe(e, "加载列表失败")
                    }
                }
                ensureActive()
                if (gen != generation) return@launch
                if (list.isEmpty() && home.classes.isEmpty()) error = "这个资源没有返回任何内容"
                val classes = if (home.classes.isEmpty() && list.isNotEmpty()) {
                    listOf(SpiderClass("", "首页"))
                } else home.classes
                val title = s.name.ifBlank { s.key }
                _browse.value = BrowseState(
                    siteKey = s.key,
                    siteName = title,
                    loading = false,
                    error = error,
                    classes = classes,
                    selectedClassId = firstClass.ifBlank { classes.firstOrNull()?.typeId.orEmpty() },
                    list = list,
                    page = 1,
                    pagecount = pagecount,
                )
                _hub.update { it.copy(selectedKey = s.key, selectedName = title) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpiderTrustRequiredException) {
                ensureActive()
                if (gen != generation) return@launch
                _trust.value = TrustPending(
                    jarUrl = e.jarUrl,
                    sha256 = e.sha256,
                    previousSha256 = e.previousSha256,
                    cleartext = e.cleartext,
                    siteKey = siteKey,
                )
                _browse.value = BrowseState(siteKey = siteKey, siteName = name, error = "等待确认远程爬虫")
            } catch (e: Throwable) {
                ensureActive()
                if (gen != generation) return@launch
                Log.e(TAG, "openSite failed site=" + siteKey, e)
                _browse.value = BrowseState(
                    siteKey = siteKey,
                    siteName = name,
                    error = SpiderCalls.describe(e, "打开失败"),
                )
            }
        }
    }

    fun confirmTrust() {
        val pending = _trust.value ?: return
        loader.trustSpider(pending.jarUrl, pending.sha256)
        _trust.value = null
        val vodId = pending.detailVodId
        when {
            vodId != null -> retryDetail()
            pending.fromSearch -> runSearch(_search.value.query)
            else -> openSite(pending.siteKey)
        }
    }

    fun dismissTrust() {
        val pending = _trust.value
        _trust.value = null
        if (pending?.detailVodId != null) {
            _detail.update { it.copy(loading = false, error = "已取消加载远程爬虫") }
        } else if (pending?.fromSearch == true) {
            _search.update { it.copy(error = "已取消加载远程爬虫") }
        } else {
            _browse.update { it.copy(loading = false, error = "已取消加载远程爬虫") }
        }
    }

    private fun ensureConfig() {
        if (config != null) return
        val text = store.loadConfigText(current) ?: throw IllegalStateException("请先在资源管理里加载配置")
        config = TvboxConfigParser.parse(text.toByteArray(Charsets.UTF_8))
    }

    fun selectClass(typeId: String) {
        if (_browse.value.selectedClassId == typeId && _browse.value.list.isNotEmpty()) return
        _browse.update { it.copy(selectedClassId = typeId) }
        loadPage(1)
    }

    fun loadPage(page: Int) {
        val sp = spider
        if (sp == null) {
            if (siteJob?.isActive == true) return
            val key = _browse.value.siteKey.ifBlank { _hub.value.selectedKey }
            if (key.isNotBlank()) openSite(key)
            else _browse.update { it.copy(loading = false, error = "资源未就绪") }
            return
        }
        val typeId = _browse.value.selectedClassId
        val key = _browse.value.siteKey
        val classless = _browse.value.classes.let { it.size == 1 && it[0].typeId.isBlank() && it[0].typeName == "首页" }
        listJob?.cancel()
        val gen = generation
        _browse.update { it.copy(loading = true, error = null) }
        listJob = viewModelScope.launch {
            try {
                if (classless) {
                    val home = withContext(Dispatchers.IO) { SpiderCalls.home(sp) }
                    if (gen != generation) return@launch
                    _browse.update { it.copy(loading = false, error = null, list = TvboxStates.dedupe(home.list), page = 1, pagecount = 1) }
                } else {
                    val p = withContext(Dispatchers.IO) { SpiderCalls.category(sp, typeId, page) }
                    if (gen != generation) return@launch
                    _browse.update {
                        it.copy(loading = false, error = null, list = TvboxStates.dedupe(p.list), page = page, pagecount = p.pagecount.coerceAtLeast(1))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                ensureActive()
                if (gen != generation) return@launch
                Log.e(TAG, "loadPage failed site=" + key + " tid=" + typeId, e)
                _browse.update { it.copy(loading = false, error = SpiderCalls.describe(e, "加载列表失败")) }
            }
        }
    }

    fun toggleSearchSite(key: String) {
        _search.update {
            val next = if (key in it.selectedKeys) it.selectedKeys - key else it.selectedKeys + key
            it.copy(selectedKeys = next)
        }
        val conn = current
        viewModelScope.launch(Dispatchers.IO) { store.saveSearchSiteKeys(conn, _search.value.selectedKeys) }
    }

    fun setSearchSites(keys: Set<String>) {
        _search.update { it.copy(selectedKeys = keys) }
        val conn = current
        viewModelScope.launch(Dispatchers.IO) { store.saveSearchSiteKeys(conn, keys) }
    }

    fun runSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val keys = _search.value.selectedKeys.ifEmpty {
            _hub.value.selectedKey.takeIf { it.isNotBlank() }?.let { setOf(it) }.orEmpty()
        }
        if (keys.isEmpty()) {
            _search.update { it.copy(error = "请至少选择一个资源") }
            return
        }
        searchJob?.cancel()
        val gen = generation
        searchJob = viewModelScope.launch {
            _search.update {
                it.copy(query = q, loading = true, error = null, hits = emptyList(), searched = true, searchedCount = keys.size, failedSites = emptyList())
            }
            try {
                ensureConfig()
                val cfg = config!!
                var trustError: SpiderTrustRequiredException? = null
                var trustSiteKey = ""
                val failed = java.util.Collections.synchronizedList(mutableListOf<String>())
                val hits = coroutineScope {
                    keys.map { key ->
                        async(Dispatchers.IO) {
                            val s = cfg.sites.firstOrNull { it.key == key } ?: return@async emptyList()
                            if (s.type != 3 || !s.api.startsWith("csp_")) return@async emptyList()
                            val jar = s.jar.ifBlank { cfg.spider }
                            if (jar.isBlank()) return@async emptyList()
                            try {
                                val sp = loader.getOrCreate(s.key, s.api, s.ext, jar)
                                val page = SpiderCalls.search(sp, q)
                                page.list.map { vod ->
                                    SearchHit(s.key, s.name.ifBlank { s.key }, vod)
                                }
                            } catch (e: SpiderTrustRequiredException) {
                                synchronized(keys) {
                                    if (trustError == null) {
                                        trustError = e
                                        trustSiteKey = key
                                    }
                                }
                                emptyList()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Throwable) {
                                failed.add(s.name.ifBlank { s.key })
                                emptyList()
                            }
                        }
                    }.awaitAll().flatten()
                }
                if (gen != generation) return@launch
                trustError?.let { e ->
                    _trust.update {
                        TrustPending(e.jarUrl, e.sha256, e.previousSha256, e.cleartext, trustSiteKey, fromSearch = true)
                    }
                }
                _search.update {
                    it.copy(
                        loading = false,
                        hits = hits,
                        error = if (trustError != null) "有资源的远程爬虫需要先确认" else it.error,
                        failedSites = failed.toList(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (gen != generation) return@launch
                _search.update { it.copy(loading = false, error = e.message ?: "搜索失败") }
            }
        }
    }

    /**
     * 首页点影片：片单类站点改为去其他资源搜索。返回 true 表示应进入搜索页，false 表示进入播放页。
     */
    fun openFromHome(vod: SpiderVod): Boolean {
        val s = site
        val key = s?.key ?: _browse.value.siteKey.ifBlank { _hub.value.selectedKey }
        if (s?.index == true || isIndexVod(vod)) {
            val others = visibleType3.filter { !it.index && it.key != key }.map { it.key }
            val chosen = _search.value.selectedKeys.filter { it in others }
            _search.update { it.copy(selectedKeys = chosen.ifEmpty { others.take(INDEX_SEARCH_SITES) }.toSet()) }
            runSearch(vod.vodName)
            return true
        }
        openForPlay(key, vod)
        return false
    }

    private fun isIndexVod(vod: SpiderVod) = vod.vodId.startsWith("msearch:")

    /** 直接进入播放页：拉详情后自动起播。 */
    fun openForPlay(siteKey: String, vod: SpiderVod) {
        detailJob?.cancel()
        playJob?.cancel()
        playSpider = null
        playTarget = siteKey to vod
        val gen = generation
        val conn = current
        val known = _hub.value.allSites.firstOrNull { it.key == siteKey }
        val siteName = known?.let { it.name.ifBlank { it.key } }.orEmpty()
        _detail.value = DetailState(loading = true, siteName = siteName, preview = vod)
        _play.value = PlayResolveState(title = vod.vodName)
        detailJob = viewModelScope.launch {
            try {
                ensureConfig()
                val cfg = config!!
                val s = cfg.sites.firstOrNull { it.key == siteKey }
                    ?: throw IllegalStateException("配置里找不到站点 " + siteKey)
                val jar = s.jar.ifBlank { cfg.spider }
                if (jar.isBlank()) throw IllegalStateException("配置没有 spider jar 地址")
                val sp = withContext(Dispatchers.IO) { loader.getOrCreate(s.key, s.api, s.ext, jar) }
                if (vod.action.isNotBlank()) {
                    val msg = withContext(Dispatchers.IO) { SpiderJson.message(sp.action(vod.action).orEmpty()) }
                    throw IllegalStateException(msg.ifBlank { "这个条目是功能操作，没有可播放的内容" })
                }
                if (vod.vodTag == "folder") throw IllegalStateException("这是文件夹条目，暂不支持展开")
                val loaded = withContext(Dispatchers.IO) { SpiderCalls.detail(sp, vod.vodId) }
                val record = withContext(Dispatchers.IO) { store.loadPlayRecord(conn, siteKey, vod.vodId) }
                if (gen != generation) return@launch
                val full = loaded.copy(
                    vodName = loaded.vodName.ifBlank { vod.vodName },
                    vodPic = loaded.vodPic.ifBlank { vod.vodPic },
                    vodRemarks = loaded.vodRemarks.ifBlank { vod.vodRemarks },
                )
                playSpider = sp
                val pick = PlayPicker.pick(full, record)
                _detail.value = DetailState(
                    vod = full,
                    selectedFrom = pick?.from ?: 0,
                    siteName = siteName,
                    preview = vod,
                    error = if (pick == null) "没有可播放的剧集" else null,
                )
                if (pick != null) {
                    val eps = full.playUrls[pick.from]
                    resolvePlay(
                        full.playFrom.getOrNull(pick.from).orEmpty(),
                        eps,
                        pick.episode,
                        PlayPicker.title(full.vodName, eps[pick.episode].name),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpiderTrustRequiredException) {
                ensureActive()
                if (gen != generation) return@launch
                _trust.value = TrustPending(
                    jarUrl = e.jarUrl,
                    sha256 = e.sha256,
                    previousSha256 = e.previousSha256,
                    cleartext = e.cleartext,
                    siteKey = siteKey,
                    detailVodId = vod.vodId,
                )
                _detail.update { it.copy(loading = false, error = "等待确认远程爬虫") }
            } catch (e: Throwable) {
                ensureActive()
                if (gen != generation) return@launch
                Log.e(TAG, "detail failed site=" + siteKey + " id=" + vod.vodId, e)
                _detail.update { it.copy(loading = false, error = SpiderCalls.describe(e, "加载详情失败")) }
            }
        }
    }

    fun retryDetail() {
        val (siteKey, vod) = playTarget ?: return
        openForPlay(siteKey, vod)
    }

    /** 进程重建后播放页没有内容可恢复。 */
    fun hasPlayTarget(): Boolean = playTarget != null

    /** 离开播放页时停掉还在进行的详情和取址请求。 */
    fun closePlayer() {
        detailJob?.cancel()
        playJob?.cancel()
        playSpider = null
        playTarget = null
        if (_trust.value?.detailVodId != null) _trust.value = null
        _detail.value = DetailState()
        _play.value = PlayResolveState()
    }

    /** 切换线路并从对应集数起播。 */
    fun switchLine(index: Int) {
        val vod = _detail.value.vod ?: return
        val eps = vod.playUrls.getOrNull(index).orEmpty()
        if (eps.isEmpty() || (index == _detail.value.selectedFrom && _play.value.episodes.isNotEmpty())) return
        _detail.update { it.copy(selectedFrom = index) }
        val at = _play.value.episodeIndex.coerceIn(0, eps.lastIndex)
        resolvePlay(vod.playFrom.getOrNull(index).orEmpty(), eps, at, PlayPicker.title(vod.vodName, eps[at].name))
    }

    fun resolvePlay(flag: String, episodes: List<SpiderEpisode>, index: Int, title: String) {
        val ep = episodes.getOrNull(index) ?: return
        val parses = config?.parses.orEmpty()
        val flags = config?.flags.orEmpty()
        playJob?.cancel()
        val gen = generation
        val conn = current
        val target = playTarget
        val pending = PlayResolveState(loading = true, title = title, episodes = episodes, episodeIndex = index, flag = flag)
        _play.value = pending
        val sp = playSpider
        if (sp == null) {
            _play.value = pending.copy(loading = false, error = "资源未就绪")
            return
        }
        playJob = viewModelScope.launch {
            try {
                val playInfo = withContext(Dispatchers.IO) { SpiderCalls.play(sp, flag, ep.url, flags) }
                val resolved = withContext(Dispatchers.IO) { ParseResolver.resolve(playInfo, parses) }
                if (resolved.url.isBlank()) throw IllegalStateException("播放地址为空")
                if (gen != generation) return@launch
                _play.value = pending.copy(
                    loading = false,
                    playUrl = resolved.url,
                    headerJson = resolved.headerJson.ifBlank { playInfo.headerJson },
                )
                if (target != null) {
                    val (siteKey, vod) = target
                    withContext(Dispatchers.IO) { store.savePlayRecord(conn, siteKey, vod.vodId, PlayPicker.encode(flag, index)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                ensureActive()
                if (gen != generation) return@launch
                Log.e(TAG, "play failed site=" + target?.first + " flag=" + flag, e)
                _play.value = pending.copy(loading = false, error = SpiderCalls.describe(e, "获取播放地址失败"))
            }
        }
    }

    override fun onCleared() {
        loader.release()
        super.onCleared()
    }

    private companion object {
        const val TAG = "TvboxBrowse"
        const val INDEX_SEARCH_SITES = 5
    }
}
