package com.chronoday.app.ui.components

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MoonPhaseVisualsTest {

    @Test
    fun `synodic moon phase matches known lunar dates`() {
        // 2026-12-09 00:52 UTC is New Moon (phase ~0.0 / 1.0)
        val newMoon = computeMoonPhaseFractionAt(Instant.parse("2026-12-09T01:00:00Z"))
        assertTrue("Expected near new moon, got $newMoon", newMoon < 0.04f || newMoon > 0.96f)

        // 2026-12-17 05:43 UTC is First Quarter (phase ~0.25)
        val firstQuarter = computeMoonPhaseFractionAt(Instant.parse("2026-12-17T06:00:00Z"))
        assertTrue("Expected near first quarter, got $firstQuarter", firstQuarter in 0.22f..0.30f)

        // 2026-12-24 01:28 UTC is Full Moon (phase ~0.50)
        val fullMoon = computeMoonPhaseFractionAt(Instant.parse("2026-12-24T01:30:00Z"))
        assertTrue("Expected near full moon, got $fullMoon", fullMoon in 0.47f..0.53f)

        // 2026-12-30 19:00 UTC is Last Quarter (phase ~0.75)
        val lastQuarter = computeMoonPhaseFractionAt(Instant.parse("2026-12-30T19:00:00Z"))
        assertTrue("Expected near last quarter, got $lastQuarter", lastQuarter in 0.71f..0.78f)
    }

    @Test
    fun `moon phase advances smoothly day by day`() {
        val day1 = computeMoonPhaseFractionAt(Instant.parse("2026-12-12T12:00:00Z"))
        val day2 = computeMoonPhaseFractionAt(Instant.parse("2026-12-13T12:00:00Z"))
        val delta = day2 - day1
        // 1 / 29.53058867 ~= 0.03386
        assertTrue("Expected ~0.0339 daily advance, got $delta", delta in 0.033f..0.035f)
    }

    @Test
    fun `illumination and phase names match expected values`() {
        org.junit.Assert.assertEquals(0, computeMoonIlluminationPercent(0.0f))
        org.junit.Assert.assertEquals(50, computeMoonIlluminationPercent(0.25f))
        org.junit.Assert.assertEquals(100, computeMoonIlluminationPercent(0.5f))
        org.junit.Assert.assertEquals("新月", resolveChineseMoonPhaseName(0.01f))
        org.junit.Assert.assertEquals("上弦月", resolveChineseMoonPhaseName(0.25f))
        org.junit.Assert.assertEquals("满月", resolveChineseMoonPhaseName(0.50f))
        org.junit.Assert.assertEquals("下弦月", resolveChineseMoonPhaseName(0.75f))
    }

    @Test
    fun `hourly daytime check distinguishes day and night using sunrise and sunset`() {
        assertTrue(isHourlySlotDaytime("08:00", sunrise = "07:15", sunset = "17:20"))
        org.junit.Assert.assertFalse(isHourlySlotDaytime("05:00", sunrise = "07:15", sunset = "17:20"))
        org.junit.Assert.assertFalse(isHourlySlotDaytime("21:00", sunrise = "07:15", sunset = "17:20"))
        assertTrue(isHourlySlotDaytime("12:00", sunrise = null, sunset = null))
        org.junit.Assert.assertFalse(isHourlySlotDaytime("23:00", sunrise = null, sunset = null))
    }
}
