package com.example.bioavatar.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.bioavatar.BioViewModel
import com.example.bioavatar.repository.FirestoreRepository
import com.example.bioavatar.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class DailyAnalyticsData(
    val date: Date,
    val bioCharge: Int,
    val steps: Int,
    val sleepHours: Float,
    val mood: Int,
    val sleepScore: Float,
    val activityScore: Float,
    val foodScore: Float,
    val moodScore: Float,
    val habitsCompleted: Int = 0
)

enum class Period(val label: String, val days: Int) {
    WEEK("Неделя", 7),
    MONTH("Месяц", 30),
    ALL_TIME("Всё время", 365)
}

data class MetricState(
    val name: String,
    val color: Color,
    val isSelected: Boolean = true
)

@Composable
fun AnalyticsScreen(vm: BioViewModel) {
    val scope = rememberCoroutineScope()
    val repository = remember { FirestoreRepository() }

    var isLoading by remember { mutableStateOf(true) }
    var selectedPeriod by remember { mutableStateOf(Period.WEEK) }
    var analyticsData by remember { mutableStateOf<List<DailyAnalyticsData>>(emptyList()) }
    var showDetailsDialog by remember { mutableStateOf<DailyAnalyticsData?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var metricsStates by remember {
        mutableStateOf(
            listOf(
                MetricState("BioCharge", AccentPurple, true),
                MetricState("Сон", AccentBlue, false),
                MetricState("Активность", AccentGreen, false),
                MetricState("Питание", AccentOrange, false),
                MetricState("Настроение", AccentPink, false),
                MetricState("Привычки", Color(0xFFFFC107), false)
            )
        )
    }

    fun loadRealAnalytics(period: Period) {
        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                val calendar = Calendar.getInstance()
                val endDate = calendar.time
                calendar.add(Calendar.DAY_OF_YEAR, -period.days)
                val startDate = calendar.time

                val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale("ru"))
                val startDateStr = dateFormat.format(startDate)
                val endDateStr = dateFormat.format(endDate)

                fun calculateSleepScoreFromData(metrics: com.example.bioavatar.data.DailyMetrics): Float {
                    var score = 0f
                    score += when {
                        metrics.sleepHours >= 7 && metrics.sleepHours <= 9 -> 50f
                        metrics.sleepHours >= 6.5f && metrics.sleepHours < 7 -> 40f
                        metrics.sleepHours > 9 && metrics.sleepHours <= 10 -> 40f
                        metrics.sleepHours >= 6f && metrics.sleepHours < 6.5f -> 30f
                        metrics.sleepHours > 10 && metrics.sleepHours <= 11 -> 30f
                        metrics.sleepHours >= 5.5f && metrics.sleepHours < 6 -> 20f
                        metrics.sleepHours > 11 && metrics.sleepHours <= 12 -> 20f
                        metrics.sleepHours >= 5f && metrics.sleepHours < 5.5f -> 10f
                        metrics.sleepHours > 12 -> 10f
                        else -> 0f
                    }
                    score += when (metrics.sleepQuality) {
                        1 -> if (metrics.sleepInterrupted) 5f else 10f
                        2 -> if (metrics.sleepInterrupted) 10f else 15f
                        3 -> if (metrics.sleepInterrupted) 20f else 25f
                        4 -> if (metrics.sleepInterrupted) 25f else 30f
                        else -> 0f
                    }
                    return minOf(score, 100f)
                }

                fun calculateActivityScoreFromData(metrics: com.example.bioavatar.data.DailyMetrics): Float {
                    var score = 0f
                    score += when {
                        metrics.stepsCount >= 10000 -> 40f
                        metrics.stepsCount >= 8000 -> 35f
                        metrics.stepsCount >= 5000 -> 25f
                        metrics.stepsCount >= 3000 -> 15f
                        else -> 5f
                    }
                    score += when {
                        metrics.workoutMinutes >= 60 -> 40f
                        metrics.workoutMinutes >= 30 -> 30f
                        metrics.workoutMinutes > 0 -> 20f
                        else -> 0f
                    }
                    score += when (metrics.activityDynamic) {
                        1 -> 0f
                        2 -> 10f
                        3 -> 20f
                        else -> 0f
                    }
                    return minOf(score, 100f)
                }

                fun calculateFoodScoreFromData(metrics: com.example.bioavatar.data.DailyMetrics): Float {
                    var score = 0f
                    score += when (metrics.mealsCount) {
                        0 -> 10f
                        1 -> 10f
                        2 -> 30f
                        3 -> 50f
                        else -> 40f
                    }
                    score += when (metrics.foodQuality) {
                        1 -> 10f
                        2 -> 25f
                        3 -> 40f
                        else -> 0f
                    }
                    score += if (metrics.enoughWater) 10f else 0f
                    return minOf(score, 100f)
                }

                val result = repository.loadDailyMetrics(startDateStr, endDateStr)
                result.onSuccess { metricsList ->
                    if (metricsList.isNotEmpty()) {
                        val data = metricsList.map { metrics ->
                            val date = SimpleDateFormat("yyyy-MM-dd", Locale("ru")).parse(metrics.date) ?: Date()
                            DailyAnalyticsData(
                                date = date,
                                bioCharge = metrics.bioCharge.toInt(),
                                steps = metrics.stepsCount,
                                sleepHours = metrics.sleepHours,
                                mood = metrics.moodLevel,
                                sleepScore = calculateSleepScoreFromData(metrics),
                                activityScore = calculateActivityScoreFromData(metrics),
                                foodScore = calculateFoodScoreFromData(metrics),
                                moodScore = metrics.moodLevel * 20f,
                                habitsCompleted = metrics.habitsData.count { it.value }
                            )
                        }.sortedBy { it.date }
                        analyticsData = data
                    } else {
                        analyticsData = emptyList()
                        errorMessage = "Нет сохранённых данных за этот период. Нажмите 'Сохранить день' на главном экране."
                    }
                }.onFailure { e ->
                    errorMessage = "Ошибка загрузки: ${e.message}"
                    analyticsData = emptyList()
                }
            } catch (e: Exception) {
                errorMessage = "Ошибка: ${e.message}"
                analyticsData = emptyList()
            }
            isLoading = false
        }
    }

    LaunchedEffect(selectedPeriod) {
        loadRealAnalytics(selectedPeriod)
    }

    val avgBioCharge = if (analyticsData.isNotEmpty()) {
        analyticsData.sumOf { it.bioCharge } / analyticsData.size
    } else 0

    var bestDay: DailyAnalyticsData? = null
    var worstDay: DailyAnalyticsData? = null
    for (item in analyticsData) {
        if (bestDay == null || item.bioCharge > bestDay.bioCharge) {
            bestDay = item
        }
        if (worstDay == null || item.bioCharge < worstDay.bioCharge) {
            worstDay = item
        }
    }

    var trend = "➡️ Стабильно"
    if (analyticsData.size >= 4) {
        val firstHalf = analyticsData.take(analyticsData.size / 2)
        val secondHalf = analyticsData.takeLast(analyticsData.size / 2)
        val firstAvg = firstHalf.sumOf { it.bioCharge } / firstHalf.size
        val secondAvg = secondHalf.sumOf { it.bioCharge } / secondHalf.size
        trend = when {
            secondAvg > firstAvg + 5 -> "📈 Растёт"
            secondAvg < firstAvg - 5 -> "📉 Снижается"
            else -> "➡️ Стабильно"
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepSpace)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Аналитика",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = TextWhite,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (period in Period.values()) {
                    FilterChip(
                        selected = selectedPeriod == period,
                        onClick = { selectedPeriod = period },
                        label = { Text(period.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentPurple,
                            selectedLabelColor = TextWhite
                        )
                    )
                }
            }
        }

        if (isLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(50.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AccentPurple)
                }
            }
        } else if (errorMessage != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardGray)
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("⚠️", fontSize = 48.sp)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = errorMessage!!,
                            fontSize = 14.sp,
                            color = TextWhite,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { loadRealAnalytics(selectedPeriod) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)
                        ) {
                            Text("Обновить")
                        }
                    }
                }
            }
        } else if (analyticsData.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardGray)
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("📊", fontSize = 48.sp)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Нет данных за этот период",
                            fontSize = 16.sp,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Нажмите 'Сохранить день' на главном экране, чтобы начать собирать статистику",
                            fontSize = 12.sp,
                            color = TextDim,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        } else {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardGray),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Ключевые показатели", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                        Spacer(Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AnalyticsStatCard(
                                value = "$avgBioCharge%",
                                label = "Средний BioCharge",
                                color = AccentPurple
                            )
                            AnalyticsStatCard(
                                value = trend,
                                label = "Тренд",
                                color = if (trend.contains("📈")) AccentGreen else if (trend.contains("📉")) AccentPink else AccentBlue
                            )
                            AnalyticsStatCard(
                                value = "${analyticsData.size}",
                                label = "Дней сохранено",
                                color = AccentOrange
                            )
                        }
                    }
                }
            }

            // НОВЫЙ МУЛЬТИ-ГРАФИК (вместо старого BioChargeChart)
            item {
                MultiMetricChart(
                    data = analyticsData,
                    metricsStates = metricsStates,
                    onMetricToggle = { index ->
                        metricsStates = metricsStates.mapIndexed { i, state ->
                            if (i == index) state.copy(isSelected = !state.isSelected) else state
                        }
                    }
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (bestDay != null) {
                        AnalyticsHighlightCard(
                            title = "🏆 Лучший день",
                            date = bestDay!!.date,
                            value = "${bestDay!!.bioCharge}%",
                            color = AccentGreen,
                            modifier = Modifier.weight(1f)
                        ) {
                            showDetailsDialog = bestDay
                        }
                    }

                    if (worstDay != null) {
                        AnalyticsHighlightCard(
                            title = "📉 День для роста",
                            date = worstDay!!.date,
                            value = "${worstDay!!.bioCharge}%",
                            color = AccentOrange,
                            modifier = Modifier.weight(1f)
                        ) {
                            showDetailsDialog = worstDay
                        }
                    }
                }
            }

            item {
                CorrelationCard(vm.habits)
            }

            item {
                RecommendationsCard(analyticsData, vm.habits)
            }

            item {
                ForecastCard(analyticsData)
            }

            item {
                BestHabitsForBioChargeCard(analyticsData, vm.habits)
            }

            item {
                Text(
                    text = "История по дням",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite,
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                )
            }

            val last14Days = analyticsData.takeLast(14).reversed()
            for (dayData in last14Days) {
                item {
                    DayAnalyticsCard(dayData) {
                        showDetailsDialog = dayData
                    }
                }
            }
        }
    }

    if (showDetailsDialog != null) {
        DayDetailsDialog(
            dayData = showDetailsDialog!!,
            habits = vm.habits,
            onDismiss = { showDetailsDialog = null }
        )
    }
}

