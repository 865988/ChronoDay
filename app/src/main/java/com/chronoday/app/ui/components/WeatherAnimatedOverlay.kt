package com.chronoday.app.ui.components

import android.graphics.RuntimeShader
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.chronoday.app.domain.model.WeatherCondition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 旗舰级 AGSL GPU 实时着色器 + Canvas 鲜活动态粒子天气氛围层（minSdk 33 原生 RuntimeShader）：
 * - 太阳/月亮中心精准对齐右侧主天气图标位置 (0.84, 0.36)；
 * - 晴天：AGSL 明显旋转的暖金丁达尔光束 + Canvas 旋转光芒、脉动光环与漂浮光尘；
 * - 晴夜：十字星芒闪烁 + 每 3.5 秒流星划过 + 呼吸月晕；
 * - 多云/阴天：AGSL 高对比流动体积层云 + 前景柔边漂移云团；
 * - 雾/霾：AGSL 双视差 4 层 FBM 浓雾翻涌 + 前景柔光飘雾横穿；
 * - 雨/雷阵雨：AGSL 流动阴云 + 高速双景深斜雨丝 + 底部水花涟漪 + 枝状闪电；
 * - 飘雪：丰富双景深摇曳雪花 + 前景散景大雪花；
 * - 大风：AGSL 疾走流云 + 高速渐变波浪风带。
 */
@Composable
fun WeatherAnimatedOverlay(
    condition: WeatherCondition,
    isDay: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    // 连续单调递增时间（秒），彻底消除循环周期跳变
    var timeSeconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { frameNanos ->
                timeSeconds = ((frameNanos - startNanos) / 1_000_000_000f) % 3600f
            }
        }
    }

    val fogShader = remember { runCatching { RuntimeShader(AGSL_FOG_SHADER) }.getOrNull() }
    val cloudShader = remember { runCatching { RuntimeShader(AGSL_CLOUD_SHADER) }.getOrNull() }
    val sunRaysShader = remember { runCatching { RuntimeShader(AGSL_SUN_RAYS_SHADER) }.getOrNull() }

    Canvas(modifier = modifier) {
        val t = timeSeconds
        when (condition) {
            WeatherCondition.CLEAR -> {
                if (isDay) {
                    drawAgslSunRays(sunRaysShader, t, intensity = 1.0f)
                    drawDynamicSunCoronaAndMotes(t, intensity = 1.0f)
                } else {
                    drawStarryNightWithMeteor(t)
                }
            }
            WeatherCondition.PARTLY_CLOUDY -> {
                if (isDay) {
                    drawAgslSunRays(sunRaysShader, t, intensity = 0.65f)
                    drawDynamicSunCoronaAndMotes(t, intensity = 0.62f)
                } else {
                    drawStarryNightWithMeteor(t)
                }
                drawAgslClouds(cloudShader, t, intensity = 0.72f)
                drawSoftDriftingCloudWisps(t, alpha = 0.22f, speedScale = 1.0f)
            }
            WeatherCondition.CLOUDY -> {
                drawAgslClouds(cloudShader, t, intensity = 1.0f)
                drawSoftDriftingCloudWisps(t, alpha = 0.28f, speedScale = 1.15f)
            }
            WeatherCondition.DRIZZLE -> {
                drawAgslClouds(cloudShader, t, intensity = 0.62f)
                drawSoftDriftingCloudWisps(t, alpha = 0.16f, speedScale = 0.9f)
                drawDualDepthRain(t, count = 28, heavy = false)
            }
            WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> {
                val isHeavy = condition == WeatherCondition.HEAVY_RAIN
                drawAgslClouds(cloudShader, t, intensity = if (isHeavy) 0.85f else 0.70f)
                drawDualDepthRain(t, count = if (isHeavy) 52 else 38, heavy = isHeavy)
            }
            WeatherCondition.THUNDERSTORM -> {
                drawAgslClouds(cloudShader, t, intensity = 0.90f)
                drawDualDepthRain(t, count = 54, heavy = true)
                drawLightningBoltAndFlash(t)
            }
            WeatherCondition.SNOW -> {
                drawAgslClouds(cloudShader, t, intensity = 0.50f)
                drawDualDepthSnow(t)
            }
            WeatherCondition.FOG -> {
                drawAgslFog(fogShader, t, intensity = 1.0f)
                drawForegroundMistPlumes(t)
            }
            WeatherCondition.WINDY -> {
                drawAgslClouds(cloudShader, t * 2.2f, intensity = 0.55f)
                drawWindStreaks(t)
            }
            WeatherCondition.UNKNOWN -> {
                drawAgslClouds(cloudShader, t, intensity = 0.65f)
                drawSoftDriftingCloudWisps(t, alpha = 0.20f, speedScale = 1.0f)
            }
        }
    }
}

