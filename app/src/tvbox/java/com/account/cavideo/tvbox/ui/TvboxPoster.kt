package com.account.cavideo.tvbox.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.account.cavideo.ui.components.ImagePlaceholder
import com.account.cavideo.ui.components.rememberPlaceholderPainter

/**
 * 影视仓海报：加载中、失败、无图时显示项目统一占位图。
 * 与主应用一致：多列列表用纵向占位图，1 列列表用横向占位图；设置里指定了方向时跟随设置。
 */
@Composable
internal fun TvboxPoster(
    url: String?,
    portraitPlaceholder: Boolean,
    modifier: Modifier = Modifier,
) {
    if (url.isNullOrBlank()) {
        ImagePlaceholder(modifier = modifier, portraitContainer = portraitPlaceholder)
        return
    }
    val placeholder = rememberPlaceholderPainter(portraitContainer = portraitPlaceholder)
    val context = LocalContext.current
    val parsed = remember(url) { parseImageUrl(url) }

    val model: Any = remember(parsed) {
        if (parsed.referer == null && parsed.userAgent == null) {
            parsed.url
        } else {
            ImageRequest.Builder(context)
                .data(parsed.url)
                .apply {
                    parsed.referer?.let { addHeader("Referer", it) }
                    parsed.userAgent?.let { addHeader("User-Agent", it) }
                }
                .build()
        }
    }

    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
        placeholder = placeholder,
        error = placeholder,
        fallback = placeholder,
    )
}


private data class ParsedImageUrl(
    val url: String,
    val referer: String? = null,
    val userAgent: String? = null,
)

private fun parseImageUrl(raw: String): ParsedImageUrl {
    val atIndex = raw.indexOf('@')
    if (atIndex == -1) return ParsedImageUrl(url = raw)

    val url = raw.substring(0, atIndex)
    var referer: String? = null
    var userAgent: String? = null

    var rest = raw.substring(atIndex + 1)
    while (rest.isNotEmpty()) {
        when {
            rest.startsWith("Referer=") -> {
                val valueStart = "Referer=".length
                val nextAt = rest.indexOf('@', valueStart)
                referer = if (nextAt == -1) rest.substring(valueStart)
                else rest.substring(valueStart, nextAt)
                rest = if (nextAt == -1) "" else rest.substring(nextAt + 1)
            }

            rest.startsWith("User-Agent=") -> {
                val valueStart = "User-Agent=".length
                val nextAt = rest.indexOf('@', valueStart)
                userAgent = if (nextAt == -1) rest.substring(valueStart)
                else rest.substring(valueStart, nextAt)
                rest = if (nextAt == -1) "" else rest.substring(nextAt + 1)
            }

            else -> {
                val nextAt = rest.indexOf('@')
                rest = if (nextAt == -1) "" else rest.substring(nextAt + 1)
            }
        }
    }

    return ParsedImageUrl(url = url, referer = referer, userAgent = userAgent)
}