@Composable
fun AnalyticsStatCard(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = TextDim,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
fun AnalyticsHighlightCard(
    title: String,
    date: Date,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = CardGray),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, fontSize = 12.sp, color = TextDim)
            Spacer(Modifier.height(4.dp))
            Text(
                SimpleDateFormat("d MMM", Locale("ru")).format(date),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TextWhite
            )
            Spacer(Modifier.height(8.dp))
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
fun CorrelationCard(habits: List<Habit>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardGray),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text("📊 Корреляция с привычками", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextWhite)
            Spacer(Modifier.height(12.dp))

            val habitsWithCorrelation = habits.map { habit ->
                val completedDays = habit.completedDates.size
                val correlation = if (completedDays > 0) {
                    (completedDays.toFloat() / 30 * 100).toInt().coerceAtMost(100)
                } else 0
                Pair(habit, correlation)
            }.sortedByDescending { it.second }.take(3)

            for (pair in habitsWithCorrelation) {
                val habit = pair.first
                val correlation = pair.second
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(habit.name, fontSize = 13.sp, color = TextWhite)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$correlation%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AccentGreen)
                        Spacer(Modifier.width(8.dp))
                        LinearProgressIndicator(
                            progress = correlation / 100f,
                            modifier = Modifier.width(80.dp).height(6.dp),
                            color = AccentGreen,
                            trackColor = CardDark
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "💡 Чем выше процент, тем больше привычка влияет на твой BioCharge",
                fontSize = 10.sp,
                color = TextDim
            )
        }
    }
}

