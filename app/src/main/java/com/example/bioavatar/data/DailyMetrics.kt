package com.example.bioavatar.data

import com.google.firebase.Timestamp

/**
 *
 * Сохраняется в Firestore при нажатии кнопки "Сохранить день"
 */
data class DailyMetrics(
    val date: String = "",              // "2026-01-15" - ключ для поиска
    val sleepHours: Float = 0f,         // из раздела Сон
    val sleepQuality: Int = 0,          // из раздела Сон (1-4)
    val sleepInterrupted: Boolean = false, // был ли прерывистым сон

    val stepsCount: Int = 0,            // из раздела Активность
    val workoutMinutes: Int = 0,        // из раздела Активность
    val activityDynamic: Int = 0,       // из раздела Активность (1-3)

    val mealsCount: Int = 0,            // из раздела Питание (0-4)
    val foodQuality: Int = 0,           // из раздела Питание (1-3)
    val enoughWater: Boolean = false,   // достаточно ли воды

    val moodLevel: Int = 0,             // из раздела Настроение (1-5)

    val bioCharge: Float = 0f,          // рассчитанный BioCharge


    val habitsData: Map<String, Boolean> = emptyMap(),

    val timestamp: Timestamp = Timestamp.now(),
    val savedAt: Long = System.currentTimeMillis()
)