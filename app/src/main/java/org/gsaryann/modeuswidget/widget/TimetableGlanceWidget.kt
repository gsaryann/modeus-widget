package org.gsaryann.modeuswidget.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.background
import androidx.glance.appwidget.cornerRadius
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.text.FontWeight
import org.gsaryann.modeuswidget.data.SqliteTimetableCache
import org.gsaryann.modeuswidget.domain.TimetableSelector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val russianLocale = Locale.forLanguageTag("ru")

@Suppress("SpellCheckingInspection")
private const val MODEUS_LABEL = "MODEUS"

private fun widgetColor(color: Color): ColorProvider = object : ColorProvider {
    override fun getColor(context: Context): Color = color
}

class TimetableGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = withContext(Dispatchers.IO) {
            val cache = SqliteTimetableCache(context)
            cache.read() to cache.lastSyncedAt()
        }
        val zone = ZoneId.of("Asia/Yekaterinburg")
        val now = Instant.now()
        val todayEvents = TimetableSelector.today(data.first, now, zone = ZoneId.of("Asia/Yekaterinburg"))
        val next = TimetableSelector.currentOrNext(todayEvents, now)
        val timeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(zone)
        val dateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", russianLocale)
            .withZone(zone)
        val dateLabel = dateFormatter.format(now).replaceFirstChar { it.uppercase(russianLocale) }
        val synced = data.second?.let { timeFormatter.format(it) }

        provideContent {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(24.dp)
                    .background(widgetColor(Color(0xF21B2635)))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.Vertical.Top
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Text(
                        text = "$MODEUS_LABEL  •  РАСПИСАНИЕ",
                        style = TextStyle(
                            color = widgetColor(Color(0xFF9FB5CB)),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Text(
                        text = "●",
                        style = TextStyle(
                            color = widgetColor(Color(0xFF64D6A0)),
                            fontSize = 10.sp
                        )
                    )
                }
                Spacer(modifier = GlanceModifier.height(9.dp))
                Text(
                    text = dateLabel,
                    style = TextStyle(
                        color = widgetColor(Color(0xFFB8C6D5)),
                        fontSize = 12.sp
                    )
                )
                Spacer(modifier = GlanceModifier.height(10.dp))
                if (data.second == null) {
                    Text(
                        text = "Расписание пока не загружено",
                        style = TextStyle(
                            color = widgetColor(Color.White),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = "Откройте приложение для синхронизации",
                        style = TextStyle(color = widgetColor(Color(0xFFB8C6D5)), fontSize = 12.sp),
                        maxLines = 2
                    )
                } else if (next == null) {
                    Text(
                        text = "На сегодня всё",
                        style = TextStyle(
                            color = widgetColor(Color.White),
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = "Ближайших занятий нет",
                        style = TextStyle(
                            color = widgetColor(Color(0xFFB8C6D5)),
                            fontSize = 13.sp
                        )
                    )
                } else {
                    val isOngoing = next.startsAt <= now && next.endsAt > now
                    Text(
                        text = if (isOngoing) "ИДЁТ СЕЙЧАС" else "СЛЕДУЮЩАЯ ПАРА",
                        style = TextStyle(
                            color = widgetColor(Color(0xFF64D6A0)),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(3.dp))
                    Text(
                        text = "${timeFormatter.format(next.startsAt)} — ${timeFormatter.format(next.endsAt)}",
                        style = TextStyle(
                            color = widgetColor(Color.White),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(5.dp))
                    Text(
                        text = next.title,
                        style = TextStyle(
                            color = widgetColor(Color(0xFFF3F6FA)),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 2
                    )
                    val details = listOfNotNull(
                        next.room?.takeIf { it.isNotBlank() }?.let { "Ауд. $it" },
                        next.teacher?.takeIf { it.isNotBlank() }
                    ).joinToString("  •  ")
                    if (details.isNotBlank()) {
                        Spacer(modifier = GlanceModifier.height(5.dp))
                        Text(
                            text = details,
                            style = TextStyle(
                                color = widgetColor(Color(0xFFB8C6D5)),
                                fontSize = 12.sp
                            ),
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.height(10.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Text(
                        text = synced?.let { "Обновлено в $it" } ?: "Ожидает обновления",
                        style = TextStyle(
                            color = widgetColor(Color(0xFF8497AA)),
                            fontSize = 10.sp
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Text(
                        text = MODEUS_LABEL,
                        style = TextStyle(
                            color = widgetColor(Color(0xFF9FB5CB)),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

class TimetableWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimetableGlanceWidget()
}
