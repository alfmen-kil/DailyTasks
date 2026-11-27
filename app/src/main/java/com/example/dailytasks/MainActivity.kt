package com.example.dailytasks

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
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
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

data class TaskItem(
    val id: String,
    val group: String,
    val title: String,
    val description: String,
    val rewardRub: Int,
    val timerMinutes: Int? = null,
    val timerEndAt: Long = 0L,
    val isCompleted: Boolean = false,
    val lastCompletedAt: Long = 0L
)

const val DAILY_GROUP_NAME = "Повседневные"
const val DAILY_COOLDOWN_MS = 30 * 60_000L
const val MAX_DAILY_TASKS = 5
const val REPORT_CHANNEL_ID = "daily_rub_report_channel_v5"
const val REPORT_NOTIFICATION_ID = 1001
const val PREFS_NAME = "dailytasks_rub_prefs_v5"

fun playSoundSignal(context: Context, isFinish: Boolean) {
    Thread {
        try {
            val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            if (isFinish) {
                // Протяжный торжественный аккорд «Та-Даааам!»
                toneGen.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 320)
                Thread.sleep(360)
                toneGen.startTone(ToneGenerator.TONE_CDMA_PIP, 1300)
                Thread.sleep(1350)
            } else {
                // Короткий сигнал при запуске таймера
                toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 250)
                Thread.sleep(300)
            }
            toneGen.release()
        } catch (_: Exception) {
        }
    }.start()
}

class DailyReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val savedDate = prefs.getString("earned_date", "")
        val earnedToday = if (savedDate == todayKey) {
            prefs.getInt("earned_today_rub", 0)
        } else 0

        val title = intent?.getStringExtra("notif_title") ?: "Итоги дня"
        val text = intent?.getStringExtra("notif_text") ?: "Сегодня заработано: $earnedToday ₽"
        val notifId = intent?.getIntExtra("notif_id", REPORT_NOTIFICATION_ID) ?: REPORT_NOTIFICATION_ID

        showLoudNotification(context, notifId, title, text)

        if (notifId == REPORT_NOTIFICATION_ID && prefs.getBoolean("report_enabled", true)) {
            val hour = prefs.getInt("report_hour", 21)
            val minute = prefs.getInt("report_minute", 0)
            scheduleDailyReport(context, hour, minute, true)
        }
    }
}

fun showLoudNotification(context: Context, notifId: Int, title: String, text: String) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val audioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(
            REPORT_CHANNEL_ID,
            "Уведомления и отчёты (₽)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Звуковые отчёты и сигналы таймера заданий"
            enableVibration(true)
            setSound(soundUri, audioAttr)
        }
        manager.createNotificationChannel(channel)
    }

    val openIntent = Intent(context, MainActivity::class.java)
    val pendingIntent = PendingIntent.getActivity(
        context, notifId, openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val notification = NotificationCompat.Builder(context, REPORT_CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title)
        .setContentText(text)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setDefaults(NotificationCompat.DEFAULT_ALL)
        .setSound(soundUri)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    manager.notify(notifId, notification)
}

