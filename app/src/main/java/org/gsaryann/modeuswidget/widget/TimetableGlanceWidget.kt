package org.gsaryann.modeuswidget.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.dp
import org.gsaryann.modeuswidget.data.SqliteTimetableCache
import org.gsaryann.modeuswidget.domain.TimetableSelector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class TimetableGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = withContext(Dispatchers.IO) {
            val cache = SqliteTimetableCache(context)
            Triple(cache.read(), cache.lastSyncedAt(), Unit)
        }
        val zone = ZoneId.of("Asia/Yekaterinburg")
        val next = TimetableSelector.currentOrNext(data.first, Instant.now())
        val formatter = DateTimeFormatter.ofPattern("HH:mm").withZone(zone)
        provideContent {
            Column(
                modifier = GlanceModifier.fillMaxSize().padding(12.dp)
            ) {
                Text("Modeus", style = TextStyle())
                if (next == null) {
                    Text("Ближайших занятий нет")
                } else {
                    Text(formatter.format(next.startsAt) + "–" + formatter.format(next.endsAt))
                    Text(next.title)
                    next.room?.let { Text("Ауд. $it") }
                }
                data.second?.let { Text("Обновлено: ${formatter.format(it)}") }
            }
        }
    }
}

class TimetableWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimetableGlanceWidget()
}
