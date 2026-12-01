package org.gsaryann.modeuswidget.data

import org.gsaryann.modeuswidget.auth.SessionStore
import org.gsaryann.modeuswidget.domain.TimetableEvent
import java.time.Instant
import java.time.temporal.ChronoUnit

class AuthenticationRequiredException : Exception("Требуется вход в Modeus.")

class TimetableRepository(
    private val api: ModeusApiClient,
    private val sessions: SessionStore,
    private val cache: TimetableCache
) {
    fun cachedEvents(): List<TimetableEvent> = cache.read()
    fun lastSyncedAt(): Instant? = cache.lastSyncedAt()

    fun refresh(): List<TimetableEvent> {
        val session = sessions.read() ?: throw AuthenticationRequiredException()
        return try {
            val events = api.fetchSchedule(
                session = session,
                from = Instant.now().minus(90, ChronoUnit.DAYS),
                to = Instant.now().plus(90, ChronoUnit.DAYS)
            )
            cache.replace(events)
            events
        } catch (error: ModeusApiException) {
            if (error.sessionExpired) sessions.clear()
            throw error
        }
    }

    fun clear() {
        sessions.clear()
        cache.clear()
    }
}
