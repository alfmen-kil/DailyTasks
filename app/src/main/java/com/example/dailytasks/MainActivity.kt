package com.example.tasktracker // Замените на имя вашего пакета

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

enum class TaskGroup(val title: String) {
    DAILY("Повседневные"),
    REGULAR("Обычные")
}

data class TaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val rewardRub: Int,
    val group: TaskGroup,
    val isCompleted: Boolean = false,
    val cooldownMinutes: Int = 60,
    val lastCompletedAt: Long = 0L
)

const val REPORT_CHANNEL_ID = "daily_rub_report_sound_v1"
const val REPORT_NOTIFICATION_ID = 1001
const val PREFS_NAME = "task_tracker_rub_prefs"

class DailyReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val savedDate = prefs.getString("earned_date", "")
        val earnedToday = if (savedDate == todayKey) {
            prefs.getInt("earned_today_rub", 0)
        } else 0

        showLoudNotification(context, earnedToday)

        if (prefs.getBoolean("report_enabled", true)) {
            val hour = prefs.getInt("report_hour", 21)
            val minute = prefs.getInt("report_minute", 0)
            scheduleDailyReport(context, hour, minute, true)
        }
    }

    private fun showLoudNotification(context: Context, earnedRub: Int) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttr = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                REPORT_CHANNEL_ID,
                "Ежедневный отчёт (₽)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Звуковой отчёт о заработанных рублях за день"
                enableVibration(true)
                setSound(soundUri, audioAttr)
            }
            manager.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, REPORT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Ежедневный отчёт")
            .setContentText("Заработано за сегодня: $earnedRub ₽")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setSound(soundUri)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(REPORT_NOTIFICATION_ID, notification)
    }
}

