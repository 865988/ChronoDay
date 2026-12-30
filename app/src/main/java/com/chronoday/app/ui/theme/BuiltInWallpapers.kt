package com.chronoday.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

/**
 * 6 套纯代码高清矢量 / 渐变艺术壁纸（0 KB 体积增量，任意分辨率锐利清晰，自动适配深浅色模式）。
 */
enum class BuiltInWallpaper(
    val id: String,
    val label: String
) {
    AURORA_NIGHT("aurora_night", "极光星夜"),
    MOUNTAIN_INK("mountain_ink", "远山云海"),
    SUNSET_BAY("sunset_bay", "落日海湾"),
    SEA_SALT_SKY("sea_salt_sky", "海盐晴空"),
    SAKURA_CLOUDS("sakura_clouds", "樱云柔光"),
    OBSIDIAN_SILK("obsidian_silk", "曜石流体");

    fun toStoragePath(): String = "$PREFIX$id"

    companion object {
        private const val PREFIX = "builtin:"

        fun fromStoragePath(path: String): BuiltInWallpaper? {
            if (!path.startsWith(PREFIX)) return null
            val key = path.removePrefix(PREFIX)
            return entries.firstOrNull { it.id == key }
        }
    }
}

@Composable
fun BuiltInWallpaperCanvas(
    wallpaper: BuiltInWallpaper,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        when (wallpaper) {
            BuiltInWallpaper.AURORA_NIGHT -> drawAuroraNight(isDark)
            BuiltInWallpaper.MOUNTAIN_INK -> drawMountainInk(isDark)
            BuiltInWallpaper.SUNSET_BAY -> drawSunsetBay(isDark)
            BuiltInWallpaper.SEA_SALT_SKY -> drawSeaSaltSky(isDark)
            BuiltInWallpaper.SAKURA_CLOUDS -> drawSakuraClouds(isDark)
            BuiltInWallpaper.OBSIDIAN_SILK -> drawObsidianSilk(isDark)
        }
    }
}

private fun DrawScope.drawAuroraNight(isDark: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            if (isDark) {
                listOf(Color(0xFF060B1A), Color(0xFF0E1A35), Color(0xFF0B1224))
            } else {
                listOf(Color(0xFF142240), Color(0xFF1F355C), Color(0xFF192742))
            }
        )
    )

    // 细碎微星
    for (i in 0 until 42) {
        val fx = (((sin(i * 12.9898) * 43758.5453) % 1.0) + 1.0) % 1.0
        val fy = (((sin(i * 78.233) * 23421.631) % 1.0) + 1.0) % 1.0
        val alpha = 0.22f + (i % 4) * 0.14f
        val radius = (w * 0.0022f).coerceAtLeast(1.1f) * (1f + (i % 2) * 0.5f)
        drawCircle(
            color = Color.White.copy(alpha = alpha),
            radius = radius,
            center = Offset((fx * w).toFloat(), (fy * h * 0.62).toFloat())
        )
    }

    // 极光多层径向柔光带
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFF3CE0C0).copy(alpha = 0.48f),
                0.42f to Color(0xFF6B5CE7).copy(alpha = 0.28f),
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.26f, h * 0.30f),
            radius = w * 0.92f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFF9370F5).copy(alpha = 0.44f),
                0.46f to Color(0xFF2DD4BF).copy(alpha = 0.22f),
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.80f, h * 0.22f),
            radius = w * 0.86f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFF22C1B8).copy(alpha = 0.24f),
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.54f, h * 0.44f),
            radius = w * 0.78f
        )
    )

    // 远山剪影
    val backRidge = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.83f)
        quadraticTo(w * 0.28f, h * 0.74f, w * 0.54f, h * 0.82f)
        quadraticTo(w * 0.78f, h * 0.73f, w, h * 0.80f)
        lineTo(w, h)
        close()
    }
    drawPath(backRidge, color = Color(0xFF0D1730).copy(alpha = 0.82f))

    val frontRidge = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.89f)
        quadraticTo(w * 0.32f, h * 0.82f, w * 0.64f, h * 0.88f)
        quadraticTo(w * 0.85f, h * 0.84f, w, h * 0.87f)
        lineTo(w, h)
        close()
    }
    drawPath(frontRidge, color = Color(0xFF070C1B))
}

