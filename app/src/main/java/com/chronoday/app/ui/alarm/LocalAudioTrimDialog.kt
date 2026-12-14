package com.chronoday.app.ui.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.chronoday.app.alarm.RingtoneUriHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 本地音频片段截取弹窗：
 * - 支持双滑块粗调 + 秒级微调按钮（-5s / -1s / +1s / +5s）精准定位起止秒数；
 * - 支持实时循环试听当前截取区间并展示当前播放秒数；
 * - 确认后返回封装了 `#chronoday_trim=startMs,endMs` 的 URI（或完整音频 URI）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalAudioTrimDialog(
    baseUri: String,
    displayName: String,
    initialStartMs: Long? = null,
    initialEndMs: Long? = null,
    onDismiss: () -> Unit,
    onUseFull: () -> Unit,
    onConfirmTrim: (startMs: Long, endMs: Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var totalDurationMs by remember { mutableLongStateOf(0L) }
    var isLoading by remember { mutableStateOf(true) }
    var startSec by remember { mutableLongStateOf(((initialStartMs ?: 0L) / 1000L).coerceAtLeast(0L)) }
    var endSec by remember { mutableLongStateOf(((initialEndMs ?: 30_000L) / 1000L).coerceAtLeast(5L)) }

    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    val playerRef = remember { mutableStateOf<MediaPlayer?>(null) }
    val loopJobRef = remember { mutableStateOf<Job?>(null) }

    fun stopPreview() {
        loopJobRef.value?.cancel()
        loopJobRef.value = null
        runCatching {
            playerRef.value?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        playerRef.value = null
        isPlaying = false
    }

    fun startPreview() {
        stopPreview()
        val uri = runCatching { Uri.parse(baseUri) }.getOrNull() ?: return
        val sMs = (startSec * 1000L).coerceAtLeast(0L)
        val eMs = (endSec * 1000L).coerceAtLeast(sMs + 1000L)
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = false
                prepare()
                val safeStart = sMs.coerceIn(0L, (duration.toLong() - 1000L).coerceAtLeast(0L))
                val safeEnd = eMs.coerceIn(safeStart + 1000L, duration.toLong().coerceAtLeast(safeStart + 1000L))
                seekTo(safeStart.toInt())
                setOnCompletionListener {
                    runCatching {
                        it.seekTo(safeStart.toInt())
                        it.start()
                    }
                }
                start()
                currentPosMs = safeStart
                loopJobRef.value = scope.launch {
                    while (true) {
                        delay(120L)
                        val pos = runCatching { currentPosition.toLong() }.getOrDefault(-1L)
                        if (pos >= 0L) {
                            currentPosMs = pos
                            if (pos >= safeEnd) {
                                runCatching { seekTo(safeStart.toInt()) }
                            }
                        }
                    }
                }
            }
            playerRef.value = mp
            isPlaying = true
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopPreview() }
    }

    LaunchedEffect(baseUri) {
        val dur = withContext(Dispatchers.IO) { probeAudioDurationMs(context, baseUri) }
        totalDurationMs = dur
        val maxSec = (dur / 1000L).coerceAtLeast(1L)
        if (initialStartMs != null && initialEndMs != null && initialEndMs > initialStartMs) {
            startSec = (initialStartMs / 1000L).coerceIn(0L, (maxSec - 1L).coerceAtLeast(0L))
            endSec = (initialEndMs / 1000L).coerceIn((startSec + 1L).coerceAtMost(maxSec), maxSec)
        } else {
            // 默认选中前 30 秒（或整首，若音频短于 30 秒）
            startSec = 0L
            endSec = minOf(30L, maxSec)
        }
        isLoading = false
    }

    val maxSec = (totalDurationMs / 1000L).coerceAtLeast(1L)
    val safeStartSec = startSec.coerceIn(0L, (maxSec - 1L).coerceAtLeast(0L))
    val safeEndSec = endSec.coerceIn((safeStartSec + 1L).coerceAtMost(maxSec), maxSec)
    val clipLenSec = (safeEndSec - safeStartSec).coerceAtLeast(1L)

    Dialog(
        onDismissRequest = {
            stopPreview()
            onDismiss()
        }
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 1f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCut,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "截取闹铃片段",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (totalDurationMs > 0L) {
                                "$displayName · 总长 ${RingtoneUriHelper.formatMmSs(totalDurationMs)}"
                            } else {
                                displayName
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                } else if (maxSec <= 3L) {
                    Text(
                        text = "该音频时长较短，将直接完整循环播放。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    // 当前选中区间概览
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${RingtoneUriHelper.formatMmSs(safeStartSec * 1000L)}  ~  ${RingtoneUriHelper.formatMmSs(safeEndSec * 1000L)}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isPlaying) {
                                    "试听中 · ${RingtoneUriHelper.formatMmSs(currentPosMs)}（片段 ${clipLenSec} 秒）"
                                } else {
                                    "截取时长 ${clipLenSec} 秒"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // 双端滑块粗调
                    RangeSlider(
                        value = safeStartSec.toFloat()..safeEndSec.toFloat(),
                        onValueChange = { range ->
                            val newS = range.start.toLong().coerceIn(0L, (maxSec - 1L).coerceAtLeast(0L))
                            val newE = range.endInclusive.toLong().coerceIn((newS + 1L).coerceAtMost(maxSec), maxSec)
                            startSec = newS
                            endSec = newE
                            if (isPlaying) stopPreview()
                        },
                        valueRange = 0f..maxSec.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 开始 / 结束 秒级微调行
                    TrimTimeStepperRow(
                        label = "开始",
                        timeText = RingtoneUriHelper.formatMmSs(safeStartSec * 1000L),
                        onAdjust = { delta ->
                            val next = (safeStartSec + delta).coerceIn(0L, (safeEndSec - 1L).coerceAtLeast(0L))
                            startSec = next
                            if (isPlaying) stopPreview()
                        }
                    )
                    TrimTimeStepperRow(
                        label = "结束",
                        timeText = RingtoneUriHelper.formatMmSs(safeEndSec * 1000L),
                        onAdjust = { delta ->
                            val next = (safeEndSec + delta).coerceIn((safeStartSec + 1L).coerceAtMost(maxSec), maxSec)
                            endSec = next
                            if (isPlaying) stopPreview()
                        }
                    )

                    // 常用 30 秒区间快捷选择
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val presets = buildList {
                            if (maxSec >= 30L) add("00:00~00:30" to (0L to 30L))
                            if (maxSec >= 60L) add("00:30~01:00" to (30L to 60L))
                            if (maxSec >= 90L) add("01:00~01:30" to (60L to 90L))
                        }
                        presets.forEach { (txt, pair) ->
                            val active = safeStartSec == pair.first && safeEndSec == pair.second
                            Surface(
                                onClick = {
                                    startSec = pair.first
                                    endSec = pair.second
                                    if (isPlaying) stopPreview()
                                },
                                color = if (active) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = txt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // 试听片段按钮
                    OutlinedButton(
                        onClick = { if (isPlaying) stopPreview() else startPreview() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPlaying) "停止试听" else "试听截取片段")
                    }
                }

                // 底部确认栏
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = {
                            stopPreview()
                            onUseFull()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("完整播放")
                    }
                    Button(
                        onClick = {
                            stopPreview()
                            if (maxSec <= 3L || (safeStartSec == 0L && safeEndSec >= maxSec)) {
                                onUseFull()
                            } else {
                                onConfirmTrim(safeStartSec * 1000L, safeEndSec * 1000L)
                            }
                        },
                        enabled = !isLoading,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("确认截取")
                    }
                }
            }
        }
    }
}

@Composable
private fun TrimTimeStepperRow(
    label: String,
    timeText: String,
    onAdjust: (deltaSec: Long) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$label  $timeText",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(-5L to "-5s", -1L to "-1s", 1L to "+1s", 5L to "+5s").forEach { (delta, txt) ->
                Surface(
                    onClick = { onAdjust(delta) },
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = txt,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

private fun probeAudioDurationMs(context: Context, baseUri: String): Long {
    val uri = runCatching { Uri.parse(baseUri) }.getOrNull() ?: return 0L
    val retrieverDur = runCatching {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, uri)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            mmr.release()
        }
    }.getOrDefault(0L)
    if (retrieverDur > 0L) return retrieverDur

    return runCatching {
        val mp = MediaPlayer()
        try {
            mp.setDataSource(context, uri)
            mp.prepare()
            mp.duration.toLong()
        } finally {
            mp.release()
        }
    }.getOrDefault(0L)
}
