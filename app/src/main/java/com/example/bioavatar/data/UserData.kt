package com.example.bioavatar.data

import com.google.firebase.Timestamp

data class UserData(
    val userId: String = "",
    val name: String = "Пользователь",
    val email: String = "",
    val avatarBase64: String? = null,
    val totalXP: Int = 0,
    val level: Int = 1,
    val createdAt: Timestamp = Timestamp.now(),
    val lastLogin: Timestamp = Timestamp.now(),
    val bestStreak: Int = 0
)

// Для сохранения привычки в БД
data class HabitSnapshot(
    val id: Int,
    val name: String,
    val isCompleted: Boolean,
    val priority: Int,
    val xpReward: Int,
    val streak: Int,
    val completedDates: List<Long>,
    val date: Timestamp = Timestamp.now()
)

// Для сохранения записи дневника
data class DiaryEntrySnapshot(
    val id: Int,
    val timestamp: Long,
    val moodValue: Int,
    val moodEmoji: String,
    val text: String,
    val imageBase64: String?,
    val date: Timestamp = Timestamp.now()
)

// Для ежедневной аналитики
data class DailyAnalyticsSnapshot(
    val date: String, // "2024-01-15"
    val bioCharge: Int,
    val sleepScore: Float,
    val activityScore: Float,
    val foodScore: Float,
    val moodScore: Float,
    val steps: Int,
    val sleepHours: Float,
    val timestamp: Timestamp = Timestamp.now()
)
