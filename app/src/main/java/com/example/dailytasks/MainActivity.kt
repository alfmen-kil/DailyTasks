package com.example.dailytasks

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

enum class AppSound(val resName: String) {
    TIMER_START("timer_start"),
    TIMER_FINISH("timer_finish"),
    GET_MONEY("get_money")
}

data class TimerOption(
    val minutes: Int,
    val rewardRub: Int
)

data class TaskItem(
    val id: String,
    val group: String,
    val title: String,
    val description: String,
    val rewardRub: Int,
    val timerOptions: List<TimerOption> = emptyList(),
    val activeTimerMinutes: Int? = null,
    val chosenRewardRub: Int? = null,
    val timerEndAt: Long = 0L,
    val isCompleted: Boolean = false,
    val lastCompletedAt: Long = 0L
) {
    val isChoiceTask: Boolean get() = timerOptions.size > 1
    val hasTimer: Boolean get() = timerOptions.isNotEmpty()
    val effectiveReward: Int get() = chosenRewardRub ?: rewardRub
}

const val DAILY_GROUP_NAME = "Повседневные"
const val DAILY_COOLDOWN_MS = 30 * 60_000L
const val MAX_DAILY_TASKS = 5
const val TIMER_CHANNEL_ID = "daily_tasks_final_channel_v1"
const val PREFS_NAME = "dailytasks_final_prefs_v1"

fun getUserSoundUri(context: Context, sound: AppSound): Uri {
    val resId = context.resources.getIdentifier(sound.resName, "raw", context.packageName)
    return if (resId != 0) {
        Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/$resId")
    } else {
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }
}

fun playSoundSignal(context: Context, sound: AppSound) {
    try {
        val soundUri = getUserSoundUri(context, sound)
        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            setDataSource(context, soundUri)
            setOnCompletionListener { it.release() }
            prepare()
            start()
        }
    } catch (_: Exception) {
    }
}

class TimerAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val notifId = intent?.getIntExtra("notif_id", 2001) ?: 2001
        val title = intent?.getStringExtra("notif_title") ?: "Время вышло!"
        val text = intent?.getStringExtra("notif_text") ?: "Задание завершено"

        showLoudNotification(context, notifId, title, text)

        val activeRepeats = prefs.getStringSet("active_repeat_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        activeRepeats.add(notifId.toString())
        prefs.edit().putStringSet("active_repeat_ids", activeRepeats).apply()
        scheduleNextTimerRepeat(context, notifId, title, text, System.currentTimeMillis() + 60_000L)
    }
}

fun showLoudNotification(context: Context, notifId: Int, title: String, text: String) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val finishSoundUri = getUserSoundUri(context, AppSound.TIMER_FINISH)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val audioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val channel = NotificationChannel(
            TIMER_CHANNEL_ID,
            "Уведомления таймера",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Всплывающие уведомления со звуком"
            enableVibration(true)
            setSound(finishSoundUri, audioAttr)
        }
        manager.createNotificationChannel(channel)
    }

    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
        context, notifId, openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val notification = NotificationCompat.Builder(context, TIMER_CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title)
        .setContentText(text)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setSound(finishSoundUri)
        .setFullScreenIntent(pendingIntent, true)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    manager.notify(notifId, notification)
}
fun scheduleNextTimerRepeat(context: Context, notifId: Int, title: String, text: String, triggerAtMillis: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, TimerAlertReceiver::class.java).apply {
        putExtra("notif_id", notifId)
        putExtra("notif_title", title)
        putExtra("notif_text", text)
    }
    val pendingIntent = PendingIntent.getBroadcast(
        context, notifId, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    if (triggerAtMillis <= 0L) {
        alarmManager.cancel(pendingIntent)
    } else {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    }
}

fun scheduleTaskTimerAlarm(context: Context, task: TaskItem, minutes: Int, reward: Int, endAtMillis: Long) {
    val reqCode = task.id.hashCode()
    val title = "Время вышло: ${task.title}"
    val text = "Прошло $minutes мин. Начислено +$reward ₽"
    scheduleNextTimerRepeat(context, reqCode, title, text, endAtMillis)
}

