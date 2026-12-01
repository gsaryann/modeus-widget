package org.gsaryann.modeuswidget.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object TimetableSelector {
    private val defaultZone = ZoneId.of("Asia/Yekaterinburg")

    fun currentOrNext(events: List<TimetableEvent>, now: Instant): TimetableEvent? {
        val ordered = events.sortedWith(compareBy<TimetableEvent> { it.startsAt }.thenBy { it.endsAt }.thenBy { it.id })
        return ordered.firstOrNull { it.startsAt <= now && it.endsAt > now }
            ?: ordered.firstOrNull { it.startsAt > now && it.endsAt > now }
    }

    fun today(
        events: List<TimetableEvent>,
        now: Instant,
        zone: ZoneId = defaultZone
    ): List<TimetableEvent> {
        val date: LocalDate = now.atZone(zone).toLocalDate()
        val dayStart = date.atStartOfDay(zone).toInstant()
        val nextDayStart = date.plusDays(1).atStartOfDay(zone).toInstant()
        return events
            .filter { it.startsAt < nextDayStart && it.endsAt > dayStart }
            .sortedWith(compareBy<TimetableEvent> { it.startsAt }.thenBy { it.endsAt }.thenBy { it.id })
    }
}
