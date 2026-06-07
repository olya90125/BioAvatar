package com.example.bioavatar.utils

import android.content.Context
import android.util.Log
import com.example.bioavatar.screens.DiaryEntry
import com.example.bioavatar.screens.Habit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ExportManager {

    /**
     * Экспортирует все данные в JSON строку
     */
    fun exportAllData(
        habits: List<Habit>,
        diaryEntries: List<DiaryEntry>,
        userData: Map<String, Any>?
    ): String {
        val rootObject = JSONObject()

        // Данные пользователя
        val userObject = JSONObject().apply {
            put("name", userData?.get("name") as? String ?: "")
            put("email", userData?.get("email") as? String ?: "")
            put("level", userData?.get("level") as? Long ?: 1)
            put("totalXP", userData?.get("totalXP") as? Long ?: 0)
            put("bestStreak", userData?.get("bestStreak") as? Long ?: 0)
        }
        rootObject.put("userProfile", userObject)

        // Привычки
        val habitsArray = JSONArray()
        for (habit in habits) {
            val habitObject = JSONObject().apply {
                put("id", habit.id)
                put("name", habit.name)
                put("isCompleted", habit.isCompleted)
                put("priority", habit.priority)
                put("xpReward", habit.xpReward)
                put("streak", habit.streak)
                put("completedDates", JSONArray(habit.completedDates))
            }
            habitsArray.put(habitObject)
        }
        rootObject.put("habits", habitsArray)

        // Записи дневника
        val diaryArray = JSONArray()
        for (entry in diaryEntries) {
            val entryObject = JSONObject().apply {
                put("id", entry.id)
                put("timestamp", entry.date.time)
                put("moodValue", entry.mood.value)
                put("moodEmoji", entry.mood.emoji)
                put("text", entry.text)
                entry.imageBase64?.let { put("imageBase64", it) }
            }
            diaryArray.put(entryObject)
        }
        rootObject.put("diaryEntries", diaryArray)

        rootObject.put("exportDate", System.currentTimeMillis())
        rootObject.put("appVersion", "1.0")

        return rootObject.toString(2)
    }

    /**
     * Сохраняет JSON строку в файл
     */
    fun saveJsonToFile(context: Context, jsonString: String): String {
        val fileName = "bioavatar_export_${System.currentTimeMillis()}.json"
        val file = java.io.File(context.getExternalFilesDir(null), fileName)
        file.writeText(jsonString)
        Log.d("ExportManager", "✅ Экспорт сохранён: ${file.absolutePath}")
        return fileName
    }
}