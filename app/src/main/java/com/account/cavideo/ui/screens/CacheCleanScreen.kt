package com.account.cavideo.ui.screens

import com.account.cavideo.ui.components.BouncyOverscrollBox

import android.os.Build
import android.content.pm.PackageManager
import android.webkit.WebView
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import com.account.cavideo.R
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.theme.AccentAmber
import com.account.cavideo.ui.theme.AccentCyan
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private data class StorageStats(
    val imageBytes: Long = 0L,
    val webBytes: Long = 0L,
    val searchCount: Int = 0,
    val historyCount: Int = 0,
    val backgroundTotalBytes: Long = 0L,
    val backgroundUnusedBytes: Long = 0L,
    val backgroundUnusedCount: Int = 0,
    val backgroundFileCount: Int = 0,
)

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.CHINA, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.CHINA, "%.2f MB", mb)
    return String.format(Locale.CHINA, "%.2f GB", mb / 1024.0)
}

private fun dirSize(file: File?): Long {
    if (file == null || !file.exists()) return 0L
    if (file.isFile) return file.length()
    return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
}

@OptIn(ExperimentalCoilApi::class)
private fun measureStorage(viewModel: MainViewModel): StorageStats {
    val context = viewModel.storageContext()
    val loader = Coil.imageLoader(context)
    val diskDir = loader.diskCache?.directory?.toFile()
    val imageBytes = (loader.diskCache?.size ?: dirSize(diskDir)) + (loader.memoryCache?.size?.toLong() ?: 0L)
    val webDirs = listOf(
        File(context.cacheDir, "WebView"),
        File(context.dataDir, "app_webview"),
        File(context.cacheDir, "org.chromium.android_webview"),
    )
    var webBytes = webDirs.sumOf { dirSize(it) }
    // Other cache files that are not the Coil image cache also belong to web/network cache.
    context.cacheDir.listFiles()?.forEach { child ->
        if (diskDir != null && child.absolutePath == diskDir.absolutePath) return@forEach
        if (child.name == "WebView" || child.name == "org.chromium.android_webview") return@forEach
        webBytes += dirSize(child)
    }
    val settings = viewModel.settings.value
    val files = viewModel.backgroundFiles()
    val used = viewModel.usedBackgroundPaths(settings)
    val unused = files.filter { it.absolutePath !in used }
    return StorageStats(
        imageBytes = imageBytes,
        webBytes = webBytes,
        searchCount = viewModel.searchHistory.value.size,
        historyCount = viewModel.watchHistory.value.size,
        backgroundTotalBytes = files.sumOf { it.length() },
        backgroundUnusedBytes = unused.sumOf { it.length() },
        backgroundUnusedCount = unused.size,
        backgroundFileCount = files.size,
    )
}

