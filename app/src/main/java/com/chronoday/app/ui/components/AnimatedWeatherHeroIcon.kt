package com.chronoday.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.chronoday.app.domain.model.WeatherCondition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 天气主卡片右上角「彩色立体动态天气图标」：
 * - 全部 10 种天气状态均采用多层次径向/线性渐变手绘立体质感（类似 Apple / 澎湃旗舰天气）；
 * - 内置 60fps 连续微动效（太阳旋转呼吸、弯月星芒闪烁、双层云朵视差漂浮、雨滴循环滑落、
 *   闪电脉冲闪烁、六角雪花摇曳自转、雾带错位流动、卷曲风带疾驰），与背景 AGSL 动效精准呼应。
 */
@Composable
fun AnimatedWeatherHeroIcon(
    condition: WeatherCondition,
    isDay: Boolean,
    animate: Boolean = true,
    moonPhaseKey: Any = 0L,
    modifier: Modifier = Modifier
) {
    var timeSeconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        if (!animate) {
            timeSeconds = 0f
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { frameNanos ->
                timeSeconds = ((frameNanos - startNanos) / 1_000_000_000f) % 3600f
            }
        }
    }

    val currentDate = java.time.LocalDate.now()
    val moonPhaseFraction = remember(moonPhaseKey, currentDate) {
        computeDailyMoonPhaseFraction(currentDate)
    }

    Canvas(modifier = modifier) {
        val t = if (animate) timeSeconds else 0f
        when (condition) {
            WeatherCondition.CLEAR -> {
                if (isDay) drawHeroSun(t, center = Offset(size.width * 0.50f, size.height * 0.50f), radiusScale = 1.0f)
                else drawHeroMoonAndStars(
                    t = t,
                    center = Offset(size.width * 0.50f, size.height * 0.50f),
                    radiusScale = 1.0f,
                    moonPhaseFraction = moonPhaseFraction
                )
            }
            WeatherCondition.PARTLY_CLOUDY -> {
                if (isDay) {
                    drawHeroSun(t, center = Offset(size.width * 0.65f, size.height * 0.34f), radiusScale = 0.66f)
                } else {
                    drawHeroMoonAndStars(
                        t = t,
                        center = Offset(size.width * 0.66f, size.height * 0.33f),
                        radiusScale = 0.64f,
                        moonPhaseFraction = moonPhaseFraction
                    )
                }
                val bobY = sin(t * 1.45f) * size.height * 0.025f
                drawFluffyCloud(
                    center = Offset(size.width * 0.44f, size.height * 0.61f + bobY),
                    cloudWidth = size.width * 0.72f,
                    topColor = if (isDay) Color(0xFFFFFFFF) else Color(0xFFE2E8F0),
                    bottomColor = if (isDay) Color(0xFFD6E4F0) else Color(0xFF94A3B8)
                )
            }
            WeatherCondition.CLOUDY, WeatherCondition.UNKNOWN -> {
                val backDx = sin(t * 0.9f) * size.width * 0.035f
                val frontDx = sin(t * 1.15f + 1.8f) * size.width * 0.030f
                drawFluffyCloud(
                    center = Offset(size.width * 0.58f + backDx, size.height * 0.42f),
                    cloudWidth = size.width * 0.62f,
                    topColor = Color(0xFFD5E1EE),
                    bottomColor = Color(0xFF94A7BC)
                )
                drawFluffyCloud(
                    center = Offset(size.width * 0.44f + frontDx, size.height * 0.59f),
                    cloudWidth = size.width * 0.76f,
                    topColor = Color(0xFFFFFFFF),
                    bottomColor = Color(0xFFCEDCEB)
                )
            }
            WeatherCondition.DRIZZLE -> {
                val bobY = sin(t * 1.5f) * size.height * 0.020f
                drawFallingTeardrops(t, count = 3, speed = 0.95f, dropScale = 0.85f)
                drawFluffyCloud(
                    center = Offset(size.width * 0.50f, size.height * 0.42f + bobY),
                    cloudWidth = size.width * 0.78f,
                    topColor = Color(0xFFF1F5F9),
                    bottomColor = Color(0xFFB8C7D9)
                )
            }
            WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> {
                val isHeavy = condition == WeatherCondition.HEAVY_RAIN
                val bobY = sin(t * (if (isHeavy) 2.4f else 1.7f)) * size.height * 0.022f
                drawFallingTeardrops(
                    t = t,
                    count = if (isHeavy) 5 else 4,
                    speed = if (isHeavy) 1.55f else 1.20f,
                    dropScale = if (isHeavy) 1.0f else 0.92f
                )
                drawFluffyCloud(
                    center = Offset(size.width * 0.50f, size.height * 0.40f + bobY),
                    cloudWidth = size.width * 0.80f,
                    topColor = if (isHeavy) Color(0xFFD8E1EC) else Color(0xFFE8EFF7),
                    bottomColor = if (isHeavy) Color(0xFF8396AD) else Color(0xFFA0B3C8)
                )
            }
            WeatherCondition.THUNDERSTORM -> {
                val bobY = sin(t * 2.2f) * size.height * 0.020f
                drawFallingTeardrops(t, count = 4, speed = 1.45f, dropScale = 0.85f, skipCenter = true)
                drawLightningBolt(t)
                drawFluffyCloud(
                    center = Offset(size.width * 0.50f, size.height * 0.38f + bobY),
                    cloudWidth = size.width * 0.80f,
                    topColor = Color(0xFFCBD5E1),
                    bottomColor = Color(0xFF64748B)
                )
            }
            WeatherCondition.SNOW -> {
                val bobY = sin(t * 1.2f) * size.height * 0.020f
                drawFallingSnowflakes(t)
                drawFluffyCloud(
                    center = Offset(size.width * 0.50f, size.height * 0.40f + bobY),
                    cloudWidth = size.width * 0.78f,
                    topColor = Color(0xFFFFFFFF),
                    bottomColor = Color(0xFFCCE3F8)
                )
            }
            WeatherCondition.FOG -> {
                val bobY = sin(t * 1.0f) * size.height * 0.018f
                drawFluffyCloud(
                    center = Offset(size.width * 0.50f, size.height * 0.38f + bobY),
                    cloudWidth = size.width * 0.72f,
                    topColor = Color(0xFFF1F5F9).copy(alpha = 0.92f),
                    bottomColor = Color(0xFFBAC6D4).copy(alpha = 0.88f)
                )
                drawDriftingFogBars(t)
            }
            WeatherCondition.WINDY -> {
                drawCurledWindRibbons(t)
            }
        }
    }
}

