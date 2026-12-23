package com.account.cavideo.data.model

import org.json.JSONObject

data class VideoItem(
    val id: String,
    val name: String,
    val pic: String = "",
    val url: String = "",
    val desc: String = "",
    val date: String = "",
    val duration: String = "",
    val remark: String = "",
    val corner: String = "",
    val type: String = "",
    val number: String = "",
    val maker: String = "",
    val makerUrl: String = "",
    val brand: String = "",
    val brandUrl: String = "",
    val series: String = "",
    val seriesUrl: String = "",
    val director: String = "",
    val directorUrl: String = "",
    val actor: String = "",
    val actorUrl: String = "",
    val sourceRuleId: String = "",
    val sourceRuleName: String = "",
    val groupLabel: String = "",
    val rawFields: Map<String, String> = emptyMap(),
) {
    val displayBadge: String
        get() = listOf(corner, remark, duration, type).firstOrNull { it.isNotBlank() } ?: ""

    val displaySubline: String
        get() = listOf(number, date, maker, actor, type)
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)
            .joinToString(" · ")
}

data class ActorItem(
    val name: String,
    val pic: String = "",
    val url: String = "",
    val alias: String = "",
    val desc: String = "",
    val age: String = "",
    val height: String = "",
    val measure: String = "",
    val videos: String = "",
)

data class EpisodeItem(
    val name: String,
    val url: String,
    val lineName: String = "默认线路",
)

/**
 * 视频详情里的一个播放源（线路），对应解析结果中的 source[] 项，
 * 例如 { "name": "红牛云播", "episode": [{ "name": "第01集", "url": "/yun/..." }] }。
 */
data class PlaySource(
    val name: String,
    val episodes: List<EpisodeItem> = emptyList(),
)

data class ResourceItem(
    val name: String,
    val url: String,
    val size: String = "",
    val date: String = "",
    val type: String = "",
)

/**
 * 播放页规则的解析结果。src / nextSrc 为播放地址，url / nextUrl / preUrl 为播放页地址，
 * episode 为当前集标题，sources 为播放页里的播放源与剧集。
 */
data class PlayerPageInfo(
    val src: String = "",
    val nextSrc: String = "",
    val url: String = "",
    val nextUrl: String = "",
    val preUrl: String = "",
    val episode: String = "",
    val name: String = "",
    val desc: String = "",
    val sources: List<PlaySource> = emptyList(),
) {
    val episodes: List<EpisodeItem>
        get() = sources.flatMap { it.episodes }

    /** 是否解析出了可用于播放或切集的内容。 */
    val hasPlaybackData: Boolean
        get() = src.isNotBlank() || nextSrc.isNotBlank() || nextUrl.isNotBlank() || preUrl.isNotBlank() ||
            episodes.isNotEmpty()
}

data class VideoDetail(
    val item: VideoItem,
    val detailRuleName: String = "",
    val playUrl: String = "",
    val episodes: List<EpisodeItem> = emptyList(),
    /** 播放源列表；episodes 为所有播放源下剧集的合并（lineName = 播放源名称） */
    val sources: List<PlaySource> = emptyList(),
    val actors: List<ActorItem> = emptyList(),
    val previews: List<String> = emptyList(),
    val relatedWorks: List<VideoItem> = emptyList(),
    val resources: List<ResourceItem> = emptyList(),
    val extraMeta: List<Pair<String, String>> = emptyList(),
)

data class SiteRuleGroup(
    val label: String,
    val rules: List<SavedWebParserRule>,
) {
    val listRules: List<SavedWebParserRule>
        get() = rules.filter { it.enabled && !it.isHomeRule && it.isListCapable }

    val detailRule: SavedWebParserRule?
        get() = rules.firstOrNull { it.enabled && it.role == RuleRole.VIDEO_DETAIL }
            ?: rules.firstOrNull { it.enabled && (it.name.contains("detail", true) || it.name.contains("详情")) }

    val searchRule: SavedWebParserRule?
        get() = rules.firstOrNull { it.enabled && !it.isHomeRule && it.role == RuleRole.SEARCH }
            ?: rules.firstOrNull { it.enabled && !it.isHomeRule && it.queryParams.any { p -> p.key.lowercase() in setOf("wd", "keyword", "keyboard", "q", "s", "search") } }
}