private fun DrawScope.drawAgslFog(shader: RuntimeShader?, t: Float, intensity: Float) {
    if (shader != null && size.width > 1f && size.height > 1f) {
        shader.setFloatUniform("iResolution", size.width, size.height)
        shader.setFloatUniform("iTime", t)
        shader.setFloatUniform("iIntensity", intensity)
        drawRect(brush = ShaderBrush(shader))
    }
}

/** 前景多层柔光飘雾（与 AGSL FBM 体积雾叠加，确保肉眼一眼可见明显翻涌流动）。 */
private fun DrawScope.drawForegroundMistPlumes(t: Float) {
    val span = size.width + 320f
    val plumes = listOf(
        Triple(0.32f, 44f, 0.26f),
        Triple(0.56f, -32f, 0.30f),
        Triple(0.78f, 52f, 0.28f),
        Triple(0.45f, -24f, 0.22f)
    )
    plumes.forEachIndexed { idx, (yRatio, speedPx, alpha) ->
        val raw = (t * speedPx + idx * span * 0.27f)
        val x = ((raw % span) + span) % span - 160f
        val y = size.height * yRatio + sin(t * (0.7f + idx * 0.2f) + idx) * 10f
        val r = size.width * (0.38f + (idx % 2) * 0.10f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = alpha), Color.Transparent),
                center = Offset(x, y),
                radius = r
            ),
            radius = r,
            center = Offset(x, y)
        )
    }
}

private fun DrawScope.drawAgslClouds(shader: RuntimeShader?, t: Float, intensity: Float) {
    if (shader != null && size.width > 1f && size.height > 1f) {
        shader.setFloatUniform("iResolution", size.width, size.height)
        shader.setFloatUniform("iTime", t)
        shader.setFloatUniform("iIntensity", intensity)
        drawRect(brush = ShaderBrush(shader))
    }
}

/** 柔边渐变漂移云团（无硬圆边，横向明显流动）。 */
private fun DrawScope.drawSoftDriftingCloudWisps(t: Float, alpha: Float, speedScale: Float) {
    val span = size.width + 280f
    val layers = listOf(
        Triple(0.24f, 34f * speedScale, 1.0f),
        Triple(0.48f, 24f * speedScale, 0.85f),
        Triple(0.72f, 42f * speedScale, 0.72f)
    )
    layers.forEachIndexed { idx, (yRatio, speedPx, aMul) ->
        val x = ((t * speedPx + idx * span * 0.35f) % span) - 140f
        val y = size.height * yRatio
        val r = size.minDimension * (0.42f + (idx % 2) * 0.08f)
        val center = Offset(x, y)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = alpha * aMul), Color.Transparent),
                center = center,
                radius = r
            ),
            radius = r,
            center = center
        )
    }
}

private fun DrawScope.drawAgslSunRays(shader: RuntimeShader?, t: Float, intensity: Float) {
    if (shader != null && size.width > 1f && size.height > 1f) {
        shader.setFloatUniform("iResolution", size.width, size.height)
        shader.setFloatUniform("iTime", t)
        shader.setFloatUniform("iIntensity", intensity)
        drawRect(brush = ShaderBrush(shader))
    }
}

/**
 * 对齐右侧主太阳图标位置 (0.84, 0.36) 的动态旋转太阳光芒 + 呼吸光晕 + 漂浮暖金微光粒子。
 */
