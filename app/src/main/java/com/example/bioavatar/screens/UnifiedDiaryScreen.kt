package com.example.bioavatar.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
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
import com.example.bioavatar.data.DiaryEntrySnapshot
import com.example.bioavatar.repository.FirestoreRepository
import com.example.bioavatar.ui.theme.*
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.*

enum class MainMood(val emoji: String, val color: Color, val value: Int) {
    TERRIBLE("😫", AccentPink, 1),
    BAD("😔", AccentOrange, 2),
    NEUTRAL("😐", AccentBlue, 3),
    GOOD("🙂", AccentGreen, 4),
    GREAT("😄", AccentPurple, 5)
}

data class DiaryEntry(
    val id: Int,
    val date: Date,
    val mood: MainMood,
    val text: String,
    val imageBase64: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedDiaryScreen(vm: BioViewModel) {
    val scope = rememberCoroutineScope()
    val repository = remember { FirestoreRepository() }
    var entries by remember { mutableStateOf<List<DiaryEntry>>(emptyList()) }
    var selectedMood by remember { mutableStateOf<MainMood?>(null) }
    var entryText by remember { mutableStateOf("") }
    var imageBase64 by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var showImagePicker by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<DiaryEntry?>(null) }
    var showCalendar by remember { mutableStateOf(false) }
    var selectedDate by remember { mutableStateOf<Date?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    // Флаг первой загрузки
    var isFirstLoad by remember { mutableStateOf(true) }

    val filteredEntries = if (searchQuery.isNotBlank()) {
        entries.filter { it.text.contains(searchQuery, true) || it.mood.name.contains(searchQuery, true) }
    } else entries

    // Загрузка записей из Firebase
    fun loadEntriesFromFirestore() {
        scope.launch {
            isLoading = true
            try {
                val result = repository.loadDiaryEntries()
                result.onSuccess { snapshots ->
                    if (snapshots.isNotEmpty()) {
                        entries = snapshots.map { snapshot ->
                            DiaryEntry(
                                id = snapshot.id,
                                date = Date(snapshot.timestamp),
                                mood = MainMood.values().find { it.value == snapshot.moodValue } ?: MainMood.NEUTRAL,
                                text = snapshot.text,
                                imageBase64 = snapshot.imageBase64
                            )
                        }.sortedByDescending { it.date }
                    } else {
                        entries = emptyList()
                    }
                }.onFailure { e ->
                    Log.e("DiaryScreen", "Ошибка загрузки: ${e.message}")
                }
            } catch (e: Exception) {
                Log.e("DiaryScreen", "Исключение: ${e.message}")
            }
            isLoading = false
        }
    }

    // Сохранение записей в Firebase
    fun saveEntriesToFirestore(entriesToSave: List<DiaryEntry>) {
        scope.launch {
            try {
                val snapshots = entriesToSave.map { entry ->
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
                Log.d("DiaryScreen", "✅ Записи сохранены: ${snapshots.size}")
            } catch (e: Exception) {
                Log.e("DiaryScreen", "Ошибка сохранения: ${e.message}")
            }
        }
    }

    // Загружаем при старте
    LaunchedEffect(Unit) {
        loadEntriesFromFirestore()
        isFirstLoad = false
    }

    // Сохраняем при изменении (только после первой загрузки)
    LaunchedEffect(entries) {
        if (!isLoading && !isFirstLoad) {
            saveEntriesToFirestore(entries)
        }
    }

    // Обновляем настроение в ViewModel при добавлении новой записи
    LaunchedEffect(entries.firstOrNull()) {
        entries.firstOrNull()?.let { vm.moodLevel = it.mood.value }
    }

    // Записи для выбранной даты
    val selectedDateEntries = selectedDate?.let { date ->
        entries.filter {
            SimpleDateFormat("yyyyMMdd").format(it.date) == SimpleDateFormat("yyyyMMdd").format(date)
        }.sortedByDescending { it.date }
    } ?: emptyList()

    Column(modifier = Modifier.fillMaxSize().background(DeepSpace)) {
        TopAppBar(
            title = { Text("Дневник", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextWhite) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            actions = {
                IconButton(onClick = { showCalendar = true }) {
                    Icon(Icons.Default.CalendarMonth, null, tint = AccentPurple)
                }
                IconButton(onClick = { showStats = true }) {
                    Icon(Icons.Default.BarChart, null, tint = AccentPurple)
                }
                IconButton(onClick = { isSearching = !isSearching }) {
                    Icon(if (isSearching) Icons.Default.Close else Icons.Default.Search, null, tint = AccentPurple)
                }
            }
        )

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentPurple)
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                DateCard()

                if (isSearching) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Поиск...") },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = AccentPurple)
                    )
                }

                editingEntry?.let { entry ->
                    EditEntryDialog(
                        entry = entry,
                        onDismiss = { editingEntry = null },
                        onSave = { updated ->
                            entries = entries.map { if (it.id == updated.id) updated else it }
                            editingEntry = null
                        },
                        vm = vm
                    )
                }

                NewEntryForm(
                    selectedMood = selectedMood,
                    entryText = entryText,
                    imageBase64 = imageBase64,
                    onMoodSelect = { selectedMood = it },
                    onTextChange = { entryText = it },
                    onImageChange = { imageBase64 = it },
                    onSave = {
                        if (selectedMood != null && entryText.isNotBlank()) {
                            val newEntry = DiaryEntry(
                                id = (entries.maxOfOrNull { it.id } ?: -1) + 1,
                                date = Date(),
                                mood = selectedMood!!,
                                text = entryText,
                                imageBase64 = imageBase64
                            )
                            entries = listOf(newEntry) + entries
                            selectedMood = null
                            entryText = ""
                            imageBase64 = null
                        }
                    },
                    onImagePickerShow = { showImagePicker = true }
                )

                if (showStats) WeekStatsDialog(entries) { showStats = false }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (searchQuery.isNotBlank()) "Результаты поиска" else "Записи",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite
                    )
                    if (filteredEntries.isNotEmpty()) {
                        Surface(color = CardGray, shape = RoundedCornerShape(12.dp)) {
                            Text("${filteredEntries.size}", fontSize = 12.sp, color = TextWhite,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }

                if (filteredEntries.isEmpty()) {
                    EmptyStateView(isSearching && searchQuery.isNotBlank())
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filteredEntries) { entry ->
                            DiaryEntryCard(
                                entry = entry,
                                onEdit = { editingEntry = entry },
                                onDelete = { entries = entries.filter { it.id != entry.id } }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCalendar) {
        CalendarDialog(
            entries = entries,
            onDateSelected = { date ->
                selectedDate = date
                showCalendar = false
            },
            onDismiss = { showCalendar = false }
        )
    }

    if (selectedDate != null && selectedDateEntries.isNotEmpty()) {
        DateEntriesDialog(
            date = selectedDate!!,
            entries = selectedDateEntries,
            onDismiss = { selectedDate = null }
        )
    }

    if (showImagePicker) {
        ImagePickerDialog(
            onImageSelected = { imageBase64 = it; showImagePicker = false },
            onDismiss = { showImagePicker = false }
        )
    }
}

@Composable
private fun DateCard() {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        colors = CardDefaults.cardColors(containerColor = CardGray),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(Date()),
                    fontSize = 14.sp,
                    color = TextDim
                )
                Text("Как прошёл день?", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextWhite)
            }
            Surface(color = AccentPurple.copy(alpha = 0.2f), shape = CircleShape, modifier = Modifier.size(50.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("📝", fontSize = 24.sp) }
            }
        }
    }
}

