package com.example.bioavatar

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bioavatar.data.DiaryEntrySnapshot
import com.example.bioavatar.data.HabitSnapshot
import com.example.bioavatar.repository.FirestoreRepository
import com.example.bioavatar.screens.Achievement
import com.example.bioavatar.screens.DiaryEntry
import com.example.bioavatar.screens.Habit
import com.example.bioavatar.screens.MainMood
import kotlinx.coroutines.launch
import java.util.*

class BioViewModel : ViewModel() {

    private val repository = FirestoreRepository()

    // ===== ДАННЫЕ (доступны для чтения из UI) =====
    var diaryEntries by mutableStateOf<List<DiaryEntry>>(emptyList())
        private set

    var habits by mutableStateOf<List<Habit>>(emptyList())
        private set

    // ===== СОСТОЯНИЕ ЗАГРУЗКИ =====
    var isLoadingDiary by mutableStateOf(false)
        private set

    var isLoadingHabits by mutableStateOf(false)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    // ===== ДАННЫЕ ДЛЯ АВАТАРА =====
    var sleepHours by mutableStateOf(7.5f)
    var sleepQuality by mutableStateOf(3)
    var sleepInterrupted by mutableStateOf(false)

    var stepsCount by mutableStateOf(8000)
    var workoutMinutes by mutableStateOf(0)
    var activityDynamic by mutableStateOf(2)

    var mealsCount by mutableStateOf(3)
    var foodQuality by mutableStateOf(2)
    var enoughWater by mutableStateOf(true)

    var moodLevel by mutableStateOf(4)

    var userId by mutableStateOf<String?>(null)
    var isSyncing by mutableStateOf(false)

    // Инициализация - загружаем данные при создании ViewModel
    init {
        loadHabits()
        loadDiaryEntries()
    }

    // ===== ВСПОМОГАТЕЛЬНЫЕ ФУНКЦИИ =====
    private fun isSameDay(date1: Long, date2: Long): Boolean {
        val cal1 = Calendar.getInstance().apply { timeInMillis = date1 }
        val cal2 = Calendar.getInstance().apply { timeInMillis = date2 }
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
    }

    // ===== ЗАГРУЗКА ДАННЫХ =====
    fun loadHabits() {
        viewModelScope.launch {
            isLoadingHabits = true
            errorMessage = null
            try {
                val result = repository.loadHabits()
                result.onSuccess { snapshots ->
                    if (snapshots.isNotEmpty()) {
                        habits = snapshots.map { snapshot ->
                            Habit(
                                id = snapshot.id,
                                name = snapshot.name,
                                isCompleted = snapshot.isCompleted,
                                priority = snapshot.priority,
                                xpReward = snapshot.xpReward,
                                streak = snapshot.streak,
                                completedDates = snapshot.completedDates
                            )
                        }
                    } else {
                        // Данные по умолчанию
                        habits = listOf(
                            Habit(1, "Выпить стакан воды утром", priority = 3, xpReward = 15),
                            Habit(2, "Сделать зарядку", priority = 3, xpReward = 20),
                            Habit(3, "Пройти 5000 шагов", priority = 2, xpReward = 15),
                            Habit(4, "Почитать книгу 15 минут", priority = 2, xpReward = 15),
                            Habit(5, "Медитация 5 минут", priority = 3, xpReward = 20)
                        )
                    }
                }.onFailure { e ->
                    errorMessage = e.message
                    habits = listOf(
                        Habit(1, "Выпить стакан воды утром", priority = 3, xpReward = 15),
                        Habit(2, "Сделать зарядку", priority = 3, xpReward = 20),
                        Habit(3, "Пройти 5000 шагов", priority = 2, xpReward = 15),
                        Habit(4, "Почитать книгу 15 минут", priority = 2, xpReward = 15),
                        Habit(5, "Медитация 5 минут", priority = 3, xpReward = 20)
                    )
                }
            } catch (e: Exception) {
                errorMessage = e.message
                habits = listOf(
                    Habit(1, "Выпить стакан воды утром", priority = 3, xpReward = 15),
                    Habit(2, "Сделать зарядку", priority = 3, xpReward = 20),
                    Habit(3, "Пройти 5000 шагов", priority = 2, xpReward = 15),
                    Habit(4, "Почитать книгу 15 минут", priority = 2, xpReward = 15),
                    Habit(5, "Медитация 5 минут", priority = 3, xpReward = 20)
                )
            }
            isLoadingHabits = false
        }
    }

    fun loadDiaryEntries() {
        viewModelScope.launch {
            isLoadingDiary = true
            errorMessage = null
            try {
                val result = repository.loadDiaryEntries()
                result.onSuccess { snapshots ->
                    if (snapshots.isNotEmpty()) {
                        diaryEntries = snapshots.map { snapshot ->
                            DiaryEntry(
                                id = snapshot.id,
                                date = Date(snapshot.timestamp),
                                mood = MainMood.values().find { it.value == snapshot.moodValue } ?: MainMood.NEUTRAL,
                                text = snapshot.text,
                                imageBase64 = snapshot.imageBase64
                            )
                        }.sortedByDescending { it.date }
                    } else {
                        diaryEntries = emptyList()
                    }
                }.onFailure { e ->
                    errorMessage = e.message
                }
            } catch (e: Exception) {
                errorMessage = e.message
            }
            isLoadingDiary = false
        }
    }