private fun DrawScope.drawDynamicSunCoronaAndMotes(t: Float, intensity: Float) {
    val sunCenter = Offset(size.width * 0.84f, size.height * 0.36f)
    val pulse = 1f + 0.14f * sin(t * 2.1f)
    val baseR = size.minDimension * 0.25f

    // 明显呼吸的暖金光环
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFF7CC).copy(alpha = 0.42f * intensity),
                Color(0xFFFDE047).copy(alpha = 0.18f * intensity),
                Color.Transparent
            ),
            center = sunCenter,
            radius = baseR * 2.1f * pulse
        ),
        radius = baseR * 2.1f * pulse,
        center = sunCenter
    )

    // 12 道围绕太阳中心清晰旋转并呼吸伸缩的光芒
    val rayCount = 12
    val rot = t * 0.38f
    for (i in 0 until rayCount) {
        val angle = rot + i * (2f * PI.toFloat() / rayCount)
        val wave = 0.85f + 0.30f * sin(t * 2.4f + i * 1.1f)
        val innerR = baseR * 0.78f
        val outerR = baseR * (1.42f * wave)
        val start = Offset(sunCenter.x + cos(angle) * innerR, sunCenter.y + sin(angle) * innerR)
        val end = Offset(sunCenter.x + cos(angle) * outerR, sunCenter.y + sin(angle) * outerR)
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFFFBEB).copy(alpha = 0.42f * intensity),
                    Color.Transparent
                ),
                start = start,
                end = end
            ),
            start = start,
            end = end,
            strokeWidth = 4.2f,
            cap = StrokeCap.Round
        )
    }

    // 漂浮暖金微光光尘（斜向流淌）
    for (i in 0 until 8) {
        val p = ((t * (0.16f + (i % 3) * 0.05f) + i * 0.17f) % 1f)
        val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
        val mx = sunCenter.x - p * size.width * (0.55f + (i % 3) * 0.14f)
        val my = sunCenter.y + p * size.height * (0.45f - (i % 4) * 0.12f) + sin(t * 2f + i) * 8f
        val r = 3.5f + (i % 3) * 2.2f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFF7CC).copy(alpha = 0.55f * fade * intensity), Color.Transparent),
                center = Offset(mx, my),
                radius = r * 2.4f
            ),
            radius = r * 2.4f,
            center = Offset(mx, my)
        )
    }
}

private fun DrawScope.drawStarryNightWithMeteor(t: Float) {
    val stars = listOf(
        Triple(0.10f, 0.18f, 0.0f),
        Triple(0.22f, 0.34f, 1.3f),
        Triple(0.36f, 0.14f, 2.7f),
        Triple(0.50f, 0.24f, 4.1f),
        Triple(0.64f, 0.16f, 0.9f),
        Triple(0.76f, 0.46f, 3.2f),
        Triple(0.28f, 0.62f, 2.0f),
        Triple(0.58f, 0.66f, 4.8f),
        Triple(0.16f, 0.74f, 1.6f),
        Triple(0.70f, 0.58f, 3.8f),
        Triple(0.44f, 0.42f, 0.5f),
        Triple(0.92f, 0.18f, 2.3f)
    )
    stars.forEachIndexed { idx, (fx, fy, offset) ->
        val twinkle = 0.25f + 0.75f * ((sin(t * (2.6f + (idx % 3) * 0.7f) + offset) + 1f) * 0.5f)
        val r = 2.2f + (idx % 3) * 0.9f + 1.6f * twinkle
        val center = Offset(size.width * fx, size.height * fy)
        drawCircle(
            color = Color.White.copy(alpha = 0.28f * twinkle),
            radius = r * 2.6f,
            center = center
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.88f * twinkle),
            radius = r,
            center = center
        )
        // 亮星十字星芒
        if (idx % 3 == 0 && twinkle > 0.6f) {
            val arm = r * 3.0f * twinkle
            val starAlpha = 0.55f * twinkle
            drawLine(Color.White.copy(alpha = starAlpha), Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), 1.4f)
            drawLine(Color.White.copy(alpha = starAlpha), Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), 1.4f)
        }
    }

    // 对齐右侧月亮图标位置 (0.84, 0.36) 的呼吸月晕
    val moonCenter = Offset(size.width * 0.84f, size.height * 0.36f)
    val moonPulse = 1f + 0.12f * sin(t * 1.6f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x48E0E7FF), Color.Transparent),
            center = moonCenter,
            radius = size.minDimension * 0.50f * moonPulse
        ),
        radius = size.minDimension * 0.50f * moonPulse,
        center = moonCenter
    )

    // 每 3.6 秒一颗清晰斜向流星划过夜空
    val meteorCycle = t % 3.6f
    if (meteorCycle in 0.3f..1.15f) {
        val p = (meteorCycle - 0.3f) / 0.85f
        val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
        val startX = size.width * (0.84f - p * 0.56f)
        val startY = size.height * (0.10f + p * 0.44f)
        val tailX = startX + 92f
        val tailY = startY - 46f
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(Color.White.copy(alpha = 0.95f * fade), Color.Transparent),
                start = Offset(startX, startY),
                end = Offset(tailX, tailY)
            ),
            start = Offset(startX, startY),
            end = Offset(tailX, tailY),
            strokeWidth = 3.6f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.95f * fade),
            radius = 3.6f,
            center = Offset(startX, startY)
        )
    }
}

