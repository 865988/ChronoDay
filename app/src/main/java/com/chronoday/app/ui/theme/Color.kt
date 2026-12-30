package com.chronoday.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.chronoday.app.domain.model.AppThemePreset

/**
 * 柔和莫兰迪 + 马卡龙色卡定义：每套精选主题均包含浅色/深色低饱和色阶与弥散氛围画布。
 */
data class MorandiThemeSpec(
    val preset: AppThemePreset,
    val primaryLight: Color,
    val primaryContainerLight: Color,
    val onPrimaryContainerLight: Color,
    val secondaryLight: Color,
    val secondaryContainerLight: Color,
    val onSecondaryContainerLight: Color,
    val lightBgGradient: List<Color>,
    val lightOrbA: Color,
    val lightOrbB: Color,
    val primaryDark: Color,
    val primaryContainerDark: Color,
    val onPrimaryContainerDark: Color,
    val secondaryDark: Color,
    val secondaryContainerDark: Color,
    val onSecondaryContainerDark: Color,
    val darkBgGradient: List<Color>,
    val darkOrbA: Color,
    val darkOrbB: Color,
    val darkGlassBase: Color,
    val swatchA: Color,
    val swatchB: Color
)

object MorandiPalettes {

    val MIST_BLUE = MorandiThemeSpec(
        preset = AppThemePreset.MIST_BLUE,
        primaryLight = Color(0xFF5E819D),
        primaryContainerLight = Color(0xFFDCE7F0),
        onPrimaryContainerLight = Color(0xFF284257),
        secondaryLight = Color(0xFF7B9A92),
        secondaryContainerLight = Color(0xFFDFECE8),
        onSecondaryContainerLight = Color(0xFF2B4640),
        lightBgGradient = listOf(Color(0xFFEAF0F6), Color(0xFFE4ECF4), Color(0xFFF3EFEA)),
        lightOrbA = Color(0xFFB7CDE0),
        lightOrbB = Color(0xFFD9C7C2),
        primaryDark = Color(0xFF93B7D4),
        primaryContainerDark = Color(0xFF2B4256),
        onPrimaryContainerDark = Color(0xFFDDEBF6),
        secondaryDark = Color(0xFF9BC0B7),
        secondaryContainerDark = Color(0xFF28433D),
        onSecondaryContainerDark = Color(0xFFDDF0EB),
        darkBgGradient = listOf(Color(0xFF131922), Color(0xFF1A2431), Color(0xFF1F212B)),
        darkOrbA = Color(0xFF314C66),
        darkOrbB = Color(0xFF433847),
        darkGlassBase = Color(0xFF1C2634),
        swatchA = Color(0xFF6B8BA4),
        swatchB = Color(0xFFCBDCE8)
    )

    val SAGE_GREEN = MorandiThemeSpec(
        preset = AppThemePreset.SAGE_GREEN,
        primaryLight = Color(0xFF648773),
        primaryContainerLight = Color(0xFFDCEDE3),
        onPrimaryContainerLight = Color(0xFF254233),
        secondaryLight = Color(0xFF8E9B7C),
        secondaryContainerLight = Color(0xFFE9EEDF),
        onSecondaryContainerLight = Color(0xFF39432B),
        lightBgGradient = listOf(Color(0xFFECF3EE), Color(0xFFE7EFE9), Color(0xFFF5F3EC)),
        lightOrbA = Color(0xFFBDD6C5),
        lightOrbB = Color(0xFFDFD8C5),
        primaryDark = Color(0xFF94BA9F),
        primaryContainerDark = Color(0xFF264032),
        onPrimaryContainerDark = Color(0xFFDDF0E4),
        secondaryDark = Color(0xFFB2C09E),
        secondaryContainerDark = Color(0xFF36402B),
        onSecondaryContainerDark = Color(0xFFEAF0E0),
        darkBgGradient = listOf(Color(0xFF111A16), Color(0xFF192620), Color(0xFF1E241E)),
        darkOrbA = Color(0xFF2E4D3E),
        darkOrbB = Color(0xFF424735),
        darkGlassBase = Color(0xFF1A2821),
        swatchA = Color(0xFF6E8F7B),
        swatchB = Color(0xFFCDE0D4)
    )