@Composable
fun RecommendationsCard(data: List<DailyAnalyticsData>, habits: List<Habit>) {
    val avgBioCharge = if (data.isNotEmpty()) data.sumOf { it.bioCharge } / data.size else 0
    val avgSleep = if (data.isNotEmpty()) data.map { it.sleepHours }.average() else 0.0
    val avgSteps = if (data.isNotEmpty()) data.map { it.steps }.average() else 0.0
    val avgMood = if (data.isNotEmpty()) data.map { it.mood }.average() else 0.0
    val avgHabitsCompleted = if (data.isNotEmpty()) data.map { it.habitsCompleted }.average() else 0.0

    val worstMetric = when {
        avgSleep < 6.5 -> "сон (спишь меньше 6.5 часов)"
        avgSteps < 5000 -> "активность (меньше 5000 шагов)"
        avgMood < 3 -> "настроение"
        avgHabitsCompleted < 2 -> "привычки (выполняешь меньше 2 в день)"
        else -> null
    }

    val habitToImprove = habits.minByOrNull { it.completedDates.size }
    val showHabitAdvice = habitToImprove != null && habitToImprove.completedDates.size < 10

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = AccentPurple.copy(alpha = 0.2f)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Lightbulb, null, tint = AccentOrange, modifier = Modifier.size(24.dp))
                Text("Рекомендации", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextWhite)
            }

            Spacer(Modifier.height(12.dp))

            when {
                avgBioCharge < 50 -> {
                    Text("⚠️ Твой средний BioCharge ниже 50%.", fontSize = 14.sp, color = TextWhite)
                    Text("Начни с малого: выбери одну привычку и выполняй её ежедневно.", fontSize = 13.sp, color = TextDim)
                }
                worstMetric != null -> {
                    Text("🎯 Обрати внимание на ${worstMetric}", fontSize = 14.sp, color = TextWhite)
                    Text("Улучшение этой сферы может значительно повысить твой BioCharge.", fontSize = 13.sp, color = TextDim)
                }
                showHabitAdvice -> {
                    Text("💪 Попробуй добавить: ${habitToImprove!!.name}", fontSize = 14.sp, color = TextWhite)
                    Text("Эта привычка выполняется реже всего. Начни с неё завтра!", fontSize = 13.sp, color = TextDim)
                }
                else -> {
                    Text("🌟 Отличная работа! Ты на правильном пути.", fontSize = 14.sp, color = TextWhite)
                    Text("Продолжай в том же духе и ставь новые цели!", fontSize = 13.sp, color = TextDim)
                }
            }
        }
    }
}