fun scheduleTaskTimerAlarm(context: Context, task: TaskItem, endAtMillis: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val reqCode = task.id.hashCode()
    val intent = Intent(context, DailyReportReceiver::class.java).apply {
        putExtra("notif_id", reqCode)
        putExtra("notif_title", "Время вышло: ${task.title}")
        putExtra("notif_text", "Прошло ${task.timerMinutes ?: 0} мин. Начислено +${task.rewardRub} ₽")
    }
    val pendingIntent = PendingIntent.getBroadcast(
        context, reqCode, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    if (endAtMillis <= 0L) {
        alarmManager.cancel(pendingIntent)
    } else {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAtMillis, pendingIntent)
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

    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    var totalBalanceRub by remember { mutableIntStateOf(prefs.getInt("total_balance_rub", 0)) }
    var earnedTodayRub by remember {
        val savedDate = prefs.getString("earned_date", "")
        mutableIntStateOf(if (savedDate == todayKey) prefs.getInt("earned_today_rub", 0) else 0)
    }

    var allTasks by remember { mutableStateOf(loadOrInitAllTasks(context, prefs)) }
    var todayTaskIds by remember {
        mutableStateOf(getOrGenerateTodayTaskIds(prefs, todayKey, allTasks))
    }
    var skippedTodayIds by remember {
        mutableStateOf(prefs.getStringSet("skipped_$todayKey", emptySet())?.toSet() ?: emptySet())
    }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun saveAll(newBalance: Int, newToday: Int, updatedAllTasks: List<TaskItem>) {
        totalBalanceRub = newBalance
        earnedTodayRub = newToday
        allTasks = updatedAllTasks
        prefs.edit()
            .putInt("total_balance_rub", newBalance)
            .putInt("earned_today_rub", newToday)
            .putString("earned_date", todayKey)
            .apply()
        saveAllTasks(prefs, updatedAllTasks)
    }

    // Ежесекундный тик: проверка окончания таймера и звуковой сигнал в активном приложении
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            val current = System.currentTimeMillis()
            nowMillis = current

            val finishedTimers = allTasks.filter {
                it.id in todayTaskIds && it.timerEndAt > 0L && current >= it.timerEndAt
            }
            if (finishedTimers.isNotEmpty()) {
                playSoundSignal(context, isFinish = true)
                val addedRub = finishedTimers.sumOf { it.rewardRub }
                val updated = allTasks.map { task ->
                    if (task.id in todayTaskIds && task.timerEndAt > 0L && current >= task.timerEndAt) {
                        val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
                        if (isDaily) {
                            task.copy(timerEndAt = 0L, lastCompletedAt = current)
                        } else {
                            task.copy(timerEndAt = 0L, isCompleted = true)
                        }
                    } else task
                }
                saveAll(totalBalanceRub + addedRub, earnedTodayRub + addedRub, updated)
            }
        }
    }

    var taskForAction by remember { mutableStateOf<TaskItem?>(null) }
    var taskForUndo by remember { mutableStateOf<TaskItem?>(null) }
    var showServiceMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    fun skipTaskForToday(taskId: String) {
        val updatedSkipped = skippedTodayIds + taskId
        skippedTodayIds = updatedSkipped
        prefs.edit().putStringSet("skipped_$todayKey", updatedSkipped).apply()
    }

    // При загрузке из файла остаются активными ТОЛЬКО задания из этого файла
    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            try {
                val lines = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.readLines()
                    .orEmpty()
                val imported = parseTasksFromLines(lines)
                if (imported.isNotEmpty()) {
                    allTasks.forEach { if (it.timerEndAt > 0L) scheduleTaskTimerAlarm(context, it, 0L) }
                    skippedTodayIds = emptySet()
                    prefs.edit().remove("skipped_$todayKey").apply()
                    saveAll(totalBalanceRub, earnedTodayRub, imported)
                    todayTaskIds = getOrGenerateTodayTaskIds(prefs, todayKey, imported, forceRefresh = true)
                    android.widget.Toast.makeText(
                        context, "Загружен новый список: ${imported.size} задач", android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    android.widget.Toast.makeText(
                        context, "Не найдено задач в нужном формате", android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                android.widget.Toast.makeText(
                    context, "Ошибка чтения файла", android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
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
                                text = { Text("Новые задания на день") },
                                onClick = {
                                    showServiceMenu = false
                                    // Останавливаем таймеры и сбрасываем отметки выполнения для свежего набора
                                    val resetTasks = allTasks.map { task ->
                                        if (task.timerEndAt > 0L) scheduleTaskTimerAlarm(context, task, 0L)
                                        task.copy(isCompleted = false, timerEndAt = 0L, lastCompletedAt = 0L)
                                    }
                                    skippedTodayIds = emptySet()
                                    prefs.edit().remove("skipped_$todayKey").apply()
                                    saveAll(totalBalanceRub, earnedTodayRub, resetTasks)
                                    todayTaskIds = getOrGenerateTodayTaskIds(prefs, todayKey, resetTasks, forceRefresh = true)
                                    android.widget.Toast.makeText(
                                        context, "Задания на день обновлены", android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Ежедневный отчёт") },
                                onClick = {
                                    showServiceMenu = false
                                    showReportDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Загрузить задачи из файла") },
                                onClick = {
                                    showServiceMenu = false
                                    filePickerLauncher.launch("text/*")
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val todayTasks = remember(allTasks, todayTaskIds, skippedTodayIds) {
            allTasks.filter { it.id in todayTaskIds && it.id !in skippedTodayIds }
        }
        val groupedTasks = remember(todayTasks) { todayTasks.groupBy { it.group } }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            groupedTasks.forEach { (groupName, groupItems) ->
                item(key = "header_$groupName") {
                    Text(
                        text = groupName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(groupItems, key = { it.id }) { task ->
                    val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
                    val timerRemainingMs = task.timerEndAt - nowMillis
                    val isTimerRunning = task.timerEndAt > 0L && timerRemainingMs > 0L

                    val cooldownRemainingMs = (task.lastCompletedAt + DAILY_COOLDOWN_MS) - nowMillis
                    val onCooldown = isDaily && task.lastCompletedAt > 0L && cooldownRemainingMs > 0L
                    val isDone = if (isDaily) onCooldown else task.isCompleted

                    val timerText = if (isTimerRunning) {
                        val totalSec = (timerRemainingMs / 1000L).coerceAtLeast(0L)
                        "%02d:%02d".format(totalSec / 60, totalSec % 60)
                    } else null

                    TaskCard(
                        title = task.title,
                        isDone = isDone,
                        isTimerRunning = isTimerRunning,
                        timerText = timerText,
                        isDaily = isDaily,
                        onClick = {
                            if (isDone || isTimerRunning) taskForUndo = task else taskForAction = task
                        }
                    )
                }
            }
        }
        // --- Диалог при нажатии на название НЕВЫПОЛНЕННОГО задания ---
        taskForAction?.let { task ->
            val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
            val hasTimer = task.timerMinutes != null && task.timerMinutes > 0

            AlertDialog(
                onDismissRequest = { taskForAction = null },
                title = { Text(task.title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (task.description.isNotBlank()) {
                            Text(
                                text = task.description,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Text(
                            text = if (hasTimer) {
                                "Таймер: ${task.timerMinutes} мин. • Награда: +${task.rewardRub} ₽"
                            } else {
                                "Награда: +${task.rewardRub} ₽"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                confirmButton = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (hasTimer) {
                            Button(
                                onClick = {
                                    playSoundSignal(context, isFinish = false)
                                    val endAt = System.currentTimeMillis() + (task.timerMinutes!! * 60_000L)
                                    val updated = allTasks.map {
                                        if (it.id == task.id) it.copy(timerEndAt = endAt) else it
                                    }
                                    scheduleTaskTimerAlarm(context, task, endAt)
                                    saveAll(totalBalanceRub, earnedTodayRub, updated)
                                    taskForAction = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Запустить отсчёт")
                            }
                        } else {
                            Button(
                                onClick = {
                                    val updated = allTasks.map {
                                        if (it.id == task.id) {
                                            if (isDaily) it.copy(lastCompletedAt = System.currentTimeMillis())
                                            else it.copy(isCompleted = true)
                                        } else it
                                    }
                                    saveAll(
                                        newBalance = totalBalanceRub + task.rewardRub,
                                        newToday = earnedTodayRub + task.rewardRub,
                                        updatedAllTasks = updated
                                    )
                                    taskForAction = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Выполнено")
                            }
                        }

                        OutlinedButton(
                            onClick = { taskForAction = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Не сейчас")
                        }

                        TextButton(
                            onClick = {
                                skipTaskForToday(task.id)
                                taskForAction = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Не сегодня")
                        }
                    }
                }
            )
        }

        // --- Диалог при нажатии на ВЫПОЛНЕННОЕ задание или активный таймер ---
        taskForUndo?.let { task ->
            val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
            val isTimerRunning = task.timerEndAt > System.currentTimeMillis()

            AlertDialog(
                onDismissRequest = { taskForUndo = null },
                title = { Text(task.title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (task.description.isNotBlank()) {
                            Text(
                                text = task.description,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        val info = when {
                            isTimerRunning -> "Отсчёт времени ещё идёт. Остановить таймер и вернуть задание в активные?"
                            isDaily -> "Задание на перезарядке (30 мин.). Отменить выполнение и вычесть ${task.rewardRub} ₽?"
                            else -> "Задание выполнено. Вернуть его в активные и вычесть ${task.rewardRub} ₽?"
                        }
                        Text(info, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (isTimerRunning) {
                                scheduleTaskTimerAlarm(context, task, 0L)
                                val updated = allTasks.map {
                                    if (it.id == task.id) it.copy(timerEndAt = 0L) else it
                                }
                                saveAll(totalBalanceRub, earnedTodayRub, updated)
                            } else {
                                val updated = allTasks.map {
                                    if (it.id == task.id) {
                                        if (isDaily) it.copy(lastCompletedAt = 0L)
                                        else it.copy(isCompleted = false)
                                    } else it
                                }
                                saveAll(
                                    newBalance = (totalBalanceRub - task.rewardRub).coerceAtLeast(0),
                                    newToday = (earnedTodayRub - task.rewardRub).coerceAtLeast(0),
                                    updatedAllTasks = updated
                                )
                            }
                            taskForUndo = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Отменить")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { taskForUndo = null }) {
                        Text("Вернуться")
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
    }
}
@Composable
fun TaskCard(
    title: String,
    rewardRub: Int,
    isDone: Boolean,
    isSkipped: Boolean,
    isTimerRunning: Boolean,
    onCooldown: Boolean,
    timerText: String?,
    onClick: () -> Unit
) {
    val cardColor = when {
        isSkipped -> Color(0xFFE0E0E0) // Серая неактивная кнопка («Не сегодня»)
        isDone -> Color(0xFFAEE571)    // Яркая салатовая кнопка (выполнено / на перезарядке)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val contentColor = when {
        isSkipped -> Color(0xFF9E9E9E)
        isDone -> Color.Black          // Чёрный текст на салатовом фоне
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isSkipped) { onClick() },
        colors = CardDefaults.cardColors(containerColor = cardColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (timerText != null && (isTimerRunning || onCooldown)) {
                    Text(
                        text = timerText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isDone) Color.Black else Color(0xFFE65100),
                        modifier = Modifier.padding(end = 10.dp)
                    )
                }

                Text(
                    text = "+$rewardRub ₽",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isDone || isSkipped) contentColor else MaterialTheme.colorScheme.primary
                )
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
                    Text("Время уведомления (часы и минуты):", style = MaterialTheme.typography.bodySmall)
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

fun getOrGenerateTodayTaskIds(
    prefs: SharedPreferences,
    todayKey: String,
    allTasks: List<TaskItem>,
    forceRefresh: Boolean = false
): Set<String> {
    val savedDate = prefs.getString("today_tasks_date", "")
    val savedIds = prefs.getStringSet("today_tasks_ids", null)
    if (!forceRefresh && savedDate == todayKey && !savedIds.isNullOrEmpty()) {
        return savedIds.toSet()
    }

    val grouped = allTasks.groupBy { it.group }
    val selected = mutableListOf<String>()

    // Обязательно берём 1 случайное задание из группы «Повседневные», если она есть
    val dailyGroupKey = grouped.keys.firstOrNull { it.equals(DAILY_GROUP_NAME, ignoreCase = true) }
    if (dailyGroupKey != null) {
        grouped[dailyGroupKey]?.randomOrNull()?.id?.let { selected.add(it) }
    }

    // Из остальных групп берём по 1 случайному заданию (без повторений группы), всего не больше 5
    val otherGroupKeys = grouped.keys.filter { it != dailyGroupKey }.shuffled()
    for (gKey in otherGroupKeys) {
        if (selected.size >= MAX_DAILY_TASKS) break
        grouped[gKey]?.randomOrNull()?.id?.let { selected.add(it) }
    }

    val selectedSet = selected.toSet()
    prefs.edit()
        .putString("today_tasks_date", todayKey)
        .putStringSet("today_tasks_ids", selectedSet)
        .apply()
    return selectedSet
}

fun parseTasksFromLines(lines: List<String>): List<TaskItem> {
    return lines.mapNotNull { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) return@mapNotNull null
        val parts = line.split("|")
        if (parts.size < 4) return@mapNotNull null
        val reward = parts.getOrNull(3)?.trim()?.toIntOrNull() ?: return@mapNotNull null
        val timerMins = parts.getOrNull(4)?.trim()?.toIntOrNull()?.takeIf { it > 0 }
        TaskItem(
            id = UUID.randomUUID().toString(),
            group = parts.getOrNull(0)?.trim().orEmpty(),
            title = parts.getOrNull(1)?.trim().orEmpty(),
            description = parts.getOrNull(2)?.trim().orEmpty(),
            rewardRub = reward,
            timerMinutes = timerMins
        )
    }
}

fun saveAllTasks(prefs: SharedPreferences, tasks: List<TaskItem>) {
    val array = JSONArray()
    tasks.forEach { task ->
        val obj = JSONObject().apply {
            put("id", task.id)
            put("group", task.group)
            put("title", task.title)
            put("description", task.description)
            put("rewardRub", task.rewardRub)
            put("timerMinutes", task.timerMinutes ?: -1)
            put("timerEndAt", task.timerEndAt)
            put("isCompleted", task.isCompleted)
            put("lastCompletedAt", task.lastCompletedAt)
        }
        array.put(obj)
    }
    prefs.edit().putString("all_tasks_json", array.toString()).apply()
}

fun loadOrInitAllTasks(context: Context, prefs: SharedPreferences): List<TaskItem> {
    val savedJson = prefs.getString("all_tasks_json", null)
    if (savedJson != null) {
        val list = mutableListOf<TaskItem>()
        val array = JSONArray(savedJson)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val tMins = obj.optInt("timerMinutes", -1)
            list.add(
                TaskItem(
                    id = obj.getString("id"),
                    group = obj.getString("group"),
                    title = obj.getString("title"),
                    description = obj.optString("description", ""),
                    rewardRub = obj.getInt("rewardRub"),
                    timerMinutes = if (tMins > 0) tMins else null,
                    timerEndAt = obj.optLong("timerEndAt", 0L),
                    isCompleted = obj.optBoolean("isCompleted", false),
                    lastCompletedAt = obj.optLong("lastCompletedAt", 0L)
                )
            )
        }
        return list
    }

    val initialTasks = try {
        val lines = context.assets.open("tasks.txt").bufferedReader(Charsets.UTF_8).readLines()
        parseTasksFromLines(lines)
    } catch (e: Exception) {
        emptyList()
    }
    saveAllTasks(prefs, initialTasks)
    return initialTasks
}