    // ===== ОПЕРАЦИИ С ПРИВЫЧКАМИ =====
    fun toggleHabit(habitId: Int) {
        val newHabits = habits.map { habit ->
            if (habit.id == habitId) {
                if (!habit.isCompleted) {
                    val today = System.currentTimeMillis()
                    val newDates = (habit.completedDates + today).sorted()
                    val newStreak = calculateStreakForDates(newDates)
                    habit.copy(
                        isCompleted = true,
                        completedDates = newDates,
                        streak = newStreak
                    )
                } else {
                    val today = System.currentTimeMillis()
                    val newDates = habit.completedDates.filter {
                        !isSameDay(it, today)
                    }
                    val newStreak = calculateStreakForDates(newDates)
                    habit.copy(
                        isCompleted = false,
                        completedDates = newDates,
                        streak = newStreak
                    )
                }
            } else {
                habit
            }
        }
        habits = newHabits
        saveHabitsToFirestore()
    }

    fun addHabit(name: String, priority: Int) {
        val xp = when (priority) {
            3 -> 20
            2 -> 15
            else -> 10
        }
        val newHabit = Habit(
            id = (habits.maxOfOrNull { it.id } ?: 0) + 1,
            name = name,
            priority = priority,
            xpReward = xp
        )
        habits = habits + newHabit
        saveHabitsToFirestore()
    }

    fun deleteHabit(habitId: Int) {
        habits = habits.filter { it.id != habitId }
        saveHabitsToFirestore()
    }

    private fun calculateStreakForDates(dates: List<Long>): Int {
        if (dates.isEmpty()) return 0
        val sorted = dates.sorted().reversed()
        var streak = 1
        val calendar = Calendar.getInstance()
        for (i in 0 until sorted.size - 1) {
            calendar.timeInMillis = sorted[i]
            val prevCalendar = Calendar.getInstance().apply { timeInMillis = sorted[i + 1] }
            if (calendar.get(Calendar.DAY_OF_YEAR) - prevCalendar.get(Calendar.DAY_OF_YEAR) == 1 &&
                calendar.get(Calendar.YEAR) == prevCalendar.get(Calendar.YEAR)
            ) {
                streak++
            } else break
        }
        return streak
    }

    private fun saveHabitsToFirestore() {
        viewModelScope.launch {
            try {
                val snapshots = habits.map { habit ->
                    HabitSnapshot(
                        id = habit.id,
                        name = habit.name,
                        isCompleted = habit.isCompleted,
                        priority = habit.priority,
                        xpReward = habit.xpReward,
                        streak = habit.streak,
                        completedDates = habit.completedDates
                    )
                }
                repository.saveHabits(snapshots)
            } catch (e: Exception) {
                errorMessage = e.message
            }
        }
    }

    // ===== ОПЕРАЦИИ С ДНЕВНИКОМ =====
    fun addDiaryEntry(mood: MainMood, text: String, imageBase64: String?) {
        val newEntry = DiaryEntry(
            id = (diaryEntries.maxOfOrNull { it.id } ?: -1) + 1,
            date = Date(),
            mood = mood,
            text = text,
            imageBase64 = imageBase64
        )
        diaryEntries = listOf(newEntry) + diaryEntries
        moodLevel = mood.value
        saveDiaryEntriesToFirestore()
    }

    fun updateDiaryEntry(entry: DiaryEntry) {
        diaryEntries = diaryEntries.map { if (it.id == entry.id) entry else it }
        saveDiaryEntriesToFirestore()
    }

    fun deleteDiaryEntry(entryId: Int) {
        diaryEntries = diaryEntries.filter { it.id != entryId }
        saveDiaryEntriesToFirestore()
    }

    private fun saveDiaryEntriesToFirestore() {
        viewModelScope.launch {
            try {
                val snapshots = diaryEntries.map { entry ->
                    DiaryEntrySnapshot(
                        id = entry.id,
                        timestamp = entry.date.time,
                        moodValue = entry.mood.value,
                        moodEmoji = entry.mood.emoji,
                        text = entry.text,
                        imageBase64 = entry.imageBase64
                    )
                }
                repository.saveDiaryEntries(snapshots)
            } catch (e: Exception) {
                errorMessage = e.message
            }
        }
    }

    // ===== ДОСТИЖЕНИЯ И XP =====

