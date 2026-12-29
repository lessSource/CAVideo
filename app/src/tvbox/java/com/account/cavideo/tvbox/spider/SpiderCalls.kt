package com.account.cavideo.tvbox.spider

import com.github.catvod.crawler.Spider

/** 包一层爬虫调用：兜住返回 null 的情况，并传入可变列表（部分爬虫会修改入参）。 */
object SpiderCalls {

    fun home(sp: Spider): SpiderHome {
        val home = SpiderJson.home(sp.homeContent(true).orEmpty())
        if (home.list.isNotEmpty()) return home
        // 不少爬虫把首页推荐单独放在 homeVideoContent 里
        val extra = try {
            SpiderJson.home(sp.homeVideoContent().orEmpty()).list
        } catch (_: Exception) {
            emptyList()
        } catch (_: LinkageError) {
            emptyList()
        }
        return home.copy(list = extra)
    }

    fun category(sp: Spider, typeId: String, page: Int): SpiderPage =
        SpiderJson.page(sp.categoryContent(typeId, page.toString(), true, HashMap()).orEmpty())

    fun search(sp: Spider, key: String): SpiderPage =
        SpiderJson.page(sp.searchContent(key, false, "1").orEmpty())

    fun detail(sp: Spider, vodId: String): SpiderVod {
        val json = sp.detailContent(arrayListOf(vodId)).orEmpty()
        return SpiderJson.detail(json)
            ?: throw IllegalStateException(SpiderJson.message(json).ifBlank { "详情为空" })
    }

    fun play(sp: Spider, flag: String, id: String, flags: List<String>): SpiderPlay {
        val json = sp.playerContent(flag, id, ArrayList(flags)).orEmpty()
        val play = SpiderJson.play(json)
        if (play.url.isBlank() && play.urls.isEmpty()) {
            SpiderJson.message(json).takeIf { it.isNotBlank() }?.let { throw IllegalStateException(it) }
        }
        return play
    }

    /** 给界面看的错误说明，保证不为空。 */
    fun describe(e: Throwable, fallback: String): String {
        val msg = (e.message ?: e.cause?.message)?.takeIf { it.isNotBlank() } ?: fallback
        val insideSpider = e.stackTrace.any { it.className.startsWith("com.github.catvod.spider.") }
        return when {
            e is LinkageError -> fallback + "：爬虫依赖的组件缺失（" + msg + "）"
            insideSpider && e is NullPointerException ->
                fallback + "：爬虫内部出错，可能是源站暂时不可用或返回了空数据（" + msg + "）"
            else -> msg
        }
    }
}

/** 选择起播的线路和集数。 */
object PlayPicker {

    data class Pick(val from: Int, val episode: Int)

    fun encode(flag: String, episode: Int): String = episode.toString() + "\t" + flag

    /** 优先上次的线路与集数，否则取第一条有剧集的线路的第一集。没有可播剧集时返回 null。 */
    fun pick(vod: SpiderVod, record: String): Pick? {
        if (record.isNotEmpty() && record.contains('\t')) {
            val episode = record.substringBefore('\t').toIntOrNull()
            val flag = record.substringAfter('\t')
            val from = if (vod.playFrom.isEmpty() && flag.isEmpty()) 0 else vod.playFrom.indexOf(flag)
            val eps = vod.playUrls.getOrNull(from).orEmpty()
            if (episode != null && eps.isNotEmpty()) return Pick(from, episode.coerceIn(0, eps.lastIndex))
        }
        val first = vod.playUrls.indexOfFirst { it.isNotEmpty() }
        return if (first < 0) null else Pick(first, 0)
    }

    fun title(vodName: String, episode: String): String = when {
        vodName.isBlank() -> episode
        episode.isBlank() -> vodName
        else -> vodName + " · " + episode
    }
}
