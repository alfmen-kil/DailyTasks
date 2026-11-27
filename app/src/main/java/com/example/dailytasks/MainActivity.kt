package com.example.dailytasks

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

// Чтение списка заданий из текстового файла assets/tasks.txt
fun loadAllTasksFromAssets(context: Context): List<Task> {
    return try {
        context.assets.open("tasks.txt").bufferedReader().useLines { lines ->
            lines
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .mapIndexedNotNull { index, line ->
                    val parts = line.split("|").map { it.trim() }
                    if (parts.size >= 4) {
                        Task(
                            id = index + 1,
                            group = parts[0],
                            title = parts[1],
                            description = parts[2],
                            points = parts[3].toIntOrNull() ?: 10
                        )
                    } else null
                }
                .toList()
        }
    } catch (e: Exception) {
        emptyList()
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

    // Загружаем общий банк заданий из файла tasks.txt
    val allTasks = remember { loadAllTasksFromAssets(context) }

    var totalPoints by remember { mutableIntStateOf(prefs.getInt("total_points", 0)) }
    var dailyTasks by remember { mutableStateOf(loadOrGenerateDailyTasks(prefs, today, allTasks)) }
    var selectedTask by remember { mutableStateOf<Task?>(null) }

    val groupedTasks = remember(dailyTasks) {
        dailyTasks.groupBy { it.group }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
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
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        if (allTasks.isEmpty()) {
            Text(
                text = "Файл tasks.txt пуст или не найден.",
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
fun loadOrGenerateDailyTasks(prefs: SharedPreferences, today: String, allTasks: List): List {
if (allTasks.isEmpty()) return emptyList()
val savedDate = prefs.getString("saved_date", "")
val savedIdsString = prefs.getString("task_ids", "")
val completedIds = prefs.getString("completed_ids", "")
?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()
val skippedIds = prefs.getString("skipped_ids", "")
?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()
if (savedDate == today && !savedIdsString.isNullOrEmpty()) {
val taskIds = savedIdsString.split(",").mapNotNull { it.toIntOrNull() }
val loaded = taskIds.mapNotNull { id ->
val status = when {
completedIds.contains(id) -> TaskStatus.COMPLETED
skippedIds.contains(id) -> TaskStatus.SKIPPED
else -> TaskStatus.PENDING
}
allTasks.find { it.id == id }?.copy(status = status)
}
if (loaded.isNotEmpty()) return loaded
}
val newTasks = allTasks.shuffled().take(5)
saveProgress(prefs, today, newTasks, prefs.getInt("total_points", 0))
return newTasks
}
fun saveProgress(
prefs: SharedPreferences,
today: String,
tasks: List,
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
