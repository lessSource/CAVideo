package com.account.cavideo.ui.screens.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.account.cavideo.data.model.SiteParseType
import com.account.cavideo.ui.theme.AccentAmber
import com.account.cavideo.ui.theme.AccentCyan
import com.account.cavideo.ui.theme.AccentIndigo

/** 解析类型的语义色：HTML 靛蓝、JSON 青色、MacCMS 琥珀 */
internal fun parseTypeColor(type: SiteParseType): Color = when (type) {
    SiteParseType.HTML -> AccentIndigo
    SiteParseType.JSON -> AccentCyan
    SiteParseType.MACCMS -> AccentAmber
}

/** 左侧圆角类型徽章 */
@Composable
internal fun ParseTypeBadge(type: SiteParseType, size: Dp = 44.dp) {
    val color = parseTypeColor(type)
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 3))
            .background(color.copy(alpha = 0.16f))
            .border(0.8.dp, color.copy(alpha = 0.28f), RoundedCornerShape(size / 3)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            type.label,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = if (type == SiteParseType.MACCMS) 10.sp else 12.sp,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SourcePill(
    text: String,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    outlined: Boolean = false,
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (outlined) Color.Transparent else containerColor)
            .then(if (outlined) Modifier.border(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), shape) else Modifier)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = contentColor, maxLines = 1)
    }
}