fun scheduleDailyReport(context: Context, hour: Int, minute: Int, enabled: Boolean) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, DailyReportReceiver::class.java)
    val pendingIntent = PendingIntent.getBroadcast(
        context, REPORT_NOTIFICATION_ID, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    if (!enabled) {
        alarmManager.cancel(pendingIntent)
        return
    }

    val calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= System.currentTimeMillis()) {
            add(Calendar.DAY_OF_YEAR, 1)
        }
    }

    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains("report_enabled")) {
            prefs.edit()
                .putBoolean("report_enabled", true)
                .putInt("report_hour", 21)
                .putInt("report_minute", 0)
                .apply()
            scheduleDailyReport(this, 21, 0, true)
        }

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    TaskTrackerApp()
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskTrackerApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var totalBalanceRub by remember { mutableIntStateOf(prefs.getInt("total_balance_rub", 0)) }
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    var earnedTodayRub by remember {
        val savedDate = prefs.getString("earned_date", "")
        mutableIntStateOf(if (savedDate == todayKey) prefs.getInt("earned_today_rub", 0) else 0)
    }

    var tasks by remember { mutableStateOf(loadTasks(prefs)) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    var taskForUndo by remember { mutableStateOf<TaskItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showServiceMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    fun saveAll(newBalance: Int, newToday: Int, newTasks: List<TaskItem>) {
        totalBalanceRub = newBalance
        earnedTodayRub = newToday
        tasks = newTasks
        prefs.edit()
            .putInt("total_balance_rub", newBalance)
            .putInt("earned_today_rub", newToday)
            .putString("earned_date", todayKey)
            .apply()
        saveTasks(prefs, newTasks)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Баланс: $totalBalanceRub ₽",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Сегодня: $earnedTodayRub руб.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    Box {
                        TextButton(onClick = { showServiceMenu = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Сервис")
                            Spacer(Modifier.width(4.dp))
                            Text("Сервис")
                        }
                        DropdownMenu(
                            expanded = showServiceMenu,
                            onDismissRequest = { showServiceMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Ежедневный отчёт") },
                                onClick = {
                                    showServiceMenu = false
                                    showReportDialog = true
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Добавить задачу")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            val dailyList = tasks.filter { it.group == TaskGroup.DAILY }
            if (dailyList.isNotEmpty()) {
                item {
                    Text(
                        text = TaskGroup.DAILY.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(dailyList, key = { it.id }) { task ->
                    val remainingMs = (task.lastCompletedAt + task.cooldownMinutes * 60_000L) - nowMillis
                    val onCooldown = task.lastCompletedAt > 0L && remainingMs > 0L

                    TaskCard(
                        task = task,
                        isCompletedOrCooldown = onCooldown,
                        statusLabel = if (onCooldown) "Перезарядка: ${(remainingMs / 60_000L) + 1} мин." else "Готово",
                        onClick = {
                            if (onCooldown) {
                                taskForUndo = task
                            } else {
                                val updated = tasks.map {
                                    if (it.id == task.id) it.copy(lastCompletedAt = System.currentTimeMillis()) else it
                                }
                                saveAll(totalBalanceRub + task.rewardRub, earnedTodayRub + task.rewardRub, updated)
                            }
                        }
                    )
                }
            }
            val regularList = tasks.filter { it.group == TaskGroup.REGULAR }
            if (regularList.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = TaskGroup.REGULAR.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(regularList, key = { it.id }) { task ->
                    TaskCard(
                        task = task,
                        isCompletedOrCooldown = task.isCompleted,
                        statusLabel = if (task.isCompleted) "Выполнено" else "Активно",
                        onClick = {
                            if (task.isCompleted) {
                                taskForUndo = task
                            } else {
                                val updated = tasks.map {
                                    if (it.id == task.id) it.copy(isCompleted = true) else it
                                }
                                saveAll(totalBalanceRub + task.rewardRub, earnedTodayRub + task.rewardRub, updated)
                            }
                        }
                    )
                }
            }
        }

        // Диалог отмены выполнения (Пункт 1)
        taskForUndo?.let { task ->
            AlertDialog(
                onDismissRequest = { taskForUndo = null },
                title = { Text("Отменить выполнение?") },
                text = {
                    val text = if (task.group == TaskGroup.DAILY) {
                        "Отменить последнее нажатие на «${task.title}», сбросить перезарядку и списать ${task.rewardRub} ₽?"
                    } else {
                        "Вернуть «${task.title}» в активные и списать ${task.rewardRub} ₽?"
                    }
                    Text(text)
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val updated = tasks.map {
                                if (it.id == task.id) {
                                    if (it.group == TaskGroup.DAILY) it.copy(lastCompletedAt = 0L)
                                    else it.copy(isCompleted = false)
                                } else it
                            }
                            saveAll(
                                newBalance = (totalBalanceRub - task.rewardRub).coerceAtLeast(0),
                                newToday = (earnedTodayRub - task.rewardRub).coerceAtLeast(0),
                                newTasks = updated
                            )
                            taskForUndo = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Отменить выполнение")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { taskForUndo = null }) {
                        Text("Закрыть")
                    }
                }
            )
        }

        if (showReportDialog) {
            DailyReportSettingsDialog(
                prefs = prefs,
                onDismiss = { showReportDialog = false }
            )
        }

        if (showAddDialog) {
            AddTaskDialog(
                onDismiss = { showAddDialog = false },
                onAdd = { title, rewardRub, group, cooldownMins ->
                    val newTask = TaskItem(
                        title = title,
                        rewardRub = rewardRub,
                        group = group,
                        cooldownMinutes = cooldownMins
                    )
                    saveAll(totalBalanceRub, earnedTodayRub, tasks + newTask)
                    showAddDialog = false
                }
            )
        }
    }
}
@Composable
fun TaskCard(
    task: TaskItem,
    isCompletedOrCooldown: Boolean,
    statusLabel: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = if (isCompletedOrCooldown)
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            else
                MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCompletedOrCooldown) Color(0xFF2E7D32)
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "+${task.rewardRub} ₽",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (isCompletedOrCooldown) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (task.group == TaskGroup.DAILY) Icons.Default.Refresh else Icons.Default.CheckCircle,
                        contentDescription = "Выполнено",
                        tint = Color(0xFF2E7D32)
                    )
                }
            }
        }
    }
}

