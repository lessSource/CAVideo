package com.account.cavideo.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.account.cavideo.data.model.PlaceholderImageMode

/** 占位图选用方式，由 CAVideoApp 从设置同步 */
val LocalPlaceholderImageMode = staticCompositionLocalOf { PlaceholderImageMode.AUTO }

private val placeholderCache = arrayOfNulls<ImageBitmap>(2)

private fun placeholderBitmap(context: Context, portrait: Boolean): ImageBitmap? {
    val index = if (portrait) 1 else 0
    placeholderCache[index]?.let { return it }
    val asset = if (portrait) "icon_placeholder_portrait.png" else "icon_placeholder_landscape.png"
    return synchronized(placeholderCache) {
        placeholderCache[index] ?: runCatching {
            context.applicationContext.assets.open(asset).use {
                BitmapFactory.decodeStream(it)?.asImageBitmap()
            }
        }.getOrNull()?.also { placeholderCache[index] = it }
    }
}

/** 按设置选用横向或纵向占位图；自动时由容器方向决定（高大于宽用纵向，否则横向）。 */
@Composable
private fun placeholderPainter(portraitContainer: Boolean): Painter? {
    val portrait = when (LocalPlaceholderImageMode.current) {
        PlaceholderImageMode.LANDSCAPE -> false
        PlaceholderImageMode.PORTRAIT -> true
        PlaceholderImageMode.AUTO -> portraitContainer
    }
    return placeholderBitmap(LocalContext.current, portrait)?.let { BitmapPainter(it) }
}

/** 铺满整屏的容器（页面背景）使用，按屏幕方向判断。 */
@Composable
fun rememberPlaceholderPainter(): Painter? {
    val configuration = LocalConfiguration.current
    return placeholderPainter(configuration.screenHeightDp > configuration.screenWidthDp)
}

/** 容器方向已知时使用，可同步用于 Coil 的 placeholder / error / fallback。 */
@Composable
fun rememberPlaceholderPainter(portraitContainer: Boolean): Painter? = placeholderPainter(portraitContainer)

/** 空白地址或加载失败时直接显示的占位图；容器方向未知时按实际布局尺寸判断。 */
@Composable
fun ImagePlaceholder(
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    portraitContainer: Boolean? = null,
) {
    if (portraitContainer != null) {
        val painter = placeholderPainter(portraitContainer) ?: return
        Image(painter = painter, contentDescription = null, contentScale = contentScale, modifier = modifier)
    } else {
        BoxWithConstraints(modifier = modifier) {
            val configuration = LocalConfiguration.current
            val portrait = if (constraints.hasBoundedWidth && constraints.hasBoundedHeight) {
                maxHeight > maxWidth
            } else {
                configuration.screenHeightDp > configuration.screenWidthDp
            }
            val painter = placeholderPainter(portrait) ?: return@BoxWithConstraints
            Image(painter = painter, contentDescription = null, contentScale = contentScale, modifier = Modifier.matchParentSize())
        }
    }
}
