package com.account.cavideo.ui.player

import com.account.cavideo.data.engine.RuleMapper
import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.data.model.PreferredPlayerMode
import java.net.URI

/**
 * 播放页支持的播放方式：
 * - [NATIVE]：Media3 ExoPlayer 原生播放（直链 m3u8/mp4 等）
 * - [WEB_EXTRACT]：提取网页中的主播放标签（<video> / <iframe> / 播放器容器）纯净播放
 * - [WEB_FULL]：展示完整原始网页（同时保留直链嗅探）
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
     * - 原生模式：优先直链 playUrl -> 嗅探到的直链 -> 原 playUrl / pageUrl
     * - 网页模式（提取标签 / 完整网页）：优先原始播放页 pageUrl（非直链） -> 非直链 playUrl -> 影片原页 fallbackVideoUrl
     */
    fun resolveUrlForMode(
        mode: PlaybackMode,
        playUrl: String,
        pageUrl: String,
        fallbackVideoUrl: String = "",
        sniffedDirectUrl: String? = null,
    ): String {
        val cleanPlay = playUrl.trim()
        val cleanPage = pageUrl.trim()
        val cleanFallback = fallbackVideoUrl.trim()
        val cleanSniffed = sniffedDirectUrl?.trim().orEmpty()

        return when (mode) {
            PlaybackMode.NATIVE -> {
                when {
                    cleanPlay.isNotBlank() && RuleMapper.isDirectMediaUrl(cleanPlay) -> cleanPlay
                    cleanSniffed.isNotBlank() -> cleanSniffed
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
            PlaybackMode.WEB_FULL -> "完整网页 + 嗅探"
        }
        parts.add(modePart)
        return parts.joinToString(" · ")
    }

    /**
     * 注入到 WebView 的「提取主播放标签」脚本：
     * 定位主 <video>、播放器 <iframe> 或常见播放器容器，隐藏页面其他无关元素并全屏铺满播放区域。
     * 动态渲染的播放器会通过短周期重试与 MutationObserver 自动捕获。
     */
    fun buildPlayerTagExtractScript(): String = """
        (function() {
          if (window.__caPlayerExtractorRunning) {
            if (typeof window.__caRunExtract === 'function') window.__caRunExtract();
            return;
          }
          window.__caPlayerExtractorRunning = true;
          window.__caPlayerPureMode = true;

          var STYLE_ID = 'ca-player-extract-style';
          var AD_RE = /(googleads|doubleclick|googlesyndication|adservice|pos\.baidu|cnzz|umeng|analytics|taboola|outbrain|popads|exoclick|juicyads)/i;
          var PLAYER_HINT_RE = /(player|video|embed|m3u8|hls|dplayer|ckplayer|artplayer|xgplayer|jwplayer|aliplayer|play|stream)/i;

          function report(status, detail) {
            try {
              if (window.CAPlayerBridge && typeof window.CAPlayerBridge.onExtractStatus === 'function') {
                window.CAPlayerBridge.onExtractStatus(String(status), String(detail || ''));
              }
            } catch (_) {}
          }

          function areaOf(el) {
            try {
              var r = el.getBoundingClientRect();
              return Math.max(0, r.width) * Math.max(0, r.height);
            } catch (_) {
              return 0;
            }
          }

          function findBestTarget() {
            var videos = Array.prototype.slice.call(document.querySelectorAll('video'));
            var bestVideo = null;
            var bestVideoScore = -1;
            for (var i = 0; i < videos.length; i++) {
              var v = videos[i];
              var hasSrc = !!(v.currentSrc || v.src || v.querySelector('source[src]'));
              var score = areaOf(v) + (hasSrc ? 100000 : 0);
              if (score > bestVideoScore) {
                bestVideoScore = score;
                bestVideo = v;
              }
            }
            if (bestVideo && bestVideoScore > 0) {
              return { el: bestVideo, kind: 'video', desc: '纯净 <video> 全屏' };
            }

            var iframes = Array.prototype.slice.call(document.querySelectorAll('iframe'));
            var bestIframe = null;
            var bestIframeScore = -1;
            for (var j = 0; j < iframes.length; j++) {
              var f = iframes[j];
              var src = (f.getAttribute('src') || f.getAttribute('data-src') || '').trim();
              if (!src || src === 'about:blank' || AD_RE.test(src)) continue;
              var rect = f.getBoundingClientRect();
              if (rect.width < 120 || rect.height < 80) continue;
              var hintBoost = (PLAYER_HINT_RE.test(src) || PLAYER_HINT_RE.test(f.id || '') || PLAYER_HINT_RE.test(f.className || '')) ? 120000 : 0;
              var fScore = rect.width * rect.height + hintBoost;
              if (fScore > bestIframeScore) {
                bestIframeScore = fScore;
                bestIframe = f;
              }
            }
            if (bestIframe) {
              return { el: bestIframe, kind: 'iframe', desc: '纯净 <iframe> 全屏' };
            }

            var containers = document.querySelectorAll('#player, #playbox, .dplayer, .artplayer-app, .xgplayer, .video-js, .player-box, [id*="player"], [class*="player"]');
            var bestBox = null;
            var bestBoxArea = 0;
            for (var k = 0; k < containers.length; k++) {
              var c = containers[k];
              if (c === document.body || c === document.documentElement) continue;
              if (!c.querySelector('video, iframe, object, embed')) continue;
              var a = areaOf(c);
              if (a > bestBoxArea) {
                bestBoxArea = a;
                bestBox = c;
              }
            }
            if (bestBox) {
              return { el: bestBox, kind: (bestBox.tagName && bestBox.tagName.toLowerCase() === 'video') ? 'video' : 'iframe', desc: '纯净播放标签全屏' };
            }
            return null;
          }

          function purgeNoise(targetEl) {
            var links = Array.prototype.slice.call(document.querySelectorAll('link[rel="stylesheet"], link[as="style"]'));
            for (var i = 0; i < links.length; i++) {
              try { links[i].parentNode && links[i].parentNode.removeChild(links[i]); } catch (_) {}
            }
            var styles = Array.prototype.slice.call(document.querySelectorAll('style'));
            for (var s = 0; s < styles.length; s++) {
              if (styles[s].id === STYLE_ID) continue;
              try { styles[s].parentNode && styles[s].parentNode.removeChild(styles[s]); } catch (_) {}
            }
            var scripts = Array.prototype.slice.call(document.querySelectorAll('script'));
            for (var j = 0; j < scripts.length; j++) {
              var sc = scripts[j];
              if (sc.getAttribute('data-ca-keep') === '1') continue;
              var src = (sc.getAttribute('src') || '').trim();
              if ((src && AD_RE.test(src)) || !targetEl.contains(sc)) {
                try { sc.parentNode && sc.parentNode.removeChild(sc); } catch (_) {}
              }
            }
            var all = Array.prototype.slice.call(document.body ? document.body.querySelectorAll('*') : []);
            for (var k = 0; k < all.length; k++) {
              var node = all[k];
              if (node.id === STYLE_ID || node.getAttribute('data-ca-keep') === '1') continue;
              var idCls = ((node.id || '') + ' ' + (node.className || '')).toString();
              if (AD_RE.test(idCls) || AD_RE.test(node.getAttribute('src') || '') || AD_RE.test(node.getAttribute('href') || '')) {
                try { node.parentNode && node.parentNode.removeChild(node); } catch (_) {}
                continue;
              }
              try {
                node.style.setProperty('display', 'none', 'important');
                node.style.setProperty('visibility', 'hidden', 'important');
                node.style.setProperty('pointer-events', 'none', 'important');
              } catch (_) {}
            }
          }

          function scrubNewAds() {
            if (!window.__caPlayerPureMode) return;
            var nodes = document.querySelectorAll('iframe, video, div, section, aside');
            for (var i = 0; i < nodes.length; i++) {
              var n = nodes[i];
              if (n.getAttribute('data-ca-keep') === '1' || n.getAttribute('data-ca-player-target') === '1') continue;
              var src = (n.getAttribute('src') || n.getAttribute('data-src') || '').trim();
              var idCls = ((n.id || '') + ' ' + (n.className || '')).toString();
              if (AD_RE.test(src) || AD_RE.test(idCls)) {
                try { n.parentNode && n.parentNode.removeChild(n); } catch (_) {}
              }
            }
          }

          function applyExtraction(target) {
            var old = document.querySelectorAll('[data-ca-keep], [data-ca-player-target]');
            for (var i = 0; i < old.length; i++) {
              old[i].removeAttribute('data-ca-keep');
              old[i].removeAttribute('data-ca-player-target');
            }
            var el = target.el;
            el.setAttribute('data-ca-player-target', '1');
            el.setAttribute('data-ca-keep', '1');
            var cur = el.parentElement;
            while (cur && cur !== document.documentElement) {
              cur.setAttribute('data-ca-keep', '1');
              cur = cur.parentElement;
            }
            document.documentElement.setAttribute('data-ca-keep', '1');
            if (document.body) document.body.setAttribute('data-ca-keep', '1');
            var kids = el.querySelectorAll('*');
            for (var j = 0; j < kids.length; j++) {
              kids[j].setAttribute('data-ca-keep', '1');
            }
            purgeNoise(el);
            var style = document.getElementById(STYLE_ID);
            if (!style) {
              style = document.createElement('style');
              style.id = STYLE_ID;
              (document.head || document.documentElement).appendChild(style);
            }
            style.setAttribute('data-ca-keep', '1');
            style.textContent =
              'html, body { margin: 0 !important; padding: 0 !important; width: 100% !important; height: 100% !important; overflow: hidden !important; background: #000 !important; }' +
              'body *:not([data-ca-keep="1"]) { display: none !important; visibility: hidden !important; pointer-events: none !important; }' +
              '[data-ca-player-target="1"] { position: fixed !important; inset: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; margin: 0 !important; padding: 0 !important; border: 0 !important; z-index: 2147483647 !important; display: block !important; visibility: visible !important; background: #000 !important; object-fit: contain !important; }' +
              'video[data-ca-player-target="1"] { object-fit: contain !important; background: #000 !important; }' +
              'iframe[data-ca-player-target="1"] { border: 0 !important; background: #000 !important; }';
            try {
              el.style.setProperty('position', 'fixed', 'important');
              el.style.setProperty('inset', '0', 'important');
              el.style.setProperty('width', '100vw', 'important');
              el.style.setProperty('height', '100vh', 'important');
              el.style.setProperty('z-index', '2147483647', 'important');
              el.style.setProperty('display', 'block', 'important');
              el.style.setProperty('visibility', 'visible', 'important');
              el.style.setProperty('border', '0', 'important');
              el.style.setProperty('background', '#000', 'important');
            } catch (_) {}
            if (el.tagName && el.tagName.toLowerCase() === 'video') {
              el.setAttribute('controls', 'controls');
              el.setAttribute('playsinline', 'playsinline');
              el.setAttribute('webkit-playsinline', 'true');
              try { el.style.setProperty('object-fit', 'contain', 'important'); } catch (_) {}
            }
            scrubNewAds();
            report('extracted', target.desc);
          }

          var extracted = false;
          function runOnce() {
            var target = findBestTarget();
            if (target) {
              extracted = true;
              applyExtraction(target);
              scrubNewAds();
              return true;
            }
            return false;
          }

          window.__caRunExtract = runOnce;
          if (!runOnce()) {
            report('searching', '正在查找播放标签…');
            var delays = [400, 1200, 2600, 4800];
            delays.forEach(function(ms, idx) {
              setTimeout(function() {
                if (extracted) return;
                if (!runOnce() && idx === delays.length - 1) {
                  report('fallback', '未找到独立播放标签，已显示原网页');
                }
              }, ms);
            });
            try {
              var obs = new MutationObserver(function() {
                if (!window.__caPlayerPureMode) return;
                if (!extracted) {
                  runOnce();
                } else {
                  scrubNewAds();
                  if (!document.querySelector('[data-ca-player-target="1"]')) {
                    extracted = false;
                    runOnce();
                  }
                }
              });
              obs.observe(document.documentElement || document.body, { childList: true, subtree: true });
              window.__caPlayerExtractObserver = obs;
            } catch (_) {}
          }
        })();
    """.trimIndent()

    /**
     * 退出纯净模式并清理标记；若 DOM/样式已被删除，需配合 WebView.reload() 完整还原。
     */
    fun buildRestoreFullPageScript(): String = """
        (function() {
          window.__caPlayerExtractorRunning = false;
          window.__caPlayerPureMode = false;
          try {
            if (window.__caPlayerExtractObserver) {
              window.__caPlayerExtractObserver.disconnect();
              window.__caPlayerExtractObserver = null;
            }
          } catch (_) {}
          var style = document.getElementById('ca-player-extract-style');
          if (style && style.parentNode) style.parentNode.removeChild(style);
          var nodes = document.querySelectorAll('[data-ca-keep], [data-ca-player-target]');
          for (var i = 0; i < nodes.length; i++) {
            nodes[i].removeAttribute('data-ca-keep');
            nodes[i].removeAttribute('data-ca-player-target');
          }
        })();
    """.trimIndent()

    /**
     * 销毁 WebView 前主动停止页面内所有音视频元素，防止残留音频。
     */
    fun buildStopMediaScript(): String = """
        (function() {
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
        return runCatching {
            val uri = URI(noHash)
            val host = uri.host?.lowercase().orEmpty()
            val port = if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            val path = (uri.rawPath ?: "").trimEnd('/').ifEmpty { "/" }
            val query = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?${it}" }.orEmpty()
            if (host.isNotBlank()) {
                "${host}${port}${path}${query}"
            } else {
                noHash.trimEnd('/').lowercase()
            }
        }.getOrElse {
            noHash.trimEnd('/').lowercase()
        }
    }

    private fun extractUrlPath(raw: String): String {
        val trimmed = raw.trim().substringBefore('#')
        if (trimmed.isBlank()) return ""
        return runCatching {
            val uri = URI(trimmed)
            val path = (uri.rawPath ?: "").trimEnd('/')
            val query = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?${it}" }.orEmpty()
            if (path.isNotBlank()) "${path}${query}".lowercase() else ""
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

