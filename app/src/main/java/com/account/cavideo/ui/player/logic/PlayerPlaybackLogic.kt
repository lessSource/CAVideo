package com.account.cavideo.ui.player.logic

import com.account.cavideo.data.engine.RuleMapper
import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.data.model.PreferredPlayerMode
import java.net.URI

/**
 * 播放页支持的播放方式：
 * - [NATIVE]：Media3 ExoPlayer 原生播放（直链 m3u8/mp4 等）
 * - [WEB_EXTRACT]：提取网页中的主播放标签（<video> / <iframe> / 播放器容器）纯净播放
 * - [WEB_FULL]：展示完整原始网页
 */
enum class PlaybackMode(val label: String, val shortLabel: String) {
    NATIVE("原生播放", "原生"),
    WEB_EXTRACT("提取播放标签", "提取标签"),
    WEB_FULL("完整网页", "完整网页"),
}


data class EpisodeNavigationTarget(
    val url: String,
    val episodeName: String = "",
    val episodeIndex: Int = -1,
    val directSrc: String = "",
    val metadataPageUrl: String = "",
)

object PlayerPlaybackLogic {

    /**
     * 根据播放地址与用户偏好决定初始播放模式：
     * - 直链（m3u8 / mp4 等）在 AUTO/NATIVE 模式下默认直接原生播放；
     * - 网页地址默认走「提取播放标签」模式，直接聚焦网页播放器。
     */
    fun decideInitialMode(
        playUrl: String,
        preferred: PreferredPlayerMode,
    ): PlaybackMode {
        val direct = RuleMapper.isDirectMediaUrl(playUrl)
        return when (preferred) {
            PreferredPlayerMode.NATIVE -> PlaybackMode.NATIVE
            PreferredPlayerMode.WEBVIEW -> PlaybackMode.WEB_EXTRACT
            PreferredPlayerMode.AUTO -> if (direct) PlaybackMode.NATIVE else PlaybackMode.WEB_EXTRACT
        }
    }

    /**
     * 根据目标播放模式挑选合适的地址：
     * - 原生模式：优先直链 playUrl -> 原 playUrl / pageUrl
     * - 网页模式（提取标签 / 完整网页）：优先原始播放页 pageUrl（非直链） -> 非直链 playUrl -> 影片原页 fallbackVideoUrl
     */
    fun resolveUrlForMode(
        mode: PlaybackMode,
        playUrl: String,
        pageUrl: String,
        fallbackVideoUrl: String = "",
    ): String {
        val cleanPlay = playUrl.trim()
        val cleanPage = pageUrl.trim()
        val cleanFallback = fallbackVideoUrl.trim()
        return when (mode) {
            PlaybackMode.NATIVE -> {
                when {
                    cleanPlay.isNotBlank() && RuleMapper.isDirectMediaUrl(cleanPlay) -> cleanPlay
                    cleanPlay.isNotBlank() -> cleanPlay
                    cleanPage.isNotBlank() -> cleanPage
                    else -> cleanFallback
                }
            }
            PlaybackMode.WEB_EXTRACT, PlaybackMode.WEB_FULL -> {
                when {
                    cleanPage.isNotBlank() && !RuleMapper.isDirectMediaUrl(cleanPage) -> cleanPage
                    cleanPlay.isNotBlank() && !RuleMapper.isDirectMediaUrl(cleanPlay) -> cleanPlay
                    cleanFallback.isNotBlank() && !RuleMapper.isDirectMediaUrl(cleanFallback) -> cleanFallback
                    cleanPage.isNotBlank() -> cleanPage
                    cleanPlay.isNotBlank() -> cleanPlay
                    else -> cleanFallback
                }
            }
        }
    }

