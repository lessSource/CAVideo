package com.account.cavideo.ui.screens.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.SiteSource
import com.account.cavideo.data.model.SiteSourceBundle
import com.account.cavideo.ui.components.AppDialog
import com.account.cavideo.ui.components.DialogActionButton
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel
import org.json.JSONArray
import org.json.JSONObject

// ==================== 新增站点源 ====================

@Composable
internal fun AddApiSourceDialog(
    onAddMacCms: (name: String, baseUrl: String, mode: AppRuleMode) -> Unit,
    onAddJson: (name: String, baseUrl: String, listPath: String, categoriesPath: String, detailUrlTemplate: String, mode: AppRuleMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var jsonType by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(AppRuleMode.VIDEO) }
    var listPath by remember { mutableStateOf("list") }
    var categoriesPath by remember { mutableStateOf("class") }
    var detailUrlTemplate by remember { mutableStateOf("?ac=detail&ids=\${id}") }

    val url = baseUrl.trim()
    val urlValid = url.startsWith("http://") || url.startsWith("https://")

    AppDialog(
        title = "新增站点源",
        subtitle = if (jsonType) "自定义 JSON 接口，按路径映射字段" else "苹果 CMS 标准采集接口，填地址即可使用",
        icon = Icons.Rounded.AddCircleOutline,
        onDismiss = onDismiss,
        content = {
            DialogFieldLabel("接口类型")
            SegmentedSelector(
                options = listOf("MacCMS", "JSON 接口"),
                selectedIndex = if (jsonType) 1 else 0,
                onSelect = { jsonType = it == 1 },
            )
            DialogFieldLabel("展示模式")
            SegmentedSelector(
                options = listOf("视频", "浏览"),
                selectedIndex = if (mode == AppRuleMode.BROWSE) 1 else 0,
                onSelect = { mode = if (it == 1) AppRuleMode.BROWSE else AppRuleMode.VIDEO },
            )

            DialogFieldLabel("基本信息")
            DialogTextField(
                value = name,
                onValueChange = { name = it },
                label = "站点名称",
                placeholder = "如：非凡资源",
            )
            DialogTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = "接口地址 (baseUrl)",
                placeholder = "https://example.com/api.php/provide/vod/",
                keyboardType = KeyboardType.Uri,
                isError = url.isNotEmpty() && !urlValid,
                supportingText = if (url.isNotEmpty() && !urlValid) "请填写以 http:// 或 https:// 开头的完整地址" else null,
            )

            if (jsonType) {
                DialogFieldLabel("字段路径映射")
                DialogTextField(listPath, { listPath = it }, "列表路径 (list)", "list")
                DialogTextField(categoriesPath, { categoriesPath = it }, "分类路径 (categories)", "class")
                DialogTextField(detailUrlTemplate, { detailUrlTemplate = it }, "详情 URL 模板", "?ac=detail&ids=\${id}")
            }
        },
        actions = {
            DialogActions(
                cancelText = "取消",
                onCancel = onDismiss,
                confirmText = "添加",
                confirmEnabled = urlValid,
                onConfirm = {
                    if (jsonType) onAddJson(name, url, listPath, categoriesPath, detailUrlTemplate, mode)
                    else onAddMacCms(name, url, mode)
                    onDismiss()
                },
            )
        },
    )
}

// ==================== 导入 v2 JSON ====================

