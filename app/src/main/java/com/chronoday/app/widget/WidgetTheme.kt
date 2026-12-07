package com.chronoday.app.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import com.chronoday.app.domain.model.ThemeMode
import com.chronoday.app.domain.model.UserPreferences
import com.chronoday.app.ui.theme.MorandiPalettes

/**
 * 桌面小组件莫兰迪毛玻璃色卡：与 App 内部主题配色、明暗模式与卡片透明度实时同步。
 */
data class WidgetThemePalette(
    val isDark: Boolean,
    val cardBackground: Color,
    val accent: Color,
    val accentPillBg: Color,
    val accentPillText: Color,
    val subtlePillBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val dividerColor: Color
)

fun resolveWidgetThemePalette(context: Context, prefs: UserPreferences): WidgetThemePalette {
    val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val isDark = when (prefs.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val spec = MorandiPalettes.of(prefs.themePreset)
    val bgAlpha = (prefs.glassCardOpacity + 0.14f).coerceIn(0.78f, 0.95f)

    return if (isDark) {
        WidgetThemePalette(
            isDark = true,
            cardBackground = spec.darkGlassBase.copy(alpha = bgAlpha),
            accent = spec.primaryDark,
            accentPillBg = spec.primaryContainerDark.copy(alpha = 0.88f),
            accentPillText = spec.onPrimaryContainerDark,
            subtlePillBg = Color.White.copy(alpha = 0.11f),
            textPrimary = Color(0xFFF1F5F9),
            textSecondary = Color(0xFF9FB0C2),
            dividerColor = Color.White.copy(alpha = 0.10f)
        )
    } else {
        WidgetThemePalette(
            isDark = false,
            cardBackground = spec.lightBgGradient.first().copy(alpha = bgAlpha),
            accent = spec.primaryLight,
            accentPillBg = spec.primaryContainerLight.copy(alpha = 0.92f),
            accentPillText = spec.onPrimaryContainerLight,
            subtlePillBg = Color.White.copy(alpha = 0.68f),
            textPrimary = Color(0xFF1E293B),
            textSecondary = Color(0xFF5A6B7C),
            dividerColor = spec.primaryLight.copy(alpha = 0.14f)
        )
    }
}
