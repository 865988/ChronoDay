package com.chronoday.app.domain.backup

import com.chronoday.app.domain.model.AlarmItem
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.NoteItem
import com.chronoday.app.domain.model.NoteTemplate
import com.chronoday.app.domain.model.SleepSchedule
import com.chronoday.app.domain.model.UserPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ChronoDayBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val anniversaries: List<Anniversary> = emptyList(),
    val cities: List<City> = emptyList(),
    val notes: List<NoteItem> = emptyList(),
    val customNoteTemplates: List<NoteTemplate> = emptyList(),
    val alarms: List<AlarmItem> = emptyList(),
    val sleepSchedule: SleepSchedule? = null,
    val preferences: UserPreferences? = null
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

enum class RestoreMode {
    MERGE,
    OVERWRITE
}

class BackupManager {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun exportToJson(
        anniversaries: List<Anniversary>,
        cities: List<City>,
        preferences: UserPreferences,
        includeApiKey: Boolean = false,
        notes: List<NoteItem> = emptyList(),
        customNoteTemplates: List<NoteTemplate> = emptyList(),
        alarms: List<AlarmItem> = emptyList(),
        sleepSchedule: SleepSchedule? = null
    ): String {
        val sanitizedPrefs = if (includeApiKey) {
            preferences
        } else {
            preferences.copy(qweatherApiKey = "")
        }
        val payload = ChronoDayBackupPayload(
            schemaVersion = ChronoDayBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAtEpochMs = System.currentTimeMillis(),
            anniversaries = anniversaries,
            cities = cities,
            notes = notes,
            customNoteTemplates = customNoteTemplates,
            alarms = alarms,
            sleepSchedule = sleepSchedule,
            preferences = sanitizedPrefs
        )
        return json.encodeToString(payload)
    }

    fun parseBackupJson(rawJson: String): Result<ChronoDayBackupPayload> {
        return runCatching {
            val payload = json.decodeFromString<ChronoDayBackupPayload>(rawJson)
            require(payload.schemaVersion == ChronoDayBackupPayload.CURRENT_SCHEMA_VERSION) {
                "不支持的备份文件版本: ${payload.schemaVersion}（当前需要 v${ChronoDayBackupPayload.CURRENT_SCHEMA_VERSION}）"
            }
            payload
        }
    }
}