    /**
     * 格式化播放页顶部/控制栏状态说明，避免重复分隔符。
     */
    fun buildStatusText(
        episodeName: String,
        mode: PlaybackMode,
        isResolvingPlayerPage: Boolean,
        extractDetail: String? = null,
    ): String {
        val parts = mutableListOf<String>()
        val ep = episodeName.trim().ifBlank { "正片" }
        parts.add(ep)
        if (isResolvingPlayerPage) {
            parts.add("正在解析播放页")
        }
        val modePart = when (mode) {
            PlaybackMode.NATIVE -> "原生播放"
            PlaybackMode.WEB_EXTRACT -> {
                val detail = extractDetail?.trim().orEmpty()
                if (detail.isNotBlank()) detail else "网页标签提取"
            }
            PlaybackMode.WEB_FULL -> "完整网页"
        }
        parts.add(modePart)
        return parts.joinToString(" · ")
    }

private val blockedAdHosts = setOf(
        // Global ad / popunder / tracking networks
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "adservice.google.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.net",
        "taboola.com",
        "outbrain.com",
        "adsterra.com",
        "highperformanceformat.com",
        "hilltopads.net",
        "clickadu.com",
        "monetag.com",
        "admaven.com",
        "mgid.com",
        "revcontent.com",
        "criteo.com",
        "adnxs.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "scorecardresearch.com",
        "quantserve.com",
        "zedo.com",
        "yieldmo.com",
        "smartadserver.com",
        "bidswitch.net",
        "adsrvr.org",
        "casalemedia.com",
        "indexww.com",
        // Common Chinese video-site ad / union / stats / hijack networks
        "pos.baidu.com",
        "cpro.baidu.com",
        "hm.baidu.com",
        "eclick.baidu.com",
        "dup.baidustatic.com",
        "cbjs.baidu.com",
        "union.baidu.com",
        "cnzz.com",
        "umeng.com",
        "51.la",
        "tanx.com",
        "alimama.cn",
        "mmstat.com",
        "gdt.qq.com",
        "e.qq.com",
        "qzs.qq.com",
        "beacon.qq.com",
        "pangolin-sdk-toutiao.com",
        "pangle.io",
        "adukwai.com",
        "e.kuaishou.com",
        "miaozhen.com",
        "admaster.com.cn",
        "mediav.com",
        "360yield.com",
        "qhupdate.com",
        "lu.sogou.com",
        "inte.sogou.com",
        "theta.sogoucdn.com",
        "openinstall.io",
        "shareinstall.com",
    )

    private val adHostLabelPrefixRegex = Regex(
        "^(ads?|adx|adserver|adservice|pop|popup|popunder|track|tracker|analytics|stats?|tj|union|cpc|cpm|banner|guanggao|tuiguang)[0-9_-]*\\.",
        RegexOption.IGNORE_CASE,
    )

    private val adPathPatternRegex = Regex(
        "(/d/c\\.js(\\?|$)|" +
            "(^|[/._-])(popunder|popup|popads|adserver|adservice|advert|advertis|guanggao|tuiguang|couplet|duilian|floatad|bannerad|mac_ad|ec_ad|myad|gg_ad|ad_js|ads_js)([/._-]|$)|" +
            "/(ads?|adv|adx|gg)/[^?#]*\\.(js|gif|jpg|jpeg|png|webp|html|php)(\\?|$)|" +
            "/(ad|ads|adv|gg|pop|popup|float|couplet|duilian|banner|tuiguang|guanggao)[0-9_-]*\\.(js|html|php)(\\?|$)|" +
            "\\.apk(\\?|$))",
        RegexOption.IGNORE_CASE,
    )

    private val blockedNonHttpSchemes = setOf(
        "intent", "market", "tbopen", "taobao", "alipays", "alipay",
        "weixin", "wechat", "mqqwpa", "mqqapi", "pinduoduo",
        "openapp.jdmobile", "jdmobile", "snssdk", "aweme", "kwai",
        "bilibili", "baiduboxapp", "ucbrowser", "qqbrowser",
        "tel", "sms", "mailto", "apk", "itms-apps",
    )

    private val multiPartTlds = setOf(
        "com.cn", "net.cn", "org.cn", "gov.cn", "edu.cn",
        "co.uk", "org.uk", "co.jp", "com.hk", "com.tw", "com.sg",
    )



    /**
     * 判断某个子资源/页面请求是否属于广告、弹窗脚本、统计劫持或静默 APK 下载。
     * 绝不拦截音视频直链（m3u8/mp4/ts/flv 等）。
     */
    fun isBlockedAdRequest(url: String, pageUrl: String = ""): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        val lower = trimmed.lowercase()
        if (lower.startsWith("about:") || lower.startsWith("data:") || lower.startsWith("blob:")) {
            return false
        }
        if (RuleMapper.isDirectMediaUrl(trimmed)) return false

