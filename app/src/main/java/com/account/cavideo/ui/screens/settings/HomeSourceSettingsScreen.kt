package com.account.cavideo.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.HomeDataSourceConfig
import com.account.cavideo.data.model.HomeDataSourceMode
import com.account.cavideo.data.model.defaultRuleColumns
import com.account.cavideo.ui.components.BouncyOverscrollBox
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@Composable
fun HomeSourceSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsState()
    val rules by viewModel.rules.collectAsState()
    val saved = settings.homeDataSource
    val scope = rememberCoroutineScope()

    var mode by remember(saved) { mutableStateOf(if (saved.mode == HomeDataSourceMode.NONE) HomeDataSourceMode.RULE else saved.mode) }
    var ruleId by remember(saved) { mutableStateOf(saved.ruleId) }
    var apiUrl by remember(saved) { mutableStateOf(saved.apiUrl) }
    var apiMethod by remember(saved) { mutableStateOf(saved.apiMethod.ifBlank { "GET" }) }
    var apiHeaders by remember(saved) { mutableStateOf(saved.apiHeaders) }
    var apiBody by remember(saved) { mutableStateOf(saved.apiBody) }
    var listPath by remember(saved) { mutableStateOf(saved.listPath) }
    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf("") }
    var testOk by remember { mutableStateOf(false) }

    fun draft(): HomeDataSourceConfig = HomeDataSourceConfig(
        mode = mode,
        ruleId = ruleId,
        apiUrl = apiUrl.trim(),
        apiMethod = apiMethod,
        apiHeaders = apiHeaders,
        apiBody = apiBody,
        listPath = listPath.trim(),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageRootBackground()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column {
                Text("首页数据源", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "首页展示指定规则或自定义接口返回的内容",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        BouncyOverscrollBox(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ModeCard(
                    selected = mode == HomeDataSourceMode.RULE,
                    title = "使用指定规则",
                    subtitle = "从规则库中选择一条规则作为首页内容来源",
                    icon = { Icon(Icons.Rounded.Rule, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { mode = HomeDataSourceMode.RULE },
                )
                ModeCard(
                    selected = mode == HomeDataSourceMode.API,
                    title = "使用自定义接口",
                    subtitle = "填写 JSON 接口地址，支持 {page} 分页占位符",
                    icon = { Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { mode = HomeDataSourceMode.API },
                )

                if (mode == HomeDataSourceMode.RULE) {
                    SourceGroup("选择规则（仅支持后缀为 home 的规则）") {
                        val candidates = rules.filter { it.enabled && it.isHomeRule }
                        if (candidates.isEmpty()) {
                            Text(
                                "规则库里没有后缀为 home 的已启用规则。请先到规则管理导入或启用以 home 结尾的首页规则。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        candidates.forEach { rule ->
                            val selected = rule.id == ruleId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    )
                                    .clickable { ruleId = rule.id }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = selected, onClick = { ruleId = rule.id })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rule.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        rule.groupLabel + " · " + rule.ruleMode.label + " · " + rule.url.ifBlank { "未设置 URL" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                if (mode == HomeDataSourceMode.RULE && ruleId.isNotBlank()) {
                    val convRule = rules.firstOrNull { it.id == ruleId }
                    if (convRule != null) {
                        val ruleModel = viewModel.homeRuleModel(convRule)
                        SourceGroup("转换模型 → 视频信息") {
                            HomeConversionEditor(
                                editorKey = "rule:" + convRule.id,
                                model = ruleModel,
                                required = ruleModel != com.account.cavideo.data.engine.HomeSourceModel.VIDEO_INFO,
                                sourceKeys = viewModel.homeRuleFieldKeys(convRule),
                                savedJson = settings.homeRuleConversions[convRule.id].orEmpty(),
                                onSuggest = {
                                    Result.success(
                                        com.account.cavideo.data.engine.HomeConversionModel.suggestionFor(
                                            ruleModel, viewModel.homeRuleFieldKeys(convRule),
                                        ),
                                    )
                                },
                                onSave = { viewModel.saveHomeRuleConversion(convRule.id, it) },
                                onClear = { viewModel.clearHomeRuleConversion(convRule.id) },
                            )
                        }
                    }
                }

                if (mode == HomeDataSourceMode.RULE && ruleId.isNotBlank()) {
                    val selectedRule = rules.firstOrNull { it.id == ruleId }
                    val defaultCols = defaultRuleColumns(selectedRule?.name.orEmpty())
                    val manual = settings.homeRuleColumns[ruleId]
                    SourceGroup("首页列表列数") {
                        Text(
                            (selectedRule?.name ?: "当前规则") + " · 默认 " + defaultCols + " 列" +
                                if (defaultCols == 1) "（whats 开头的规则默认 1 列）" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (selectedRule?.ruleMode != AppRuleMode.BROWSE) {
                            Text(
                                "当前规则按站点前缀为视频类型，首页固定两列；下面的列数设置仅在浏览类型的站点生效。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        ColumnChoiceRow(
                            manual = manual,
                            defaultCols = defaultCols,
                            onChoose = { viewModel.setHomeRuleColumns(ruleId, it) },
                        )
                        Text(
                            "列数按规则分别保存，切换到这条规则时会使用这里的设置。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (mode == HomeDataSourceMode.API) {
                    SourceGroup("接口配置") {
                        OutlinedTextField(
                            value = apiUrl,
                            onValueChange = { apiUrl = it },
                            label = { Text("请求地址 URL") },
                            placeholder = { Text("https://example.com/api/vod?pg={page}") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("GET", "POST").forEach { method ->
                                val selected = apiMethod == method
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { apiMethod = method }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(method, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = apiHeaders,
                            onValueChange = { apiHeaders = it },
                            label = { Text("请求头（可选，每行 Key: Value）") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            minLines = 2,
                        )
                        if (apiMethod == "POST") {
                            OutlinedTextField(
                                value = apiBody,
                                onValueChange = { apiBody = it },
                                label = { Text("POST 请求体（可选）") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                minLines = 2,
                            )
                        }
                        OutlinedTextField(
                            value = listPath,
                            onValueChange = { listPath = it },
                            label = { Text("JSON 列表路径（可选）") },
                            placeholder = { Text("例如 data.list，留空自动识别") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                        )
                        Text(
                            "留空时会自动识别 list、data、data.list、data.items、items、records 或根数组，并兼容 vod_name、vod_pic 等苹果 CMS 字段。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (mode == HomeDataSourceMode.API) {
                    SourceGroup("转换模型 → 视频信息") {
                        HomeConversionEditor(
                            editorKey = "api",
                            model = com.account.cavideo.data.engine.HomeSourceModel.CUSTOM_API,
                            required = true,
                            sourceKeys = emptySet(),
                            savedJson = settings.homeApiConversion,
                            onSuggest = {
                                viewModel.previewApiFieldKeys(draft()).map { keys ->
                                    com.account.cavideo.data.engine.HomeConversionModel.suggestionFor(
                                        com.account.cavideo.data.engine.HomeSourceModel.CUSTOM_API, keys,
                                    )
                                }
                            },
                            onSave = { viewModel.saveHomeApiConversion(it) },
                            onClear = { viewModel.clearHomeApiConversion() },
                        )
                    }
                }

                if (mode == HomeDataSourceMode.API) {
                    val manualApi = settings.homeApiColumns.takeIf { it in 1..3 }
                    SourceGroup("首页列表列数") {
                        Text(
                            "自定义接口按视频类型显示，首页固定两列。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "自定义接口 · 默认 2 列",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ColumnChoiceRow(
                            manual = manualApi,
                            defaultCols = 2,
                            onChoose = { viewModel.setHomeApiColumns(it) },
                        )
                        Text(
                            "接口的列数单独保存，不影响各规则的列数设置。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (testMessage.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (testOk) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AccentEmerald, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            testMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (testOk) AccentEmerald else AccentRose,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    if (testing) return@OutlinedButton
                    testing = true
                    testMessage = ""
                    scope.launch {
                        val result = viewModel.testHomeDataSource(draft())
                        testing = false
                        testOk = result.isSuccess
                        testMessage = if (result.isSuccess) {
                            "测试成功，获取到 " + result.getOrNull() + " 条数据"
                        } else {
                            "测试失败：" + (result.exceptionOrNull()?.message ?: "未知错误")
                        }
                    }
                },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                if (testing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Text("测试数据源")
            }
            Button(
                onClick = {
                    val config = draft()
                    val validHomeRule = mode != HomeDataSourceMode.RULE ||
                        rules.any { it.id == config.ruleId && it.enabled && it.isHomeRule }
                    if (!config.isConfigured || !validHomeRule) {
                        testOk = false
                        testMessage = if (mode == HomeDataSourceMode.RULE) "请选择一条后缀为 home 的规则" else "请填写接口地址"
                    } else {
                        viewModel.saveHomeDataSource(config)
                        onBack()
                    }
                },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text("保存并应用")
            }
        }
    }
}

@Composable
private fun ModeCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                if (selected) 1.4.dp else 0.6.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RadioButton(selected = selected, onClick = onClick)
    }
}

@Composable
private fun SourceGroup(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun ColumnChoiceRow(
    manual: Int?,
    defaultCols: Int,
    onChoose: (Int?) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ColumnChoiceChip("跟随默认", selected = manual == null, onClick = { onChoose(null) })
        listOf(1, 2, 3).forEach { cols ->
            ColumnChoiceChip(cols.toString() + " 列", selected = manual == cols, onClick = { onChoose(cols) })
        }
    }
}

@Composable
private fun ColumnChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        )
    }
}
