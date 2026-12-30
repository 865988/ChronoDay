package com.chronoday.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * 4 套精选抽象光影纯代码壁纸（0 KB 体积增量，无具象干扰，退后衬托天气与毛玻璃卡片，自动适配深浅色模式）。
 */
enum class BuiltInWallpaper(
    val id: String,
    val label: String
) {
    DEEP_AURORA("deep_aurora", "深海极光"),
    MORNING_MIST("morning_mist", "晨曦微光"),
    INK_MIST("ink_mist", "青岚留白"),
    MIDNIGHT_VELVET("midnight_velvet", "午夜丝绒");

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
            BuiltInWallpaper.DEEP_AURORA -> drawDeepAurora(isDark)
            BuiltInWallpaper.MORNING_MIST -> drawMorningMist(isDark)
            BuiltInWallpaper.INK_MIST -> drawInkMist(isDark)
            BuiltInWallpaper.MIDNIGHT_VELVET -> drawMidnightVelvet(isDark)
        }
    }
}

private fun DrawScope.drawDeepAurora(isDark: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            if (isDark) {
                listOf(Color(0xFF08111E), Color(0xFF0E1C2D), Color(0xFF0D1426))
            } else {
                listOf(Color(0xFFDFECEF), Color(0xFFE9F1F5), Color(0xFFE3EAF4))
            }
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = if (isDark) {
                arrayOf(
                    0.0f to Color(0xFF34BEAF).copy(alpha = 0.34f),
                    0.48f to Color(0xFF34BEAF).copy(alpha = 0.10f),
                    1.0f to Color.Transparent
                )
            } else {
                arrayOf(
                    0.0f to Color(0xFF6ECDC8).copy(alpha = 0.42f),
                    0.50f to Color(0xFF6ECDC8).copy(alpha = 0.12f),
                    1.0f to Color.Transparent
                )
            },
            center = Offset(w * 0.18f, h * 0.24f),
            radius = w * 1.05f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = if (isDark) {
                arrayOf(
                    0.0f to Color(0xFF6C62D7).copy(alpha = 0.32f),
                    0.50f to Color(0xFF6C62D7).copy(alpha = 0.09f),
                    1.0f to Color.Transparent
                )
            } else {
                arrayOf(
                    0.0f to Color(0xFF9B98E1).copy(alpha = 0.36f),
                    0.50f to Color(0xFF9B98E1).copy(alpha = 0.10f),
                    1.0f to Color.Transparent
                )
            },
            center = Offset(w * 0.88f, h * 0.66f),
            radius = w * 1.00f
        )
    )
}

private fun DrawScope.drawMorningMist(isDark: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            if (isDark) {
                listOf(Color(0xFF16141A), Color(0xFF1E1A22), Color(0xFF14171F))
            } else {
                listOf(Color(0xFFF5F1EC), Color(0xFFF1ECE8), Color(0xFFEAEFF3))
            }
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = if (isDark) {
                arrayOf(
                    0.0f to Color(0xFFC39476).copy(alpha = 0.26f),
                    0.50f to Color(0xFFC39476).copy(alpha = 0.08f),
                    1.0f to Color.Transparent
                )
            } else {
                arrayOf(
                    0.0f to Color(0xFFECCCB2).copy(alpha = 0.58f),
                    0.50f to Color(0xFFECCCB2).copy(alpha = 0.18f),
                    1.0f to Color.Transparent
                )
            },
            center = Offset(w * 0.24f, h * 0.16f),
            radius = w * 1.00f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = if (isDark) {
                arrayOf(
                    0.0f to Color(0xFF7490B9).copy(alpha = 0.24f),
                    1.0f to Color.Transparent
                )
            } else {
                arrayOf(
                    0.0f to Color(0xFFBAD0E4).copy(alpha = 0.50f),
                    1.0f to Color.Transparent
                )
            },
            center = Offset(w * 0.82f, h * 0.78f),
            radius = w * 0.95f
        )
    )
}

private fun DrawScope.drawInkMist(isDark: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            if (isDark) {
                listOf(Color(0xFF0F1718), Color(0xFF152122), Color(0xFF101A1D))
            } else {
                listOf(Color(0xFFECF2F0), Color(0xFFF2F6F5), Color(0xFFE5EEEC))
            }
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = if (isDark) {
                arrayOf(
                    0.0f to Color(0xFF5C9490).copy(alpha = 0.28f),
                    0.50f to Color(0xFF5C9490).copy(alpha = 0.09f),
                    1.0f to Color.Transparent
                )
            } else {
                arrayOf(
                    0.0f to Color(0xFFA5CAC6).copy(alpha = 0.52f),
                    0.50f to Color(0xFFA5CAC6).copy(alpha = 0.16f),
                    1.0f to Color.Transparent
                )
            },
            center = Offset(w * 0.78f, h * 0.22f),
            radius = w * 1.00f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = if (isDark) {
                arrayOf(
                    0.0f to Color(0xFF48707E).copy(alpha = 0.26f),
                    1.0f to Color.Transparent
                )
            } else {
                arrayOf(
                    0.0f to Color(0xFFB0C6D2).copy(alpha = 0.44f),
                    1.0f to Color.Transparent
                )
            },
            center = Offset(w * 0.18f, h * 0.80f),
            radius = w * 0.95f
        )
    )
}

private fun DrawScope.drawMidnightVelvet(isDark: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            if (isDark) {
                listOf(Color(0xFF070A14), Color(0xFF0F1629), Color(0xFF0A0F1D))
            } else {
                listOf(Color(0xFFDFE6F2), Color(0xFFE9EEF7), Color(0xFFDCE4F0))
            }
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = if (isDark) {
                arrayOf(
                    0.0f to Color(0xFF547AD0).copy(alpha = 0.28f),
                    0.50f to Color(0xFF547AD0).copy(alpha = 0.08f),
                    1.0f to Color.Transparent
                )
            } else {
                arrayOf(
                    0.0f to Color(0xFF96B2E1).copy(alpha = 0.46f),
                    0.50f to Color(0xFF96B2E1).copy(alpha = 0.14f),
                    1.0f to Color.Transparent
                )
            },
            center = Offset(w * 0.50f, h * 0.14f),
            radius = w * 1.05f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = if (isDark) {
                arrayOf(
                    0.0f to Color(0xFF8064C4).copy(alpha = 0.22f),
                    1.0f to Color.Transparent
                )
            } else {
                arrayOf(
                    0.0f to Color(0xFFB6A8DE).copy(alpha = 0.38f),
                    1.0f to Color.Transparent
                )
            },
            center = Offset(w * 0.50f, h * 0.92f),
            radius = w * 0.90f
        )
    )
}
