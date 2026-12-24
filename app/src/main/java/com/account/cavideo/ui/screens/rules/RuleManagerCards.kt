package com.account.cavideo.ui.screens.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import com.account.cavideo.ui.components.GlassDropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.ui.components.GlassSurface

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SiteSourceCard(
    source: SiteSource,
    isHome: Boolean,
    canMoveUp: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSetHome: () -> Unit,
    onTest: () -> Unit,
    onEditDomain: () -> Unit,
    onEditJson: () -> Unit,
    onDuplicate: () -> Unit,
    onMoveTop: () -> Unit,
    onMoveUp: () -> Unit,
    onExportJson: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dim = if (source.enabled) 1f else 0.55f
    GlassSurface(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.alpha(dim)) { ParseTypeBadge(source.primaryParseType) }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f).alpha(dim), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        source.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isHome) SourcePill("首页", scheme.primary, scheme.primary.copy(alpha = 0.14f))
                        SourcePill(source.mode.label)
                        if (!source.enabled) SourcePill("已停用")
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = source.enabled, onCheckedChange = onToggleEnabled)
            }

            // 域名条：点击即可快捷改域名
            DomainStrip(source.baseUrl, onEditDomain, Modifier.alpha(dim))

            if (source.endpoints.isNotEmpty() || source.filters.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.alpha(dim),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    source.endpoints.keys.forEach { SourcePill(it.label, outlined = true) }
                    if (source.filters.isNotEmpty()) {
                        SourcePill("筛选 ${source.filters.size}", scheme.tertiary, scheme.tertiary.copy(alpha = 0.14f))
                    }
                }
            }

            HorizontalDivider(color = scheme.outline.copy(alpha = 0.3f), thickness = 0.6.dp)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionPill("测试", Icons.Rounded.PlayArrow, onTest, primary = true)
                ActionPill("改域名", Icons.Rounded.Edit, onEditDomain)
                if (!isHome) ActionPill("设为首页", Icons.Rounded.Home, onSetHome)
                Spacer(Modifier.weight(1f))
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                            .clickable { menuOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作", tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                    GlassDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        MenuItem("编辑完整 JSON", Icons.Rounded.EditNote) { menuOpen = false; onEditJson() }
                        MenuItem("复制一份站点源", Icons.Rounded.ContentCopy) { menuOpen = false; onDuplicate() }
                        if (canMoveUp) {
                            MenuItem("置顶", Icons.Rounded.VerticalAlignTop) { menuOpen = false; onMoveTop() }
                            MenuItem("上移", Icons.Rounded.KeyboardArrowUp) { menuOpen = false; onMoveUp() }
                        }
                        MenuItem("导出 JSON", Icons.Rounded.IosShare) { menuOpen = false; onExportJson() }
                        HorizontalDivider()
                        MenuItem("删除", Icons.Rounded.DeleteOutline, tint = scheme.error) { menuOpen = false; onDelete() }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DomainStrip(baseUrl: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surfaceVariant.copy(alpha = 0.45f))
            .border(0.6.dp, scheme.outline.copy(alpha = 0.4f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Link, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            baseUrl.ifBlank { "未设置域名，点击填写" },
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Rounded.Edit, contentDescription = "改域名", tint = scheme.primary, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun MenuItem(text: String, icon: ImageVector, tint: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, color = tint) },
        leadingIcon = { Icon(icon, null, tint = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = onClick,
    )
}

@Composable
private fun ActionPill(text: String, icon: ImageVector, onClick: () -> Unit, primary: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(shape)
            .background(if (primary) scheme.primary else scheme.surfaceVariant.copy(alpha = 0.55f))
            .then(if (primary) Modifier else Modifier.border(0.8.dp, scheme.outline.copy(alpha = 0.55f), shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (primary) Color.White else scheme.onSurface
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, color = fg, maxLines = 1)
    }
}
