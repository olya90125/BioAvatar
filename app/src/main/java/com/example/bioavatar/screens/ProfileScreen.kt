package com.example.bioavatar.screens

import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.bioavatar.BioViewModel
import com.example.bioavatar.auth.FirebaseAuthManager
import com.example.bioavatar.repository.FirestoreRepository
import com.example.bioavatar.ui.theme.*
import com.example.bioavatar.utils.DateUtils
import com.example.bioavatar.utils.ExportManager
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

data class Achievement(
    val id: Int,
    val name: String,
    val description: String,
    val icon: String,
    val isUnlocked: Boolean,
    val progress: Int,
    val target: Int
)

@Composable
fun ProfileScreen(
    onLogout: () -> Unit,
    vm: BioViewModel,
    authManager: FirebaseAuthManager = FirebaseAuthManager()
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var userData by remember { mutableStateOf<Map<String, Any>?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isEditing by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf("") }
    var avatarUrl by remember { mutableStateOf<String?>(null) }
    var isUploadingAvatar by remember { mutableStateOf(false) }

    var totalHabitsCompleted by remember { mutableStateOf(0) }
    var totalDiaryEntries by remember { mutableStateOf(0) }
    var currentStreak by remember { mutableStateOf(0) }
    var achievements by remember { mutableStateOf<List<Achievement>>(emptyList()) }
    var showAchievementsDialog by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }

    val storage = FirebaseStorage.getInstance()
    val storageRef = storage.reference
    val repository = FirestoreRepository()

    LaunchedEffect(Unit) {
        isLoading = true
        val result = authManager.getUserData()
        result.onSuccess { data ->
            userData = data
            editName = data["name"] as? String ?: "Пользователь"
            avatarUrl = data["avatarUrl"] as? String
        }

        totalHabitsCompleted = vm.habits.sumOf { habit ->
            habit.completedDates.size
        }
        totalDiaryEntries = vm.diaryEntries.size

        // Используем DateUtils
        currentStreak = DateUtils.calculateGlobalStreak(vm.habits)

        // Обновляем рекордную серию в Firebase
        val bestStreakFromFirebase = (userData?.get("bestStreak") as? Long)?.toInt() ?: 0
        if (currentStreak > bestStreakFromFirebase) {
            scope.launch {
                repository.updateBestStreak(currentStreak)
            }
        }

        achievements = calculateAchievements(
            level = (userData?.get("level") as? Long)?.toInt() ?: 1,
            totalXP = (userData?.get("totalXP") as? Long)?.toInt() ?: 0,
            habitsCompleted = totalHabitsCompleted,
            diaryEntries = totalDiaryEntries,
            bestStreak = maxOf(currentStreak, bestStreakFromFirebase)
        )

        // Проверяем и сохраняем новые достижения
        scope.launch {
            vm.checkAndSaveAchievements(achievements) { achievementName ->
                Toast.makeText(context, "🏆 Новое достижение: $achievementName!", Toast.LENGTH_LONG).show()
            }
        }

        isLoading = false
    }

    suspend fun uploadImageToStorage(uri: Uri): String? {
        return try {
            val userId = authManager.currentUser?.uid ?: return null
            val fileName = "avatars/$userId/profile_${System.currentTimeMillis()}.jpg"
            val imageRef = storageRef.child(fileName)

            val inputStream = context.contentResolver.openInputStream(uri)
            val bitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
            val scaledBitmap = if (bitmap.width > 500) {
                android.graphics.Bitmap.createScaledBitmap(bitmap, 500, 500, true)
            } else bitmap

            val byteArrayOutputStream = java.io.ByteArrayOutputStream()
            scaledBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, byteArrayOutputStream)
            val data = byteArrayOutputStream.toByteArray()

            val uploadTask = imageRef.putBytes(data)
            uploadTask.await()

            val downloadUrl = imageRef.downloadUrl.await()
            downloadUrl.toString()
        } catch (e: Exception) {
            Log.e("ProfileScreen", "Ошибка загрузки фото: ${e.message}")
            null
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                isUploadingAvatar = true
                val url = uploadImageToStorage(it)
                if (url != null) {
                    avatarUrl = url
                    authManager.updateProfile(editName, url)
                    Toast.makeText(context, "✅ Фото обновлено", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "❌ Ошибка загрузки фото", Toast.LENGTH_SHORT).show()
                }
                isUploadingAvatar = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(DeepSpace, CardDark)
                )
            )
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = AccentPurple
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Аватар
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(AccentPurple.copy(alpha = 0.3f), Color.Transparent)
                            )
                        )
                        .clickable {
                            if (!isUploadingAvatar) {
                                imagePickerLauncher.launch("image/*")
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isUploadingAvatar) {
                        CircularProgressIndicator(color = AccentPurple)
                    } else if (avatarUrl != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(avatarUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = "Avatar",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            Icons.Default.Person,
                            null,
                            modifier = Modifier.size(60.dp),
                            tint = TextWhite
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(AccentPurple)
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.CameraAlt,
                            null,
                            modifier = Modifier.fillMaxSize(),
                            tint = TextWhite
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Имя пользователя
                if (isEditing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentPurple
                            )
                        )
                        IconButton(onClick = {
                            scope.launch {
                                authManager.updateProfile(editName, avatarUrl)
                                isEditing = false
                                authManager.getUserData().onSuccess { userData = it }
                                Toast.makeText(context, "✅ Имя обновлено", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Icon(Icons.Default.Check, null, tint = AccentGreen)
                        }
                        IconButton(onClick = { isEditing = false }) {
                            Icon(Icons.Default.Close, null, tint = AccentPink)
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = userData?.get("name") as? String ?: "Пользователь",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite
                        )
                        IconButton(onClick = { isEditing = true }) {
                            Icon(Icons.Default.Edit, null, tint = AccentPurple, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                Text(
                    text = userData?.get("email") as? String ?: "",
                    fontSize = 14.sp,
                    color = TextDim,
                    modifier = Modifier.padding(top = 4.dp)
                )

                val createdAt = userData?.get("createdAt") as? com.google.firebase.Timestamp
                if (createdAt != null) {
                    Text(
                        text = "С нами с ${SimpleDateFormat("dd.MM.yyyy", Locale("ru")).format(createdAt.toDate())}",
                        fontSize = 11.sp,
                        color = TextDim,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Карточка статистики
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardGray),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            ProfileStatItem(
                                value = "${userData?.get("level") ?: 1}",
                                label = "Уровень",
                                color = AccentPurple
                            )
                            ProfileStatItem(
                                value = "${userData?.get("totalXP") ?: 0}",
                                label = "Всего XP",
                                color = AccentOrange
                            )
                            ProfileStatItem(
                                value = "$currentStreak",
                                label = "Текущая серия",
                                color = AccentGreen
                            )
                        }

                        Divider(color = CardDark)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatItemSmall(
                                value = "$totalHabitsCompleted",
                                label = "Привычек выполнено",
                                icon = "✅"
                            )
                            StatItemSmall(
                                value = "$totalDiaryEntries",
                                label = "Записей в дневнике",
                                icon = "📝"
                            )
                            StatItemSmall(
                                value = "${userData?.get("bestStreak") ?: 0}",
                                label = "Рекордная серия",
                                icon = "🏆"
                            )
                        }

                        val currentXP = (userData?.get("totalXP") as? Long)?.toInt() ?: 0
                        val xpToNextLevel = 100 - (currentXP % 100)
                        val progress = (currentXP % 100) / 100f

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Прогресс до уровня ${((userData?.get("level") as? Long)?.toInt() ?: 1) + 1}",
                                    fontSize = 12.sp,
                                    color = TextDim
                                )
                                Text("$xpToNextLevel XP", fontSize = 12.sp, color = AccentOrange)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = progress,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                color = AccentPurple,
                                trackColor = CardDark
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAchievementsDialog = true },
                    colors = CardDefaults.cardColors(containerColor = CardGray.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("🏆", fontSize = 24.sp)
                            Column {
                                Text("Достижения", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                                Text("${achievements.count { it.isUnlocked }} из ${achievements.size} получено", fontSize = 11.sp, color = TextDim)
                            }
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = TextDim)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showStatsDialog = true },
                    colors = CardDefaults.cardColors(containerColor = CardGray.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("📊", fontSize = 24.sp)
                            Column {
                                Text("Подробная статистика", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                                Text("Анализ твоей активности", fontSize = 11.sp, color = TextDim)
                            }
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = TextDim)
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Экспорт данных
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                val json = ExportManager.exportAllData(vm.habits, vm.diaryEntries, userData)
                                val fileName = ExportManager.saveJsonToFile(context, json)
                                Toast.makeText(context, "✅ Экспорт завершён!\nФайл: $fileName", Toast.LENGTH_LONG).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "❌ Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Download, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Экспорт всех данных")
                }

                // Кнопка выхода
                Button(
                    onClick = {
                        authManager.logout()
                        onLogout()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentPink.copy(alpha = 0.2f)
                    )
                ) {
                    Icon(Icons.Default.Logout, null, tint = AccentPink)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Выйти из аккаунта", color = AccentPink)
                }
            }
        }
    }

    if (showAchievementsDialog) {
        AchievementsDialog(
            achievements = achievements,
            onDismiss = { showAchievementsDialog = false }
        )
    }

    if (showStatsDialog) {
        StatsDialog(
            habits = vm.habits,
            diaryEntries = vm.diaryEntries,
            userData = userData,
            onDismiss = { showStatsDialog = false }
        )
    }
}