    val BLUSH_ROSE = MorandiThemeSpec(
        preset = AppThemePreset.BLUSH_ROSE,
        primaryLight = Color(0xFFB27583),
        primaryContainerLight = Color(0xFFF3DFE4),
        onPrimaryContainerLight = Color(0xFF562C37),
        secondaryLight = Color(0xFFA98B7C),
        secondaryContainerLight = Color(0xFFF0E4DD),
        onSecondaryContainerLight = Color(0xFF4D392E),
        lightBgGradient = listOf(Color(0xFFF7EEF0), Color(0xFFF4E8EC), Color(0xFFF7F1EA)),
        lightOrbA = Color(0xFFE5C2CB),
        lightOrbB = Color(0xFFE8D3C2),
        primaryDark = Color(0xFFD9A3B0),
        primaryContainerDark = Color(0xFF4E2D36),
        onPrimaryContainerDark = Color(0xFFF6E2E7),
        secondaryDark = Color(0xFFCFB3A5),
        secondaryContainerDark = Color(0xFF46362E),
        onSecondaryContainerDark = Color(0xFFF2E6DF),
        darkBgGradient = listOf(Color(0xFF1C1418), Color(0xFF281D22), Color(0xFF261F1E)),
        darkOrbA = Color(0xFF593540),
        darkOrbB = Color(0xFF523E35),
        darkGlassBase = Color(0xFF281D22),
        swatchA = Color(0xFFB87D8A),
        swatchB = Color(0xFFEDD2D9)
    )

    val LAVENDER_MIST = MorandiThemeSpec(
        preset = AppThemePreset.LAVENDER_MIST,
        primaryLight = Color(0xFF8175A1),
        primaryContainerLight = Color(0xFFE7E2F3),
        onPrimaryContainerLight = Color(0xFF382F52),
        secondaryLight = Color(0xFF9C829B),
        secondaryContainerLight = Color(0xFFEEE4EE),
        onSecondaryContainerLight = Color(0xFF473346),
        lightBgGradient = listOf(Color(0xFFF1EEF8), Color(0xFFEBE6F4), Color(0xFFF6EFF4)),
        lightOrbA = Color(0xFFCEC5E4),
        lightOrbB = Color(0xFFDFC7DA),
        primaryDark = Color(0xFFB3A7D4),
        primaryContainerDark = Color(0xFF352F4B),
        onPrimaryContainerDark = Color(0xFFEBE6F7),
        secondaryDark = Color(0xFFC6AEC5),
        secondaryContainerDark = Color(0xFF433343),
        onSecondaryContainerDark = Color(0xFFF1E7F0),
        darkBgGradient = listOf(Color(0xFF151320), Color(0xFF201C2E), Color(0xFF241D2A)),
        darkOrbA = Color(0xFF3F365E),
        darkOrbB = Color(0xFF4F384E),
        darkGlassBase = Color(0xFF211D30),
        swatchA = Color(0xFF8B7FA8),
        swatchB = Color(0xFFDBD4EC)
    )

    val OAT_MILK = MorandiThemeSpec(
        preset = AppThemePreset.OAT_MILK,
        primaryLight = Color(0xFF9A7D65),
        primaryContainerLight = Color(0xFFEFE5DC),
        onPrimaryContainerLight = Color(0xFF4A3727),
        secondaryLight = Color(0xFF8A917D),
        secondaryContainerLight = Color(0xFFE8ECE2),
        onSecondaryContainerLight = Color(0xFF3A4031),
        lightBgGradient = listOf(Color(0xFFF7F2EC), Color(0xFFF2EAE0), Color(0xFFF6F4EE)),
        lightOrbA = Color(0xFFE0CEBC),
        lightOrbB = Color(0xFFD5D9C8),
        primaryDark = Color(0xFFCBB19A),
        primaryContainerDark = Color(0xFF443529),
        onPrimaryContainerDark = Color(0xFFF3EAE1),
        secondaryDark = Color(0xFFB3BAA6),
        secondaryContainerDark = Color(0xFF373D2F),
        onSecondaryContainerDark = Color(0xFFECEFE6),
        darkBgGradient = listOf(Color(0xFF1A1613), Color(0xFF25201B), Color(0xFF21201C)),
        darkOrbA = Color(0xFF524031),
        darkOrbB = Color(0xFF3E4535),
        darkGlassBase = Color(0xFF26201B),
        swatchA = Color(0xFF9E826C),
        swatchB = Color(0xFFE9DDD1)
    )

