package com.account.cavideo.tvbox.config

import android.content.Context
import com.account.cavideo.tvbox.security.TvboxNetGuard
import org.json.JSONArray
import java.io.File

/** 影视仓本地记录：已保存的连接、当前连接，以及每个连接各自的配置缓存、选中资源、隐藏资源、搜索勾选 */
class TvboxConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences("tvbox_prefs", Context.MODE_PRIVATE)
    private val filesDir = context.filesDir
    private val legacyConfigFile = File(filesDir, "tvbox_config.json")

    init {
        migrateLegacy()
        seedPresets()
    }

    /** 每个预设只自动加入一次；只追加到列表末尾，不切换当前连接。 */
    private fun seedPresets() {
        val seeded = prefs.getStringSet(KEY_SEEDED, emptySet())?.toSet().orEmpty()
        val known = TvboxPresets.all.map { it.url }
        if (seeded.containsAll(known)) return
        val connections = loadConnections()
        val added = TvboxPresets.pending(connections, seeded)
        prefs.edit()
            .putString(KEY_CONNECTIONS, JSONArray(connections + added).toString())
            .putStringSet(KEY_SEEDED, seeded + known)
            .apply()
    }

    /** 上次播放的线路与集数，只保留最近若干条。 */
    fun loadPlayRecord(url: String, siteKey: String, vodId: String): String =
        playRecords().firstOrNull { it.first == recordKey(url, siteKey, vodId) }?.second.orEmpty()

    fun savePlayRecord(url: String, siteKey: String, vodId: String, record: String) {
        val key = recordKey(url, siteKey, vodId)
        val next = (listOf(key to record) + playRecords().filter { it.first != key }).take(MAX_PLAY_RECORDS)
        val arr = JSONArray()
        next.forEach { arr.put(JSONArray().put(it.first).put(it.second)) }
        prefs.edit().putString(KEY_PLAY_RECORDS, arr.toString()).apply()
    }

    private fun playRecords(): List<Pair<String, String>> {
        val arr = runCatching { JSONArray(prefs.getString(KEY_PLAY_RECORDS, "[]").orEmpty()) }.getOrNull()
            ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONArray(i)?.let { it.optString(0) to it.optString(1) }
        }
    }

    private fun recordKey(url: String, siteKey: String, vodId: String) = id(url + "\n" + siteKey + "\n" + vodId)

    /** 旧版只存一个地址：把它变成已保存连接之一，旧的选中/隐藏/搜索记录归到这个连接下 */
    private fun migrateLegacy() {
        if (prefs.contains(KEY_CONNECTIONS)) return
        val loaded = prefs.getString("tvbox_loaded_url", "").orEmpty().trim()
        val typed = prefs.getString("tvbox_config_url", "").orEmpty().trim()
        val current = loaded.ifBlank { typed }
        val edit = prefs.edit()
        val connections = listOf(loaded, typed).filter { it.isNotEmpty() }.distinct()
        edit.putString(KEY_CONNECTIONS, JSONArray(connections).toString())
        edit.putString(KEY_CURRENT, current)
        if (current.isNotEmpty()) {
            edit.putString(scoped("tvbox_selected_site", current), prefs.getString("tvbox_selected_site", "").orEmpty())
            edit.putStringSet(scoped("tvbox_hidden_sites", current), prefs.getStringSet("tvbox_hidden_sites", emptySet()))
            edit.putStringSet(scoped("tvbox_search_sites", current), prefs.getStringSet("tvbox_search_sites", emptySet()))
            if (loaded.isNotEmpty() && legacyConfigFile.exists()) {
                runCatching { legacyConfigFile.copyTo(configFile(loaded), overwrite = true) }
            }
        }
        edit.apply()
    }

    fun loadConnections(): List<String> {
        val raw = prefs.getString(KEY_CONNECTIONS, "[]").orEmpty()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }

    private fun saveConnections(urls: List<String>) {
        prefs.edit().putString(KEY_CONNECTIONS, JSONArray(urls).toString()).apply()
    }

    fun addConnection(url: String) {
        val list = loadConnections()
        if (url !in list) saveConnections(list + url)
    }

    fun loadCurrent(): String = prefs.getString(KEY_CURRENT, "").orEmpty()

    fun saveCurrent(url: String) {
        prefs.edit().putString(KEY_CURRENT, url).apply()
    }

    /** 删除连接及其缓存和该连接下的选中/隐藏/搜索记录 */
    fun removeConnection(url: String) {
        saveConnections(loadConnections() - url)
        configFile(url).delete()
        prefs.edit()
            .remove(scoped("tvbox_selected_site", url))
            .remove(scoped("tvbox_hidden_sites", url))
            .remove(scoped("tvbox_search_sites", url))
            .apply()
    }

    fun loadConfigText(url: String): String? =
        configFile(url).takeIf { it.exists() }?.let { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() }

    fun saveConfig(url: String, text: String) {
        configFile(url).writeText(text, Charsets.UTF_8)
    }

    fun loadSelectedSiteKey(url: String): String =
        prefs.getString(scoped("tvbox_selected_site", url), "").orEmpty()

    fun saveSelectedSiteKey(url: String, key: String) {
        prefs.edit().putString(scoped("tvbox_selected_site", url), key).apply()
    }

    fun loadHiddenSiteKeys(url: String): Set<String> =
        prefs.getStringSet(scoped("tvbox_hidden_sites", url), emptySet())?.toSet().orEmpty()

    fun saveHiddenSiteKeys(url: String, keys: Set<String>) {
        prefs.edit().putStringSet(scoped("tvbox_hidden_sites", url), keys).apply()
    }

    fun loadSearchSiteKeys(url: String): Set<String> =
        prefs.getStringSet(scoped("tvbox_search_sites", url), emptySet())?.toSet().orEmpty()

    fun saveSearchSiteKeys(url: String, keys: Set<String>) {
        prefs.edit().putStringSet(scoped("tvbox_search_sites", url), keys).apply()
    }

    fun loadTrustedSpiderSha256(jarUrl: String): String =
        prefs.getString(trustKey(jarUrl), "").orEmpty()

    fun saveTrustedSpiderSha256(jarUrl: String, sha256: String) {
        prefs.edit().putString(trustKey(jarUrl), sha256.lowercase()).apply()
    }

    private fun trustKey(jarUrl: String): String =
        "tvbox_trust_sha256_" + jarUrl.trim().hashCode().toString()

    private fun scoped(prefix: String, url: String): String = prefix + "_" + id(url)

    private fun configFile(url: String): File = File(filesDir, "tvbox_config_" + id(url) + ".json")

    private fun id(url: String): String = TvboxNetGuard.sha256(url.trim().toByteArray()).take(16)

    private companion object {
        const val KEY_PLAY_RECORDS = "tvbox_play_records"
        const val MAX_PLAY_RECORDS = 100
        const val KEY_SEEDED = "tvbox_seeded_presets"
        const val KEY_CONNECTIONS = "tvbox_connections"
        const val KEY_CURRENT = "tvbox_current_connection"
    }
}
