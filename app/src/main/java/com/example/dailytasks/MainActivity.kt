package com.example.dailytasks

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File
import java.time.LocalDate

const val COOLDOWN_MS = 30 * 60 * 1000L // 30 минут в миллисекундах

enum class TaskStatus {
    PENDING,
    COMPLETED,
    SKIPPED
}

data class Task(
    val id: Int,
    val group: String,
    val title: String,
    val description: String,
    val points: Int,
    val status: TaskStatus = TaskStatus.PENDING,
    val completedCount: Int = 0,
    val cooldownUntil: Long = 0L
) {
    val isDailyRecurring: Boolean
        get() = group.equals("Повседневные", ignoreCase = true)
}

fun parseTasksText(text: String) = text.lineSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() && !it.startsWith("#") }
    .mapIndexedNotNull { index, line ->
        val parts = line.split("|").map { it.trim() }
        if (parts.size >= 4) {
            Task(
                id = index + 1,
                group = parts.getOrElse(0) { "Общее" },
                title = parts.getOrElse(1) { "Без названия" },
                description = parts.getOrElse(2) { "" },
                points = parts.getOrElse(3) { "10" }.toIntOrNull() ?: 10
            )
        } else null
    }
    .toList()

fun loadAllTasks(context: Context) = run {
    val customFile = File(context.filesDir, "custom_tasks.txt")
    val parsedCustom = if (customFile.exists()) {
        parseTasksText(customFile.readText(Charsets.UTF_8))
    } else emptyList()

    if (parsedCustom.isNotEmpty()) {
        parsedCustom
    } else {
        try {
            val assetText = context.assets.open("tasks.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseTasksText(assetText)
        } catch (e: Exception) {
            emptyList()
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    DailyTasksScreen()
                }
            }
        }
    }
}
@Composable
fun DailyTasksScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("daily_tasks_v3_prefs", Context.MODE_PRIVATE) }
    val today = remember { LocalDate.now().toString() }

    var allTasks by remember { mutableStateOf(loadAllTasks(context)) }
    var totalPoints by remember { mutableIntStateOf(prefs.getInt("total_points", 0)) }
    var dailyTasks by remember { mutableStateOf(loadOrGenerateDailyTasks(prefs, today, allTasks)) }
    var selectedTask by remember { mutableStateOf<Task?>(null) }
    var showServiceMenu by remember { mutableStateOf(false) }

    // Живой таймер, обновляющий текущее время каждую секунду для обратного отсчёта
    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            currentTime = System.currentTimeMillis()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val content = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() } ?: ""
                val importedTasks = parseTasksText(content)

                if (importedTasks.isNotEmpty()) {
                    File(context.filesDir, "custom_tasks.txt").writeText(content, Charsets.UTF_8)
                    allTasks = importedTasks
                    dailyTasks = generateTodayList(allTasks)
                    saveProgress(prefs, today, dailyTasks, totalPoints)
                    Toast.makeText(context, "Загружено заданий: ${importedTasks.size}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Ошибка: неверный формат или пустой файл", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Не удалось прочитать файл", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val groupedTasks = remember(dailyTasks) {
        dailyTasks.groupBy { it.group }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Daily Tasks",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Box {
                OutlinedButton(
                    onClick = { showServiceMenu = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Сервис",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Сервис")
                }

                DropdownMenu(
                    expanded = showServiceMenu,
                    onDismissRequest = { showServiceMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Импорт списка (.txt)") },
                        onClick = {
                            showServiceMenu = false
                            importLauncher.launch(arrayOf("text/plain", "*/*"))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Сбросить к стандартному списку") },
                        onClick = {
                            showServiceMenu = false
                            val customFile = File(context.filesDir, "custom_tasks.txt")
                            if (customFile.exists()) customFile.delete()
                            allTasks = loadAllTasks(context)
                            dailyTasks = generateTodayList(allTasks)
                            saveProgress(prefs, today, dailyTasks, totalPoints)
                            Toast.makeText(context, "Возвращён стандартный список", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Ваши баллы",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "$totalPoints",
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Text(
            text = "Задания на сегодня ($today):",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        if (allTasks.isEmpty()) {
            Text(
                text = "Список заданий пуст. Импортируйте файл через меню Сервис.",
                color = MaterialTheme.colorScheme.error
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                groupedTasks.forEach { (groupName, tasksInGroup) ->
                    item(key = "header_$groupName") {
                        Text(
                            text = groupName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }

                    items(tasksInGroup, key = { it.id }) { task ->
                        TaskButtonCard(
                            task = task,
                            currentTime = currentTime,
                            onClick = { selectedTask = task }
                        )
                    }
                }
            }
        }

        Button(
            onClick = {
                dailyTasks = generateTodayList(allTasks)
                saveProgress(prefs, today, dailyTasks, totalPoints)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Text("Сгенерировать новые 5 заданий")
        }
    }
    selectedTask?.let { task ->
        TaskDetailDialog(
            task = task,
            currentTime = currentTime,
            onDismiss = { selectedTask = null },
            onComplete = {
                if (task.isDailyRecurring) {
                    if (currentTime >= task.cooldownUntil) {
                        totalPoints += task.points
                        val nextAvailable = currentTime + COOLDOWN_MS
                        dailyTasks = dailyTasks.map {
                            if (it.id == task.id) {
                                it.copy(
                                    completedCount = it.completedCount + 1,
                                    cooldownUntil = nextAvailable
                                )
                            } else it
                        }
                        saveProgress(prefs, today, dailyTasks, totalPoints)
                    }
                } else {
                    if (task.status != TaskStatus.COMPLETED) {
                        totalPoints += task.points
                    }
                    dailyTasks = dailyTasks.map {
                        if (it.id == task.id) it.copy(status = TaskStatus.COMPLETED) else it
                    }
                    saveProgress(prefs, today, dailyTasks, totalPoints)
                }
                selectedTask = null
            },
            onSkipToday = {
                if (task.status == TaskStatus.COMPLETED) {
                    totalPoints -= task.points
                }
                dailyTasks = dailyTasks.map {
                    if (it.id == task.id) it.copy(status = TaskStatus.SKIPPED) else it
                }
                saveProgress(prefs, today, dailyTasks, totalPoints)
                selectedTask = null
            }
        )
    }
}

@Composable
fun TaskButtonCard(task: Task, currentTime: Long, onClick: () -> Unit) {
    val isRecurring = task.isDailyRecurring
    val remainingMs = if (isRecurring) (task.cooldownUntil - currentTime).coerceAtLeast(0L) else 0L
    val isOnCooldown = isRecurring && remainingMs > 0L

    val isCompleted = !isRecurring && task.status == TaskStatus.COMPLETED
    val isSkipped = !isRecurring && task.status == TaskStatus.SKIPPED
    val isCardEnabled = !isOnCooldown

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isSkipped || isOnCooldown) 0.55f else 1f)
            .clickable(enabled = isCardEnabled) { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isCompleted -> MaterialTheme.colorScheme.secondaryContainer
                isSkipped || isOnCooldown -> MaterialTheme.colorScheme.surfaceVariant
                else -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )

                if (isRecurring) {
                    val statusLine = buildString {
                        append("Выполнено сегодня: ${task.completedCount}")
                        if (isOnCooldown) {
                            val totalSec = (remainingMs + 999) / 1000
                            val mins = totalSec / 60
                            val secs = totalSec % 60
                            append(" • Перезарядка %02d:%02d".format(mins, secs))
                        }
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isOnCooldown) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                    )
                } else if (isCompleted || isSkipped) {
                    Text(
                        text = if (isCompleted) "Выполнено" else "Отложено (не сегодня)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "+${task.points}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}
@Composable
fun TaskDetailDialog(
    task: Task,
    currentTime: Long,
    onDismiss: () -> Unit,
    onComplete: () -> Unit,
    onSkipToday: () -> Unit
) {
    val isRecurring = task.isDailyRecurring
    val remainingMs = if (isRecurring) (task.cooldownUntil - currentTime).coerceAtLeast(0L) else 0L
    val isOnCooldown = isRecurring && remainingMs > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = task.group.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            Column {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Награда: +${task.points} баллов",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
                if (isRecurring) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Выполнено сегодня: ${task.completedCount} раз(а)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onComplete,
                    enabled = !isOnCooldown,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isOnCooldown) {
                        val totalSec = (remainingMs + 999) / 1000
                        val mins = totalSec / 60
                        val secs = totalSec % 60
                        Text("Доступно через %02d:%02d".format(mins, secs))
                    } else {
                        Text("Выполнено")
                    }
                }

                if (isRecurring) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Не сейчас")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Не сейчас")
                        }
                        OutlinedButton(
                            onClick = onSkipToday,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Не сегодня")
                        }
                    }
                }
            }
        }
    )
}

