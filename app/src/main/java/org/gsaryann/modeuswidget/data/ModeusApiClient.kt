package org.gsaryann.modeuswidget.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import android.util.Log
import org.gsaryann.modeuswidget.auth.SessionMaterial
import org.gsaryann.modeuswidget.domain.TimetableEvent
import org.json.JSONObject
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class ModeusApiException(message: String, val sessionExpired: Boolean = false) : Exception(message)

class ModeusApiClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .build(),
    private val diagnostic: (String) -> Unit = { Log.i("ModeusApi", it) }
) {
    fun fetchSchedule(
        session: SessionMaterial,
        from: Instant = Instant.now(),
        to: Instant = from.plus(14, ChronoUnit.DAYS)
    ): List<TimetableEvent> {
        if (session.isExpired()) throw ModeusApiException("Сессия Modeus истекла.", sessionExpired = true)
        val personId = extractPersonId(session.idToken)
        val url = CALENDAR_URL.toHttpUrl().newBuilder()
            .addQueryParameter("tz", "Asia/Yekaterinburg")
            .build()
        val payload = JSONObject()
            .put("size", 500)
            .put("page", 0)
            .put("timeMin", DateTimeFormatter.ISO_INSTANT.format(from))
            .put("timeMax", DateTimeFormatter.ISO_INSTANT.format(to))
            .put("attendeePersonId", org.json.JSONArray().put(personId))
            .toString()
        diagnostic(
            "request method=POST url=$url personIdPresent=true timezone=Asia/Yekaterinburg " +
                "range=${from}/${to} bodyFields=size,page,timeMin,timeMax,attendeePersonId"
        )
        val request = requestBuilder(url.toString(), session)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        http.newCall(request).execute().use { response ->
            val responseText = response.body?.string().orEmpty()
            val responseType = response.header("Content-Type")?.substringBefore(';') ?: "unknown"
            diagnostic(
                "response method=POST url=$url code=${response.code} type=$responseType " +
                    "bodyBytes=${responseText.toByteArray(StandardCharsets.UTF_8).size} bodyShape=${safeBodyShape(responseText)}"
            )
            if (response.code == 401 || response.code == 403) {
                throw ModeusApiException("Сессия Modeus недействительна. Войдите заново.", sessionExpired = true)
            }
            if (response.code == 404) {
                throw ModeusApiException("Modeus вернул HTTP 404 для endpoint расписания. Расписание не обновлено.")
            }
            if (!response.isSuccessful) throw ModeusApiException("Modeus вернул ошибку ${response.code}.")
            val events = ModeusScheduleParser.parse(responseText)
            diagnostic("parsed events=${events.size}")
            return events
        }
    }

    internal fun extractPersonId(idToken: String): String {
        val segments = idToken.split('.')
        require(segments.size >= 2) { "ID token payload is missing" }
        val payload = Base64.getUrlDecoder().decode(segments[1])
        val personId = JSONObject(String(payload, StandardCharsets.UTF_8)).optString("person_id")
        require(personId.isNotBlank()) { "ID token does not contain person_id" }
        return personId
    }

    private fun requestBuilder(url: String, session: SessionMaterial): Request.Builder {
        val parsed = url.toHttpUrl()
        require(parsed.isHttps && parsed.host == "utmn.modeus.org") { "Untrusted Modeus API host" }
        val builder = Request.Builder()
            .url(parsed)
            .header("Accept", "application/json")
            .header("Authorization", "${session.tokenType} ${session.idToken}")
        session.commonAuthId?.takeIf { it.isNotBlank() }?.let {
            builder.header("Cookie", "commonAuthId=$it")
        }
        return builder
    }

    private companion object {
        const val PROFILE_URL = "https://utmn.modeus.org/students-app/api/pages/student-card/my/primary"
        const val CALENDAR_URL = "https://utmn.modeus.org/schedule-calendar-v2/api/calendar/events/search"
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private fun safeBodyShape(body: String): String {
        if (body.isBlank()) return "empty"
        return try {
            val json = JSONObject(body)
            val keys = json.keys().asSequence().take(30).joinToString()
            val message = Regex("^[A-Za-z0-9_]+Exception")
                .find(json.optString("message"))?.value
            "json{$keys}${message?.let { " message=$it" }.orEmpty()}"
        } catch (_: Exception) {
            "nonJson-redacted"
        }
    }
}