fun clearAllTimerRepeats(context: Context, prefs: SharedPreferences) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val activeRepeats = prefs.getStringSet("active_repeat_ids", emptySet()) ?: emptySet()
    for (idStr in activeRepeats) {
        val reqCode = idStr.toIntOrNull() ?: continue
        val intent = Intent(context, TimerAlertReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context, reqCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pi)
        notifManager.cancel(reqCode)
    }
    prefs.edit().remove("active_repeat_ids").apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        clearAllTimerRepeats(this, prefs)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    TaskTrackerApp()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        clearAllTimerRepeats(this, prefs)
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

    var activeDayKey by remember {
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()))
    }
    var allTasks by remember { mutableStateOf(loadOrInitAllTasks(context, prefs)) }
    var totalBalanceRub by remember {
        val savedDate = prefs.getString("active_day_key", "")
        mutableIntStateOf(if (savedDate == activeDayKey) prefs.getInt("total_balance_rub", 0) else 0)
    }
    var todayTaskIds by remember {
        mutableStateOf(getOrGenerateTodayTaskIds(prefs, activeDayKey, allTasks))
    }
    var skippedTodayIds by remember {
        mutableStateOf(prefs.getStringSet("skipped_$activeDayKey", emptySet())?.toSet() ?: emptySet())
    }
    var showRewardCelebration by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun saveAll(newBalance: Int, updatedAllTasks: List<TaskItem>, dayKey: String = activeDayKey) {
        totalBalanceRub = newBalance
        allTasks = updatedAllTasks
        prefs.edit()
            .putInt("total_balance_rub", newBalance)
            .putString("active_day_key", dayKey)
            .apply()
        saveAllTasks(prefs, updatedAllTasks)
    }

    // Сброс прогресса БЕЗ генерации новых карточек (для кнопки «Сбросить прогресс»)
    fun resetCurrentProgressOnly() {
        clearAllTimerRepeats(context, prefs)
        val resetTasks = allTasks.map { task ->
            if (task.timerEndAt > 0L) scheduleTaskTimerAlarm(context, task, 0, 0, 0L)
            task.copy(
                isCompleted = false,
                timerEndAt = 0L,
                lastCompletedAt = 0L,
                activeTimerMinutes = null,
                chosenRewardRub = null
            )
        }
        skippedTodayIds = emptySet()
        showRewardCelebration = false
        prefs.edit().remove("skipped_$activeDayKey").apply()
        saveAll(0, resetTasks, activeDayKey)
    }

    // Полное обновление в полночь 00:00 (обнуление баланса + генерация новых карточек)
    fun resetMidnightNewDay(newDayKey: String) {
        activeDayKey = newDayKey
        resetCurrentProgressOnly()
        todayTaskIds = getOrGenerateTodayTaskIds(prefs, newDayKey, allTasks, forceRefresh = true)
    }
    LaunchedEffect(Unit) {
        val savedDate = prefs.getString("active_day_key", "")
        if (savedDate.isNullOrEmpty()) {
            prefs.edit().putString("active_day_key", activeDayKey).apply()
        } else if (savedDate != activeDayKey) {
            resetMidnightNewDay(activeDayKey)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            val current = System.currentTimeMillis()
            nowMillis = current

            val currentDay = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(current))
            if (currentDay != activeDayKey) {
                resetMidnightNewDay(currentDay)
                continue
            }

            val finishedTimers = allTasks.filter {
                it.id in todayTaskIds && it.timerEndAt > 0L && current >= it.timerEndAt
            }
            if (finishedTimers.isNotEmpty()) {
                playSoundSignal(context, AppSound.TIMER_FINISH)
                var addedRub = 0
                val updated = allTasks.map { task ->
                    if (task.id in todayTaskIds && task.timerEndAt > 0L && current >= task.timerEndAt) {
                        val reward = task.effectiveReward
                        val mins = task.activeTimerMinutes ?: task.timerOptions.firstOrNull()?.minutes ?: 0
                        addedRub += reward
                        showLoudNotification(
                            context,
                            task.id.hashCode(),
                            "Время вышло: ${task.title}",
                            "Прошло $mins мин. Начислено +$reward ₽"
                        )
                        val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
                        if (isDaily) {
                            task.copy(timerEndAt = 0L, lastCompletedAt = current)
                        } else {
                            task.copy(timerEndAt = 0L, isCompleted = true)
                        }
                    } else task
                }
                saveAll(totalBalanceRub + addedRub, updated)
            }
        }
    }

    var taskForAction by remember { mutableStateOf<TaskItem?>(null) }
    var taskForUndo by remember { mutableStateOf<TaskItem?>(null) }
    var showServiceMenu by remember { mutableStateOf(false) }
    var showTelegramSettings by remember { mutableStateOf(false) }

    fun skipTaskForToday(taskId: String) {
        val updatedSkipped = skippedTodayIds + taskId
        skippedTodayIds = updatedSkipped
        prefs.edit().putStringSet("skipped_$activeDayKey", updatedSkipped).apply()
    }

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
                    clearAllTimerRepeats(context, prefs)
                    allTasks.forEach { if (it.timerEndAt > 0L) scheduleTaskTimerAlarm(context, it, 0, 0, 0L) }
                    skippedTodayIds = emptySet()
                    showRewardCelebration = false
                    prefs.edit().remove("skipped_$activeDayKey").apply()
                    saveAll(totalBalanceRub, imported)
                    todayTaskIds = getOrGenerateTodayTaskIds(prefs, activeDayKey, imported, forceRefresh = true)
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
    if (showRewardCelebration) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFFFE4EC))
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                Text(
                    text = "Вы заработали $totalBalanceRub Рублей",
                    fontSize = 34.sp,
                    lineHeight = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF880E4F),
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = {
                        playSoundSignal(context, AppSound.GET_MONEY)
                        val token = prefs.getString("tg_bot_token", "") ?: ""
                        val chatId = prefs.getString("tg_chat_id", "") ?: ""
                        val details = prefs.getString("tg_payout_details", "") ?: ""

                        if (token.isNotBlank() && chatId.isNotBlank()) {
                            val doneTitles = allTasks
                                .filter { it.id in todayTaskIds && it.id !in skippedTodayIds }
                                .map { "${it.title} (+${it.effectiveReward} ₽)" }

                            MainScope().launch {
                                val res = sendTelegramPayoutReport(
                                    botToken = token,
                                    chatId = chatId,
                                    payoutDetails = details,
                                    totalRub = totalBalanceRub,
                                    completedTitles = doneTitles
                                )
                                val toastText = if (res.isSuccess) {
                                    "Отчёт отправлен в Telegram!"
                                } else {
                                    "Не удалось отправить: ${res.exceptionOrNull()?.message}"
                                }
                                android.widget.Toast.makeText(context, toastText, android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                        showRewardCelebration = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC407A)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                ) {
                    Text(
                        text = "Я Получила",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Баланс: $totalBalanceRub ₽",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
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
                                    val previousIds = todayTaskIds
                                    resetCurrentProgressOnly()
                                    todayTaskIds = getOrGenerateTodayTaskIds(
                                        prefs, activeDayKey, allTasks,
                                        forceRefresh = true,
                                        excludeIds = previousIds
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Сбросить прогресс") },
                                onClick = {
                                    showServiceMenu = false
                                    resetCurrentProgressOnly()
                                    android.widget.Toast.makeText(
                                        context, "Прогресс и баланс сброшены", android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Настройки Telegram") },
                                onClick = {
                                    showServiceMenu = false
                                    showTelegramSettings = true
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
        val todayTasks = remember(allTasks, todayTaskIds) {
            allTasks.filter { it.id in todayTaskIds }
        }
        val activeTasks = todayTasks.filter { it.id !in skippedTodayIds }
        val allCompleted = activeTasks.isNotEmpty() && activeTasks.all { task ->
            val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
            val onCooldown = isDaily && task.lastCompletedAt > 0L && (task.lastCompletedAt + DAILY_COOLDOWN_MS) > nowMillis
            if (isDaily) (onCooldown || task.lastCompletedAt > 0L) else task.isCompleted
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(todayTasks, key = { it.id }) { task ->
                val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
                val isSkipped = task.id in skippedTodayIds

                val timerRemainingMs = task.timerEndAt - nowMillis
                val isTimerRunning = task.timerEndAt > 0L && timerRemainingMs > 0L

                val cooldownRemainingMs = (task.lastCompletedAt + DAILY_COOLDOWN_MS) - nowMillis
                val onCooldown = isDaily && task.lastCompletedAt > 0L && cooldownRemainingMs > 0L
                val isDone = if (isDaily) onCooldown else task.isCompleted

                val activeTimerText = when {
                    isTimerRunning -> {
                        val totalSec = (timerRemainingMs / 1000L).coerceAtLeast(0L)
                        "%02d:%02d".format(totalSec / 60, totalSec % 60)
                    }
                    onCooldown -> {
                        val totalSec = (cooldownRemainingMs / 1000L).coerceAtLeast(0L)
                        "%02d:%02d".format(totalSec / 60, totalSec % 60)
                    }
                    else -> null
                }

                val priceLabel = if (task.isChoiceTask && task.chosenRewardRub == null && !isDone && !isTimerRunning) {
                    "по выбору"
                } else {
                    "+${task.effectiveReward} ₽"
                }

                TaskCard(
                    title = task.title,
                    priceLabel = priceLabel,
                    isDone = isDone,
                    isSkipped = isSkipped,
                    isTimerRunning = isTimerRunning,
                    onCooldown = onCooldown,
                    timerText = activeTimerText,
                    onClick = {
                        if (!isSkipped) {
                            if (isDone || isTimerRunning) taskForUndo = task else taskForAction = task
                        }
                    }
                )
            }

            if (allCompleted) {
                item(key = "claim_money_button") {
                    Spacer(Modifier.height(8.dp))
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRewardCelebration = true },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF48FB1))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Забрать Деньги",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
        taskForAction?.let { task ->
            val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)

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
                        if (!task.isChoiceTask) {
                            val singleTimer = task.timerOptions.firstOrNull()
                            val infoText = if (singleTimer != null) {
                                "Таймер: ${singleTimer.minutes} мин. • Награда: +${singleTimer.rewardRub} ₽"
                            } else {
                                "Награда: +${task.rewardRub} ₽"
                            }
                            Text(
                                text = infoText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                confirmButton = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (task.isChoiceTask) {
                            task.timerOptions.forEach { option ->
                                Button(
                                    onClick = {
                                        playSoundSignal(context, AppSound.TIMER_START)
                                        val endAt = System.currentTimeMillis() + (option.minutes * 60_000L)
                                        val updated = allTasks.map {
                                            if (it.id == task.id) {
                                                it.copy(
                                                    activeTimerMinutes = option.minutes,
                                                    chosenRewardRub = option.rewardRub,
                                                    timerEndAt = endAt
                                                )
                                            } else it
                                        }
                                        scheduleTaskTimerAlarm(context, task, option.minutes, option.rewardRub, endAt)
                                        saveAll(totalBalanceRub, updated)
                                        taskForAction = null
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("${option.minutes} мин. — ${option.rewardRub} ₽")
                                }
                            }
                        } else if (task.hasTimer) {
                            val option = task.timerOptions.first()
                            Button(
                                onClick = {
                                    playSoundSignal(context, AppSound.TIMER_START)
                                    val endAt = System.currentTimeMillis() + (option.minutes * 60_000L)
                                    val updated = allTasks.map {
                                        if (it.id == task.id) {
                                            it.copy(
                                                activeTimerMinutes = option.minutes,
                                                chosenRewardRub = option.rewardRub,
                                                timerEndAt = endAt
                                            )
                                        } else it
                                    }
                                    scheduleTaskTimerAlarm(context, task, option.minutes, option.rewardRub, endAt)
                                    saveAll(totalBalanceRub, updated)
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
                                    saveAll(totalBalanceRub + task.rewardRub, updated)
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
        taskForUndo?.let { task ->
            val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
            val isTimerRunning = task.timerEndAt > System.currentTimeMillis()
            val rewardToDeduct = task.effectiveReward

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
                            isDaily -> "Задание на перезарядке (30 мин.). Отменить выполнение и вычесть $rewardToDeduct ₽?"
                            else -> "Задание выполнено. Вернуть его в активные и вычесть $rewardToDeduct ₽?"
                        }
                        Text(info, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (isTimerRunning) {
                                scheduleTaskTimerAlarm(context, task, 0, 0, 0L)
                                val updated = allTasks.map {
                                    if (it.id == task.id) {
                                        it.copy(
                                            timerEndAt = 0L,
                                            activeTimerMinutes = null,
                                            chosenRewardRub = null
                                        )
                                    } else it
                                }
                                saveAll(totalBalanceRub, updated)
                            } else {
                                val updated = allTasks.map {
                                    if (it.id == task.id) {
                                        if (isDaily) {
                                            it.copy(
                                                lastCompletedAt = 0L,
                                                activeTimerMinutes = null,
                                                chosenRewardRub = null
                                            )
                                        } else {
                                            it.copy(
                                                isCompleted = false,
                                                activeTimerMinutes = null,
                                                chosenRewardRub = null
                                            )
                                        }
                                    } else it
                                }
                                saveAll(
                                    newBalance = (totalBalanceRub - rewardToDeduct).coerceAtLeast(0),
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

        if (showTelegramSettings) {
            TelegramSettingsDialog(
                prefs = prefs,
                onDismiss = { showTelegramSettings = false }
            )
        }
    }
}

@Composable
fun TaskCard(
    title: String,
    priceLabel: String,
    isDone: Boolean,
    isSkipped: Boolean,
    isTimerRunning: Boolean,
    onCooldown: Boolean,
    timerText: String?,
    onClick: () -> Unit
) {
    val cardColor = when {
        isSkipped -> Color(0xFFE0E0E0)
        isDone -> Color(0xFFAEE571)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val contentColor = when {
        isSkipped -> Color(0xFF9E9E9E)
        isDone -> Color.Black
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
                    text = priceLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isDone || isSkipped) contentColor else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
suspend fun sendTelegramPayoutReport(
    botToken: String,
    chatId: String,
    payoutDetails: String,
    totalRub: Int,
    completedTitles: List<String>
): Result<Unit> = withContext(Dispatchers.IO) {
    try {
        if (botToken.isBlank() || chatId.isBlank()) {
            return@withContext Result.failure(Exception("Не указан токен или Chat ID в настройках"))
        }

        val tasksBlock = if (completedTitles.isNotEmpty()) {
            completedTitles.joinToString("\n") { "• $it" }
        } else {
            "• Все задания дня выполнены"
        }

        val messageText = buildString {
            appendLine("🎉 Задания дня выполнены!")
            appendLine()
            appendLine("💰 К выплате: $totalRub ₽")
            if (payoutDetails.isNotBlank()) {
                appendLine("💳 Куда перевести: $payoutDetails")
            }
            appendLine()
            appendLine("Выполнено сегодня:")
            append(tasksBlock)
        }

        val cleanToken = botToken.trim()
        val baseHost = "https://" + "api." + "telegram.org" + "/bot"
        val fullUrl = baseHost + cleanToken + "/sendMessage"
        val url = URL(fullUrl)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 10_000
        }

        val jsonBody = JSONObject().apply {
            put("chat_id", chatId.trim())
            put("text", messageText)
        }.toString()

        conn.outputStream.use { os ->
            os.write(jsonBody.toByteArray(Charsets.UTF_8))
        }

        val code = conn.responseCode
        conn.disconnect()

        if (code in 200..299) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("Ошибка Telegram API: код $code"))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}

@Composable
fun TelegramSettingsDialog(
    prefs: SharedPreferences,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var token by remember { mutableStateOf(prefs.getString("tg_bot_token", "") ?: "") }
    var chatId by remember { mutableStateOf(prefs.getString("tg_chat_id", "") ?: "") }
    var cardDetails by remember { mutableStateOf(prefs.getString("tg_payout_details", "") ?: "") }
    var testStatus by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки Telegram") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Токен бота (от @BotFather)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = chatId,
                    onValueChange = { chatId = it },
                    label = { Text("Chat ID спонсора") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cardDetails,
                    onValueChange = { cardDetails = it },
                    label = { Text("Телефон / банк для СБП (необязательно)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        testStatus = "Отправка..."
                        MainScope().launch {
                            val res = sendTelegramPayoutReport(
                                botToken = token,
                                chatId = chatId,
                                payoutDetails = cardDetails,
                                totalRub = 100,
                                completedTitles = listOf("Тестовое задание (+100 ₽)")
                            )
                            testStatus = if (res.isSuccess) {
                                "Успешно доставлено в Telegram!"
                            } else {
                                "Ошибка: ${res.exceptionOrNull()?.javaClass?.simpleName} — ${res.exceptionOrNull()?.message}"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Проверить отправку")
                }

                if (testStatus != null) {
                    Text(
                        text = testStatus!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testStatus!!.startsWith("Успешно")) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                prefs.edit()
                    .putString("tg_bot_token", token.trim())
                    .putString("tg_chat_id", chatId.trim())
                    .putString("tg_payout_details", cardDetails.trim())
                    .apply()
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
    forceRefresh: Boolean = false,
    excludeIds: Set<String> = emptySet()
): Set<String> {
    val savedDate = prefs.getString("today_tasks_date", "")
    val savedIds = prefs.getStringSet("today_tasks_ids", null)
    if (!forceRefresh && savedDate == todayKey && !savedIds.isNullOrEmpty()) {
        return savedIds.toSet()
    }

    val grouped = allTasks.groupBy { it.group }
    val selected = mutableListOf<String>()

    fun pickFromGroup(items: List<TaskItem>): String? {
        val fresh = items.filter { it.id !in excludeIds }
        return (fresh.ifEmpty { items }).randomOrNull()?.id
    }

    val dailyGroupKey = grouped.keys.firstOrNull { it.equals(DAILY_GROUP_NAME, ignoreCase = true) }
    if (dailyGroupKey != null) {
        grouped[dailyGroupKey]?.let { pickFromGroup(it) }?.let { selected.add(it) }
    }

    val otherGroupKeys = grouped.keys.filter { it != dailyGroupKey }.shuffled()
    for (gKey in otherGroupKeys) {
        if (selected.size >= MAX_DAILY_TASKS) break
        grouped[gKey]?.let { pickFromGroup(it) }?.let { selected.add(it) }
    }

    val selectedSet = selected.toSet()
    prefs.edit()
        .putString("today_tasks_date", todayKey)
        .putStringSet("today_tasks_ids", selectedSet)
        .apply()
    return selectedSet
}

fun parseTimerOptions(rawFifthCol: String?, defaultReward: Int): List<TimerOption> {
    val cleaned = rawFifthCol?.trim().orEmpty()
    if (cleaned.isEmpty()) return emptyList()

    if (cleaned.contains("-")) {
        return cleaned.split(",").mapNotNull { pairStr ->
            val pairParts = pairStr.trim().split("-")
            val mins = pairParts.getOrNull(0)?.trim()?.toIntOrNull()
            val rub = pairParts.getOrNull(1)?.trim()?.toIntOrNull()
            if (mins != null && mins > 0 && rub != null && rub > 0) {
                TimerOption(minutes = mins, rewardRub = rub)
            } else null
        }
    }

    val singleMins = cleaned.toIntOrNull()
    return if (singleMins != null && singleMins > 0) {
        listOf(TimerOption(minutes = singleMins, rewardRub = defaultReward))
    } else emptyList()
}

fun parseTasksFromLines(lines: List<String>): List<TaskItem> {
    return lines.mapNotNull { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) return@mapNotNull null
        val parts = line.split("|")
        if (parts.size < 4) return@mapNotNull null
        val reward = parts.getOrNull(3)?.trim()?.toIntOrNull() ?: 0
        val options = parseTimerOptions(parts.getOrNull(4), reward)
        if (reward <= 0 && options.isEmpty()) return@mapNotNull null

        TaskItem(
            id = UUID.randomUUID().toString(),
            group = parts.getOrNull(0)?.trim().orEmpty(),
            title = parts.getOrNull(1)?.trim().orEmpty(),
            description = parts.getOrNull(2)?.trim().orEmpty(),
            rewardRub = reward,
            timerOptions = options
        )
    }
}

fun saveAllTasks(prefs: SharedPreferences, tasks: List<TaskItem>) {
    val array = JSONArray()
    tasks.forEach { task ->
        val optsArray = JSONArray()
        task.timerOptions.forEach { opt ->
            optsArray.put(JSONObject().apply {
                put("m", opt.minutes)
                put("r", opt.rewardRub)
            })
        }
        val obj = JSONObject().apply {
            put("id", task.id)
            put("group", task.group)
            put("title", task.title)
            put("description", task.description)
            put("rewardRub", task.rewardRub)
            put("timerOptions", optsArray)
            put("activeTimerMinutes", task.activeTimerMinutes ?: -1)
            put("chosenRewardRub", task.chosenRewardRub ?: -1)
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
            val optsList = mutableListOf<TimerOption>()
            val optsArray = obj.optJSONArray("timerOptions")
            if (optsArray != null) {
                for (j in 0 until optsArray.length()) {
                    val o = optsArray.getJSONObject(j)
                    optsList.add(TimerOption(o.getInt("m"), o.getInt("r")))
                }
            }
            val actMin = obj.optInt("activeTimerMinutes", -1)
            val chRew = obj.optInt("chosenRewardRub", -1)
            list.add(
                TaskItem(
                    id = obj.getString("id"),
                    group = obj.getString("group"),
                    title = obj.getString("title"),
                    description = obj.optString("description", ""),
                    rewardRub = obj.getInt("rewardRub"),
                    timerOptions = optsList,
                    activeTimerMinutes = if (actMin > 0) actMin else null,
                    chosenRewardRub = if (chRew > 0) chRew else null,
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
