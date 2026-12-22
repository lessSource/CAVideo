package com.account.cavideo.ui.player.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.EpisodeItem
import com.account.cavideo.data.model.PlaySource
import com.account.cavideo.ui.player.logic.PlayerPlaybackLogic
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentIndigo

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerSourceAndEpisodeCard(
    sources: List<PlaySource>,
    currentUrl: String,
    currentEpisodeName: String,
    currentIndex: Int,
    episodes: List<EpisodeItem>,
    reverseEpisodes: Boolean,
    onToggleReverse: () -> Unit,
    onSelectEpisode: (EpisodeItem, Int) -> Unit,
) {
    val resolvedActive = remember(sources, currentUrl, currentEpisodeName, episodes, currentIndex) {
        PlayerPlaybackLogic.resolveActiveSourceAndEpisode(
            sources = sources,
            currentUrl = currentUrl,
            currentEpisodeName = currentEpisodeName,
            flatEpisodes = episodes,
            currentFlatIndex = currentIndex,
        )
    }
    val resolvedSourceIdx = resolvedActive.first.coerceIn(0, sources.lastIndex)
    val resolvedEpisodeIdxInSource = resolvedActive.second
    var selectedSource by remember(sources, currentUrl, resolvedSourceIdx) { mutableIntStateOf(resolvedSourceIdx) }
    val safeSource = selectedSource.coerceIn(0, sources.lastIndex)
    val sourceEpisodes = sources[safeSource].episodes
    val activeEpisodes = remember(sourceEpisodes, reverseEpisodes) {
        val indexed = sourceEpisodes.mapIndexed { origIdx, ep -> origIdx to ep }
        if (reverseEpisodes) indexed.reversed() else indexed
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(15.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(AccentIndigo),
                    )
                    Text(
                        text = "选集",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = PlayerPlaybackLogic.buildEpisodeProgressLabel(
                            total = activeEpisodes.size,
                            currentIndex = if (safeSource == resolvedSourceIdx) resolvedEpisodeIdxInSource else -1,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (activeEpisodes.size > 1) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleReverse)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            Icons.Rounded.SwapVert,
                            contentDescription = "倒序",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = if (reverseEpisodes) "正序" else "倒序",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (sources.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sources.forEachIndexed { idx, src ->
                        val selected = idx == safeSource
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedSource = idx },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) AccentIndigo else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        ) {
                            Text(
                                text = src.name.ifBlank { "播放源${idx + 1}" },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                activeEpisodes.forEach { (origIdx, ep) ->
                    val active = safeSource == resolvedSourceIdx && origIdx == resolvedEpisodeIdxInSource
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (active) 1.5.dp else 0.8.dp,
                                color = if (active) AccentEmerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable(enabled = ep.url.isNotBlank()) {
                                val flatIndex = PlayerPlaybackLogic.resolveCurrentEpisodeIndex(
                                    episodes = episodes,
                                    pageUrl = ep.url,
                                    episodeName = ep.name,
                                )
                                onSelectEpisode(ep, if (flatIndex >= 0) flatIndex else origIdx)
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) AccentEmerald.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    ) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = ep.name.ifBlank { "第${origIdx + 1}集" },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) AccentEmerald else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
