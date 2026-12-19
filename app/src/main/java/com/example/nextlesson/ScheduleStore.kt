package com.example.nextlesson

import android.content.Context
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.DateTimeException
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
        val saved = try {
            preferences.getString(SCHEDULE_KEY, null)
        } catch (exception: ClassCastException) {
            Log.w(TAG, "Saved schedule has an unexpected value type; resetting it", exception)
            return resetToEmpty(preferences)
        }
        if (saved == null) {
            return defaultSchedule().also { persist(preferences, it) }
        }

        return try {
            decode(JSONArray(saved))
        } catch (exception: JSONException) {
            Log.w(TAG, "Saved schedule is invalid; resetting it", exception)
            resetToEmpty(preferences)
        } catch (exception: IllegalArgumentException) {
            Log.w(TAG, "Saved schedule contains an unknown day; resetting it", exception)
            resetToEmpty(preferences)
        } catch (exception: DateTimeException) {
            Log.w(TAG, "Saved schedule contains an invalid time; resetting it", exception)
            resetToEmpty(preferences)
        }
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

    private fun resetToEmpty(
        preferences: android.content.SharedPreferences
    ): Map<DayOfWeek, List<Lesson>> =
        DayOfWeek.entries.associateWith { emptyList<Lesson>() }.also { persist(preferences, it) }

    private const val TAG = "ScheduleStore"

    private fun defaultSchedule(): Map<DayOfWeek, List<Lesson>> {
        fun lesson(id: String, subject: String, room: String, start: String, end: String) =
            Lesson(id, subject, room, LocalTime.parse(start), LocalTime.parse(end))

        return mapOf(
            DayOfWeek.MONDAY to listOf(
                lesson("mon-1", "Разговоры о важном", "Б204", "08:00", "08:40"),
                lesson("mon-2", "Биология", "Б105", "08:55", "09:35"),
                lesson("mon-3", "Практическая информатика", "В108", "09:55", "10:35"),
                lesson("mon-4", "Химия", "Б204", "10:55", "11:35"),
                lesson("mon-5", "Литература", "Б204", "11:45", "12:25"),
                lesson("mon-6", "Английский язык", "В308 / Б105", "12:40", "13:20"),
                lesson("mon-7", "Математика", "Б202", "13:35", "14:15"),
                lesson("mon-8", "Русский язык: за границами учебника", "Б204", "14:30", "15:10"),
                lesson("mon-9", "ОБЗР", "Б204", "15:30", "16:10")
            ),
            DayOfWeek.TUESDAY to listOf(
                lesson("tue-1", "Биология", "Б204", "08:00", "08:40"),
                lesson("tue-2", "История", "Б204", "08:55", "09:35"),
                lesson("tue-3", "Русский язык", "Б204", "09:55", "10:35"),
                lesson("tue-4", "Обществознание", "Б105", "10:55", "11:35"),
                lesson("tue-5", "Физкультура", "С3", "11:45", "12:25"),
                lesson("tue-6", "Физика", "В305", "12:40", "13:20"),
                lesson("tue-7", "География", "Б204", "13:35", "14:15"),
                lesson("tue-8", "Практикум по математике", "Б206", "14:30", "15:10")
            ),
            DayOfWeek.WEDNESDAY to listOf(
                lesson("wed-1", "Английский язык", "Б204 / Б201", "08:00", "08:40"),
                lesson("wed-2", "Шаг в медицину / Общая биология", "Б105 / Б205", "08:55", "09:35"),
                lesson("wed-3", "Шаг в медицину / Химия (орг. и неорг.)", "Б105 / В305", "09:55", "10:35"),
                lesson("wed-4", "Литература", "Б204", "10:55", "11:35"),
                lesson("wed-5", "Химия", "Б204", "11:45", "12:25"),
                lesson("wed-6", "Информатика", "В108", "12:40", "13:20"),
                lesson("wed-7", "Математика", "Б204", "13:35", "14:15"),
                lesson("wed-8", "Функциональная грамотность", "Б204", "14:30", "15:10"),
                lesson("wed-9", "Классный час", "Б204", "15:30", "16:10")
            ),
            DayOfWeek.THURSDAY to listOf(
                lesson("thu-1", "Обществознание", "Б204", "08:00", "08:40"),
                lesson("thu-2", "История", "Б204", "08:55", "09:35"),
                lesson("thu-3", "Русский язык", "Б204", "09:55", "10:35"),
                lesson("thu-4", "Математика", "Б204", "10:55", "11:35"),
                lesson("thu-5", "Физкультура", "С3", "11:45", "12:25"),
                lesson("thu-6", "Физика", "В305", "12:40", "13:20"),
                lesson("thu-7", "Россия — мои горизонты", "Б204", "13:35", "14:15"),
                lesson("thu-8", "Решение математических задач", "Б204", "14:30", "15:10")
            ),
            DayOfWeek.FRIDAY to listOf(
                lesson("fri-1", "Литература", "Б204", "08:00", "08:40"),
                lesson("fri-2", "Биология в медицине", "Б105", "08:55", "09:35"),
                lesson("fri-3", "Биология", "Б105", "09:55", "10:35"),
                lesson("fri-4", "Химия", "Б204", "10:55", "11:35"),
                lesson("fri-5", "Химия в теории и практике", "Б204", "11:45", "12:25"),
                lesson("fri-6", "Математика", "Б204", "12:40", "13:20"),
                lesson("fri-7", "Математика", "Б204", "13:35", "14:15"),
                lesson("fri-8", "Английский язык", "Б205 / Б306", "14:30", "15:10")
            ),
            DayOfWeek.SATURDAY to emptyList(),
            DayOfWeek.SUNDAY to emptyList()
        )
    }
}