@Composable
fun DailyReportSettingsDialog(
    prefs: SharedPreferences,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(prefs.getBoolean("report_enabled", true)) }
    var hourText by remember { mutableStateOf(prefs.getInt("report_hour", 21).toString()) }
    var minuteText by remember { mutableStateOf(prefs.getInt("report_minute", 0).toString().padStart(2, '0')) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ежедневный отчёт") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Включить оповещение")
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                if (enabled) {
                    Text(
                        text = "Время отчёта (24-часовой формат):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = hourText,
                            onValueChange = { if (it.length <= 2) hourText = it.filter(Char::isDigit) },
                            label = { Text("Часы") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Text(":", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(
                            value = minuteText,
                            onValueChange = { if (it.length <= 2) minuteText = it.filter(Char::isDigit) },
                            label = { Text("Минуты") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val h = (hourText.toIntOrNull() ?: 21).coerceIn(0, 23)
                val m = (minuteText.toIntOrNull() ?: 0).coerceIn(0, 59)
                prefs.edit()
                    .putBoolean("report_enabled", enabled)
                    .putInt("report_hour", h)
                    .putInt("report_minute", m)
                    .apply()
                scheduleDailyReport(context, h, m, enabled)
                onDismiss()
            }) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
@Composable
fun AddTaskDialog(
    onDismiss: () -> Unit,
    onAdd: (String, Int, TaskGroup, Int) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var rewardText by remember { mutableStateOf("50") }
    var selectedGroup by remember { mutableStateOf(TaskGroup.REGULAR) }
    var cooldownText by remember { mutableStateOf("60") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая задача") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rewardText,
                    onValueChange = { rewardText = it.filter(Char::isDigit) },
                    label = { Text("Награда (₽)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskGroup.entries.forEach { group ->
                        FilterChip(
                            selected = selectedGroup == group,
                            onClick = { selectedGroup = group },
                            label = { Text(group.title) }
                        )
                    }
                }
                if (selectedGroup == TaskGroup.DAILY) {
                    OutlinedTextField(
                        value = cooldownText,
                        onValueChange = { cooldownText = it.filter(Char::isDigit) },
                        label = { Text("Перезарядка (мин.)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val reward = rewardText.toIntOrNull() ?: 0
                    val cooldown = (cooldownText.toIntOrNull() ?: 60).coerceAtLeast(1)
                    if (title.isNotBlank() && reward > 0) {
                        onAdd(title.trim(), reward, selectedGroup, cooldown)
                    }
                }
            ) {
                Text("Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

fun saveTasks(prefs: SharedPreferences, tasks: List<TaskItem>) {
    val array = JSONArray()
    tasks.forEach { task ->
        val obj = JSONObject().apply {
            put("id", task.id)
            put("title", task.title)
            put("rewardRub", task.rewardRub)
            put("group", task.group.name)
            put("isCompleted", task.isCompleted)
            put("cooldownMinutes", task.cooldownMinutes)
            put("lastCompletedAt", task.lastCompletedAt)
        }
        array.put(obj)
    }
    prefs.edit().putString("tasks_json", array.toString()).apply()
}

fun loadTasks(prefs: SharedPreferences): List<TaskItem> {
    val raw = prefs.getString("tasks_json", null) ?: return listOf(
        TaskItem(title = "Зарядка утром", rewardRub = 50, group = TaskGroup.DAILY, cooldownMinutes = 720),
        TaskItem(title = "Прочитать 20 страниц", rewardRub = 100, group = TaskGroup.REGULAR)
    )
    val list = mutableListOf<TaskItem>()
    val array = JSONArray(raw)
    for (i in 0 until array.length()) {
        val obj = array.getJSONObject(i)
        list.add(
            TaskItem(
                id = obj.getString("id"),
                title = obj.getString("title"),
                rewardRub = obj.getInt("rewardRub"),
                group = TaskGroup.valueOf(obj.getString("group")),
                isCompleted = obj.optBoolean("isCompleted", false),
                cooldownMinutes = obj.optInt("cooldownMinutes", 60),
                lastCompletedAt = obj.optLong("lastCompletedAt", 0L)
            )
        )
    }
    return list
}
