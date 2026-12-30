package com.account.cavideo.data.engine

import com.account.cavideo.data.model.AppSettings
import com.account.cavideo.data.model.JsonParseConfig
import com.account.cavideo.data.model.PlayerPageInfo
import com.account.cavideo.data.model.SiteEndpoint
import com.account.cavideo.data.model.SiteEndpointType
import com.account.cavideo.data.model.SiteParseType
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.VideoDetail
import com.account.cavideo.data.model.VideoHomeData
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.util.DebugLog
import com.account.cavideo.util.debugPrint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

data class SiteTestResult(
    val ok: Boolean,
    val finalUrl: String = "",
    val statusCode: Int = 0,
    val elapsedMs: Long = 0L,
    val itemCount: Int = 0,
    val summary: String = "",
    val formattedOutput: String = "",
    val error: String? = null,
)

/**
 * 站点源 v2 统一执行器：
 * SiteRequestBuilder -> WebParserHttpClient -> WebParserEngine(html) / JsonApiParser(json|maccms)
 */
object SiteExecutor {

    private const val TAG = "SiteExecutor"

    suspend fun fetchHome(
        source: SiteSource,
        page: Int = 1,
        userAgent: String = AppSettings.DEFAULT_UA,
    ): Result<VideoHomeData> = runCatching {
        val ep = source.endpoint(SiteEndpointType.HOME)
            ?: source.endpoint(SiteEndpointType.CATEGORY)
            ?: error("站点「${source.name}」未配置首页端点")
        val built = SiteRequestBuilder.build(source, ep, page = page, defaultUserAgent = userAgent)
        val fetch = WebParserHttpClient.fetchBuiltRequest(built)
        debugPrint("fetch1")
        debugPrint(fetch)
        val home = when (ep.parse.type) {
            SiteParseType.MACCMS -> JsonApiParser.parseMacCmsHome(fetch.html, source, fetch.finalUrl)
            SiteParseType.JSON -> JsonApiParser.parseCustomHome(
                fetch.html,
                ep.parse.json ?: JsonParseConfig(),
                source,
                fetch.finalUrl,
            )
            SiteParseType.HTML -> parseHtmlHome(fetch.html, fetch.finalUrl, ep, source)
        }
        DebugLog.d(
            TAG,
            "${source.id}.home page=$page url=${fetch.finalUrl} status=${fetch.statusCode} " +
                "elapsed=${fetch.elapsedMs}ms hot=${home.hot.size} cats=${home.categories.size}",
        )
        home
    }.onFailure { e ->
        DebugLog.e(TAG, "${source.id}.home 失败: ${e.message}", e)
    }

    suspend fun fetchCategory(
        source: SiteSource,
        categoryId: String = "",
        overrideUrl: String? = null,
        params: Map<String, String> = emptyMap(),
        page: Int = 1,
        userAgent: String = AppSettings.DEFAULT_UA,
    ): Result<List<VideoItem>> = runCatching {
        val ep = source.endpoint(SiteEndpointType.CATEGORY)
            ?: source.endpoint(SiteEndpointType.HOME)
            ?: error("站点「${source.name}」未配置分类端点")
        val mergedParams = linkedMapOf<String, String>().apply {
            putAll(params)
            if (categoryId.isNotBlank() && !containsKey("type")) put("type", categoryId)
        }
        val built = SiteRequestBuilder.build(
            source = source,
            endpoint = ep,
            params = mergedParams,
            overrideUrl = overrideUrl,
            page = page,
            defaultUserAgent = userAgent,
        )
        val fetch = WebParserHttpClient.fetchBuiltRequest(built)
        val items = parseListResponse(fetch.html, fetch.finalUrl, ep, source)
        DebugLog.d(
            TAG,
            "${source.id}.category page=$page url=${fetch.finalUrl} status=${fetch.statusCode} " +
                "elapsed=${fetch.elapsedMs}ms count=${items.size}",
        )
        items
    }.onFailure { e ->
        DebugLog.e(TAG, "${source.id}.category 失败: ${e.message}", e)
    }


