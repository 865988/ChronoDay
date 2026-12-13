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
 * 旗舰级 AGSL GPU 实时着色器 + Canvas 双景深粒子天气氛围层（minSdk 33 原生 RuntimeShader）：
 * - 雾/霾：AGSL 4 层 FBM 分形噪声体积雾（双视差翻涌流动、无硬边）；
 * - 多云/阴天：AGSL 体积感柔光层云缓缓飘移；
 * - 晴天：AGSL 丁达尔斜向柔光束（God Rays）+ 暖阳呼吸光晕；
 * - 晴夜：闪烁繁星 + 偶发流星划过 + 月晕；
 * - 雨/雷阵雨：AGSL 阴云底 + 双景深斜落雨丝 + 底部微涟漪 + 枝状闪电；
 * - 飘雪：双景深雪花 + 柔和散景光斑；
 * - 大风：AGSL 轻薄流云 + 柔美风纹流线。
 */
@Composable
fun WeatherAnimatedOverlay(
    condition: WeatherCondition,
    isDay: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    // 连续单调递增时间（秒），彻底消除循环周期跳变，保证噪声与云雾无限丝滑流动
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
                } else {
                    drawStarryNightWithMeteor(t)
                }
            }
            WeatherCondition.PARTLY_CLOUDY -> {
                if (isDay) {
                    drawAgslSunRays(sunRaysShader, t, intensity = 0.58f)
                } else {
                    drawStarryNightWithMeteor(t)
                }
                drawAgslClouds(cloudShader, t, intensity = 0.55f)
            }
            WeatherCondition.CLOUDY -> {
                drawAgslClouds(cloudShader, t, intensity = 0.85f)
            }
            WeatherCondition.DRIZZLE -> {
                drawAgslClouds(cloudShader, t, intensity = 0.45f)
                drawDualDepthRain(t, count = 22, heavy = false)
            }
            WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> {
                val isHeavy = condition == WeatherCondition.HEAVY_RAIN
                drawAgslClouds(cloudShader, t, intensity = if (isHeavy) 0.65f else 0.52f)
                drawDualDepthRain(t, count = if (isHeavy) 42 else 30, heavy = isHeavy)
            }
            WeatherCondition.THUNDERSTORM -> {
                drawAgslClouds(cloudShader, t, intensity = 0.72f)
                drawDualDepthRain(t, count = 44, heavy = true)
                drawLightningBoltAndFlash(t)
            }
            WeatherCondition.SNOW -> {
                drawAgslClouds(cloudShader, t, intensity = 0.35f)
                drawDualDepthSnow(t)
            }
            WeatherCondition.FOG -> {
                drawAgslFog(fogShader, t, intensity = 1.0f)
            }
            WeatherCondition.WINDY -> {
                drawAgslClouds(cloudShader, t * 1.8f, intensity = 0.40f)
                drawWindStreaks(t)
            }
            WeatherCondition.UNKNOWN -> {
                drawAgslClouds(cloudShader, t, intensity = 0.45f)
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
    } else {
        // 极端驱动异常时的柔光雾团兜底
        val drift1 = ((t * 28f) % (size.width + 260f)) - 130f
        val drift2 = ((t * 19f + size.width * 0.5f) % (size.width + 260f)) - 130f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(drift1, size.height * 0.55f),
                radius = size.width * 0.55f
            ),
            radius = size.width * 0.55f,
            center = Offset(drift1, size.height * 0.55f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.20f), Color.Transparent),
                center = Offset(drift2, size.height * 0.75f),
                radius = size.width * 0.50f
            ),
            radius = size.width * 0.50f,
            center = Offset(drift2, size.height * 0.75f)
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

private fun DrawScope.drawAgslSunRays(shader: RuntimeShader?, t: Float, intensity: Float) {
    if (shader != null && size.width > 1f && size.height > 1f) {
        shader.setFloatUniform("iResolution", size.width, size.height)
        shader.setFloatUniform("iTime", t)
        shader.setFloatUniform("iIntensity", intensity)
        drawRect(brush = ShaderBrush(shader))
    }
}