@Composable
internal fun ImportJsonDialog(
    onImport: (rawJson: String, replace: Boolean) -> Result<Int>,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val check = remember(text) { checkSourcesJson(text) }

    AppDialog(
        title = "导入站点源 v2 JSON",
        subtitle = "支持 WorkBench 导出的批量或单个站点源",
        icon = Icons.Rounded.UploadFile,
        onDismiss = onDismiss,
        content = {
            DialogFieldLabel("导入方式")
            SegmentedSelector(
                options = listOf("合并导入", "覆盖全部"),
                selectedIndex = if (replace) 1 else 0,
                onSelect = { replace = it == 1 },
                dangerIndex = 1,
            )
            if (replace) {
                HintText("覆盖会删除当前全部站点源，再写入导入的内容。", error = true)
            }
            JsonCodeBox(
                value = text,
                onValueChange = { text = it },
                placeholder = "在此粘贴 Site Source v2 JSON",
                actions = {
                    MiniAction(Icons.Rounded.ContentPaste, "粘贴") {
                        clipboard.getText()?.text?.let { text = it }
                    }
                    MiniAction(Icons.Rounded.Clear, "清空", enabled = text.isNotEmpty()) { text = "" }
                },
            )
            JsonCheckHint(check, text.isNotBlank())
        },
        actions = {
            DialogActions(
                cancelText = "取消",
                onCancel = onDismiss,
                confirmText = if (replace) "覆盖导入" else "导入",
                confirmEnabled = check?.isSuccess == true,
                confirmColor = if (replace) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                onConfirm = {
                    if (onImport(text, replace).isSuccess) onDismiss()
                },
            )
        },
    )
}

// ==================== 编辑站点源 JSON ====================

@Composable
internal fun EditSourceJsonDialog(
    source: SiteSource,
    initialJson: String,
    onSave: (String) -> Result<Unit>,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initialJson) }
    val clipboard = LocalClipboardManager.current
    val check = remember(text) { checkSourcesJson(text) }

    AppDialog(
        title = "编辑 JSON",
        subtitle = source.name,
        icon = Icons.Rounded.Code,
        onDismiss = onDismiss,
        content = {
            JsonCodeBox(
                value = text,
                onValueChange = { text = it },
                placeholder = "站点源 JSON",
                minHeight = 220,
                actions = {
                    MiniAction(Icons.Rounded.Code, "格式化", enabled = text.isNotBlank()) {
                        prettyJson(text)?.let { text = it }
                    }
                    MiniAction(Icons.Rounded.ContentCopy, "复制") {
                        clipboard.setText(AnnotatedString(text))
                    }
                },
            )
            JsonCheckHint(check, text.isNotBlank())
        },
        actions = {
            DialogActions(
                cancelText = "取消",
                onCancel = onDismiss,
                confirmText = "保存",
                confirmEnabled = check?.isSuccess == true,
                onConfirm = {
                    if (onSave(text).isSuccess) onDismiss()
                },
            )
        },
    )
}

// ==================== 导出 JSON ====================

@Composable
internal fun ExportJsonDialog(
    title: String,
    json: String,
    onCopy: () -> Unit,
    onSaveFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppDialog(
        title = "导出 JSON",
        subtitle = title,
        icon = Icons.Rounded.IosShare,
        onDismiss = onDismiss,
        content = {
            JsonCodeBox(value = json, onValueChange = {}, readOnly = true, minHeight = 200)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MiniAction(Icons.Rounded.ContentCopy, "复制 JSON", modifier = Modifier.weight(1f), onClick = onCopy)
                MiniAction(Icons.Rounded.FileDownload, "保存文件", modifier = Modifier.weight(1f), onClick = onSaveFile)
            }
        },
        actions = {
            DialogActionButton(text = "关闭", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        },
    )
}

// ==================== 局域网上传 ====================

