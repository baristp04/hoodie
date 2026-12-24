package com.hoodie.app.ui.detail

import java.util.Date
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Tests of the opening hours and of converting event times between the server and the phone. */
class ScheduleFormatTest {

    private val originalZone = TimeZone.getDefault()

    @Before
    fun useTurkishTime() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Istanbul"))

    @After
    fun restoreZone() = TimeZone.setDefault(originalZone)

    @Test
    fun `local time is sent as UTC and read back unchanged`() {
        assertEquals("2026-12-30T18:00:00Z", localToServerTime("2026-12-30", "21:00"))
        // Three hours earlier is still the previous day in UTC.
        assertEquals("2026-12-31T22:30:00Z", localToServerTime("2027-01-01", "01:30"))
        assertEquals("2027-01-01" to "01:30", serverToLocalTime("2026-12-31T22:30:00Z"))
    }

    @Test
    fun `date is written once when the event ends on the same day`() {
        assertEquals("30 Aralık 2026, 21:00", eventTimeText("2026-12-30T18:00:00Z", null))
        assertEquals("30 Aralık 2026, 21:00–23:30", eventTimeText("2026-12-30T18:00:00Z", "2026-12-30T20:30:00Z"))
        assertEquals(
            "30 Aralık 2026, 21:00 – 31 Aralık 2026, 01:00",
            eventTimeText("2026-12-30T18:00:00Z", "2026-12-30T22:00:00Z"),
        )
    }

    @Test
    fun `place is open between its hours`() {
        assertFalse(isOpenAt("08:00", "23:00", "07:59"))
        assertTrue(isOpenAt("08:00", "23:00", "08:00"))
        assertFalse(isOpenAt("08:00", "23:00", "23:00"))
    }

    @Test
    fun `closing time after midnight belongs to the next day`() {
        assertTrue(isOpenAt("11:00", "01:00", "23:30"))
        assertTrue(isOpenAt("11:00", "01:00", "00:30"))
        assertFalse(isOpenAt("11:00", "01:00", "01:00"))
        assertTrue("equal times mean always open", isOpenAt("00:00", "00:00", "03:00"))
    }

    @Test
    fun `event without an end is over twelve hours after its start`() {
        val start = "2026-12-30T18:00:00Z"
        val startMillis = 1798653600000L
        val hour = 60 * 60 * 1000L
        assertFalse(isEventOver(start, null, Date(startMillis + 11 * hour)))
        assertTrue(isEventOver(start, null, Date(startMillis + 13 * hour)))
        assertTrue(isEventOver(start, "2026-12-30T20:00:00Z", Date(startMillis + 3 * hour)))
    }
}