        val uri = runCatching { URI(trimmed) }.getOrNull()
        val scheme = uri?.scheme?.lowercase().orEmpty()
        if (scheme.isNotBlank() && scheme != "http" && scheme != "https") {
            return true
        }
        val host = uri?.host?.lowercase().orEmpty()
        if (host.isNotBlank()) {
            if (blockedAdHosts.any { adHost -> host == adHost || host.endsWith(".$adHost") }) {
                return true
            }
            if (adHostLabelPrefixRegex.containsMatchIn(host)) {
                return true
            }
        }
        val pathAndQuery = buildString {
            append(uri?.rawPath.orEmpty())
            uri?.rawQuery?.takeIf { it.isNotBlank() }?.let {
                append('?')
                append(it)
            }
        }.ifBlank { trimmed }

        return adPathPatternRegex.containsMatchIn(pathAndQuery)
    }

    /**
     * 为被拦截的广告请求构造空响应 MIME 类型，避免部分广告加载器触发错误回退弹窗。
     */
    fun emptyResponseMimeTypeForUrl(url: String): String {
        val path = runCatching { URI(url.trim()).rawPath.orEmpty().lowercase() }
            .getOrDefault(url.trim().substringBefore('?').lowercase())
        return when {
            path.endsWith(".js") -> "application/javascript"
            path.endsWith(".css") -> "text/css"
            path.endsWith(".html") || path.endsWith(".htm") -> "text/html"
            else -> "text/plain"
        }
    }

    /** 同域中转 / 外跳链接常见路径（如 /go/、/out/、/jump/、/redirect/）。 */
    private val redirectGatewayPathRegex = Regex(
        "(^|/)(go|out|jump|redirect|redir|link|tz|tiaozhuan|goto|away|leave)(/|\\.|$)",
        RegexOption.IGNORE_CASE,
    )

    private fun schemeOf(url: String): String {
        val idx = url.indexOf(':')
        if (idx <= 0) return ""
        val s = url.substring(0, idx).lowercase()
        return if (s.all { it.isLetterOrDigit() || it == '+' || it == '-' || it == '.' }) s else ""
    }

    private data class PageKey(val host: String, val port: Int, val path: String, val query: String)

    private fun pageKeyOf(url: String): PageKey? {
        val trimmed = url.trim().substringBefore('#')
        if (trimmed.isBlank()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        val port = when {
            uri.port > 0 -> uri.port
            scheme == "https" -> 443
            else -> 80
        }
        val path = (uri.rawPath ?: "").trimEnd('/').ifEmpty { "/" }
        return PageKey(host, port, path.lowercase(), uri.rawQuery.orEmpty())
    }

    /**
     * 判断两个地址是否为「同一个播放页」：忽略 http/https 差异、www. 前缀、末尾 /、#fragment 与大小写路径。
     */
    fun isSamePlaybackPage(a: String, b: String): Boolean {
        val ka = pageKeyOf(a) ?: return false
        val kb = pageKeyOf(b) ?: return false
        return ka.host == kb.host && ka.path == kb.path && ka.query == kb.query
    }

    /**
     * 「提取播放标签」模式主框架导航锁：
     * - 选集/换源都由原生列表主动调用 webView.loadUrl() 完成，loadUrl 不会触发 shouldOverrideUrlLoading；
     *   因此主框架里出现的任何导航都只可能是页面脚本、点击劫持、<meta refresh> 或站点重定向。
     * - 只放行：与 App 主动加载的播放页相同的地址（含 http->https、www、末尾 / 差异）、
     *   以及页面尚未加载完成前、非手势、非广告/中转路径的有限次（默认 3 次）首次落地重定向。
     * - 其余主框架跳转（尤其是带手势的点击跳转、加载完成后的任何跳转、同域 /go/ 等中转链接）一律拦截。
     */
    fun shouldBlockMainFrameNavigation(
        targetUrl: String,
        requestedPageUrl: String,
        hasGesture: Boolean,
        pageSettled: Boolean,
        redirectsSoFar: Int,
        maxInitialRedirects: Int = 3,
    ): Boolean {
        val target = targetUrl.trim()
        if (target.isBlank() || target.equals("about:blank", ignoreCase = true)) return false
        val scheme = schemeOf(target)
        if (scheme.isNotBlank() && scheme != "http" && scheme != "https") return true
        if (isSamePlaybackPage(target, requestedPageUrl)) return false
        if (hasGesture) return true
        if (pageSettled) return true
        if (redirectsSoFar >= maxInitialRedirects) return true
        if (isBlockedAdRequest(target, requestedPageUrl)) return true
        if (RuleMapper.isDirectMediaUrl(target)) return true
        val path = runCatching { URI(target).rawPath.orEmpty() }.getOrDefault("")
        if (redirectGatewayPathRegex.containsMatchIn(path)) return true
        return false
    }

    /**
     * 决定 WebView 是否应拦截一次导航跳转（shouldOverrideUrlLoading）：
     * - 始终拦截非 http/https 唤起外链（intent://、taobao://、alipays://、market:// 等）与广告/APK 链接；
     * - 「提取播放标签」模式下：主框架交给 [shouldBlockMainFrameNavigation] 导航锁；
     *   非主框架（<iframe>）拦截所有带手势的点击跳转，避免点到播放器里的透明广告遮罩后 iframe 被换成广告页。
     * - 「完整网页」模式下仅拦截外部 App 唤起与广告链接，其余正常放行。
     */
    fun shouldBlockNavigation(
        targetUrl: String,
        currentPageUrl: String,
        extractPlayerTag: Boolean,
        isForMainFrame: Boolean,
        hasGesture: Boolean = false,
        pageSettled: Boolean = false,
        redirectsSoFar: Int = 0,
    ): Boolean {
        val trimmed = targetUrl.trim()
        if (trimmed.isBlank()) return false
        val lower = trimmed.lowercase()
        if (lower == "about:blank") return false

        val scheme = schemeOf(trimmed)
        if (scheme.isNotBlank() && scheme != "http" && scheme != "https") {
            return scheme in blockedNonHttpSchemes || scheme != "blob"
        }

        if (extractPlayerTag && isForMainFrame) {
            return shouldBlockMainFrameNavigation(
                targetUrl = trimmed,
                requestedPageUrl = currentPageUrl,
                hasGesture = hasGesture,
                pageSettled = pageSettled,
                redirectsSoFar = redirectsSoFar,
            )
        }

        if (isBlockedAdRequest(trimmed, currentPageUrl)) return true
        if (extractPlayerTag && !isForMainFrame && hasGesture && !RuleMapper.isDirectMediaUrl(trimmed)) return true
        return false
    }

    // ---------------------------------------------------------------------
    // assets/player.js 调用入口
    // 网页提取 / 防弹窗 / 去广告脚本已抽离到 app/src/main/assets/player.js，
    // 这里只生成调用 window.__caPlayer.* 的短脚本，便于在 assets/player.js 中直接调试修改。
    // ---------------------------------------------------------------------

    /** assets 中网页播放器脚本的文件名。 */
    const val PLAYER_JS_ASSET = "player.js"

    private fun callPlayerJs(method: String): String =
        "(function(){try{if(window.__caPlayer&&typeof window.__caPlayer.$method==='function'){return window.__caPlayer.$method();}}catch(e){}return 'no-player-js';})();"

    /** 尽早安装防弹窗 / 防内部跳转护盾（需先注入 assets/player.js）。 */
    fun buildAntiPopupShieldScript(): String = callPlayerJs("applyShield")

    /** 进入「提取播放标签」纯净模式（需先注入 assets/player.js）。 */
    fun buildPlayerTagExtractScript(): String = callPlayerJs("extract")

    /** 监听页面及同域 iframe 里的 video 事件，并通过 CAPlayerBridge 回传原生。 */
    fun buildWatchVideoEventsScript(): String = callPlayerJs("watchVideoEvents")

    /** 退出纯净模式（需先注入 assets/player.js）；配合 WebView.reload() 完整还原。 */
    fun buildRestoreFullPageScript(): String = callPlayerJs("restore")

    /**
     * 销毁 WebView 前主动停止页面内所有音视频元素，防止残留音频。
     */
    fun buildStopMediaScript(): String = """
        (function() {
          try {
            if (window.__caPlayer && typeof window.__caPlayer.stopMedia === 'function') {
              window.__caPlayer.stopMedia();
            }
          } catch (_) {}
          try {
            var stopIn = function(doc) {
              if (!doc) return;
              var list = doc.querySelectorAll('video, audio');
              for (var i = 0; i < list.length; i++) {
                try {
                  list[i].pause();
                  list[i].muted = true;
                  list[i].removeAttribute('src');
                  list[i].load();
                } catch (_) {}
              }
            };
            stopIn(document);
            var frames = document.querySelectorAll('iframe');
            for (var j = 0; j < frames.length; j++) {
              try { stopIn(frames[j].contentDocument); } catch (_) {}
              try { frames[j].src = 'about:blank'; } catch (_) {}
            }
          } catch (_) {}
        })();
    """.trimIndent()

    /**
     * 归一化剧集链接，消除 http/https、大小写域名、末尾斜杠与 #fragment 差异，便于准确反查当前集。
     */
    fun normalizeEpisodeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val noHash = trimmed.substringBefore('#').trim()
        val duoduoFragment = duoduoEpisodeFragment(trimmed)
        return runCatching {
            val uri = URI(noHash)
            val host = uri.host?.lowercase().orEmpty()
            val port = if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            val path = (uri.rawPath ?: "").trimEnd('/').ifEmpty { "/" }
            val query = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?${it}" }.orEmpty()
            if (host.isNotBlank()) {
                "${host}${port}${path}${query}$duoduoFragment"
            } else {
                noHash.trimEnd('/').lowercase() + duoduoFragment
            }
        }.getOrElse {
            noHash.trimEnd('/').lowercase() + duoduoFragment
        }
    }

    /**
     * 多多影视站内播放页各集只差 #sid=...&nid=... 片段，归一化时保留该片段，避免不同集被当成同一集。
     * 其他地址仍忽略 #fragment。
     */
    private fun duoduoEpisodeFragment(trimmed: String): String {
        val fragment = trimmed.substringAfter('#', "").trim()
        return if (fragment.startsWith("sid=") && fragment.contains("nid=")) "#$fragment" else ""
    }

    private fun extractUrlPath(raw: String): String {
        val full = raw.trim()
        val trimmed = full.substringBefore('#')
        if (trimmed.isBlank()) return ""
        val duoduoFragment = duoduoEpisodeFragment(full)
        return runCatching {
            val uri = URI(trimmed)
            val path = (uri.rawPath ?: "").trimEnd('/')
            val query = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?${it}" }.orEmpty()
            if (path.isNotBlank()) "${path}${query}".lowercase() + duoduoFragment else ""
        }.getOrDefault("")
    }

    private fun normalizeEpisodeName(raw: String): String {
        return raw.trim().replace(Regex("\\s+"), "").lowercase()
    }

    /**
     * 在剧集列表中精准反查当前播放集的唯一索引：
     * 优先级：精确 URL 匹配 -> 归一化 URL 匹配 -> 同路径后缀匹配 -> 集名匹配 -> 合法的 previousIndex。
     * 绝不在未匹配时强行回退为 0。
     */
    fun resolveCurrentEpisodeIndex(
        episodes: List<EpisodeItem>,
        pageUrl: String,
        playUrl: String = "",
        infoUrl: String = "",
        episodeName: String = "",
        previousIndex: Int = -1,
    ): Int {
        if (episodes.isEmpty()) return -1
        val candidateUrls = listOf(pageUrl, infoUrl, playUrl)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        // 1. 精确 URL 匹配
        for (url in candidateUrls) {
            val idx = episodes.indexOfFirst { it.url.trim() == url }
            if (idx >= 0) return idx
        }

        // 2. 归一化 URL 匹配（忽略 http/https、末尾 /、#fragment）
        val normalizedCandidates = candidateUrls.map { normalizeEpisodeUrl(it) }.filter { it.isNotBlank() }
        for (norm in normalizedCandidates) {
            val idx = episodes.indexOfFirst { it.url.isNotBlank() && normalizeEpisodeUrl(it.url) == norm }
            if (idx >= 0) return idx
        }

        // 3. 路径后缀匹配（处理不同镜像域名）
        val pathCandidates = candidateUrls.map { extractUrlPath(it) }.filter { it.length > 1 }
        for (path in pathCandidates) {
            val idx = episodes.indexOfFirst { it.url.isNotBlank() && extractUrlPath(it.url) == path }
            if (idx >= 0) return idx
        }

        // 4. 集名匹配（优先保留原线路）
        val normName = normalizeEpisodeName(episodeName)
        if (normName.isNotBlank()) {
            val prevLine = episodes.getOrNull(previousIndex)?.lineName.orEmpty()
            if (prevLine.isNotBlank()) {
                val sameLineIdx = episodes.indexOfFirst {
                    it.lineName == prevLine && normalizeEpisodeName(it.name) == normName
                }
                if (sameLineIdx >= 0) return sameLineIdx
            }
            val anyIdx = episodes.indexOfFirst { normalizeEpisodeName(it.name) == normName }
            if (anyIdx >= 0) return anyIdx
        }

        // 5. 保留原有合法索引，不强行重置为 0
        return if (previousIndex in episodes.indices) previousIndex else -1
    }

    /**
     * 在多播放源列表中定位唯一的高亮播放源与集索引 Pair(sourceIndex, episodeIndexInSource)。
     * 匹配不到时返回 Pair(0, -1)，保证绝不会同时高亮第 1 集和当前集。
     */
    fun resolveActiveSourceAndEpisode(
        sources: List<PlaySource>,
        currentUrl: String,
        currentEpisodeName: String = "",
        flatEpisodes: List<EpisodeItem> = emptyList(),
        currentFlatIndex: Int = -1,
    ): Pair<Int, Int> {
        if (sources.isEmpty()) return -1 to -1

        val flatCurrent = flatEpisodes.getOrNull(currentFlatIndex)
        val urlsToCheck = listOf(currentUrl, flatCurrent?.url.orEmpty())
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        // 1. 精确 URL 匹配
        for (url in urlsToCheck) {
            sources.forEachIndexed { sIdx, src ->
                val eIdx = src.episodes.indexOfFirst { it.url.trim() == url }
                if (eIdx >= 0) return sIdx to eIdx
            }
        }

        // 2. 归一化 URL 匹配
        val normUrls = urlsToCheck.map { normalizeEpisodeUrl(it) }.filter { it.isNotBlank() }
        for (norm in normUrls) {
            sources.forEachIndexed { sIdx, src ->
                val eIdx = src.episodes.indexOfFirst { it.url.isNotBlank() && normalizeEpisodeUrl(it.url) == norm }
                if (eIdx >= 0) return sIdx to eIdx
            }
        }

        // 3. 路径后缀匹配
        val paths = urlsToCheck.map { extractUrlPath(it) }.filter { it.length > 1 }
        for (path in paths) {
            sources.forEachIndexed { sIdx, src ->
                val eIdx = src.episodes.indexOfFirst { it.url.isNotBlank() && extractUrlPath(it.url) == path }
                if (eIdx >= 0) return sIdx to eIdx
            }
        }

        // 4. 集名匹配（优先同线路）
        val normName = normalizeEpisodeName(currentEpisodeName.ifBlank { flatCurrent?.name.orEmpty() })
        if (normName.isNotBlank()) {
            val preferredLine = flatCurrent?.lineName.orEmpty()
            if (preferredLine.isNotBlank()) {
                val sIdx = sources.indexOfFirst { it.name == preferredLine }
                if (sIdx >= 0) {
                    val eIdx = sources[sIdx].episodes.indexOfFirst { normalizeEpisodeName(it.name) == normName }
                    if (eIdx >= 0) return sIdx to eIdx
                }
            }
            sources.forEachIndexed { sIdx, src ->
                val eIdx = src.episodes.indexOfFirst { normalizeEpisodeName(it.name) == normName }
                if (eIdx >= 0) return sIdx to eIdx
            }
        }

        return 0 to -1
    }

    /**
     * 计算「下一集」跳转目标：
     * 优先基于真实定位到的当前集索引跳到同线路下一集；或若 nextUrl 命中列表则精准对齐其索引。
     */
    fun resolveNextEpisodeTarget(
        episodes: List<EpisodeItem>,
        currentIndex: Int,
        pageUrl: String = "",
        playUrl: String = "",
        episodeName: String = "",
        nextUrl: String = "",
        nextSrc: String = "",
    ): EpisodeNavigationTarget? {
        val effectiveIdx = resolveCurrentEpisodeIndex(
            episodes = episodes,
            pageUrl = pageUrl,
            playUrl = playUrl,
            episodeName = episodeName,
            previousIndex = currentIndex,
        )

        val cleanNextUrl = nextUrl.trim()
        val cleanNextSrc = nextSrc.trim()

        // 1. 若播放页给出 nextUrl 且在剧集列表中，直接对齐该集索引
        if (cleanNextUrl.isNotBlank() && episodes.isNotEmpty()) {
            val nextMatched = resolveCurrentEpisodeIndex(
                episodes = episodes,
                pageUrl = cleanNextUrl,
            )
            if (nextMatched >= 0 && nextMatched != effectiveIdx) {
                val ep = episodes[nextMatched]
                return EpisodeNavigationTarget(
                    url = ep.url,
                    episodeName = ep.name,
                    episodeIndex = nextMatched,
                )
            }
        }

        // 2. 基于真实当前集索引跳到同线路的下一集
        if (effectiveIdx >= 0 && effectiveIdx + 1 <= episodes.lastIndex) {
            val curEp = episodes[effectiveIdx]
            val nextEp = episodes[effectiveIdx + 1]
            if (curEp.lineName.isBlank() || nextEp.lineName.isBlank() || curEp.lineName == nextEp.lineName) {
                return EpisodeNavigationTarget(
                    url = nextEp.url,
                    episodeName = nextEp.name,
                    episodeIndex = effectiveIdx + 1,
                )
            }
        }

        // 3. 回退到播放页解析出的 nextSrc / nextUrl
        if (cleanNextSrc.isNotBlank() && RuleMapper.isDirectMediaUrl(cleanNextSrc)) {
            return EpisodeNavigationTarget(
                url = cleanNextUrl.ifBlank { cleanNextSrc },
                directSrc = cleanNextSrc,
                metadataPageUrl = cleanNextUrl,
            )
        }
        val fallback = cleanNextUrl.ifBlank { cleanNextSrc }
        return if (fallback.isNotBlank()) EpisodeNavigationTarget(url = fallback) else null
    }

    /**
     * 计算「上一集」跳转目标：优先同线路上一集或对齐 preUrl 对应的真实索引。
     */
    fun resolvePreviousEpisodeTarget(
        episodes: List<EpisodeItem>,
        currentIndex: Int,
        pageUrl: String = "",
        playUrl: String = "",
        episodeName: String = "",
        preUrl: String = "",
    ): EpisodeNavigationTarget? {
        val effectiveIdx = resolveCurrentEpisodeIndex(
            episodes = episodes,
            pageUrl = pageUrl,
            playUrl = playUrl,
            episodeName = episodeName,
            previousIndex = currentIndex,
        )

        val cleanPreUrl = preUrl.trim()
        if (cleanPreUrl.isNotBlank() && episodes.isNotEmpty()) {
            val preMatched = resolveCurrentEpisodeIndex(
                episodes = episodes,
                pageUrl = cleanPreUrl,
            )
            if (preMatched >= 0 && preMatched != effectiveIdx) {
                val ep = episodes[preMatched]
                return EpisodeNavigationTarget(
                    url = ep.url,
                    episodeName = ep.name,
                    episodeIndex = preMatched,
                )
            }
        }

        if (effectiveIdx > 0 && effectiveIdx <= episodes.lastIndex) {
            val curEp = episodes[effectiveIdx]
            val prevEp = episodes[effectiveIdx - 1]
            if (curEp.lineName.isBlank() || prevEp.lineName.isBlank() || curEp.lineName == prevEp.lineName) {
                return EpisodeNavigationTarget(
                    url = prevEp.url,
                    episodeName = prevEp.name,
                    episodeIndex = effectiveIdx - 1,
                )
            }
        }

        return if (cleanPreUrl.isNotBlank()) EpisodeNavigationTarget(url = cleanPreUrl) else null
    }

    fun formatPlaybackTime(positionMs: Long): String {
        if (positionMs <= 0L) return "0:00"
        val totalSec = positionMs / 1000L
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    fun cyclePlaybackSpeed(current: Float): Float {
        val speeds = floatArrayOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val idx = speeds.indexOfFirst { kotlin.math.abs(it - current) < 0.01f }
        return if (idx < 0) 1.0f else speeds[(idx + 1) % speeds.size]
    }

    fun buildEpisodeProgressLabel(total: Int, currentIndex: Int): String {
        if (total <= 0) return "暂无剧集"
        return if (currentIndex in 0 until total) {
            "共 " + total + " 集 · 当前第 " + (currentIndex + 1) + " 集"
        } else {
            "共 " + total + " 集"
        }
    }
}

