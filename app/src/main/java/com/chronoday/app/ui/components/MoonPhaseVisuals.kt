package com.chronoday.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

private const val SYNODIC_MONTH_DAYS = 29.53058867
// 标准参考新月（2000-01-06 18:14 UTC）
private const val REF_NEW_MOON_EPOCH_SECONDS = 947182440.0

/**
 * 基于真实朔望月周期（29.53058867 天）计算指定日期的连续月相周期值 [0f, 1f)：
 * 0.0=新月，0.25=上弦月，0.5=满月，0.75=下弦月。每天都有细腻的连续变化。
 */
fun computeDailyMoonPhaseFraction(date: LocalDate = LocalDate.now()): Float {
    val targetInstant = date.atTime(LocalTime.NOON)
        .atZone(ZoneId.systemDefault())
        .toInstant()
    return computeMoonPhaseFractionAt(targetInstant)
}

fun computeMoonPhaseFractionAt(instant: Instant): Float {
    val daysSinceRef = (instant.epochSecond - REF_NEW_MOON_EPOCH_SECONDS) / 86400.0
    val cycles = daysSinceRef / SYNODIC_MONTH_DAYS
    val frac = cycles - kotlin.math.floor(cycles)
    return frac.toFloat().coerceIn(0f, 0.9999f)
}

/** 当前月龄（天），范围 [0.0, 29.53) */
fun computeMoonAgeDays(phaseFraction: Float): Double {
    val p = ((phaseFraction % 1f) + 1f) % 1f
    return p * SYNODIC_MONTH_DAYS
}

/** 月面被太阳照亮的比例（0..100%） */
fun computeMoonIlluminationPercent(phaseFraction: Float): Int {
    val p = ((phaseFraction % 1f) + 1f) % 1f
    val illum = (1.0 - cos(2.0 * PI * p)) * 0.5 * 100.0
    return kotlin.math.round(illum).toInt().coerceIn(0, 100)
}

/** 根据连续月相比例返回标准中文月相名称 */
fun resolveChineseMoonPhaseName(phaseFraction: Float): String {
    val p = ((phaseFraction % 1f) + 1f) % 1f
    return when {
        p < 0.03f || p > 0.97f -> "新月"
        p < 0.22f -> "蛾眉月"
        p < 0.28f -> "上弦月"
        p < 0.47f -> "盈凸月"
        p < 0.53f -> "满月"
        p < 0.72f -> "亏凸月"
        p < 0.78f -> "下弦月"
        else -> "残月"
    }
}

