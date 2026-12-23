package com.account.cavideo.ui.screens.settings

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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.account.cavideo.data.model.AppSettings
import com.account.cavideo.data.model.AppThemeMode
import com.account.cavideo.data.model.BackgroundBlur
import com.account.cavideo.data.model.BackgroundKind
import com.account.cavideo.data.model.BackgroundPage
import com.account.cavideo.data.model.BackgroundPreset
import com.account.cavideo.data.model.PageBackgroundConfig
import com.account.cavideo.data.model.PlaceholderImageMode
import com.account.cavideo.ui.components.PageBackgroundContainer
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.components.presetBrush
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.components.rememberPlaceholderPainter
import com.account.cavideo.ui.theme.LocalDarkTheme
import com.account.cavideo.ui.viewmodel.MainViewModel
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsScreen(
    settings: AppSettings,
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    var target by remember { mutableStateOf<BackgroundPage?>(null) }
    val dark = LocalDarkTheme.current

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val page = target
            viewModel.importBackgroundImage(uri) { path ->
                if (path != null) {
                    if (page == null) {
                        viewModel.updateGlobalBackground(
                            settings.globalBackground.copy(
                                kind = BackgroundKind.IMAGE,
                                imagePath = path,
                                followGlobal = false,
                            ),
                        )
                    } else {
                        val current = settings.pageOverride(page)
                        viewModel.updatePageBackground(
                            page,
                            current.copy(
                                kind = BackgroundKind.IMAGE,
                                imagePath = path,
                                followGlobal = false,
                            ),
                        )
                    }
                }
            }
        }
    }

    val previewConfig = if (target == null) {
        settings.globalBackground
    } else {
        settings.backgroundFor(target!!)
    }
    PageBackgroundContainer(previewConfig) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding(),
    ) {
        SettingsPageTopBar(
            title = "外观设置",
            subtitle = "主题与页面背景会立即生效，并在重启后保留",
            icon = Icons.Rounded.Wallpaper,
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

                SheetGroup(title = "主题模式", icon = Icons.Rounded.DarkMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeChoiceCard(
                            modifier = Modifier.weight(1f),
                            selected = settings.themeMode == AppThemeMode.SYSTEM,
                            title = "跟随系统",
                            icon = Icons.Rounded.PhoneAndroid,
                            dots = listOf(Color(0xFF111827), Color(0xFFF8FAFC), AccentIndigo),
                            onClick = { viewModel.updateThemeMode(AppThemeMode.SYSTEM) },
                        )
                        ThemeChoiceCard(
                            modifier = Modifier.weight(1f),
                            selected = settings.themeMode == AppThemeMode.DARK,
                            title = "暗色影院",
                            icon = Icons.Rounded.DarkMode,
                            dots = listOf(Color(0xFF0B0E14), Color(0xFF6366F1), Color(0xFFF43F5E)),
                            onClick = { viewModel.updateThemeMode(AppThemeMode.DARK) },
                        )
                        ThemeChoiceCard(
                            modifier = Modifier.weight(1f),
                            selected = settings.themeMode == AppThemeMode.LIGHT,
                            title = "清爽浅色",
                            icon = Icons.Rounded.LightMode,
                            dots = listOf(Color(0xFFF8FAFC), Color(0xFF4F46E5), Color(0xFFE11D48)),
                            onClick = { viewModel.updateThemeMode(AppThemeMode.LIGHT) },
                        )
                    }
                }

                SheetGroup(title = "占位图", icon = Icons.Rounded.Image) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlaceholderImageMode.entries.forEach { mode ->
                            TargetChip(
                                text = mode.label,
                                selected = settings.placeholderImageMode == mode,
                                onClick = { viewModel.updatePlaceholderImageMode(mode) },
                            )
                        }
                    }
                    Text(
                        text = "自动：横向区域用横向占位图，纵向区域用纵向占位图",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SheetGroup(title = "页面背景", icon = Icons.Rounded.Wallpaper) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TargetChip(text = "全局", selected = target == null, onClick = { target = null })
                        BackgroundPage.entries.forEach { page ->
                            TargetChip(
                                text = page.label,
                                selected = target == page,
                                onClick = { target = page },
                            )
                        }
                    }

                    val page = target
                    val editing = if (page == null) settings.globalBackground else settings.pageOverride(page)
                    val following = page != null && editing.followGlobal

                    if (page != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("跟随全局背景", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "关闭后可为「" + page.label + "」单独设置",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = editing.followGlobal,
                                onCheckedChange = { follow ->
                                    viewModel.updatePageBackground(page, editing.copy(followGlobal = follow))
                                },
                            )
                        }
                    }

                    if (!following) {
                        Text("精选渐变", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PresetTile(
                                label = "默认",
                                selected = editing.kind == BackgroundKind.NONE,
                                brush = Brush.linearGradient(
                                    listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surface),
                                ),
                                onClick = { applyBackground(viewModel, page, editing.copy(kind = BackgroundKind.NONE, presetId = "", followGlobal = false)) },
                            )
                            BackgroundPreset.entries.forEach { preset ->
                                PresetTile(
                                    label = preset.label,
                                    selected = editing.kind == BackgroundKind.PRESET && editing.presetId == preset.id,
                                    brush = presetBrush(preset, dark),
                                    onClick = {
                                        applyBackground(
                                            viewModel,
                                            page,
                                            editing.copy(
                                                kind = BackgroundKind.PRESET,
                                                presetId = preset.id,
                                                followGlobal = false,
                                            ),
                                        )
                                    },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CapsuleButton(
                                text = if (editing.kind == BackgroundKind.IMAGE) "更换图片" else "从相册选择",
                                filled = true,
                                icon = Icons.Rounded.Image,
                                onClick = { picker.launch(arrayOf("image/*")) },
                            )
                            CapsuleButton(
                                text = "恢复默认",
                                filled = false,
                                onClick = { viewModel.resetBackground(page) },
                            )
                        }

                        if (editing.kind == BackgroundKind.IMAGE && editing.imagePath.isNotBlank()) {
                            val file = File(editing.imagePath)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val placeholder = rememberPlaceholderPainter(portraitContainer = false)
                                AsyncImage(
                                    model = file.takeIf { it.exists() },
                                    contentDescription = "当前背景",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    placeholder = placeholder,
                                    error = placeholder,
                                    fallback = placeholder,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("已使用自定义图片", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        if (file.exists()) "已保存到应用内部，重启后仍然有效" else "图片文件不存在，请重新选择",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Text(
                            text = "遮罩不透明度 " + (editing.overlayOpacity * 100).toInt() + "%",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Slider(
                            value = editing.overlayOpacity,
                            onValueChange = { value ->
                                applyBackground(viewModel, page, editing.copy(overlayOpacity = value, followGlobal = false))
                            },
                            valueRange = 0f..0.85f,
                        )

                        Text("模糊程度", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BackgroundBlur.entries.forEach { blur ->
                                TargetChip(
                                    text = blur.label,
                                    selected = editing.blur == blur,
                                    onClick = {
                                        applyBackground(viewModel, page, editing.copy(blur = blur, followGlobal = false))
                                    },
                                )
                            }
                        }
                        Text(
                            "Android 12 以下会用更深的遮罩代替模糊，保证文字清晰。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            "当前页面跟随全局背景。关闭「跟随全局」后即可单独设置。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
}

private fun applyBackground(
    viewModel: MainViewModel,
    page: BackgroundPage?,
    config: PageBackgroundConfig,
) {
    if (page == null) viewModel.updateGlobalBackground(config)
    else viewModel.updatePageBackground(page, config.copy(followGlobal = false))
}

@Composable
private fun ThemeChoiceCard(
    modifier: Modifier,
    selected: Boolean,
    title: String,
    icon: ImageVector,
    dots: List<Color>,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .border(
                width = if (selected) 1.6.dp else 0.6.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                shape = RoundedCornerShape(18.dp),
            )
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            dots.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape),
                )
            }
        }
    }
}

@Composable
private fun TargetChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .border(
                0.6.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun PresetTile(
    label: String,
    selected: Boolean,
    brush: Brush,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(width = 92.dp, height = 58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(brush)
                .border(
                    width = if (selected) 2.dp else 0.6.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = "已选择", tint = Color.White)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
