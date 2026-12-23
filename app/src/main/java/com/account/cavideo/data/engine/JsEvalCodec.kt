package com.account.cavideo.data.engine

import org.json.JSONObject

/** evaluateJavascript / JSON 字符串字面量解码，供 JS 渲染与单测共用。 */
object JsEvalCodec {
    fun decodeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching {
            JSONObject("{\"v\":$raw}").getString("v")
        }.getOrElse {
            raw.trim().removeSurrounding("\"")
                .replace("\\n", "\n")
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
        }
    }
}
