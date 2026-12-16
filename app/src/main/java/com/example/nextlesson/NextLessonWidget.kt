package com.example.nextlesson

import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.background
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

private data class LessonState(
    val current: Lesson?,
    val next: Lesson?,
    val nextDay: DayOfWeek?,
    val number: Int?,
    val minutesUntil: Long?
)

private fun computeState(
    schedule: Map<DayOfWeek, List<Lesson>>,
    now: LocalDateTime = LocalDateTime.now()
): LessonState {
    val today = schedule[now.dayOfWeek].orEmpty()
    val time = now.toLocalTime()
    val current = today.firstOrNull { !time.isBefore(it.start) && time.isBefore(it.end) }

    val sortedToday = today.sortedBy { it.start }
    val index = sortedToday.indexOfFirst { it.start.isAfter(time) }
    var next: Lesson? = null
    var number: Int? = null
    var nextDay: DayOfWeek? = null
    var nextDateTime: LocalDateTime? = null

    if (index >= 0) {
        next = sortedToday[index]
        number = index + 1
        nextDay = now.dayOfWeek
        nextDateTime = LocalDateTime.of(now.toLocalDate(), next.start)
    } else {
        for (offset in 1..7L) {
            val date = now.toLocalDate().plusDays(offset)
            val lessons = schedule[date.dayOfWeek].orEmpty().sortedBy { it.start }
            if (lessons.isNotEmpty()) {
                next = lessons.first()
                number = 1
                nextDay = date.dayOfWeek
                nextDateTime = LocalDateTime.of(date, next.start)
                break
            }
        }
    }

    val minutes = nextDateTime?.let {
        maxOf(0L, (Duration.between(now, it).seconds + 59) / 60)
    }

    return LessonState(current, next, nextDay, number, minutes)
}

private fun DayOfWeek.fullName(): String = when (this) {
    DayOfWeek.MONDAY -> "Понедельник"
    DayOfWeek.TUESDAY -> "Вторник"
    DayOfWeek.WEDNESDAY -> "Среда"
    DayOfWeek.THURSDAY -> "Четверг"
    DayOfWeek.FRIDAY -> "Пятница"
    DayOfWeek.SATURDAY -> "Суббота"
    DayOfWeek.SUNDAY -> "Воскресенье"
}

private fun LocalTime.display(): String = "%02d:%02d".format(hour, minute)

class NextLessonWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val schedule = ScheduleStore.load(context)
        val state = computeState(schedule)
        provideContent {
            val bg = ColorProvider(Color(0xFF181A22))
            val blue = ColorProvider(Color(0xFF4BAAFF))
            val white = ColorProvider(Color.White)
            val gray = ColorProvider(Color(0xFF9A9DA8))

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(bg)
                    .cornerRadius(22.dp)
                    .padding(16.dp)
            ) {
                Text(
                    text = "СЛЕДУЮЩИЙ УРОК",
                    style = TextStyle(color = gray, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(GlanceModifier.height(10.dp))

                val lesson = state.next
                if (lesson != null) {
                    Text(
                        text = buildString {
                            append("${state.number ?: 1}-Й УРОК · ${state.nextDay?.fullName()}")
                            append(" · ${lesson.start.display()}–${lesson.end.display()}")
                        },
                        modifier = GlanceModifier
                            .background(ColorProvider(Color(0xFF252F43)))
                            .cornerRadius(12.dp)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        style = TextStyle(color = blue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    )
                    Spacer(GlanceModifier.height(16.dp))
                    Text(
                        text = lesson.subject,
                        style = TextStyle(color = white, fontSize = 25.sp, fontWeight = FontWeight.Bold),
                        maxLines = 2
                    )
                    Spacer(GlanceModifier.height(12.dp))
                    if (lesson.room.isNotBlank()) {
                        Row(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .background(ColorProvider(Color(0xFF292C36)))
                                .cornerRadius(13.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("➤", style = TextStyle(color = blue, fontSize = 17.sp, fontWeight = FontWeight.Bold))
                            Spacer(GlanceModifier.width(9.dp))
                            Text(
                                text = "Кабинет ${lesson.room}",
                                style = TextStyle(color = white, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(GlanceModifier.height(8.dp))
                    state.minutesUntil?.let {
                        Text(
                            text = if (it == 0L) "Урок уже начинается" else "Начало через $it мин.",
                            style = TextStyle(color = gray, fontSize = 12.sp)
                        )
                    }
                    state.current?.let {
                        Spacer(GlanceModifier.height(5.dp))
                        Text(
                            text = "Сейчас: ${it.subject}",
                            style = TextStyle(color = gray, fontSize = 11.sp),
                            maxLines = 1
                        )
                    }
                } else {
                    Spacer(GlanceModifier.height(18.dp))
                    Text(
                        text = "Расписание пусто",
                        style = TextStyle(color = white, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

class NextLessonReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextLessonWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val request = PeriodicWorkRequestBuilder<NextLessonWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "next_lesson_widget_updates",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        val initialRefresh = androidx.work.OneTimeWorkRequestBuilder<NextLessonWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "next_lesson_widget_refresh",
            androidx.work.ExistingWorkPolicy.REPLACE,
            initialRefresh
        )
    }

    override fun onDisabled(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork("next_lesson_widget_updates")
        super.onDisabled(context)
    }
}

class NextLessonWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        NextLessonWidget().updateAll(applicationContext)
        Result.success()
    } catch (exception: Exception) {
        Log.e(TAG, "Failed to update next lesson widget", exception)
        Result.retry()
    }

    private companion object {
        const val TAG = "NextLessonWorker"
    }
}