private fun DrawScope.drawHeroSun(t: Float, center: Offset, radiusScale: Float) {
    val baseR = size.minDimension * 0.25f * radiusScale
    val pulse = 1.0f + 0.06f * sin(t * 2.0f)

    // 柔和暖金外晕
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFDE047).copy(alpha = 0.52f),
                Color(0xFFF59E0B).copy(alpha = 0.18f),
                Color.Transparent
            ),
            center = center,
            radius = baseR * 2.15f * pulse
        ),
        radius = baseR * 2.15f * pulse,
        center = center
    )

    // 8 道缓缓旋转的圆润暖金光芒
    val rayAngleDeg = (t * 14f) % 360f
    rotate(degrees = rayAngleDeg, pivot = center) {
        val rayCount = 8
        for (i in 0 until rayCount) {
            val angleRad = (i * (360f / rayCount)) * PI.toFloat() / 180f
            val lengthBoost = 1.0f + 0.12f * sin(t * 2.8f + i * 0.9f)
            val startR = baseR * 1.24f
            val endR = baseR * (1.62f * lengthBoost)
            val p1 = Offset(center.x + cos(angleRad) * startR, center.y + sin(angleRad) * startR)
            val p2 = Offset(center.x + cos(angleRad) * endR, center.y + sin(angleRad) * endR)
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFEF08A), Color(0xFFF59E0B)),
                    start = p1,
                    end = p2
                ),
                start = p1,
                end = p2,
                strokeWidth = baseR * 0.22f,
                cap = StrokeCap.Round
            )
        }
    }

    // 暖金立体太阳核心
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFFCE0), Color(0xFFFDE047), Color(0xFFF59E0B)),
            center = Offset(center.x - baseR * 0.25f, center.y - baseR * 0.25f),
            radius = baseR * 1.35f
        ),
        radius = baseR,
        center = center
    )
}

