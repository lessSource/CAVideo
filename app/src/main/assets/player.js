/*!
 * CAVideo 网页播放器脚本 player.js
 * ------------------------------------------------------------
 * 参考 CAFiction 的 Resources/player.js 抽离为独立 assets 文件，便于直接打开调试修改。
 * 由 PlayerScreen.kt 从 assets/player.js 读取并注入到播放页 WebView。
 *
 * 对外接口（挂在 window.__caPlayer 上）：
 *   window.__caPlayer.applyShield()  尽早安装防弹窗 / 防内部跳转护盾（onPageStarted 注入）
 *   window.__caPlayer.extract()      进入「提取播放标签」纯净模式：定位播放器并铺满全屏、持续去广告
 *   window.__caPlayer.restore()      退出纯净模式（配合 WebView.reload() 完整还原原网页）
 *   window.__caPlayer.stopMedia()    销毁前停止页面内所有音视频，防止后台残留声音
 *
 * 想调整行为时，优先只改下面的「配置区」。
 */
(function () {
  'use strict';

  // ======================= 配置区（可按需修改） =======================
  var CONFIG = {
    // 常见播放器容器选择器（按优先级排列）；参考 CAFiction player.js 使用 .art-video-player
    playerContainerSelectors: [
      '.dplayer-video-current',
      '.art-video-player',
      '.dplayer',
      '.xgplayer',
      '.video-js',
      '#mui-player',
      '.MacPlayer',
      '#player',
      '#playleft',
      '#playbox',
      '.player-box',
      '[id*="player"]',
      '[class*="player"]'
    ],

    // 播放器 <iframe> 地址 / id / class 中常见的关键词
    playerHintPattern: /(player|video|embed|m3u8|hls|dplayer|ckplayer|artplayer|xgplayer|jwplayer|aliplayer|play|stream|jiexi|parse)/i,

    // 广告 / 统计 / 弹窗特征（匹配元素的 src、href、id、class）
    adPattern: /(googleads|doubleclick|googlesyndication|adservice|pos\.baidu|cpro\.baidu|hm\.baidu|cnzz|umeng|51\.la|analytics|taboola|outbrain|popads|popcash|propellerads|exoclick|juicyads|adsterra|clickadu|monetag|popunder|popup|couplet|duilian|guanggao|tuiguang|floatad|float[-_]ad|banner[-_]?ad|mac_ad|ec[-_]ad|myad|gg[-_]|ad[-_]box|ad[-_]wrap|ad[-_]mask|ad[-_]layer|ad[-_]modal|app[-_]down|download[-_]app|\.apk(\?|$))/i,

    // 链接地址中的广告 / 中转跳转特征（用于捕获阶段拦截 <a> 跳转）
    adLinkPattern: /(googleads|doubleclick|googlesyndication|adservice|popads|popcash|propellerads|exoclick|juicyads|adsterra|clickadu|monetag|cnzz|51\.la|pos\.baidu|guanggao|tuiguang|popunder|popup|couplet|duilian|floatad|bannerad|mac_ad|ec_ad|myad|\/(go|out|jump|redirect|redir|link|tz|tiaozhuan)\b|[?&](url|u|to|target|goto)=https?|\.apk(\?|$))/i,

    // 非 http(s) 的外部 App 唤起协议
    nonHttpSchemePattern: /^(intent|market|tbopen|taobao|alipays|alipay|weixin|wechat|mqqwpa|mqqapi|pinduoduo|jdmobile|openapp\.jdmobile|snssdk|aweme|kwai|bilibili|baiduboxapp|tel|sms|mailto):/i,

    // 提取成功后，周期性清理晚加载广告的间隔（毫秒）
    scrubIntervalMs: 1200,

    // 播放器尚未出现时的重试时间点（毫秒），参考 CAFiction 的重试思路
    retryDelaysMs: [300, 800, 1500, 2600, 4000, 6000],

  };
  // ======================= 配置区结束 =======================

  var STYLE_ID = 'ca-player-extract-style';

  var api = window.__caPlayer || {};
  window.__caPlayer = api;
  api.config = CONFIG;

  function report(status, detail) {
    try {
      if (window.CAPlayerBridge && typeof window.CAPlayerBridge.onExtractStatus === 'function') {
        window.CAPlayerBridge.onExtractStatus(String(status), String(detail || ''));
      }
    } catch (_) {}
  }

  function tagOf(el) {
    return el && el.tagName ? String(el.tagName).toLowerCase() : '';
  }

  function attr(el, name) {
    try { return (el.getAttribute(name) || '').trim(); } catch (_) { return ''; }
  }

  function classText(el) {
    try { return typeof el.className === 'string' ? el.className : (el.className && el.className.baseVal) || ''; } catch (_) { return ''; }
  }

  function rectOf(el) {
    try { return el.getBoundingClientRect(); } catch (_) { return { left: 0, top: 0, right: 0, bottom: 0, width: 0, height: 0 }; }
  }

  function areaOf(el) {
    var r = rectOf(el);
    return Math.max(0, r.width) * Math.max(0, r.height);
  }

  function isAdElement(el) {
    if (!el || el.nodeType !== 1) return false;
    var src = attr(el, 'src') || attr(el, 'data-src');
    var href = attr(el, 'href');
    var idCls = (el.id || '') + ' ' + classText(el);
    return CONFIG.adPattern.test(src) || CONFIG.adPattern.test(href) || CONFIG.adPattern.test(idCls);
  }

  // ------------------------------------------------------------------
  // 1. 防弹窗 / 防内部跳转护盾
  // ------------------------------------------------------------------
  function neutralizeDialogs() {
    try {
      window.open = function () { return null; };
      Object.defineProperty(window, 'open', { value: function () { return null; }, writable: false, configurable: true });
    } catch (_) {}
    try { window.alert = function () {}; } catch (_) {}
    try { window.confirm = function () { return false; }; } catch (_) {}
    try { window.prompt = function () { return null; }; } catch (_) {}
  }

  function findAnchor(node) {
    var el = node;
    while (el && el !== document.documentElement) {
      if (tagOf(el) === 'a' || tagOf(el) === 'area') return el;
      el = el.parentElement || el.parentNode;
    }
    return null;
  }

  function isInsidePlayerTarget(node) {
    var target = null;
    try { target = document.querySelector('[data-ca-player-target="1"]'); } catch (_) {}
    if (!target || !node) return false;
    return node === target || (target.contains && target.contains(node));
  }

  /**
   * 纯净模式下拦截页面跳转：
   * - 任何会离开当前页的 <a>（普通跳转、_blank、外链、广告中转链接）都阻止默认行为；
   * - 仅放行 href 为空 / "#" / "javascript:" 的播放器控件链接，以及播放器内部控件。
   */
  function guardNavigationEvent(e) {
    if (!window.__caPlayerPureMode) return;
    try {
      var a = findAnchor(e.target);
      if (!a) return;
      var href = attr(a, 'href');
      var targetAttr = attr(a, 'target').toLowerCase();
      var harmless = !href || href === '#' || href.indexOf('#') === 0 || /^javascript:/i.test(href);
      if (harmless && targetAttr !== '_blank') {
        // 播放器控件常用 javascript:/# 链接，放行
        return;
      }
      // 纯净模式下，除无害控件链接外一律阻止 <a> 导航（含同域选集链接——切集由原生列表完成）
      e.preventDefault();
      e.stopPropagation();
      if (e.stopImmediatePropagation) e.stopImmediatePropagation();
    } catch (_) {}
  }

  api.applyShield = function () {
    window.__caPlayerPureMode = true;
    neutralizeDialogs();
    if (window.__caShieldInstalled) return 'already';
    window.__caShieldInstalled = true;
    var types = ['click', 'auxclick', 'pointerdown', 'touchend', 'mousedown'];
    for (var i = 0; i < types.length; i++) {
      try { document.addEventListener(types[i], guardNavigationEvent, true); } catch (_) {}
    }
    try {
      document.addEventListener('submit', function (e) {
        if (window.__caPlayerPureMode) { e.preventDefault(); e.stopPropagation(); }
      }, true);
    } catch (_) {}
    installLocationLock(window);
    lockChildFrames();
    return 'shield';
  };

  function sameDocumentUrl(next, current) {
    try {
      var a = new URL(String(next || ''), current);
      var b = new URL(String(current || ''));
      return a.origin === b.origin && a.pathname === b.pathname && a.search === b.search;
    } catch (_) {
      return false;
    }
  }

  function allowLocationChange(next, current) {
    if (!window.__caPlayerPureMode) return true;
    var s = String(next || '').trim();
    if (!s || s === '#' || s.indexOf('#') === 0 || /^javascript:/i.test(s) || s === 'about:blank') return true;
    return sameDocumentUrl(s, current);
  }

  function installLocationLock(win) {
    if (!win || win.__caLocationLocked) return;
    try { win.__caLocationLocked = true; } catch (_) { return; }
    try {
      var loc = win.location;
      var rawAssign = loc.assign.bind(loc);
      var rawReplace = loc.replace.bind(loc);
      loc.assign = function (url) {
        if (allowLocationChange(url, loc.href)) return rawAssign(url);
      };
      loc.replace = function (url) {
        if (allowLocationChange(url, loc.href)) return rawReplace(url);
      };
    } catch (_) {}
    try {
      var desc = Object.getOwnPropertyDescriptor(win.Location.prototype, 'href');
      if (desc && desc.set && desc.configurable !== false) {
        Object.defineProperty(win.Location.prototype, 'href', {
          configurable: true,
          enumerable: desc.enumerable,
          get: function () { return desc.get.call(this); },
          set: function (v) {
            if (allowLocationChange(v, desc.get.call(this))) desc.set.call(this, v);
          }
        });
      }
    } catch (_) {}
    try {
      if (win.navigation && !win.__caNavApiLocked) {
        win.__caNavApiLocked = true;
        win.navigation.addEventListener('navigate', function (e) {
          if (!window.__caPlayerPureMode || !e.cancelable) return;
          var url = e.destination && e.destination.url;
          if (!allowLocationChange(url, win.location.href)) e.preventDefault();
        });
      }
    } catch (_) {}
  }

  function lockChildFrames() {
    var frames = document.querySelectorAll('iframe');
    for (var i = 0; i < frames.length; i++) {
      try {
        var w = frames[i].contentWindow;
        var d = frames[i].contentDocument;
        if (!w || !d) continue;
        installLocationLock(w);
        if (!d.__caClickShield) {
          d.__caClickShield = true;
          var types = ['click', 'auxclick', 'touchend'];
          for (var t = 0; t < types.length; t++) {
            d.addEventListener(types[t], guardNavigationEvent, true);
          }
        }
      } catch (_) {}
    }
  }

  // ------------------------------------------------------------------
  // 2. 定位播放器
  // ------------------------------------------------------------------

  // 自定义播放器的按钮和进度条通常是 video 的兄弟节点。只留 video 会把它们藏掉。
  function playerShellOf(video) {
    if (!video) return video;
    var cur = video.parentElement;
    var hops = 0;
    while (cur && cur !== document.body && cur !== document.documentElement && hops < 6) {
      var name = ((cur.id || '') + ' ' + classText(cur)).toLowerCase();
      if (/(^|\s)(xgplayer|dplayer|art-video-player|video-js|plyr)(\s|$)/.test(name)) return cur;
      var bar = null;
      try {
        bar = cur.querySelector('.xgplayer-controls, .dplayer-controller, .art-controls, .vjs-control-bar, .plyr__controls');
      } catch (_) {}
      if (bar && !video.contains(bar)) return cur;
      cur = cur.parentElement;
      hops++;
    }
    return video;
  }

  function findBestTarget() {
    var i, el;

    // 2.1 主 <video>
    var videos = Array.prototype.slice.call(document.querySelectorAll('video'));
    var bestVideo = null, bestVideoScore = -1;
    for (i = 0; i < videos.length; i++) {
      el = videos[i];
      if (isAdElement(el)) continue;
      var hasSrc = !!(el.currentSrc || el.src || (el.querySelector && el.querySelector('source[src]')));
      var score = areaOf(el) + (hasSrc ? 100000 : 0);
      if (score > bestVideoScore) { bestVideoScore = score; bestVideo = el; }
    }

    // 2.2 非广告播放器 <iframe>
    var iframes = Array.prototype.slice.call(document.querySelectorAll('iframe'));
    var bestIframe = null, bestIframeScore = -1;
    for (i = 0; i < iframes.length; i++) {
      el = iframes[i];
      var src = attr(el, 'src') || attr(el, 'data-src');
      if (!src || src === 'about:blank' || isAdElement(el)) continue;
      var r = rectOf(el);
      var hinted = CONFIG.playerHintPattern.test(src) || CONFIG.playerHintPattern.test(el.id || '') || CONFIG.playerHintPattern.test(classText(el));
      if ((r.width < 120 || r.height < 80) && !hinted) continue;
      var fScore = Math.max(0, r.width) * Math.max(0, r.height) + (hinted ? 120000 : 0);
      if (fScore > bestIframeScore) { bestIframeScore = fScore; bestIframe = el; }
    }

    // 播放器在 iframe 里时，保留这个 iframe，不拆里面的 video（blob / m3u8 都由原网页自己播）
    if (bestIframe) {
      return { el: bestIframe, kind: 'iframe', desc: '保留播放 iframe' };
    }
    if (bestVideo && bestVideoScore > 0) {
      var shell = playerShellOf(bestVideo);
      if (shell !== bestVideo) {
        return { el: shell, kind: 'container', desc: '保留播放器和操作栏' };
      }
      return { el: bestVideo, kind: 'video', desc: '保留页面 video' };
    }

    // 2.3 常见播放器容器（容器内部包含 video / iframe）
    var bestBox = null, bestBoxArea = 0, bestBoxRank = 1e9;
    for (var s = 0; s < CONFIG.playerContainerSelectors.length; s++) {
      var list;
      try { list = document.querySelectorAll(CONFIG.playerContainerSelectors[s]); } catch (_) { continue; }
      for (i = 0; i < list.length; i++) {
        el = list[i];
        if (el === document.body || el === document.documentElement || isAdElement(el)) continue;
        if (!el.querySelector || !el.querySelector('video, iframe, object, embed')) continue;
        var a = areaOf(el);
        if (s < bestBoxRank || (s === bestBoxRank && a > bestBoxArea)) {
          bestBoxRank = s; bestBoxArea = a; bestBox = el;
        }
      }
      if (bestBox) break; // 已按优先级命中
    }
    if (bestBox) {
      // 容器里若只有一个 iframe / video，则直接提取它本身更干净
      var inner = bestBox.querySelectorAll('video, iframe');
      if (inner.length === 1 && !isAdElement(inner[0])) {
        var innerTag = tagOf(inner[0]);
        var innerShell = innerTag === 'video' ? playerShellOf(inner[0]) : inner[0];
        if (innerShell !== inner[0]) {
          return { el: innerShell, kind: 'container', desc: '保留播放器和操作栏' };
        }
        return { el: inner[0], kind: innerTag, desc: '纯净 <' + innerTag + '> 全屏' };
      }
      return { el: bestBox, kind: 'container', desc: '纯净播放器容器全屏' };
    }
    return null;
  }

  // ------------------------------------------------------------------
  // 3. 去广告 / 清理透明点击劫持遮罩
  // ------------------------------------------------------------------
  function hideNode(node) {
    if (!node || node.nodeType !== 1 || node.id === STYLE_ID) return;
    var tag = tagOf(node);
    // 脚本和样式留在原处，避免删节点后页面框架把整棵树重新插回来。
    if (tag === 'script' || tag === 'style' || tag === 'link' || tag === 'meta') return;
    try {
      if (node.getAttribute('data-ca-hidden') === '1') return;
      node.setAttribute('data-ca-hidden', '1');
      node.style.setProperty('display', 'none', 'important');
      node.style.setProperty('visibility', 'hidden', 'important');
      node.style.setProperty('pointer-events', 'none', 'important');
    } catch (_) {}
  }

  function pruneToTarget(targetEl) {
    if (!targetEl || !document.documentElement) return;
    var obs = window.__caPlayerExtractObserver;
    if (obs) obs.disconnect();
    try {
    pruneToTargetInner(targetEl);
    } finally {
      if (obs) {
        try { obs.observe(document.documentElement || document.body, { childList: true, subtree: true }); } catch (_) {}
      }
    }
  }

  function pruneToTargetInner(targetEl) {
    if (!targetEl || !document.documentElement) return;
    var keep = [];
    function mark(el) {
      if (el && keep.indexOf(el) < 0) keep.push(el);
    }
    mark(document.documentElement);
    mark(document.head);
    mark(document.body);
    var cur = targetEl;
    while (cur) {
      mark(cur);
      cur = cur.parentElement;
    }
    var kids = targetEl.querySelectorAll('*');
    for (var i = 0; i < kids.length; i++) mark(kids[i]);
    var style = document.getElementById(STYLE_ID);
    mark(style);

    var nodes = Array.prototype.slice.call(document.querySelectorAll('html *'));
    for (var n = nodes.length - 1; n >= 0; n--) {
      var node = nodes[n];
      if (keep.indexOf(node) >= 0 || node.id === STYLE_ID) continue;
      hideNode(node);
    }
    lockChildFrames();
  }

  function scrubNewAds() {
    if (!window.__caPlayerPureMode) return;
    var target = null;
    try { target = document.querySelector('[data-ca-player-target="1"]'); } catch (_) {}
    if (!target) return;
    pruneToTarget(target);
    try {
      target.style.setProperty('visibility', 'visible', 'important');
      target.style.setProperty('pointer-events', 'auto', 'important');
    } catch (_) {}
  }

  // ------------------------------------------------------------------
  // 4. 应用提取：播放器铺满 100vw × 100vh
  // ------------------------------------------------------------------
  function markKeepTree(el) {
    var old = document.querySelectorAll('[data-ca-keep], [data-ca-player-target]');
    for (var i = 0; i < old.length; i++) {
      old[i].removeAttribute('data-ca-keep');
      old[i].removeAttribute('data-ca-player-target');
    }
    el.setAttribute('data-ca-player-target', '1');
    el.setAttribute('data-ca-keep', '1');
    var cur = el.parentElement;
    while (cur && cur !== document.documentElement) { cur.setAttribute('data-ca-keep', '1'); cur = cur.parentElement; }
    document.documentElement.setAttribute('data-ca-keep', '1');
    if (document.body) document.body.setAttribute('data-ca-keep', '1');
    // 后代不套铺满样式，否则按钮、进度条会被拉成整屏。
  }

  function applyExtraction(target) {
    var el = target.el;
    markKeepTree(el);
    pruneToTarget(el);
    var style = document.getElementById(STYLE_ID);
    if (!style) {
      style = document.createElement('style');
      style.id = STYLE_ID;
      (document.head || document.documentElement).appendChild(style);
    }
    style.setAttribute('data-ca-keep', '1');
    style.textContent =
      '[data-ca-hidden="1"] { display: none !important; visibility: hidden !important; pointer-events: none !important; }' +
      'html, body { margin: 0 !important; padding: 0 !important; width: 100% !important; height: 100% !important; overflow: hidden !important; background: #000 !important; }' +
      '[data-ca-keep="1"] { margin: 0 !important; padding: 0 !important; border: 0 !important; width: 100% !important; height: 100% !important; max-width: none !important; max-height: none !important; min-width: 0 !important; min-height: 0 !important; overflow: hidden !important; background: #000 !important; transform: none !important; box-sizing: border-box !important; }' +
      '[data-ca-player-target="1"] { position: fixed !important; left: 0 !important; top: 0 !important; right: 0 !important; bottom: 0 !important; width: 100% !important; height: 100% !important; max-width: none !important; max-height: none !important; margin: 0 !important; padding: 0 !important; border: 0 !important; z-index: 2147483647 !important; display: block !important; visibility: visible !important; pointer-events: auto !important; background: #000 !important; }' +
      'iframe[data-ca-player-target="1"] { border: 0 !important; background: #000 !important; }' +
      'video[data-ca-player-target="1"] { object-fit: contain !important; background: #000 !important; }';
    try {
      el.style.setProperty('position', 'fixed', 'important');
      el.style.setProperty('left', '0', 'important');
      el.style.setProperty('top', '0', 'important');
      el.style.setProperty('width', '100%', 'important');
      el.style.setProperty('height', '100%', 'important');
      el.style.setProperty('border', '0', 'important');
      el.style.setProperty('display', 'block', 'important');
      el.style.setProperty('visibility', 'visible', 'important');
      el.style.setProperty('background', '#000', 'important');
    } catch (_) {}
    scrubNewAds();
    report('extracted', target.desc);
  }

  var extracted = false;

  function runOnce() {
    if (!window.__caPlayerPureMode) return false;
    var current = null;
    try { current = document.querySelector('[data-ca-player-target="1"]'); } catch (_) {}
    if (extracted && current) {
      scrubNewAds();
      return true;
    }
    var target = findBestTarget();
    if (target) {
      extracted = true;
      applyExtraction(target);
      return true;
    }
    return false;
  }
  api.runOnce = runOnce;

  function ensureObserverAndScrubber() {
    try {
      if (!window.__caPlayerExtractObserver) {
        var obs = new MutationObserver(function () {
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
      }
    } catch (_) {}
    try {
      if (!window.__caPlayerAdScrubTimer) {
        window.__caPlayerAdScrubTimer = setInterval(function () {
          if (!window.__caPlayerPureMode) return;
          if (extracted) scrubNewAds(); else runOnce();
        }, CONFIG.scrubIntervalMs);
      }
    } catch (_) {}
  }

  api.extract = function () {
    api.applyShield();
    window.__caPlayerPureMode = true;
    neutralizeDialogs();
    if (runOnce()) {
      ensureObserverAndScrubber();
      return 'extracted';
    }
    if (!window.__caPlayerExtractorRunning) {
      window.__caPlayerExtractorRunning = true;
      report('searching', '正在查找播放标签…');
      CONFIG.retryDelaysMs.forEach(function (ms, idx) {
        setTimeout(function () {
          if (extracted || !window.__caPlayerPureMode) return;
          if (!runOnce() && idx === CONFIG.retryDelaysMs.length - 1) {
            report('fallback', '未找到独立播放标签，已显示原网页');
          }
        }, ms);
      });
    }
    // 无论首次是否成功，都持续监听并清理晚加载的广告与遮罩
    ensureObserverAndScrubber();
    return 'searching';
  };

  // ------------------------------------------------------------------
  // 5. 还原 / 停止媒体
  // ------------------------------------------------------------------
  api.restore = function () {
    window.__caPlayerExtractorRunning = false;
    window.__caPlayerPureMode = false;
    extracted = false;
    try {
      if (window.__caPlayerExtractObserver) {
        window.__caPlayerExtractObserver.disconnect();
        window.__caPlayerExtractObserver = null;
      }
    } catch (_) {}
    try {
      if (window.__caPlayerAdScrubTimer) {
        clearInterval(window.__caPlayerAdScrubTimer);
        window.__caPlayerAdScrubTimer = null;
      }
    } catch (_) {}
    var style = document.getElementById(STYLE_ID);
    if (style && style.parentNode) style.parentNode.removeChild(style);
    var nodes = document.querySelectorAll('[data-ca-keep], [data-ca-player-target]');
    for (var i = 0; i < nodes.length; i++) {
      nodes[i].removeAttribute('data-ca-keep');
      nodes[i].removeAttribute('data-ca-player-target');
    }
    var hidden = document.querySelectorAll('[data-ca-hidden="1"]');
    for (var h = 0; h < hidden.length; h++) {
      hidden[h].removeAttribute('data-ca-hidden');
      hidden[h].style.removeProperty('display');
      hidden[h].style.removeProperty('visibility');
      hidden[h].style.removeProperty('pointer-events');
    }
    return 'restored';
  };

  api.stopMedia = function () {
    try {
      var stopIn = function (doc) {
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
    return 'stopped';
  };

  function emitVideoEvent(type, video) {
    try {
      var bridge = window.CAPlayerBridge;
      try {
        if ((!bridge || typeof bridge.onVideoEvent !== 'function') && window.parent && window.parent !== window) {
          bridge = window.parent.CAPlayerBridge;
        }
      } catch (_) {}
      if (!bridge || typeof bridge.onVideoEvent !== 'function' || !video) return;
      var t = Number(video.currentTime) || 0;
      var d = Number(video.duration);
      if (!isFinite(d) || d < 0) d = 0;
      bridge.onVideoEvent(String(type || ''), t, d, !!video.paused);
    } catch (_) {}
  }

  function bindVideo(video) {
    if (!video || video.__caVideoBound) return;
    video.__caVideoBound = true;
    var lastReport = 0;
    var names = ['play', 'pause', 'playing', 'waiting', 'ended', 'seeked', 'error', 'loadedmetadata', 'click'];
    for (var i = 0; i < names.length; i++) {
      (function (name) {
        video.addEventListener(name, function () { emitVideoEvent(name, video); });
      })(names[i]);
    }
    video.addEventListener('timeupdate', function () {
      var now = Date.now();
      if (now - lastReport < 5000) return;
      lastReport = now;
      emitVideoEvent('timeupdate', video);
    });
  }

  function bindVideosIn(doc) {
    if (!doc) return;
    var list = doc.querySelectorAll('video');
    for (var i = 0; i < list.length; i++) bindVideo(list[i]);
    var frames = doc.querySelectorAll('iframe');
    for (var j = 0; j < frames.length; j++) {
      var frame = frames[j];
      try { bindVideosIn(frame.contentDocument); } catch (_) {}
      if (!frame.__caFrameBound) {
        frame.__caFrameBound = true;
        frame.addEventListener('load', function () {
          try { bindVideosIn(this.contentDocument); } catch (_) {}
        });
      }
    }
  }

  api.watchVideoEvents = function () {
    bindVideosIn(document);
    if (window.__caVideoEventWatch) return 'watching';
    window.__caVideoEventWatch = true;
    try {
      var obs = new MutationObserver(function () { bindVideosIn(document); });
      obs.observe(document.documentElement || document, { childList: true, subtree: true });
    } catch (_) {}
    try {
      setInterval(function () { bindVideosIn(document); }, 1500);
    } catch (_) {}
    return 'watching';
  };

})();
