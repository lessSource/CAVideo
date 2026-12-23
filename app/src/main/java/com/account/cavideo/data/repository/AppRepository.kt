package com.account.cavideo.data.repository

import android.content.Context
import android.net.Uri
import com.account.cavideo.data.model.AppSettings
import com.account.cavideo.data.model.HomeDataSourceConfig
import com.account.cavideo.data.model.PageBackgroundConfig
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.AppThemeMode
import com.account.cavideo.data.model.FavoriteItem
import com.account.cavideo.data.model.PlaceholderImageMode
import com.account.cavideo.data.model.PreferredPlayerMode
import com.account.cavideo.data.model.SavedWebParserRule
import com.account.cavideo.data.model.WatchHistoryItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class AppRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("cavideo_prefs", Context.MODE_PRIVATE)
    private val rulesFile = File(context.filesDir, "rules_store.json")
    private val favoritesFile = File(context.filesDir, "favorites.json")
    private val historyFile = File(context.filesDir, "watch_history.json")

    fun loadRules(): List<SavedWebParserRule> {
        if (!rulesFile.exists()) return emptyList()
        return runCatching {
            SavedWebParserRule.parseImportJson(rulesFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    fun saveRules(rules: List<SavedWebParserRule>) {
        val root = JSONObject().apply {
            put("version", 1)
            put("rules", JSONArray(rules.map { it.toJson() }))
        }
        rulesFile.writeText(root.toString(2), Charsets.UTF_8)
    }

    fun exportRulesJson(rules: List<SavedWebParserRule>): String {
        return JSONObject().apply {
            put("version", 1)
            put("rules", JSONArray(rules.map { it.toJson() }))
        }.toString(2)
    }

    fun loadFavorites(): List<FavoriteItem> {
        if (!favoritesFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(favoritesFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(FavoriteItem.fromJson(it)) }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveFavorites(items: List<FavoriteItem>) {
        val arr = JSONArray(items.map { it.toJson() })
        favoritesFile.writeText(arr.toString(2), Charsets.UTF_8)
    }

    fun loadHistory(): List<WatchHistoryItem> {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(historyFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(WatchHistoryItem.fromJson(it)) }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(items: List<WatchHistoryItem>) {
        val arr = JSONArray(items.take(100).map { it.toJson() })
        historyFile.writeText(arr.toString(2), Charsets.UTF_8)
    }

    fun loadSearchHistory(): List<String> {
        val raw = prefs.getString("search_history", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "")
                    if (s.isNotBlank()) add(s)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveSearchHistory(items: List<String>) {
        prefs.edit().putString("search_history", JSONArray(items.take(20)).toString()).apply()
    }

    fun loadSettings(): AppSettings {
        val theme = runCatching {
            AppThemeMode.valueOf(prefs.getString("theme_mode", AppThemeMode.DARK.name) ?: AppThemeMode.DARK.name)
        }.getOrDefault(AppThemeMode.DARK)
        val ruleMode = runCatching {
            AppRuleMode.valueOf(prefs.getString("rule_mode", AppRuleMode.VIDEO.name) ?: AppRuleMode.VIDEO.name)
        }.getOrDefault(AppRuleMode.VIDEO)
        val placeholderImageMode = runCatching {
            PlaceholderImageMode.valueOf(
                prefs.getString("placeholder_image_mode", PlaceholderImageMode.AUTO.name) ?: PlaceholderImageMode.AUTO.name
            )
        }.getOrDefault(PlaceholderImageMode.AUTO)
        val playerMode = runCatching {
            PreferredPlayerMode.valueOf(
                prefs.getString("player_mode", PreferredPlayerMode.AUTO.name) ?: PreferredPlayerMode.AUTO.name
            )
        }.getOrDefault(PreferredPlayerMode.AUTO)
        val speed = prefs.getFloat("playback_speed", 1.0f)
        val autoResume = prefs.getBoolean("auto_resume", true)
        val ua = prefs.getString("custom_ua", AppSettings.DEFAULT_UA) ?: AppSettings.DEFAULT_UA
        val (globalBg, pageBgs) = loadBackgroundSettings()
        return AppSettings(
            themeMode = theme,
            ruleMode = ruleMode,
            placeholderImageMode = placeholderImageMode,
            preferredPlayerMode = playerMode,
            defaultPlaybackSpeed = speed,
            autoResumeProgress = autoResume,
            customUserAgent = ua,
            globalBackground = globalBg,
            pageBackgrounds = pageBgs,
            homeDataSource = HomeDataSourceConfig.fromJson(prefs.getString("home_data_source", null)),
            homeRuleColumns = decodeColumnMap(prefs.getString("home_rule_columns", null)),
            homeApiColumns = prefs.getInt("home_api_columns", 0),
            homeRuleConversions = decodeStringMap(prefs.getString("home_rule_conversions", null)),
            homeApiConversion = prefs.getString("home_api_conversion", "").orEmpty(),
        )
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putString("theme_mode", settings.themeMode.name)
            .putString("rule_mode", settings.ruleMode.name)
            .putString("placeholder_image_mode", settings.placeholderImageMode.name)
            .putString("player_mode", settings.preferredPlayerMode.name)
            .putFloat("playback_speed", settings.defaultPlaybackSpeed)
            .putBoolean("auto_resume", settings.autoResumeProgress)
            .putString("custom_ua", settings.customUserAgent)
            .putString("background_settings", encodeBackgroundSettings(settings))
            .putString("home_data_source", settings.homeDataSource.toJson().toString())
            .putString("home_rule_columns", JSONObject().apply {
                settings.homeRuleColumns.forEach { (id, cols) -> put(id, cols) }
            }.toString())
            .putInt("home_api_columns", settings.homeApiColumns)
            .putString("home_rule_conversions", JSONObject().apply {
                settings.homeRuleConversions.forEach { (id, json) -> put(id, json) }
            }.toString())
            .putString("home_api_conversion", settings.homeApiConversion)
            .apply()
    }

    private fun encodeBackgroundSettings(settings: AppSettings): String {
        val pages = JSONObject()
        settings.pageBackgrounds.forEach { (key, value) -> pages.put(key, value.toJson()) }
        return JSONObject().apply {
            put("global", settings.globalBackground.copy(followGlobal = false).toJson())
            put("pages", pages)
        }.toString()
    }

    private fun loadBackgroundSettings(): Pair<PageBackgroundConfig, Map<String, PageBackgroundConfig>> {
        val raw = prefs.getString("background_settings", null) ?: return PageBackgroundConfig(followGlobal = false) to emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val global = PageBackgroundConfig.fromJson(root.optJSONObject("global")).copy(followGlobal = false)
            val pagesObj = root.optJSONObject("pages")
            val pages = linkedMapOf<String, PageBackgroundConfig>()
            if (pagesObj != null) {
                val keys = pagesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    pages[key] = PageBackgroundConfig.fromJson(pagesObj.optJSONObject(key))
                }
            }
            global to pages
        }.getOrDefault(PageBackgroundConfig(followGlobal = false) to emptyMap())
    }

    fun importBackgroundImage(uri: Uri): String? {
        return runCatching {
            val dir = File(context.filesDir, "backgrounds").apply { mkdirs() }
            val dest = File(dir, "bg_" + System.currentTimeMillis() + ".img")
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (!dest.exists() || dest.length() <= 0L) {
                dest.delete()
                null
            } else {
                dest.absolutePath
            }
        }.getOrNull()
    }

    fun deleteBackgroundImageIfUnused(path: String, settings: AppSettings) {
        if (path.isBlank()) return
        val used = settings.globalBackground.imagePath == path ||
            settings.pageBackgrounds.values.any { it.imagePath == path }
        if (!used) {
            runCatching { File(path).takeIf { it.exists() }?.delete() }
        }
    }

    fun backgroundFiles(): List<File> {
        val dir = File(context.filesDir, "backgrounds")
        return dir.listFiles()?.filter { it.isFile }.orEmpty()
    }

    fun usedBackgroundPaths(settings: AppSettings): Set<String> {
        val used = mutableSetOf<String>()
        if (settings.globalBackground.imagePath.isNotBlank()) used += settings.globalBackground.imagePath
        settings.pageBackgrounds.values.forEach { if (it.imagePath.isNotBlank()) used += it.imagePath }
        return used
    }

    fun deleteUnusedBackgroundFiles(settings: AppSettings): Long {
        val used = usedBackgroundPaths(settings)
        var freed = 0L
        backgroundFiles().forEach { file ->
            if (file.absolutePath !in used) {
                val size = file.length()
                if (file.delete()) freed += size
            }
        }
        return freed
    }

    private fun decodeColumnMap(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = linkedMapOf<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optInt(key, 0)
                if (value in 1..3) result[key] = value
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = linkedMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optString(key, "")
                if (value.isNotBlank()) result[key] = value
            }
            result
        }.getOrDefault(emptyMap())
    }
}
