package com.tcmfactory.feature.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.tcmfactory.BuildConfig
import com.tcmfactory.data.update.AppUpdateState

/**
 * 应用更新弹窗。启动自动检查与设置页手动检查共用。
 *
 * 只在「有新版 / 下载中 / 可安装 / 失败（手动）」时显示；
 * 自动检查失败静默处理，不会弹这个框。
 */
@Composable
fun AppUpdateDialog(
    state: AppUpdateState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    when (state) {
        AppUpdateState.Idle,
        is AppUpdateState.Checking -> Unit

        // 只有手动点「检查更新」才会走到这里（自动检查无更新时回到 Idle，不打扰）。
        // 必须给一个明确的弹窗，否则用户点完按钮什么也没看见，会以为按钮坏了。
        AppUpdateState.UpToDate -> UpdateDialogFrame(
            title = "已是最新版本",
            onDismiss = onDismiss
        ) {
            Text(
                text = "当前版本 v${BuildConfig.VERSION_NAME}，没有可用更新。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("好") }
        }

        is AppUpdateState.Available -> UpdateDialogFrame(
            title = "发现新版本 v${state.info.versionName}",
            onDismiss = onDismiss
        ) {
            Text(
                text = "当前版本 v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.info.releaseNotes.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.info.releaseNotes.forEach { note ->
                        Text(
                            text = "· $note",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "下载完成后会自动校验安装包，再调起系统安装。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onDownload,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("立即更新") }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onOpenBrowser) { Text("浏览器下载") }
                TextButton(onClick = onDismiss) { Text("稍后") }
            }
        }

        is AppUpdateState.Downloading -> UpdateDialogFrame(
            title = "正在下载 v${state.info.versionName}",
            onDismiss = null
        ) {
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = buildString {
                    append("${(state.progress * 100).toInt()}%")
                    append(" · ${formatBytes(state.downloaded)}")
                    if (state.total > 0) append(" / ${formatBytes(state.total)}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onCancelDownload,
                modifier = Modifier.align(androidx.compose.ui.Alignment.End)
            ) { Text("取消下载") }
        }

        is AppUpdateState.Verifying -> UpdateDialogFrame(
            title = "正在校验安装包",
            onDismiss = null
        ) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "正在核对 SHA-256，确保文件完整且未被替换…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        is AppUpdateState.ReadyToInstall -> UpdateDialogFrame(
            title = "下载完成",
            onDismiss = onDismiss
        ) {
            Text(
                text = "v${state.info.versionName} 已通过校验，可以安装了。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onInstall,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("安装更新") }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("稍后") }
            }
        }

        is AppUpdateState.NeedsPermission -> UpdateDialogFrame(
            title = "需要允许安装",
            onDismiss = onDismiss
        ) {
            Text(
                text = "请在弹出的系统设置里允许「中医工厂」安装未知应用，" +
                    "然后返回这里点击「我已开启，继续安装」。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onInstall,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("打开系统设置") }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                TextButton(onClick = onInstall) { Text("我已开启，继续安装") }
            }
        }

        is AppUpdateState.Failed -> if (state.manual) {
            UpdateDialogFrame(
                title = if (state.info == null) "检查更新失败" else "更新失败",
                onDismiss = onDismiss
            ) {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                if (state.info != null) {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("重试下载") }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = onOpenBrowser) { Text("浏览器下载") }
                        TextButton(onClick = onDismiss) { Text("关闭") }
                    }
                } else {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("知道了") }
                }
            }
        }
    }
}

@Composable
private fun UpdateDialogFrame(
    title: String,
    onDismiss: (() -> Unit)?,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = { onDismiss?.invoke() }) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }
}

private fun formatBytes(value: Long): String = when {
    value >= 1024 * 1024 -> "%.1f MB".format(value / 1024.0 / 1024.0)
    value >= 1024 -> "%.1f KB".format(value / 1024.0)
    else -> "$value B"
}