@Composable
private fun NewEntryForm(
    selectedMood: MainMood?,
    entryText: String,
    imageBase64: String?,
    onMoodSelect: (MainMood?) -> Unit,
    onTextChange: (String) -> Unit,
    onImageChange: (String?) -> Unit,
    onSave: () -> Unit,
    onImagePickerShow: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
        colors = CardDefaults.cardColors(containerColor = CardGray),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Настроение", fontSize = 14.sp, color = TextDim, modifier = Modifier.padding(bottom = 12.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MainMood.values().forEach { mood ->
                    MoodButton(mood, selectedMood == mood) {
                        onMoodSelect(if (selectedMood == mood) null else mood)
                    }
                }
            }

            OutlinedTextField(
                value = entryText,
                onValueChange = onTextChange,
                placeholder = { Text("Что произошло сегодня?") },
                modifier = Modifier.fillMaxWidth().height(120.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = selectedMood?.color ?: AccentPurple,
                    cursorColor = selectedMood?.color ?: AccentPurple
                ),
                shape = RoundedCornerShape(16.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = onImagePickerShow, enabled = selectedMood != null) {
                    Icon(Icons.Default.Photo, null, tint = if (selectedMood != null) AccentPurple else TextDim)
                }
                Button(
                    onClick = onSave,
                    enabled = selectedMood != null && entryText.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = selectedMood?.color ?: AccentPurple)
                ) {
                    Text("Сохранить")
                }
            }

            imageBase64?.let {
                Spacer(modifier = Modifier.height(8.dp))
                SelectedImagePreview(it) { onImageChange(null) }
            }
        }
    }
}

@Composable
private fun MoodButton(mood: MainMood, isSelected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Surface(
            modifier = Modifier.size(52.dp),
            shape = CircleShape,
            color = if (isSelected) mood.color else CardDark,
            tonalElevation = if (isSelected) 4.dp else 0.dp
        ) {
            Box(contentAlignment = Alignment.Center) { Text(mood.emoji, fontSize = 24.sp) }
        }
        Spacer(Modifier.height(4.dp))
        Text(mood.name.take(3), fontSize = 10.sp, color = if (isSelected) mood.color else TextDim)
    }
}

