package org.gsaryann.modeuswidget.sync

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.gsaryann.modeuswidget.auth.EncryptedSessionStore
import org.gsaryann.modeuswidget.data.AuthenticationRequiredException
import org.gsaryann.modeuswidget.data.ModeusApiClient
import org.gsaryann.modeuswidget.data.ModeusApiException
import org.gsaryann.modeuswidget.data.SqliteTimetableCache
import org.gsaryann.modeuswidget.data.TimetableRepository
import org.gsaryann.modeuswidget.widget.TimetableGlanceWidget
import kotlinx.coroutines.runBlocking

class TimetableRefreshWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val repository = TimetableRepository(
            api = ModeusApiClient(),
            sessions = EncryptedSessionStore(applicationContext),
            cache = SqliteTimetableCache(applicationContext)
        )
        return try {
            repository.refresh()
            runBlocking { TimetableGlanceWidget().updateAll(applicationContext) }
            Result.success()
        } catch (_: AuthenticationRequiredException) {
            Result.success()
        } catch (error: ModeusApiException) {
            if (error.sessionExpired) Result.failure() else Result.retry()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
