package com.account.cavideo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.account.cavideo.ui.theme.LocalDarkTheme

/** 玻璃胶囊表面：半透明底色透出后面内容，叠加顶部高光与细描边、柔和阴影 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(percent = 50),
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = LocalDarkTheme.current
    val base = MaterialTheme.colorScheme.surface.copy(alpha = 1f)
    val tint = if (dark) base.copy(alpha = 0.62f) else base.copy(alpha = 0.68f)
    val highlight = Color.White.copy(alpha = if (dark) 0.10f else 0.45f)
    val stroke = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.14f else 0.56f),
            Color.White.copy(alpha = if (dark) 0.06f else 0.30f),
        ),
    )
    Box(
        modifier = modifier
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.18f),
                spotColor = Color.Black.copy(alpha = 0.22f),
            )
            .clip(shape)
            .background(tint)
            .background(Brush.verticalGradient(listOf(highlight, Color.Transparent)))
            .border(0.5.dp, stroke, shape),
        content = content,
    )
}