@Composable
internal fun PcUploadDialog(
    info: MainViewModel.PcUploadInfo?,
    status: String,
    uploaded: List<SiteSource>?,
    onCopyUrl: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onApplyReplace: (List<SiteSource>) -> Unit,
    onApplyMerge: (List<SiteSource>) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AppDialog(
        title = "电脑局域网上传",
        subtitle = "电脑与手机连接同一个 Wi-Fi",
        icon = Icons.Rounded.Computer,
        onDismiss = onDismiss,
        // 切到电脑操作时，误触弹框外或按返回键不应关闭弹框并停止上传服务
        dismissOnOutsideOrBack = false,
        content = {
            Text(
                "在电脑浏览器打开下面的地址，上传 Site Source v2 JSON：",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            if (info == null) {
                HintText("上传服务未启动", error = true)
            } else {
                if (info.urls.isEmpty()) HintText("没有获取到局域网地址，请确认手机已连接 Wi-Fi。", error = true)
                info.urls.forEach { url ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(scheme.primary.copy(alpha = 0.08f))
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            url,
                            modifier = Modifier.fillMaxWidth(),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            lineHeight = 26.sp,
                            textAlign = TextAlign.Center,
                            color = scheme.primary,
                        )
                        MiniAction(Icons.Rounded.ContentCopy, "复制地址", filled = true) { onCopyUrl(url) }
                    }
                }
                info.emulatorHint?.let { hint ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(hint, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }
            }

            val failed = status.startsWith("上传失败")
            val received = uploaded != null || status.startsWith("已收到")
            val statusColor = when {
                failed -> AccentRose
                received -> AccentEmerald
                else -> scheme.primary
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(statusColor.copy(alpha = 0.10f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    failed -> Icon(Icons.Rounded.ErrorOutline, null, tint = statusColor, modifier = Modifier.size(18.dp))
                    received -> Icon(Icons.Rounded.CheckCircle, null, tint = statusColor, modifier = Modifier.size(18.dp))
                    else -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = statusColor)
                }
                Spacer(Modifier.width(8.dp))
                Text(status, style = MaterialTheme.typography.bodyMedium, color = statusColor, fontWeight = FontWeight.Medium)
            }
            if (uploaded != null) {
                Text(
                    "包含站点：${uploaded.joinToString("、") { it.name }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "上传完成前请保持此弹框打开（点「停止并关闭」才会停止服务）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        },
        actions = {
            if (uploaded != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    DialogActionButton("关闭", onDismiss, Modifier.weight(1f))
                    DialogActionButton("合并", { onApplyMerge(uploaded) }, Modifier.weight(1f))
                    DialogActionButton("覆盖导入", { onApplyReplace(uploaded) }, Modifier.weight(1f), filled = true)
                }
            } else if (status == MainViewModel.LOCAL_NETWORK_DENIED_STATUS) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    DialogActionButton("停止并关闭", onDismiss, Modifier.weight(1f))
                    DialogActionButton("去设置", onOpenSettings, Modifier.weight(1f), filled = true)
                }
            } else {
                DialogActionButton("停止并关闭", onDismiss, Modifier.fillMaxWidth())
            }
        },
    )
}

// ==================== 删除 / 清空确认 ====================

@Composable
internal fun ConfirmDangerDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppDialog(
        title = title,
        icon = Icons.Rounded.DeleteOutline,
        iconTint = MaterialTheme.colorScheme.error,
        onDismiss = onDismiss,
        content = {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        actions = {
            DialogActions(
                cancelText = "取消",
                onCancel = onDismiss,
                confirmText = confirmText,
                confirmColor = MaterialTheme.colorScheme.error,
                onConfirm = {
                    onConfirm()
                    onDismiss()
                },
            )
        },
    )
}

// ==================== 弹框通用小组件 ====================

@Composable
private fun DialogActions(
    cancelText: String,
    onCancel: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    confirmColor: Color = MaterialTheme.colorScheme.primary,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        DialogActionButton(cancelText, onCancel, Modifier.weight(1f))
        DialogActionButton(confirmText, onConfirm, Modifier.weight(1f), filled = true, containerColor = confirmColor, enabled = confirmEnabled)
    }
}

/** 胶囊分段选择条 */
@Composable
private fun SegmentedSelector(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    dangerIndex: Int = -1,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val accent = if (index == dangerIndex) scheme.error else scheme.primary
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) accent else Color.Transparent)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Color.White else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DialogFieldLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp, top = 2.dp),
    )
}

