package org.gsaryann.modeuswidget.data

import org.gsaryann.modeuswidget.auth.SessionMaterial
import java.time.Instant
import org.junit.Assert.assertTrue
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class ModeusApiClientTest {
    @Test fun calendarSearchOmitsTimezoneQuery() {
        var capturedUrl: okhttp3.HttpUrl? = null
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            capturedUrl = chain.request().url
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{\"_embedded\":{\"events\":[]}}".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()

        val result = ModeusApiClient(client, diagnostic = {}).fetchSchedule(
            validSession(),
            Instant.parse("2026-12-01T00:00:00Z"),
            Instant.parse("2026-12-08T00:00:00Z")
        )

        assertTrue(result.isEmpty())
        assertEquals("https://utmn.modeus.org/schedule-calendar-v2/api/calendar/events/search", capturedUrl.toString())
        assertTrue(capturedUrl!!.queryParameterNames.isEmpty())
    }

    @Test fun notFoundResponseIsAnErrorRatherThanAnEmptySchedule() {
        val tokenPayload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"person_id\":\"person-1\"}".toByteArray())
        val session = SessionMaterial("header.$tokenPayload.signature", null, Instant.now().plusSeconds(3600))
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(404)
                .message("Not Found")
                .body(ByteArray(0).toResponseBody())
                .build()
        }.build()

        try {
            ModeusApiClient(client, diagnostic = {}).fetchSchedule(session)
            fail("A 404 response must not be reported as a successful empty schedule")
        } catch (error: ModeusApiException) {
            assertEquals("Modeus вернул HTTP 404 для endpoint расписания. Расписание не обновлено.", error.message)
        }
    }

    @Test fun unauthorizedAndForbiddenResponsesMarkSessionExpired() {
        listOf(401, 403).forEach { status ->
            try {
                apiClient(status).fetchSchedule(validSession())
                fail("Expected HTTP $status to expire the session")
            } catch (error: ModeusApiException) {
                assertTrue(error.sessionExpired)
            }
        }
    }

    @Test fun serverErrorIsReportedWithoutMarkingSessionExpired() {
        try {
            apiClient(500).fetchSchedule(validSession())
            fail("Expected HTTP 500 to be reported")
        } catch (error: ModeusApiException) {
            assertEquals("Modeus вернул ошибку 500.", error.message)
            assertTrue(!error.sessionExpired)
        }
    }

    @Test fun expiredSessionIsRejectedBeforeNetworkRequest() {
        try {
            ModeusApiClient().fetchSchedule(
                SessionMaterial("opaque-token", null, Instant.now().minusSeconds(1))
            )
            throw AssertionError("Expected an expired-session error")
        } catch (error: ModeusApiException) {
            assertTrue(error.sessionExpired)
        }
    }

    private fun apiClient(status: Int) = ModeusApiClient(
        OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message("Synthetic status")
                .body("{}".toResponseBody())
                .build()
        }.build(),
        diagnostic = {}
    )

    private fun validSession(): SessionMaterial {
        val tokenPayload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"person_id\":\"person-1\"}".toByteArray())
        return SessionMaterial("header.$tokenPayload.signature", null, Instant.now().plusSeconds(3600))
    }
}
