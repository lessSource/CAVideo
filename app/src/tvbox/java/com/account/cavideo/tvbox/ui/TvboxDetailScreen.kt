package com.account.cavideo.tvbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.ui.components.GlassSurface
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.util.debugPrint

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvboxDetailScreen(
    viewModel: TvboxBrowseViewModel,
    onBack: () -> Unit,
    onPlayReady: (url: String, headers: String, title: String) -> Unit,
) {
    val state by viewModel.detail.collectAsState()
    val play by viewModel.play.collectAsState()
    LaunchedEffect(play.playUrl) {
        val url = play.playUrl
        if (!url.isNullOrBlank()) {
            onPlayReady(url, play.headerJson, play.title)
            viewModel.consumePlayUrl()
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onBack)
                    .padding(6.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    state.vod?.vodName ?: "详情",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.siteName.isNotBlank()) {
                    Text(state.siteName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                state.error != null -> Text(state.error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                state.vod != null -> {
                    val vod = state.vod!!
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                // 详情页海报是竖版，与主应用详情页一致用纵向占位图
                                TvboxPoster(
                                    url = vod.vodPic,
                                    portraitPlaceholder = true,
                                    modifier = Modifier
                                        .width(118.dp)
                                        .height(166.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                    Text(vod.vodName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (vod.vodRemarks.isNotBlank()) Text(vod.vodRemarks, style = MaterialTheme.typography.bodySmall)
                                    if (vod.vodYear.isNotBlank()) Text("年份：" + vod.vodYear, style = MaterialTheme.typography.bodySmall)
                                    if (vod.vodArea.isNotBlank()) Text("地区：" + vod.vodArea, style = MaterialTheme.typography.bodySmall)
                                    if (vod.vodActor.isNotBlank()) Text("演员：" + vod.vodActor, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (vod.vodContent.isNotBlank()) {
                            item {
                                GlassSurface(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(vod.vodContent, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        if (vod.playFrom.isNotEmpty()) {
                            item {
                                Text("线路", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(8.dp))
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    vod.playFrom.forEachIndexed { index, name ->
                                        val selected = index == state.selectedFrom
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable { viewModel.selectPlayFrom(index) }
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                        ) {
                                            Text(name, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Text("剧集", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            val eps = vod.playUrls.getOrNull(state.selectedFrom).orEmpty()
                            if (eps.isEmpty()) {
                                Text("没有可播放的剧集", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val flag = vod.playFrom.getOrNull(state.selectedFrom).orEmpty()
                                    eps.forEachIndexed { index, ep ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable(enabled = !play.loading) {
                                                    viewModel.resolvePlay(flag, eps, index, vod.vodName + " · " + ep.name)
                                                }
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                        ) {
                                            Text(ep.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }
                        play.error?.let { err -> item { Text(err, color = MaterialTheme.colorScheme.error) } }
                    }
                }
            }
            if (play.loading) {
                Box(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
            }
        }
    }
}
