package com.chronoday.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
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
import com.chronoday.app.worker.WorkScheduler
import java.time.LocalDate

/**
 * 纪念日桌面小组件独立绑定存储：支持为桌面上多个纪念日小组件分别绑定不同纪念日。
 */
object AnniversaryWidgetBindings {
    private const val PREFS_NAME = "anniversary_widget_bindings"
    private const val KEY_PREFIX = "widget_"
    private const val KEY_PENDING_ID = "pending_anniversary_id"
    private const val KEY_PENDING_AT = "pending_anniversary_at"
    private const val PENDING_TTL_MS = 30_000L

    const val ACTION_PINNED_ANNIVERSARY = "com.chronoday.app.ACTION_PINNED_ANNIVERSARY"
    const val EXTRA_ANNIVERSARY_ID = "extra_anniversary_id"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun setPending(context: Context, anniversaryId: Long) {
        prefs(context).edit()
            .putLong(KEY_PENDING_ID, anniversaryId)
            .putLong(KEY_PENDING_AT, System.currentTimeMillis())
            .apply()
    }

    fun consumePendingIfFresh(context: Context): Long? {
        val p = prefs(context)
        val id = p.getLong(KEY_PENDING_ID, -1L)
        val ts = p.getLong(KEY_PENDING_AT, 0L)
        if (id <= 0L) return null
        if (System.currentTimeMillis() - ts > PENDING_TTL_MS) {
            p.edit().remove(KEY_PENDING_ID).remove(KEY_PENDING_AT).apply()
            return null
        }
        p.edit().remove(KEY_PENDING_ID).remove(KEY_PENDING_AT).apply()
        return id
    }

    fun bind(context: Context, appWidgetId: Int, anniversaryId: Long) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || anniversaryId <= 0L) return
        prefs(context).edit().putLong("$KEY_PREFIX$appWidgetId", anniversaryId).apply()
    }

    fun getBoundId(context: Context, appWidgetId: Int): Long? {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
        val id = prefs(context).getLong("$KEY_PREFIX$appWidgetId", -1L)
        return id.takeIf { it > 0L }
    }

    fun unbind(context: Context, appWidgetIds: IntArray) {
        val editor = prefs(context).edit()
        appWidgetIds.forEach { editor.remove("$KEY_PREFIX$it") }
        editor.apply()
    }

    /**
     * 一键将指定纪念日固定到手机桌面小组件。
     */
    fun requestPinForAnniversary(context: Context, anniversaryId: Long): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        setPending(context, anniversaryId)
        val provider = ComponentName(context, AnniversaryWidgetReceiver::class.java)
        val reqCode = ((System.currentTimeMillis() xor anniversaryId) and 0x7FFFFFFF).toInt()
        val callbackIntent = Intent(context, AnniversaryWidgetReceiver::class.java).apply {
            action = ACTION_PINNED_ANNIVERSARY
            putExtra(EXTRA_ANNIVERSARY_ID, anniversaryId)
        }
        val callback = PendingIntent.getBroadcast(
            context,
            reqCode,
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return runCatching {
            manager.requestPinAppWidget(provider, Bundle(), callback)
        }.getOrDefault(false)
    }
}

class AnniversaryWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as ChronoDayApplication
        val prefs = app.container.preferencesRepository.getPreferencesOnce()
        val palette = resolveWidgetThemePalette(context, prefs)
        val items = app.container.anniversaryRepository.getAllOnce()

        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

        var boundId = AnniversaryWidgetBindings.getBoundId(context, appWidgetId)
        if (boundId == null && appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val pending = AnniversaryWidgetBindings.consumePendingIfFresh(context)
            if (pending != null) {
                AnniversaryWidgetBindings.bind(context, appWidgetId, pending)
                boundId = pending
            }
        }

        val target = boundId?.let { targetId -> items.firstOrNull { it.id == targetId } }
            ?: items.firstOrNull { it.isPinned }
            ?: items.firstOrNull()

        val featured = target?.let {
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

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AnniversaryWidgetBindings.ACTION_PINNED_ANNIVERSARY) {
            val appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            val anniversaryId = intent.getLongExtra(AnniversaryWidgetBindings.EXTRA_ANNIVERSARY_ID, -1L)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && anniversaryId > 0L) {
                AnniversaryWidgetBindings.bind(context, appWidgetId, anniversaryId)
                WorkScheduler.triggerImmediateWidgetRefresh(context)
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        AnniversaryWidgetBindings.unbind(context, appWidgetIds)
        super.onDeleted(context, appWidgetIds)
    }
}
