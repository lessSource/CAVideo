package com.account.cavideo.tvbox.ui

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
import java.util.HashMap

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

    fun switchConnection(url: String) {
        if (url == current && _hub.value.hasConfig) return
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
        val keepSite = _hub.value.selectedKey
        val keepClass = _browse.value.selectedClassId
        val keepPage = _browse.value.page
        _hub.update { it.copy(configLoading = true, configError = null) }
        _browse.update { it.copy(loading = true, error = null) }
        configJob = viewModelScope.launch {
            val result = fetchConfig(current)
            if (gen != generation) return@launch
            result.fold(
                onSuccess = { loaded ->
                    withContext(Dispatchers.IO) { store.saveConfig(current, loaded.rawJson) }
                    if (gen != generation) return@launch
                    applyConfig(loaded.config, keepSite, keepClass, keepPage)
                    _hub.update { it.copy(configLoading = false, cleartextConfig = loaded.cleartext) }
                },
                onFailure = { e ->
                    if (e is CancellationException) throw e
                    _hub.update { it.copy(configLoading = false, configError = "刷新失败：" + (e.message ?: "未知错误")) }
                    _browse.update { it.copy(loading = false) }
                },
            )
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
            spider = null
            site = null
            _browse.update { BrowseState(error = "没有可显示的 type 3 资源，请在资源管理里取消隐藏") }
            return
        }
        val conn = current
        viewModelScope.launch(Dispatchers.IO) { store.saveSelectedSiteKey(conn, pick.key) }
        if (keepClass != null && pick.key == preferred && spider != null && site?.key == pick.key) {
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
                spider = null
                _browse.update { BrowseState(error = "没有可显示的资源") }
                _hub.update { it.copy(selectedKey = "", selectedName = "") }
            }
        }
    }

    fun openSite(siteKey: String) {
        siteJob?.cancel()
        listJob?.cancel()
        val gen = generation
        siteJob = viewModelScope.launch {
            _browse.update { BrowseState(siteKey = siteKey, loading = true, error = null) }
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
                val homeJson = withContext(Dispatchers.IO) { sp.homeContent(true) }
                val home = SpiderJson.home(homeJson)
                var list = home.list
                var pagecount = 1
                val firstClass = home.classes.firstOrNull()?.typeId.orEmpty()
                if (list.isEmpty() && firstClass.isNotBlank()) {
                    val page = SpiderJson.page(
                        withContext(Dispatchers.IO) { sp.categoryContent(firstClass, "1", true, HashMap()) },
                    )
                    list = page.list
                    pagecount = page.pagecount.coerceAtLeast(1)
                }
                if (gen != generation) return@launch
                val classes = if (home.classes.isEmpty() && list.isNotEmpty()) {
                    listOf(SpiderClass("", "首页"))
                } else home.classes
                _browse.update {
                    BrowseState(
                        siteKey = s.key,
                        siteName = s.name.ifBlank { s.key },
                        loading = false,
                        classes = classes,
                        selectedClassId = firstClass.ifBlank { classes.firstOrNull()?.typeId.orEmpty() },
                        list = list,
                        page = 1,
                        pagecount = pagecount,
                    )
                }
                _hub.update { it.copy(selectedKey = s.key, selectedName = s.name.ifBlank { s.key }) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpiderTrustRequiredException) {
                if (gen != generation) return@launch
                _trust.update {
                    TrustPending(
                        jarUrl = e.jarUrl,
                        sha256 = e.sha256,
                        previousSha256 = e.previousSha256,
                        cleartext = e.cleartext,
                        siteKey = siteKey,
                    )
                }
                _browse.update {
                    BrowseState(
                        siteKey = siteKey,
                        loading = false,
                        error = "等待确认远程爬虫",
                    )
                }
            } catch (e: Throwable) {
                if (gen != generation) return@launch
                _browse.update { BrowseState(siteKey = siteKey, loading = false, error = e.message ?: "打开失败") }
            }
        }
    }

    fun confirmTrust() {
        val pending = _trust.value ?: return
        loader.trustSpider(pending.jarUrl, pending.sha256)
        _trust.value = null
        val vodId = pending.detailVodId
        when {
            vodId != null -> openDetailFromSite(pending.siteKey, vodId)
            pending.fromSearch -> runSearch(_search.value.query)
            else -> openSite(pending.siteKey)
        }
    }

    fun dismissTrust() {
        val pending = _trust.value
        _trust.value = null
        if (pending?.detailVodId != null) {
            _detail.update { it.copy(loading = false, error = "已取消加载远程爬虫") }
        } else {
            _browse.update { it.copy(error = "已取消加载远程爬虫") }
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
        val sp = spider ?: return
        val typeId = _browse.value.selectedClassId
        listJob?.cancel()
        val gen = generation
        listJob = viewModelScope.launch {
            _browse.update { it.copy(loading = true, error = null) }
            try {
                val json = withContext(Dispatchers.IO) {
                    if (typeId.isBlank()) sp.homeContent(true)
                    else sp.categoryContent(typeId, page.toString(), true, HashMap())
                }
                if (gen != generation) return@launch
                if (typeId.isBlank()) {
                    val home = SpiderJson.home(json)
                    _browse.update { it.copy(loading = false, list = home.list, page = 1, pagecount = 1) }
                } else {
                    val p = SpiderJson.page(json)
                    _browse.update {
                        it.copy(loading = false, list = p.list, page = page, pagecount = p.pagecount.coerceAtLeast(1))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (gen != generation) return@launch
                _browse.update { it.copy(loading = false, error = e.message ?: "加载列表失败") }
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
                                val page = SpiderJson.page(sp.searchContent(q, false, "1"))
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

    fun openDetailFromSite(siteKey: String, vodId: String) {
        detailJob?.cancel()
        val gen = generation
        detailJob = viewModelScope.launch {
            try {
                if (spider == null || site?.key != siteKey) {
                    openSiteAndAwait(siteKey, gen)
                }
                _detail.update { DetailState(loading = true, siteName = site?.name.orEmpty()) }
                val sp = spider ?: throw IllegalStateException("资源未就绪")
                val json = withContext(Dispatchers.IO) { sp.detailContent(listOf(vodId)) }
                val vod = SpiderJson.detail(json) ?: throw IllegalStateException("详情为空")
                if (gen != generation) return@launch
                _detail.update {
                    DetailState(loading = false, vod = vod, selectedFrom = 0, siteName = site?.name.orEmpty())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpiderTrustRequiredException) {
                if (gen != generation) return@launch
                spider = null
                site = null
                _trust.value = TrustPending(
                    jarUrl = e.jarUrl,
                    sha256 = e.sha256,
                    previousSha256 = e.previousSha256,
                    cleartext = e.cleartext,
                    siteKey = siteKey,
                    detailVodId = vodId,
                )
                _detail.update { DetailState(loading = false, error = "等待确认远程爬虫") }
            } catch (e: Throwable) {
                if (gen != generation) return@launch
                _detail.update { DetailState(loading = false, error = e.message ?: "加载详情失败") }
            }
        }
    }

    private suspend fun openSiteAndAwait(siteKey: String, gen: Int) {
        _browse.update { BrowseState(siteKey = siteKey, loading = true, error = null) }
        ensureConfig()
        val cfg = config!!
        val s = cfg.sites.firstOrNull { it.key == siteKey } ?: throw IllegalStateException("找不到站点")
        site = s
        val jar = s.jar.ifBlank { cfg.spider }
        val sp = withContext(Dispatchers.IO) { loader.getOrCreate(s.key, s.api, s.ext, jar) }
        if (gen != generation) return
        spider = sp
        _hub.update { it.copy(selectedKey = s.key, selectedName = s.name.ifBlank { s.key }) }
        withContext(Dispatchers.IO) { store.saveSelectedSiteKey(current, s.key) }
        _browse.update { it.copy(siteKey = s.key, siteName = s.name.ifBlank { s.key }, loading = false) }
    }

    fun openDetail(vodId: String) {
        val sp = spider ?: return
        detailJob?.cancel()
        val gen = generation
        detailJob = viewModelScope.launch {
            _detail.update { DetailState(loading = true, siteName = site?.name.orEmpty()) }
            try {
                val json = withContext(Dispatchers.IO) { sp.detailContent(listOf(vodId)) }
                val vod = SpiderJson.detail(json) ?: throw IllegalStateException("详情为空")
                if (gen != generation) return@launch
                _detail.update {
                    DetailState(loading = false, vod = vod, selectedFrom = 0, siteName = site?.name.orEmpty())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (gen != generation) return@launch
                _detail.update { DetailState(loading = false, error = e.message ?: "加载详情失败") }
            }
        }
    }

    fun selectPlayFrom(index: Int) {
        _detail.update { it.copy(selectedFrom = index) }
    }

    fun resolvePlay(flag: String, episodes: List<SpiderEpisode>, index: Int, title: String) {
        val ep = episodes.getOrNull(index) ?: return
        val sp = spider ?: return
        val parses = config?.parses.orEmpty()
        playJob?.cancel()
        val gen = generation
        playJob = viewModelScope.launch {
            _play.update {
                PlayResolveState(
                    loading = true,
                    title = title,
                    episodes = episodes,
                    episodeIndex = index,
                    flag = flag,
                )
            }
            try {
                val json = withContext(Dispatchers.IO) { sp.playerContent(flag, ep.url, emptyList()) }
                val playInfo = SpiderJson.play(json)
                val resolved = withContext(Dispatchers.IO) { ParseResolver.resolve(playInfo, parses) }
                if (gen != generation) return@launch
                _play.update {
                    PlayResolveState(
                        loading = false,
                        playUrl = resolved.url,
                        headerJson = resolved.headerJson.ifBlank { playInfo.headerJson },
                        title = title,
                        episodes = episodes,
                        episodeIndex = index,
                        flag = flag,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (gen != generation) return@launch
                _play.update {
                    PlayResolveState(
                        loading = false,
                        error = e.message ?: "获取播放地址失败",
                        title = title,
                        episodes = episodes,
                        episodeIndex = index,
                        flag = flag,
                    )
                }
            }
        }
    }

    fun consumePlayUrl() {
        _play.update { it.copy(playUrl = null) }
    }

    override fun onCleared() {
        loader.release()
        super.onCleared()
    }
}
