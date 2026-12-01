package org.gsaryann.modeuswidget.domain

import java.time.Instant

data class TimetableEvent(
    val id: String,
    val title: String,
    val startsAt: Instant,
    val endsAt: Instant,
    val room: String?,
    val teacher: String?
) {
    init {
        require(id.isNotBlank()) { "Event id must not be blank" }
        require(title.isNotBlank()) { "Event title must not be blank" }
        require(endsAt.isAfter(startsAt)) { "Event end must be after start" }
    }
}
