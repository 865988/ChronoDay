package com.chronoday.app.ui.alarm

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.chronoday.app.domain.model.AlarmItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class RingtoneOption(
    val uri: String,
    val title: String,
    val subtitle: String? = null,
    val isSilent: Boolean = false,
    val isLocalFile: Boolean = false
)

/**
 * App 内置闹钟铃声选择器（方案 A）：
 * - 直接读取系统全部闹钟铃声列表，点击即实时试听；
 * - 内置「系统默认闹钟」与「静音（仅震动）」选项；
 * - 顶部提供「选择本地音乐」（SAF OpenDocument + 持久化读取权限），彻底绕开系统「总是/仅此一次」误锁问题。
 */
@Composable
fun AlarmRingtonePickerDialog(
    currentUri: String,
    currentTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (uri: String, title: String) -> Unit
) {
    val context = LocalContext.current
    var selectedUri by remember { mutableStateOf(currentUri) }
    var selectedTitle by remember { mutableStateOf(currentTitle.ifBlank { "系统默认闹钟" }) }
    var systemRingtones by remember { mutableStateOf<List<RingtoneOption>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var playingUri by remember { mutableStateOf<String?>(null) }

    val previewPlayer = remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPreview() {
        runCatching {
            previewPlayer.value?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        previewPlayer.value = null
        playingUri = null
    }

    fun playPreview(uriString: String) {
        stopPreview()
        if (uriString == AlarmItem.SILENT_RINGTONE_URI) return
        val resolvedUri: Uri = uriString.takeIf { it.isNotBlank() }
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, resolvedUri)
                isLooping = false
                setOnCompletionListener {
                    playingUri = null
                }
                prepare()
                start()
            }
            previewPlayer.value = mp
            playingUri = uriString
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopPreview() }
    }

    LaunchedEffect(Unit) {
        systemRingtones = withContext(Dispatchers.IO) {
            loadSystemAlarmRingtones(context)
        }
        isLoading = false
    }

    val localAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val displayName = resolveAudioDisplayName(context, pickedUri)
            selectedUri = pickedUri.toString()
            selectedTitle = displayName
            playPreview(pickedUri.toString())
        }
    }

    val builtInOptions = remember(context) {
        val pkg = context.packageName
        listOf(
            RingtoneOption(
                uri = "android.resource://$pkg/${com.chronoday.app.R.raw.alarm_classical_morning}",
                title = "晨曲 · 格里格",
                subtitle = "交响乐实录"
            ),
            RingtoneOption(
                uri = "android.resource://$pkg/${com.chronoday.app.R.raw.alarm_classical_canon}",
                title = "D大调卡农 · 帕赫贝尔",
                subtitle = "弦乐实录"
            ),
            RingtoneOption(
                uri = "android.resource://$pkg/${com.chronoday.app.R.raw.alarm_vivaldi_spring}",
                title = "四季 · 春 · 维瓦尔第",
                subtitle = "小提琴实录"
            ),
            RingtoneOption(
                uri = "android.resource://$pkg/${com.chronoday.app.R.raw.alarm_mozart_serenade}",
                title = "G大调小夜曲 · 莫扎特",
                subtitle = "室内乐实录"
            ),
            RingtoneOption(
                uri = "android.resource://$pkg/${com.chronoday.app.R.raw.alarm_debussy_clair}",
                title = "月光 · 德彪西",
                subtitle = "钢琴实录"
            ),
            RingtoneOption(
                uri = "android.resource://$pkg/${com.chronoday.app.R.raw.alarm_chopin_nocturne}",
                title = "夜曲 Op.9 No.2 · 肖邦",
                subtitle = "钢琴实录"
            ),
            RingtoneOption(
                uri = "android.resource://$pkg/${com.chronoday.app.R.raw.alarm_satie_gymnopedie}",
                title = "吉诺佩蒂 · 萨蒂",
                subtitle = "舒缓钢琴实录"
            ),
            RingtoneOption(
                uri = "android.resource://$pkg/${com.chronoday.app.R.raw.alarm_guitar_romanza}",
                title = "爱的罗曼史",
                subtitle = "古典吉他实录"
            ),
            RingtoneOption(
                uri = "android.resource://$pkg/${com.chronoday.app.R.raw.alarm_harp_debussy}",
                title = "神圣舞曲 · 德彪西",
                subtitle = "音乐会竖琴实录"
            ),
            RingtoneOption(
                uri = "android.resource://$pkg/${com.chronoday.app.R.raw.alarm_cello_swan}",
                title = "天鹅 · 圣桑",
                subtitle = "大提琴实录"
            )
        )
    }

    val allOptions = remember(builtInOptions, systemRingtones, selectedUri, selectedTitle) {
        buildList {
            add(RingtoneOption(uri = "", title = "系统默认闹钟"))
            add(
                RingtoneOption(
                    uri = AlarmItem.SILENT_RINGTONE_URI,
                    title = "静音（仅震动）",
                    isSilent = true
                )
            )
            addAll(builtInOptions)
            val isKnown = selectedUri.isBlank() ||
                selectedUri == AlarmItem.SILENT_RINGTONE_URI ||
                builtInOptions.any { it.uri == selectedUri } ||
                systemRingtones.any { it.uri == selectedUri }
            if (!isKnown) {
                add(
                    RingtoneOption(
                        uri = selectedUri,
                        title = selectedTitle.ifBlank { "本地音乐" },
                        subtitle = "已选本地音频",
                        isLocalFile = true
                    )
                )
            }
            addAll(systemRingtones)
        }
    }

    Dialog(
        onDismissRequest = {
            stopPreview()
            onDismiss()
        }
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "选择闹钟铃声",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "点按任意铃声即可试听",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 选择本地音乐按钮（SAF 持久化权限）
                OutlinedButton(
                    onClick = {
                        stopPreview()
                        runCatching { localAudioLauncher.launch(arrayOf("audio/*")) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("从手机本地音乐选择")
                }

                // 铃声列表
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 340.dp)
                ) {
                    if (isLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(allOptions, key = { it.uri }) { option ->
                                val isSelected = option.uri == selectedUri
                                val isPlaying = playingUri == option.uri
                                Surface(
                                    onClick = {
                                        selectedUri = option.uri
                                        selectedTitle = option.title
                                        if (isPlaying) {
                                            stopPreview()
                                        } else {
                                            playPreview(option.uri)
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    },
                                    border = if (isSelected) {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                option.isSilent -> Icons.Rounded.NotificationsOff
                                                isPlaying -> Icons.Rounded.GraphicEq
                                                option.isLocalFile -> Icons.Rounded.AudioFile
                                                else -> Icons.Rounded.MusicNote
                                            },
                                            contentDescription = null,
                                            tint = if (isSelected || isPlaying) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = option.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!option.subtitle.isNullOrBlank()) {
                                                Text(
                                                    text = option.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            Spacer(Modifier.width(8.dp))
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = "已选中",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = {
                            stopPreview()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("取消")
                    }
                    Button(
                        onClick = {
                            stopPreview()
                            onConfirm(selectedUri, selectedTitle)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("确定")
                    }
                }
            }
        }
    }
}

private fun loadSystemAlarmRingtones(context: Context): List<RingtoneOption> {
    val result = mutableListOf<RingtoneOption>()
    val seenUris = HashSet<String>()
    runCatching {
        val manager = RingtoneManager(context).apply {
            setType(RingtoneManager.TYPE_ALARM)
        }
        val cursor = manager.cursor ?: return emptyList()
        var pos = 0
        while (cursor.moveToNext()) {
            val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX).orEmpty().trim()
            val uri = runCatching { manager.getRingtoneUri(pos)?.toString() }.getOrNull().orEmpty()
            if (title.isNotBlank() && uri.isNotBlank() && seenUris.add(uri)) {
                result.add(RingtoneOption(uri = uri, title = title))
            }
            pos++
        }
    }
    return result
}

private fun resolveAudioDisplayName(context: Context, uri: Uri): String {
    val queried = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) c.getString(idx) else null
            } else null
        }
    }.getOrNull()
    val cleaned = queried?.substringBeforeLast('.')?.trim()
    return cleaned?.takeIf { it.isNotBlank() } ?: "本地音乐"
}
