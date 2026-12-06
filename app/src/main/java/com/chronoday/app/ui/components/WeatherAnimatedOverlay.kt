package com.chronoday.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.chronoday.app.domain.model.WeatherCondition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 精致轻量的卡片内实时 Canvas 天气粒子动画层：
 * 晴天旋转暖阳射线 / 晴夜闪烁星光 / 多云阴天多层飘云 / 小雨大雨斜落雨丝 / 雷阵雨闪电 / 飘雪 / 流动薄雾 / 清风流线。
 */
@Composable
fun WeatherAnimatedOverlay(
    condition: WeatherCondition,
    isDay: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    val transition = rememberInfiniteTransition(label = "weather_anim")
    val fastPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fast_phase"
    )
    val slowPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slow_phase"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Canvas(modifier = modifier) {
        when (condition) {
            WeatherCondition.CLEAR -> {
                if (isDay) drawSunnyAnimation(slowPhase, pulse)
                else drawStarryNightAnimation(fastPhase, slowPhase)
            }
            WeatherCondition.PARTLY_CLOUDY -> {
                if (isDay) drawSunnyAnimation(slowPhase, pulse, subtle = true)
                else drawStarryNightAnimation(fastPhase, slowPhase)
                drawDriftingClouds(slowPhase, cloudAlpha = 0.16f)
            }
            WeatherCondition.CLOUDY -> {
                drawDriftingClouds(slowPhase, cloudAlpha = 0.22f)
            }
            WeatherCondition.DRIZZLE -> {
                drawDriftingClouds(slowPhase, cloudAlpha = 0.14f)
                drawRainAnimation(fastPhase, count = 18, heavy = false)
            }
            WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> {
                drawDriftingClouds(slowPhase, cloudAlpha = 0.16f)
                drawRainAnimation(fastPhase, count = 30, heavy = condition == WeatherCondition.HEAVY_RAIN)
            }
            WeatherCondition.THUNDERSTORM -> {
                drawRainAnimation(fastPhase, count = 32, heavy = true)
                drawLightningFlash(fastPhase)
            }
            WeatherCondition.SNOW -> {
                drawSnowAnimation(slowPhase, fastPhase)
            }
            WeatherCondition.FOG -> {
                drawFogLayers(slowPhase)
            }
            WeatherCondition.WINDY -> {
                drawWindStreaks(fastPhase)
            }
            WeatherCondition.UNKNOWN -> {
                drawDriftingClouds(slowPhase, cloudAlpha = 0.12f)
            }
        }
    }
}

