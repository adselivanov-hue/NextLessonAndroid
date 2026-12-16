package com.example.nextlesson

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.UUID

class MainActivity : Activity() {
    private lateinit var content: LinearLayout
    private var schedule: Map<DayOfWeek, List<Lesson>> = emptyMap()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        schedule = ScheduleStore.load(this)
        showSchedule()
    }

    private fun showSchedule() {
        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(24, 26, 34))
            isFillViewport = true
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(28))
        }
        scrollView.addView(content)

        content.addView(label("Расписание уроков", 27f, Color.WHITE, bold = true))
        content.addView(label("Уроки повторяются каждую неделю. Добавляйте, изменяйте или удаляйте занятия.", 15f, Color.LTGRAY).apply {
            setPadding(0, dp(8), 0, dp(18))
        })

        DayOfWeek.entries.forEach { day ->
            val dayCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = roundedBackground(Color.rgb(37, 47, 67), 16)
            }
            val header = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
            header.addView(label(day.fullName(), 18f, Color.WHITE, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
            header.addView(button("+ Добавить") { showLessonDialog(day) })
            dayCard.addView(header)

            val lessons = schedule[day].orEmpty()
            if (lessons.isEmpty()) {
                dayCard.addView(label("Уроков нет", 14f, Color.LTGRAY).apply {
                    setPadding(0, dp(8), 0, dp(2))
                })
            } else {
                lessons.sortedBy { it.start }.forEach { lesson ->
                    dayCard.addView(createLessonRow(day, lesson))
                }
            }
            content.addView(dayCard, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(12)
            })
        }

        content.addView(label("Виджет «Следующий урок» обновляется автоматически при изменении расписания.", 13f, Color.LTGRAY).apply {
            setPadding(0, dp(4), 0, dp(8))
        })
        setContentView(scrollView)
    }

    private fun createLessonRow(day: DayOfWeek, lesson: Lesson): View =
        LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(4))

            val details = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
            }
            details.addView(label(lesson.subject, 16f, Color.WHITE, bold = true))
            val room = lesson.room.takeIf { it.isNotBlank() }?.let { " · Кабинет $it" }.orEmpty()
            details.addView(label("${lesson.start.display()}–${lesson.end.display()}$room", 13f, Color.LTGRAY).apply {
                setPadding(0, dp(3), 0, 0)
            })
            addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            addView(button("Изм.") { showLessonDialog(day, lesson) })
            addView(button("Удалить") { confirmDelete(day, lesson) })
        }

    private fun showLessonDialog(day: DayOfWeek, existing: Lesson? = null) {
        var start = existing?.start ?: LocalTime.of(8, 30)
        var end = existing?.end ?: LocalTime.of(9, 15)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val subjectInput = EditText(this).apply {
            hint = "Название предмета"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine(true)
            setText(existing?.subject.orEmpty())
        }
        val roomInput = EditText(this).apply {
            hint = "Кабинет (необязательно)"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            setText(existing?.room.orEmpty())
        }
        form.addView(subjectInput)
        form.addView(roomInput)
        val startButton = button("Начало: ${start.display()}") { pickerButton ->
            TimePickerDialog(this, { _, hour, minute ->
                start = LocalTime.of(hour, minute)
                pickerButton.text = "Начало: ${start.display()}"
            }, start.hour, start.minute, true).show()
        }
        val endButton = button("Окончание: ${end.display()}") { pickerButton ->
            TimePickerDialog(this, { _, hour, minute ->
                end = LocalTime.of(hour, minute)
                pickerButton.text = "Окончание: ${end.display()}"
            }, end.hour, end.minute, true).show()
        }
        form.addView(startButton)
        form.addView(endButton)

        val dialog = AlertDialog.Builder(this)
            .setTitle("${if (existing == null) "Добавить урок" else "Изменить урок"} · ${day.fullName()}")
            .setView(form)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val subject = subjectInput.text.toString().trim()
                when {
                    subject.isEmpty() -> toast("Введите название предмета")
                    !start.isBefore(end) -> toast("Время окончания должно быть позже времени начала")
                    overlaps(day, start, end, existing?.id) -> toast("Время урока пересекается с другим занятием")
                    else -> {
                        val lesson = Lesson(
                            id = existing?.id ?: UUID.randomUUID().toString(),
                            subject = subject,
                            room = roomInput.text.toString().trim(),
                            start = start,
                            end = end
                        )
                        schedule = schedule.toMutableMap().apply {
                            this[day] = (this[day].orEmpty()
                                .filterNot { it.id == lesson.id } + lesson)
                                .sortedBy { it.start }
                        }
                        ScheduleStore.save(this, schedule)
                        dialog.dismiss()
                        showSchedule()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun overlaps(day: DayOfWeek, start: LocalTime, end: LocalTime, excludeId: String?): Boolean =
        schedule[day].orEmpty().any { lesson ->
            lesson.id != excludeId && start < lesson.end && end > lesson.start
        }

    private fun confirmDelete(day: DayOfWeek, lesson: Lesson) {
        AlertDialog.Builder(this)
            .setTitle("Удалить урок?")
            .setMessage(lesson.subject)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Удалить") { _, _ ->
                schedule = schedule.toMutableMap().apply {
                    this[day] = this[day].orEmpty().filterNot { it.id == lesson.id }
                }
                ScheduleStore.save(this, schedule)
                showSchedule()
            }
            .show()
    }

    private fun button(text: String, onClick: (Button) -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 12f
            minHeight = dp(40)
            minWidth = 0
            setPadding(dp(6), 0, dp(6), 0)
            setOnClickListener { onClick(this) }
        }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun roundedBackground(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
