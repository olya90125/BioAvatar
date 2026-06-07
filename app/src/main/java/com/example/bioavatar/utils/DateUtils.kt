package com.example.bioavatar.utils

import java.text.SimpleDateFormat
import java.util.*

object DateUtils {
    private val dateFormat = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
    private val calendar = Calendar.getInstance()

    /**
     * Проверяет, что две даты (в миллисекундах) - один и тот же день
     */
    fun isSameDay(date1: Long, date2: Long): Boolean {
        calendar.timeInMillis = date1
        val year1 = calendar.get(Calendar.YEAR)
        val day1 = calendar.get(Calendar.DAY_OF_YEAR)

        calendar.timeInMillis = date2
        val year2 = calendar.get(Calendar.YEAR)
        val day2 = calendar.get(Calendar.DAY_OF_YEAR)

        return year1 == year2 && day1 == day2
    }

    /**
     * Возвращает дату в формате "yyyyMMdd" для сравнений
     */
    fun getDateKey(timestamp: Long): String {
        return dateFormat.format(Date(timestamp))
    }

    /**
     * Возвращает текущую дату в миллисекундах (начало дня)
     */
    fun getStartOfDay(timestamp: Long = System.currentTimeMillis()): Long {
        calendar.timeInMillis = timestamp
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /**
     * Проверяет, был ли habit выполнен в указанный день
     */
    fun isCompletedOnDay(completedDates: List<Long>, dayTimestamp: Long): Boolean {
        return completedDates.any { isSameDay(it, dayTimestamp) }
    }

    /**
     * Рассчитывает текущую серию (дни подряд, когда выполнена хотя бы одна привычка)
     */
    fun calculateGlobalStreak(habits: List<com.example.bioavatar.screens.Habit>): Int {
        var streak = 0
        var checkDate = System.currentTimeMillis()

        while (true) {
            var hasAnyHabitCompleted = false
            for (habit in habits) {
                if (isCompletedOnDay(habit.completedDates, checkDate)) {
                    hasAnyHabitCompleted = true
                    break
                }
            }

            if (hasAnyHabitCompleted) {
                streak++
                // Переходим к предыдущему дню
                checkDate -= 24 * 60 * 60 * 1000L
            } else {
                break
            }
        }

        return streak
    }

    /**
     * Форматирует дату для отображения
     */
    fun formatDate(timestamp: Long, pattern: String = "dd.MM.yyyy"): String {
        return SimpleDateFormat(pattern, Locale("ru")).format(Date(timestamp))
    }
}