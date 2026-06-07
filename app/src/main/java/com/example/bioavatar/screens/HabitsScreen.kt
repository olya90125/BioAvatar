package com.example.bioavatar.screens

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.bioavatar.BioViewModel
import com.example.bioavatar.ui.theme.*
import com.example.bioavatar.data.HabitSnapshot
import com.example.bioavatar.repository.FirestoreRepository
import com.example.bioavatar.utils.ExportManager
import com.example.bioavatar.utils.StepCounterManager
import kotlinx.coroutines.launch
import java.util.*

data class Habit(
    val id: Int,
    val name: String,
    val isCompleted: Boolean = false,
    val priority: Int = 2,
    val xpReward: Int = 10,
    val streak: Int = 0,
    val completedDates: List<Long> = emptyList()
)

private val habitFacts = mapOf(
    "Выпить стакан воды утром" to "💧 Вода натощак запускает метаболизм на 24% и улучшает работу мозга на 14%",
    "Сделать зарядку" to "🏃 10 минут зарядки повышают дофамин на 30% и продуктивность на 2 часа",
    "Пройти 5000 шагов" to "👣 5000 шагов снижают риск диабета на 26% и улучшают память",
    "Почитать книгу 15 минут" to "📚 Чтение снижает стресс на 68% - быстрее, чем музыка или чай",
    "Медитация 5 минут" to "🧘 5 минут медитации снижают кортизол на 20% и улучшают фокус"
)