@Composable
private fun SubPageTopBar(title: String, subtitle: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalCoilApi::class)
@Composable
fun CacheCleanScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val searchHistory by viewModel.searchHistory.collectAsState()
    val watchHistory by viewModel.watchHistory.collectAsState()
    val settings by viewModel.settings.collectAsState()

    var stats by remember { mutableStateOf(StorageStats()) }
    var refreshKey by remember { mutableStateOf(0) }
    var cleaning by remember { mutableStateOf(false) }

    var imageSelected by remember { mutableStateOf(true) }
    var webSelected by remember { mutableStateOf(true) }
    var searchSelected by remember { mutableStateOf(false) }
    var historySelected by remember { mutableStateOf(false) }
    var backgroundSelected by remember { mutableStateOf(false) }

    LaunchedEffect(refreshKey, searchHistory.size, watchHistory.size, settings) {
        stats = withContext(Dispatchers.IO) { measureStorage(viewModel) }
    }

    val selectedBytes =
        (if (imageSelected) stats.imageBytes else 0L) +
            (if (webSelected) stats.webBytes else 0L) +
            (if (backgroundSelected) stats.backgroundUnusedBytes else 0L)
    val anySelected = imageSelected || webSelected || searchSelected || historySelected || backgroundSelected
    val totalCleanable = stats.imageBytes + stats.webBytes + stats.backgroundUnusedBytes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding(),
    ) {
        SubPageTopBar("存储管理", "按分类选择要清理的缓存与记录", onBack)
        BouncyOverscrollBox(modifier = Modifier.fillMaxWidth().weight(1f)) {
        LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(AccentIndigo, Color(0xFF7C6CF0), AccentCyan)))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("可清理空间", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.88f))
                        Text(formatBytes(totalCleanable), style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            "图片缓存 " + formatBytes(stats.imageBytes) + " · 网页缓存 " + formatBytes(stats.webBytes) + " · 未使用背景 " + formatBytes(stats.backgroundUnusedBytes),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f),
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickSelect("全选") {
                            imageSelected = true
                            webSelected = true
                            searchSelected = true
                            historySelected = true
                            backgroundSelected = true
                        }
                        QuickSelect("仅选缓存") {
                            imageSelected = true
                            webSelected = true
                            searchSelected = false
                            historySelected = false
                            backgroundSelected = false
                        }
                    }
                }
                item {
                    StorageChoice(
                        icon = Icons.Rounded.Image,
                        tint = AccentIndigo,
                        title = "图片缓存",
                        detail = formatBytes(stats.imageBytes),
                        subtitle = "Coil 磁盘缓存与内存缓存，清理后海报会重新下载",
                        checked = imageSelected,
                        onCheckedChange = { imageSelected = it },
                    )
                }
                item {
                    StorageChoice(
                        icon = Icons.Rounded.Language,
                        tint = AccentCyan,
                        title = "WebView 网页缓存",
                        detail = formatBytes(stats.webBytes),
                        subtitle = "内嵌网页播放和嗅探产生的页面缓存",
                        checked = webSelected,
                        onCheckedChange = { webSelected = it },
                    )
                }
                item {
                    StorageChoice(
                        icon = Icons.Rounded.ManageSearch,
                        tint = AccentAmber,
                        title = "搜索历史记录",
                        detail = stats.searchCount.toString() + " 条",
                        subtitle = "默认不勾选，清理后搜索页不再显示这些关键词",
                        checked = searchSelected,
                        onCheckedChange = { searchSelected = it },
                    )
                }
                item {
                    StorageChoice(
                        icon = Icons.Rounded.History,
                        tint = AccentRose,
                        title = "观看历史记录",
                        detail = stats.historyCount.toString() + " 条",
                        subtitle = "默认不勾选，清理后续播进度也会一起移除",
                        checked = historySelected,
                        onCheckedChange = { historySelected = it },
                    )
                }
                item {
                    StorageChoice(
                        icon = Icons.Rounded.Wallpaper,
                        tint = AccentEmerald,
                        title = "自定义背景文件",
                        detail = formatBytes(stats.backgroundTotalBytes) + " · " + stats.backgroundFileCount + " 个",
                        subtitle = "只清理未使用的背景图片（" + stats.backgroundUnusedCount + " 个，" + formatBytes(stats.backgroundUnusedBytes) + "），正在使用的背景会保留",
                        checked = backgroundSelected,
                        onCheckedChange = { backgroundSelected = it },
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Button(
                onClick = {
                    if (cleaning || !anySelected) return@Button
                    cleaning = true
                },
                enabled = anySelected && !cleaning,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                if (cleaning) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("正在清理…")
                } else {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (anySelected) "清理所选项 · " + formatBytes(selectedBytes) else "请选择要清理的项目")
                }
            }
        }
    }

    LaunchedEffect(cleaning) {
        if (!cleaning) return@LaunchedEffect
        val before = withContext(Dispatchers.IO) { measureStorage(viewModel) }
        var freedBackground = 0L
        if (imageSelected) {
            withContext(Dispatchers.IO) {
                val loader = Coil.imageLoader(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
        }
        if (webSelected) {
            runCatching {
                WebView(context).apply {
                    clearCache(true)
                    destroy()
                }
            }
            withContext(Dispatchers.IO) {
                listOf(
                    File(context.cacheDir, "WebView"),
                    File(context.dataDir, "app_webview/Cache"),
                    File(context.dataDir, "app_webview/Default/Cache"),
                    File(context.dataDir, "app_webview/Default/Code Cache"),
                ).forEach { it.deleteRecursively() }
            }
        }
        if (searchSelected) viewModel.clearSearchHistory()
        if (historySelected) viewModel.clearHistory()
        if (backgroundSelected) {
            freedBackground = withContext(Dispatchers.IO) { viewModel.deleteUnusedBackgroundFiles() }
        }
        val after = withContext(Dispatchers.IO) { measureStorage(viewModel) }
        stats = after
        val freed = (before.imageBytes - after.imageBytes).coerceAtLeast(0L) +
            (before.webBytes - after.webBytes).coerceAtLeast(0L) +
            freedBackground
        val extras = buildList {
            if (searchSelected) add("搜索历史")
            if (historySelected) add("观看历史")
        }
        val suffix = if (extras.isEmpty()) "" else "，并清除了" + extras.joinToString("、")
        viewModel.showToast("清理完成，释放约 " + formatBytes(freed) + suffix)
        cleaning = false
        refreshKey += 1
    }
}

@Composable
private fun QuickSelect(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun StorageChoice(
    icon: ImageVector,
    tint: Color,
    title: String,
    detail: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                if (checked) 1.2.dp else 0.6.dp,
                if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                RoundedCornerShape(18.dp),
            )
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
    }
}
