package com.chronoday.app.domain.backup

import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.AnniversaryMode
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.ThemeMode
import com.chronoday.app.domain.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {

    private val manager = BackupManager()

    @Test
    fun `export and parse round-trip preserves data and strips api key by default`() {
        val anniversaries = listOf(
            Anniversary(id = 1, title = "毕业纪念", targetDateIso = "2023-06-20", mode = AnniversaryMode.COUNTUP)
        )
        val cities = listOf(
            City(id = 1, name = "杭州", latitude = 30.27, longitude = 120.15, isDefault = true)
        )
        val prefs = UserPreferences(
            themeMode = ThemeMode.DARK,
            qweatherApiKey = "secret-key-123",
            reminderHour = 8
        )

        val json = manager.exportToJson(anniversaries, cities, prefs, includeApiKey = false)
        val parsed = manager.parseBackupJson(json)

        assertTrue(parsed.isSuccess)
        val payload = parsed.getOrThrow()
        assertEquals(1, payload.anniversaries.size)
        assertEquals("毕业纪念", payload.anniversaries.first().title)
        assertEquals("杭州", payload.cities.first().name)
        assertEquals(ThemeMode.DARK, payload.preferences?.themeMode)
        assertEquals("", payload.preferences?.qweatherApiKey)
    }

    @Test
    fun `parseBackupJson fails cleanly on malformed json`() {
        val result = manager.parseBackupJson("{ invalid json")
        assertTrue(result.isFailure)
    }

    @Test
    fun `parseBackupJson rejects legacy v1 backup schema`() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAtEpochMs": 1700000000000,
              "anniversaries": [],
              "cities": []
            }
        """.trimIndent()
        val parsed = manager.parseBackupJson(legacyJson)
        assertTrue(parsed.isFailure)
    }
}
