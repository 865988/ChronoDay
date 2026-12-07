package com.chronoday.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.MainActivity
import com.chronoday.app.domain.model.AnniversaryComputed
import java.time.LocalDate

class AnniversaryWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as ChronoDayApplication
        val prefs = app.container.preferencesRepository.getPreferencesOnce()
        val palette = resolveWidgetThemePalette(context, prefs)
        val items = app.container.anniversaryRepository.getAllOnce()
        val featured = (items.firstOrNull { it.isPinned } ?: items.firstOrNull())?.let {
            app.container.anniversaryCalculator.compute(it, LocalDate.now())
        }

        provideContent {
            GlanceTheme {
                AnniversaryWidgetContent(
                    context = context,
                    featured = featured,
                    palette = palette
                )
            }
        }
    }
}

@Composable
private fun AnniversaryWidgetContent(
    context: Context,
    featured: AnniversaryComputed?,
    palette: WidgetThemePalette
) {
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_START_TAB, "anniversary")
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(ColorProvider(palette.cardBackground))
            .clickable(actionStartActivity(openIntent))
            .padding(14.dp)
    ) {
        if (featured == null) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "纪念日",
                    style = TextStyle(
                        color = ColorProvider(palette.accentPillText),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = GlanceModifier
                        .cornerRadius(8.dp)
                        .background(ColorProvider(palette.accentPillBg))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "+",
                    style = TextStyle(
                        color = ColorProvider(palette.accent),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .cornerRadius(14.dp)
                        .background(ColorProvider(palette.subtlePillBg))
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                )
                Spacer(modifier = GlanceModifier.height(8.dp))
                Text(
                    text = "添加纪念日",
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = "倒数日与重要日子",
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 10.sp
                    )
                )
            }
        } else {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = featured.anniversary.category.label,
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(palette.accentPillText),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = GlanceModifier
                        .cornerRadius(8.dp)
                        .background(ColorProvider(palette.accentPillBg))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                Text(
                    text = "↻",
                    style = TextStyle(
                        color = ColorProvider(palette.accent),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .cornerRadius(8.dp)
                        .background(ColorProvider(palette.subtlePillBg))
                        .clickable(actionRunCallback<RefreshWeatherWidgetAction>())
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = featured.anniversary.title,
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = featured.primaryDisplayText,
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(palette.accent),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Text(
                text = featured.milestoneHint ?: "${featured.prefixLabel} · ${featured.dateDescription}",
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(palette.textSecondary),
                    fontSize = 10.sp
                ),
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .cornerRadius(9.dp)
                    .background(ColorProvider(palette.subtlePillBg))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

class AnniversaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AnniversaryWidget()
}
