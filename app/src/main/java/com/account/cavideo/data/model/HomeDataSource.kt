package com.account.cavideo.data.model

import org.json.JSONObject

enum class HomeDataSourceMode(val label: String) {
    NONE("未配置"),
    RULE("指定规则"),
    API("自定义接口"),
}

data class HomeDataSourceConfig(
    val mode: HomeDataSourceMode = HomeDataSourceMode.NONE,
    val ruleId: String = "",
    val apiUrl: String = "",
    val apiMethod: String = "GET",
    val apiHeaders: String = "",
    val apiBody: String = "",
    val listPath: String = "",
) {
    val isConfigured: Boolean
        get() = when (mode) {
            HomeDataSourceMode.RULE -> ruleId.isNotBlank()
            HomeDataSourceMode.API -> apiUrl.isNotBlank()
            HomeDataSourceMode.NONE -> false
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("mode", mode.name)
        put("ruleId", ruleId)
        put("apiUrl", apiUrl)
        put("apiMethod", apiMethod)
        put("apiHeaders", apiHeaders)
        put("apiBody", apiBody)
        put("listPath", listPath)
    }

    companion object {
        fun fromJson(raw: String?): HomeDataSourceConfig {
            if (raw.isNullOrBlank()) return HomeDataSourceConfig()
            return runCatching {
                val obj = JSONObject(raw)
                val mode = runCatching {
                    HomeDataSourceMode.valueOf(obj.optString("mode", HomeDataSourceMode.NONE.name))
                }.getOrDefault(HomeDataSourceMode.NONE)
                HomeDataSourceConfig(
                    mode = mode,
                    ruleId = obj.optString("ruleId", ""),
                    apiUrl = obj.optString("apiUrl", ""),
                    apiMethod = obj.optString("apiMethod", "GET").uppercase().ifBlank { "GET" },
                    apiHeaders = obj.optString("apiHeaders", ""),
                    apiBody = obj.optString("apiBody", ""),
                    listPath = obj.optString("listPath", ""),
                )
            }.getOrDefault(HomeDataSourceConfig())
        }
    }
}
