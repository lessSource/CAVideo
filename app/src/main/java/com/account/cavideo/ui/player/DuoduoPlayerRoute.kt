package com.account.cavideo.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.heightIn
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.ui.viewmodel.MainViewModel

@Composable
internal fun PlayerRoute(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onEnterMiniPlayer: () -> Unit,
) {
    val session = remember { viewModel.playerSession }
    val duoduoEntry = remember { viewModel.duoduoDirect.value?.session == session }
    val direct by viewModel.duoduoDirect.collectAsState()

    if (duoduoEntry) {
        DisposableEffect(session) {
            onDispose { viewModel.cancelPendingDuoduo(session) }
        }
    }

    if (duoduoEntry) {
        val current = direct
        if (current == null || current.session != session || current.loading || current.error != null) {
            val error = if (current?.session == session) current.error else null
            val title = if (current?.session == session) current.item.name else ""
            val back = {
                viewModel.cancelPendingDuoduo(session)
                onBack()
            }
            BackHandler(onBack = back)
            Column(
                modifier = Modifier.fillMaxSize().background(Color.Black).statusBarsPadding(),
            ) {
                TextButton(onClick = back, modifier = Modifier.padding(8.dp)) {
                    Text("返回", color = Color.White)
                }
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (title.isNotBlank()) {
                        Text(title, color = Color.White, modifier = Modifier.padding(bottom = 16.dp))
                    }
                    if (error != null) {
                        Text("暂时无法播放", color = Color.White)
                        Text(error, color = Color.LightGray, modifier = Modifier.padding(vertical = 12.dp))
                        if (current?.session == session) {
                            Button(onClick = { viewModel.retryDuoduoDirect() }) { Text("重试") }
                        }
                        OutlinedButton(onClick = back, modifier = Modifier.padding(top = 8.dp)) {
                            Text("返回", color = Color.White)
                        }
                    } else if (current == null || current.session != session) {
                        Text("暂无播放任务", color = Color.White)
                    } else {
                        CircularProgressIndicator()
                        Text("正在加载播放线路…", color = Color.White, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
            return
        }
    }
    PlayerScreen(
        viewModel = viewModel,
        onBack = onBack,
        onEnterMiniPlayer = onEnterMiniPlayer,
    )
}

@Composable
internal fun DuoduoFavoriteButton(viewModel: MainViewModel, item: VideoItem) {
    val favorites by viewModel.favorites.collectAsState()
    val favorite = favorites.any { it.id == item.id }
    TextButton(onClick = { viewModel.toggleFavorite(item) }) {
        Text(if (favorite) "已收藏" else "收藏/追剧")
    }
}

@Composable
internal fun DuoduoLandscapeEpisodes(content: @Composable (dismiss: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxSize()) {
        TextButton(
            onClick = { open = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
                .background(Color.Black.copy(alpha = 0.55f)),
        ) {
            Text("线路 / 选集", color = Color.White)
        }
    }
    if (open) {
        Dialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                content { open = false }
            }
        }
    }
}