    val SEA_SALT = MorandiThemeSpec(
        preset = AppThemePreset.SEA_SALT,
        primaryLight = Color(0xFF5B8C94),
        primaryContainerLight = Color(0xFFD9ECEF),
        onPrimaryContainerLight = Color(0xFF204248),
        secondaryLight = Color(0xFF7B94A6),
        secondaryContainerLight = Color(0xFFE0EAF1),
        onSecondaryContainerLight = Color(0xFF2C3F4D),
        lightBgGradient = listOf(Color(0xFFECF4F5), Color(0xFFE5EFF1), Color(0xFFF2F3F0)),
        lightOrbA = Color(0xFFB7D7DC),
        lightOrbB = Color(0xFFC8D7E4),
        primaryDark = Color(0xFF8CC0C8),
        primaryContainerDark = Color(0xFF224046),
        onPrimaryContainerDark = Color(0xFFDCEFF2),
        secondaryDark = Color(0xFFA2BDD0),
        secondaryContainerDark = Color(0xFF2A3E4C),
        onSecondaryContainerDark = Color(0xFFE2EDF4),
        darkBgGradient = listOf(Color(0xFF10191C), Color(0xFF172429), Color(0xFF1A2229)),
        darkOrbA = Color(0xFF284B52),
        darkOrbB = Color(0xFF304354),
        darkGlassBase = Color(0xFF18252A),
        swatchA = Color(0xFF62929A),
        swatchB = Color(0xFFCAE2E6)
    )

    val AURORA_NIGHT = MorandiThemeSpec(
        preset = AppThemePreset.AURORA_NIGHT,
        primaryLight = Color(0xFF3E7B8C),
        primaryContainerLight = Color(0xFFD4EEF4),
        onPrimaryContainerLight = Color(0xFF143844),
        secondaryLight = Color(0xFF6B6CA8),
        secondaryContainerLight = Color(0xFFE3E2F6),
        onSecondaryContainerLight = Color(0xFF282854),
        lightBgGradient = listOf(Color(0xFFEAF4F7), Color(0xFFE6EEF6), Color(0xFFEEEAF7)),
        lightOrbA = Color(0xFF9EDAE0),
        lightOrbB = Color(0xFFB9B8EA),
        primaryDark = Color(0xFF6AD5C8),
        primaryContainerDark = Color(0xFF163D44),
        onPrimaryContainerDark = Color(0xFFD6F7F2),
        secondaryDark = Color(0xFF9E9BE8),
        secondaryContainerDark = Color(0xFF282750),
        onSecondaryContainerDark = Color(0xFFE7E6FA),
        darkBgGradient = listOf(Color(0xFF0A101E), Color(0xFF0F1B2E), Color(0xFF14152A)),
        darkOrbA = Color(0xFF16697A),
        darkOrbB = Color(0xFF473780),
        darkGlassBase = Color(0xFF132036),
        swatchA = Color(0xFF3B9D9C),
        swatchB = Color(0xFF1D2C56)
    )

    val SUNSET_GLOW = MorandiThemeSpec(
        preset = AppThemePreset.SUNSET_GLOW,
        primaryLight = Color(0xFFB86B52),
        primaryContainerLight = Color(0xFFF6E0D6),
        onPrimaryContainerLight = Color(0xFF532618),
        secondaryLight = Color(0xFF8C6B8E),
        secondaryContainerLight = Color(0xFFEDE1EE),
        onSecondaryContainerLight = Color(0xFF412A42),
        lightBgGradient = listOf(Color(0xFFFAF0EB), Color(0xFFF6E6DF), Color(0xFFF2E7F0)),
        lightOrbA = Color(0xFFF2B89B),
        lightOrbB = Color(0xFFD3B4D8),
        primaryDark = Color(0xFFE8A487),
        primaryContainerDark = Color(0xFF4D2B22),
        onPrimaryContainerDark = Color(0xFFFAE5DC),
        secondaryDark = Color(0xFFC5A3C9),
        secondaryContainerDark = Color(0xFF3E2942),
        onSecondaryContainerDark = Color(0xFFF2E5F4),
        darkBgGradient = listOf(Color(0xFF19121B), Color(0xFF261922), Color(0xFF231817)),
        darkOrbA = Color(0xFF7D3E30),
        darkOrbB = Color(0xFF52305A),
        darkGlassBase = Color(0xFF291C22),
        swatchA = Color(0xFFD48367),
        swatchB = Color(0xFF5B3B5E)
    )

    val OBSIDIAN_MINIMAL = MorandiThemeSpec(
        preset = AppThemePreset.OBSIDIAN_MINIMAL,
        primaryLight = Color(0xFF4B5563),
        primaryContainerLight = Color(0xFFE5E7EB),
        onPrimaryContainerLight = Color(0xFF1F2937),
        secondaryLight = Color(0xFF6B7280),
        secondaryContainerLight = Color(0xFFECEEF1),
        onSecondaryContainerLight = Color(0xFF374151),
        lightBgGradient = listOf(Color(0xFFF4F5F7), Color(0xFFECEEF1), Color(0xFFF3F4F6)),
        lightOrbA = Color(0xFFD4D8DF),
        lightOrbB = Color(0xFFDFE2E7),
        primaryDark = Color(0xFFD1D5DB),
        primaryContainerDark = Color(0xFF262A30),
        onPrimaryContainerDark = Color(0xFFF3F4F6),
        secondaryDark = Color(0xFF9CA3AF),
        secondaryContainerDark = Color(0xFF1F2329),
        onSecondaryContainerDark = Color(0xFFE5E7EB),
        darkBgGradient = listOf(Color(0xFF08090C), Color(0xFF0E1015), Color(0xFF0A0B0F)),
        darkOrbA = Color(0xFF252A34),
        darkOrbB = Color(0xFF1C2028),
        darkGlassBase = Color(0xFF14171D),
        swatchA = Color(0xFF2B303A),
        swatchB = Color(0xFF9CA3AF)
    )

