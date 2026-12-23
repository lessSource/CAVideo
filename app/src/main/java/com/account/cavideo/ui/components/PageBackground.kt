package com.account.cavideo.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.account.cavideo.data.model.BackgroundBlur
import com.account.cavideo.data.model.BackgroundKind
import com.account.cavideo.data.model.BackgroundPreset
import com.account.cavideo.data.model.PageBackgroundConfig
import com.account.cavideo.ui.theme.LocalDarkTheme
import java.io.File

val LocalPageBackgroundActive = compositionLocalOf { false }

@Composable
fun Modifier.pageRootBackground(): Modifier {
    return if (LocalPageBackgroundActive.current) {
        this.background(Color.Transparent)
    } else {
        this.background(MaterialTheme.colorScheme.background)
    }
}

@Composable
fun PageBackgroundContainer(
    config: PageBackgroundConfig,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val active = config.isActive
    // 用主题提供的深浅标记；background 在自定义背景开启时是透明的，不能用它的亮度判断
    val dark = LocalDarkTheme.current
    val scheme = MaterialTheme.colorScheme
    val tuned = if (active) {
        scheme.copy(
            surface = scheme.surface.copy(alpha = 0.78f),
            surfaceVariant = scheme.surfaceVariant.copy(alpha = 0.70f),
            background = Color.Transparent,
        )
    } else scheme

    CompositionLocalProvider(LocalPageBackgroundActive provides active) {
        MaterialTheme(colorScheme = tuned, typography = MaterialTheme.typography) {
        Box(modifier = modifier.fillMaxSize()) {
            // 最底层始终是不透明的主题背景，页面切换或背景图带透明区域时不会透出下层页面
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scheme.background),
            )
            if (active) {
                BackgroundLayer(config = config, dark = dark)
                val scrim = if (dark) Color.Black else Color.White
                val blurBoost = when (config.blur) {
                    BackgroundBlur.NONE -> 0f
                    BackgroundBlur.LIGHT -> if (Build.VERSION.SDK_INT >= 31) 0.04f else 0.12f
                    BackgroundBlur.MEDIUM -> if (Build.VERSION.SDK_INT >= 31) 0.08f else 0.22f
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scrim.copy(alpha = (config.overlayOpacity + blurBoost).coerceIn(0f, 0.9f))),
                )
            }
            content()
        }
        }
    }
}

@Composable
private fun BackgroundLayer(config: PageBackgroundConfig, dark: Boolean) {
    val blurModifier = if (Build.VERSION.SDK_INT >= 31) {
        when (config.blur) {
            BackgroundBlur.NONE -> Modifier
            BackgroundBlur.LIGHT -> Modifier.blur(10.dp)
            BackgroundBlur.MEDIUM -> Modifier.blur(22.dp)
        }
    } else {
        Modifier
    }

    when (config.kind) {
        BackgroundKind.PRESET -> {
            val preset = BackgroundPreset.fromId(config.presetId) ?: return
            val colors = (if (dark) preset.darkColors else preset.lightColors).map { Color(it) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
                    .background(Brush.linearGradient(colors)),
            )
        }
        BackgroundKind.IMAGE -> {
            val file = File(config.imagePath)
            val placeholder = rememberPlaceholderPainter()
            AsyncImage(
                model = file.takeIf { it.exists() },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier),
                placeholder = placeholder,
                error = placeholder,
                fallback = placeholder,
            )
        }
        BackgroundKind.NONE -> Unit
    }
}

fun presetBrush(preset: BackgroundPreset, dark: Boolean): Brush {
    val colors = (if (dark) preset.darkColors else preset.lightColors).map { Color(it) }
    return Brush.linearGradient(colors)
}