@Composable
private fun DialogTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder, maxLines = 1) },
        singleLine = true,
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.8f),
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 等宽字体 JSON 代码框，右上角可放小操作按钮 */
@Composable
private fun JsonCodeBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    readOnly: Boolean = false,
    minHeight: Int = 150,
    actions: (@Composable () -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (actions != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                actions()
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            readOnly = readOnly,
            placeholder = { Text(placeholder, style = MaterialTheme.typography.bodySmall) },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, lineHeight = 18.sp),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.8f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight.dp, max = 320.dp),
        )
    }
}

@Composable
private fun MiniAction(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val fg = when {
        !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.5f)
        filled -> Color.White
        else -> scheme.onSurface
    }
    Row(
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (filled) scheme.primary else scheme.surfaceVariant.copy(alpha = 0.7f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, color = fg, maxLines = 1)
    }
}

@Composable
private fun HintText(text: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun JsonCheckHint(check: Result<List<SiteSource>>?, show: Boolean) {
    if (!show || check == null) return
    check.fold(
        onSuccess = { list ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = AccentEmerald, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("格式正确，共 ${list.size} 个站点源", style = MaterialTheme.typography.bodySmall, color = AccentEmerald)
            }
        },
        onFailure = { err ->
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(err.message ?: "JSON 格式错误", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

private fun checkSourcesJson(text: String): Result<List<SiteSource>>? =
    if (text.isBlank()) null else runCatching { SiteSourceBundle.parseImportJson(text) }

private fun prettyJson(text: String): String? = runCatching {
    val t = text.trim()
    if (t.startsWith("[")) JSONArray(t).toString(2) else JSONObject(t).toString(2)
}.getOrNull()

// ==================== 快捷改域名 / 基础信息 ====================

@Composable
internal fun EditSourceBasicDialog(
    source: SiteSource,
    onSave: (name: String, baseUrl: String, mode: AppRuleMode) -> Result<Unit>,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    var baseUrl by remember { mutableStateOf(source.baseUrl) }
    var name by remember { mutableStateOf(source.name) }
    var mode by remember { mutableStateOf(source.mode) }

    val url = baseUrl.trim()
    val urlValid = url.startsWith("http://") || url.startsWith("https://")
    val original = source.baseUrl.trim().trimEnd('/')
    val changed = url.trimEnd('/') != original

    AppDialog(
        title = "修改站点信息",
        subtitle = "只换域名时规则保持不变，保存后立即生效",
        icon = Icons.Rounded.Language,
        onDismiss = onDismiss,
        content = {
            DialogFieldLabel("站点地址 (baseUrl)")
            DialogTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = "baseUrl",
                placeholder = "https://example.com",
                keyboardType = KeyboardType.Uri,
                isError = url.isNotEmpty() && !urlValid,
                supportingText = if (url.isNotEmpty() && !urlValid) "请填写以 http:// 或 https:// 开头的完整地址" else null,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                MiniAction(Icons.Rounded.ContentPaste, "粘贴") { clipboard.getText()?.text?.let { baseUrl = it.trim() } }
                MiniAction(Icons.Rounded.Clear, "清空", enabled = baseUrl.isNotEmpty()) { baseUrl = "" }
            }
            if (changed && urlValid) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.primary.copy(alpha = 0.08f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("原地址：${original.ifBlank { "（空）" }}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("新地址：${url.trimEnd('/')}", style = MaterialTheme.typography.bodySmall, color = scheme.primary, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            DialogFieldLabel("站点名称")
            DialogTextField(name, { name = it }, "站点名称", source.name)
            DialogFieldLabel("展示模式")
            SegmentedSelector(
                options = listOf("视频", "浏览"),
                selectedIndex = if (mode == AppRuleMode.BROWSE) 1 else 0,
                onSelect = { mode = if (it == 1) AppRuleMode.BROWSE else AppRuleMode.VIDEO },
            )
        },
        actions = {
            DialogActions(
                cancelText = "取消",
                onCancel = onDismiss,
                confirmText = "保存",
                confirmEnabled = urlValid,
                onConfirm = { if (onSave(name, url, mode).isSuccess) onDismiss() },
            )
        },
    )
}
