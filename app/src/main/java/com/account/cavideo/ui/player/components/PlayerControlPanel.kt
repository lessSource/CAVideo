package com.account.cavideo.ui.player.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoLabel
import com.account.cavideo.ui.components.GlassDropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.ui.components.StatusPill
import com.account.cavideo.ui.player.logic.PlaybackMode
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerVideoInfoSection(
    videoItem: VideoItem,
    activeEpisodeName: String,
    playbackMode: PlaybackMode,
    desc: String,
    expandDesc: Boolean,
    onToggleExpandDesc: () -> Unit,
) {
    var descOverflow by remember(desc) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = videoItem.name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusPill(
                text = activeEpisodeName,
                backgroundColor = AccentIndigo.copy(alpha = 0.16f),
                textColor = AccentIndigo,
            )
            StatusPill(
                text = playbackMode.label,
                backgroundColor = AccentEmerald.copy(alpha = 0.14f),
                textColor = AccentEmerald,
            )
            if (videoItem.groupLabel.isNotBlank()) {
                StatusPill(text = videoItem.groupLabel)
            }
            if (videoItem.displayBadge.isNotBlank()) {
                StatusPill(
                    text = videoItem.displayBadge,
                    backgroundColor = AccentRose.copy(alpha = 0.16f),
                    textColor = AccentRose,
                )
            }
            if (videoItem.date.isNotBlank()) {
                StatusPill(
                    text = videoItem.date,
                    backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (desc.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expandDesc) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result ->
                        if (!expandDesc) descOverflow = result.hasVisualOverflow
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { if (descOverflow || expandDesc) onToggleExpandDesc() },
                )
                if (descOverflow || expandDesc) {
                    Text(
                        text = if (expandDesc) "收起" else "展开",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onToggleExpandDesc)
                            .padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlayerModeAndActionToolbar(
    playbackMode: PlaybackMode,
    playbackSpeed: Float,
    canPrev: Boolean,
    canNext: Boolean,
    onSelectMode: (PlaybackMode) -> Unit,
    onReloadWeb: () -> Unit,
    onPrevEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onMiniWindow: () -> Unit,
    onDirectExit: () -> Unit,
) {
    var showSpeedMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                ModeSegmentChip(
                    label = PlaybackMode.NATIVE.label,
                    icon = Icons.Rounded.PlayCircle,
                    selected = playbackMode == PlaybackMode.NATIVE,
                    onClick = { onSelectMode(PlaybackMode.NATIVE) },
                    modifier = Modifier.weight(1f),
                )
                ModeSegmentChip(
                    label = PlaybackMode.WEB_EXTRACT.label,
                    icon = Icons.Rounded.VideoLabel,
                    selected = playbackMode == PlaybackMode.WEB_EXTRACT,
                    onClick = { onSelectMode(PlaybackMode.WEB_EXTRACT) },
                    modifier = Modifier.weight(1f),
                )
                ModeSegmentChip(
                    label = PlaybackMode.WEB_FULL.label,
                    icon = Icons.Rounded.Language,
                    selected = playbackMode == PlaybackMode.WEB_FULL,
                    onClick = { onSelectMode(PlaybackMode.WEB_FULL) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (playbackMode != PlaybackMode.NATIVE) {
                Surface(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onReloadWeb),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "刷新网页",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuickActionChip(
                icon = Icons.Rounded.SkipPrevious,
                label = "上一集",
                enabled = canPrev,
                onClick = onPrevEpisode,
            )
            QuickActionChip(
                icon = Icons.Rounded.SkipNext,
                label = "下一集",
                enabled = canNext,
                accent = AccentIndigo,
                onClick = onNextEpisode,
            )
            if (playbackMode == PlaybackMode.NATIVE) {
                Box {
                    QuickActionChip(
                        icon = Icons.Rounded.Speed,
                        label = "${playbackSpeed}x",
                        enabled = true,
                        onClick = { showSpeedMenu = true },
                    )
                    SpeedDropdownMenu(
                        expanded = showSpeedMenu,
                        currentSpeed = playbackSpeed,
                        onDismiss = { showSpeedMenu = false },
                        onSelect = {
                            onSelectSpeed(it)
                            showSpeedMenu = false
                        },
                    )
                }
            }
            QuickActionChip(
                icon = Icons.Rounded.PictureInPictureAlt,
                label = "小窗播放",
                enabled = true,
                onClick = onMiniWindow,
            )
            QuickActionChip(
                icon = Icons.Rounded.Close,
                label = "退出播放",
                enabled = true,
                outlined = true,
                onClick = onDirectExit,
            )
        }
    }
}

@Composable
private fun ModeSegmentChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) AccentIndigo else Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QuickActionChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    accent: Color? = null,
    outlined: Boolean = false,
) {
    val contentColor = when {
        outlined && enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        accent != null -> accent
        else -> MaterialTheme.colorScheme.onSurface
    }
    val bgColor = when {
        outlined -> Color.Transparent
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        accent != null -> accent.copy(alpha = 0.13f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (outlined) {
                    Modifier.border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 0.45f else 0.2f),
                        RoundedCornerShape(10.dp),
                    )
                } else {
                    Modifier
                }
            )
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(15.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SpeedDropdownMenu(
    expanded: Boolean,
    currentSpeed: Float,
    onDismiss: () -> Unit,
    onSelect: (Float) -> Unit,
) {
    GlassDropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
            DropdownMenuItem(
                text = { Text("${spd}x${if (spd == currentSpeed) " ✓" else ""}") },
                onClick = { onSelect(spd) },
            )
        }
    }
}

