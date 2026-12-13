package com.chronoday.app.alarm

/**
 * 解析与封装本地闹钟铃声的可选截取区间（startMs ~ endMs）：
 * 使用 URI 尾部自定义标记 `#chronoday_trim=startMs,endMs` 存储，无需修改数据库表结构，
 * 兼容 Room、Intent、稍后提醒与 JSON 备份恢复。
 */
data class ParsedRingtoneUri(
    val baseUri: String,
    val startMs: Long? = null,
    val endMs: Long? = null
) {
    val hasTrim: Boolean
        get() = startMs != null && endMs != null && startMs >= 0L && endMs > startMs + 500L
}

object RingtoneUriHelper {
    private const val TRIM_MARKER = "#chronoday_trim="

    fun parse(raw: String): ParsedRingtoneUri {
        val trimmed = raw.trim()
        val idx = trimmed.indexOf(TRIM_MARKER)
        if (idx < 0) return ParsedRingtoneUri(baseUri = trimmed)
        val base = trimmed.substring(0, idx)
        val rangePart = trimmed.substring(idx + TRIM_MARKER.length)
        val parts = rangePart.split(",")
        val start = parts.getOrNull(0)?.toLongOrNull()
        val end = parts.getOrNull(1)?.toLongOrNull()
        return if (start != null && end != null && start >= 0L && end > start + 500L) {
            ParsedRingtoneUri(baseUri = base, startMs = start, endMs = end)
        } else {
            ParsedRingtoneUri(baseUri = base)
        }
    }

    fun encode(baseUri: String, startMs: Long?, endMs: Long?): String {
        val cleanBase = parse(baseUri).baseUri
        if (startMs == null || endMs == null || startMs < 0L || endMs <= startMs + 500L) {
            return cleanBase
        }
        return "$cleanBase$TRIM_MARKER$startMs,$endMs"
    }

    fun formatMmSs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return "%02d:%02d".format(m, s)
    }
}