@Composable
fun ForecastCard(data: List<DailyAnalyticsData>) {
    val last7Days = data.takeLast(7)
    val avgBioCharge = if (last7Days.isNotEmpty()) {
        last7Days.sumOf { it.bioCharge } / last7Days.size
    } else 0

    val trend = if (last7Days.size >= 2) {
        val firstHalf = last7Days.take(last7Days.size / 2)
        val secondHalf = last7Days.takeLast(last7Days.size / 2)
        val firstAvg = firstHalf.sumOf { it.bioCharge } / firstHalf.size
        val secondAvg = secondHalf.sumOf { it.bioCharge } / secondHalf.size
        when {
            secondAvg > firstAvg + 3 -> "📈 растёт"
            secondAvg < firstAvg - 3 -> "📉 снижается"
            else -> "➡️ стабилен"
        }
    } else "➡️ стабилен"

    val forecastBonus = when {
        avgBioCharge >= 80 -> 5
        avgBioCharge >= 60 -> 3
        avgBioCharge >= 40 -> 0
        else -> -3
    }
    val forecastBioCharge = (avgBioCharge + forecastBonus).coerceIn(0, 100)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardGray),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🔮", fontSize = 24.sp)
                Text("Прогноз на завтра", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextWhite)
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Средний за 7 дней", fontSize = 12.sp, color = TextDim)
                    Text("$avgBioCharge%", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = AccentPurple)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Тренд", fontSize = 12.sp, color = TextDim)
                    Text(trend, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AccentOrange)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Прогноз", fontSize = 12.sp, color = TextDim)
                    Text("$forecastBioCharge%", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = AccentGreen)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = when {
                    forecastBioCharge >= 80 -> "🎉 Отличный день ожидается! Продолжай в том же духе!"
                    forecastBioCharge >= 60 -> "👍 Хороший день впереди. Выполни привычки для лучшего результата!"
                    forecastBioCharge >= 40 -> "💪 Нормальный день. Обрати внимание на сон и активность!"
                    else -> "🌱 День для роста. Начни с малого - выбери одну привычку!"
                },
                fontSize = 13.sp,
                color = TextDim
            )
        }
    }
}

