package com.chronoday.app.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class NoteChecklistItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isChecked: Boolean = false
)

@Serializable
enum class NoteReminderType(val label: String) {
    NONE("不提醒"),
    DAILY("每日提醒"),
    ONCE("指定日期")
}

@Serializable
data class NoteReminderTime(
    val hour: Int,
    val minute: Int
) : Comparable<NoteReminderTime> {
    fun formatted(): String =
        "${hour.coerceIn(0, 23).toString().padStart(2, '0')}:${minute.coerceIn(0, 59).toString().padStart(2, '0')}"

    override fun compareTo(other: NoteReminderTime): Int =
        (hour * 60 + minute).compareTo(other.hour * 60 + other.minute)
}

@Serializable
data class NoteItem(
    val id: Long = 0L,
    val title: String,
    val content: String = "",
    val checklist: List<NoteChecklistItem> = emptyList(),
    val category: String = "随记",
    val templateId: String = "blank",
    val colorHex: Long = 0xFF6B8BA4,
    val isPinned: Boolean = false,
    val reminderType: NoteReminderType = NoteReminderType.NONE,
    val reminderTimes: List<NoteReminderTime> = emptyList(),
    val reminderDateEpochDay: Long? = null,
    val sortOrder: Int = 0,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Serializable
data class NoteTemplate(
    val id: String,
    val name: String,
    val category: String,
    val iconKey: String,
    val colorHex: Long,
    val defaultTitle: String,
    val defaultContent: String,
    val defaultChecklist: List<String> = emptyList(),
    val defaultReminderType: NoteReminderType = NoteReminderType.NONE,
    val defaultReminderTimes: List<NoteReminderTime> = emptyList(),
    val isBuiltIn: Boolean = true
) {
    fun toNewNote(): NoteItem {
        val now = System.currentTimeMillis()
        return NoteItem(
            title = defaultTitle,
            content = defaultContent,
            checklist = defaultChecklist.map { NoteChecklistItem(text = it) },
            category = category,
            templateId = id,
            colorHex = colorHex,
            reminderType = defaultReminderType,
            reminderTimes = defaultReminderTimes.sorted(),
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
    }
}

object BuiltInNoteTemplates {
    val all: List<NoteTemplate> = listOf(
        NoteTemplate(
            id = "medicine",
            name = "吃药打卡",
            category = "用药",
            iconKey = "medication",
            colorHex = 0xFFC48B9F, // 干枯玫瑰粉
            defaultTitle = "每日用药记录",
            defaultContent = "剂量与注意事项：\n• 饭后半小时温水送服\n• 忌辛辣/饮酒",
            defaultChecklist = listOf(
                "早上（饭后）服药",
                "中午（饭后）服药",
                "晚上（饭后）服药"
            ),
            defaultReminderType = NoteReminderType.DAILY,
            defaultReminderTimes = listOf(
                NoteReminderTime(8, 30),
                NoteReminderTime(13, 0),
                NoteReminderTime(18, 30)
            )
        ),
        NoteTemplate(
            id = "travel",
            name = "旅游攻略",
            category = "旅游",
            iconKey = "flight",
            colorHex = 0xFF6B8BA4, // 雾霭蓝
            defaultTitle = "出行计划与行李清单",
            defaultContent = "目的地：\n出发/返程车次或航班：\n酒店地址与入住时间：",
            defaultChecklist = listOf(
                "身份证 / 护照 / 车票",
                "手机充电器 & 充电宝",
                "换洗衣物与洗漱用品",
                "常备药（感冒/肠胃/创可贴）",
                "雨伞 / 防晒用品"
            ),
            defaultReminderType = NoteReminderType.ONCE,
            defaultReminderTimes = listOf(NoteReminderTime(8, 0))
        ),
        NoteTemplate(
            id = "shopping",
            name = "购物囤货",
            category = "购物",
            iconKey = "shopping",
            colorHex = 0xFFC49A76, // 燕麦焦糖
            defaultTitle = "日常采买清单",
            defaultContent = "预算备注：",
            defaultChecklist = listOf(
                "牛奶 / 鸡蛋 / 水果",
                "纸巾 / 洗衣液",
                "零食 / 饮品"
            )
        ),
        NoteTemplate(
            id = "daily_todo",
            name = "每日待办",
            category = "待办",
            iconKey = "checklist",
            colorHex = 0xFF9A8EB8, // 丁香紫
            defaultTitle = "今日重点与灵感",
            defaultContent = "随手记：",
            defaultChecklist = listOf(
                "今天最重要的 1 件事",
                "需要回复的消息 / 邮件",
                "复盘与整理"
            )
        ),
        NoteTemplate(
            id = "bills",
            name = "账单缴费",
            category = "账单",
            iconKey = "receipt",
            colorHex = 0xFFD19477, // 落日杏
            defaultTitle = "本月账单与续费备忘",
            defaultContent = "还款日 / 自动扣款备注：",
            defaultChecklist = listOf(
                "水电燃气费",
                "房租 / 物业 / 宽带费",
                "信用卡账单还款",
                "会员自动续费检查"
            ),
            defaultReminderType = NoteReminderType.ONCE,
            defaultReminderTimes = listOf(NoteReminderTime(10, 0))
        ),
        NoteTemplate(
            id = "health",
            name = "运动健康",
            category = "健康",
            iconKey = "fitness",
            colorHex = 0xFF7A9E87, // 鼠尾草绿
            defaultTitle = "每日健康打卡",
            defaultContent = "今日体重 / 运动时长备注：",
            defaultChecklist = listOf(
                "喝够 8 杯水",
                "有氧运动 / 散步 30 分钟",
                "肩颈拉伸放松",
                "23:30 前入睡"
            ),
            defaultReminderType = NoteReminderType.DAILY,
            defaultReminderTimes = listOf(NoteReminderTime(20, 0))
        )
    )

    val categories: List<String> = listOf("全部", "置顶", "用药", "旅游", "购物", "待办", "账单", "健康", "随记")
}