private fun DrawScope.drawHeroMoonAndStars(
    t: Float,
    center: Offset,
    radiusScale: Float,
    moonPhaseFraction: Float
) {
    val r = size.minDimension * 0.29f * radiusScale
    val glowPulse = 1.0f + 0.07f * sin(t * 1.5f)

    // 柔蓝月晕
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFBFDBFE).copy(alpha = 0.40f),
                Color(0xFF818CF8).copy(alpha = 0.14f),
                Color.Transparent
            ),
            center = center,
            radius = r * 1.95f * glowPulse
        ),
        radius = r * 1.95f * glowPulse,
        center = center
    )

    // 逐日连续月相（无暗面无硬边框，仅新月保留淡暗圆盘，保留轻微摇曳与暖金银渐变质感）
    val rockDeg = sin(t * 1.1f) * 4.5f
    rotate(degrees = rockDeg, pivot = center) {
        drawCleanMoonPhaseBrush(
            center = center,
            radius = r * 0.94f,
            phaseFraction = moonPhaseFraction,
            litBrush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFFBEB), Color(0xFFFDE68A), Color(0xFFCBD5E1)),
                start = Offset(center.x - r, center.y - r),
                end = Offset(center.x + r, center.y + r)
            ),
            newMoonDiscColor = Color(0xFF94A3B8).copy(alpha = 0.40f)
        )
    }

    // 3 颗交错闪烁的四角星芒
    val stars = listOf(
        Triple(Offset(center.x + r * 0.72f, center.y - r * 0.62f), r * 0.24f, 0.0f),
        Triple(Offset(center.x + r * 1.02f, center.y - r * 0.10f), r * 0.16f, 1.9f),
        Triple(Offset(center.x - r * 0.76f, center.y - r * 0.76f), r * 0.14f, 3.6f)
    )
    stars.forEach { (pos, starR, phase) ->
        val twinkle = 0.35f + 0.65f * ((sin(t * 2.8f + phase) + 1f) * 0.5f)
        drawFourPointStar(pos, starR * (0.75f + 0.3f * twinkle), Color(0xFFFEF9C3).copy(alpha = twinkle))
    }
}

private fun DrawScope.drawFourPointStar(center: Offset, r: Float, color: Color) {
    val inner = r * 0.26f
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + r, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + r)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - r, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawFluffyCloud(
    center: Offset,
    cloudWidth: Float,
    topColor: Color,
    bottomColor: Color
) {
    val h = cloudWidth * 0.56f
    val left = center.x - cloudWidth * 0.5f
    val bottom = center.y + h * 0.38f

    // 底部柔和环境阴影
    drawRoundRect(
        color = Color(0xFF0F172A).copy(alpha = 0.14f),
        topLeft = Offset(left + cloudWidth * 0.08f, bottom - h * 0.16f),
        size = Size(cloudWidth * 0.84f, h * 0.24f),
        cornerRadius = CornerRadius(h * 0.12f, h * 0.12f)
    )

    val cloudBrush = Brush.verticalGradient(
        colors = listOf(topColor, bottomColor),
        startY = center.y - h * 0.65f,
        endY = bottom
    )

    // 三个圆润云团 + 底部胶囊底座，自然无生硬折角
    val leftR = cloudWidth * 0.24f
    val midR = cloudWidth * 0.30f
    val rightR = cloudWidth * 0.22f

    drawCircle(
        brush = cloudBrush,
        radius = leftR,
        center = Offset(left + cloudWidth * 0.27f, bottom - leftR * 0.92f)
    )
    drawCircle(
        brush = cloudBrush,
        radius = midR,
        center = Offset(left + cloudWidth * 0.52f, bottom - midR * 1.05f)
    )
    drawCircle(
        brush = cloudBrush,
        radius = rightR,
        center = Offset(left + cloudWidth * 0.76f, bottom - rightR * 0.88f)
    )
    drawRoundRect(
        brush = cloudBrush,
        topLeft = Offset(left + cloudWidth * 0.05f, bottom - h * 0.38f),
        size = Size(cloudWidth * 0.90f, h * 0.38f),
        cornerRadius = CornerRadius(h * 0.19f, h * 0.19f)
    )
}