@Composable
fun BestHabitsForBioChargeCard(data: List<DailyAnalyticsData>, habits: List<Habit>) {
    val highChargeDays = data.filter { it.bioCharge >= 70 }.map { it.date }

    if (highChargeDays.isEmpty() || habits.isEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardGray),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("⭐", fontSize = 24.sp)
                    Text("Лучшие привычки для BioCharge", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Пока недостаточно данных. Сохраняй больше дней, чтобы увидеть статистику!",
                    fontSize = 13.sp,
                    color = TextDim
                )
            }
        }
        return
    }

    fun isHabitCompletedOnDate(habit: Habit, date: Date): Boolean {
        return habit.completedDates.any { completedDate ->
            val cal1 = Calendar.getInstance().apply { timeInMillis = completedDate }
            val cal2 = Calendar.getInstance().apply { time = date }
            cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                    cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
        }
    }

    val habitScores = habits.map { habit ->
        val completionCount = highChargeDays.count { date ->
            isHabitCompletedOnDate(habit, date)
        }
        val score = if (highChargeDays.isNotEmpty()) {
            (completionCount.toFloat() / highChargeDays.size * 100).toInt()
        } else 0
        Triple(habit, score, completionCount)
    }.filter { it.second > 0 }.sortedByDescending { it.second }.take(3)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardGray),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("⭐", fontSize = 24.sp)
                Text("Лучшие привычки для BioCharge", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextWhite)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "В дни с высоким BioCharge (≥70%) ты чаще всего выполнял:",
                fontSize = 12.sp,
                color = TextDim
            )
            Spacer(Modifier.height(12.dp))

            if (habitScores.isEmpty()) {
                Text(
                    text = "Нет данных о привычках в дни с высоким BioCharge",
                    fontSize = 13.sp,
                    color = TextDim
                )
            } else {
                for ((habit, score, count) in habitScores) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(habit.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextWhite)
                            Text("Выполнено в $count из ${highChargeDays.size} лучших дней", fontSize = 10.sp, color = TextDim)
                        }
                        Surface(
                            color = AccentGreen.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                "$score%",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentGreen,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = score / 100f,
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = AccentGreen,
                        trackColor = CardDark
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (habitScores.isNotEmpty()) {
                Text(
                    text = "💡 Продолжай выполнять эти привычки - они помогают повысить BioCharge!",
                    fontSize = 11.sp,
                    color = TextDim
                )
            }
        }
    }
}

@Composable
fun DayAnalyticsCard(dayData: DailyAnalyticsData, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = CardGray.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(dayData.date),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite
                    )
                    Text(
                        SimpleDateFormat("EEEE", Locale("ru")).format(dayData.date),
                        fontSize = 11.sp,
                        color = TextDim
                    )
                    if (dayData.habitsCompleted > 0) {
                        Text(
                            "✅ $dayData.habitsCompleted привычек",
                            fontSize = 10.sp,
                            color = AccentGreen
                        )
                    }
                }

                Surface(
                    color = when {
                        dayData.bioCharge >= 80 -> AccentGreen
                        dayData.bioCharge >= 60 -> AccentBlue
                        dayData.bioCharge >= 40 -> AccentOrange
                        else -> AccentPink
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "${dayData.bioCharge}%",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }
            }

            Divider(color = CardDark, modifier = Modifier.padding(horizontal = 16.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                DayMetric("😊", "${dayData.mood}/5")
                DayMetric("👣", "${dayData.steps}")
                DayMetric("😴", "${dayData.sleepHours}ч")
            }
        }
    }
}

@Composable
fun DayMetric(emoji: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(emoji, fontSize = 14.sp)
        Text(value, fontSize = 12.sp, color = TextWhite)
    }
}

