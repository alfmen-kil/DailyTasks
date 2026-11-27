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
import java.io.File
import java.time.LocalDate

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
    val status: TaskStatus = TaskStatus.PENDING
)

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
    val prefs = remember { context.getSharedPreferences("daily_tasks_v2_prefs", Context.MODE_PRIVATE) }
    val today = remember { LocalDate.now().toString() }

    var allTasks by remember { mutableStateOf(loadAllTasks(context)) }
    var totalPoints by remember { mutableIntStateOf(prefs.getInt("total_points", 0)) }
    var dailyTasks by remember { mutableStateOf(loadOrGenerateDailyTasks(prefs, today, allTasks)) }
    var selectedTask by remember { mutableStateOf<Task?>(null) }
    var showServiceMenu by remember { mutableStateOf(false) }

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
                    dailyTasks = allTasks.shuffled().take(5)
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
                            dailyTasks = allTasks.shuffled().take(5)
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
                            onClick = { selectedTask = task }
                        )
                    }
                }
            }
        }

        Button(
            onClick = {
                dailyTasks = allTasks.shuffled().take(5)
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
            onDismiss = { selectedTask = null },
            onComplete = {
                if (task.status != TaskStatus.COMPLETED) {
                    totalPoints += task.points
                }
                dailyTasks = dailyTasks.map {
                    if (it.id == task.id) it.copy(status = TaskStatus.COMPLETED) else it
                }
                saveProgress(prefs, today, dailyTasks, totalPoints)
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
fun TaskButtonCard(task: Task, onClick: () -> Unit) {
    val isCompleted = task.status == TaskStatus.COMPLETED
    val isSkipped = task.status == TaskStatus.SKIPPED

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isSkipped) 0.5f else 1f)
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = when (task.status) {
                TaskStatus.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer
                TaskStatus.SKIPPED -> MaterialTheme.colorScheme.surfaceVariant
                TaskStatus.PENDING -> MaterialTheme.colorScheme.surface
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
                if (isCompleted || isSkipped) {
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
    onDismiss: () -> Unit,
    onComplete: () -> Unit,
    onSkipToday: () -> Unit
) {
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
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onComplete,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Выполнено")
                }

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
    )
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

        val loaded = if (savedDate == today && !savedIdsString.isNullOrEmpty()) {
            val taskIds = savedIdsString.split(",").mapNotNull { it.toIntOrNull() }
            taskIds.mapNotNull { id ->
                val status = when {
                    completedIds.contains(id) -> TaskStatus.COMPLETED
                    skippedIds.contains(id) -> TaskStatus.SKIPPED
                    else -> TaskStatus.PENDING
                }
                allTasks.find { it.id == id }?.copy(status = status)
            }
        } else emptyList()

        if (loaded.isNotEmpty()) {
            loaded
        } else {
            val newTasks = allTasks.shuffled().take(5)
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

    prefs.edit()
        .putString("saved_date", today)
        .putString("task_ids", taskIds)
        .putString("completed_ids", completedIds)
        .putString("skipped_ids", skippedIds)
        .putInt("total_points", totalPoints)
        .apply()
}