@Composable
fun HabitsScreen(vm: BioViewModel) {
    val scope = rememberCoroutineScope()
    val repository = remember { FirestoreRepository() }
    val context = LocalContext.current
    val stepManager = remember { StepCounterManager(context) }

    var isLoading by remember { mutableStateOf(true) }
    var habits by remember { mutableStateOf<List<Habit>>(emptyList()) }

    var totalXP by remember { mutableStateOf(0) }
    var level by remember { mutableStateOf(1) }
    var showReport by remember { mutableStateOf(false) }
    var showPrediction by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var errorLoading by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var isGettingSteps by remember { mutableStateOf(false) }

    // Загрузка привычек из Firestore
    LaunchedEffect(Unit) {
        isLoading = true
        errorLoading = null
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
                    totalXP = habits.sumOf { habit ->
                        habit.completedDates.count { date ->
                            isSameDay(date, System.currentTimeMillis())
                        } * habit.xpReward
                    }
                } else {
                    habits = listOf(
                        Habit(1, "Выпить стакан воды утром", priority = 3, xpReward = 15),
                        Habit(2, "Сделать зарядку", priority = 3, xpReward = 20),
                        Habit(3, "Пройти 5000 шагов", priority = 2, xpReward = 15),
                        Habit(4, "Почитать книгу 15 минут", priority = 2, xpReward = 15),
                        Habit(5, "Медитация 5 минут", priority = 3, xpReward = 20)
                    )
                }
            }.onFailure { e ->
                Log.e("HabitsScreen", "Ошибка загрузки: ${e.message}")
                errorLoading = "Ошибка загрузки: ${e.message}"
                habits = listOf(
                    Habit(1, "Выпить стакан воды утром", priority = 3, xpReward = 15),
                    Habit(2, "Сделать зарядку", priority = 3, xpReward = 20),
                    Habit(3, "Пройти 5000 шагов", priority = 2, xpReward = 15),
                    Habit(4, "Почитать книгу 15 минут", priority = 2, xpReward = 15),
                    Habit(5, "Медитация 5 минут", priority = 3, xpReward = 20)
                )
            }
        } catch (e: Exception) {
            Log.e("HabitsScreen", "Исключение при загрузке: ${e.message}")
            errorLoading = "Ошибка: ${e.message}"
            habits = listOf(
                Habit(1, "Выпить стакан воды утром", priority = 3, xpReward = 15),
                Habit(2, "Сделать зарядку", priority = 3, xpReward = 20),
                Habit(3, "Пройти 5000 шагов", priority = 2, xpReward = 15),
                Habit(4, "Почитать книгу 15 минут", priority = 2, xpReward = 15),
                Habit(5, "Медитация 5 минут", priority = 3, xpReward = 20)
            )
        }
        isLoading = false
    }

    fun saveHabitsToFirestore(currentHabits: List<Habit>) {
        scope.launch {
            try {
                val snapshots = currentHabits.map { habit ->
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
                Log.e("HabitsScreen", "Ошибка сохранения: ${e.message}")
            }
        }
    }

    LaunchedEffect(totalXP) {
        level = 1 + (totalXP / 100)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .background(DeepSpace)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Мои привычки",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = TextWhite
            )
            Card(
                colors = CardDefaults.cardColors(containerColor = AccentPurple.copy(alpha = 0.2f)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Star, null, tint = AccentOrange, modifier = Modifier.size(16.dp))
                    Text("Lvl $level", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AccentOrange)
                    Text("| $totalXP XP", fontSize = 12.sp, color = TextWhite)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardGray),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Прогресс сегодня", color = TextWhite, fontSize = 14.sp)
                    Text(
                        "${habits.count { it.isCompleted }}/${habits.size}",
                        color = AccentGreen,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = if (habits.isNotEmpty()) habits.count { it.isCompleted }.toFloat() / habits.size.toFloat() else 0f,
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = AccentGreen,
                    trackColor = CardDark
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showReport = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Analytics, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Отчёт", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { showPrediction = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.TrendingUp, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Прогноз", fontSize = 12.sp)
                    }

                    // Используем ExportManager
                    Button(
                        onClick = {
                            isExporting = true
                            try {
                                val json = ExportManager.exportAllData(habits, vm.diaryEntries, null)
                                val fileName = ExportManager.saveJsonToFile(context, json)
                                Toast.makeText(
                                    context,
                                    "✅ Экспорт завершён!\nФайл: $fileName",
                                    Toast.LENGTH_LONG
                                ).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "❌ Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isExporting = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                        enabled = !isExporting
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = TextWhite)
                        } else {
                            Icon(Icons.Default.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("JSON", fontSize = 12.sp)
                        }
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                isGettingSteps = true
                                try {
                                    if (stepManager.hasPermission()) {
                                        val steps = stepManager.getTodaySteps()
                                        if (steps > 0) {
                                            vm.stepsCount = steps
                                            Toast.makeText(context, "✅ Обновлено: $steps шагов", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "❌ Не удалось получить шаги. Попробуй еще раз.", Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        Toast.makeText(context, "❌ Нет разрешения на доступ к шагам", Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    Toast.makeText(context, "❌ Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                                } finally {
                                    isGettingSteps = false
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        enabled = !isGettingSteps
                    ) {
                        if (isGettingSteps) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = TextWhite)
                        } else {
                            Icon(Icons.Default.DirectionsWalk, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Шаги", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (errorLoading != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AccentPink.copy(alpha = 0.2f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = errorLoading!!,
                    color = AccentPink,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentPurple)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(habits) { habit ->
                    HabitCard(
                        habit = habit,
                        onToggle = { updatedHabit ->
                            if (!habit.isCompleted) {
                                //выполняем привычку
                                totalXP += habit.xpReward
                                val today = System.currentTimeMillis()
                                val newDates = (habit.completedDates + today).sorted()
                                val newStreak = calculateStreak(newDates)
                                val newHabits = habits.map { h ->
                                    //отменяем выполнениеprivate val habitFacts = mapOf(
                                    if (h.id == habit.id) h.copy(
                                        isCompleted = true,
                                        completedDates = newDates,
                                        streak = newStreak
                                    ) else h
                                }
                                habits = newHabits
                                saveHabitsToFirestore(newHabits)
                            } else {
                                totalXP -= habit.xpReward
                                val today = System.currentTimeMillis()
                                val newDates = habit.completedDates.filter {
                                    !isSameDay(it, today)
                                }
                                val newStreak = calculateStreak(newDates)
                                val newHabits = habits.map { h ->
                                    if (h.id == habit.id) h.copy(
                                        isCompleted = false,
                                        completedDates = newDates,
                                        streak = newStreak
                                    ) else h
                                }
                                habits = newHabits
                                saveHabitsToFirestore(newHabits)
                            }
                        },
                        onDelete = {
                            val newHabits = habits.filter { it.id != habit.id }
                            habits = newHabits
                            saveHabitsToFirestore(newHabits)
                        }
                    )
                }

                item {
                    Button(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)
                    ) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Добавить привычку")
                    }
                }
            }
        }
    }

    if (showReport) {
        ReportDialog(habits, totalXP, level) { showReport = false }
    }
    if (showPrediction) {
        PredictionDialog(habits) { showPrediction = false }
    }
    if (showAddDialog) {
        AddHabitDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { name, priority ->
                if (name.isNotBlank()) {
                    val xp = when(priority) { 3 -> 20; 2 -> 15; else -> 10 }
                    val newHabit = Habit(
                        id = (habits.maxOfOrNull { it.id } ?: 0) + 1,
                        name = name,
                        priority = priority,
                        xpReward = xp
                    )
                    val newHabits = habits + newHabit
                    habits = newHabits
                    saveHabitsToFirestore(newHabits)
                }
                showAddDialog = false
            }
        )
    }
}

