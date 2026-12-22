package com.account.cavideo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.engine.HomeConversionModel
import com.account.cavideo.data.engine.HomeSourceModel
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentRose
import kotlinx.coroutines.launch

/**
 * 首页转换模型编辑器。
 * 把源数据字段映射到「视频信息」字段，保存后才会被首页使用。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeConversionEditor(
    editorKey: String,
    model: HomeSourceModel,
    required: Boolean,
    sourceKeys: Set<String>,
    savedJson: String,
    onSuggest: suspend () -> Result<HomeConversionModel>,
    onSave: (String) -> Result<Unit>,
    onClear: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var text by remember(editorKey, savedJson) {
        mutableStateOf(
            if (savedJson.isBlank()) "" else runCatching { HomeConversionModel.parse(savedJson).toPrettyJson() }.getOrDefault(savedJson),
        )
    }
    var message by remember(editorKey) { mutableStateOf("") }
    var ok by remember(editorKey) { mutableStateOf(false) }
    var suggesting by remember(editorKey) { mutableStateOf(false) }

    val saved = savedJson.isNotBlank()
    Text(
        when {
            saved -> "已配置转换模型，首页会先按它转换成视频信息再显示。"
            required -> "当前数据源输出的是「" + model.label + "」，需要保存转换模型后才能在首页显示。"
            else -> "当前规则输出的是「视频信息」，无需转换即可在首页显示；如需改字段也可以配置转换模型。"
        },
        style = MaterialTheme.typography.bodySmall,
        color = if (required && !saved) AccentRose else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (required && !saved) FontWeight.SemiBold else FontWeight.Normal,
    )
    if (sourceKeys.isNotEmpty()) {
        Text(
            "源字段：" + sourceKeys.joinToString("、"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; message = "" },
        label = { Text("转换模型 JSON") },
        placeholder = { Text("{\"name\":\"title\",\"pic\":\"cover\"}") },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        minLines = 5,
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
    )
    Text(
        "格式一：{\"name\":\"title\",\"pic\":\"cover\"}，键是视频信息字段，值是源字段 key。\n" +
            "格式二：{\"mapping\":{\"name\":\"title\"},\"fixed\":{\"type\":\"电影\"}}，fixed 为固定值，固定值优先于映射。\n" +
            "可用字段：" + HomeConversionModel.VIDEO_INFO_FIELDS.joinToString("、") { it + " " + (HomeConversionModel.FIELD_LABELS[it] ?: "") },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(
            enabled = !suggesting,
            shape = RoundedCornerShape(999.dp),
            onClick = {
                suggesting = true
                scope.launch {
                    val result = onSuggest()
                    suggesting = false
                    result.onSuccess {
                        text = it.toPrettyJson()
                        ok = true
                        message = "已填入建议映射，保存后才会生效"
                    }.onFailure {
                        ok = false
                        message = "获取建议失败：" + (it.message ?: "未知错误")
                    }
                }
            },
        ) {
            if (suggesting) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(6.dp))
            }
            Text(
                when (model) {
                    HomeSourceModel.USER_INFO -> "填入用户信息建议"
                    HomeSourceModel.MAKER_INFO -> "填入制造商信息建议"
                    else -> "自动匹配"
                },
            )
        }
        OutlinedButton(
            shape = RoundedCornerShape(999.dp),
            onClick = {
                val result = runCatching { HomeConversionModel.parse(text) }
                ok = result.isSuccess
                message = if (result.isSuccess) {
                    val m = result.getOrThrow()
                    "校验通过：映射 " + m.mapping.size + " 个字段，固定值 " + m.fixed.size + " 个"
                } else {
                    "校验失败：" + (result.exceptionOrNull()?.message ?: "格式错误")
                }
            },
        ) { Text("校验") }
        Button(
            shape = RoundedCornerShape(999.dp),
            onClick = {
                val result = onSave(text)
                ok = result.isSuccess
                message = if (result.isSuccess) "转换模型已保存" else "保存失败：" + (result.exceptionOrNull()?.message ?: "格式错误")
            },
        ) { Text("保存转换模型") }
        if (saved) {
            TextButton(onClick = { onClear(); text = "" }) { Text("清除") }
        }
    }
    if (message.isNotBlank()) {
        Text(message, style = MaterialTheme.typography.bodySmall, color = if (ok) AccentEmerald else AccentRose)
    }
}
