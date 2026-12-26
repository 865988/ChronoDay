package com.chronoday.app.ui.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * 居中弹出的「时 · 分 · 秒」三列循环滚轮选择器：
 * - 支持自动居中吸附与无限循环滚动；
 * - 每划过一格同步触发线性马达 CLOCK_TICK 微震 + 清脆机械拨轮滴答声（遵循静音模式）。
 */
@Composable
fun AlarmTimeWheelPickerDialog(
    initialHour: Int,
    initialMinute: Int,
    initialSecond: Int = 0,
    title: String = "设置响铃时间",
    showSeconds: Boolean = true,
    showCurrentTimeAction: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int, second: Int) -> Unit
) {
    var selectedHour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var selectedMinute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }
    var selectedSecond by remember { mutableIntStateOf(if (showSeconds) initialSecond.coerceIn(0, 59) else 0) }
    var wheelResetKey by remember { mutableIntStateOf(0) }

    val context = LocalContext.current
    val view = LocalView.current
    val tickPlayer = remember(context) { MechanicalWheelTickPlayer(context) }

    DisposableEffect(tickPlayer) {
        onDispose { tickPlayer.release() }
    }

    val onWheelStep: () -> Unit = remember(view, tickPlayer) {
        {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            tickPlayer.playTick()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 1f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (showSeconds) {
                            "%02d:%02d:%02d".format(selectedHour, selectedMinute, selectedSecond)
                        } else {
                            "%02d:%02d".format(selectedHour, selectedMinute)
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (showCurrentTimeAction) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    val now = LocalTime.now()
                                    selectedHour = now.hour
                                    selectedMinute = now.minute
                                    selectedSecond = if (showSeconds) now.second else 0
                                    wheelResetKey++
                                    onWheelStep()
                                },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = "当前时间",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                            listOf(5, 10).forEach { deltaMin ->
                                Surface(
                                    onClick = {
                                        val shifted = LocalTime.of(selectedHour, selectedMinute)
                                            .plusMinutes(deltaMin.toLong())
                                        selectedHour = shifted.hour
                                        selectedMinute = shifted.minute
                                        wheelResetKey++
                                        onWheelStep()
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = "+${deltaMin}分",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 列标题
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Text(
                        text = "时",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "分",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                    if (showSeconds) {
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "秒",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // 滚轮 + 中央高亮指示条
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // 中央选中胶囊高亮条
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(14.dp)
                            )
                    )

                    key(wheelResetKey) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LoopingNumberWheel(
                                count = 24,
                                initialValue = selectedHour,
                                onValueChanged = { v ->
                                    selectedHour = v
                                    onWheelStep()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = ":",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            LoopingNumberWheel(
                                count = 60,
                                initialValue = selectedMinute,
                                onValueChanged = { v ->
                                    selectedMinute = v
                                    onWheelStep()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (showSeconds) {
                                Text(
                                    text = ":",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                LoopingNumberWheel(
                                    count = 60,
                                    initialValue = selectedSecond,
                                    onValueChanged = { v ->
                                        selectedSecond = v
                                        onWheelStep()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("取消")
                    }
                    Button(
                        onClick = { onConfirm(selectedHour, selectedMinute, selectedSecond) },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LoopingNumberWheel(
    count: Int,
    initialValue: Int,
    onValueChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val itemHeight = 44.dp
    // 用一个足够大的虚拟列表实现流畅无限循环滚动，起始位置落于中段
    val totalSlots = count * 400
    val startIndex = remember(count, initialValue) {
        val midBase = (totalSlots / 2) - ((totalSlots / 2) % count)
        midBase + initialValue.coerceIn(0, count - 1)
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    val centeredSlot by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            layoutInfo.visibleItemsInfo.minByOrNull { item ->
                abs((item.offset + item.size / 2) - viewportCenter)
            }?.index ?: listState.firstVisibleItemIndex
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { centeredSlot % count }
            .distinctUntilChanged()
            .drop(1) // 跳过初始绑定，避免弹窗打开瞬间误触发音效震动
            .collect { newVal ->
                onValueChanged(newVal)
            }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = itemHeight * 2),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.height(itemHeight * 5)
    ) {
        items(count = totalSlots, key = { it }) { slotIndex ->
            val value = slotIndex % count
            val distance = abs(slotIndex - centeredSlot)
            val isSelected = distance == 0
            val scale = when (distance) {
                0 -> 1.0f
                1 -> 0.84f
                else -> 0.68f
            }
            val alphaVal = when (distance) {
                0 -> 1.0f
                1 -> 0.56f
                else -> 0.28f
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "%02d".format(value),
                    fontSize = 24.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .alpha(alphaVal)
                )
            }
        }
    }
}

/**
 * 极低延迟机械拨轮滴答音效合成器：
 * - 合成约 10ms 的清脆阻尼脉冲 PCM 波形，常驻 MODE_STATIC AudioTrack，零解码延迟；
 * - 自动遵循系统响铃模式（静音 / 仅震动时不发声），带 25ms 节流防快速滑动破音。
 */
private class MechanicalWheelTickPlayer(context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioTrack: AudioTrack? = null
    private var lastTickTimeMs: Long = 0L

    init {
        runCatching {
            val sampleRate = 44_100
            val durationSamples = (sampleRate * 0.011).toInt() // 11ms 短促清脆机械声
            val pcm = ShortArray(durationSamples)
            for (i in 0 until durationSamples) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 460.0)
                // 叠合高频机械棘轮主峰(2200Hz)与次峰(4300Hz)，手感清脆不刺耳
                val wave = 0.68 * sin(2.0 * PI * 2200.0 * t) + 0.32 * sin(2.0 * PI * 4300.0 * t)
                pcm[i] = (wave * env * 13_500.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            val byteSize = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            audioTrack = track
        }
    }

    fun playTick() {
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (ringerMode != AudioManager.RINGER_MODE_NORMAL) return

        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastTickTimeMs < 25L) return
        lastTickTimeMs = now

        val track = audioTrack ?: return
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.reloadStaticData()
            track.play()
        }
    }

    fun release() {
        runCatching {
            audioTrack?.let {
                if (it.playState == AudioTrack.PLAYSTATE_PLAYING) it.stop()
                it.release()
            }
        }
        audioTrack = null
    }
}
