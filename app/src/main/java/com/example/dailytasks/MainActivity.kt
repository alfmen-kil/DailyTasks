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

// Статусы выполнения задания
enum class TaskStatus {
    PENDING,   // Ожидает выполнения
    COMPLETED, // Выполнено
    SKIPPED    // Нажато "Не сегодня"
}

// Новый формат задания с группой и подробным описанием
data class Task(
    val id: Int,
    val group: String,
    val title: String,
    val description: String,
    val points: Int,
    val status: TaskStatus = TaskStatus.PENDING
)

// Общий банк заданий, разбитый на группы
val ALL_TASKS = listOf(
    // Группа 1: Здоровье
    Task(
        id = 1,
        group = "Здоровье и тело",
        title = "Водный баланс утром",
        description = "Выпейте 1–2 стакана чистой тёплой воды сразу после пробуждения до завтрака и кофе.",
        points = 10
    ),
    Task(
        id = 2,
        group = "Здоровье и тело",
        title = "Утренняя разминка",
        description = "Сделайте лёгкую суставную гимнастику и растяжку в течение 10–15 минут, чтобы разбудить мышцы.",
        points = 20
    ),
    Task(
        id = 3,
        group = "Здоровье и тело",
        title = "Прогулка на свежем воздухе",
        description = "Пройдите не менее 6 000–8 000 шагов на улице в комфортном темпе без использования транспорта.",
        points = 30
    ),
    Task(
        id = 4,
        group = "Здоровье и тело",
        title = "День без сахара",
        description = "Откажитесь сегодня от конфет, выпечки, сладких напитков и добавления сахара в чай или кофе.",
        points = 35
    ),

    // Группа 2: Развитие и фокус
    Task(
        id = 5,
        group = "Развитие и фокус",
        title = "Чтение книги",
        description = "Прочитайте минимум 20 страниц художественной или профессиональной литературы, не отвлекаясь на телефон.",
        points = 25
    ),
    Task(
        id = 6,
        group = "Развитие и фокус",
        title = "Иностранный язык",
        description = "Выучите 10 новых слов, повторите старые карточки или пройдите один урок в языковом приложении.",
        points = 20
    ),
    Task(
        id = 7,
        group = "Развитие и фокус",
        title = "Тишина и медитация",
        description = "Посидите 10 минут в тишине с закрытыми глазами, концентрируясь только на ровном дыхании.",
        points = 15
    ),

    // Группа 3: Порядок и быт
    Task(
        id = 8,
        group = "Порядок и быт",
        title = "Чистый рабочий стол",
        description = "Уберите со стола лишние бумаги, кружки и провода. Протрите поверхность от пыли.",
        points = 15
    ),
    Task(
        id = 9,
        group = "Порядок и быт",
        title = "Цифровой детокс",
        description = "Удалите 10 ненужных скриншотов из галереи телефона и разберите непрочитанные уведомления.",
        points = 15
    ),
    Task(
        id = 10,
        group = "Порядок и быт",
        title = "Подготовка к завтрашнему дню",
        description = "Составьте список из 3 главных дел на завтра и заранее подготовьте одежду или сумку.",
        points = 20
    )
)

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

    var totalPoints by remember { mutableIntStateOf(prefs.getInt("total_points", 0)) }
    var dailyTasks by remember { mutableStateOf(loadOrGenerateDailyTasks(prefs, today)) }

    // Задание, которое сейчас открыто в окне подробностей (null, если окно закрыто)
    var selectedTask by remember { mutableStateOf<Task?>(null) }

    // Группируем сегодняшние 5 заданий по их категориям
    val groupedTasks = remember(dailyTasks) {
        dailyTasks.groupBy { it.group }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Карточка с общими баллами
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

        // Список заданий, разбитый по группам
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

        // Кнопка генерации нового списка для тестирования
        Button(
            onClick = {
                dailyTasks = ALL_TASKS.shuffled().take(5)
                saveProgress(prefs, today, dailyTasks, totalPoints)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Text("Сгенерировать новые 5 заданий")
        }
    }

    // Диалоговое окно с описанием задания и 3 кнопками
    selectedTask?.let { task ->
        TaskDetailDialog(
            task = task,
            onDismiss = { selectedTask = null }, // "Не сейчас" или закрытие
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
                // Если ранее задание было выполнено, списываем начисленные за него баллы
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

fun loadOrGenerateDailyTasks(prefs: SharedPreferences, today: String): List<Task> {
    val savedDate = prefs.getString("saved_date", "")
    val savedIdsString = prefs.getString("task_ids", "")
    val completedIds = prefs.getString("completed_ids", "")
        ?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()
    val skippedIds = prefs.getString("skipped_ids", "")
        ?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()

    if (savedDate == today && !savedIdsString.isNullOrEmpty()) {
        val taskIds = savedIdsString.split(",").mapNotNull { it.toIntOrNull() }
        return taskIds.mapNotNull { id ->
            val status = when {
                completedIds.contains(id) -> TaskStatus.COMPLETED
                skippedIds.contains(id) -> TaskStatus.SKIPPED
                else -> TaskStatus.PENDING
            }
            ALL_TASKS.find { it.id == id }?.copy(status = status)
        }
    } else {
        val newTasks = ALL_TASKS.shuffled().take(5)
        saveProgress(prefs, today, newTasks, prefs.getInt("total_points", 0))
        return newTasks
    }
}

fun saveProgress(
    prefs: SharedPreferences,
    today: String,
    tasks: List<Task>,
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