private fun DrawScope.drawDualDepthRain(t: Float, count: Int, heavy: Boolean) {
    for (i in 0 until count) {
        val isNear = i % 3 == 0
        val seedX = ((i * 37 + 13) % 100) / 100f
        val seedY = ((i * 53 + 7) % 100) / 100f
        val speed = if (isNear) (if (heavy) 1.95f else 1.45f) else (if (heavy) 1.25f else 0.95f)
        val dropLen = if (isNear) (if (heavy) 40f else 28f) else (if (heavy) 24f else 16f)
        val strokeW = if (isNear) (if (heavy) 3.2f else 2.4f) else 1.5f
        val slantX = if (heavy) -dropLen * 0.28f else -dropLen * 0.20f
        val alpha = if (isNear) (if (heavy) 0.56f else 0.42f) else (if (heavy) 0.30f else 0.22f)

        val yProgress = (seedY + t * speed) % 1f
        val x = seedX * size.width
        val y = yProgress * (size.height + dropLen) - dropLen

        drawLine(
            color = Color.White.copy(alpha = alpha),
            start = Offset(x, y),
            end = Offset(x + slantX, y + dropLen),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )

        // 底部清晰水花微涟漪（近景雨滴触底瞬间）
        if (isNear && yProgress > 0.90f) {
            val rippleP = (yProgress - 0.90f) / 0.10f
            val rx = x + slantX
            val ry = size.height - 8f
            drawCircle(
                color = Color.White.copy(alpha = 0.34f * (1f - rippleP)),
                radius = 5f + rippleP * 13f,
                center = Offset(rx, ry),
                style = Stroke(width = 1.6f)
            )
        }
    }
}

private fun DrawScope.drawLightningBoltAndFlash(t: Float) {
    val cycle = t % 3.2f
    val flashAlpha = when {
        cycle in 2.40f..2.50f -> 0.36f
        cycle in 2.55f..2.63f -> 0.24f
        else -> 0f
    }
    if (flashAlpha > 0f) {
        drawRect(color = Color(0xFFFEF9C3).copy(alpha = flashAlpha))
        val bx = size.width * 0.74f
        val bolt = Path().apply {
            moveTo(bx, 0f)
            lineTo(bx - 20f, size.height * 0.26f)
            lineTo(bx + 10f, size.height * 0.34f)
            lineTo(bx - 28f, size.height * 0.68f)
        }
        drawPath(
            path = bolt,
            color = Color(0xFFFEF08A).copy(alpha = (flashAlpha * 1.6f).coerceAtMost(0.95f)),
            style = Stroke(width = 9f, cap = StrokeCap.Round)
        )
        drawPath(
            path = bolt,
            color = Color.White.copy(alpha = 0.95f),
            style = Stroke(width = 3.2f, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawDualDepthSnow(t: Float) {
    val count = 38
    for (i in 0 until count) {
        val isNear = i % 3 == 0
        val seedX = ((i * 41 + 9) % 100) / 100f
        val seedY = ((i * 67 + 17) % 100) / 100f
        val speed = if (isNear) 0.34f else 0.20f
        val yProgress = (seedY + t * speed) % 1f
        val swayAmp = if (isNear) 22f else 11f
        val sway = sin(t * (1.8f + (i % 3) * 0.45f) + seedX * 6.28f) * swayAmp
        val x = seedX * size.width + sway
        val y = yProgress * size.height
        val radius = if (isNear) (5.0f + (i % 3) * 1.8f) else (2.6f + (i % 2) * 1.2f)
        val center = Offset(x, y)

        if (isNear) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.72f), Color.Transparent),
                    center = center,
                    radius = radius * 2.2f
                ),
                radius = radius * 2.2f,
                center = center
            )
        } else {
            drawCircle(
                color = Color.White.copy(alpha = 0.46f),
                radius = radius,
                center = center
            )
        }
    }
}

private fun DrawScope.drawWindStreaks(t: Float) {
    for (i in 0 until 7) {
        val y = size.height * (0.14f + i * 0.13f)
        val progress = (t * (0.68f + (i % 3) * 0.16f) + i * 0.17f) % 1f
        val startX = progress * (size.width + 280f) - 220f
        val fade = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
        val path = Path().apply {
            moveTo(startX, y)
            quadraticTo(startX + 90f, y - 18f, startX + 185f, y)
        }
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.44f * fade),
            style = Stroke(width = 3.8f, cap = StrokeCap.Round)
        )
    }
}

