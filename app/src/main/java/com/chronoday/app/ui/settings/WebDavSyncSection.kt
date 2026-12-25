package com.chronoday.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.chronoday.app.data.sync.WebDavBackupFile
import com.chronoday.app.data.sync.WebDavConfig
import com.chronoday.app.domain.backup.RestoreMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun WebDavSyncContent(
    savedConfig: WebDavConfig,
    isLocked: Boolean,
    isTesting: Boolean,
    isSaving: Boolean,
    isUploading: Boolean,
    isRestoring: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onUnlockEdit: () -> Unit,
    onCancelEdit: () -> Unit,
    onSaveAndVerify: (WebDavConfig) -> Unit,
    onSaveToggles: (WebDavConfig) -> Unit,
    onTestConnection: (WebDavConfig) -> Unit,
    onUploadNow: (WebDavConfig) -> Unit,
    onFetchBackups: (WebDavConfig) -> Unit
) {
    var serverUrl by remember(savedConfig.serverUrl) { mutableStateOf(savedConfig.serverUrl) }
    var username by remember(savedConfig.username) { mutableStateOf(savedConfig.username) }
    var password by remember(savedConfig.password) { mutableStateOf(savedConfig.password) }
    var remoteDir by remember(savedConfig.remoteDir) { mutableStateOf(savedConfig.remoteDir) }
    var autoSync by remember(savedConfig.autoSyncEnabled) { mutableStateOf(savedConfig.autoSyncEnabled) }
    var includeApiKey by remember(savedConfig.includeApiKey) { mutableStateOf(savedConfig.includeApiKey) }
    var showPassword by remember { mutableStateOf(false) }

    val anyBusy = isTesting || isSaving || isUploading || isRestoring

    fun currentDraft(): WebDavConfig = savedConfig.copy(
        serverUrl = serverUrl.trim(),
        username = username.trim(),
        password = password,
        remoteDir = remoteDir.trim().ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR },
        autoSyncEnabled = autoSync,
        includeApiKey = includeApiKey
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "支持坚果云免费版、自家 NAS、AList、Koofr 等标准 WebDAV 网盘，云端自动保留最近 5 份历史快照，换机或重装一键还原。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 坚果云快捷预设
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = serverUrl.trim().equals(WebDavConfig.JIANGUOYUN_URL, ignoreCase = true),
                enabled = !isLocked,
                onClick = {
                    if (!anyBusy) {
                        serverUrl = WebDavConfig.JIANGUOYUN_URL
                        if (remoteDir.isBlank()) remoteDir = WebDavConfig.DEFAULT_REMOTE_DIR
                        onClearError()
                    }
                },
                label = { Text("坚果云预设") }
            )
            Text(
                text = "坚果云请填「应用专用密码」",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedTextField(
            value = serverUrl,
            onValueChange = {
                if (!anyBusy) {
                    serverUrl = it
                    onClearError()
                }
            },
            enabled = !isLocked,
            readOnly = isLocked,
            isError = !isLocked && errorMessage != null,
            label = { Text(if (isLocked) "WebDAV 服务器地址（已锁定）" else "WebDAV 服务器地址 (https://...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        OutlinedTextField(
            value = username,
            onValueChange = {
                if (!anyBusy) {
                    username = it
                    onClearError()
                }
            },
            enabled = !isLocked,
            readOnly = isLocked,
            isError = !isLocked && errorMessage != null,
            label = { Text(if (isLocked) "账号 / 邮箱（已锁定）" else "账号 / 邮箱") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        OutlinedTextField(
            value = password,
            onValueChange = {
                if (!anyBusy) {
                    password = it
                    onClearError()
                }
            },
            enabled = !isLocked,
            readOnly = isLocked,
            isError = !isLocked && errorMessage != null,
            label = { Text(if (isLocked) "应用专用密码（已锁定）" else "应用专用密码") },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showPassword) "隐藏密码" else "显示密码"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        OutlinedTextField(
            value = remoteDir,
            onValueChange = {
                if (!anyBusy) {
                    remoteDir = it
                    onClearError()
                }
            },
            enabled = !isLocked,
            readOnly = isLocked,
            isError = !isLocked && errorMessage != null,
            label = { Text(if (isLocked) "云端目录名（已锁定）" else "云端目录名") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        errorMessage?.let { errMsg ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errMsg,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // 第一行按钮（与天气数据源完全一致）：左侧测试连接/重新测试，右侧保存并验证/修改配置
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { if (!anyBusy) onTestConnection(currentDraft()) },
                modifier = Modifier.weight(1f)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (isLocked) "重新测试" else "测试连接")
            }

            if (isLocked) {
                Button(
                    onClick = { if (!anyBusy) onUnlockEdit() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("修改配置")
                }
            } else {
                Button(
                    onClick = { if (!anyBusy) onSaveAndVerify(currentDraft()) },
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("验证中...")
                    } else {
                        Text("保存并验证")
                    }
                }
            }
        }

        if (savedConfig.isConfigured && !isLocked) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        if (!anyBusy) {
                            serverUrl = savedConfig.serverUrl
                            username = savedConfig.username
                            password = savedConfig.password
                            remoteDir = savedConfig.remoteDir
                            onCancelEdit()
                        }
                    }
                ) {
                    Text("取消修改")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("每日自动静默备份", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "连接网络时后台自动上传最新备份",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = autoSync,
                onCheckedChange = {
                    autoSync = it
                    onSaveToggles(savedConfig.copy(autoSyncEnabled = it, includeApiKey = includeApiKey))
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("同步包含和风天气 Key", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "开启后换机恢复无需重新填写 API Key",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = includeApiKey,
                onCheckedChange = {
                    includeApiKey = it
                    onSaveToggles(savedConfig.copy(autoSyncEnabled = autoSync, includeApiKey = it))
                }
            )
        }

        // 第二行按钮：左边立即备份，右边云端恢复（各自独立转圈，互不干扰）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { if (!anyBusy) onUploadNow(currentDraft()) },
                modifier = Modifier.weight(1f)
            ) {
                if (isUploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text("立即备份")
            }
            OutlinedButton(
                onClick = { if (!anyBusy) onFetchBackups(currentDraft()) },
                modifier = Modifier.weight(1f)
            ) {
                if (isRestoring) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text("云端恢复")
            }
        }

        if (savedConfig.lastSyncEpochMs > 0L || savedConfig.lastSyncMessage.isNotBlank()) {
            val timeStr = if (savedConfig.lastSyncEpochMs > 0L) {
                Instant.ofEpochMilli(savedConfig.lastSyncEpochMs)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
            } else {
                ""
            }
            Text(
                text = listOf(timeStr, savedConfig.lastSyncMessage).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun WebDavRestoreDialog(
    backups: List<WebDavBackupFile>,
    isBusy: Boolean,
    onRestore: (fileName: String, mode: RestoreMode) -> Unit,
    onDismiss: () -> Unit
) {
    val latest = backups.firstOrNull()

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("从云端恢复备份") },
        text = {
            if (latest == null) {
                Text(
                    text = "云端目录暂无备份文件，请先在旧设备点击「立即备份」。",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                val sizeText = if (latest.sizeBytes > 0L) {
                    String.format(Locale.US, "%.1f KB", latest.sizeBytes / 1024.0)
                } else {
                    ""
                }
                val timeLabel = formatBackupTime(latest)
                val meta = listOf(latest.fileName, sizeText).filter { it.isNotBlank() }.joinToString(" · ")

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "已读取到云端最新配置备份：",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = timeLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "「覆盖恢复」会替换当前全部数据；「合并恢复」仅追加缺失条目。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (latest != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onRestore(latest.fileName, RestoreMode.MERGE) },
                        enabled = !isBusy
                    ) {
                        Text("合并恢复")
                    }
                    Button(
                        onClick = { onRestore(latest.fileName, RestoreMode.OVERWRITE) },
                        enabled = !isBusy
                    ) {
                        Text("覆盖恢复")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text("关闭")
            }
        }
    )
}

private fun formatBackupTime(file: WebDavBackupFile): String {
    if (file.lastModified.isNotBlank()) {
        val parsed = runCatching {
            java.time.ZonedDateTime.parse(
                file.lastModified,
                java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME
            ).withZoneSameInstant(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        }.getOrNull()
        if (!parsed.isNullOrBlank()) return "更新时间：$parsed"
    }
    // 兼容旧版按时间戳命名的备份文件
    val raw = file.fileName.removePrefix("chronoday_backup_").removeSuffix(".json")
    return if (raw.length == 15 && raw[8] == '_') {
        "备份时间：${raw.substring(0, 4)}-${raw.substring(4, 6)}-${raw.substring(6, 8)} ${raw.substring(9, 11)}:${raw.substring(11, 13)}:${raw.substring(13, 15)}"
    } else {
        "云端最新配置"
    }
}
