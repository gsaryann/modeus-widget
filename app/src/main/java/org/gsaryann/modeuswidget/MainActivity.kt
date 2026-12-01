package org.gsaryann.modeuswidget

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.runBlocking
import org.gsaryann.modeuswidget.auth.AuthResult
import org.gsaryann.modeuswidget.auth.EncryptedSessionStore
import org.gsaryann.modeuswidget.auth.ModeusAuthClient
import org.gsaryann.modeuswidget.data.ModeusApiClient
import org.gsaryann.modeuswidget.data.ModeusApiException
import org.gsaryann.modeuswidget.data.SqliteTimetableCache
import org.gsaryann.modeuswidget.data.TimetableRepository
import org.gsaryann.modeuswidget.domain.TimetableEvent
import org.gsaryann.modeuswidget.domain.TimetableSelector
import org.gsaryann.modeuswidget.sync.TimetableRefreshWorker
import org.gsaryann.modeuswidget.widget.TimetableGlanceWidget
import java.time.Instant
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val zone = ZoneId.of("Asia/Yekaterinburg")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(zone)
    private val russianLocale = Locale.forLanguageTag("ru")
    private val dateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", russianLocale)
    private var selectedDate: LocalDate = LocalDate.now(zone)
    private var weekMode: Boolean = false
    private lateinit var root: LinearLayout
    private lateinit var sessions: EncryptedSessionStore
    private lateinit var cache: SqliteTimetableCache
    private lateinit var repository: TimetableRepository
    private val authClient = ModeusAuthClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessions = EncryptedSessionStore(this)
        cache = SqliteTimetableCache(this)
        repository = TimetableRepository(ModeusApiClient(), sessions, cache)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        setContentView(ScrollView(this).apply { addView(root) })
        scheduleBackgroundRefresh()
        if (sessions.read() == null) renderLogin() else refreshSchedule()
    }

    private fun renderLogin(message: String? = null) {
        root.removeAllViews()
        addText("Modeus — расписание", 24f)
        addText("Войди через свою учётную запись ТюмГУ. Пароль используется только для попытки входа и не сохраняется.", 14f)
        message?.let { addText(it, 14f) }
        val username = EditText(this).apply {
            hint = "Логин Modeus"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        val password = EditText(this).apply {
            hint = "Пароль"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        root.addView(username)
        root.addView(password)
        val button = Button(this).apply { text = "Войти" }
        button.setOnClickListener {
                val login = username.text.toString().trim()
                val secret = password.text.toString().toCharArray()
                password.text.clear()
                if (login.isBlank() || secret.isEmpty()) {
                    renderLogin("Заполни логин и пароль.")
                    secret.fill('\u0000')
                    return@setOnClickListener
                }
                button.isEnabled = false
                root.addView(ProgressBar(this@MainActivity))
                Thread {
                    val result = authClient.login(login, secret)
                    runOnUiThread {
                        when (result) {
                            is AuthResult.Success -> {
                                sessions.write(result.session)
                                refreshSchedule()
                            }
                            AuthResult.InvalidCredentials -> renderLogin("Неверный логин или пароль.")
                            is AuthResult.InteractionRequired -> renderLogin(result.reason)
                            is AuthResult.Failure -> renderLogin(result.reason)
                        }
                    }
                }.start()
        }
        root.addView(button)
    }

    private fun refreshSchedule() {
        root.removeAllViews()
        addText("Загружаю расписание Modeus…", 16f)
        root.addView(ProgressBar(this))
        Thread {
            try {
                val events = repository.refresh()
                runBlocking { TimetableGlanceWidget().updateAll(this@MainActivity) }
                runOnUiThread { renderSchedule(events) }
            } catch (error: Exception) {
                val cached = repository.cachedEvents()
                runOnUiThread {
                    if (error is ModeusApiException && error.sessionExpired) {
                        renderLogin(error.message)
                    } else if (cached.isNotEmpty()) {
                        renderSchedule(cached, "${error.message ?: "Ошибка обновления"} Показан сохранённый вариант из кэша.")
                    } else {
                        renderScheduleError(error.message ?: "Не удалось загрузить расписание.")
                    }
                }
            }
        }.start()
    }

    private fun renderSchedule(events: List<TimetableEvent>, warning: String? = null) {
        root.removeAllViews()
        addText("Моё расписание", 24f)
        warning?.let { addText(it, 14f) }

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        nav.addView(Button(this).apply {
            text = "‹"
            contentDescription = "Предыдущий период"
            setOnClickListener {
                selectedDate = selectedDate.minusDays(if (weekMode) 7 else 1)
                renderSchedule(events, warning)
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        nav.addView(Button(this).apply {
            text = "Сегодня"
            setOnClickListener {
                selectedDate = LocalDate.now(zone)
                renderSchedule(events, warning)
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f))
        nav.addView(Button(this).apply {
            text = "›"
            contentDescription = "Следующий период"
            setOnClickListener {
                selectedDate = selectedDate.plusDays(if (weekMode) 7 else 1)
                renderSchedule(events, warning)
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(nav)

        val mode = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        mode.addView(Button(this).apply {
            text = if (weekMode) "День" else "✓ День"
            setOnClickListener {
                weekMode = false
                renderSchedule(events, warning)
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        mode.addView(Button(this).apply {
            text = if (weekMode) "✓ Неделя" else "Неделя"
            setOnClickListener {
                weekMode = true
                renderSchedule(events, warning)
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(mode)

        val now = Instant.now()
        if (weekMode) {
            val monday = selectedDate.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val sunday = monday.plusDays(6)
            val shortDate = DateTimeFormatter.ofPattern("d MMM", russianLocale)
            addText("${monday.format(shortDate)} — ${sunday.format(shortDate)}", 20f)
            for (offset in 0L..6L) {
                val date = monday.plusDays(offset)
                addText(dateFormatter.format(date).replaceFirstChar { it.uppercase(russianLocale) }, 18f)
                val dayEvents = TimetableSelector.forDate(events, date, zone)
                if (dayEvents.isEmpty()) addText("Занятий нет", 14f)
                dayEvents.forEach { addEvent(it, 15f) }
            }
        } else {
            addText(dateFormatter.format(selectedDate).replaceFirstChar { it.uppercase(russianLocale) }, 20f)
            val dayEvents = TimetableSelector.forDate(events, selectedDate, zone)
            if (selectedDate == LocalDate.now(zone)) {
                val currentOrNext = TimetableSelector.currentOrNext(dayEvents, now)
                if (currentOrNext == null) {
                    addText("Ближайших занятий нет.", 16f)
                } else {
                    val label = if (currentOrNext.startsAt <= now && currentOrNext.endsAt > now) "Сейчас" else "Следующая пара"
                    addText(label, 14f)
                    addEvent(currentOrNext, 18f)
                }
            }
            if (dayEvents.isEmpty()) addText("На этот день занятий нет.", 14f)
            dayEvents.forEach { addEvent(it, 16f) }
        }

        cache.lastSyncedAt()?.let { addText("Обновлено: ${timeFormatter.format(it)}", 12f) }
        root.addView(Button(this).apply {
            text = "Обновить"
            setOnClickListener { refreshSchedule() }
        })
        root.addView(Button(this).apply {
            text = "Выйти из аккаунта"
            setOnClickListener {
                repository.clear()
                Thread { runBlocking { TimetableGlanceWidget().updateAll(this@MainActivity) } }.start()
                renderLogin("Сессия удалена.")
            }
        })
    }


    private fun renderScheduleError(message: String) {
        root.removeAllViews()
        addText("Не удалось загрузить расписание", 22f)
        addText(message, 15f)
        addText("Сессия сохранена. Можно повторить запрос или выйти из аккаунта.", 13f)
        root.addView(Button(this).apply {
            text = "Повторить"
            setOnClickListener { refreshSchedule() }
        })
        root.addView(Button(this).apply {
            text = "Выйти из аккаунта"
            setOnClickListener {
                repository.clear()
                renderLogin("Сессия удалена.")
            }
        })
    }

    private fun addEvent(event: TimetableEvent, size: Float) {
        val lines = buildString {
            append(timeFormatter.format(event.startsAt))
            append("–")
            append(timeFormatter.format(event.endsAt))
            append("  ")
            append(event.title)
            event.room?.let { append("\nАудитория: "); append(it) }
            event.teacher?.let { append("\nПреподаватель: "); append(it) }
        }
        addText(lines, size)
    }

    private fun addText(value: String, size: Float) {
        root.addView(TextView(this).apply {
            text = value
            textSize = size
            setPadding(0, 10, 0, 10)
        })
    }

    private fun scheduleBackgroundRefresh() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<TimetableRefreshWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "modeus-timetable-refresh",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