/** 计算从 fromDate 起下一次满月（或新月）的日期及剩余天数 */
fun computeNextTargetMoonPhase(
    fromDate: LocalDate = LocalDate.now(),
    targetPhase: Double // 0.5 = 满月, 0.0 = 新月
): Pair<LocalDate, Long> {
    val baseInstant = fromDate.atTime(LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant()
    val daysSinceRef = (baseInstant.epochSecond - REF_NEW_MOON_EPOCH_SECONDS) / 86400.0
    val currentFrac = (daysSinceRef / SYNODIC_MONTH_DAYS) - kotlin.math.floor(daysSinceRef / SYNODIC_MONTH_DAYS)
    var deltaFrac = targetPhase - currentFrac
    if (deltaFrac < -0.015) {
        deltaFrac += 1.0
    } else if (deltaFrac < 0.0) {
        deltaFrac = 0.0
    }
    val deltaDays = kotlin.math.round(deltaFrac * SYNODIC_MONTH_DAYS).toLong().coerceAtLeast(0L)
    return fromDate.plusDays(deltaDays) to deltaDays
}

/**
 * 判断逐小时预报中的小时（如 "21:00"）属于白天还是夜间。
 * 若有当日日出/日落时间则按真实日出日落区间判断，否则默认 06:00~18:00 为白天。
 */
fun isHourlySlotDaytime(
    displayHour: String,
    sunrise: String? = null,
    sunset: String? = null
): Boolean {
    val hourMin = parseHourMinutes(displayHour) ?: return true
    val riseMin = sunrise?.let { parseHourMinutes(it) } ?: (6 * 60)
    val setMin = sunset?.let { parseHourMinutes(it) } ?: (18 * 60)
    return if (riseMin < setMin) {
        hourMin in riseMin until setMin
    } else {
        true
    }
}

private fun parseHourMinutes(hhmm: String): Int? {
    val parts = hhmm.trim().split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].take(2).toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

/**
 * 构建北半球真实球面投影的亮面月相路径（无暗面、无外框）。
 * 返回 null 表示新月（无亮面）。
 */
fun buildCleanMoonLitPath(center: Offset, radius: Float, phaseFraction: Float): Path? {
    val p = ((phaseFraction % 1f) + 1f) % 1f
    if (p < 0.03f || p > 0.97f) return null

    val outerRect = Rect(
        left = center.x - radius,
        top = center.y - radius,
        right = center.x + radius,
        bottom = center.y + radius
    )

    if (abs(p - 0.5f) < 0.03f) {
        return Path().apply { addOval(outerRect) }
    }

    val k = cos(2.0 * PI * p).toFloat()
    val rx = abs(k) * radius
    val waxing = p < 0.5f // 北半球：盈月亮右侧，亏月亮左侧

    return Path().apply {
        if (waxing) {
            arcTo(outerRect, startAngleDegrees = -90f, sweepAngleDegrees = 180f, forceMoveTo = true)
            if (rx < 0.5f) {
                lineTo(center.x, center.y - radius)
            } else {
                val innerRect = Rect(
                    left = center.x - rx,
                    top = center.y - radius,
                    right = center.x + rx,
                    bottom = center.y + radius
                )
                val sweep = if (k > 0f) -180f else 180f
                arcTo(innerRect, startAngleDegrees = 90f, sweepAngleDegrees = sweep, forceMoveTo = false)
            }
        } else {
            arcTo(outerRect, startAngleDegrees = 90f, sweepAngleDegrees = 180f, forceMoveTo = true)
            if (rx < 0.5f) {
                lineTo(center.x, center.y + radius)
            } else {
                val innerRect = Rect(
                    left = center.x - rx,
                    top = center.y - radius,
                    right = center.x + rx,
                    bottom = center.y + radius
                )
                val sweep = if (k < 0f) 180f else -180f
                arcTo(innerRect, startAngleDegrees = -90f, sweepAngleDegrees = sweep, forceMoveTo = false)
            }
        }
        close()
    }
}

/**
 * 纯亮面月相绘制（去掉暗面底盘与硬边框；仅新月时保留淡淡的暗月圆盘示意）。
 */
fun DrawScope.drawCleanMoonPhase(
    center: Offset,
    radius: Float,
    phaseFraction: Float,
    litColor: Color,
    newMoonDiscColor: Color = Color(0xFF475569).copy(alpha = 0.42f)
) {
    val litPath = buildCleanMoonLitPath(center, radius, phaseFraction)
    if (litPath == null) {
        drawCircle(color = newMoonDiscColor, radius = radius, center = center)
    } else {
        drawPath(path = litPath, color = litColor)
    }
}

/**
 * 渐变质感纯亮面月相绘制（用于顶部天气英雄图标，支持柔和立体光照渐变）。
 */
fun DrawScope.drawCleanMoonPhaseBrush(
    center: Offset,
    radius: Float,
    phaseFraction: Float,
    litBrush: Brush,
    newMoonDiscColor: Color = Color(0xFF64748B).copy(alpha = 0.42f)
) {
    val litPath = buildCleanMoonLitPath(center, radius, phaseFraction)
    if (litPath == null) {
        drawCircle(color = newMoonDiscColor, radius = radius, center = center)
    } else {
        drawPath(path = litPath, brush = litBrush)
    }
}

@Composable
fun CleanMoonPhaseIcon(
    phaseFraction: Float = remember { computeDailyMoonPhaseFraction() },
    litColor: Color,
    newMoonDiscColor: Color = litColor.copy(alpha = 0.28f),
    modifier: Modifier = Modifier
) {
    androidx.compose.foundation.layout.Spacer(
        modifier = modifier.drawWithCache {
            val center = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f * 0.90f
            val litPath = buildCleanMoonLitPath(center, r, phaseFraction)
            onDrawBehind {
                if (litPath == null) {
                    drawCircle(color = newMoonDiscColor, radius = r, center = center)
                } else {
                    drawPath(path = litPath, color = litColor)
                }
            }
        }
    )
}