private fun DrawScope.drawMountainInk(isDark: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            if (isDark) {
                listOf(Color(0xFF101B1E), Color(0xFF19292C), Color(0xFF121E22))
            } else {
                listOf(Color(0xFFDCEAE8), Color(0xFFEDF4F2), Color(0xFFD4E4E2))
            }
        )
    )

    // 淡月柔光
    val moonCenter = Offset(w * 0.74f, h * 0.19f)
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = if (isDark) 0.32f else 0.88f),
                0.35f to Color.White.copy(alpha = if (isDark) 0.12f else 0.35f),
                1.0f to Color.Transparent
            ),
            center = moonCenter,
            radius = w * 0.36f
        )
    )
    drawCircle(
        color = Color.White.copy(alpha = if (isDark) 0.45f else 0.88f),
        radius = w * 0.055f,
        center = moonCenter
    )

    // 层叠水墨青黛远山
    val layers = if (isDark) {
        listOf(
            Triple(0.66f, 0.055f, Color(0xFF28474A).copy(alpha = 0.55f)),
            Triple(0.75f, 0.065f, Color(0xFF1E393C).copy(alpha = 0.74f)),
            Triple(0.84f, 0.050f, Color(0xFF122629).copy(alpha = 0.92f))
        )
    } else {
        listOf(
            Triple(0.66f, 0.055f, Color(0xFF88B0AE).copy(alpha = 0.34f)),
            Triple(0.75f, 0.065f, Color(0xFF638E8F).copy(alpha = 0.50f)),
            Triple(0.84f, 0.050f, Color(0xFF42676A).copy(alpha = 0.70f))
        )
    }

    layers.forEachIndexed { idx, (baseY, ampRatio, color) ->
        val amp = h * ampRatio
        val path = Path().apply {
            moveTo(0f, h)
            lineTo(0f, h * baseY)
            val steps = 36
            for (s in 0..steps) {
                val x = w * s / steps
                val t = s.toFloat() / steps * 6.28f
                val dy = (sin(t * 1.15f + idx * 2.1f) * amp + cos(t * 0.65f - idx * 1.3f) * amp * 0.45f)
                lineTo(x, h * baseY + dy)
            }
            lineTo(w, h)
            close()
        }
        drawPath(path, color = color)
    }

    // 山间云海薄雾带
    val mistColor = if (isDark) Color(0xFF2B4649) else Color(0xFFF3F8F7)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, mistColor.copy(alpha = if (isDark) 0.25f else 0.52f), Color.Transparent),
            startY = h * 0.64f,
            endY = h * 0.92f
        ),
        topLeft = Offset(0f, h * 0.64f),
        size = Size(w, h * 0.28f)
    )
}

private fun DrawScope.drawSunsetBay(isDark: Boolean) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.74f

    // 天空晚霞渐变
    drawRect(
        brush = Brush.verticalGradient(
            colorStops = if (isDark) {
                arrayOf(
                    0.0f to Color(0xFF231B36),
                    0.42f to Color(0xFF4D324A),
                    0.68f to Color(0xFF8C5349),
                    0.75f to Color(0xFFA86A55),
                    0.76f to Color(0xFF3A2D46),
                    1.0f to Color(0xFF171324)
                )
            } else {
                arrayOf(
                    0.0f to Color(0xFF564B75),
                    0.40f to Color(0xFF9F718B),
                    0.66f to Color(0xFFE59E7F),
                    0.74f to Color(0xFFF3C39C),
                    0.75f to Color(0xFF6E5C7C),
                    1.0f to Color(0xFF302A44)
                )
            }
        )
    )

    // 落日余晖径向光晕
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFFFFE5B8).copy(alpha = if (isDark) 0.55f else 0.82f),
                0.38f to Color(0xFFF2A97A).copy(alpha = if (isDark) 0.28f else 0.42f),
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.50f, horizonY - h * 0.02f),
            radius = w * 0.75f
        )
    )

    // 海面金色波光倒影
    val shimmerColor = Color(0xFFFFD6AA)
    for (i in 0 until 14) {
        val y = horizonY + h * (0.022f + i * 0.015f)
        val lineW = (w * (0.34f - i * 0.02f)).coerceAtLeast(w * 0.05f)
        val alpha = (if (isDark) 0.30f else 0.42f) - i * 0.022f
        if (alpha > 0.02f) {
            drawLine(
                color = shimmerColor.copy(alpha = alpha),
                start = Offset(w * 0.5f - lineW / 2f, y),
                end = Offset(w * 0.5f + lineW / 2f, y),
                strokeWidth = (h * 0.0032f).coerceAtLeast(1.5f),
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawSeaSaltSky(isDark: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            if (isDark) {
                listOf(Color(0xFF0E1D26), Color(0xFF162F3C), Color(0xFF10222C))
            } else {
                listOf(Color(0xFFBBDCE6), Color(0xFFDCEFF3), Color(0xFFEFF6F6))
            }
        )
    )

    // 晴空柔光散景与蓬松流云
    val cloudColor = if (isDark) Color(0xFF3E788A) else Color.White
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to cloudColor.copy(alpha = if (isDark) 0.32f else 0.76f),
                0.55f to cloudColor.copy(alpha = if (isDark) 0.12f else 0.30f),
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.22f, h * 0.22f),
            radius = w * 0.85f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to cloudColor.copy(alpha = if (isDark) 0.28f else 0.70f),
                0.55f to cloudColor.copy(alpha = if (isDark) 0.10f else 0.25f),
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.82f, h * 0.48f),
            radius = w * 0.88f
        )
    )

    // 底部柔和海盐波浪弧面
    val seaPath = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.78f)
        cubicTo(w * 0.30f, h * 0.73f, w * 0.68f, h * 0.84f, w, h * 0.77f)
        lineTo(w, h)
        close()
    }
    drawPath(
        path = seaPath,
        brush = Brush.verticalGradient(
            colors = if (isDark) {
                listOf(Color(0xFF1D4856).copy(alpha = 0.55f), Color(0xFF0C1C24))
            } else {
                listOf(Color(0xFF8CC4CF).copy(alpha = 0.48f), Color(0xFF6BA6B3).copy(alpha = 0.62f))
            },
            startY = h * 0.73f,
            endY = h
        )
    )
}

