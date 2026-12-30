package com.chronoday.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

/**
 * 全局毛玻璃背景画布：
 * - 若用户设置了自定义壁纸，则铺满全屏并施加硬件加速毛玻璃模糊 + 柔和护眼遮罩；
 * - 若未设置壁纸，则绘制当前莫兰迪主题的多色弥散柔光氛围背景。
 */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val glass = LocalGlassTheme.current
    var wallpaperBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    val builtInWallpaper = remember(glass.customWallpaperPath) {
        BuiltInWallpaper.fromStoragePath(glass.customWallpaperPath)
    }

    LaunchedEffect(glass.customWallpaperPath, builtInWallpaper) {
        wallpaperBitmap = if (glass.customWallpaperPath.isNotBlank() && builtInWallpaper == null) {
            WallpaperStorage.loadWallpaperBitmap(glass.customWallpaperPath)?.asImageBitmap()
        } else {
            null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        val bgColors = if (glass.isDark) glass.spec.darkBgGradient else glass.spec.lightBgGradient
        val orbA = if (glass.isDark) glass.spec.darkOrbA else glass.spec.lightOrbA
        val orbB = if (glass.isDark) glass.spec.darkOrbB else glass.spec.lightOrbB

        val blurModifier = if (glass.blurDp > 0.5f) {
            Modifier.blur(glass.blurDp.dp)
        } else {
            Modifier
        }

        val currentBitmap = wallpaperBitmap
        if (builtInWallpaper != null) {
            BuiltInWallpaperCanvas(
                wallpaper = builtInWallpaper,
                isDark = glass.isDark,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
            )
            // 极轻护眼微遮罩，确保深/浅色模式下前景文字始终清晰锐利
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (glass.isDark) {
                            Color(0xFF0A0F18).copy(alpha = 0.22f)
                        } else {
                            Color.White.copy(alpha = 0.10f)
                        }
                    )
            )
        } else if (currentBitmap != null) {
            Image(
                bitmap = currentBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
            )
            // 柔和主题色调微遮罩，保证任意壁纸下浅/深色文字始终清晰优雅
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (glass.isDark) {
                            glass.spec.darkBgGradient.first().copy(alpha = 0.42f)
                        } else {
                            Color.White.copy(alpha = 0.24f)
                        }
                    )
            )
        } else {
            // 内置多层径向弥散柔光（Mesh / 极光氛围渐变，彻底消除实心圆硬边）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(bgColors))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c1 = Offset(size.width * 0.14f, size.height * 0.10f)
                    val r1 = size.width * 0.92f
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to orbA.copy(alpha = if (glass.isDark) 0.56f else 0.62f),
                                0.45f to orbA.copy(alpha = if (glass.isDark) 0.24f else 0.28f),
                                1.0f to Color.Transparent
                            ),
                            center = c1,
                            radius = r1
                        )
                    )

                    val c2 = Offset(size.width * 0.92f, size.height * 0.38f)
                    val r2 = size.width * 0.88f
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to orbB.copy(alpha = if (glass.isDark) 0.48f else 0.52f),
                                0.48f to orbB.copy(alpha = if (glass.isDark) 0.18f else 0.22f),
                                1.0f to Color.Transparent
                            ),
                            center = c2,
                            radius = r2
                        )
                    )

                    val c3 = Offset(size.width * 0.26f, size.height * 0.86f)
                    val r3 = size.width * 0.86f
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to orbA.copy(alpha = if (glass.isDark) 0.38f else 0.42f),
                                0.50f to orbB.copy(alpha = if (glass.isDark) 0.14f else 0.18f),
                                1.0f to Color.Transparent
                            ),
                            center = c3,
                            radius = r3
                        )
                    )
                }
            }
        }

        content()
    }
}