@Composable
fun ProfileStatItem(value: String, label: String, color: Color) {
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
fun StatItemSmall(value: String, label: String, icon: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(icon, fontSize = 16.sp)
            Text(
                text = value,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextWhite
            )
        }
        Text(
            text = label,
            fontSize = 10.sp,
            color = TextDim,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

fun calculateAchievements(
    level: Int,
    totalXP: Int,
    habitsCompleted: Int,
    diaryEntries: Int,
    bestStreak: Int
): List<Achievement> {
    return listOf(
        Achievement(
            1, "Новичок", "Достигнуть 2 уровня", "🌱",
            isUnlocked = level >= 2,
            progress = minOf(level, 2),
            target = 2
        ),
        Achievement(
            2, "Опытный", "Достигнуть 5 уровня", "🌟",
            isUnlocked = level >= 5,
            progress = minOf(level, 5),
            target = 5
        ),
        Achievement(
            3, "Мастер", "Достигнуть 10 уровня", "👑",
            isUnlocked = level >= 10,
            progress = minOf(level, 10),
            target = 10
        ),
        Achievement(
            4, "Первые шаги", "Выполнить 10 привычек", "✅",
            isUnlocked = habitsCompleted >= 10,
            progress = minOf(habitsCompleted, 10),
            target = 10
        ),
        Achievement(
            5, "Привычка - вторая натура", "Выполнить 50 привычек", "🔥",
            isUnlocked = habitsCompleted >= 50,
            progress = minOf(habitsCompleted, 50),
            target = 50
        ),
        Achievement(
            6, "Дневник", "Написать 10 записей", "📝",
            isUnlocked = diaryEntries >= 10,
            progress = minOf(diaryEntries, 10),
            target = 10
        ),
        Achievement(
            7, "Писатель", "Написать 50 записей", "📚",
            isUnlocked = diaryEntries >= 50,
            progress = minOf(diaryEntries, 50),
            target = 50
        ),
        Achievement(
            8, "Серия 7", "7 дней подряд с привычками", "⚡",
            isUnlocked = bestStreak >= 7,
            progress = minOf(bestStreak, 7),
            target = 7
        ),
        Achievement(
            9, "Серия 30", "30 дней подряд с привычками", "🏆",
            isUnlocked = bestStreak >= 30,
            progress = minOf(bestStreak, 30),
            target = 30
        ),
        Achievement(
            10, "1000 XP", "Накопить 1000 очков опыта", "⭐",
            isUnlocked = totalXP >= 1000,
            progress = minOf(totalXP, 1000),
            target = 1000
        )
    )
}

@Composable
fun AchievementsDialog(achievements: List<Achievement>, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardGray),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                Text("🏆 Достижения", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                Text("Коллекция твоих наград", fontSize = 12.sp, color = TextDim)

                Spacer(Modifier.height(16.dp))

                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(achievements) { achievement ->
                        AchievementCard(achievement)
                    }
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
fun AchievementCard(achievement: Achievement) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (achievement.isUnlocked)
                AccentGreen.copy(alpha = 0.2f)
            else
                CardDark
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(achievement.icon, fontSize = 32.sp)

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    achievement.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (achievement.isUnlocked) AccentGreen else TextWhite
                )
                Text(achievement.description, fontSize = 11.sp, color = TextDim)

                if (!achievement.isUnlocked) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = achievement.progress.toFloat() / achievement.target,
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = AccentOrange,
                        trackColor = CardGray
                    )
                    Text(
                        "${achievement.progress}/${achievement.target}",
                        fontSize = 9.sp,
                        color = TextDim
                    )
                }
            }

            if (achievement.isUnlocked) {
                Icon(Icons.Default.EmojiEvents, null, tint = AccentOrange, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
fun StatsDialog(habits: List<Habit>, diaryEntries: List<DiaryEntry>, userData: Map<String, Any>?, onDismiss: () -> Unit) {
    val moodCounts = mutableMapOf<Int, Int>()
    for (entry in diaryEntries) {
        moodCounts[entry.mood.value] = (moodCounts[entry.mood.value] ?: 0) + 1
    }

    val bestMood = moodCounts.maxByOrNull { it.value }?.key ?: 3
    val bestMoodEmoji = when (bestMood) {
        1 -> "😫"
        2 -> "😔"
        3 -> "😐"
        4 -> "🙂"
        else -> "😄"
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.7f)
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardGray),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                Text("📊 Детальная статистика", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                Spacer(Modifier.height(16.dp))

                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        StatInfoCard("Всего привычек", "${habits.size}", "✅")
                    }
                    item {
                        StatInfoCard("Всего выполнено", "${habits.sumOf { it.completedDates.size }}", "🔥")
                    }
                    item {
                        val bestHabit = habits.maxByOrNull { it.completedDates.size }
                        StatInfoCard("Лучшая привычка", bestHabit?.name ?: "-", "🏆")
                    }
                    item {
                        val worstHabit = habits.minByOrNull { it.completedDates.size }
                        StatInfoCard("Самая редкая привычка", worstHabit?.name ?: "-", "⚠️")
                    }
                    item {
                        StatInfoCard("Любимое настроение", "$bestMoodEmoji (${bestMood}/5)", "😊")
                    }
                    item {
                        StatInfoCard("Всего XP", "${userData?.get("totalXP") ?: 0}", "⭐")
                    }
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
fun StatInfoCard(title: String, value: String, icon: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(icon, fontSize = 20.sp)
                Text(title, fontSize = 13.sp, color = TextWhite)
            }
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AccentPurple)
        }
    }
}