private fun DrawScope.drawFallingTeardrops(
    t: Float,
    count: Int,
    speed: Float,
    dropScale: Float,
    skipCenter: Boolean = false
) {
    val startY = size.height * 0.56f
    val travelY = size.height * 0.32f
    val dropW = size.width * 0.095f * dropScale
    val dropH = dropW * 1.55f

    for (i in 0 until count) {
        val xFrac = if (count == 1) 0.5f else 0.24f + (0.52f * i / (count - 1))
        if (skipCenter && kotlin.math.abs(xFrac - 0.5f) < 0.12f) continue
        val phase = (t * speed + i * 0.37f) % 1.0f
        val y = startY + phase * travelY
        val x = size.width * xFrac - phase * size.width * 0.06f
        val alpha = when {
            phase < 0.18f -> phase / 0.18f
            phase > 0.78f -> (1f - phase) / 0.22f
            else -> 1f
        }.coerceIn(0f, 1f)

        val path = Path().apply {
            moveTo(x, y - dropH * 0.55f)
            cubicTo(
                x + dropW * 0.72f, y + dropH * 0.05f,
                x + dropW * 0.62f, y + dropH * 0.55f,
                x, y + dropH * 0.55f
            )
            cubicTo(
                x - dropW * 0.62f, y + dropH * 0.55f,
                x - dropW * 0.72f, y + dropH * 0.05f,
                x, y - dropH * 0.55f
            )
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFBAE6FD).copy(alpha = alpha),
                    Color(0xFF38BDF8).copy(alpha = alpha)
                ),
                startY = y - dropH * 0.55f,
                endY = y + dropH * 0.55f
            )
        )
    }
}

private fun DrawScope.drawLightningBolt(t: Float) {
    val cycle = t % 2.8f
    val flashBoost = when {
        cycle in 0.25f..0.42f -> 1.0f
        cycle in 0.48f..0.60f -> 0.85f
        else -> 0.52f + 0.12f * sin(t * 3.0f)
    }
    val cx = size.width * 0.50f
    val topY = size.height * 0.48f
    val h = size.height * 0.42f
    val w = size.width * 0.20f

    // 闪电脉冲光晕
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFDE047).copy(alpha = 0.42f * flashBoost),
                Color.Transparent
            ),
            center = Offset(cx, topY + h * 0.48f),
            radius = w * 1.6f
        ),
        radius = w * 1.6f,
        center = Offset(cx, topY + h * 0.48f)
    )

    val bolt = Path().apply {
        moveTo(cx + w * 0.15f, topY)
        lineTo(cx - w * 0.45f, topY + h * 0.50f)
        lineTo(cx + w * 0.04f, topY + h * 0.50f)
        lineTo(cx - w * 0.22f, topY + h)
        lineTo(cx + w * 0.52f, topY + h * 0.40f)
        lineTo(cx + w * 0.04f, topY + h * 0.40f)
        close()
    }
    drawPath(
        path = bolt,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFFCE0).copy(alpha = (0.75f + 0.25f * flashBoost).coerceAtMost(1f)),
                Color(0xFFFBBF24),
                Color(0xFFF59E0B)
            ),
            startY = topY,
            endY = topY + h
        )
    )
}

