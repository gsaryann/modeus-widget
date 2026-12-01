package org.gsaryann.modeuswidget.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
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
        .build()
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
        val request = requestBuilder(url.toString(), session)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        http.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403) {
                throw ModeusApiException("Сессия Modeus недействительна. Войдите заново.", sessionExpired = true)
            }
            if (response.code == 404) {
                val body = response.body?.string().orEmpty()
                if (body.contains("error", ignoreCase = true) || body.contains("not found", ignoreCase = true)) {
                    throw ModeusApiException("Modeus вернул 404: запрос календаря или фильтр не принят. Проверьте endpoint и идентификатор пользователя.")
                }
                return emptyList()
            }
            if (!response.isSuccessful) throw ModeusApiException("Modeus вернул ошибку ${response.code}.")
            return ModeusScheduleParser.parse(response.body?.string().orEmpty())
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
}
