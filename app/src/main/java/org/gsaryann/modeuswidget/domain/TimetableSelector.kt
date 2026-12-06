package org.gsaryann.modeuswidget.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters

object TimetableSelector {
    private val defaultZone = ZoneId.of("Asia/Yekaterinburg")

    fun currentOrNext(events: List<TimetableEvent>, now: Instant): TimetableEvent? {
        val ordered = sort(events)
        return ordered.firstOrNull { it.startsAt <= now && it.endsAt > now }
            ?: ordered.firstOrNull { it.startsAt > now && it.endsAt > now }
    }

    fun today(
        events: List<TimetableEvent>,
        now: Instant,
        zone: ZoneId = defaultZone
    ): List<TimetableEvent> = forDate(events, now.atZone(zone).toLocalDate(), zone)

    fun forDate(
        events: List<TimetableEvent>,
        date: LocalDate,
        zone: ZoneId = defaultZone
    ): List<TimetableEvent> {
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        return sort(events.filter { it.startsAt < end && it.endsAt > start })
    }

    fun forWeek(
        events: List<TimetableEvent>,
        anyDateInWeek: LocalDate,
        zone: ZoneId = defaultZone
    ): List<TimetableEvent> {
        val monday = anyDateInWeek.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val start = monday.atStartOfDay(zone).toInstant()
        val end = monday.plusDays(7).atStartOfDay(zone).toInstant()
        return sort(events.filter { it.startsAt < end && it.endsAt > start })
    }

    private fun sort(events: List<TimetableEvent>): List<TimetableEvent> =
        events.sortedWith(compareBy<TimetableEvent> { it.startsAt }.thenBy { it.endsAt }.thenBy { it.id })
}