data class FavoriteItem(
    val id: String,
    val name: String,
    val pic: String,
    val url: String,
    val remark: String = "",
    val date: String = "",
    val sourceRuleId: String = "",
    val sourceRuleName: String = "",
    val groupLabel: String = "",
    val savedAt: Long = System.currentTimeMillis(),
    val type: String = "",
    val duration: String = "",
    val desc: String = "",
) {
    fun toVideoItem(): VideoItem = VideoItem(
        id = id,
        name = name,
        pic = pic,
        url = url,
        remark = remark,
        date = date,
        sourceRuleId = sourceRuleId,
        sourceRuleName = sourceRuleName,
        groupLabel = groupLabel,
        type = type,
        duration = duration,
        desc = desc,
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("pic", pic)
        put("url", url)
        put("remark", remark)
        put("date", date)
        put("sourceRuleId", sourceRuleId)
        put("sourceRuleName", sourceRuleName)
        put("groupLabel", groupLabel)
        put("savedAt", savedAt)
        put("type", type)
        put("duration", duration)
        put("desc", desc)
    }

    companion object {
        fun fromVideoItem(v: VideoItem): FavoriteItem = FavoriteItem(
            id = v.id,
            name = v.name,
            pic = v.pic,
            url = v.url,
            remark = v.remark,
            date = v.date,
            type = v.type,
            duration = v.duration,
            desc = v.desc,
            sourceRuleId = v.sourceRuleId,
            sourceRuleName = v.sourceRuleName,
            groupLabel = v.groupLabel,
        )

        fun fromJson(obj: JSONObject): FavoriteItem = FavoriteItem(
            id = obj.optString("id", ""),
            name = obj.optString("name", ""),
            pic = obj.optString("pic", ""),
            url = obj.optString("url", ""),
            remark = obj.optString("remark", ""),
            date = obj.optString("date", ""),
            sourceRuleId = obj.optString("sourceRuleId", ""),
            sourceRuleName = obj.optString("sourceRuleName", ""),
            groupLabel = obj.optString("groupLabel", ""),
            savedAt = obj.optLong("savedAt", System.currentTimeMillis()),
            type = obj.optString("type", ""),
            duration = obj.optString("duration", ""),
            desc = obj.optString("desc", ""),
        )
    }
}

data class WatchHistoryItem(
    val id: String,
    val name: String,
    val pic: String,
    val url: String,
    val playUrl: String = "",
    val episodeName: String = "",
    val sourceRuleId: String = "",
    val sourceRuleName: String = "",
    val groupLabel: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watchedAt: Long = System.currentTimeMillis(),
    val date: String = "",
    val type: String = "",
    val duration: String = "",
    val desc: String = "",
    val remark: String = "",
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    fun toVideoItem(): VideoItem = VideoItem(
        id = id,
        name = name,
        pic = pic,
        url = url,
        sourceRuleId = sourceRuleId,
        sourceRuleName = sourceRuleName,
        groupLabel = groupLabel,
        date = date,
        type = type,
        duration = duration,
        desc = desc,
        remark = remark,
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("pic", pic)
        put("url", url)
        put("playUrl", playUrl)
        put("episodeName", episodeName)
        put("sourceRuleId", sourceRuleId)
        put("sourceRuleName", sourceRuleName)
        put("groupLabel", groupLabel)
        put("positionMs", positionMs)
        put("durationMs", durationMs)
        put("watchedAt", watchedAt)
        put("date", date)
        put("type", type)
        put("duration", duration)
        put("desc", desc)
        put("remark", remark)
    }

    companion object {
        fun fromJson(obj: JSONObject): WatchHistoryItem = WatchHistoryItem(
            id = obj.optString("id", ""),
            name = obj.optString("name", ""),
            pic = obj.optString("pic", ""),
            url = obj.optString("url", ""),
            playUrl = obj.optString("playUrl", ""),
            episodeName = obj.optString("episodeName", ""),
            sourceRuleId = obj.optString("sourceRuleId", ""),
            sourceRuleName = obj.optString("sourceRuleName", ""),
            groupLabel = obj.optString("groupLabel", ""),
            positionMs = obj.optLong("positionMs", 0L),
            durationMs = obj.optLong("durationMs", 0L),
            watchedAt = obj.optLong("watchedAt", System.currentTimeMillis()),
            date = obj.optString("date", ""),
            type = obj.optString("type", ""),
            duration = obj.optString("duration", ""),
            desc = obj.optString("desc", ""),
            remark = obj.optString("remark", ""),
        )
    }
}

/**
 * 首页列表固定使用的「视频信息」模型，对应 Vue WorkBench 的 VideoInfoItem。
 * 现有 VideoItem 已包含视频信息的各字段，这里用别名明确首页输入模型。
 */
typealias VideoInfoItem = VideoItem
