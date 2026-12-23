package com.account.cavideo.ui.screens.rules

import com.account.cavideo.ui.components.BouncyOverscrollBox
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.SavedWebParserRule
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun PasteImportSheet(
    text: String,
    onTextChange: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
    previewCount: (String) -> Result<Int>,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val preview = remember(text) {
        if (text.isBlank()) null else previewCount(text)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { RuleSheetHandle() },
    ) {
        BouncyOverscrollBox(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RuleSheetHeader(
                    title = "剪贴板导入",
                    subtitle = "粘贴 WorkBench 规则库、规则数组或单条规则 JSON",
                    onClose = onDismiss,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("在此粘贴规则 JSON…") },
                )
                val previewText = when {
                    text.isBlank() -> "尚未粘贴内容"
                    preview?.isSuccess == true -> "识别到 " + preview.getOrNull() + " 条规则"
                    else -> "暂时无法识别：" + (preview?.exceptionOrNull()?.message ?: "JSON 格式不正确")
                }
                Text(
                    previewText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (preview?.isSuccess == true) AccentEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetCapsule("从剪贴板粘贴", filled = false, onClick = onPasteClipboard)
                    SheetCapsule("清空", filled = false, onClick = { onTextChange("") })
                    SheetCapsule("导入", filled = true, enabled = preview?.isSuccess == true, onClick = onImport)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RuleEditSheet(
    rule: SavedWebParserRule,
    initialJson: String,
    onDismiss: () -> Unit,
    onSaveBasic: (String, String, String, Boolean, Boolean, String) -> Unit,
    onSaveJson: (String) -> Result<Unit>,
    onCopyJson: (String) -> Unit,
    previewJson: (String) -> Result<Int>,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(rule.id) { mutableStateOf(rule.name) }
    var url by remember(rule.id) { mutableStateOf(rule.url) }
    var method by remember(rule.id) { mutableStateOf(rule.method.uppercase()) }
    var enabled by remember(rule.id) { mutableStateOf(rule.enabled) }
    var executeJs by remember(rule.id) { mutableStateOf(rule.executeJs) }
    var userAgent by remember(rule.id) { mutableStateOf(rule.userAgent) }
    var json by remember(rule.id) { mutableStateOf(initialJson) }
    var jsonMessage by remember(rule.id) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { RuleSheetHandle() },
    ) {
        BouncyOverscrollBox(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RuleSheetHeader(
                    title = "编辑规则",
                    subtitle = rule.groupLabel + " · " + rule.role.label,
                    onClose = onDismiss,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("规则名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("目标 URL") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3,
                )
                Text("请求方式", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("GET", "POST", "PUT", "PATCH").forEach { item ->
                        FilterPill(text = item, selected = method == item, onClick = { method = item })
                    }
                }
                ToggleRow("启用规则", "停用后不会出现在发现和搜索中", enabled) { enabled = it }
                ToggleRow("需要 JS 渲染", "开启后用内置浏览器执行页面脚本再提取（较慢）", executeJs) { executeJs = it }
                OutlinedTextField(
                    value = userAgent,
                    onValueChange = { userAgent = it },
                    label = { Text("请求 UA") },
                    placeholder = { Text("留空则使用播放器设置里的全局 UA") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 4,
                )

                Text("完整 JSON", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = json,
                    onValueChange = {
                        json = it
                        jsonMessage = ""
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    shape = RoundedCornerShape(16.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
                if (jsonMessage.isNotBlank()) {
                    Text(jsonMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetCapsule("校验 JSON", filled = false, onClick = {
                        val result = previewJson(json)
                        jsonMessage = if (result.isSuccess) {
                            "JSON 有效，识别到 " + result.getOrNull() + " 条规则"
                        } else {
                            "JSON 无效：" + (result.exceptionOrNull()?.message ?: "格式错误")
                        }
                    })
                    SheetCapsule("复制 JSON", filled = false, onClick = { onCopyJson(json) })
                    SheetCapsule("保存 JSON", filled = false, onClick = {
                        val result = onSaveJson(json)
                        if (result.isFailure) {
                            jsonMessage = "保存失败：" + (result.exceptionOrNull()?.message ?: "格式错误")
                        }
                    })
                }
                SheetCapsule(
                    text = "保存基础信息",
                    filled = true,
                    onClick = { onSaveBasic(name, url, method, enabled, executeJs, userAgent) },
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun RuleSheetHandle() {
    Box(
        modifier = Modifier
            .padding(top = 10.dp, bottom = 4.dp)
            .width(42.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
    )
}

@Composable
private fun RuleSheetHeader(title: String, subtitle: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(AccentIndigo, AccentRose))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SheetCapsule(
    text: String,
    filled: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                when {
                    !enabled -> MaterialTheme.colorScheme.surfaceVariant
                    filled -> MaterialTheme.colorScheme.primary
                    else -> Color.Transparent
                },
            )
            .border(
                0.8.dp,
                if (filled && enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(999.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (filled && enabled) Color.White else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun CountBox(label: String, count: Int, modifier: Modifier = Modifier, highlight: Boolean = false) {
    val color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (highlight) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            )
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(count.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
