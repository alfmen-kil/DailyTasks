package com.example.dailytasks // Замените на имя вашего пакета

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

// Модель данных для одного задания
data class Task(
    val id: Int,
    val title: String,
    val points: Int,
    val isCompleted: Boolean = false
)

// Общий пул всех возможных заданий
val ALL_TASKS = listOf(
    Task(1, "Выпить стакан воды утром", 10),
    Task(2, "Сделать зарядку 15 минут", 20),
    Task(3, "Прочитать 20 страниц книги", 25),
    Task(4, "Пройти 8 000 шагов", 30),
    Task(5, "Помедитировать 10 минут", 15),
    Task(6, "Убраться на рабочем столе", 15),
    Task(7, "Не есть сладкое весь день", 35),
    Task(8, "Лечь спать до 23:00", 25),
    Task(9, "Изучить 10 новых иностранных слов", 20),
    Task(10, "Сделать растяжку перед сном", 15)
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
    val prefs = remember { context.getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE) }
    val today = remember { LocalDate.now().toString() }

    // Состояние общего количества баллов
    var totalPoints by remember { mutableIntStateOf(prefs.getInt("total_points", 0)) }

    // Загрузка или генерация 5 случайных заданий на текущий день
    var dailyTasks by remember {
        mutableStateOf(loadOrGenerateDailyTasks(prefs, today))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Шапка с баллами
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
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // Список заданий
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(dailyTasks, key = { it.id }) { task ->
                TaskItem(
                    task = task,
                    onCheckedChange = { isChecked ->
                        // Обновляем статус задания
                        dailyTasks = dailyTasks.map {
                            if (it.id == task.id) it.copy(isCompleted = isChecked) else it
                        }
                        // Начисляем или списываем баллы
                        totalPoints += if (isChecked) task.points else -task.points

                        // Сохраняем изменения
                        saveProgress(prefs, today, dailyTasks, totalPoints)
                    }
                )
            }
        }

        // Кнопка для принудительного обновления списка (удобно для тестирования)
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
}

@Composable
fun TaskItem(task: Task, onCheckedChange: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = task.isCompleted,
                onCheckedChange = onCheckedChange
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = task.title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
            )
            Text(
                text = "+${task.points}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

// Логика загрузки заданий за сегодня или генерации новых, если наступил новый день
fun loadOrGenerateDailyTasks(prefs: android.content.SharedPreferences, today: String): List<Task> {
    val savedDate = prefs.getString("saved_date", "")
    val savedIdsString = prefs.getString("task_ids", "")
    val completedIdsString = prefs.getString("completed_ids", "")

    if (savedDate == today && !savedIdsString.isNullOrEmpty()) {
        val taskIds = savedIdsString.split(",").mapNotNull { it.toIntOrNull() }
        val completedIds = completedIdsString?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()

        return taskIds.mapNotNull { id ->
            ALL_TASKS.find { it.id == id }?.copy(isCompleted = completedIds.contains(id))
        }
    } else {
        // Новый день — берем 5 случайных заданий из общего списка
        val newTasks = ALL_TASKS.shuffled().take(5)
        saveProgress(prefs, today, newTasks, prefs.getInt("total_points", 0))
        return newTasks
    }
}

// Сохранение прогресса в память устройства
fun saveProgress(
    prefs: android.content.SharedPreferences,
    today: String,
    tasks: List<Task>,
    totalPoints: Int
) {
    val taskIds = tasks.joinToString(",") { it.id.toString() }
    val completedIds = tasks.filter { it.isCompleted }.joinToString(",") { it.id.toString() }

    prefs.edit()
        .putString("saved_date", today)
        .putString("task_ids", taskIds)
        .putString("completed_ids", completedIds)
        .putInt("total_points", totalPoints)
        .apply()
}
