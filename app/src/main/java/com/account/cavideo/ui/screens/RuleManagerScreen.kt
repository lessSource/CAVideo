package com.account.cavideo.ui.screens

import com.account.cavideo.ui.components.BouncyOverscrollBox

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.RuleRole
import com.account.cavideo.data.model.SavedWebParserRule
import com.account.cavideo.ui.components.AppDialog
import com.account.cavideo.ui.components.DialogActionButton
import com.account.cavideo.ui.components.EmptyStateCard
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.components.PcUploadDialog
import com.account.cavideo.ui.components.WorkbenchImportChoiceDialog
import com.account.cavideo.ui.theme.AccentAmber
import com.account.cavideo.ui.theme.AccentCyan
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentIndigo
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RuleStatusFilter(val label: String) {
    ALL("全部"),
    ENABLED("已启用"),
    DISABLED("已停用"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuleManagerScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenTest: (String) -> Unit,
) {
    val rules by viewModel.rules.collectAsState()
    val groups by viewModel.siteGroups.collectAsState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(RuleStatusFilter.ALL) }
    var groupFilter by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var showPasteSheet by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var editingRule by remember { mutableStateOf<SavedWebParserRule?>(null) }
    var pendingDelete by remember { mutableStateOf<SavedWebParserRule?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var pendingReplace by remember { mutableStateOf<List<SavedWebParserRule>?>(null) }
    var showImportChoice by remember { mutableStateOf(false) }
    var showPcUpload by remember { mutableStateOf(false) }
    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.onPcUploadLocalNetworkPermissionResult(granted) }
    val pcUploadedRules by viewModel.pcUploadedRules.collectAsState()

    LaunchedEffect(pcUploadedRules) {
        val list = pcUploadedRules ?: return@LaunchedEffect
        viewModel.consumePcUploadedRules()
        if (rules.isEmpty()) viewModel.replaceRulesWithWorkbench(list) else pendingReplace = list
    }

    fun readUriText(uri: Uri): String? =
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }

    val workbenchPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching { readUriText(uri) }.onSuccess { text ->
                val parsed = viewModel.parseWorkbenchRulesForReplace(text.orEmpty())
                parsed.onSuccess { list ->
                    if (rules.isEmpty()) viewModel.replaceRulesWithWorkbench(list) else pendingReplace = list
                }.onFailure {
                    viewModel.showToast("导入 WorkBench 失败：" + (it.message ?: "无法解析") + "，现有规则未改变")
                }
            }.onFailure {
                viewModel.showToast("读取文件失败：" + (it.message ?: "") + "，现有规则未改变")
            }
        }
    }
    val workbenchTypes = arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    val expandedCards = remember { mutableStateMapOf<String, Boolean>() }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching { readUriText(uri) }.onSuccess { text ->
                if (!text.isNullOrBlank()) viewModel.importRulesFromJson(text, "文件导入")
                else viewModel.showToast("文件内容为空，现有规则未改变")
            }.onFailure {
                viewModel.showToast("读取文件失败：" + (it.message ?: ""))
            }
        }
    }

    val keyword = query.trim()
    val visibleGroups = groups.mapNotNull { group ->
        if (groupFilter != null && group.label != groupFilter) return@mapNotNull null
        val filtered = group.rules.filter { rule ->
            val statusOk = when (statusFilter) {
                RuleStatusFilter.ALL -> true
                RuleStatusFilter.ENABLED -> rule.enabled
                RuleStatusFilter.DISABLED -> !rule.enabled
            }
            val textOk = keyword.isEmpty() ||
                rule.name.contains(keyword, ignoreCase = true) ||
                rule.groupLabel.contains(keyword, ignoreCase = true) ||
                rule.url.contains(keyword, ignoreCase = true) ||
                rule.role.label.contains(keyword, ignoreCase = true)
            statusOk && textOk
        }
        if (filtered.isEmpty()) null else group.label to filtered
    }

    val enabledCount = rules.count { it.enabled }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding()
            // 外层不再统一留出系统导航栏高度，这里自行避开底部手势条/导航栏
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("规则管理", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "兼容 Vue WorkBench 网页解析规则",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("全部启用") },
                        onClick = {
                            menuOpen = false
                            viewModel.setAllRulesEnabled(true)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("全部停用") },
                        onClick = {
                            menuOpen = false
                            viewModel.setAllRulesEnabled(false)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("清空所有规则") },
                        onClick = {
                            menuOpen = false
                            confirmClear = true
                        },
                    )
                }
            }
        }

        BouncyOverscrollBox(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(AccentIndigo.copy(alpha = 0.92f), Color(0xFF7C6CF0), AccentRose.copy(alpha = 0.88f)),
                                ),
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StatBlock("总规则", rules.size.toString())
                        StatBlock("已启用", enabledCount.toString())
                        StatBlock("站点分组", groups.size.toString())
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActionPill("导入 WorkBench", Icons.Rounded.AutoAwesome, filled = true) {
                            showImportChoice = true
                        }
                        ActionPill("文件导入", Icons.Rounded.FileOpen) {
                            filePicker.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
                        }
                        ActionPill("剪贴板导入", Icons.Rounded.ContentPaste) {
                            pasteText = clipboard.getText()?.text.orEmpty()
                            showPasteSheet = true
                        }
                        ActionPill("导出 JSON", Icons.Rounded.IosShare) {
                            if (rules.isEmpty()) {
                                viewModel.showToast("当前没有可导出的规则")
                            } else {
                                clipboard.setText(AnnotatedString(viewModel.exportAllRulesJson()))
                                viewModel.showToast("已导出全部规则 JSON 到剪贴板")
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        placeholder = { Text("搜索规则名、分组或 URL") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清空搜索")
                                }
                            }
                        },
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RuleStatusFilter.entries.forEach { filter ->
                            FilterPill(
                                text = filter.label,
                                selected = statusFilter == filter,
                                onClick = { statusFilter = filter },
                            )
                        }
                        groups.forEach { group ->
                            FilterPill(
                                text = group.label,
                                badge = group.rules.size.toString(),
                                selected = groupFilter == group.label,
                                onClick = {
                                    groupFilter = if (groupFilter == group.label) null else group.label
                                },
                            )
                        }
                    }
                }

                if (rules.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "规则库为空",
                            subtitle = "点击「导入 WorkBench」从设备或电脑传来的文件中选择规则 JSON，导入后会作为规则库；也可以用文件导入或剪贴板导入新增规则。",
                            primaryActionLabel = "导入 WorkBench 规则文件",
                            onPrimaryAction = { showImportChoice = true },
                        )
                    }
                } else if (visibleGroups.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Search,
                            title = "没有匹配的规则",
                            subtitle = "试试更换关键词，或清除状态和分组筛选。",
                            primaryActionLabel = "清除筛选",
                            onPrimaryAction = {
                                query = ""
                                statusFilter = RuleStatusFilter.ALL
                                groupFilter = null
                            },
                        )
                    }
                } else {
                    visibleGroups.forEach { (label, groupRules) ->
                        item(key = "group-$label") {
                            val isCollapsed = collapsed[label] == true
                            val allEnabled = groupRules.all { it.enabled }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .clickable { collapsed[label] = !isCollapsed }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                    contentDescription = if (isCollapsed) "展开" else "折叠",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        groupRules.count { it.enabled }.toString() + " / " + groupRules.size + " 条已启用",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                CountBadge(groupRules.size.toString())
                                Spacer(Modifier.width(6.dp))
                                Switch(
                                    checked = allEnabled,
                                    onCheckedChange = { viewModel.setGroupEnabled(label, it) },
                                )
                            }
                        }

                        if (collapsed[label] != true) {
                            groupRules.forEach { rule ->
                                item(key = rule.id) {
                                    RuleManageCard(
                                        rule = rule,
                                        expanded = expandedCards[rule.id] == true,
                                        onToggleExpand = { expandedCards[rule.id] = expandedCards[rule.id] != true },
                                        onToggle = { viewModel.toggleRuleEnabled(rule.id, it) },
                                        onTest = {
                                            viewModel.openRuleTest(rule.id)
                                            onOpenTest(rule.id)
                                        },
                                        onEdit = { editingRule = rule },
                                        onCopy = {
                                            clipboard.setText(AnnotatedString(viewModel.exportSingleRuleJson(rule)))
                                            viewModel.showToast("已复制「" + rule.name + "」规则 JSON")
                                        },
                                        onClone = { viewModel.cloneRule(rule.id) },
                                        onDelete = { pendingDelete = rule },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPasteSheet) {
        PasteImportSheet(
            text = pasteText,
            onTextChange = { pasteText = it },
            onPasteClipboard = { pasteText = clipboard.getText()?.text.orEmpty() },
            onImport = {
                viewModel.importRulesFromJson(pasteText, "剪贴板导入")
                showPasteSheet = false
            },
            onDismiss = { showPasteSheet = false },
            previewCount = { viewModel.previewImportCount(it) },
        )
    }

    editingRule?.let { target ->
        RuleEditSheet(
            rule = target,
            initialJson = viewModel.exportSingleRuleJson(target),
            onDismiss = { editingRule = null },
            onSaveBasic = { name, url, method, enabled, executeJs ->
                viewModel.updateRuleDetails(target.id, name, url, method, enabled, executeJs)
                editingRule = null
            },
            onSaveJson = { json ->
                val result = viewModel.saveRuleJson(target.id, json)
                if (result.isSuccess) editingRule = null
                result
            },
            onCopyJson = { json ->
                clipboard.setText(AnnotatedString(json))
                viewModel.showToast("已复制规则 JSON")
            },
            previewJson = { json -> viewModel.previewImportCount(json) },
        )
    }

    pendingDelete?.let { rule ->
        AppDialog(
            title = "删除规则",
            icon = Icons.Rounded.DeleteOutline,
            iconTint = AccentRose,
            onDismiss = { pendingDelete = null },
            content = {
                Text(
                    "确定删除「" + rule.name + "」吗？只会删除应用内的规则副本。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogActionButton(text = "取消", onClick = { pendingDelete = null }, modifier = Modifier.weight(1f))
                    DialogActionButton(
                        text = "删除",
                        filled = true,
                        containerColor = AccentRose,
                        onClick = {
                            viewModel.deleteRule(rule.id)
                            pendingDelete = null
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            },
        )
    }

    if (showImportChoice) {
        WorkbenchImportChoiceDialog(
            onPcUpload = {
                showImportChoice = false
                if (viewModel.startPcUpload()) showPcUpload = true
                // Android 17 起访问局域网需要本地网络权限，打开时向用户申请
                if (!viewModel.hasLocalNetworkPermission()) {
                    localNetworkPermissionLauncher.launch(android.Manifest.permission.ACCESS_LOCAL_NETWORK)
                }
            },
            onPickFile = {
                showImportChoice = false
                workbenchPicker.launch(workbenchTypes)
            },
            onDismiss = { showImportChoice = false },
        )
    }

    if (showPcUpload) {
        PcUploadDialog(viewModel = viewModel, onDismiss = { showPcUpload = false })
    }

    pendingReplace?.let { list ->
        AppDialog(
            title = "覆盖导入 WorkBench 规则",
            subtitle = "确认后才会替换现有规则",
            icon = Icons.Rounded.AutoAwesome,
            iconTint = AccentAmber,
            onDismiss = { pendingReplace = null },
            content = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CountBox(label = "现有规则", count = rules.size, modifier = Modifier.weight(1f))
                    Text("→", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    CountBox(label = "文件中的规则", count = list.size, highlight = true, modifier = Modifier.weight(1f))
                }
                Text(
                    "将用文件中的 " + list.size + " 条规则替换现有的 " + rules.size + " 条规则。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "文件中仍存在的规则（同 id 或同名同分组）会保留首页数据源、列数和转换模型设置。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogActionButton(text = "取消", onClick = { pendingReplace = null }, modifier = Modifier.weight(1f))
                    DialogActionButton(
                        text = "确认覆盖",
                        filled = true,
                        onClick = {
                            viewModel.replaceRulesWithWorkbench(list)
                            pendingReplace = null
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            },
        )
    }

    if (confirmClear) {
        AppDialog(
            title = "清空所有规则",
            icon = Icons.Rounded.DeleteOutline,
            iconTint = AccentRose,
            onDismiss = { confirmClear = false },
            content = {
                Text(
                    "确定清空应用内的全部 " + rules.size + " 条规则吗？不会修改 WorkBench 本地原始规则文件。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogActionButton(text = "取消", onClick = { confirmClear = false }, modifier = Modifier.weight(1f))
                    DialogActionButton(
                        text = "清空",
                        filled = true,
                        containerColor = AccentRose,
                        onClick = {
                            viewModel.clearAllRules()
                            confirmClear = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            },
        )
    }
}

@Composable
private fun StatBlock(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.86f))
    }
}

@Composable
private fun ActionPill(
    text: String,
    icon: ImageVector,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .border(
                0.7.dp,
                if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (filled) Color.White else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (filled) Color.White else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun FilterPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    badge: String? = null,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .border(
                0.7.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        )
        if (badge != null) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CountBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun RuleManageCard(
    rule: SavedWebParserRule,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onClone: () -> Unit,
    onDelete: () -> Unit,
) {
    val roleColor = roleColor(rule.role)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .clickable(onClick = onToggleExpand)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SoftBadge(rule.role.label, roleColor)
                    Text(
                        rule.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SoftBadge(rule.method, MaterialTheme.colorScheme.onSurfaceVariant)
                    if (rule.executeJs) SoftBadge("JS", AccentAmber)
                    if (!rule.enabled) SoftBadge("已停用", AccentRose)
                }
            }
            Switch(checked = rule.enabled, onCheckedChange = onToggle)
        }

        Text(
            text = rule.url.ifBlank { "未设置默认 URL" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SummaryLine("容器", rule.tree.containers.filter { it.isNotBlank() }.joinToString(" | ").ifBlank { "未设置" })
                SummaryLine("条目选择器", rule.tree.itemSelectors.filter { it.isNotBlank() }.joinToString(" | ").ifBlank { "容器本身" })
                SummaryLine("字段数量", rule.tree.fields.size.toString())
                SummaryLine("子节点数", rule.tree.childrens.size.toString())
                SummaryLine("请求参数", rule.queryParams.size.toString())
                SummaryLine("更新时间", formatRuleTime(rule.updatedAt))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CardAction("测试", Icons.Rounded.BugReport, MaterialTheme.colorScheme.primary, onTest)
            CardAction("编辑", Icons.Rounded.Edit, MaterialTheme.colorScheme.onSurface, onEdit)
            CardAction("复制", Icons.Rounded.ContentCopy, MaterialTheme.colorScheme.onSurface, onCopy)
            CardAction("克隆", Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.onSurface, onClone)
            CardAction("删除", Icons.Rounded.DeleteOutline, AccentRose, onDelete)
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(78.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CardAction(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun SoftBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}

private fun roleColor(role: RuleRole): Color = when (role) {
    RuleRole.VIDEO_LIST -> AccentIndigo
    RuleRole.VIDEO_DETAIL -> AccentRose
    RuleRole.SEARCH -> AccentCyan
    RuleRole.USER_LIST, RuleRole.USER_DETAIL -> AccentAmber
    RuleRole.MAKER_LIST, RuleRole.MAKER_DETAIL -> AccentEmerald
    RuleRole.GENERAL -> Color(0xFF64748B)
}

private fun formatRuleTime(timestamp: Long): String {
    if (timestamp <= 0L) return "未知"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(timestamp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PasteImportSheet(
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
private fun RuleEditSheet(
    rule: SavedWebParserRule,
    initialJson: String,
    onDismiss: () -> Unit,
    onSaveBasic: (String, String, String, Boolean, Boolean) -> Unit,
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
                ToggleRow("需要 JS 渲染", "仅作标记，列表抓取仍按当前请求方式执行", executeJs) { executeJs = it }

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
                    onClick = { onSaveBasic(name, url, method, enabled, executeJs) },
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
private fun CountBox(label: String, count: Int, modifier: Modifier = Modifier, highlight: Boolean = false) {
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
