package com.account.cavideo.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.account.cavideo.data.model.AppThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = AccentIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF272B59),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = AccentRose,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF4C1D2F),
    onSecondaryContainer = Color(0xFFFFE4E6),
    tertiary = AccentAmber,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceTint = AccentIndigo,
    inverseSurface = Color(0xFFE3E8F2),
    inverseOnSurface = Color(0xFF1A2030),
    inversePrimary = Color(0xFF4F46E5),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF5C1A22),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = DarkCardBorder,
    outlineVariant = DarkOutlineVariant,
    scrim = Color.Black,
    surfaceBright = Color(0xFF2A3346),
    surfaceDim = DarkBackground,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFFE11D48),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE4E6),
    onSecondaryContainer = Color(0xFF881337),
    tertiary = Color(0xFFD97706),
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceTint = Color(0xFF4F46E5),
    inverseSurface = Color(0xFF1E2533),
    inverseOnSurface = Color(0xFFF1F4FA),
    inversePrimary = Color(0xFFA5B4FC),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = LightCardBorder,
    outlineVariant = LightOutlineVariant,
    scrim = Color.Black,
    surfaceBright = LightSurface,
    surfaceDim = Color(0xFFD9DFEA),
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
)

/**
 * 当前是否为深色主题。由 CAVideoTheme 根据应用内主题设置（跟随系统 / 深色 / 浅色）提供，
 * 页面不要再用 background 的亮度去推断：开启自定义页面背景后 background 会被置为透明，亮度恒为 0。
 */
val LocalDarkTheme = staticCompositionLocalOf { true }

@Composable
fun CAVideoTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            // 窗口底色跟随应用主题，页面切换、转场或系统栏区域不会露出浅色底
            window.setBackgroundDrawable(
                ColorDrawable(if (darkTheme) 0xFF0B0E14.toInt() else 0xFFF5F7FB.toInt()),
            )
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
    ) {
        // MaterialTheme 本身不会设置默认文字/图标颜色，LocalContentColor 默认为黑色。
        // 只有 Surface / Scaffold 内部才会改成 onSurface；直接放在 Box 里的二级页
        // （外观设置、播放器设置、规则管理等）里没写 color 的 Text 在深色下就是黑色。
        // 这里把默认内容色统一设为当前主题的 onBackground。
        CompositionLocalProvider(
            LocalDarkTheme provides darkTheme,
            LocalContentColor provides colorScheme.onBackground,
        ) {
            content()
        }
    }
}
