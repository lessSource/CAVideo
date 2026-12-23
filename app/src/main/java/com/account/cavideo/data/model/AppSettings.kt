package com.account.cavideo.data.model

import org.json.JSONObject

enum class AppThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色模式"),
    DARK("深色模式"),
}

enum class AppRuleMode(val label: String) {
    VIDEO("视频"),
    BROWSE("浏览");

    companion object {
        /** 使用浏览布局的站点前缀（规则名第一个 - 之前的部分，小写），例如 "xxx"；其余站点默认视频类型 */
        val BROWSE_PREFIXES: Set<String> = setOf("vip", "whats")

        fun fromPrefix(prefix: String?): AppRuleMode {
            val key = prefix?.trim()?.lowercase().orEmpty()
            return if (key.isNotEmpty() && key in BROWSE_PREFIXES) BROWSE else VIDEO
        }

        fun fromRuleName(ruleName: String?): AppRuleMode {
            val name = ruleName?.trim().orEmpty()
            return fromPrefix(if ('-' in name) name.substringBefore('-') else name)
        }
    }
}

enum class PlaceholderImageMode(val label: String) {
    AUTO("自动"),
    LANDSCAPE("横向"),
    PORTRAIT("纵向"),
}

enum class PreferredPlayerMode(val label: String) {
    AUTO("智能识别"),
    NATIVE("优先原生播放器"),
    WEBVIEW("优先网页内嵌"),
}

enum class BackgroundKind {
    NONE,
    PRESET,
    IMAGE,
}

enum class BackgroundBlur(val label: String) {
    NONE("无"),
    LIGHT("轻度"),
    MEDIUM("中度"),
}

enum class BackgroundPage(val key: String, val label: String) {
    HOME("home", "发现页"),
    SEARCH("search", "搜索页"),
    RECORD("record", "记录页"),
    DETAIL("detail", "详情页"),
    MINE("mine", "我的页"),
}

enum class BackgroundPreset(
    val id: String,
    val label: String,
    val darkColors: List<Long>,
    val lightColors: List<Long>,
) {
    MIDNIGHT(
        "midnight",
        "午夜星海",
        listOf(0xFF070B1A, 0xFF132044, 0xFF1B2F6B),
        listOf(0xFFE7ECFA, 0xFFD5DFF8, 0xFFC3D0F4),
    ),
    AURORA(
        "aurora",
        "极光紫蓝",
        listOf(0xFF120B24, 0xFF2A1B5E, 0xFF163A6B),
        listOf(0xFFF0E9FF, 0xFFDCD4FF, 0xFFD3E6FF),
    ),
    AMBER(
        "amber",
        "暖暮琥珀",
        listOf(0xFF1C1008, 0xFF4A2710, 0xFF7A3E16),
        listOf(0xFFFFF4E8, 0xFFFFE2C4, 0xFFFFD0A8),
    ),
    FOREST(
        "forest",
        "深林翡翠",
        listOf(0xFF071410, 0xFF0E3328, 0xFF145C45),
        listOf(0xFFE7F7F0, 0xFFD0EFE3, 0xFFB7E4D2),
    ),
    ROSE(
        "rose",
        "霞光玫紫",
        listOf(0xFF1A0B16, 0xFF4A1838, 0xFF6D2458),
        listOf(0xFFFFEEF6, 0xFFFBD9EA, 0xFFF3D4FF),
    );

    companion object {
        fun fromId(id: String): BackgroundPreset? = entries.firstOrNull { it.id == id }
    }
}

data class PageBackgroundConfig(
    val kind: BackgroundKind = BackgroundKind.NONE,
    val presetId: String = "",
    val imagePath: String = "",
    val overlayOpacity: Float = 0.38f,
    val blur: BackgroundBlur = BackgroundBlur.NONE,
    val followGlobal: Boolean = true,
) {
    val isActive: Boolean
        get() = when (kind) {
            BackgroundKind.NONE -> false
            BackgroundKind.PRESET -> BackgroundPreset.fromId(presetId) != null
            BackgroundKind.IMAGE -> imagePath.isNotBlank()
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("kind", kind.name)
        put("presetId", presetId)
        put("imagePath", imagePath)
        put("overlayOpacity", overlayOpacity.toDouble())
        put("blur", blur.name)
        put("followGlobal", followGlobal)
    }

    companion object {
        fun fromJson(obj: JSONObject?): PageBackgroundConfig {
            if (obj == null) return PageBackgroundConfig()
            val kind = runCatching { BackgroundKind.valueOf(obj.optString("kind", BackgroundKind.NONE.name)) }
                .getOrDefault(BackgroundKind.NONE)
            val blur = runCatching { BackgroundBlur.valueOf(obj.optString("blur", BackgroundBlur.NONE.name)) }
                .getOrDefault(BackgroundBlur.NONE)
            return PageBackgroundConfig(
                kind = kind,
                presetId = obj.optString("presetId", ""),
                imagePath = obj.optString("imagePath", ""),
                overlayOpacity = obj.optDouble("overlayOpacity", 0.38).toFloat().coerceIn(0f, 0.85f),
                blur = blur,
                followGlobal = obj.optBoolean("followGlobal", true),
            )
        }
    }
}

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val ruleMode: AppRuleMode = AppRuleMode.VIDEO,
    val placeholderImageMode: PlaceholderImageMode = PlaceholderImageMode.AUTO,
    val preferredPlayerMode: PreferredPlayerMode = PreferredPlayerMode.AUTO,
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoResumeProgress: Boolean = true,
    val customUserAgent: String = DEFAULT_UA,
    val globalBackground: PageBackgroundConfig = PageBackgroundConfig(followGlobal = false),
    val pageBackgrounds: Map<String, PageBackgroundConfig> = emptyMap(),
    val homeDataSource: HomeDataSourceConfig = HomeDataSourceConfig(),
    /** 按规则 id 保存的首页手动列数；没有记录表示跟随默认 */
    val homeRuleColumns: Map<String, Int> = emptyMap(),
    /** 自定义接口首页的手动列数；0 表示跟随默认（2 列） */
    val homeApiColumns: Int = 0,
    /** 按规则 id 保存的首页转换模型 JSON */
    val homeRuleConversions: Map<String, String> = emptyMap(),
    /** 自定义接口的首页转换模型 JSON，空表示未配置 */
    val homeApiConversion: String = "",
) {
    fun homeColumnsFor(rules: List<SavedWebParserRule>): Int {
        return when (homeDataSource.mode) {
            HomeDataSourceMode.RULE -> {
                val manual = homeRuleColumns[homeDataSource.ruleId]
                if (manual != null && manual in 1..3) {
                    manual
                } else {
                    val name = rules.firstOrNull { it.id == homeDataSource.ruleId }?.name.orEmpty()
                    defaultRuleColumns(name)
                }
            }
            HomeDataSourceMode.API -> if (homeApiColumns in 1..3) homeApiColumns else 2
            HomeDataSourceMode.NONE -> 2
        }
    }

    fun backgroundFor(page: BackgroundPage): PageBackgroundConfig {
        val override = pageBackgrounds[page.key]
        return if (override == null || override.followGlobal) globalBackground else override
    }

    fun pageOverride(page: BackgroundPage): PageBackgroundConfig {
        return pageBackgrounds[page.key] ?: PageBackgroundConfig(followGlobal = true)
    }

    companion object {
        const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
    }
}

/** 规则首页默认列数：名称以 whats 开头（忽略大小写和首尾空格）为 1 列，其余 2 列。 */
fun defaultRuleColumns(ruleName: String): Int {
    return if (ruleName.trim().lowercase().startsWith("whats")) 1 else 2
}