private fun DrawScope.drawStarryNightWithMeteor(t: Float) {
    val stars = listOf(
        Triple(0.12f, 0.18f, 0.0f),
        Triple(0.24f, 0.34f, 1.3f),
        Triple(0.38f, 0.14f, 2.7f),
        Triple(0.52f, 0.26f, 4.1f),
        Triple(0.67f, 0.16f, 0.9f),
        Triple(0.82f, 0.38f, 3.2f),
        Triple(0.31f, 0.62f, 2.0f),
        Triple(0.60f, 0.68f, 4.8f),
        Triple(0.18f, 0.74f, 1.6f),
        Triple(0.75f, 0.54f, 3.8f),
        Triple(0.46f, 0.44f, 0.5f),
        Triple(0.90f, 0.22f, 2.3f)
    )
    stars.forEachIndexed { idx, (fx, fy, offset) ->
        val twinkle = 0.32f + 0.68f * ((sin(t * (1.8f + (idx % 3) * 0.5f) + offset) + 1f) * 0.5f)
        val r = 2.0f + (idx % 3) * 0.8f + 1.4f * twinkle
        val center = Offset(size.width * fx, size.height * fy)
        drawCircle(
            color = Color.White.copy(alpha = 0.20f * twinkle),
            radius = r * 2.4f,
            center = center
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.72f * twinkle),
            radius = r,
            center = center
        )
    }

    // 柔和月晕
    val moonCenter = Offset(size.width * 0.86f, size.height * 0.22f)
    val moonPulse = 1f + 0.06f * sin(t * 0.9f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x30E0E7FF), Color.Transparent),
            center = moonCenter,
            radius = size.minDimension * 0.48f * moonPulse
        ),
        radius = size.minDimension * 0.48f * moonPulse,
        center = moonCenter
    )

    // 每 6.5 秒偶发一颗斜向流星划过
    val meteorCycle = t % 6.5f
    if (meteorCycle in 0.4f..1.25f) {
        val p = (meteorCycle - 0.4f) / 0.85f
        val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
        val startX = size.width * (0.82f - p * 0.46f)
        val startY = size.height * (0.10f + p * 0.36f)
        val tailX = startX + 76f
        val tailY = startY - 38f
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(Color.White.copy(alpha = 0.85f * fade), Color.Transparent),
                start = Offset(startX, startY),
                end = Offset(tailX, tailY)
            ),
            start = Offset(startX, startY),
            end = Offset(tailX, tailY),
            strokeWidth = 3.2f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.9f * fade),
            radius = 3.2f,
            center = Offset(startX, startY)
        )
    }
}

private fun DrawScope.drawDualDepthRain(t: Float, count: Int, heavy: Boolean) {
    for (i in 0 until count) {
        val isNear = i % 3 == 0
        val seedX = ((i * 37 + 13) % 100) / 100f
        val seedY = ((i * 53 + 7) % 100) / 100f
        val speed = if (isNear) (if (heavy) 1.55f else 1.15f) else (if (heavy) 0.95f else 0.72f)
        val dropLen = if (isNear) (if (heavy) 36f else 25f) else (if (heavy) 20f else 14f)
        val strokeW = if (isNear) (if (heavy) 3.0f else 2.2f) else 1.35f
        val slantX = if (heavy) -dropLen * 0.28f else -dropLen * 0.20f
        val alpha = if (isNear) (if (heavy) 0.44f else 0.32f) else (if (heavy) 0.22f else 0.16f)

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

        // 底部轻柔水花微涟漪（仅近景雨滴触底瞬间）
        if (isNear && yProgress > 0.92f) {
            val rippleP = (yProgress - 0.92f) / 0.08f
            val rx = x + slantX
            val ry = size.height - 6f
            drawCircle(
                color = Color.White.copy(alpha = 0.22f * (1f - rippleP)),
                radius = 4f + rippleP * 10f,
                center = Offset(rx, ry),
                style = Stroke(width = 1.4f)
            )
        }
    }
}

private fun DrawScope.drawLightningBoltAndFlash(t: Float) {
    val cycle = t % 4.6f
    val flashAlpha = when {
        cycle in 3.60f..3.69f -> 0.30f
        cycle in 3.74f..3.81f -> 0.20f
        else -> 0f
    }
    if (flashAlpha > 0f) {
        drawRect(color = Color(0xFFFEF9C3).copy(alpha = flashAlpha))
        // 主闪电折线
        val bx = size.width * 0.74f
        val bolt = Path().apply {
            moveTo(bx, 0f)
            lineTo(bx - 18f, size.height * 0.26f)
            lineTo(bx + 8f, size.height * 0.32f)
            lineTo(bx - 26f, size.height * 0.64f)
        }
        drawPath(
            path = bolt,
            color = Color(0xFFFEF08A).copy(alpha = flashAlpha * 1.4f),
            style = Stroke(width = 8f, cap = StrokeCap.Round)
        )
        drawPath(
            path = bolt,
            color = Color.White.copy(alpha = (flashAlpha * 2.8f).coerceAtMost(0.95f)),
            style = Stroke(width = 2.8f, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawDualDepthSnow(t: Float) {
    val count = 30
    for (i in 0 until count) {
        val isNear = i % 3 == 0
        val seedX = ((i * 41 + 9) % 100) / 100f
        val seedY = ((i * 67 + 17) % 100) / 100f
        val speed = if (isNear) 0.24f else 0.14f
        val yProgress = (seedY + t * speed) % 1f
        val swayAmp = if (isNear) 18f else 9f
        val sway = sin(t * (1.2f + (i % 3) * 0.35f) + seedX * 6.28f) * swayAmp
        val x = seedX * size.width + sway
        val y = yProgress * size.height
        val radius = if (isNear) (4.5f + (i % 3) * 1.8f) else (2.2f + (i % 2) * 1.1f)
        val center = Offset(x, y)

        if (isNear) {
            // 近景柔光散景（Bokeh）雪花
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.58f), Color.Transparent),
                    center = center,
                    radius = radius * 2.2f
                ),
                radius = radius * 2.2f,
                center = center
            )
        } else {
            drawCircle(
                color = Color.White.copy(alpha = 0.34f),
                radius = radius,
                center = center
            )
        }
    }
}

