package com.chronoday.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
        val items = app.container.anniversaryRepository.getAllOnce()
        val featured = (items.firstOrNull { it.isPinned } ?: items.firstOrNull())?.let {
            app.container.anniversaryCalculator.compute(it, LocalDate.now())
        }

        provideContent {
            GlanceTheme {
                AnniversaryWidgetContent(context = context, featured = featured)
            }
        }
    }
}

@Composable
private fun AnniversaryWidgetContent(
    context: Context,
    featured: AnniversaryComputed?
) {
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_START_TAB, "anniversary")
    }
    val accentColor = featured?.let { Color(it.anniversary.colorHex) } ?: Color(0xFF2563EB)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(ColorProvider(accentColor))
            .clickable(actionStartActivity(openIntent))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (featured == null) {
            Text(
                text = "时光天气",
                style = TextStyle(
                    color = ColorProvider(Color.White.copy(alpha = 0.85f)),
                    fontSize = 12.sp
                )
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            Text(
                text = "点击添加纪念日",
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(
                text = "支持倒数日与毕业天数",
                style = TextStyle(
                    color = ColorProvider(Color.White.copy(alpha = 0.8f)),
                    fontSize = 11.sp
                )
            )
        } else {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = featured.anniversary.category.label,
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(
                        color = ColorProvider(Color.White.copy(alpha = 0.85f)),
                        fontSize = 11.sp
                    )
                )
                Text(
                    text = "↻",
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .cornerRadius(8.dp)
                        .background(ColorProvider(Color.White.copy(alpha = 0.2f)))
                        .clickable(androidx.glance.appwidget.action.actionRunCallback<RefreshWeatherWidgetAction>())
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(
                text = featured.anniversary.title,
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            Text(
                text = "${featured.prefixLabel} ${featured.primaryDisplayText}",
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(
                text = featured.milestoneHint ?: featured.dateDescription,
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(
                        if (featured.milestoneHint != null) Color(0xFFFEF08A) else Color.White.copy(alpha = 0.82f)
                    ),
                    fontSize = 11.sp
                )
            )
        }
    }
}

class AnniversaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AnniversaryWidget()
}
