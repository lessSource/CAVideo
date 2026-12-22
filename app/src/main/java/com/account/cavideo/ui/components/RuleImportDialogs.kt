package com.account.cavideo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.account.cavideo.ui.components.AppDialog
import com.account.cavideo.ui.components.DialogActionButton
import com.account.cavideo.ui.components.DialogOptionCard
import com.account.cavideo.ui.theme.AccentEmerald
import com.account.cavideo.ui.theme.AccentRose
import com.account.cavideo.ui.viewmodel.MainViewModel

/** 「导入 WorkBench」方式选择 */
@Composable
fun WorkbenchImportChoiceDialog(
    onPcUpload: () -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppDialog(
        title = "导入 WorkBench 规则",
        subtitle = "导入后会覆盖当前规则库",
        icon = Icons.Rounded.UploadFile,
        onDismiss = onDismiss,
        content = {
            DialogOptionCard(
                icon = Icons.Rounded.Computer,
                title = "从电脑上传",
                subtitle = "在电脑浏览器打开手机显示的地址，直接上传规则文件",
                onClick = onPcUpload,
            )
            DialogOptionCard(
                icon = Icons.Rounded.FileOpen,
                title = "选择文件",
                subtitle = "打开系统文件选择器，选择设备上的规则 JSON",
                onClick = onPickFile,
            )
        },
        actions = {
            DialogActionButton(text = "取消", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        },
    )
}

/** 从电脑上传：显示访问地址和等待状态 */
@Composable
fun PcUploadDialog(
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
) {
    val info by viewModel.pcUploadInfo.collectAsState()
    val status by viewModel.pcUploadStatus.collectAsState()
    val clipboard = LocalClipboardManager.current

    DisposableEffect(Unit) {
        onDispose { viewModel.stopPcUpload() }
    }

    // 用户去系统设置开启「本地网络」权限后返回时，自动启动上传服务
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.retryPcUploadIfLocalNetworkGranted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AppDialog(
        title = "从电脑上传规则",
        subtitle = "电脑与手机连接同一个 Wi-Fi",
        icon = Icons.Rounded.Computer,
        onDismiss = onDismiss,
        // 切到电脑操作时，误触弹框外或按返回键不应关闭弹框并停止上传服务
        dismissOnOutsideOrBack = false,
        content = {
            val current = info
            Text(
                "在电脑浏览器输入下面的地址，选择规则 JSON 上传：",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (current == null) {
                Text("上传服务未启动", color = MaterialTheme.colorScheme.error)
            } else {
                if (current.urls.isEmpty()) {
                    Text(
                        "没有获取到局域网地址，请确认手机已连接 Wi-Fi。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                current.urls.forEach { url ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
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
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable {
                                    clipboard.setText(AnnotatedString(url))
                                    viewModel.showToast("已复制地址")
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("复制地址", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                current.emulatorHint?.let { hint ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val failed = status.startsWith("上传失败")
            val received = status.startsWith("已收到")
            val statusColor = when {
                failed -> AccentRose
                received -> AccentEmerald
                else -> MaterialTheme.colorScheme.primary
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
                    failed -> Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
                    received -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
                    else -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = statusColor)
                }
                Spacer(Modifier.width(8.dp))
                Text(status, style = MaterialTheme.typography.bodyMedium, color = statusColor, fontWeight = FontWeight.Medium)
            }
            Text(
                "上传完成前请保持此弹框打开（点下方「停止并关闭」才会停止服务）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "收到文件后，需要在手机上确认才会覆盖规则。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        actions = {
            DialogActionButton(text = "停止并关闭", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        },
    )
}