    /**
     * 统一列表请求：搜索 / 分类 / lists 均走此入口。
     * [endpoint] 已解析好的端点；[params] 含 keyword、sort、筛选键等。
     */
    suspend fun fetchConfiguredList(
        source: SiteSource,
        endpoint: SiteEndpoint,
        params: Map<String, String> = emptyMap(),
        overrideUrl: String? = null,
        page: Int = 1,
        userAgent: String = AppSettings.DEFAULT_UA,
        logLabel: String = "list",
    ): Result<List<VideoItem>> = runCatching {
        val built = SiteRequestBuilder.build(
            source = source,
            endpoint = endpoint,
            params = params,
            overrideUrl = overrideUrl,
            page = page,
            defaultUserAgent = userAgent,
        )
        val fetch = WebParserHttpClient.fetchBuiltRequest(built)
        val items = parseListResponse(fetch.html, fetch.finalUrl, endpoint, source)
        debugPrint(items,"parseListResponse")

        DebugLog.d(
            TAG,
            "${source.id}.$logLabel page=$page url=${fetch.finalUrl} status=${fetch.statusCode} " +
                "elapsed=${fetch.elapsedMs}ms count=${items.size}",
        )
        items
    }.onFailure { e ->
        DebugLog.e(TAG, "${source.id}.$logLabel 失败: ${e.message}", e)
    }

    suspend fun search(
        source: SiteSource,
        keyword: String,
        page: Int = 1,
        userAgent: String = AppSettings.DEFAULT_UA,
        params: Map<String, String> = emptyMap(),
        overrideUrl: String? = null,
    ): Result<List<VideoItem>> {
        val ep = source.endpoint(SiteEndpointType.SEARCH)
            ?: return Result.failure(IllegalStateException("站点「${source.name}」未配置搜索端点"))
        val merged = linkedMapOf<String, String>().apply {
            putAll(params)
            if (keyword.isNotBlank()) put("keyword", keyword.trim())
        }
        return fetchConfiguredList(
            source = source,
            endpoint = ep,
            params = merged,
            overrideUrl = overrideUrl,
            page = page,
            userAgent = userAgent,
            logLabel = "search",
        )
    }

    suspend fun fetchDetail(
        source: SiteSource,
        item: VideoItem,
        userAgent: String = AppSettings.DEFAULT_UA,
    ): Result<VideoDetail> = runCatching {
        coroutineScope {
        val extraDeferred = source.endpoint(SiteEndpointType.DETAIL)?.extraRequest?.let { extra ->
            async(Dispatchers.IO) { fetchDetailExtraSources(source, extra, item, userAgent) }
        }
        val ep = source.endpoint(SiteEndpointType.DETAIL)
            ?: error("站点「${source.name}」未配置详情端点")
        val useOverrideUrl = ep.parse.type == SiteParseType.HTML && item.url.isNotBlank()
        val detailId = detailRequestId(item)
        val built = SiteRequestBuilder.build(
            source = source,
            endpoint = ep,
            params = mapOf("id" to detailId, "vod_id" to detailId, "url" to item.url),
            overrideUrl = if (useOverrideUrl) item.url else null,
            defaultUserAgent = userAgent,
        )
        val fetch = WebParserHttpClient.fetchBuiltRequest(built)
        // 详情 HTML/JSON 解析放到后台线程，避免详情返回时占用主线程、卡住进入详情的动画
        val parsedDetail = withContext(Dispatchers.Default) {
            when (ep.parse.type) {
                SiteParseType.MACCMS -> JsonApiParser.parseMacCmsDetail(fetch.html, source, fetch.finalUrl, item)
                SiteParseType.JSON -> JsonApiParser.parseCustomDetail(
                    fetch.html,
                    ep.parse.json ?: JsonParseConfig(),
                    source,
                    fetch.finalUrl,
                    item,
                )
                SiteParseType.HTML -> {
                    val tree = ep.parse.rule ?: error("HTML 详情端点缺少 parse.rule")
                    val records = WebParserEngine.parseHtml(fetch.html, tree, fetch.finalUrl).records
                    val first = records.firstOrNull() ?: emptyMap()
                    RuleMapper.mapRecordToVideoDetail(item, first, source, fetch.finalUrl)
                }
            }
        }
        // 多多影视：站内线路的 token 改写成站内播放页，交给 WebView 提取（不解码）
        val detail = if (DuoduoPlayPages.isDuoduo(source)) {
            withContext(Dispatchers.Default) {
                DuoduoPlayPages.rewriteDetail(parsedDetail, source, fetch.html, detailId)
            }
        } else parsedDetail
        val extraSources = extraDeferred?.await().orEmpty()
        val merged = if (extraSources.isEmpty()) detail else detail.copy(
            sources = detail.sources + extraSources,
            episodes = detail.episodes + extraSources.flatMap { it.episodes },
            playUrl = detail.playUrl.ifBlank { extraSources.firstNotNullOfOrNull { it.episodes.firstOrNull()?.url }.orEmpty() },
        )
        DebugLog.d(
            TAG,
            "${source.id}.detail url=${fetch.finalUrl} status=${fetch.statusCode} " +
                "elapsed=${fetch.elapsedMs}ms sources=${merged.sources.size} extraSources=${extraSources.size}",
        )
        merged
        }
    }.onFailure { e ->
        DebugLog.e(TAG, "${source.id}.detail 失败: ${e.message}", e)
    }