/**
 * AGSL 4 层 FBM 分形噪声体积雾着色器（提速 + 增强对比度，翻涌流动清晰可见）。
 */
private const val AGSL_FOG_SHADER = """
uniform float2 iResolution;
uniform float iTime;
uniform float iIntensity;

float hash(float2 p) {
    return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + float2(1.0, 0.0));
    float c = hash(i + float2(0.0, 1.0));
    float d = hash(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(float2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += amp * noise(p);
        p = p * 2.02 + float2(17.3, 9.2);
        amp *= 0.5;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / iResolution;
    float aspect = iResolution.x / max(iResolution.y, 1.0);
    float2 p = float2(uv.x * aspect, uv.y);

    float layer1 = fbm(p * float2(1.7, 2.3) + float2(iTime * 0.36, sin(iTime * 0.25) * 0.22));
    float layer2 = fbm(p * float2(2.8, 3.6) + float2(-iTime * 0.24, iTime * 0.10) + float2(layer1 * 0.9, 0.0));

    float mist = smoothstep(0.24, 0.80, layer1 * 0.52 + layer2 * 0.58);
    float verticalMask = smoothstep(0.0, 0.25, uv.y) * (0.72 + 0.28 * uv.y);
    float alpha = clamp(mist * verticalMask * 0.56 * iIntensity, 0.0, 0.62);

    float3 col = mix(float3(0.88, 0.93, 0.98), float3(1.0, 1.0, 1.0), layer2);
    return half4(col * alpha, alpha);
}
"""

/**
 * AGSL 体积层云着色器（提速 + 柔和层次对比）。
 */
private const val AGSL_CLOUD_SHADER = """
uniform float2 iResolution;
uniform float iTime;
uniform float iIntensity;

float hash(float2 p) {
    return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash(i), hash(i + float2(1.0, 0.0)), u.x),
        mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x),
        u.y
    );
}

float fbm(float2 p) {
    float v = 0.0;
    float amp = 0.52;
    for (int i = 0; i < 4; i++) {
        v += amp * noise(p);
        p = p * 2.04 + float2(11.7, 5.3);
        amp *= 0.48;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / iResolution;
    float aspect = iResolution.x / max(iResolution.y, 1.0);
    float2 p = float2(uv.x * aspect, uv.y);

    float c1 = fbm(p * float2(1.4, 2.1) - float2(iTime * 0.22, 0.0));
    float c2 = fbm(p * float2(2.4, 3.2) - float2(iTime * 0.34, -0.04 * iTime));
    float cloud = smoothstep(0.38, 0.82, c1 * 0.62 + c2 * 0.46);
    float mask = smoothstep(1.0, 0.08, uv.y);
    float alpha = clamp(cloud * mask * 0.42 * iIntensity, 0.0, 0.48);

    float3 col = mix(float3(0.86, 0.92, 0.99), float3(1.0, 1.0, 1.0), smoothstep(0.35, 0.88, c2));
    return half4(col * alpha, alpha);
}
"""

/**
 * AGSL 晴天丁达尔斜向旋转柔光束（中心精准对齐右侧主太阳图标 (0.84, 0.36)）。
 */
private const val AGSL_SUN_RAYS_SHADER = """
uniform float2 iResolution;
uniform float iTime;
uniform float iIntensity;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / iResolution;
    float aspect = iResolution.x / max(iResolution.y, 1.0);
    float2 sunPos = float2(0.84 * aspect, 0.36);
    float2 p = float2(uv.x * aspect, uv.y);
    float2 d = p - sunPos;
    float dist = length(d);
    float angle = atan(d.y, d.x);

    float pulse = 1.0 + 0.12 * sin(iTime * 2.0);
    float glow = exp(-dist * (2.3 / pulse)) * 0.48;
    float innerCore = exp(-dist * (6.2 / pulse)) * 0.40;

    // 明显旋转波动的丁达尔光束
    float ray1 = 0.5 + 0.5 * sin(angle * 7.0 + iTime * 1.15);
    float ray2 = 0.5 + 0.5 * sin(angle * 11.0 - iTime * 0.85 + 1.4);
    float rays = pow(ray1 * 0.58 + ray2 * 0.42, 1.8) * exp(-dist * 1.25) * 0.38;

    float alpha = clamp((glow + innerCore + rays) * iIntensity, 0.0, 0.68);
    float3 warmSun = mix(float3(1.0, 0.91, 0.64), float3(1.0, 0.99, 0.90), clamp(innerCore * 2.2, 0.0, 1.0));
    return half4(warmSun * alpha, alpha);
}
"""
