package com.account.cavideo.ui.screens.rules

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Wifi
import com.account.cavideo.ui.components.GlassDropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.ui.components.EmptyStateCard
import com.account.cavideo.ui.components.GlassSurface
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.theme.AccentCyan
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel

private data class ExportPreview(val title: String, val fileName: String, val json: String)

@Composable
fun RuleManagerScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenTest: () -> Unit,
) {
    val context = LocalContext.current
    val sources by viewModel.sources.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val pcInfo by viewModel.pcUploadInfo.collectAsState()
    val pcStatus by viewModel.pcUploadStatus.collectAsState()
    val pcUploaded by viewModel.pcUploadedSources.collectAsState()

    var showMenu by remember { mutableStateOf(false) }
    var showAddApi by remember { mutableStateOf(false) }
    var showImportJson by remember { mutableStateOf(false) }
    var showPcUpload by remember { mutableStateOf(false) }
    var editingSource by remember { mutableStateOf<SiteSource?>(null) }
    var domainSource by remember { mutableStateOf<SiteSource?>(null) }
    var deletingSource by remember { mutableStateOf<SiteSource?>(null) }
    var exportPreview by remember { mutableStateOf<ExportPreview?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (!text.isNullOrBlank()) {
                viewModel.importSourcesFromJson(text, replace = false)
            } else {
                viewModel.showToast("无法读取所选文件")
            }
        }
    }

    val fileSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val json = exportPreview?.json
        if (uri != null && json != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) } != null
            }.getOrDefault(false)
            viewModel.showToast(if (ok) "已保存文件" else "保存失败")
        }
    }

    val lanPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onPcUploadLocalNetworkPermissionResult(granted)
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopPcUpload() }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.retryPcUploadIfLocalNetworkGranted()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        viewModel.showToast("已复制到剪贴板")
    }

    fun startPcUpload() {
        showPcUpload = true
        if (!viewModel.hasLocalNetworkPermission()) {
            lanPermissionLauncher.launch(MainViewModel.LOCAL_NETWORK_PERMISSION)
        } else {
            viewModel.startPcUpload()
        }
    }

    fun closePcUpload() {
        viewModel.stopPcUpload()
        showPcUpload = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("站点源管理", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Site Source v2 · HTML / JSON / MacCMS",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作")
                }
                GlassDropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("从文件导入 v2 JSON") },
                        leadingIcon = { Icon(Icons.Rounded.FileOpen, null) },
                        onClick = {
                            showMenu = false
                            filePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("导出全部 v2 JSON") },
                        leadingIcon = { Icon(Icons.Rounded.IosShare, null) },
                        enabled = sources.isNotEmpty(),
                        onClick = {
                            showMenu = false
                            exportPreview = ExportPreview("全部 ${sources.size} 个站点源", "site-sources-v2.json", viewModel.exportAllSourcesJson())
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("复制全部 v2 JSON") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                        enabled = sources.isNotEmpty(),
                        onClick = {
                            showMenu = false
                            copyToClipboard("site-sources-v2", viewModel.exportAllSourcesJson())
                        },
                    )
                    if (sources.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("清空全部站点源", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { showMenu = false; showClearConfirm = true },
                        )
                    }
                }
            }
        }

        // 统计概览：双色渐变仪表卡
        val homeName = sources.firstOrNull { it.id == settings.homeSourceId }?.name ?: "未设置"
        OverviewCard(
            total = sources.size,
            enabled = sources.count { it.enabled },
            homeName = homeName,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        // 快捷操作：三等分，圆形图标底
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickAction("粘贴导入", Icons.Rounded.UploadFile, AccentCyan, Modifier.weight(1f)) { showImportJson = true }
            QuickAction("新增站点", Icons.Rounded.Add, AccentIndigo, Modifier.weight(1f)) { showAddApi = true }
            QuickAction("电脑上传", Icons.Rounded.Wifi, AccentEmerald, Modifier.weight(1f)) { startPcUpload() }
        }

        if (sources.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.Public,
                title = "还没有站点源",
                subtitle = "支持导入 WorkBench 导出的 Site Source v2 JSON，或直接添加苹果 CMS / 自定义 JSON 采集接口。",
                primaryActionLabel = "新增 MacCMS / JSON 站点",
                onPrimaryAction = { showAddApi = true },
                secondaryActionLabel = "粘贴 v2 JSON 导入",
                onSecondaryAction = { showImportJson = true },
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(sources, key = { _, it -> it.id }) { index, source ->
                    SiteSourceCard(
                        source = source,
                        isHome = settings.homeSourceId == source.id,
                        canMoveUp = index > 0,
                        onEditDomain = { domainSource = source },
                        onDuplicate = { viewModel.duplicateSiteSource(source.id) },
                        onMoveTop = { viewModel.moveSiteSourceToTop(source.id) },
                        onMoveUp = { viewModel.moveSiteSourceUp(source.id) },
                        onToggleEnabled = { viewModel.toggleSourceEnabled(source.id, it) },
                        onSetHome = { viewModel.setHomeSource(source.id) },
                        onTest = {
                            viewModel.openRuleTest(source.id)
                            onOpenTest()
                        },
                        onEditJson = { editingSource = source },
                        onExportJson = {
                            exportPreview = ExportPreview(source.name, "${source.id.ifBlank { "site-source" }}.json", viewModel.exportSingleSourceJson(source))
                        },
                        onDelete = { deletingSource = source },
                    )
                }
            }
        }
    }

    if (showAddApi) {
        AddApiSourceDialog(
            onAddMacCms = { name, baseUrl, mode -> viewModel.addMacCmsSource(name, baseUrl, mode) },
            onAddJson = { name, baseUrl, listPath, cats, tpl, mode ->
                viewModel.addJsonSource(name, baseUrl, listPath, cats, tpl, mode)
            },
            onDismiss = { showAddApi = false },
        )
    }

    if (showImportJson) {
        ImportJsonDialog(
            onImport = { raw, replace -> viewModel.importSourcesFromJson(raw, replace) },
            onDismiss = { showImportJson = false },
        )
    }

    domainSource?.let { src ->
        EditSourceBasicDialog(
            source = src,
            onSave = { name, url, mode -> viewModel.updateSiteSourceBasic(src.id, name, url, mode) },
            onDismiss = { domainSource = null },
        )
    }

    editingSource?.let { src ->
        EditSourceJsonDialog(
            source = src,
            initialJson = viewModel.exportSingleSourceJson(src),
            onSave = { raw -> viewModel.saveSourceJson(src.id, raw) },
            onDismiss = { editingSource = null },
        )
    }

    exportPreview?.let { preview ->
        ExportJsonDialog(
            title = preview.title,
            json = preview.json,
            onCopy = { copyToClipboard(preview.title, preview.json) },
            onSaveFile = { fileSaver.launch(preview.fileName) },
            onDismiss = { exportPreview = null },
        )
    }

    if (showPcUpload) {
        PcUploadDialog(
            info = pcInfo,
            status = pcStatus,
            uploaded = pcUploaded,
            onCopyUrl = { copyToClipboard("upload-url", it) },
            onOpenSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
            onApplyReplace = {
                viewModel.applyPcUploadedSources(it, replace = true)
                closePcUpload()
            },
            onApplyMerge = {
                viewModel.applyPcUploadedSources(it, replace = false)
                closePcUpload()
            },
            onDismiss = { closePcUpload() },
        )
    }

    deletingSource?.let { src ->
        ConfirmDangerDialog(
            title = "删除站点源",
            message = "确认删除「${src.name}」吗？删除后需要重新导入才能恢复。",
            confirmText = "删除",
            onConfirm = { viewModel.deleteSource(src.id) },
            onDismiss = { deletingSource = null },
        )
    }

    if (showClearConfirm) {
        ConfirmDangerDialog(
            title = "清空全部站点源",
            message = "确认删除当前全部 ${sources.size} 个站点源吗？",
            confirmText = "清空",
            onConfirm = { viewModel.clearAllSources() },
            onDismiss = { showClearConfirm = false },
        )
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatDivider() {
    Box(
        modifier = Modifier
            .width(0.6.dp)
            .height(26.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    )
}

@Composable
private fun QuickAction(
    text: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    GlassSurface(shape = RoundedCornerShape(18.dp), modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, color = scheme.onSurface, maxLines = 1)
        }
    }
}

@Composable
private fun OverviewCard(total: Int, enabled: Int, homeName: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(AccentIndigo.copy(alpha = 0.20f), AccentRose.copy(alpha = 0.14f))))
            .border(
                0.8.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), scheme.outline.copy(alpha = 0.35f))),
                shape,
            )
            .padding(horizontal = 8.dp, vertical = 14.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StatCell("站点源", total.toString(), Modifier.weight(1f))
            StatDivider()
            StatCell("已启用", enabled.toString(), Modifier.weight(1f))
            StatDivider()
            StatCell("首页源", homeName, Modifier.weight(1.6f))
        }
    }
}
