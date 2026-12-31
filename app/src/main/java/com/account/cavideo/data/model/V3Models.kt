package com.account.cavideo.data.model

object V3Models {
    enum class ModelKey(val key: String, val label: String) {
        VIDEO("video", "视频"),
        USER("user", "用户"),
        MAKER("maker", "制造商"),
        PLAY_SOURCE("playSource", "播放源"),
        EPISODE("episode", "播放集"),
        PREVIEW("preview", "预览图");

        companion object {
            val keys: Set<String> = entries.map { it.key }.toSet()
        }
    }

    data class FieldGroup(val key: String, val label: String, val fields: List<String>)
    data class ModelSpec(val model: ModelKey, val groups: List<FieldGroup>)

    val specs: List<ModelSpec> = listOf(
        ModelSpec(ModelKey.VIDEO, listOf(
            FieldGroup("card", "列表卡片", listOf("id", "name", "pic", "url", "remark", "type", "date", "duration", "corner")),
            FieldGroup("detail", "详情扩展", listOf("desc", "number", "actor", "actorUrl", "director", "directorUrl", "maker", "makerUrl", "brand", "brandUrl", "series", "seriesUrl", "playUrl", "playFrom")),
            FieldGroup("relations", "嵌套子模型", listOf("users", "sources", "previews", "works", "resources")),
        )),
        ModelSpec(ModelKey.USER, listOf(
            FieldGroup("card", "列表卡片", listOf("id", "name", "pic", "url", "alias")),
            FieldGroup("profile", "个人资料", listOf("desc", "age", "height", "bust", "waist", "hip", "videoCount")),
            FieldGroup("relations", "嵌套子模型", listOf("works")),
        )),
        ModelSpec(ModelKey.MAKER, listOf(
            FieldGroup("card", "列表卡片", listOf("id", "name", "pic", "url", "videoCount", "date")),
            FieldGroup("detail", "详情扩展", listOf("desc")),
            FieldGroup("relations", "嵌套子模型", listOf("works")),
        )),
        ModelSpec(ModelKey.PLAY_SOURCE, listOf(
            FieldGroup("base", "基础字段", listOf("name")),
            FieldGroup("relations", "嵌套子模型", listOf("episodes")),
        )),
        ModelSpec(ModelKey.EPISODE, listOf(FieldGroup("base", "基础字段", listOf("name", "url")))),
        ModelSpec(ModelKey.PREVIEW, listOf(FieldGroup("base", "基础字段", listOf("pic", "url")))),
    )
}