@Composable
fun HabitCard(habit: Habit, onToggle: (Habit) -> Unit, onDelete: () -> Unit) {
    val fact = habitFacts[habit.name] ?: "🔬 Регулярность важнее интенсивности"
    val priorityColor = when(habit.priority) {
        3 -> AccentPink
        2 -> AccentOrange
        else -> AccentBlue
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardGray),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Checkbox(
                        checked = habit.isCompleted,
                        onCheckedChange = { onToggle(habit) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = AccentGreen,
                            uncheckedColor = TextDim
                        )
                    )
                    Column {
                        Text(
                            text = habit.name,
                            color = if (habit.isCompleted) TextDim else TextWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = priorityColor.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    if(habit.priority == 3) "⭐ Важно"
                                    else if(habit.priority == 2) "● Средне"
                                    else "○ Низкий",
                                    fontSize = 10.sp,
                                    color = priorityColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (habit.streak > 0) {
                                Surface(
                                    color = AccentGreen.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.Whatshot, null, tint = AccentOrange, modifier = Modifier.size(10.dp))
                                        Text("${habit.streak}", fontSize = 10.sp, color = AccentGreen)
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    "+${habit.xpReward} XP",
                    fontSize = 12.sp,
                    color = AccentOrange,
                    fontWeight = FontWeight.Bold
                )

                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, null, tint = AccentPink, modifier = Modifier.size(20.dp))
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = AccentPurple.copy(alpha = 0.1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Lightbulb, null, tint = AccentOrange, modifier = Modifier.size(16.dp))
                    Text(
                        text = fact,
                        fontSize = 12.sp,
                        color = TextDim,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
fun ReportDialog(habits: List<Habit>, totalXP: Int, level: Int, onDismiss: () -> Unit) {
    val completedCount = habits.count { it.isCompleted }
    val totalCount = habits.size
    val percent = if (totalCount > 0) (completedCount.toFloat() / totalCount * 100).toInt() else 0
    val totalStreak = habits.sumOf { it.streak }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.cardColors(containerColor = CardGray),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("📊 Отчёт", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                Spacer(Modifier.height(16.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    HabitStatCard("$completedCount/$totalCount", "Выполнено", AccentGreen)
                    HabitStatCard("$percent%", "Процент", AccentBlue)
                    HabitStatCard("$totalXP", "XP", AccentOrange)
                }

                Spacer(Modifier.height(16.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    HabitStatCard("$level", "Уровень", AccentPurple)
                    HabitStatCard("$totalStreak", "Серия🔥", AccentPink)
                    HabitStatCard("${100 - (totalXP % 100)}", "До след. lvl", TextDim)
                }

                Spacer(Modifier.height(20.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = AccentGreen.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (percent >= 80) "🎉 Ты супер! Так держать!"
                        else if (percent >= 50) "💪 Хорошая работа! Ты на верном пути!"
                        else "🌱 Каждый день - новый шанс стать лучше!",
                        modifier = Modifier.padding(12.dp),
                        fontSize = 14.sp,
                        color = TextWhite
                    )
                }

                Spacer(Modifier.height(16.dp))

                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Закрыть")
                }
            }
        }
    }
}

@Composable
fun PredictionDialog(habits: List<Habit>, onDismiss: () -> Unit) {
    val today = habits.count { it.isCompleted }
    val yesterday = habits.count { habit ->
        habit.completedDates.any { date ->
            isSameDay(date, System.currentTimeMillis() - 86400000)
        }
    }
    val trend = when {
        today > yesterday -> "📈 Растёт"
        today < yesterday -> "📉 Снижается"
        else -> "➡️ Стабильно"
    }
    val prediction = when {
        today >= habits.size - 1 -> "🎯 Завтра ты выполнишь все привычки!"
        today > yesterday -> "✨ Если продолжишь в том же духе, результат будет отличным!"
        else -> "💪 Попробуй начать с самой важной привычки завтра утром!"
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.cardColors(containerColor = CardGray),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("🔮 Прогноз", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                Spacer(Modifier.height(16.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = AccentPurple.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Тренд: $trend", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AccentOrange)
                        Spacer(Modifier.height(8.dp))
                        Text(prediction, fontSize = 14.sp, color = TextWhite)
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text("📊 Корреляция с привычками:", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextDim)
                Spacer(Modifier.height(8.dp))

                habits.take(3).forEach { habit ->
                    val completionRate = if (habit.completedDates.isNotEmpty()) {
                        ((habit.completedDates.size.toFloat() / 30) * 100).toInt().coerceAtMost(100)
                    } else 0
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(habit.name.take(20), fontSize = 12.sp, color = TextWhite)
                        Text("$completionRate%", fontSize = 12.sp, color = AccentGreen)
                    }
                }

                Spacer(Modifier.height(20.dp))
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Понятно")
                }
            }
        }
    }
}

@Composable
private fun HabitStatCard(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 11.sp, color = TextDim)
    }
}

