package org.gsaryann.modeuswidget.data

import java.time.Instant
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModeusScheduleParserTest {
    @Test fun parsesEventAndRoomFromHalLinks() {
        val json = """
            {
              "_embedded": {
                "events": [{
                  "id": "evt-1",
                  "name": "Математический анализ",
                  "start": "2026-12-01T04:00:00Z",
                  "end": "2026-12-01T05:30:00Z",
                  "_links": {
                    "self": {"href": "/events/evt-1"}
                  }
                }],
                "rooms": [{
                  "name": "301",
                  "_links": {"self": {"href": "/rooms/301"}, "building": {"href": "/buildings/a"}}
                }],
                "buildings": [{
                  "name": "Главный корпус",
                  "_links": {"self": {"href": "/buildings/a"}}
                }],
                "event-rooms": [{
                  "_links": {"event": {"href": "/events/evt-1"}, "room": {"href": "/rooms/301"}}
                }]
              }
            }
        """.trimIndent()

        val events = ModeusScheduleParser.parse(json)
        assertEquals(1, events.size)
        assertEquals("evt-1", events.single().id)
        assertEquals("Математический анализ", events.single().title)
        assertEquals(Instant.parse("2026-12-01T04:00:00Z"), events.single().startsAt)
        assertEquals("301 (Главный корпус)", events.single().room)
    }

    @Test(expected = IllegalArgumentException::class)
    fun missingEmbeddedPayloadIsNotTreatedAsEmptySchedule() {
        ModeusScheduleParser.parse("""{"items":[]}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun missingEventsArrayIsNotTreatedAsEmptySchedule() {
        ModeusScheduleParser.parse("""{"_embedded":{}}""")
    }

    @Test fun extractsAuthenticatedPersonIdFromIdTokenPayload() {
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"person_id":"student-123"}""".toByteArray())
        assertEquals("student-123", ModeusApiClient().extractPersonId("header.$payload.signature"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsIdTokenWithoutPersonId() {
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"user-123"}""".toByteArray())
        ModeusApiClient().extractPersonId("header.$payload.signature")
    }

    @Test fun emptyEventsReturnsEmptyList() {
        assertEquals(emptyList<Any>(), ModeusScheduleParser.parse("""{"_embedded":{"events":[]}}"""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidTimeRange() {
        ModeusScheduleParser.parse(
            """{"_embedded":{"events":[{"id":"x","name":"Bad","start":"2026-12-01T05:00:00Z","end":"2026-12-01T04:00:00Z"}]}}"""
        )
    }

    @Test fun missingOptionalRoomAndTeacherAreNull() {
        val json = """{"_embedded":{"events":[{"id":"x","name":"Test","start":"2026-12-01T04:00:00Z","end":"2026-12-01T05:00:00Z"}]}}"""
        val event = ModeusScheduleParser.parse(json).single()
        assertNull(event.room)
        assertNull(event.teacher)
    }
}
