package com.chronoday.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.chronoday.app.domain.model.AppThemePreset
import com.chronoday.app.domain.model.ThemeMode

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

data class GlassThemeTokens(
    val spec: MorandiThemeSpec = MorandiPalettes.MIST_BLUE,
    val isDark: Boolean = false,
    val blurDp: Float = 18f,
    val cardOpacity: Float = 0.74f,
    val customWallpaperPath: String = "",
    val navBarColor: Color = Color.White.copy(alpha = 0.72f),
    val navBarBorderColor: Color = Color.White.copy(alpha = 0.65f)
)

val LocalGlassTheme = staticCompositionLocalOf { GlassThemeTokens() }

@Composable
fun ChronoDayTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themePreset: AppThemePreset = AppThemePreset.MIST_BLUE,
    glassBlurDp: Float = 18f,
    glassCardOpacity: Float = 0.74f,
    customWallpaperPath: String = "",
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !useDark
            insetsController.isAppearanceLightNavigationBars = !useDark
        }
    }

    val spec = MorandiPalettes.of(themePreset)
    val clampedOpacity = glassCardOpacity.coerceIn(0.45f, 0.95f)
    val clampedBlur = glassBlurDp.coerceIn(0f, 36f)

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = spec.primaryDark,
            onPrimary = Color(0xFF141A22),
            primaryContainer = spec.primaryContainerDark.copy(alpha = 0.85f),
            onPrimaryContainer = spec.onPrimaryContainerDark,
            secondary = spec.secondaryDark,
            onSecondary = Color(0xFF141A22),
            secondaryContainer = spec.secondaryContainerDark.copy(alpha = 0.85f),
            onSecondaryContainer = spec.onSecondaryContainerDark,
            tertiary = Color(0xFFD6B48C),
            onTertiary = Color(0xFF2B2014),
            background = spec.darkBgGradient.first(),
            onBackground = DarkOnSurface,
            // 毛玻璃微透明卡片表面
            surface = spec.darkGlassBase.copy(alpha = clampedOpacity),
            onSurface = DarkOnSurface,
            surfaceVariant = spec.darkGlassBase.copy(alpha = (clampedOpacity - 0.14f).coerceIn(0.32f, 0.8f)),
            onSurfaceVariant = DarkOnSurfaceVariant,
            surfaceContainerLow = spec.darkGlassBase,
            surfaceContainerHigh = spec.darkGlassBase,
            outline = Color.White.copy(alpha = 0.16f),
            error = Color(0xFFD98B95),
            onError = Color(0xFF3A141A)
        )
    } else {
        lightColorScheme(
            primary = spec.primaryLight,
            onPrimary = Color.White,
            primaryContainer = spec.primaryContainerLight.copy(alpha = 0.82f),
            onPrimaryContainer = spec.onPrimaryContainerLight,
            secondary = spec.secondaryLight,
            onSecondary = Color.White,
            secondaryContainer = spec.secondaryContainerLight.copy(alpha = 0.82f),
            onSecondaryContainer = spec.onSecondaryContainerLight,
            tertiary = Color(0xFFC49A76),
            onTertiary = Color.White,
            background = spec.lightBgGradient.first(),
            onBackground = LightOnSurface,
            // 毛玻璃微透明白卡片表面（Apple / WakeUp 轻盈质感）
            surface = Color.White.copy(alpha = clampedOpacity),
            onSurface = LightOnSurface,
            surfaceVariant = Color.White.copy(alpha = (clampedOpacity - 0.18f).coerceIn(0.34f, 0.78f)),
            onSurfaceVariant = LightOnSurfaceVariant,
            surfaceContainerLow = Color(0xFFF6F4F1),
            surfaceContainerHigh = Color(0xFFFDFCFB),
            outline = Color.White.copy(alpha = 0.82f),
            error = Color(0xFFC2727D),
            onError = Color.White
        )
    }

    val tokens = GlassThemeTokens(
        spec = spec,
        isDark = useDark,
        blurDp = clampedBlur,
        cardOpacity = clampedOpacity,
        customWallpaperPath = customWallpaperPath,
        navBarColor = if (useDark) {
            spec.darkGlassBase.copy(alpha = (clampedOpacity + 0.08f).coerceAtMost(0.92f))
        } else {
            Color.White.copy(alpha = (clampedOpacity + 0.08f).coerceAtMost(0.92f))
        },
        navBarBorderColor = if (useDark) {
            Color.White.copy(alpha = 0.12f)
        } else {
            Color.White.copy(alpha = 0.85f)
        }
    )

    CompositionLocalProvider(LocalGlassTheme provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ChronoDayTypography,
            content = content
        )
    }
}
