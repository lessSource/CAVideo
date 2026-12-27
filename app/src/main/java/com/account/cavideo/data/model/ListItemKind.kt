package com.account.cavideo.data.model

/**
 * 列表项类型，由解析结果每一项的 display 决定。
 * display 表示「这一项是什么」：user-list / maker-list / video-list。
 * 新增一种类型时：在这里加一个枚举值，再在列表卡片分发和点击跳转处各加一个分支。
 */
enum class ListItemKind(val detailRoute: String) {
    VIDEO("detail"),
    USER("user_profile"),
    MAKER("maker_profile");

    companion object {
        fun fromDisplay(display: String?): ListItemKind =
            when (display?.trim()?.lowercase()?.substringBeforeLast("-")) {
                "user" -> USER
                "maker" -> MAKER
                else -> VIDEO
            }
    }
}

/** 缺失或未知的 display 一律按视频处理，保证现有视频列表照常打开。 */
val VideoItem.listItemKind: ListItemKind
    get() = ListItemKind.fromDisplay(rawFields["display"])

fun VideoItem.toActorItem(): ActorItem = ActorItem(
    name = name,
    pic = pic,
    url = url,
    alias = rawFields["alias"].orEmpty(),
    desc = desc,
    age = rawFields["age"].orEmpty(),
    height = rawFields["height"].orEmpty(),
    bust = rawFields["bust"].orEmpty(),
    hip = rawFields["hip"].orEmpty(),
    waist = rawFields["waist"].orEmpty(),
    videos = rawFields["videos"].orEmpty(),
)
