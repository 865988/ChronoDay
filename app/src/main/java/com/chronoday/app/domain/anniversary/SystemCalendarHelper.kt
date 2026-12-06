package com.chronoday.app.domain.anniversary

import android.content.Intent
import android.provider.CalendarContract
import com.chronoday.app.domain.model.AnniversaryComputed
import com.chronoday.app.domain.model.RepeatType
import java.time.ZoneId

/**
 * 将纪念日一键写入 Android 系统日历（通过 CalendarContract.Events.CONTENT_URI Intent），
 * 无需申请敏感日历读写权限，由系统原生「日历」托管日程与响铃提醒（不受后台查杀影响）。
 */
object SystemCalendarHelper {

    fun buildInsertCalendarEventIntent(computed: AnniversaryComputed): Intent {
        val anniv = computed.anniversary
        val targetDate = computed.effectiveDate
        val zone = ZoneId.systemDefault()
        // 全天事件按当天 09:00 ~ 10:00（便于系统日历默认开启准点提醒）
        val startMillis = targetDate.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val endMillis = targetDate.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

        val description = buildString {
            append("${anniv.category.label} · ${anniv.mode.label}")
            append("\n日期：${computed.dateDescription}")
            if (anniv.note.isNotBlank()) {
                append("\n备注：${anniv.note}")
            }
            append("\n（由「时光天气」添加）")
        }

        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, anniv.title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            putExtra(CalendarContract.Events.HAS_ALARM, 1)
            // 公历重复事件自动附带系统日历 RRULE（农历每年公历日期不同，单次写入最准确）
            if (!anniv.isLunar) {
                when (anniv.repeatType) {
                    RepeatType.YEARLY -> putExtra(CalendarContract.Events.RRULE, "FREQ=YEARLY")
                    RepeatType.MONTHLY -> putExtra(CalendarContract.Events.RRULE, "FREQ=MONTHLY")
                    RepeatType.NONE -> Unit
                }
            }
        }
    }
}
