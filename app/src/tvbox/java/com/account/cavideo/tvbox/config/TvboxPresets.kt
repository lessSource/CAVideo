package com.account.cavideo.tvbox.config

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 内置的预设配置。只追加进连接列表，不改当前连接，也不动已有缓存。 */
object TvboxPresets {

    data class Preset(val name: String, val url: String)

    val FANTAIYING = Preset("饭太硬", "http://www.饭太硬.net/tv")

    val all = listOf(FANTAIYING)

    /** 中文域名与 punycode、大小写、末尾斜杠视为同一地址。 */
    fun key(url: String): String {
        val normalized = TvboxConfigClient.normalizeUrl(url)
        val canonical = normalized.toHttpUrlOrNull()?.toString() ?: normalized
        return canonical.trimEnd('/')
    }

    fun find(url: String): Preset? = all.firstOrNull { key(it.url) == key(url) }

    fun nameOf(url: String): String = find(url)?.name.orEmpty()

    /** 返回还没加入过、且当前列表里没有的预设。加入过又被用户删掉的不会再自动加回。 */
    fun pending(connections: List<String>, seeded: Set<String>): List<String> {
        val existing = connections.map(::key).toSet()
        val done = seeded.map(::key).toSet()
        return all.map { it.url }.filter { key(it) !in existing && key(it) !in done }
    }

    /** 用已保存的写法，避免同一预设存出两条连接。 */
    fun resolve(url: String, connections: List<String>): String =
        connections.firstOrNull { key(it) == key(url) } ?: url
}
