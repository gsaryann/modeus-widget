package org.gsaryann.modeuswidget.data

import org.gsaryann.modeuswidget.domain.TimetableEvent
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime

object ModeusScheduleParser {
    fun parse(json: String): List<TimetableEvent> {
        val root = JSONObject(json)
        val embedded = root.optJSONObject("_embedded")
            ?: throw IllegalArgumentException("Modeus вернул неожиданный формат расписания: отсутствует _embedded.")
        val events = embedded.optJSONArray("events")
            ?: throw IllegalArgumentException("Modeus вернул неожиданный формат расписания: отсутствует список events.")

        val courseUnits = indexBySelfHref(embedded.optJSONArray("course-unit-realizations"))
        val rooms = indexBySelfHref(embedded.optJSONArray("rooms"))
        val buildings = indexBySelfHref(embedded.optJSONArray("buildings"))
        val persons = indexBySelfHref(embedded.optJSONArray("persons"))
        val eventRooms = linkedMapOf<String, MutableList<String>>()
        val roomLinks = embedded.optJSONArray("event-rooms")
        if (roomLinks != null) {
            for (i in 0 until roomLinks.length()) {
                val relation = roomLinks.optJSONObject(i) ?: continue
                val eventHref = relation.href("event")
                val roomHref = relation.href("room")
                if (eventHref.isNotBlank() && roomHref.isNotBlank()) {
                    eventRooms.getOrPut(eventHref) { mutableListOf() }.add(roomHref)
                }
            }
        }

        val eventTeachers = linkedMapOf<String, MutableList<String>>()
        val attendees = embedded.optJSONArray("event-attendees")
        if (attendees != null) {
            for (i in 0 until attendees.length()) {
                val attendee = attendees.optJSONObject(i) ?: continue
                val role = attendee.optString("roleId").uppercase()
                if (!role.startsWith("TEACH") && !role.startsWith("LECT") &&
                    !role.startsWith("TUTOR") && !role.startsWith("PROF")) continue
                val person = persons[attendee.href("person")] ?: continue
                val fullName = person.optString("fullName").ifBlank {
                    listOf("lastName", "firstName", "middleName")
                        .map { person.optString(it) }
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                }
                val eventHref = attendee.href("event")
                if (eventHref.isNotBlank() && fullName.isNotBlank()) {
                    eventTeachers.getOrPut(eventHref) { mutableListOf() }.add(fullName)
                }
            }
        }

        val result = ArrayList<TimetableEvent>(events.length())
        for (i in 0 until events.length()) {
            val event = events.optJSONObject(i) ?: continue
            val id = event.optString("id").ifBlank { event.href("self").substringAfterLast('/') }
            val course = courseUnits[event.href("course-unit-realization")]
            val title = event.optString("name")
                .ifBlank { event.optString("nameShort") }
                .ifBlank { course?.optString("name").orEmpty() }
                .ifBlank { course?.optString("nameShort").orEmpty() }
                .ifBlank { "Занятие" }
            val start = parseInstant(event.optString("start").ifBlank { event.optString("startsAt") })
            val end = parseInstant(event.optString("end").ifBlank { event.optString("endsAt") })
            require(end.isAfter(start)) { "Event end must be after start" }

            val selfHref = event.href("self")
            val roomNames = eventRooms[selfHref].orEmpty().mapNotNull { href ->
                val room = rooms[href] ?: return@mapNotNull null
                val roomName = room.optString("name").ifBlank { room.optString("nameShort") }
                val buildingHref = room.href("building")
                val building = buildings[buildingHref]
                val buildingName = building?.optString("name")
                    ?.ifBlank { building.optString("nameShort") }.orEmpty()
                when {
                    roomName.isBlank() -> null
                    buildingName.isBlank() -> roomName
                    else -> "$roomName ($buildingName)"
                }
            }.distinct()

            val teachers = eventTeachers[selfHref].orEmpty().distinct()
            result += TimetableEvent(
                id = id,
                title = title,
                startsAt = start,
                endsAt = end,
                room = roomNames.takeIf { it.isNotEmpty() }?.joinToString(", "),
                teacher = teachers.takeIf { it.isNotEmpty() }?.joinToString(", ")
            )
        }
        return result.sortedWith(compareBy<TimetableEvent> { it.startsAt }.thenBy { it.id })
    }

    private fun parseInstant(value: String): Instant {
        require(value.isNotBlank()) { "Event timestamp is missing" }
        return try {
            Instant.parse(value)
        } catch (_: Exception) {
            OffsetDateTime.parse(value).toInstant()
        }
    }

    private fun indexBySelfHref(array: org.json.JSONArray?): Map<String, JSONObject> {
        if (array == null) return emptyMap()
        val result = linkedMapOf<String, JSONObject>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val href = item.href("self")
            if (href.isNotBlank()) result[href] = item
        }
        return result
    }

    private fun JSONObject.href(relation: String): String =
        optJSONObject("_links")?.optJSONObject(relation)?.optString("href").orEmpty()
}
