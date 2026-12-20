package com.chronoday.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f * 0.90f
        drawCleanMoonPhase(
            center = Offset(size.width / 2f, size.height / 2f),
            radius = r,
            phaseFraction = phaseFraction,
            litColor = litColor,
            newMoonDiscColor = newMoonDiscColor
        )
    }
}