fun generateTodayList(allTasks: Collection<Task>) = run {
    val recurring = allTasks.filter { it.isDailyRecurring }
    val randomOthers = allTasks.filter { !it.isDailyRecurring }.shuffled().take(5)
    recurring + randomOthers
}

fun loadOrGenerateDailyTasks(prefs: SharedPreferences, today: String, allTasks: Collection<Task>) = run {
    if (allTasks.isEmpty()) {
        emptyList()
    } else {
        val savedDate = prefs.getString("saved_date", "")
        val savedIdsString = prefs.getString("task_ids", "")
        val completedIds = prefs.getString("completed_ids", "")
            ?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()
        val skippedIds = prefs.getString("skipped_ids", "")
            ?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()

        val countsMap = prefs.getString("counts_map", "")
            ?.split(",")
            ?.mapNotNull { entry ->
                val kv = entry.split(":")
                val k = kv.getOrNull(0)?.toIntOrNull()
                val v = kv.getOrNull(1)?.toIntOrNull()
                if (k != null && v != null) k to v else null
            }?.toMap() ?: emptyMap()

        val cooldownsMap = prefs.getString("cooldowns_map", "")
            ?.split(",")
            ?.mapNotNull { entry ->
                val kv = entry.split(":")
                val k = kv.getOrNull(0)?.toIntOrNull()
                val v = kv.getOrNull(1)?.toLongOrNull()
                if (k != null && v != null) k to v else null
            }?.toMap() ?: emptyMap()

        val loaded = if (savedDate == today && !savedIdsString.isNullOrEmpty()) {
            val taskIds = savedIdsString.split(",").mapNotNull { it.toIntOrNull() }
            taskIds.mapNotNull { id ->
                val status = when {
                    completedIds.contains(id) -> TaskStatus.COMPLETED
                    skippedIds.contains(id) -> TaskStatus.SKIPPED
                    else -> TaskStatus.PENDING
                }
                allTasks.find { it.id == id }?.copy(
                    status = status,
                    completedCount = countsMap.getOrDefault(id, 0),
                    cooldownUntil = cooldownsMap.getOrDefault(id, 0L)
                )
            }
        } else emptyList()

        if (loaded.isNotEmpty()) {
            loaded
        } else {
            val newTasks = generateTodayList(allTasks)
            saveProgress(prefs, today, newTasks, prefs.getInt("total_points", 0))
            newTasks
        }
    }
}

fun saveProgress(
    prefs: SharedPreferences,
    today: String,
    tasks: Collection<Task>,
    totalPoints: Int
) {
    val taskIds = tasks.joinToString(",") { it.id.toString() }
    val completedIds = tasks.filter { it.status == TaskStatus.COMPLETED }.joinToString(",") { it.id.toString() }
    val skippedIds = tasks.filter { it.status == TaskStatus.SKIPPED }.joinToString(",") { it.id.toString() }
    val countsMap = tasks.filter { it.completedCount > 0 }.joinToString(",") { "${it.id}:${it.completedCount}" }
    val cooldownsMap = tasks.filter { it.cooldownUntil > 0L }.joinToString(",") { "${it.id}:${it.cooldownUntil}" }

    prefs.edit()
        .putString("saved_date", today)
        .putString("task_ids", taskIds)
        .putString("completed_ids", completedIds)
        .putString("skipped_ids", skippedIds)
        .putString("counts_map", countsMap)
        .putString("cooldowns_map", cooldownsMap)
        .putInt("total_points", totalPoints)
        .apply()
}
