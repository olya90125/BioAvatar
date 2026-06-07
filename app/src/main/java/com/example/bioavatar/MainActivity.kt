package com.example.bioavatar

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.bioavatar.auth.FirebaseAuthManager
import com.example.bioavatar.screens.*
import com.example.bioavatar.ui.theme.*
import com.example.bioavatar.utils.DateUtils
import com.example.bioavatar.utils.StepCounterManager
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.ACTIVITY_RECOGNITION),
                    1001
                )
            }
        }

        setContent {
            BioAvatarTheme {
                AppWithAuth()
            }
        }
    }
}

@Composable
fun AppWithAuth() {
    val authManager = remember { FirebaseAuthManager() }
    var isLoggedIn by remember { mutableStateOf(authManager.isUserLoggedIn) }

    LaunchedEffect(Unit) {
        isLoggedIn = authManager.isUserLoggedIn
    }

    if (isLoggedIn) {
        AppNavigation(
            onLogout = {
                authManager.logout()
                isLoggedIn = false
            },
            userId = authManager.currentUser?.uid
        )
    } else {
        AuthScreen(onLoginSuccess = { isLoggedIn = true })
    }
}

@Composable
fun AppNavigation(onLogout: () -> Unit, userId: String?) {
    val navController = rememberNavController()
    val vm: BioViewModel = viewModel()

    LaunchedEffect(userId) { vm.userId = userId }

    Scaffold(
        containerColor = DeepSpace,
        bottomBar = {
            val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route ?: "avatar"
            if (currentRoute != "profile") {
                CustomBottomNavBar(navController, currentRoute)
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "avatar",
            modifier = Modifier.padding(padding)
        ) {
            composable("avatar") { MainLayout(vm = vm, navController = navController) }
            composable("diary") { UnifiedDiaryScreen(vm = vm) }
            composable("habits") { HabitsScreen(vm = vm) }
            composable("analytics") { AnalyticsScreen(vm = vm) }
            composable("profile") {
                ProfileScreen(
                    onLogout = {
                        onLogout()
                        navController.navigate("avatar") { popUpTo(0) { inclusive = true } }
                    },
                    vm = vm
                )
            }
        }
    }
}

@Composable
fun MainLayout(vm: BioViewModel = viewModel(), navController: NavController) {
    var expandedCard by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val stepManager = remember { StepCounterManager(context) }
    var isGettingSteps by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Состояния для кнопки "Сохранить день"
    var isSavingDay by remember { mutableStateOf(false) }
    var saveSuccessMessage by remember { mutableStateOf<String?>(null) }
    val repository = remember { com.example.bioavatar.repository.FirestoreRepository() }

    // Функция сохранения показателей дня
    // Функция сохранения показателей дня
    // Функция сохранения показателей дня
    fun saveDayMetrics() {
        scope.launch {
            isSavingDay = true
            saveSuccessMessage = null
            try {
                val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                val today = dateFormat.format(java.util.Date())

                // Собираем данные о привычках за сегодня (ключи - String)
                val habitsToday = mutableMapOf<String, Boolean>()
                for (habit in vm.habits) {
                    val isCompletedToday = habit.completedDates.any { date ->
                        DateUtils.isSameDay(date, System.currentTimeMillis())
                    }
                    habitsToday[habit.id.toString()] = isCompletedToday
                }

                val metrics = com.example.bioavatar.data.DailyMetrics(
                    date = today,
                    sleepHours = vm.sleepHours,
                    sleepQuality = vm.sleepQuality,
                    sleepInterrupted = vm.sleepInterrupted,
                    stepsCount = vm.stepsCount,
                    workoutMinutes = vm.workoutMinutes,
                    activityDynamic = vm.activityDynamic,
                    mealsCount = vm.mealsCount,
                    foodQuality = vm.foodQuality,
                    enoughWater = vm.enoughWater,
                    moodLevel = vm.moodLevel,
                    bioCharge = vm.totalBioCharge,
                    habitsData = habitsToday,
                    savedAt = System.currentTimeMillis()
                )

                val result = repository.saveDailyMetrics(metrics)
                result.onSuccess {
                    // Обновляем рекордную серию
                    val currentGlobalStreak = DateUtils.calculateGlobalStreak(vm.habits)
                    repository.updateBestStreak(currentGlobalStreak)

                    saveSuccessMessage = "✅ День сохранён!"
                    kotlinx.coroutines.delay(3000)
                    saveSuccessMessage = null
                }.onFailure { e ->
                    saveSuccessMessage = "❌ Ошибка: ${e.message}"
                    kotlinx.coroutines.delay(3000)
                    saveSuccessMessage = null
                }
            } catch (e: Exception) {
                saveSuccessMessage = "❌ Ошибка: ${e.message}"
                kotlinx.coroutines.delay(3000)
                saveSuccessMessage = null
            } finally {
                isSavingDay = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Mind-Body Nexus",
            color = TextWhite,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 32.dp, bottom = 20.dp)
                .padding(horizontal = 24.dp)
        )

        AnimatedAvatar(vm.totalBioCharge, vm.avatarEmotion)

        Spacer(modifier = Modifier.height(8.dp))
        Text(text = "Био-заряд", color = TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(
            text = "${vm.totalBioCharge.toInt()}%",
            color = TextWhite,
            fontSize = 48.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp)
        )

        // Кнопка получения шагов
        Button(
            onClick = {
                scope.launch {
                    isGettingSteps = true
                    try {
                        if (stepManager.hasPermission()) {
                            val steps = stepManager.getTodaySteps()
                            if (steps > 0) {
                                vm.stepsCount = steps
                                Toast.makeText(context, "✅ Шаги обновлены: $steps", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "❌ Не удалось получить шаги (нет датчика)", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "❌ Нет разрешения на шаги", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, "❌ Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                    } finally {
                        isGettingSteps = false
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .padding(top = 16.dp),
            enabled = !isGettingSteps,
            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.Black),
            shape = RoundedCornerShape(20.dp)
        ) {
            if (isGettingSteps) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Black)
            } else {
                Icon(Icons.Default.DirectionsWalk, null, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Получить шаги с телефона", fontSize = 14.sp)
        }

        // Кнопка "Сохранить день"
        Button(
            onClick = { saveDayMetrics() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .padding(top = 8.dp),
            enabled = !isSavingDay,
            colors = ButtonDefaults.buttonColors(containerColor = AccentPurple, contentColor = Color.White),
            shape = RoundedCornerShape(20.dp)
        ) {
            if (isSavingDay) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White)
            } else {
                Icon(Icons.Default.Save, null, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Сохранить день", fontSize = 14.sp)
        }

        // Сообщение об успешном сохранении
        if (saveSuccessMessage != null) {
            Text(
                text = saveSuccessMessage!!,
                color = if (saveSuccessMessage!!.startsWith("✅")) AccentGreen else AccentPink,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Divider(color = CardGray, thickness = 1.dp, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
        Spacer(modifier = Modifier.height(24.dp))

        BioIndicatorsCompact(vm, expandedCard) { expandedCard = if (expandedCard == it) null else it }

        Spacer(modifier = Modifier.height(32.dp))
        Text(text = vm.dopamineText, color = SuccessColor, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(modifier = Modifier.height(32.dp))

        ExpandableStatsGrid(vm, expandedCard) { expandedCard = if (expandedCard == it) null else it }
        Spacer(modifier = Modifier.height(30.dp))
    }
}

@Composable
fun AnimatedAvatar(percent: Float, emotion: AvatarEmotion) {
    val infiniteTransition = rememberInfiniteTransition()
    val breathingScale by infiniteTransition.animateFloat(1f, 1.05f, infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    val rotationSlow by infiniteTransition.animateFloat(0f, 360f, infiniteRepeatable(tween(20000, easing = LinearEasing), RepeatMode.Restart))
    val rotationFast by infiniteTransition.animateFloat(360f, 0f, infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart))

    val glowColor = when (emotion) {
        AvatarEmotion.CRITICAL -> AccentPink
        AvatarEmotion.SAD -> AccentPurple
        AvatarEmotion.NEUTRAL -> AccentBlue
        AvatarEmotion.HAPPY -> AccentGreen
        AvatarEmotion.EXCITED -> SuccessColor
    }

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(320.dp)) {
        Canvas(modifier = Modifier.fillMaxSize().scale(breathingScale)) {
            drawCircle(brush = Brush.radialGradient(listOf(glowColor.copy(alpha = 0.15f), Color.Transparent), center = center, radius = size.minDimension / 2))
        }
        Canvas(modifier = Modifier.fillMaxSize().rotate(rotationSlow)) {
            val radius = size.minDimension * 0.45f
            repeat(12) { i ->
                val angle = (i * 30.0) * (Math.PI / 180)
                drawCircle(color = glowColor.copy(alpha = 0.4f), radius = 3.dp.toPx(), center = Offset(center.x + (radius * cos(angle)).toFloat(), center.y + (radius * sin(angle)).toFloat()))
            }
        }
        Canvas(modifier = Modifier.fillMaxSize().rotate(rotationFast)) {
            val radius = size.minDimension * 0.38f
            repeat(8) { i ->
                val angle = (i * 45.0) * (Math.PI / 180)
                drawCircle(color = TextWhite.copy(alpha = 0.6f), radius = 2.dp.toPx(), center = Offset(center.x + (radius * cos(angle)).toFloat(), center.y + (radius * sin(angle)).toFloat()))
            }
        }
        CircularProgressIndicator(progress = { percent / 100f }, modifier = Modifier.size(280.dp), color = glowColor, strokeWidth = 6.dp, trackColor = CardGray.copy(alpha = 0.5f), strokeCap = StrokeCap.Round)
        Box(modifier = Modifier.size(220.dp).border(2.dp, glowColor.copy(alpha = 0.5f), CircleShape).padding(4.dp).clip(CircleShape).background(Color.Black)) {
            Image(painter = painterResource(id = R.drawable.my_avatar), contentDescription = "User Avatar", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun BioIndicatorsCompact(vm: BioViewModel, expandedCard: String?, onCategoryClick: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        ClickableIndicatorRow("СОН", "${String.format("%.1f", vm.sleepHours)} ч", getSleepStatus(vm.sleepScore), AccentBlue, { onCategoryClick("Сон") }, Modifier.padding(horizontal = 24.dp))
        Spacer(modifier = Modifier.height(16.dp))
        ClickableIndicatorRow("АКТИВНОСТЬ", if (vm.workoutMinutes > 0) "${vm.workoutMinutes} мин. тренировок" else "${vm.stepsCount} шагов", getActivityStatus(vm.activityScore), AccentGreen, { onCategoryClick("Активность") }, Modifier.padding(horizontal = 24.dp))
        Spacer(modifier = Modifier.height(16.dp))
        ClickableIndicatorRow("ПИТАНИЕ", when (vm.foodQuality) { 1 -> "Нерегулярное"; 2 -> "Умеренное"; 3 -> "Сбалансированное"; else -> "Нерегулярное" }, getFoodStatus(vm.foodScore), AccentOrange, { onCategoryClick("Питание") }, Modifier.padding(horizontal = 24.dp))
        Spacer(modifier = Modifier.height(16.dp))
        ClickableIndicatorRow("НАСТРОЕНИЕ", when (vm.moodLevel) { 1 -> "Упадок (😢)"; 2 -> "Неважное (😔)"; 3 -> "Нейтральное (😐)"; 4 -> "Спокойное (😊)"; 5 -> "Отличное (😄)"; else -> "Нейтральное (😐)" }, getMoodStatus(vm.moodScore), AccentPurple, { onCategoryClick("Настроение") }, Modifier.padding(horizontal = 24.dp))
    }
}

@Composable
fun ClickableIndicatorRow(title: String, value: String, status: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth().clickable(onClick = onClick), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(text = title, color = TextDim, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Column(horizontalAlignment = Alignment.End) {
            Text(text = value, color = TextWhite, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(text = status, color = color, fontSize = 14.sp)
        }
    }
}

fun getSleepStatus(score: Float): String = when { score >= 85 -> "(Оптимально)"; score >= 60 -> "(Хорошо)"; else -> "(Требует улучшений)" }
fun getActivityStatus(score: Float): String = when { score >= 80 -> "(Отлично)"; score >= 50 -> "(Нормально)"; else -> "(Мало активности)" }
fun getFoodStatus(score: Float): String = when { score >= 85 -> "(Оптимально)"; score >= 60 -> "(Хорошо)"; else -> "(Требует внимания)" }
fun getMoodStatus(score: Float): String = when { score >= 80 -> "(Отличное)"; score >= 60 -> "(Хорошее)"; else -> "(Требует заботы)" }

@Composable
fun CustomBottomNavBar(navController: NavController, currentRoute: String) {
    NavigationBar(containerColor = CardDark, tonalElevation = 0.dp) {
        NavigationBarItem(selected = currentRoute == "avatar", onClick = { navController.navigate("avatar") }, icon = { Icon(Icons.Rounded.Person, null) }, label = { Text("Аватар") })
        NavigationBarItem(selected = currentRoute == "diary", onClick = { navController.navigate("diary") }, icon = { Icon(Icons.Rounded.Book, null) }, label = { Text("Дневник") })
        NavigationBarItem(selected = currentRoute == "habits", onClick = { navController.navigate("habits") }, icon = { Icon(Icons.Rounded.CheckCircle, null) }, label = { Text("Привычки") })
        NavigationBarItem(selected = currentRoute == "analytics", onClick = { navController.navigate("analytics") }, icon = { Icon(Icons.Rounded.Analytics, null) }, label = { Text("Аналитика") })
        NavigationBarItem(selected = currentRoute == "profile", onClick = { navController.navigate("profile") }, icon = { Icon(Icons.Rounded.Settings, null) }, label = { Text("Профиль") })
    }
}

@Composable
fun ExpandableStatsGrid(vm: BioViewModel, expandedCard: String?, onExpand: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        SleepCard(vm, expandedCard == "Сон") { onExpand("Сон") }
        ActivityCard(vm, expandedCard == "Активность") { onExpand("Активность") }
        FoodCard(vm, expandedCard == "Питание") { onExpand("Питание") }
        MoodCard(vm, expandedCard == "Настроение") { onExpand("Настроение") }
    }
}

@Composable
fun SleepCard(vm: BioViewModel, isExpanded: Boolean, onClick: () -> Unit) {
    StatCard("Сон", vm.sleepScore, Icons.Rounded.Bedtime, AccentBlue, isExpanded, onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
            Column {
                Text("Продолжительность сна: ${String.format("%.1f", vm.sleepHours)} ч", color = TextWhite, fontSize = 14.sp)
                Slider(
                    value = vm.sleepHours,
                    onValueChange = { vm.sleepHours = it },
                    valueRange = 0f..12f,
                    steps = 23,
                    colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue, inactiveTrackColor = CardGray)
                )
            }
            Column {
                Text("Как себя чувствуешь после сна?", color = TextWhite, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("😪", "😐", "😌", "😃").forEachIndexed { i, e ->
                        TextButton(
                            onClick = { vm.sleepQuality = i + 1 },
                            colors = ButtonDefaults.textButtonColors(contentColor = if (vm.sleepQuality == i + 1) AccentBlue else TextDim)
                        ) {
                            Text(e, fontSize = 24.sp)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Сон был прерывистым?", color = TextWhite, fontSize = 14.sp)
                Switch(
                    checked = vm.sleepInterrupted,
                    onCheckedChange = { vm.sleepInterrupted = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = AccentBlue, checkedTrackColor = AccentBlue.copy(alpha = 0.5f))
                )
            }
        }
    }
}

@Composable
fun ActivityCard(vm: BioViewModel, isExpanded: Boolean, onClick: () -> Unit) {
    StatCard("Активность", vm.activityScore, Icons.Rounded.DirectionsRun, AccentGreen, isExpanded, onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
            Column {
                Text("Шаги сегодня: ${vm.stepsCount}", color = TextWhite, fontSize = 14.sp)
                Slider(
                    value = vm.stepsCount.toFloat(),
                    onValueChange = { vm.stepsCount = it.toInt() },
                    valueRange = 0f..15000f,
                    steps = 14,
                    colors = SliderDefaults.colors(thumbColor = AccentGreen, activeTrackColor = AccentGreen, inactiveTrackColor = CardGray)
                )
            }
            Column {
                Text("Тренировка: ${vm.workoutMinutes} мин", color = TextWhite, fontSize = 14.sp)
                Slider(
                    value = vm.workoutMinutes.toFloat(),
                    onValueChange = { vm.workoutMinutes = it.toInt() },
                    valueRange = 0f..120f,
                    steps = 11,
                    colors = SliderDefaults.colors(thumbColor = AccentGreen, activeTrackColor = AccentGreen, inactiveTrackColor = CardGray)
                )
            }
            Column {
                Text("Как часто вставал и двигался?", color = TextWhite, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("Почти не вставал", "Пару раз", "Каждый час").forEachIndexed { i, l ->
                        FilterChip(
                            selected = vm.activityDynamic == i + 1,
                            onClick = { vm.activityDynamic = i + 1 },
                            label = { Text(l, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AccentGreen, selectedLabelColor = TextWhite),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FoodCard(vm: BioViewModel, isExpanded: Boolean, onClick: () -> Unit) {
    StatCard("Питание", vm.foodScore, Icons.Rounded.Fastfood, AccentOrange, isExpanded, onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
            Column {
                Text("Полноценных приемов пищи:", color = TextWhite, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(0, 1, 2, 3, 4).forEach { c ->
                        FilterChip(
                            selected = vm.mealsCount == c,
                            onClick = { vm.mealsCount = c },
                            label = { Text(c.toString(), fontSize = 14.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AccentOrange, selectedLabelColor = TextWhite)
                        )
                    }
                }
            }
            Column {
                Text("Были ли перекусы/фастфуд?", color = TextWhite, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("Много вредного", "Немного сладкого", "Только полезное").forEachIndexed { i, l ->
                        FilterChip(
                            selected = vm.foodQuality == i + 1,
                            onClick = { vm.foodQuality = i + 1 },
                            label = { Text(l, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AccentOrange, selectedLabelColor = TextWhite),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Пил достаточно воды?", color = TextWhite, fontSize = 14.sp)
                Switch(
                    checked = vm.enoughWater,
                    onCheckedChange = { vm.enoughWater = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = AccentOrange, checkedTrackColor = AccentOrange.copy(alpha = 0.5f))
                )
            }
        }
    }
}

@Composable
fun MoodCard(vm: BioViewModel, isExpanded: Boolean, onClick: () -> Unit) {
    StatCard("Настроение", vm.moodScore, Icons.Rounded.Psychology, AccentPurple, isExpanded, onClick) {
        Column {
            Text("Какое у тебя общее настроение за день?", color = TextWhite, fontSize = 14.sp, modifier = Modifier.padding(bottom = 15.dp))
            Row(horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("😢 Упадок" to 1, "😔 Неважное" to 2, "😐 Нейтральное" to 3, "🙂 Хорошее" to 4, "😄 Отличное!" to 5).forEach { (e, l) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { vm.moodLevel = l }) {
                        Text(e.split(" ")[0], fontSize = 32.sp, color = if (vm.moodLevel == l) AccentPurple else TextDim)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(e.split(" ")[1], fontSize = 10.sp, color = if (vm.moodLevel == l) AccentPurple else TextDim, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun StatCard(title: String, score: Float, icon: ImageVector, color: Color, isExpanded: Boolean, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).animateContentSize().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = CardGray), shape = RoundedCornerShape(20.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(45.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = color, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(15.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = TextWhite, fontWeight = FontWeight.Bold)
                    Text(when { score >= 90 -> "Отлично!"; score >= 70 -> "Хорошо"; score >= 50 -> "Нормально"; else -> "Требует внимания" }, color = TextDim, fontSize = 12.sp)
                }
                Text("${score.toInt()}%", color = color, fontWeight = FontWeight.Black, fontSize = 20.sp)
            }
            if (isExpanded) {
                Spacer(modifier = Modifier.height(20.dp))
                Divider(color = DeepSpace)
                Spacer(modifier = Modifier.height(15.dp))
                content()
            }
        }
    }
}