private fun DrawScope.drawSakuraClouds(isDark: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            if (isDark) {
                listOf(Color(0xFF1D1523), Color(0xFF2B1E2F), Color(0xFF201828))
            } else {
                listOf(Color(0xFFF6E7EE), Color(0xFFF9EFEF), Color(0xFFEFE8F6))
            }
        )
    )

    val pinkGlow = if (isDark) Color(0xFF8A4B6A) else Color(0xFFF4B9CD)
    val lilacGlow = if (isDark) Color(0xFF5A4882) else Color(0xFFD5C4EE)
    val peachGlow = if (isDark) Color(0xFF7D5258) else Color(0xFFF7D1C6)

    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to pinkGlow.copy(alpha = if (isDark) 0.44f else 0.65f),
                0.50f to pinkGlow.copy(alpha = if (isDark) 0.16f else 0.24f),
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.20f, h * 0.18f),
            radius = w * 0.90f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to lilacGlow.copy(alpha = if (isDark) 0.42f else 0.62f),
                0.50f to lilacGlow.copy(alpha = if (isDark) 0.15f else 0.22f),
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.86f, h * 0.44f),
            radius = w * 0.92f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to peachGlow.copy(alpha = if (isDark) 0.36f else 0.58f),
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.34f, h * 0.84f),
            radius = w * 0.88f
        )
    )

    // 几朵极淡飘逸云弧
    val cloudStroke = Color.White.copy(alpha = if (isDark) 0.08f else 0.42f)
    for (i in 0 until 3) {
        val y = h * (0.30f + i * 0.22f)
        val p = Path().apply {
            moveTo(-w * 0.1f, y)
            cubicTo(w * 0.28f, y - h * 0.07f, w * 0.68f, y + h * 0.07f, w * 1.1f, y - h * 0.02f)
        }
        drawPath(
            path = p,
            color = cloudStroke,
            style = Stroke(width = w * (0.14f - i * 0.02f), cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawObsidianSilk(isDark: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.linearGradient(
            colors = if (isDark) {
                listOf(Color(0xFF06070A), Color(0xFF10131A), Color(0xFF08090D))
            } else {
                listOf(Color(0xFFE6E9EF), Color(0xFFF2F4F7), Color(0xFFE3E7EE))
            },
            start = Offset.Zero,
            end = Offset(w, h)
        )
    )

    val silkColor = if (isDark) Color(0xFFD0DCF0) else Color(0xFF4B5563)
    for (i in 0 until 4) {
        val ribbon = Path().apply {
            moveTo(-w * 0.15f, h * (0.28f + i * 0.13f))
            cubicTo(
                w * 0.30f, h * (0.12f + i * 0.11f),
                w * 0.68f, h * (0.76f - i * 0.07f),
                w * 1.15f, h * (0.48f + i * 0.11f)
            )
        }
        drawPath(
            path = ribbon,
            color = silkColor.copy(alpha = if (isDark) 0.055f + i * 0.022f else 0.05f + i * 0.02f),
            style = Stroke(width = w * (0.18f - i * 0.03f), cap = StrokeCap.Round)
        )
    }

    // 极微冷银顶光
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to silkColor.copy(alpha = if (isDark) 0.14f else 0.12f),
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.78f, h * 0.16f),
            radius = w * 0.78f
        )
    )
}