    /**
     * Начисляет XP и обновляет Firebase
     */
    fun addXP(xpAmount: Int, onSuccess: (() -> Unit)? = null) {
        viewModelScope.launch {
            val result = repository.updateUserXP(xpAmount)
            result.onSuccess { newTotalXP ->
                loadUserDataFromFirebase()
                onSuccess?.invoke()
            }.onFailure { e ->
                errorMessage = e.message
            }
        }
    }

    /**
     * Загружает данные пользователя из Firebase
     */
    fun loadUserDataFromFirebase() {
        viewModelScope.launch {
            Log.d("BioViewModel", "Данные пользователя обновлены")
        }
    }

    /**
     * Проверяет и сохраняет новые достижения
     */
    suspend fun checkAndSaveAchievements(
        currentAchievements: List<Achievement>,
        onNewAchievement: ((String) -> Unit)? = null
    ) {
        val unlockedIds = repository.loadUnlockedAchievements().getOrNull() ?: emptySet()

        for (achievement in currentAchievements) {
            if (achievement.isUnlocked && achievement.id !in unlockedIds) {
                repository.saveUnlockedAchievement(achievement.id, achievement.name)
                onNewAchievement?.invoke(achievement.name)
            }
        }
    }

    // ===== ВЫЧИСЛЕНИЯ ДЛЯ АВАТАРА =====
    val sleepScore: Float
        get() {
            var score = 0f
            score += when {
                sleepHours >= 7 && sleepHours <= 9 -> 50f
                sleepHours >= 6.5f && sleepHours < 7 -> 40f
                sleepHours > 9 && sleepHours <= 10 -> 40f
                sleepHours >= 6f && sleepHours < 6.5f -> 30f
                sleepHours > 10 && sleepHours <= 11 -> 30f
                sleepHours >= 5.5f && sleepHours < 6 -> 20f
                sleepHours > 11 && sleepHours <= 12 -> 20f
                sleepHours >= 5f && sleepHours < 5.5f -> 10f
                sleepHours > 12 -> 10f
                else -> 0f
            }
            score += when (sleepQuality) {
                1 -> if (sleepInterrupted) 5f else 10f
                2 -> if (sleepInterrupted) 10f else 15f
                3 -> if (sleepInterrupted) 20f else 25f
                4 -> if (sleepInterrupted) 25f else 30f
                else -> 0f
            }
            return minOf(score, 100f)
        }

    val activityScore: Float
        get() {
            var score = 0f
            score += when {
                stepsCount >= 10000 -> 40f
                stepsCount >= 8000 -> 35f
                stepsCount >= 5000 -> 25f
                stepsCount >= 3000 -> 15f
                else -> 5f
            }
            score += when {
                workoutMinutes >= 60 -> 40f
                workoutMinutes >= 30 -> 30f
                workoutMinutes > 0 -> 20f
                else -> 0f
            }
            score += when (activityDynamic) {
                1 -> 0f
                2 -> 10f
                3 -> 20f
                else -> 0f
            }
            return minOf(score, 100f)
        }

    val foodScore: Float
        get() {
            var score = 0f
            score += when (mealsCount) {
                0 -> 10f
                1 -> 10f
                2 -> 30f
                3 -> 50f
                else -> 40f
            }
            score += when (foodQuality) {
                1 -> 10f
                2 -> 25f
                3 -> 40f
                else -> 0f
            }
            score += if (enoughWater) 10f else 0f
            return minOf(score, 100f)
        }

    val moodScore: Float = when (moodLevel) {
        1 -> 20f
        2 -> 40f
        3 -> 60f
        4 -> 80f
        5 -> 100f
        else -> 60f
    }

    val totalBioCharge: Float
        get() {
            var charge = (0.30f * sleepScore) + (0.25f * activityScore) +
                    (0.25f * foodScore) + (0.20f * moodScore)
            val highScores = listOf(sleepScore, activityScore, foodScore, moodScore)
                .count { it > 65f }
            if (highScores >= 3) charge = minOf(charge + 5f, 100f)
            return minOf(charge, 100f)
        }

    val avatarEmotion: AvatarEmotion
        get() {
            val charge = totalBioCharge
            val hasCriticalLow = listOf(sleepScore, activityScore, foodScore, moodScore)
                .any { it < 30f }
            return when {
                hasCriticalLow || charge < 20 -> AvatarEmotion.CRITICAL
                charge < 50 -> AvatarEmotion.SAD
                charge < 70 -> AvatarEmotion.NEUTRAL
                charge < 90 -> AvatarEmotion.HAPPY
                else -> AvatarEmotion.EXCITED
            }
        }

    val dopamineText: String = when {
        totalBioCharge >= 90 -> "Отлично! Уровень Дофамина +20%"
        totalBioCharge >= 70 -> "Хорошо! Уровень Дофамина +15%"
        totalBioCharge >= 50 -> "Нормально. Уровень Дофамина +5%"
        else -> "Требует внимания. Уровень Дофамина -10%"
    }
}

enum class AvatarEmotion { CRITICAL, SAD, NEUTRAL, HAPPY, EXCITED }