package com.account.cavideo.ui.screens.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.model.SiteEndpointType
import com.account.cavideo.ui.components.GlassSurface
import com.account.cavideo.ui.components.pageRootBackground
import com.account.cavideo.ui.viewmodel.MainViewModel

@Composable
fun RuleTestScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val sources by viewModel.sources.collectAsState()
    val state by viewModel.ruleTestState.collectAsState()
    val selectedSource = sources.firstOrNull { it.id == state.sourceId } ?: sources.firstOrNull()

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
                .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("站点端点调试", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "选择站点与端点，填写参数后查看最终 URL 与解析结果",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. 选站点
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldLabel("站点源")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sources.forEach { src ->
                        SelectPill(src.name, selectedSource?.id == src.id) {
                            val firstEp = src.endpoints.keys.firstOrNull() ?: SiteEndpointType.HOME
                            viewModel.updateRuleTestState {
                                it.copy(sourceId = src.id, endpointType = firstEp, result = null)
                            }
                        }
                    }
                }
            }

            // 2. 选端点
            if (selectedSource != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldLabel("端点")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        selectedSource.endpoints.keys.forEach { ep ->
                            SelectPill("${ep.label} (${ep.key})", state.endpointType == ep) {
                                viewModel.updateRuleTestState { it.copy(endpointType = ep, result = null) }
                            }
                        }
                    }
                }
            }

            // 3. 参数输入
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldLabel("请求参数")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DebugTextField(
                        value = state.keyword,
                        onValueChange = { v -> viewModel.updateRuleTestState { it.copy(keyword = v) } },
                        placeholder = "keyword / id / type",
                        modifier = Modifier.weight(1f),
                    )
                    DebugTextField(
                        value = state.page,
                        onValueChange = { v -> viewModel.updateRuleTestState { it.copy(page = v) } },
                        placeholder = "page",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.width(88.dp),
                    )
                }
                DebugTextField(
                    value = state.customUrl,
                    onValueChange = { v -> viewModel.updateRuleTestState { it.copy(customUrl = v) } },
                    placeholder = "覆盖 URL（可选，测详情 / 分类页时填写）",
                    keyboardType = KeyboardType.Uri,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            RunButton(
                running = state.isRunning,
                enabled = !state.isRunning && selectedSource != null,
                onClick = { viewModel.runRuleTest() },
            )

            // 4. 结果展示
            state.result?.let { res ->
                GlassSurface(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!res.ok) {
                            Text("执行失败", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                            Text(res.error ?: "未知错误", style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text(
                                "HTTP ${res.statusCode} · ${res.elapsedMs}ms · ${res.summary}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                res.finalUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                res.formattedOutput,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp),
    )
}

/** 与站点源管理弹框一致的输入框：14.dp 圆角、柔和描边与通透底色，不用浮动 label */
@Composable
private fun DebugTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val scheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = scheme.primary,
            unfocusedBorderColor = scheme.outline.copy(alpha = 0.6f),
            focusedContainerColor = scheme.surface.copy(alpha = 0.55f),
            unfocusedContainerColor = scheme.surface.copy(alpha = 0.4f),
            cursorColor = scheme.primary,
            focusedPlaceholderColor = scheme.onSurfaceVariant.copy(alpha = 0.7f),
            unfocusedPlaceholderColor = scheme.onSurfaceVariant.copy(alpha = 0.6f),
        ),
        modifier = modifier,
    )
}

/** 站点 / 端点选择胶囊 */
@Composable
private fun SelectPill(text: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(shape)
            .background(if (selected) scheme.primary else scheme.surface.copy(alpha = 0.6f))
            .then(if (selected) Modifier else Modifier.border(0.8.dp, scheme.outline.copy(alpha = 0.6f), shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else scheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun RunButton(running: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val active = enabled || running
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) scheme.primary else scheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val fg = if (active) Color.White else scheme.onSurfaceVariant
        if (running) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = fg)
            Spacer(Modifier.width(8.dp))
            Text("请求解析中…", color = fg, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        } else {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = fg)
            Spacer(Modifier.width(6.dp))
            Text("运行测试", color = fg, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
