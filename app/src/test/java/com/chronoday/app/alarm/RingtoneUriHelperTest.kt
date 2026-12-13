package com.chronoday.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RingtoneUriHelperTest {

    @Test
    fun parseUntrimmedUri_returnsBaseWithNoTrim() {
        val raw = "content://com.android.providers.media.documents/document/audio%3A123"
        val parsed = RingtoneUriHelper.parse(raw)
        assertEquals(raw, parsed.baseUri)
        assertFalse(parsed.hasTrim)
        assertNull(parsed.startMs)
        assertNull(parsed.endMs)
    }

    @Test
    fun encodeAndParseTrimmedUri_roundTripsExactRange() {
        val base = "content://com.android.providers.media.documents/document/audio%3A456"
        val encoded = RingtoneUriHelper.encode(base, 30_000L, 60_000L)
        val parsed = RingtoneUriHelper.parse(encoded)
        assertEquals(base, parsed.baseUri)
        assertTrue(parsed.hasTrim)
        assertEquals(30_000L, parsed.startMs)
        assertEquals(60_000L, parsed.endMs)
        assertEquals("00:30", RingtoneUriHelper.formatMmSs(30_000L))
        assertEquals("01:00", RingtoneUriHelper.formatMmSs(60_000L))
    }
}
