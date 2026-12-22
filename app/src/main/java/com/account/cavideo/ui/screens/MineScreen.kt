package com.account.cavideo.ui.screens

import com.account.cavideo.ui.components.BouncyOverscrollBox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.AppThemeMode
import com.account.cavideo.data.model.PreferredPlayerMode
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel

@Composable
fun MineScreen(
    viewModel: MainViewModel,
    onOpenRuleManager: () -> Unit,
    onOpenPlayerSettings: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    onOpenCacheClean: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenHomeSourceSettings: () -> Unit,
    onOpenRecord: () -> Unit,
) {
    val rules by viewModel.rules.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val history by viewModel.watchHistory.collectAsState()
    val settings by viewModel.settings.collectAsState()


    BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .pageRootBackground()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Brand Header Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(AccentIndigo, Color(0xFF8B5CF6), AccentRose)
                            )
                        )
                        .padding(20.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column {
                            Text(
                                text = "CAVideo",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                            )
                            Text(
                                text = "兼容 Vue WorkBench 规则引擎 · 原生影音浏览体验",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            StatBadge("解析规则", rules.size.toString())
                            StatBadge("我的收藏", favorites.size.toString())
                            StatBadge("观看历史", history.size.toString())
                        }
                    }
                }
            }

            // 记录（观看历史 + 收藏）
            item {
                Text(
                    text = "我的内容",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Column {
                        SettingRow(
                            icon = Icons.Rounded.History,
                            title = "记录",
                            subtitle = "观看历史 " + history.size + " 条 · 我的收藏 " + favorites.size + " 部",
                            onClick = onOpenRecord,
                        )
                    }
                }
            }

            // Core Settings Group
            item {
                Text(
                    text = "规则与播放",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Column {
                        SettingRow(
                            icon = Icons.Rounded.Tune,
                            title = "WorkBench 规则管理",
                            subtitle = "已导入 ${rules.size} 条规则 · 支持导入、调试、分组",
                            onClick = onOpenRuleManager,
                        )
                        SettingRow(
                            icon = Icons.Rounded.Tune,
                            title = "首页数据源",
                            subtitle = "指定一条规则，或配置自定义接口",
                            onClick = onOpenHomeSourceSettings,
                        )
                        SettingRow(
                            icon = Icons.Rounded.PlayCircleOutline,
                            title = "播放器设置",
                            subtitle = "${settings.preferredPlayerMode.label} · 默认 ${settings.defaultPlaybackSpeed}x",
                            onClick = onOpenPlayerSettings,
                        )
                    }
                }
            }

            // Appearance & Maintenance
            item {
                Text(
                    text = "外观与存储",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Column {
                        SettingRow(
                            icon = Icons.Rounded.DarkMode,
                            title = "外观设置",
                            subtitle = settings.themeMode.label + " · 可设置全局或分页面背景",
                            onClick = onOpenAppearanceSettings,
                        )
                        SettingRow(
                            icon = Icons.Rounded.CleaningServices,
                            title = "存储管理",
                            subtitle = "选择性清理图片缓存、网页缓存、历史记录和未使用背景",
                            onClick = onOpenCacheClean,
                        )
                        SettingRow(
                            icon = Icons.Rounded.Info,
                            title = "关于 CAVideo",
                            subtitle = "版本 1.0.0 · Jetpack Compose + Media3 + Jsoup",
                            onClick = onOpenAbout,
                        )
                    }
                }
            }
        }
    }

}

@Composable
private fun StatBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
