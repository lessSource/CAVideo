package com.account.cavideo.ui.screens

import com.account.cavideo.ui.components.BouncyOverscrollBox

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.account.cavideo.data.model.AppSettings
import com.account.cavideo.data.model.AppThemeMode
import com.account.cavideo.data.model.BackgroundBlur
import com.account.cavideo.data.model.BackgroundKind
import com.account.cavideo.data.model.BackgroundPage
import com.account.cavideo.data.model.BackgroundPreset
import com.account.cavideo.data.model.PageBackgroundConfig
import com.account.cavideo.data.model.PreferredPlayerMode
import com.account.cavideo.ui.components.PageBackgroundContainer
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.components.presetBrush
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel
import java.io.File

@Composable
fun PlayerSettingsScreen(
    settings: AppSettings,
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    var ua by remember(settings.customUserAgent) { mutableStateOf(settings.customUserAgent) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding(),
    ) {
        SettingsPageTopBar(
            title = "播放器设置",
            subtitle = "选择默认播放方式、倍速与续播偏好，修改后立即生效",
            icon = Icons.Rounded.PlayCircle,
            onBack = onBack,
        )
        BouncyOverscrollBox(modifier = Modifier
                .fillMaxWidth()
                .weight(1f)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {

                SheetGroup(title = "播放模式", icon = Icons.Rounded.PlayCircle) {
                    PreferredPlayerMode.entries.forEach { mode ->
                        val selected = settings.preferredPlayerMode == mode
                        SelectableCard(
                            selected = selected,
                            title = mode.label,
                            subtitle = when (mode) {
                                PreferredPlayerMode.AUTO -> "直链用原生播放器，网页地址用内嵌播放并嗅探"
                                PreferredPlayerMode.NATIVE -> "优先使用 Media3 原生播放器"
                                PreferredPlayerMode.WEBVIEW -> "优先使用网页内嵌播放"
                            },
                            icon = when (mode) {
                                PreferredPlayerMode.AUTO -> Icons.Rounded.AutoAwesome
                                PreferredPlayerMode.NATIVE -> Icons.Rounded.PlayCircle
                                PreferredPlayerMode.WEBVIEW -> Icons.Rounded.Language
                            },
                            onClick = {
                                viewModel.updatePlayerSettings(preferredMode = mode)
                            },
                        )
                    }
                }

                SheetGroup(title = "默认倍速", icon = Icons.Rounded.Speed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            val selected = settings.defaultPlaybackSpeed == speed
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                    .clickable { viewModel.updatePlayerSettings(defaultSpeed = speed) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = speedLabel(speed),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                SheetGroup(title = "续播", icon = Icons.Rounded.RestartAlt) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("自动续播上次进度", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "再次打开同一视频时，从上次观看位置继续",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.autoResumeProgress,
                            onCheckedChange = { viewModel.updatePlayerSettings(autoResume = it) },
                        )
                    }
                }

                SheetGroup(title = "请求标识", icon = Icons.Rounded.Language) {
                    OutlinedTextField(
                        value = ua,
                        onValueChange = { ua = it },
                        label = { Text("自定义 User-Agent") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        maxLines = 3,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CapsuleButton(
                            text = "保存 UA",
                            filled = true,
                            onClick = { viewModel.updatePlayerSettings(customUa = ua) },
                        )
                        CapsuleButton(
                            text = "恢复默认",
                            filled = false,
                            onClick = {
                                ua = AppSettings.DEFAULT_UA
                                viewModel.updatePlayerSettings(customUa = AppSettings.DEFAULT_UA)
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun speedLabel(speed: Float): String {
    return if (speed == speed.toInt().toFloat()) speed.toInt().toString() + "x" else speed.toString() + "x"
}

@Composable
private fun SelectableCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = if (selected) 1.6.dp else 0.6.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                shape = RoundedCornerShape(16.dp),
            )
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.surface,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "已选择", tint = MaterialTheme.colorScheme.primary)
        }
    }
}