    val MOUNTAIN_INK = MorandiThemeSpec(
        preset = AppThemePreset.MOUNTAIN_INK,
        primaryLight = Color(0xFF4F6D6E),
        primaryContainerLight = Color(0xFFDCE7E7),
        onPrimaryContainerLight = Color(0xFF1E3637),
        secondaryLight = Color(0xFF687A88),
        secondaryContainerLight = Color(0xFFE1E8EE),
        onSecondaryContainerLight = Color(0xFF263541),
        lightBgGradient = listOf(Color(0xFFEDF2F1), Color(0xFFE5ECEB), Color(0xFFECEFF2)),
        lightOrbA = Color(0xFFB9CED0),
        lightOrbB = Color(0xFFC5D0DA),
        primaryDark = Color(0xFF8EB6B7),
        primaryContainerDark = Color(0xFF203638),
        onPrimaryContainerDark = Color(0xFFDDECEC),
        secondaryDark = Color(0xFFA0B4C4),
        secondaryContainerDark = Color(0xFF263541),
        onSecondaryContainerDark = Color(0xFFE2EBF2),
        darkBgGradient = listOf(Color(0xFF0F1617), Color(0xFF152022), Color(0xFF141B21)),
        darkOrbA = Color(0xFF284649),
        darkOrbB = Color(0xFF2A3B4A),
        darkGlassBase = Color(0xFF172325),
        swatchA = Color(0xFF4F6D6E),
        swatchB = Color(0xFFC5D5D5)
    )

    fun of(preset: AppThemePreset): MorandiThemeSpec = when (preset) {
        AppThemePreset.MIST_BLUE -> MIST_BLUE
        AppThemePreset.SAGE_GREEN -> SAGE_GREEN
        AppThemePreset.BLUSH_ROSE -> BLUSH_ROSE
        AppThemePreset.LAVENDER_MIST -> LAVENDER_MIST
        AppThemePreset.OAT_MILK -> OAT_MILK
        AppThemePreset.SEA_SALT -> SEA_SALT
        AppThemePreset.AURORA_NIGHT -> AURORA_NIGHT
        AppThemePreset.SUNSET_GLOW -> SUNSET_GLOW
        AppThemePreset.OBSIDIAN_MINIMAL -> OBSIDIAN_MINIMAL
        AppThemePreset.MOUNTAIN_INK -> MOUNTAIN_INK
    }
}

// 柔和莫兰迪文本色阶
val LightOnSurface = Color(0xFF252D38)
val LightOnSurfaceVariant = Color(0xFF636E7B)
val DarkOnSurface = Color(0xFFECEFF4)
val DarkOnSurfaceVariant = Color(0xFFA0AABB)

// 日历柔和莫兰迪角标色
val HolidayRestColor = Color(0xFF5D9B7E)
val HolidayWorkColor = Color(0xFFC47A7A)
val WeekendTextColor = Color(0xFFC27B82)

// 纪念日柔和莫兰迪预设色板（默认首位淡蓝色）
val AnniversaryColorPresets: List<Long> = listOf(
    0xFF6C9EA6, // 海盐淡蓝（默认首位）
    0xFF6B8BA4, // 雾霭蓝
    0xFFC48B9F, // 干枯玫瑰
    0xFFC49A76, // 燕麦焦糖
    0xFF7A9E87, // 鼠尾草绿
    0xFF9A8EB8, // 丁香紫
    0xFFD19477, // 落日杏
    0xFF7E8794  // 暖岩灰
)

// 记事本柔和莫兰迪预设色板（默认首位燕麦暖黄，按暖→粉→紫→蓝→绿→灰顺滑色相排列）
val NoteColorPresets: List<Long> = listOf(
    0xFFC49A76, // 燕麦暖黄（默认首位）
    0xFFD19477, // 落日杏
    0xFFC48B9F, // 干枯玫瑰
    0xFF9A8EB8, // 丁香紫
    0xFF6B8BA4, // 雾霭蓝
    0xFF6C9EA6, // 海盐淡蓝
    0xFF7A9E87, // 鼠尾草绿
    0xFF7E8794  // 暖岩灰
)
