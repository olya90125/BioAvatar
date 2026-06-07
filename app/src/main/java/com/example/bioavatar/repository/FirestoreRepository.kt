package com.example.bioavatar.repository

import android.util.Log
import com.example.bioavatar.data.DailyAnalyticsSnapshot
import com.example.bioavatar.data.DailyMetrics
import com.example.bioavatar.data.DiaryEntrySnapshot
import com.example.bioavatar.data.HabitSnapshot
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class FirestoreRepository {
    private val firestore = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private val userId: String?
        get() = auth.currentUser?.uid

    // Сохраняем привычки
    suspend fun saveHabits(habits: List<HabitSnapshot>): Result<Unit> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            val data = hashMapOf(
                "habits" to habits.map { habit ->
                    hashMapOf(
                        "id" to habit.id,
                        "name" to habit.name,
                        "isCompleted" to habit.isCompleted,
                        "priority" to habit.priority,
                        "xpReward" to habit.xpReward,
                        "streak" to habit.streak,
                        "completedDates" to habit.completedDates
                    )
                },
                "updatedAt" to com.google.firebase.Timestamp.now()
            )
            firestore.collection("users")
                .document(uid)
                .collection("habits")
                .document("current")
                .set(data)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("Firestore", "Save habits error", e)
            Result.failure(e)
        }
    }

    // Загружаем привычки
    suspend fun loadHabits(): Result<List<HabitSnapshot>> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            val document = firestore.collection("users")
                .document(uid)
                .collection("habits")
                .document("current")
                .get()
                .await()

            val habitsData = document.get("habits") as? List<Map<String, Any>> ?: emptyList()
            val result = mutableListOf<HabitSnapshot>()

            for (habitMap in habitsData) {
                val id = (habitMap["id"] as? Long)?.toInt() ?: 0
                val name = habitMap["name"] as? String ?: ""
                val isCompleted = habitMap["isCompleted"] as? Boolean ?: false
                val priority = (habitMap["priority"] as? Long)?.toInt() ?: 2
                val xpReward = (habitMap["xpReward"] as? Long)?.toInt() ?: 10
                val streak = (habitMap["streak"] as? Long)?.toInt() ?: 0
                val completedDates = habitMap["completedDates"] as? List<Long> ?: emptyList()

                result.add(HabitSnapshot(id, name, isCompleted, priority, xpReward, streak, completedDates))
            }

            Result.success(result)
        } catch (e: Exception) {
            Log.e("Firestore", "Load habits error", e)
            Result.success(emptyList())
        }
    }

    // Сохраняем записи дневника
    suspend fun saveDiaryEntries(entries: List<DiaryEntrySnapshot>): Result<Unit> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            val data = hashMapOf(
                "entries" to entries.map { entry ->
                    hashMapOf(
                        "id" to entry.id,
                        "timestamp" to entry.timestamp,
                        "moodValue" to entry.moodValue,
                        "moodEmoji" to entry.moodEmoji,
                        "text" to entry.text,
                        "imageBase64" to entry.imageBase64
                    )
                },
                "updatedAt" to com.google.firebase.Timestamp.now()
            )
            firestore.collection("users")
                .document(uid)
                .collection("diary")
                .document("entries")
                .set(data)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("Firestore", "Save diary error", e)
            Result.failure(e)
        }
    }

    // Загружаем записи дневника
    suspend fun loadDiaryEntries(): Result<List<DiaryEntrySnapshot>> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            val document = firestore.collection("users")
                .document(uid)
                .collection("diary")
                .document("entries")
                .get()
                .await()

            val entriesData = document.get("entries") as? List<Map<String, Any>> ?: emptyList()
            val result = mutableListOf<DiaryEntrySnapshot>()

            for (entryMap in entriesData) {
                val id = (entryMap["id"] as? Long)?.toInt() ?: 0
                val timestamp = entryMap["timestamp"] as? Long ?: 0
                val moodValue = (entryMap["moodValue"] as? Long)?.toInt() ?: 3
                val moodEmoji = entryMap["moodEmoji"] as? String ?: "😐"
                val text = entryMap["text"] as? String ?: ""
                val imageBase64 = entryMap["imageBase64"] as? String

                result.add(DiaryEntrySnapshot(id, timestamp, moodValue, moodEmoji, text, imageBase64))
            }

            Result.success(result)
        } catch (e: Exception) {
            Log.e("Firestore", "Load diary error", e)
            Result.success(emptyList())
        }
    }

    // Сохраняем ежедневную аналитику
    suspend fun saveDailyAnalytics(analytics: DailyAnalyticsSnapshot): Result<Unit> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            firestore.collection("users")
                .document(uid)
                .collection("analytics")
                .document(analytics.date)
                .set(analytics)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("Firestore", "Save analytics error", e)
            Result.failure(e)
        }
    }

    // Загружаем аналитику за период
    suspend fun loadAnalytics(startDate: String, endDate: String): Result<List<DailyAnalyticsSnapshot>> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            val snapshot = firestore.collection("users")
                .document(uid)
                .collection("analytics")
                .whereGreaterThanOrEqualTo("date", startDate)
                .whereLessThanOrEqualTo("date", endDate)
                .get()
                .await()

            val result = snapshot.documents.mapNotNull { doc ->
                doc.toObject(DailyAnalyticsSnapshot::class.java)
            }
            Result.success(result)
        } catch (e: Exception) {
            Log.e("Firestore", "Load analytics error", e)
            Result.success(emptyList())
        }
    }

    // Обновляем XP пользователя
    suspend fun updateUserXP(xpGained: Int): Result<Int> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            val userDoc = firestore.collection("users").document(uid)

            val newXP = firestore.runTransaction { transaction ->
                val snapshot = transaction.get(userDoc)
                val currentXP = snapshot.getLong("totalXP")?.toInt() ?: 0
                val updatedXP = currentXP + xpGained
                val newLevel = 1 + (updatedXP / 100)

                transaction.update(userDoc, "totalXP", updatedXP)
                transaction.update(userDoc, "level", newLevel)

                updatedXP
            }.await()

            Result.success(newXP)
        } catch (e: Exception) {
            Log.e("Firestore", "Update user XP error", e)
            Result.failure(e)
        }
    }

    // ==================== НОВЫЕ МЕТОДЫ ДЛЯ DailyMetrics ====================

    /**
     * Сохраняет показатели дня в Firestore
     */
    suspend fun saveDailyMetrics(metrics: DailyMetrics): Result<Unit> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            firestore.collection("users")
                .document(uid)
                .collection("daily_metrics")
                .document(metrics.date)
                .set(metrics)
                .await()
            Log.d("Firestore", "✅ Сохранены показатели за ${metrics.date}")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("Firestore", "Ошибка сохранения daily_metrics: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Загружает показатели за период
     */
    suspend fun loadDailyMetrics(startDate: String, endDate: String): Result<List<DailyMetrics>> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            val snapshot = firestore.collection("users")
                .document(uid)
                .collection("daily_metrics")
                .whereGreaterThanOrEqualTo("date", startDate)
                .whereLessThanOrEqualTo("date", endDate)
                .orderBy("date")
                .get()
                .await()

            val result = snapshot.documents.mapNotNull { doc ->
                doc.toObject(DailyMetrics::class.java)
            }
            Log.d("Firestore", "✅ Загружено ${result.size} записей аналитики")
            Result.success(result)
        } catch (e: Exception) {
            Log.e("Firestore", "Ошибка загрузки daily_metrics: ${e.message}")
            Result.success(emptyList())
        }
    }

    /**
     * Проверяет, сохранены ли уже показатели за сегодня
     */
    suspend fun isTodayMetricsSaved(): Boolean {
        return try {
            val uid = userId ?: return false
            val format = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            val today = format.format(java.util.Date())
            val document = firestore.collection("users")
                .document(uid)
                .collection("daily_metrics")
                .document(today)
                .get()
                .await()
            document.exists()
        } catch (e: Exception) {
            Log.e("Firestore", "Ошибка проверки: ${e.message}")
            false
        }
    }

    suspend fun saveUnlockedAchievement(achievementId: Int, achievementName: String): Result<Unit> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            val data = hashMapOf(
                "achievementId" to achievementId,
                "achievementName" to achievementName,
                "unlockedAt" to com.google.firebase.Timestamp.now()
            )
            firestore.collection("users")
                .document(uid)
                .collection("achievements")
                .document(achievementId.toString())
                .set(data)
                .await()
            Log.d("Firestore", "✅ Достижение '$achievementName' сохранено")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("Firestore", "Ошибка сохранения достижения: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun loadUnlockedAchievements(): Result<Set<Int>> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            val snapshot = firestore.collection("users")
                .document(uid)
                .collection("achievements")
                .get()
                .await()

            val unlockedIds = snapshot.documents.mapNotNull { doc ->
                doc.getLong("achievementId")?.toInt()
            }.toSet()

            Log.d("Firestore", "✅ Загружено ${unlockedIds.size} достижений")
            Result.success(unlockedIds)
        } catch (e: Exception) {
            Log.e("Firestore", "Ошибка загрузки достижений: ${e.message}")
            Result.success(emptySet())
        }
    }

    suspend fun updateBestStreak(currentStreak: Int): Result<Unit> {
        return try {
            val uid = userId ?: throw Exception("Пользователь не авторизован")
            val userDoc = firestore.collection("users").document(uid)

            firestore.runTransaction { transaction ->
                val snapshot = transaction.get(userDoc)
                val currentBestStreak = snapshot.getLong("bestStreak")?.toInt() ?: 0
                if (currentStreak > currentBestStreak) {
                    transaction.update(userDoc, "bestStreak", currentStreak)
                }
            }.await()

            Log.d("Firestore", "✅ Рекордная серия обновлена: $currentStreak")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("Firestore", "Ошибка обновления bestStreak: ${e.message}")
            Result.failure(e)
        }
    }
}