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
        val personId = fetchCurrentPersonId(session)
        val url = CALENDAR_URL.toHttpUrl().newBuilder()
            .addQueryParameter("tz", "Asia/Yekaterinburg")
            .build()
        val payload = JSONObject()
            .put("size", 500)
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
            if (response.code == 404) throw ModeusApiException("Эндпоинт расписания Modeus вернул 404. Возможно, API университета изменился.")
            if (!response.isSuccessful) throw ModeusApiException("Modeus вернул ошибку ${response.code}.")
            return ModeusScheduleParser.parse(response.body?.string().orEmpty())
        }
    }

    private fun fetchCurrentPersonId(session: SessionMaterial): String {
        val request = requestBuilder(PROFILE_URL, session).get().build()
        http.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403) {
                throw ModeusApiException("Сессия Modeus недействительна. Войдите заново.", sessionExpired = true)
            }
            if (!response.isSuccessful) throw ModeusApiException("Не удалось получить профиль Modeus.")
            val personId = JSONObject(response.body?.string().orEmpty()).optString("personId")
            if (personId.isBlank()) throw ModeusApiException("В профиле Modeus отсутствует идентификатор пользователя.")
            return personId
        }
    }

    private fun requestBuilder(url: String, session: SessionMaterial): Request.Builder {
        val parsed = url.toHttpUrl()
        require(parsed.isHttps && parsed.host == "utmn.modeus.org") { "Untrusted Modeus API host" }
        val builder = Request.Builder()
            .url(parsed)
            .header("Accept", "application/json")
            .header("Authorization", "Bearer ${session.idToken}")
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