private fun DrawScope.drawSunnyAnimation(slowPhase: Float, pulse: Float, subtle: Boolean = false) {
    val sunCenter = Offset(size.width * 0.86f, size.height * 0.22f)
    val baseRadius = size.minDimension * (if (subtle) 0.24f else 0.30f)

    // 呼吸暖光晕
    drawCircle(
        color = Color(0xFFFFFBEB).copy(alpha = if (subtle) 0.10f else 0.16f),
        radius = baseRadius * 1.45f * pulse,
        center = sunCenter
    )
    drawCircle(
        color = Color(0xFFFEF08A).copy(alpha = if (subtle) 0.12f else 0.20f),
        radius = baseRadius * pulse,
        center = sunCenter
    )

    // 缓慢旋转的柔和光线
    val rayCount = 10
    val angleOffset = slowPhase * 2f * PI.toFloat()
    for (i in 0 until rayCount) {
        val angle = angleOffset + (i * 2f * PI.toFloat() / rayCount)
        val innerR = baseRadius * 0.72f
        val outerR = baseRadius * (1.25f + 0.15f * sin(angle * 2f))
        drawLine(
            color = Color.White.copy(alpha = if (subtle) 0.12f else 0.22f),
            start = Offset(sunCenter.x + cos(angle) * innerR, sunCenter.y + sin(angle) * innerR),
            end = Offset(sunCenter.x + cos(angle) * outerR, sunCenter.y + sin(angle) * outerR),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawStarryNightAnimation(fastPhase: Float, slowPhase: Float) {
    val stars = listOf(
        Triple(0.14f, 0.20f, 0.0f),
        Triple(0.28f, 0.36f, 0.25f),
        Triple(0.45f, 0.15f, 0.50f),
        Triple(0.62f, 0.28f, 0.75f),
        Triple(0.76f, 0.18f, 0.15f),
        Triple(0.88f, 0.42f, 0.60f),
        Triple(0.36f, 0.65f, 0.40f),
        Triple(0.68f, 0.72f, 0.85f),
        Triple(0.20f, 0.78f, 0.10f)
    )
    stars.forEach { (fx, fy, offset) ->
        val twinkle = (0.35f + 0.65f * sin((fastPhase + offset) * 2f * PI.toFloat()).let { (it + 1f) / 2f })
        drawCircle(
            color = Color.White.copy(alpha = 0.55f * twinkle),
            radius = 3.2f + 2f * twinkle,
            center = Offset(size.width * fx, size.height * fy)
        )
    }
    // 淡淡月晕
    drawCircle(
        color = Color(0xFFE0E7FF).copy(alpha = 0.10f + 0.03f * sin(slowPhase * 2f * PI.toFloat())),
        radius = size.minDimension * 0.34f,
        center = Offset(size.width * 0.86f, size.height * 0.24f)
    )
}

private fun DrawScope.drawDriftingClouds(slowPhase: Float, cloudAlpha: Float) {
    fun drawPuffCloud(cx: Float, cy: Float, scale: Float, alpha: Float) {
        val c = Color.White.copy(alpha = alpha)
        drawCircle(c, radius = 32f * scale, center = Offset(cx - 26f * scale, cy + 6f * scale))
        drawCircle(c, radius = 40f * scale, center = Offset(cx, cy - 6f * scale))
        drawCircle(c, radius = 30f * scale, center = Offset(cx + 30f * scale, cy + 6f * scale))
    }

    val span = size.width + 240f
    val x1 = ((slowPhase * span) % span) - 120f
    val x2 = (((slowPhase + 0.48f) * span) % span) - 120f
    val x3 = (((slowPhase * 1.4f + 0.22f) * span) % span) - 120f

    drawPuffCloud(x1, size.height * 0.26f, scale = 1.15f, alpha = cloudAlpha)
    drawPuffCloud(x2, size.height * 0.54f, scale = 0.85f, alpha = cloudAlpha * 0.8f)
    drawPuffCloud(x3, size.height * 0.82f, scale = 1.0f, alpha = cloudAlpha * 0.65f)
}

private fun DrawScope.drawRainAnimation(fastPhase: Float, count: Int, heavy: Boolean) {
    val dropLen = if (heavy) 32f else 22f
    val strokeW = if (heavy) 3.2f else 2.2f
    val slantX = if (heavy) -10f else -6f
    val alpha = if (heavy) 0.42f else 0.30f

    for (i in 0 until count) {
        val seedX = ((i * 37) % 100) / 100f
        val seedY = ((i * 53) % 100) / 100f
        val speed = 1f + (i % 3) * 0.35f
        val yProgress = (seedY + fastPhase * speed) % 1f
        val x = seedX * size.width
        val y = yProgress * (size.height + dropLen) - dropLen

        drawLine(
            color = Color.White.copy(alpha = alpha),
            start = Offset(x, y),
            end = Offset(x + slantX, y + dropLen),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawLightningFlash(fastPhase: Float) {
    // 仅在周期极短窗口闪烁，模拟自然闪电
    val flashAlpha = when {
        fastPhase in 0.78f..0.81f -> 0.28f
        fastPhase in 0.83f..0.85f -> 0.18f
        else -> 0f
    }
    if (flashAlpha > 0f) {
        drawRect(color = Color(0xFFFEF9C3).copy(alpha = flashAlpha))
    }
}

private fun DrawScope.drawSnowAnimation(slowPhase: Float, fastPhase: Float) {
    val count = 24
    for (i in 0 until count) {
        val seedX = ((i * 41) % 100) / 100f
        val seedY = ((i * 67) % 100) / 100f
        val speed = 1f + (i % 3) * 0.25f
        val yProgress = (seedY + slowPhase * 2.5f * speed) % 1f
        val sway = sin((fastPhase + seedX) * 2f * PI.toFloat()) * 14f
        val x = seedX * size.width + sway
        val y = yProgress * size.height
        val radius = 3.5f + (i % 4) * 1.4f
        drawCircle(
            color = Color.White.copy(alpha = 0.40f),
            radius = radius,
            center = Offset(x, y)
        )
    }
}

private fun DrawScope.drawFogLayers(slowPhase: Float) {
    val shift = sin(slowPhase * 2f * PI.toFloat()) * 36f
    for (i in 0 until 4) {
        val y = size.height * (0.22f + i * 0.22f)
        val dir = if (i % 2 == 0) shift else -shift
        drawLine(
            color = Color.White.copy(alpha = 0.09f),
            start = Offset(-40f + dir, y),
            end = Offset(size.width + 40f + dir, y),
            strokeWidth = 20f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawWindStreaks(fastPhase: Float) {
    for (i in 0 until 5) {
        val y = size.height * (0.18f + i * 0.17f)
        val progress = (fastPhase + i * 0.21f) % 1f
        val startX = progress * (size.width + 220f) - 180f
        val path = Path().apply {
            moveTo(startX, y)
            quadraticTo(startX + 70f, y - 14f, startX + 140f, y)
        }
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.26f),
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )
    }
}
