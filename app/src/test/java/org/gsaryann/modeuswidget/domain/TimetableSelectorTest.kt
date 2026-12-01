package org.gsaryann.modeuswidget.domain

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimetableSelectorTest {
    private fun event(id: String, start: String, end: String) = TimetableEvent(
        id = id,
        title = id,
        startsAt = Instant.parse(start),
        endsAt = Instant.parse(end),
        room = null,
        teacher = null
    )

    @Test fun emptyScheduleReturnsNull() {
        assertNull(TimetableSelector.currentOrNext(emptyList(), Instant.parse("2026-12-01T08:00:00Z")))
    }

    @Test fun returnsNextUpcomingEvent() {
        val next = event("next", "2026-12-01T09:00:00Z", "2026-12-01T10:00:00Z")
        val later = event("later", "2026-12-01T11:00:00Z", "2026-12-01T12:00:00Z")
        assertEquals("next", TimetableSelector.currentOrNext(listOf(later, next), Instant.parse("2026-12-01T08:00:00Z"))?.id)
    }

    @Test fun eventInProgressIsCurrent() {
        val current = event("current", "2026-12-01T08:00:00Z", "2026-12-01T09:00:00Z")
        assertEquals("current", TimetableSelector.currentOrNext(listOf(current), Instant.parse("2026-12-01T08:30:00Z"))?.id)
    }

    @Test fun eventEndingExactlyNowIsNotCurrent() {
        val ended = event("ended", "2026-12-01T08:00:00Z", "2026-12-01T09:00:00Z")
        val next = event("next", "2026-12-01T09:15:00Z", "2026-12-01T10:00:00Z")
        assertEquals("next", TimetableSelector.currentOrNext(listOf(ended, next), Instant.parse("2026-12-01T09:00:00Z"))?.id)
    }

    @Test fun selectsEventsForChosenDate() {
        val selected = event("selected", "2026-12-02T08:00:00Z", "2026-12-02T09:00:00Z")
        val other = event("other", "2026-12-03T08:00:00Z", "2026-12-03T09:00:00Z")
        val result = TimetableSelector.forDate(
            listOf(selected, other),
            java.time.LocalDate.parse("2026-12-02"),
            ZoneId.of("Asia/Yekaterinburg")
        )
        assertEquals(listOf("selected"), result.map { it.id })
    }

    @Test fun selectsWholeMondayToSundayWeek() {
        val monday = event("monday", "2026-11-30T04:00:00Z", "2026-11-30T05:00:00Z")
        val sunday = event("sunday", "2026-12-06T04:00:00Z", "2026-12-06T05:00:00Z")
        val nextMonday = event("next", "2026-12-07T04:00:00Z", "2026-12-07T05:00:00Z")
        val result = TimetableSelector.forWeek(
            listOf(monday, sunday, nextMonday),
            java.time.LocalDate.parse("2026-12-02"),
            ZoneId.of("Asia/Yekaterinburg")
        )
        assertEquals(listOf("monday", "sunday"), result.map { it.id })
    }

    @Test fun todayUsesYekaterinburgCalendarDay() {
        val today = event("today", "2026-11-30T20:30:00Z", "2026-11-30T21:30:00Z")
        val tomorrow = event("tomorrow", "2026-12-01T20:30:00Z", "2026-12-01T21:30:00Z")
        val result = TimetableSelector.today(
            listOf(today, tomorrow),
            Instant.parse("2026-11-30T21:00:00Z"),
            ZoneId.of("Asia/Yekaterinburg")
        )
        assertEquals(listOf("today"), result.map { it.id })
    }
}