@Composable
private fun DiaryEntryCard(entry: DiaryEntry, onEdit: () -> Unit, onDelete: () -> Unit) {
    var showFullText by remember { mutableStateOf(false) }
    val dateFormat = SimpleDateFormat("d MMM yyyy, HH:mm", Locale("ru"))

    Card(
        modifier = Modifier.fillMaxWidth().clickable { showFullText = !showFullText },
        colors = CardDefaults.cardColors(containerColor = CardGray),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = entry.mood.color, shape = CircleShape, modifier = Modifier.size(28.dp)) {
                        Box(contentAlignment = Alignment.Center) { Text(entry.mood.emoji, fontSize = 16.sp) }
                    }
                    Text(dateFormat.format(entry.date), fontSize = 12.sp, color = TextDim)
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Edit, null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Delete, null, tint = AccentPink, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                entry.text,
                fontSize = 14.sp,
                color = TextWhite,
                maxLines = if (showFullText) Int.MAX_VALUE else 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            entry.imageBase64?.let {
                Spacer(Modifier.height(8.dp))
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(it).crossfade(true).build(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

@Composable
private fun SelectedImagePreview(base64: String, onRemove: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(8.dp))) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(base64).crossfade(true).build(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        IconButton(
            onClick = onRemove,
            modifier = Modifier.align(Alignment.TopEnd).size(32.dp).clip(CircleShape).background(CardDark)
        ) {
            Icon(Icons.Default.Close, null, tint = TextWhite, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun EmptyStateView(isSearching: Boolean) {
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(color = CardGray, shape = CircleShape, modifier = Modifier.size(80.dp)) {
                Box(contentAlignment = Alignment.Center) { Text(if (isSearching) "🔍" else "📝", fontSize = 40.sp) }
            }
            Text(
                if (isSearching) "Ничего не найдено" else "Здесь пока пусто",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextWhite
            )
            Text(
                if (isSearching) "Попробуй изменить запрос" else "Создай первую запись",
                fontSize = 14.sp,
                color = TextDim
            )
        }
    }
}

@Composable
private fun EditEntryDialog(entry: DiaryEntry, onDismiss: () -> Unit, onSave: (DiaryEntry) -> Unit, vm: BioViewModel) {
    var editedText by remember { mutableStateOf(entry.text) }
    var editedMood by remember { mutableStateOf(entry.mood) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardGray),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Text("Редактировать", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextWhite)

                Spacer(Modifier.height(16.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    MainMood.values().forEach { mood ->
                        MoodButton(mood, editedMood == mood) { editedMood = mood }
                    }
                }

                Spacer(Modifier.height(16.dp))

                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = editedMood.color,
                        cursorColor = editedMood.color
                    ),
                    shape = RoundedCornerShape(16.dp)
                )

                Spacer(Modifier.height(20.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                        Text("Отмена")
                    }
                    Button(
                        onClick = {
                            onSave(entry.copy(text = editedText, mood = editedMood))
                            vm.moodLevel = editedMood.value
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = editedMood.color)
                    ) {
                        Text("Сохранить")
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekStatsDialog(entries: List<DiaryEntry>, onDismiss: () -> Unit) {
    val last7Days = remember {
        val calendar = Calendar.getInstance()
        (0..6).map { calendar.apply { add(Calendar.DAY_OF_YEAR, -1) }.time }.reversed()
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardGray),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Статистика", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, null, tint = TextDim) }
                }

                Spacer(Modifier.height(20.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val avgMood = if (entries.isNotEmpty()) entries.map { it.mood.value }.average().toInt() else 0
                    DiaryStatCardSmall("${entries.size}", "Записей", AccentPurple)
                    DiaryStatCardSmall("$avgMood/5", "Среднее", AccentGreen)
                    DiaryStatCardSmall(entries.maxByOrNull { it.mood.value }?.mood?.name?.take(3) ?: "-", "Лучшее", AccentOrange)
                }

                Spacer(Modifier.height(24.dp))

                Text("Динамика", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextWhite, modifier = Modifier.padding(bottom = 16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth().height(100.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    last7Days.forEach { date ->
                        val entry = entries.firstOrNull {
                            SimpleDateFormat("yyyyMMdd").format(it.date) == SimpleDateFormat("yyyyMMdd").format(date)
                        }
                        val moodValue = entry?.mood?.value ?: 0

                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            if (moodValue > 0) Text(entry!!.mood.emoji, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth(0.6f)
                                    .height((moodValue * 15).dp.coerceAtLeast(4.dp))
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(
                                        when (moodValue) {
                                            5 -> AccentPurple
                                            4 -> AccentGreen
                                            3 -> AccentBlue
                                            2 -> AccentOrange
                                            1 -> AccentPink
                                            else -> CardDark
                                        }
                                    )
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(SimpleDateFormat("E", Locale("ru")).format(date).take(2), fontSize = 12.sp, color = TextDim)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DiaryStatCardSmall(value: String, label: String, color: Color) {
    Card(
        modifier = Modifier.width(90.dp).height(70.dp),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
            Text(label, fontSize = 12.sp, color = TextDim)
        }
    }
}

@Composable
private fun ImagePickerDialog(onImageSelected: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { uriToBase64(context, it)?.let(onImageSelected) ?: onDismiss() } ?: onDismiss()
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardGray),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Text("Фото", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextWhite, modifier = Modifier.padding(bottom = 16.dp))
                Button(onClick = { launcher.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Photo, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Выбрать")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Отмена")
                }
            }
        }
    }
}

@Composable
private fun CalendarDialog(
    entries: List<DiaryEntry>,
    onDateSelected: (Date) -> Unit,
    onDismiss: () -> Unit
) {
    val calendar = remember { Calendar.getInstance() }
    var currentMonth by remember { mutableStateOf(Calendar.getInstance()) }
    val dateFormat = SimpleDateFormat("MMMM yyyy", Locale("ru"))

    fun hasEntryForDate(date: Date): Boolean {
        return entries.any {
            SimpleDateFormat("yyyyMMdd").format(it.date) == SimpleDateFormat("yyyyMMdd").format(date)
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
                    IconButton(onClick = {
                        currentMonth.apply { add(Calendar.MONTH, -1) }
                    }) {
                        Icon(Icons.Default.ChevronLeft, null, tint = AccentPurple)
                    }
                    Text(
                        dateFormat.format(currentMonth.time),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite
                    )
                    IconButton(onClick = {
                        currentMonth.apply { add(Calendar.MONTH, 1) }
                    }) {
                        Icon(Icons.Default.ChevronRight, null, tint = AccentPurple)
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { day ->
                        Text(
                            day,
                            fontSize = 12.sp,
                            color = TextDim,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                val firstDayOfMonth = currentMonth.clone() as Calendar
                firstDayOfMonth.set(Calendar.DAY_OF_MONTH, 1)
                val firstDayOfWeek = firstDayOfMonth.get(Calendar.DAY_OF_WEEK)
                val offset = if (firstDayOfWeek == Calendar.SUNDAY) 6 else firstDayOfWeek - 2
                val daysInMonth = currentMonth.getActualMaximum(Calendar.DAY_OF_MONTH)

                Column {
                    var day = 1
                    for (week in 0..5) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            for (i in 0..6) {
                                val weekIndex = week * 7 + i
                                if (weekIndex >= offset && day <= daysInMonth) {
                                    val date = currentMonth.clone() as Calendar
                                    date.set(Calendar.DAY_OF_MONTH, day)
                                    val hasEntry = hasEntryForDate(date.time)

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .padding(2.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (hasEntry) AccentPurple.copy(alpha = 0.3f)
                                                else Color.Transparent
                                            )
                                            .clickable {
                                                onDateSelected(date.time)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            day.toString(),
                                            fontSize = 14.sp,
                                            color = if (hasEntry) AccentPurple else TextWhite,
                                            fontWeight = if (hasEntry) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                    day++
                                } else {
                                    Box(
                                        modifier = Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    "⭐ Отмеченные дни содержат записи",
                    fontSize = 11.sp,
                    color = TextDim,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Закрыть")
                }
            }
        }
    }
}

@Composable
private fun DateEntriesDialog(
    date: Date,
    entries: List<DiaryEntry>,
    onDismiss: () -> Unit
) {
    val dateFormat = SimpleDateFormat("d MMMM yyyy", Locale("ru"))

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Записи за", fontSize = 12.sp, color = TextDim)
                        Text(
                            dateFormat.format(date),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, null, tint = TextDim)
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (entries.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Нет записей за этот день", color = TextDim)
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(entries) { entry ->
                            DiaryEntryCard(
                                entry = entry,
                                onEdit = {},
                                onDelete = {}
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun uriToBase64(context: android.content.Context, uri: Uri): String? = try {
    context.contentResolver.openInputStream(uri)?.use { inputStream ->
        val bitmap = BitmapFactory.decodeStream(inputStream)
        val scaledBitmap = if (bitmap.width > 800 || bitmap.height > 800) {
            val scale = minOf(800.0 / bitmap.width, 800.0 / bitmap.height)
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        } else bitmap
        ByteArrayOutputStream().use { outputStream ->
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
            Base64.encodeToString(outputStream.toByteArray(), Base64.DEFAULT)
        }
    }
} catch (e: Exception) { null }