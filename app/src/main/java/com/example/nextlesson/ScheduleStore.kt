package com.example.nextlesson

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalTime

data class Lesson(
    val id: String,
    val subject: String,
    val room: String,
    val start: LocalTime,
    val end: LocalTime
)

object ScheduleStore {
    private const val PREFERENCES = "lesson_schedule"
    private const val SCHEDULE_KEY = "weekly_schedule"
    private const val WIDGET_REFRESH_WORK = "next_lesson_widget_refresh"

    fun load(context: Context): Map<DayOfWeek, List<Lesson>> {
        val preferences = context.applicationContext
            .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val saved = preferences.getString(SCHEDULE_KEY, null)
        if (saved == null) {
            return defaultSchedule().also { persist(preferences, it) }
        }

        return decode(JSONArray(saved))
    }

    fun save(context: Context, schedule: Map<DayOfWeek, List<Lesson>>) {
        val preferences = context.applicationContext
            .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        persist(preferences, schedule)

        val refresh = OneTimeWorkRequestBuilder<NextLessonWorker>().build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            WIDGET_REFRESH_WORK,
            ExistingWorkPolicy.REPLACE,
            refresh
        )
    }

    private fun persist(
        preferences: android.content.SharedPreferences,
        schedule: Map<DayOfWeek, List<Lesson>>
    ) {
        val days = JSONArray()
        DayOfWeek.entries.forEach { day ->
            val lessons = JSONArray()
            schedule[day].orEmpty()
                .sortedBy { it.start }
                .forEach { lesson ->
                    lessons.put(
                        JSONObject()
                            .put("id", lesson.id)
                            .put("subject", lesson.subject)
                            .put("room", lesson.room)
                            .put("start", lesson.start.toString())
                            .put("end", lesson.end.toString())
                    )
                }
            days.put(JSONObject().put("day", day.name).put("lessons", lessons))
        }
        preferences.edit().putString(SCHEDULE_KEY, days.toString()).apply()
    }

    private fun decode(days: JSONArray): Map<DayOfWeek, List<Lesson>> {
        val schedule = DayOfWeek.entries.associateWith { emptyList<Lesson>() }.toMutableMap()
        for (dayIndex in 0 until days.length()) {
            val dayObject = days.getJSONObject(dayIndex)
            val day = DayOfWeek.valueOf(dayObject.getString("day"))
            val lessonsJson = dayObject.getJSONArray("lessons")
            schedule[day] = (0 until lessonsJson.length()).map { lessonIndex ->
                val lesson = lessonsJson.getJSONObject(lessonIndex)
                Lesson(
                    id = lesson.getString("id"),
                    subject = lesson.getString("subject"),
                    room = lesson.optString("room"),
                    start = LocalTime.parse(lesson.getString("start")),
                    end = LocalTime.parse(lesson.getString("end"))
                )
            }.sortedBy { it.start }
        }
        return schedule
    }

    private fun defaultSchedule(): Map<DayOfWeek, List<Lesson>> {
        fun lesson(id: String, subject: String, room: String, start: String, end: String) =
            Lesson(id, subject, room, LocalTime.parse(start), LocalTime.parse(end))

        return mapOf(
            DayOfWeek.MONDAY to listOf(
                lesson("mon-1", "Математика", "101", "08:30", "09:15"),
                lesson("mon-2", "Физика", "205", "09:25", "10:10"),
                lesson("mon-3", "История", "310", "10:30", "11:15")
            ),
            DayOfWeek.TUESDAY to listOf(
                lesson("tue-1", "Информатика", "112", "08:30", "09:15"),
                lesson("tue-2", "Литература", "214", "09:25", "10:10")
            ),
            DayOfWeek.WEDNESDAY to listOf(
                lesson("wed-1", "Химия", "306", "08:30", "09:15"),
                lesson("wed-2", "Алгебра", "101", "09:25", "10:10")
            ),
            DayOfWeek.THURSDAY to listOf(
                lesson("thu-1", "Английский", "220", "08:30", "09:15")
            ),
            DayOfWeek.FRIDAY to listOf(
                lesson("fri-1", "Физкультура", "Зал", "08:30", "09:15")
            ),
            DayOfWeek.SATURDAY to emptyList(),
            DayOfWeek.SUNDAY to emptyList()
        )
    }
}