private fun DrawScope.drawWindStreaks(t: Float) {
    for (i in 0 until 6) {
        val y = size.height * (0.16f + i * 0.15f)
        val progress = (t * (0.42f + (i % 3) * 0.12f) + i * 0.19f) % 1f
        val startX = progress * (size.width + 260f) - 200f
        val fade = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
        val path = Path().apply {
            moveTo(startX, y)
            quadraticTo(startX + 80f, y - 16f, startX + 160f, y)
        }
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.30f * fade),
            style = Stroke(width = 3.2f, cap = StrokeCap.Round)
        )
    }
}

/**
 * AGSL 4 层 FBM 分形噪声体积雾着色器：
 * 双视差流动雾团 + 垂直密度衰减，输出 premultiplied half4，呈现真实山间流动薄雾质感。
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

    // 远景慢雾 + 近景流动浓雾（双视差方向，产生自然聚散翻涌）
    float layer1 = fbm(p * float2(1.6, 2.2) + float2(iTime * 0.14, sin(iTime * 0.08) * 0.15));
    float layer2 = fbm(p * float2(2.6, 3.4) + float2(-iTime * 0.09, iTime * 0.04) + float2(layer1 * 0.7, 0.0));

    float mist = smoothstep(0.28, 0.84, layer1 * 0.55 + layer2 * 0.55);
    // 中下部雾气更浓郁，顶部轻盈透气
    float verticalMask = smoothstep(0.0, 0.35, uv.y) * (0.65 + 0.35 * uv.y);
    float alpha = clamp(mist * verticalMask * 0.44 * iIntensity, 0.0, 0.52);

    float3 col = mix(float3(0.90, 0.94, 0.98), float3(1.0, 1.0, 1.0), layer2);
    return half4(col * alpha, alpha);
}
"""

/**
 * AGSL 体积层云着色器：
 * 柔和的 FBM 体积云团从左向右缓缓飘移，带顶部微光与半透明层次。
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

    float c1 = fbm(p * float2(1.35, 2.0) - float2(iTime * 0.075, 0.0));
    float c2 = fbm(p * float2(2.3, 3.1) - float2(iTime * 0.125, -0.02 * iTime));
    float cloud = smoothstep(0.42, 0.86, c1 * 0.65 + c2 * 0.42);
    // 上半部分云层更舒展，底部柔和淡出
    float mask = smoothstep(1.0, 0.12, uv.y);
    float alpha = clamp(cloud * mask * 0.34 * iIntensity, 0.0, 0.42);

    float3 col = mix(float3(0.88, 0.93, 0.99), float3(1.0, 1.0, 1.0), smoothstep(0.4, 0.9, c2));
    return half4(col * alpha, alpha);
}
"""

/**
 * AGSL 晴天丁达尔斜向柔光束（God Rays）+ 暖阳呼吸光晕着色器。
 */
private const val AGSL_SUN_RAYS_SHADER = """
uniform float2 iResolution;
uniform float iTime;
uniform float iIntensity;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / iResolution;
    float aspect = iResolution.x / max(iResolution.y, 1.0);
    float2 sunPos = float2(0.86 * aspect, 0.18);
    float2 p = float2(uv.x * aspect, uv.y);
    float2 d = p - sunPos;
    float dist = length(d);
    float angle = atan(d.y, d.x);

    // 缓慢脉动的暖阳核心光晕
    float pulse = 1.0 + 0.07 * sin(iTime * 1.1);
    float glow = exp(-dist * (2.6 / pulse)) * 0.42;
    float innerCore = exp(-dist * (7.5 / pulse)) * 0.34;

    // 柔和波动的丁达尔光束
    float ray1 = 0.5 + 0.5 * sin(angle * 7.0 + iTime * 0.45);
    float ray2 = 0.5 + 0.5 * sin(angle * 11.0 - iTime * 0.32 + 1.4);
    float rays = pow(ray1 * 0.6 + ray2 * 0.4, 2.2) * exp(-dist * 1.45) * 0.24;

    float alpha = clamp((glow + innerCore + rays) * iIntensity, 0.0, 0.58);
    float3 warmSun = mix(float3(1.0, 0.93, 0.72), float3(1.0, 0.99, 0.92), clamp(innerCore * 2.5, 0.0, 1.0));
    return half4(warmSun * alpha, alpha);
}
"""