@Composable
fun AddHabitDialog(onDismiss: () -> Unit, onAdd: (String, Int) -> Unit) {
    var habitName by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(2) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая привычка", color = TextWhite) },
        text = {
            Column {
                OutlinedTextField(
                    value = habitName,
                    onValueChange = { habitName = it },
                    placeholder = { Text("Например: Сделать зарядку") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentPurple,
                        focusedLabelColor = AccentPurple
                    )
                )
                Spacer(Modifier.height(12.dp))
                Text("Приоритет:", fontSize = 12.sp, color = TextDim)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(1 to "Низкий", 2 to "Средний", 3 to "Высокий").forEach { (p, label) ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = when(p) {
                                    3 -> AccentPink
                                    2 -> AccentOrange
                                    else -> AccentBlue
                                }
                            )
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("💡 +${if(priority==3) 20 else if(priority==2) 15 else 10} XP за выполнение", fontSize = 11.sp, color = AccentOrange)
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(habitName, priority) }, enabled = habitName.isNotBlank()) {
                Text("Добавить", color = AccentGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена", color = TextDim) }
        },
        containerColor = CardGray,
        titleContentColor = TextWhite,
        textContentColor = TextWhite
    )
}

private fun calculateStreak(dates: List<Long>): Int {
    if (dates.isEmpty()) return 0
    val sorted = dates.sorted().reversed()
    var streak = 1
    val calendar = Calendar.getInstance()
    for (i in 0 until sorted.size - 1) {
        calendar.timeInMillis = sorted[i]
        val prevCalendar = Calendar.getInstance().apply { timeInMillis = sorted[i + 1] }
        if (calendar.get(Calendar.DAY_OF_YEAR) - prevCalendar.get(Calendar.DAY_OF_YEAR) == 1 &&
            calendar.get(Calendar.YEAR) == prevCalendar.get(Calendar.YEAR)) {
            streak++
        } else break
    }
    return streak
}

private fun isSameDay(date1: Long, date2: Long): Boolean {
    val cal1 = Calendar.getInstance().apply { timeInMillis = date1 }
    val cal2 = Calendar.getInstance().apply { timeInMillis = date2 }
    return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
            cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
}