@Composable
fun DayDetailsDialog(dayData: DailyAnalyticsData, habits: List<Habit>, onDismiss: () -> Unit) {
    val dateFormat = SimpleDateFormat("d MMMM yyyy, EEEE", Locale("ru"))

    fun isSameDay(date1: Long, date2: Long): Boolean {
        val cal1 = Calendar.getInstance().apply { timeInMillis = date1 }
        val cal2 = Calendar.getInstance().apply { timeInMillis = date2 }
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
    }

    val completedHabits = habits.filter { habit ->
        habit.completedDates.any { date ->
            isSameDay(date, dayData.date.time)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardGray),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(dateFormat.format(dayData.date), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                        Text("Детальный разбор дня", fontSize = 12.sp, color = TextDim)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, null, tint = TextDim)
                    }
                }

                Spacer(Modifier.height(20.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = when {
                        dayData.bioCharge >= 80 -> AccentGreen.copy(alpha = 0.2f)
                        dayData.bioCharge >= 60 -> AccentBlue.copy(alpha = 0.2f)
                        dayData.bioCharge >= 40 -> AccentOrange.copy(alpha = 0.2f)
                        else -> AccentPink.copy(alpha = 0.2f)
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("BioCharge", fontSize = 14.sp, color = TextWhite)
                        Text(
                            "${dayData.bioCharge}%",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                dayData.bioCharge >= 80 -> AccentGreen
                                dayData.bioCharge >= 60 -> AccentBlue
                                dayData.bioCharge >= 40 -> AccentOrange
                                else -> AccentPink
                            }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text("Компоненты", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                Spacer(Modifier.height(8.dp))

                ComponentRow("Сон", dayData.sleepScore.toInt(), AccentBlue)
                ComponentRow("Активность", dayData.activityScore.toInt(), AccentGreen)
                ComponentRow("Питание", dayData.foodScore.toInt(), AccentOrange)
                ComponentRow("Настроение", dayData.moodScore.toInt(), AccentPurple)

                Spacer(Modifier.height(16.dp))

                if (completedHabits.isNotEmpty()) {
                    Text("✅ Выполненные привычки", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                    Spacer(Modifier.height(8.dp))

                    for (habit in completedHabits) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, null, tint = AccentGreen, modifier = Modifier.size(16.dp))
                            Text(habit.name, fontSize = 13.sp, color = TextWhite)
                            Spacer(Modifier.weight(1f))
                            Text("+${habit.xpReward} XP", fontSize = 11.sp, color = AccentOrange)
                        }
                    }
                } else {
                    Text("❌ Нет выполненных привычек", fontSize = 13.sp, color = TextDim)
                }

                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)
                ) {
                    Text("Закрыть")
                }
            }
        }
    }
}

@Composable
fun ComponentRow(label: String, value: Int, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = TextWhite)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator(
                progress = value / 100f,
                modifier = Modifier.width(100.dp).height(6.dp),
                color = color,
                trackColor = CardDark
            )
            Text("$value%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

// ==================== НОВЫЙ МУЛЬТИ-ГРАФИК ====================

@Composable
fun MultiMetricChart(
    data: List<DailyAnalyticsData>,
    metricsStates: List<MetricState>,
    onMetricToggle: (Int) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardGray),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text("Динамика показателей", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextWhite)
            Spacer(Modifier.height(8.dp))
            Text("Выберите показатели для отображения", fontSize = 11.sp, color = TextDim)

            Spacer(Modifier.height(12.dp))

            // Чекбоксы для выбора метрик
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                metricsStates.forEachIndexed { index, metric ->
                    FilterChip(
                        selected = metric.isSelected,
                        onClick = { onMetricToggle(index) },
                        label = { Text(metric.name, fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = metric.color,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            if (data.size < 2) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Недостаточно данных для отображения графика", fontSize = 12.sp, color = TextDim)
                }
            } else {
                // Для каждой выбранной метрики показываем отдельный мини-график
                metricsStates.filter { it.isSelected }.forEach { metric ->
                    val values = when (metric.name) {
                        "BioCharge" -> data.map { it.bioCharge }
                        "Сон" -> data.map { it.sleepScore.toInt() }
                        "Активность" -> data.map { it.activityScore.toInt() }
                        "Питание" -> data.map { it.foodScore.toInt() }
                        "Настроение" -> data.map { it.moodScore.toInt() }
                        "Привычки" -> data.map { it.habitsCompleted * 20 }
                        else -> emptyList()
                    }

                    if (values.isNotEmpty()) {
                        Column(modifier = Modifier.padding(bottom = 16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(2.dp)).background(metric.color))
                                    Text(metric.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                                }
                                Text("${values.maxOrNull() ?: 0}%", fontSize = 11.sp, color = TextDim)
                            }

                            Spacer(Modifier.height(8.dp))

                            // График в виде столбцов
                            Row(
                                modifier = Modifier.fillMaxWidth().height(60.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                val maxValue = 100
                                for (i in values.indices) {
                                    val height = (values[i].toFloat() / maxValue * 50).coerceAtLeast(4f)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.8f)
                                                .height(height.dp)
                                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                                .background(metric.color)
                                        )
                                        Text(
                                            SimpleDateFormat("d", Locale("ru")).format(data[i].date),
                                            fontSize = 8.sp,
                                            color = TextDim,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "💡 Нажмите на чипсы выше, чтобы добавить или убрать показатели",
                fontSize = 10.sp,
                color = TextDim
            )
        }
    }
}