package com.account.cavideo.tvbox.spider

import org.json.JSONArray
import org.json.JSONObject

data class SpiderClass(val typeId: String, val typeName: String)

data class SpiderVod(
    val vodId: String,
    val vodName: String,
    val vodPic: String = "",
    val vodRemarks: String = "",
    val vodContent: String = "",
    val vodYear: String = "",
    val vodArea: String = "",
    val vodActor: String = "",
    val vodDirector: String = "",
    val playFrom: List<String> = emptyList(),
    val playUrls: List<List<SpiderEpisode>> = emptyList(),
    val vodTag: String = "",
    val action: String = "",
)

data class SpiderEpisode(val name: String, val url: String)

data class SpiderHome(
    val classes: List<SpiderClass> = emptyList(),
    val list: List<SpiderVod> = emptyList(),
)

data class SpiderPage(
    val list: List<SpiderVod> = emptyList(),
    val page: Int = 1,
    val pagecount: Int = 1,
    val total: Int = 0,
)

data class SpiderPlay(
    val parse: Int = 0,
    val url: String = "",
    val urls: List<Pair<String, String>> = emptyList(),
    val headerJson: String = "",
    val jx: String = "",
    val raw: String = "",
)

object SpiderJson {

    /** 爬虫在结果里附带的提示，例如需要登录。 */
    fun message(json: String): String =
        if (json.isBlank()) "" else runCatching { str(JSONObject(json), "msg") }.getOrDefault("")

    /** Android 上 optString 会把 JSON null 变成字符串 "null"。 */
    private fun str(o: JSONObject, key: String): String = if (o.isNull(key)) "" else o.optString(key)

    fun home(json: String): SpiderHome {
        if (json.isBlank()) return SpiderHome()
        val root = JSONObject(json)
        return SpiderHome(
            classes = parseClasses(root.optJSONArray("class")),
            list = parseVods(root.optJSONArray("list")),
        )
    }

    fun page(json: String): SpiderPage {
        if (json.isBlank()) return SpiderPage()
        val root = JSONObject(json)
        return SpiderPage(
            list = parseVods(root.optJSONArray("list")),
            page = root.optInt("page", 1),
            pagecount = root.optInt("pagecount", 1),
            total = root.optInt("total", 0),
        )
    }

    fun detail(json: String): SpiderVod? {
        if (json.isBlank()) return null
        val list = parseVods(JSONObject(json).optJSONArray("list"))
        return list.firstOrNull()
    }

    fun play(json: String): SpiderPlay {
        if (json.isBlank()) return SpiderPlay()
        val root = JSONObject(json)
        val urlVal = root.opt("url")
        val single: String
        val multi: List<Pair<String, String>>
        when (urlVal) {
            is JSONArray -> {
                single = ""
                multi = buildList {
                    var i = 0
                    while (i + 1 < urlVal.length()) {
                        add(urlVal.optString(i) to urlVal.optString(i + 1))
                        i += 2
                    }
                }
            }
            else -> {
                single = str(root, "url")
                multi = emptyList()
            }
        }
        val header = root.optJSONObject("header")?.toString()
            ?: str(root, "header").takeIf { it.trim().startsWith("{") }.orEmpty()
        val parse = root.optInt("parse", 0)
        return SpiderPlay(
            parse = if (parse == 0 && str(root, "jx") == "1") 1 else parse,
            url = single,
            urls = multi,
            headerJson = header,
            jx = root.optString("jx"),
            raw = json,
        )
    }

    private fun parseClasses(arr: JSONArray?): List<SpiderClass> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(SpiderClass(o.optString("type_id"), o.optString("type_name")))
            }
        }
    }

    private fun parseVods(arr: JSONArray?): List<SpiderVod> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(parseVod(o))
            }
        }
    }

    private fun parseVod(o: JSONObject): SpiderVod {
        val fromRaw = str(o, "vod_play_from")
        val from = if (fromRaw.isBlank()) emptyList() else fromRaw.split("$$$").map { it.trim() }
        val urlGroups = str(o, "vod_play_url").split("$$$")
        val playUrls = urlGroups.map { group ->
            group.split("#").mapNotNull { ep ->
                val parts = ep.split("$", limit = 2)
                if (parts.size == 2 && parts[1].isNotBlank()) SpiderEpisode(parts[0].ifBlank { "播放" }, parts[1])
                else if (parts.size == 1 && parts[0].startsWith("http")) SpiderEpisode("播放", parts[0])
                else null
            }
        }
        return SpiderVod(
            vodId = str(o, "vod_id"),
            vodName = str(o, "vod_name"),
            vodPic = str(o, "vod_pic"),
            vodRemarks = str(o, "vod_remarks"),
            vodContent = plainText(str(o, "vod_content")),
            vodYear = str(o, "vod_year"),
            vodArea = str(o, "vod_area"),
            vodActor = str(o, "vod_actor"),
            vodDirector = str(o, "vod_director"),
            playFrom = from,
            playUrls = playUrls,
            vodTag = str(o, "vod_tag"),
            action = str(o, "action"),
        )
    }

    private fun plainText(raw: String): String {
        if (!raw.contains('<') && !raw.contains('&')) return raw.trim()
        return org.jsoup.Jsoup.parse(raw).text().trim()
    }
}