private fun DrawScope.drawFallingSnowflakes(t: Float) {
    val startY = size.height * 0.56f
    val travelY = size.height * 0.33f
    val flakeR = size.width * 0.072f
    val xPositions = listOf(0.28f, 0.50f, 0.72f)

    xPositions.forEachIndexed { idx, xFrac ->
        val phase = (t * 0.48f + idx * 0.33f) % 1.0f
        val y = startY + phase * travelY
        val sway = sin(t * 2.2f + idx * 2.1f) * size.width * 0.04f
        val pos = Offset(size.width * xFrac + sway, y)
        val alpha = when {
            phase < 0.18f -> phase / 0.18f
            phase > 0.78f -> (1f - phase) / 0.22f
            else -> 0.95f
        }.coerceIn(0f, 1f)

        rotate(degrees = (t * 36f + idx * 45f) % 360f, pivot = pos) {
            val col = Color(0xFFE0F2FE).copy(alpha = alpha)
            for (k in 0 until 3) {
                val angle = (k * 60f) * PI.toFloat() / 180f
                val dx = cos(angle) * flakeR
                val dy = sin(angle) * flakeR
                drawLine(
                    color = col,
                    start = Offset(pos.x - dx, pos.y - dy),
                    end = Offset(pos.x + dx, pos.y + dy),
                    strokeWidth = flakeR * 0.30f,
                    cap = StrokeCap.Round
                )
            }
            drawCircle(color = Color.White.copy(alpha = alpha), radius = flakeR * 0.24f, center = pos)
        }
    }
}

private fun DrawScope.drawDriftingFogBars(t: Float) {
    val bars = listOf(
        Triple(0.62f, 0.68f, 0.0f),
        Triple(0.74f, 0.78f, 1.8f),
        Triple(0.86f, 0.58f, 3.4f)
    )
    val barH = size.height * 0.068f
    bars.forEach { (yFrac, wFrac, phase) ->
        val driftX = sin(t * 1.15f + phase) * size.width * 0.07f
        val w = size.width * wFrac
        val left = (size.width - w) * 0.5f + driftX
        val y = size.height * yFrac
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.28f),
                    Color(0xFFE2E8F0).copy(alpha = 0.88f),
                    Color.White.copy(alpha = 0.28f)
                ),
                startX = left,
                endX = left + w
            ),
            topLeft = Offset(left, y),
            size = Size(w, barH),
            cornerRadius = CornerRadius(barH * 0.5f, barH * 0.5f)
        )
    }
}

private fun DrawScope.drawCurledWindRibbons(t: Float) {
    val strokeW = size.minDimension * 0.072f
    val ribbons = listOf(
        Triple(0.32f, 0.78f, 0.0f),
        Triple(0.52f, 0.88f, 1.4f),
        Triple(0.72f, 0.68f, 2.7f)
    )
    ribbons.forEachIndexed { idx, (yFrac, wFrac, phase) ->
        val shift = sin(t * 2.4f + phase) * size.width * 0.045f
        val startX = size.width * 0.08f + shift
        val endX = size.width * (0.08f + wFrac) + shift
        val y = size.height * yFrac
        val curlR = size.height * 0.085f
        val curlUp = idx != 2

        val path = Path().apply {
            moveTo(startX, y)
            cubicTo(
                startX + (endX - startX) * 0.35f, y - size.height * 0.03f * sin(t * 2.4f + phase),
                startX + (endX - startX) * 0.70f, y + size.height * 0.03f * sin(t * 2.4f + phase),
                endX - curlR, y
            )
            if (curlUp) {
                cubicTo(
                    endX + curlR * 0.4f, y,
                    endX + curlR * 0.4f, y - curlR * 1.9f,
                    endX - curlR * 0.9f, y - curlR * 1.55f
                )
            } else {
                cubicTo(
                    endX + curlR * 0.4f, y,
                    endX + curlR * 0.4f, y + curlR * 1.9f,
                    endX - curlR * 0.9f, y + curlR * 1.55f
                )
            }
        }
        val glow = 0.65f + 0.35f * ((sin(t * 3.0f + phase) + 1f) * 0.5f)
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFFCCFBF1).copy(alpha = 0.25f),
                    Color(0xFFE0F2FE).copy(alpha = 0.95f * glow),
                    Color(0xFF99F6E4).copy(alpha = 0.85f * glow)
                ),
                startX = startX,
                endX = endX
            ),
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