    /**
     * 请求详情附加接口并解析成播放线路。任何失败都返回空列表，不影响主详情。
     * 占位符使用与主详情相同的 id / url；${vod_id} 等同于 ${id}。
     */
    private suspend fun fetchDetailExtraSources(
        source: SiteSource,
        extra: com.account.cavideo.data.model.DetailExtraRequest,
        item: VideoItem,
        userAgent: String,
    ): List<com.account.cavideo.data.model.PlaySource> = try {
        val id = detailRequestId(item)
        val extraEndpoint = SiteEndpoint(
            request = extra.request.copy(accept = extra.request.accept.ifBlank { "json" }),
            parse = com.account.cavideo.data.model.SiteParse(type = SiteParseType.JSON),
        )
        val built = SiteRequestBuilder.build(
            source = source,
            endpoint = extraEndpoint,
            params = mapOf("id" to id, "vod_id" to id, "url" to item.url),
            defaultUserAgent = userAgent,
        )
        val fetch = WebParserHttpClient.fetchBuiltRequest(built)
        if (fetch.statusCode >= 400) {
            DebugLog.d(TAG, "${source.id}.detail extra url=${fetch.finalUrl} status=${fetch.statusCode}，忽略附加线路")
            emptyList()
        } else {
            val sources = withContext(Dispatchers.Default) {
                val parsed = JsonApiParser.parseDetailExtraSources(fetch.html, extra, fetch.finalUrl)
                if (DuoduoPlayPages.isDuoduo(source)) {
                    DuoduoPlayPages.rewriteExtraSources(parsed, source, extra, fetch.html, id)
                } else parsed
            }
            DebugLog.d(TAG, "${source.id}.detail extra url=${fetch.finalUrl} status=${fetch.statusCode} sources=${sources.size}")
            sources
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        DebugLog.d(TAG, "${source.id}.detail 附加请求失败，仅显示主详情线路: ${e.message}")
        emptyList()
    }

    /** 详情请求使用的影片 id：优先列表项 id；id 为空或本身是链接时，从详情地址的 vod_id / id 参数读取 */
    private fun detailRequestId(item: VideoItem): String {
        val rawId = item.id.trim()
        if (rawId.isNotBlank() && !rawId.startsWith("http://") && !rawId.startsWith("https://")) return rawId
        val fromUrl = listOf(item.url, rawId).firstNotNullOfOrNull { candidate ->
            Regex("[?&](?:vod_id|id)=([^&#]+)").find(candidate)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        }
        return fromUrl ?: rawId
    }

    suspend fun fetchPlayerPage(
        source: SiteSource,
        episodeUrl: String,
        userAgent: String = AppSettings.DEFAULT_UA,
    ): Result<PlayerPageInfo> = runCatching {
        val ep = source.endpoint(SiteEndpointType.PLAYER)
            ?: error("站点「${source.name}」未配置播放页端点")
        val built = SiteRequestBuilder.build(
            source = source,
            endpoint = ep,
            params = mapOf("url" to episodeUrl),
            overrideUrl = episodeUrl,
            defaultUserAgent = userAgent,
        )
        val fetch = WebParserHttpClient.fetchBuiltRequest(built)
        // 播放页 HTML 解析放到后台线程，避免播放页返回时占用主线程、卡住详情进入播放页的动画
        val info = withContext(Dispatchers.Default) {
            val tree = ep.parse.rule ?: error("播放页端点缺少 parse.rule")
            val records = WebParserEngine.parseHtml(fetch.html, tree, fetch.finalUrl).records
            RuleMapper.mapRecordToPlayerPage(records.firstOrNull().orEmpty(), fetch.finalUrl)
        }
        DebugLog.d(
            TAG,
            "${source.id}.player url=${fetch.finalUrl} status=${fetch.statusCode} " +
                "elapsed=${fetch.elapsedMs}ms hasPlayUrl=${info.src.isNotBlank()}",
        )
        info
    }.onFailure { e ->
        DebugLog.e(TAG, "${source.id}.player 失败: ${e.message}", e)
    }

    suspend fun fetchUserDetail(
        source: SiteSource,
        profileUrl: String,
        userAgent: String = AppSettings.DEFAULT_UA,
        page: Int = 1,
    ): Result<Pair<String, Map<String, Any?>>> = runCatching {
        val ep = source.endpoint(SiteEndpointType.USER_DETAIL)
            ?: error("站点「${source.name}」未配置演员详情端点")
        val built = SiteRequestBuilder.build(
            source = source,
            endpoint = ep,
            params = mapOf("url" to profileUrl),
            overrideUrl = profileUrl,
            page = page,
            defaultUserAgent = userAgent,
        )
        val fetch = WebParserHttpClient.fetchBuiltRequest(built)
        val tree = ep.parse.rule ?: error("演员详情端点缺少 parse.rule")
        val records = WebParserEngine.parseHtml(fetch.html, tree, fetch.finalUrl).records
        val first = records.firstOrNull() ?: emptyMap()
        DebugLog.d(
            TAG,
            "${source.id}.userDetail url=${fetch.finalUrl} status=${fetch.statusCode} elapsed=${fetch.elapsedMs}ms",
        )
        fetch.finalUrl to first
    }.onFailure { e ->
        DebugLog.e(TAG, "${source.id}.userDetail 失败: ${e.message}", e)
    }

    suspend fun fetchMakerDetail(
        source: SiteSource,
        makerUrl: String,
        userAgent: String = AppSettings.DEFAULT_UA,
        page: Int = 1,
    ): Result<Pair<String, Map<String, Any?>>> = runCatching {
        val ep = source.endpoint(SiteEndpointType.MAKER_DETAIL)
            ?: error("站点「${source.name}」未配置制作商详情规则")
        val built = SiteRequestBuilder.build(
            source = source,
            endpoint = ep,
            params = mapOf("url" to makerUrl),
            overrideUrl = makerUrl,
            page = page,
            defaultUserAgent = userAgent,
        )
        val fetch = WebParserHttpClient.fetchBuiltRequest(built)
        val tree = ep.parse.rule ?: error("制作商详情缺少 parse.rule")
        val records = WebParserEngine.parseHtml(fetch.html, tree, fetch.finalUrl).records
        val first = records.firstOrNull() ?: emptyMap()
        DebugLog.d(
            TAG,
            "${source.id}.makerDetail url=${fetch.finalUrl} status=${fetch.statusCode} elapsed=${fetch.elapsedMs}ms",
        )
        fetch.finalUrl to first
    }.onFailure { e ->
        DebugLog.e(TAG, "${source.id}.makerDetail 失败: ${e.message}", e)
    }

    /** 调试页直接测试任意站点 + 端点 */
    suspend fun testEndpoint(
        source: SiteSource,
        endpointType: SiteEndpointType,
        keyword: String = "",
        page: Int = 1,
        customUrl: String = "",
        userAgent: String = AppSettings.DEFAULT_UA,
    ): SiteTestResult {
        val ep = source.endpoint(endpointType)
            ?: return SiteTestResult(ok = false, error = "站点「${source.name}」未配置 ${endpointType.label} 端点")
        return try {
            val params = linkedMapOf<String, String>()
            if (keyword.isNotBlank()) {
                params["keyword"] = keyword.trim()
                params["id"] = keyword.trim()
                params["type"] = keyword.trim()
            }
            val built = SiteRequestBuilder.build(
                source = source,
                endpoint = ep,
                params = params,
                overrideUrl = customUrl.trim().takeIf { it.isNotBlank() },
                page = page,
                defaultUserAgent = userAgent,
            )
            val fetch = WebParserHttpClient.fetchBuiltRequest(built)
            val (count, summary, outputObj) = when (endpointType) {
                SiteEndpointType.HOME -> {
                    val home = when (ep.parse.type) {
                        SiteParseType.MACCMS -> JsonApiParser.parseMacCmsHome(fetch.html, source, fetch.finalUrl)
                        SiteParseType.JSON -> JsonApiParser.parseCustomHome(
                            fetch.html,
                            ep.parse.json ?: JsonParseConfig(),
                            source,
                            fetch.finalUrl,
                        )
                        SiteParseType.HTML -> parseHtmlHome(fetch.html, fetch.finalUrl, ep, source)
                    }
                    Triple(
                        home.hot.size + home.categories.sumOf { it.works.size },
                        "热门 ${home.hot.size} 条 · 分类 ${home.categories.size} 个 · 筛选 ${home.filters.size} 组",
                        mapOf(
                            "hotCount" to home.hot.size,
                            "hotSample" to home.hot.take(5).map { mapOf("name" to it.name, "url" to it.url, "pic" to it.pic) },
                            "categories" to home.categories.map { mapOf("name" to it.name, "id" to it.id, "url" to it.url, "works" to it.works.size) },
                        ),
                    )
                }
                SiteEndpointType.CATEGORY, SiteEndpointType.SEARCH -> {
                    val items = parseListResponse(fetch.html, fetch.finalUrl, ep, source)
                    Triple(
                        items.size,
                        "共解析 ${items.size} 条视频",
                        items.take(20).map {
                            mapOf("id" to it.id, "name" to it.name, "url" to it.url, "pic" to it.pic, "remark" to it.remark)
                        },
                    )
                }
                SiteEndpointType.DETAIL -> {
                    val detail = when (ep.parse.type) {
                        SiteParseType.MACCMS -> JsonApiParser.parseMacCmsDetail(fetch.html, source, fetch.finalUrl)
                        SiteParseType.JSON -> JsonApiParser.parseCustomDetail(
                            fetch.html,
                            ep.parse.json ?: JsonParseConfig(),
                            source,
                            fetch.finalUrl,
                        )
                        SiteParseType.HTML -> {
                            val tree = ep.parse.rule ?: error("HTML 详情端点缺少 parse.rule")
                            val records = WebParserEngine.parseHtml(fetch.html, tree, fetch.finalUrl).records
                            RuleMapper.mapRecordToVideoDetail(VideoItem(id = "test", name = "", pic = "", url = fetch.finalUrl, sourceRuleId = source.id, sourceRuleName = source.name, groupLabel = source.id), records.firstOrNull().orEmpty(), source, fetch.finalUrl)
                        }
                    }
                    Triple(
                        detail.episodes.size,
                        "线路 ${detail.sources.size} 条 · 选集 ${detail.episodes.size} 集",
                        mapOf(
                            "name" to detail.item.name,
                            "pic" to detail.item.pic,
                            "remark" to detail.item.remark,
                            "playUrl" to detail.playUrl,
                            "sources" to detail.sources.map { s ->
                                mapOf("name" to s.name, "episodes" to s.episodes.take(10).map { mapOf("name" to it.name, "url" to it.url) })
                            },
                            "desc" to detail.item.desc,
                        ),
                    )
                }
                SiteEndpointType.PLAYER -> {
                    val tree = ep.parse.rule ?: error("播放页端点缺少 parse.rule")
                    val records = WebParserEngine.parseHtml(fetch.html, tree, fetch.finalUrl).records
                    val info = RuleMapper.mapRecordToPlayerPage(records.firstOrNull().orEmpty(), fetch.finalUrl)
                    Triple(
                        if (info.src.isNotBlank()) 1 else 0,
                        if (info.src.isNotBlank()) "提取到播放地址" else "未提取到播放地址",
                        mapOf("src" to info.src, "episode" to info.episode, "nextUrl" to info.nextUrl, "sources" to info.sources.size),
                    )
                }
                SiteEndpointType.USER_DETAIL, SiteEndpointType.MAKER_DETAIL -> {
                    val tree = ep.parse.rule ?: error("演员详情端点缺少 parse.rule")
                    val records = WebParserEngine.parseHtml(fetch.html, tree, fetch.finalUrl).records
                    Triple(records.size, "解析 ${records.size} 条记录", records.firstOrNull().orEmpty())
                }
            }
            DebugLog.d(
                TAG,
                "test ${source.id}.${endpointType.key} url=${fetch.finalUrl} status=${fetch.statusCode} elapsed=${fetch.elapsedMs}ms count=$count",
            )
            SiteTestResult(
                ok = true,
                finalUrl = fetch.finalUrl,
                statusCode = fetch.statusCode,
                elapsedMs = fetch.elapsedMs,
                itemCount = count,
                summary = summary,
                formattedOutput = DebugLog.format(outputObj),
            )
        } catch (e: Exception) {
            DebugLog.e(TAG, "test ${source.id}.${endpointType.key} 失败: ${e.message}", e)
            SiteTestResult(ok = false, error = e.message ?: "执行失败")
        }
    }

    private fun parseHtmlHome(
        html: String,
        finalUrl: String,
        ep: SiteEndpoint,
        source: SiteSource,
    ): VideoHomeData {
        val tree = ep.parse.rule ?: error("HTML 首页端点缺少 parse.rule")
        val outcome = WebParserEngine.parseHtml(html, tree, finalUrl)
        val records = outcome.records
        val parsed = VideoHomeParser.parseFromRecords(records, finalUrl, source)
        if (parsed != null) return parsed
        // 兜底：若首页规则解析出的是平铺列表，则作为 hot 展示
        val items = records.mapNotNull { RuleMapper.mapRecordToVideoItem(it, source, finalUrl) }
        return VideoHomeData(
            baseUrl = finalUrl,
            hot = items,
            filters = source.filters,
        )
    }

    private fun parseListResponse(
        body: String,
        finalUrl: String,
        ep: SiteEndpoint,
        source: SiteSource,
    ): List<VideoItem> = when (ep.parse.type) {
        SiteParseType.MACCMS -> JsonApiParser.parseMacCmsList(body, source, finalUrl)
        SiteParseType.JSON -> JsonApiParser.parseCustomList(
            body,
            ep.parse.json ?: JsonParseConfig(),
            source,
            finalUrl,
        )
        SiteParseType.HTML -> {
            val tree = ep.parse.rule ?: error("HTML 列表端点缺少 parse.rule")
            val records = WebParserEngine.parseHtml(body, tree, finalUrl).records
            records.mapNotNull { RuleMapper.mapRecordToVideoItem(it, source, finalUrl) }
        }
    }
}
