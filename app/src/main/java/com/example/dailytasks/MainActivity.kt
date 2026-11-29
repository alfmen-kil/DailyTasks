package com.example.dailytasks

import android.Manifest
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

const val DAILY_GROUP_NAME = "Повседневные"
const val GOLDEN_GROUP_NAME = "Золотая карточка"
const val DAILY_COOLDOWN_MS = 30 * 60 * 1000L
const val MAX_DAILY_TASKS = 5
const val DEFAULT_REMOTE_MINUTES = 15
const val TOLERANCE_MS = 5 * 60 * 1000L
const val BTN_CREATE_GOLDEN = "✨ Создать Золотую карточку"
const val TIMER_CHANNEL_ID = "daily_tasks_timer_channel_v2"

enum class AppSound(val rawResName: String) {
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
    val lastCompletedAt: Long = 0L,
    val isGolden: Boolean = false,
    val isRemote: Boolean = false,
    val isScheduledTimeTask: Boolean = false,
    val scheduledTargetAt: Long = 0L,
    val remotePhotoPath: String? = null,
    val remoteLocationUrl: String? = null,
    val remoteCoordinatesText: String? = null
) {
    val isChoiceTask: Boolean
        get() = timerOptions.size > 1

    val hasTimer: Boolean
        get() = timerOptions.isNotEmpty()

    val effectiveReward: Int
        get() = chosenRewardRub ?: timerOptions.firstOrNull()?.rewardRub ?: rewardRub

    val hasReportForReview: Boolean
        get() = isRemote && !isCompleted && (!remotePhotoPath.isNullOrEmpty() || !remoteLocationUrl.isNullOrEmpty())

    fun expectsLocation(): Boolean {
        val text = "$group $title $description".lowercase(Locale.getDefault())
        return text.contains("геолокац") || text.contains("геопозиц") || text.contains("координат")
    }

    fun isPinnedScheduledActive(): Boolean {
        return isRemote && isScheduledTimeTask && !isCompleted && (scheduledTargetAt > 0L || hasReportForReview)
    }
}

fun buildTelegramApiUrl(botToken: String, methodAndParams: String): URL {
    val cleanToken = botToken.trim()
    return URL("https://telegram.org")
}

fun buildTelegramFileUrl(botToken: String, filePath: String): URL {
    val cleanToken = botToken.trim()
    return URL("https://telegram.org")
}

fun buildYandexMapsUrl(lat: Double, lon: Double): String {
    val latStr = String.format(Locale.US, "%.6f", lat)
    val lonStr = String.format(Locale.US, "%.6f", lon)
    return "https://yandex.ru"
}

fun parseCoordinatesFromText(rawText: String): Pair<String, String>? {
    val cleaned = rawText.trim()
    val urlMatch = Regex("""(?:pt=|ll=|whatshere\[point\]=)(-?\d+\.\d+)\s*,\s*(-?\d+\.\d+)""").find(cleaned)
    if (urlMatch != null) {
        val lon = urlMatch.groupValues.getOrElse(1) { "" }.toDoubleOrNull()
        val lat = urlMatch.groupValues.getOrElse(2) { "" }.toDoubleOrNull()
        if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
            val coordsDisplay = String.format(Locale.US, "%.6f, %.6f", lat, lon)
            return Pair(coordsDisplay, buildYandexMapsUrl(lat, lon))
        }
    }
    val pairMatch = Regex("""(-?\d{1,2}\.\d{3,})\s*[,;\s]+\s*(-?\d{1,3}\.\d{3,})""").find(cleaned)
    if (pairMatch != null) {
        val lat = pairMatch.groupValues.getOrElse(1) { "" }.toDoubleOrNull()
        val lon = pairMatch.groupValues.getOrElse(2) { "" }.toDoubleOrNull()
        if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
            val coordsDisplay = String.format(Locale.US, "%.6f, %.6f", lat, lon)
            return Pair(coordsDisplay, buildYandexMapsUrl(lat, lon))
        }
    }
    return null
}

fun openMapUrl(context: Context, mapUrl: String) {
    val cleanUrl = mapUrl.trim()
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Открыть координаты на карте").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    } catch (_: Exception) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Координаты", cleanUrl))
            Toast.makeText(context, "Ссылка скопирована в буфер обмена", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Не удалось открыть карту", Toast.LENGTH_SHORT).show()
        }
    }
}
private var activeMediaPlayer: MediaPlayer? = null

fun playSoundSignal(context: Context, sound: AppSound) {
    try {
        activeMediaPlayer?.release()
        activeMediaPlayer = null
        val appCtx = context.applicationContext
        val resId = appCtx.resources.getIdentifier(sound.rawResName, "raw", appCtx.packageName)
        if (resId != 0) {
            val mp = MediaPlayer.create(appCtx, resId)
            if (mp != null) {
                activeMediaPlayer = mp
                mp.setOnCompletionListener { player ->
                    player.release()
                    if (activeMediaPlayer === player) activeMediaPlayer = null
                }
                mp.start()
                return
            }
        }
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        RingtoneManager.getRingtone(appCtx, uri)?.play()
    } catch (_: Exception) {
    }
}

fun ensureTimerNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(TIMER_CHANNEL_ID) == null) {
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                TIMER_CHANNEL_ID,
                "Таймер заданий",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Уведомления о завершении таймера задания"
                enableVibration(true)
                val customUri = Uri.parse("android.resource://${context.packageName}/raw/${AppSound.TIMER_FINISH.rawResName}")
                setSound(customUri, audioAttrs)
            }
            manager.createNotificationChannel(channel)
        }
    }
}

fun showTimerFinishedNotification(context: Context, title: String, rewardRub: Int) {
    ensureTimerNotificationChannel(context)
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingOpen = PendingIntent.getActivity(
        context,
        title.hashCode(),
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val customUri = Uri.parse("android.resource://${context.packageName}/raw/${AppSound.TIMER_FINISH.rawResName}")
    val notification = NotificationCompat.Builder(context, TIMER_CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle("Время вышло: $title")
        .setContentText("Начислено +$rewardRub ₽")
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setSound(customUri)
        .setContentIntent(pendingOpen)
        .build()

    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.notify(title.hashCode(), notification)
}

class TimerAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra("task_id") ?: return
        val prefs = context.getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE)
        val allTasks = loadOrInitAllTasks(context, prefs)
        val target = allTasks.find { it.id == taskId } ?: return

        if (target.timerEndAt > 0L && !target.isCompleted) {
            val isDaily = target.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
            val baseReward = target.effectiveReward
            val finalReward = if (target.isRemote) baseReward * 2 else baseReward
            val currentBalance = prefs.getInt("total_balance_rub", 0)

            val updated = allTasks.map {
                if (it.id == target.id) {
                    if (isDaily && !it.isRemote) {
                        it.copy(
                            timerEndAt = 0L,
                            activeTimerMinutes = null,
                            chosenRewardRub = null,
                            lastCompletedAt = System.currentTimeMillis()
                        )
                    } else {
                        it.copy(
                            timerEndAt = 0L,
                            activeTimerMinutes = null,
                            chosenRewardRub = finalReward,
                            scheduledTargetAt = 0L,
                            isCompleted = true
                        )
                    }
                } else it
            }
            prefs.edit().putInt("total_balance_rub", currentBalance + finalReward).apply()
            saveAllTasks(prefs, updated)

            playSoundSignal(context, AppSound.TIMER_FINISH)
            val notifTitle = if (target.isRemote) "Спонсор не уложился в срок: ${target.title}" else target.title
            showTimerFinishedNotification(context, notifTitle, finalReward)

            if (target.isRemote) {
                val token = prefs.getString("tg_bot_token", "") ?: ""
                val chatId = prefs.getString("tg_chat_id", "") ?: ""
                if (token.isNotBlank() && chatId.isNotBlank()) {
                    MainScope().launch(Dispatchers.IO) {
                        sendTelegramMessageSync(
                            token,
                            chatId,
                            "⏰ Время на задание «${target.title}» истекло! Награда удвоена и зачислена: +$finalReward ₽."
                        )
                    }
                }
            }
        }
    }
}

fun scheduleTaskTimerAlarm(context: Context, task: TaskItem, minutes: Int, rewardRub: Int, triggerAtMillis: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, TimerAlertReceiver::class.java).apply {
        putExtra("task_id", task.id)
        putExtra("task_title", task.title)
        putExtra("reward_rub", rewardRub)
    }
    val pendingIntent = PendingIntent.getBroadcast(
        context,
        task.id.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    if (triggerAtMillis <= 0L) {
        alarmManager.cancel(pendingIntent)
        return
    }

    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    } catch (_: SecurityException) {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    }
}

fun getTodayDateKey(): String {
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
}
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ensureTimerNotificationChannel(this)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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
    val prefs = remember { context.getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var currentDayKey by remember { mutableStateOf(getTodayDateKey()) }
    var totalBalanceRub by remember { mutableIntStateOf(prefs.getInt("total_balance_rub", 0)) }
    var allTasks by remember { mutableStateOf(loadOrInitAllTasks(context, prefs)) }
    var selectedTab by remember { mutableIntStateOf(0) }

    var todayTaskIds by remember {
        mutableStateOf(getOrGenerateTodayTaskIds(prefs, currentDayKey, allTasks, isRemote = false))
    }
    var todayRemoteTaskIds by remember {
        mutableStateOf(getOrGenerateTodayTaskIds(prefs, currentDayKey, allTasks, isRemote = true))
    }

    var skippedTodayIds by remember {
        val savedDate = prefs.getString("skipped_date", "")
        val initial = if (savedDate == currentDayKey) {
            prefs.getStringSet("skipped_ids", emptySet()) ?: emptySet()
        } else {
            emptySet()
        }
        mutableStateOf(initial)
    }

    var taskForAction by remember { mutableStateOf<TaskItem?>(null) }
    var taskForUndo by remember { mutableStateOf<TaskItem?>(null) }
    var taskForReportReview by remember { mutableStateOf<TaskItem?>(null) }
    var showRewardCelebration by remember { mutableStateOf(false) }
    var showTelegramSettings by remember { mutableStateOf(false) }
    var showServiceMenu by remember { mutableStateOf(false) }
    var pendingRetryReport by remember { mutableStateOf<Pair<Int, List<String>>?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun saveAll(newBalance: Int, updatedAllTasks: List<TaskItem>) {
        totalBalanceRub = newBalance
        allTasks = updatedAllTasks
        prefs.edit().putInt("total_balance_rub", newBalance).apply()
        saveAllTasks(prefs, updatedAllTasks)
    }

    fun performDailyReset(newDateKey: String) {
        currentDayKey = newDateKey
        val keptGoldenIds = mutableSetOf<String>()
        val keptPinnedRemoteIds = mutableSetOf<String>()
        val cleaned = allTasks.mapNotNull { task ->
            when {
                task.isGolden && !task.isCompleted -> {
                    keptGoldenIds.add(task.id)
                    task
                }
                task.isGolden && task.isCompleted -> null
                task.isPinnedScheduledActive() -> {
                    keptPinnedRemoteIds.add(task.id)
                    task
                }
                else -> {
                    scheduleTaskTimerAlarm(context, task, 0, 0, 0L)
                    task.copy(
                        isCompleted = false,
                        lastCompletedAt = 0L,
                        timerEndAt = 0L,
                        activeTimerMinutes = null,
                        chosenRewardRub = null,
                        scheduledTargetAt = 0L,
                        remotePhotoPath = null,
                        remoteLocationUrl = null,
                        remoteCoordinatesText = null
                    )
                }
            }
        }
        val freshPersonalIds = getOrGenerateTodayTaskIds(
            prefs = prefs,
            todayKey = newDateKey,
            allTasks = cleaned,
            isRemote = false,
            forceRefresh = true,
            excludeIds = todayTaskIds
        ) + keptGoldenIds

        val freshRemoteIds = getOrGenerateTodayTaskIds(
            prefs = prefs,
            todayKey = newDateKey,
            allTasks = cleaned,
            isRemote = true,
            forceRefresh = true,
            excludeIds = todayRemoteTaskIds
        ) + keptPinnedRemoteIds

        todayTaskIds = freshPersonalIds
        todayRemoteTaskIds = freshRemoteIds
        prefs.edit()
            .putStringSet("today_tasks_ids_personal", freshPersonalIds)
            .putStringSet("today_tasks_ids_remote", freshRemoteIds)
            .putString("skipped_date", newDateKey)
            .putStringSet("skipped_ids", emptySet())
            .apply()
        skippedTodayIds = emptySet()
        saveAll(0, cleaned)
    }

    fun skipTaskForToday(taskId: String) {
        val updatedSkipped = skippedTodayIds + taskId
        skippedTodayIds = updatedSkipped
        prefs.edit()
            .putString("skipped_date", currentDayKey)
            .putStringSet("skipped_ids", updatedSkipped)
            .apply()
    }
    LaunchedEffect(Unit) {
        while (true) {
            val token = prefs.getString("tg_bot_token", "") ?: ""
            val chatId = prefs.getString("tg_chat_id", "") ?: ""
            if (token.isNotBlank() && chatId.isNotBlank()) {
                val incoming = pollTelegramUpdates(context, prefs, token, chatId)
                var currentList = allTasks
                var listChanged = false

                if (incoming.goldenTasks.isNotEmpty()) {
                    currentList = incoming.goldenTasks + currentList
                    val newPersonalIds = todayTaskIds + incoming.goldenTasks.map { it.id }
                    todayTaskIds = newPersonalIds
                    prefs.edit().putStringSet("today_tasks_ids_personal", newPersonalIds).apply()
                    listChanged = true
                }

                if (incoming.locations.isNotEmpty()) {
                    for ((coordsDisplay, mapUrl) in incoming.locations) {
                        val activeGeoTask = currentList.firstOrNull {
                            it.isRemote && !it.isCompleted && it.timerEndAt > System.currentTimeMillis() &&
                                it.expectsLocation() && it.remoteLocationUrl.isNullOrEmpty()
                        }
                        if (activeGeoTask != null) {
                            val now = System.currentTimeMillis()
                            if (activeGeoTask.isScheduledTimeTask && activeGeoTask.scheduledTargetAt > 0L) {
                                val diff = kotlin.math.abs(now - activeGeoTask.scheduledTargetAt)
                                if (diff > TOLERANCE_MS) {
                                    val fmtTarget = SimpleDateFormat("dd.MM в HH:mm", Locale.getDefault()).format(Date(activeGeoTask.scheduledTargetAt))
                                    MainScope().launch(Dispatchers.IO) {
                                        sendTelegramMessageSync(
                                            token, chatId,
                                            "⏳ Ещё рано отправлять координаты по заданию «${activeGeoTask.title}»!\nНазначенное время: $fmtTarget (окно приёма ±5 минут)."
                                        )
                                    }
                                    continue
                                }
                            }
                            scheduleTaskTimerAlarm(context, activeGeoTask, 0, 0, 0L)
                            currentList = currentList.map {
                                if (it.id == activeGeoTask.id) {
                                    it.copy(
                                        timerEndAt = 0L,
                                        remoteLocationUrl = mapUrl,
                                        remoteCoordinatesText = coordsDisplay
                                    )
                                } else it
                            }
                            listChanged = true
                            MainScope().launch(Dispatchers.IO) {
                                sendTelegramMessageSync(
                                    token, chatId,
                                    "📍 Координаты ($coordsDisplay) по заданию «${activeGeoTask.title}» получены и переданы на проверку!"
                                )
                            }
                        } else {
                            MainScope().launch(Dispatchers.IO) {
                                sendTelegramMessageSync(
                                    token, chatId,
                                    "ℹ️ Сейчас нет активного задания, ожидающего координаты."
                                )
                            }
                        }
                    }
                }

                if (incoming.downloadedPhotoPaths.isNotEmpty()) {
                    for (photoPath in incoming.downloadedPhotoPaths) {
                        val activePhotoTask = currentList.firstOrNull {
                            it.isRemote && !it.isCompleted && it.timerEndAt > System.currentTimeMillis() &&
                                !it.expectsLocation() && it.remotePhotoPath.isNullOrEmpty()
                        }
                        if (activePhotoTask != null) {
                            val now = System.currentTimeMillis()
                            if (activePhotoTask.isScheduledTimeTask && activePhotoTask.scheduledTargetAt > 0L) {
                                val diff = kotlin.math.abs(now - activePhotoTask.scheduledTargetAt)
                                if (diff > TOLERANCE_MS) {
                                    val fmtTarget = SimpleDateFormat("dd.MM в HH:mm", Locale.getDefault()).format(Date(activePhotoTask.scheduledTargetAt))
                                    MainScope().launch(Dispatchers.IO) {
                                        sendTelegramMessageSync(
                                            token, chatId,
                                            "⏳ Ещё рано отправлять фотоотчёт по заданию «${activePhotoTask.title}»!\nНазначенное время: $fmtTarget (окно приёма ±5 минут)."
                                        )
                                    }
                                    continue
                                }
                            }
                            scheduleTaskTimerAlarm(context, activePhotoTask, 0, 0, 0L)
                            currentList = currentList.map {
                                if (it.id == activePhotoTask.id) {
                                    it.copy(
                                        timerEndAt = 0L,
                                        remotePhotoPath = photoPath
                                    )
                                } else it
                            }
                            listChanged = true
                            MainScope().launch(Dispatchers.IO) {
                                sendTelegramMessageSync(
                                    token, chatId,
                                    "📸 Фотоотчёт по заданию «${activePhotoTask.title}» получен и передан на проверку!"
                                )
                            }
                        } else {
                            val waitingGeoTask = currentList.firstOrNull {
                                it.isRemote && !it.isCompleted && it.timerEndAt > System.currentTimeMillis() && it.expectsLocation()
                            }
                            MainScope().launch(Dispatchers.IO) {
                                if (waitingGeoTask != null) {
                                    sendTelegramMessageSync(
                                        token, chatId,
                                        "📍 По заданию «${waitingGeoTask.title}» нужно прислать не фото, а координаты из Яндекс-Карт!"
                                    )
                                } else {
                                    sendTelegramMessageSync(
                                        token, chatId,
                                        "ℹ️ Сейчас нет активного дистанционного задания, ожидающего фотоотчёт."
                                    )
                                }
                            }
                        }
                    }
                }

                if (listChanged) {
                    saveAll(totalBalanceRub, currentList)
                }
            }
            delay(3500L)
        }
    }
    LaunchedEffect(currentDayKey) {
        while (true) {
            val now = System.currentTimeMillis()
            nowMillis = now

            val latestDateKey = getTodayDateKey()
            if (latestDateKey != currentDayKey) {
                performDailyReset(latestDateKey)
            } else {
                var balanceDelta = 0
                var hasExpired = false
                val updated = allTasks.map { task ->
                    if (task.timerEndAt > 0L && now >= task.timerEndAt && !task.isCompleted) {
                        hasExpired = true
                        val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
                        val baseReward = task.effectiveReward
                        val finalReward = if (task.isRemote) baseReward * 2 else baseReward
                        balanceDelta += finalReward

                        if (task.isRemote) {
                            val token = prefs.getString("tg_bot_token", "") ?: ""
                            val chatId = prefs.getString("tg_chat_id", "") ?: ""
                            if (token.isNotBlank() && chatId.isNotBlank()) {
                                MainScope().launch(Dispatchers.IO) {
                                    sendTelegramMessageSync(
                                        token,
                                        chatId,
                                        "⏰ Время на задание «${task.title}» истекло! Награда удвоена и зачислена: +$finalReward ₽."
                                    )
                                }
                            }
                        }

                        if (isDaily && !task.isRemote) {
                            task.copy(
                                timerEndAt = 0L,
                                activeTimerMinutes = null,
                                chosenRewardRub = null,
                                lastCompletedAt = now
                            )
                        } else {
                            task.copy(
                                timerEndAt = 0L,
                                activeTimerMinutes = null,
                                chosenRewardRub = finalReward,
                                scheduledTargetAt = 0L,
                                isCompleted = true
                            )
                        }
                    } else {
                        task
                    }
                }
                if (hasExpired) {
                    playSoundSignal(context, AppSound.TIMER_FINISH)
                    saveAll(totalBalanceRub + balanceDelta, updated)
                }
            }
            delay(1000L)
        }
    }

    val personalFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val lines = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.readLines()
                    .orEmpty()
                val loadedPersonal = parseTasksFromLines(lines, isRemote = false)
                if (loadedPersonal.isNotEmpty()) {
                    allTasks.forEach { if (!it.isRemote) scheduleTaskTimerAlarm(context, it, 0, 0, 0L) }
                    val keptRemote = allTasks.filter { it.isRemote }
                    val combined = loadedPersonal + keptRemote
                    val freshPersonalIds = getOrGenerateTodayTaskIds(
                        prefs = prefs,
                        todayKey = currentDayKey,
                        allTasks = combined,
                        isRemote = false,
                        forceRefresh = true
                    )
                    todayTaskIds = freshPersonalIds
                    skippedTodayIds = emptySet()
                    prefs.edit().putStringSet("skipped_ids", emptySet()).apply()
                    saveAll(totalBalanceRub, combined)
                    Toast.makeText(context, "Загружено личных заданий: ${loadedPersonal.size}", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Ошибка чтения файла личных заданий", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val remoteFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val lines = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.readLines()
                    .orEmpty()
                val loadedRemote = parseTasksFromLines(lines, isRemote = true)
                if (loadedRemote.isNotEmpty()) {
                    allTasks.forEach { if (it.isRemote) scheduleTaskTimerAlarm(context, it, 0, 0, 0L) }
                    val keptPersonal = allTasks.filter { !it.isRemote }
                    val combined = keptPersonal + loadedRemote
                    val freshRemoteIds = getOrGenerateTodayTaskIds(
                        prefs = prefs,
                        todayKey = currentDayKey,
                        allTasks = combined,
                        isRemote = true,
                        forceRefresh = true
                    )
                    todayRemoteTaskIds = freshRemoteIds
                    saveAll(totalBalanceRub, combined)
                    Toast.makeText(context, "Загружено дистанционных заданий: ${loadedRemote.size}", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Ошибка чтения файла дистанционных заданий", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (showRewardCelebration) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFFFD54F))
                .clickable { showRewardCelebration = false }
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Text(
                    text = "Поздравляю!\nЗадания дня выполнены!",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF4E342E),
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = { showRewardCelebration = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2E7D32),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                ) {
                    Text(
                        text = "Я Получила",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        return
    }
    val activeDailyPersonalTaskId = allTasks.firstOrNull { task ->
        !task.isRemote &&
            task.id in todayTaskIds &&
            task.group.equals(DAILY_GROUP_NAME, ignoreCase = true) &&
            (task.timerEndAt > nowMillis || (task.lastCompletedAt > 0L && (nowMillis - task.lastCompletedAt) < DAILY_COOLDOWN_MS))
    }?.id

    val displayedTasks = remember(allTasks, todayTaskIds, todayRemoteTaskIds, selectedTab, skippedTodayIds) {
        if (selectedTab == 0) {
            val baseList = allTasks.filter { !it.isRemote && (it.id in todayTaskIds || it.isGolden) }
            val active = baseList.filter { it.id !in skippedTodayIds }
            val skipped = baseList.filter { it.id in skippedTodayIds }
            active + skipped
        } else {
            val baseList = allTasks.filter { it.isRemote && (it.id in todayRemoteTaskIds || it.isPinnedScheduledActive()) }
            val active = baseList.filter { it.id !in skippedTodayIds }
            val skipped = baseList.filter { it.id in skippedTodayIds }
            active + skipped
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "Баланс: $totalBalanceRub ₽",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        Box {
                            TextButton(onClick = { showServiceMenu = true }) {
                                Text("Сервис", fontWeight = FontWeight.SemiBold)
                            }
                            DropdownMenu(
                                expanded = showServiceMenu,
                                onDismissRequest = { showServiceMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Новый день") },
                                    onClick = {
                                        showServiceMenu = false
                                        performDailyReset(getTodayDateKey())
                                        Toast.makeText(context, "Новый день: список обновлён!", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Загрузить мои задания") },
                                    onClick = {
                                        showServiceMenu = false
                                        personalFilePickerLauncher.launch(arrayOf("text/plain", "*/*"))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Загрузить дистанционные") },
                                    onClick = {
                                        showServiceMenu = false
                                        remoteFilePickerLauncher.launch(arrayOf("text/plain", "*/*"))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Настройки Telegram") },
                                    onClick = {
                                        showServiceMenu = false
                                        showTelegramSettings = true
                                    }
                                )
                            }
                        }
                    }
                )
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Мои задания", fontWeight = FontWeight.SemiBold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = {
                            val pendingReviewCount = allTasks.count { it.hasReportForReview }
                            val label = if (pendingReviewCount > 0) "Дистанционные ($pendingReviewCount)" else "Дистанционные"
                            Text(label, fontWeight = FontWeight.SemiBold)
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(displayedTasks, key = { it.id }) { task ->
                    val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
                    val isSkipped = task.id in skippedTodayIds
                    val isBlockedByOtherDaily = !task.isRemote && isDaily &&
                        activeDailyPersonalTaskId != null && activeDailyPersonalTaskId != task.id

                    val remainingTimerMs = (task.timerEndAt - nowMillis).coerceAtLeast(0L)
                    val isTimerRunning = remainingTimerMs > 0L

                    val elapsedCooldownMs = if (isDaily && !task.isRemote && task.lastCompletedAt > 0L) {
                        nowMillis - task.lastCompletedAt
                    } else {
                        Long.MAX_VALUE
                    }
                    val onCooldown = isDaily && !task.isRemote && task.lastCompletedAt > 0L && elapsedCooldownMs < DAILY_COOLDOWN_MS
                    val isDone = if (isDaily && !task.isRemote) onCooldown else task.isCompleted

                    val activeTimerText = when {
                        task.hasReportForReview -> "Проверить"
                        isTimerRunning -> {
                            val totalSec = remainingTimerMs / 1000L
                            val hrs = totalSec / 3600L
                            val mins = (totalSec % 3600L) / 60L
                            val secs = totalSec % 60L
                            if (hrs > 0) {
                                String.format("%d:%02d:%02d", hrs, mins, secs)
                            } else {
                                String.format("%02d:%02d", mins, secs)
                            }
                        }
                        onCooldown -> {
                            val remCooldownSec = ((DAILY_COOLDOWN_MS - elapsedCooldownMs) / 1000L).coerceAtLeast(0L)
                            val mins = remCooldownSec / 60L
                            val secs = remCooldownSec % 60L
                            String.format("%02d:%02d", mins, secs)
                        }
                        else -> null
                    }

                    val priceLabel = when {
                        task.isChoiceTask && !isDone && !isTimerRunning && !task.hasReportForReview -> {
                            val minRub = task.timerOptions.minOf { it.rewardRub }
                            val maxRub = task.timerOptions.maxOf { it.rewardRub }
                            "$minRub–$maxRub ₽"
                        }
                        else -> "+${task.effectiveReward} ₽"
                    }

                    TaskCard(
                        title = task.title,
                        priceLabel = priceLabel,
                        isDone = isDone,
                        isSkipped = isSkipped || (isBlockedByOtherDaily && !task.hasReportForReview),
                        isGolden = task.isGolden,
                        hasReportForReview = task.hasReportForReview,
                        isTimerRunning = isTimerRunning || task.isPinnedScheduledActive(),
                        onCooldown = onCooldown,
                        timerText = activeTimerText,
                        onClick = {
                            when {
                                task.hasReportForReview -> taskForReportReview = task
                                isBlockedByOtherDaily -> {
                                    Toast.makeText(
                                        context, "Сначала завершите текущее повседневное задание", Toast.LENGTH_SHORT
                                    ).show()
                                }
                                !isSkipped -> {
                                    when {
                                        isDone || isTimerRunning || task.isPinnedScheduledActive() -> taskForUndo = task
                                        else -> taskForAction = task
                                    }
                                }
                            }
                        }
                    )
                }
            }

            if (totalBalanceRub > 0) {
                Button(
                    onClick = {
                        playSoundSignal(context, AppSound.GET_MONEY)
                        val amountToSend = totalBalanceRub
                        val completedTodayTitles = allTasks
                            .filter { (it.id in todayTaskIds || it.id in todayRemoteTaskIds || it.isGolden) && (it.isCompleted || it.lastCompletedAt > 0L) }
                            .map { "${it.title} (+${it.effectiveReward} ₽)" }

                        val token = prefs.getString("tg_bot_token", "") ?: ""
                        val chatId = prefs.getString("tg_chat_id", "") ?: ""
                        val details = prefs.getString("tg_payout_details", "") ?: ""

                        if (token.isNotBlank() && chatId.isNotBlank()) {
                            MainScope().launch {
                                val res = sendTelegramPayoutReport(
                                    botToken = token,
                                    chatId = chatId,
                                    payoutDetails = details,
                                    totalRub = amountToSend,
                                    completedTitles = completedTodayTitles
                                )
                                if (res.isFailure) {
                                    pendingRetryReport = Pair(amountToSend, completedTodayTitles)
                                }
                            }
                        }
                        saveAll(0, allTasks)
                        showRewardCelebration = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFE91E63),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(56.dp)
                ) {
                    Text(
                        text = "Забрать Деньги ($totalBalanceRub ₽)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
    taskForAction?.let { task ->
        val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
        val firstOpt = task.timerOptions.firstOrNull()

        var selectedTargetMillis by remember(task.id) {
            mutableLongStateOf(System.currentTimeMillis() + 60 * 60 * 1000L)
        }
        val formattedTargetDateTime = remember(selectedTargetMillis) {
            SimpleDateFormat("dd.MM.yyyy в HH:mm", Locale.getDefault()).format(Date(selectedTargetMillis))
        }

        fun launchTaskWithTimer(minutes: Int, rewardRub: Int, customEndMillis: Long? = null, targetAtMillis: Long = 0L) {
            val endMillis = customEndMillis ?: (System.currentTimeMillis() + minutes * 60 * 1000L)
            val effectiveMins = ((endMillis - System.currentTimeMillis()) / 60000L).toInt().coerceAtLeast(1)
            val updated = allTasks.map {
                if (it.id == task.id) {
                    it.copy(
                        activeTimerMinutes = effectiveMins,
                        chosenRewardRub = rewardRub,
                        timerEndAt = endMillis,
                        scheduledTargetAt = targetAtMillis
                    )
                } else it
            }
            scheduleTaskTimerAlarm(context, task, effectiveMins, rewardRub, endMillis)
            playSoundSignal(context, AppSound.TIMER_START)
            saveAll(totalBalanceRub, updated)
            taskForAction = null
        }

        fun completeTaskImmediately(rewardRub: Int) {
            val updated = allTasks.map {
                if (it.id == task.id) {
                    if (isDaily && !it.isRemote) {
                        it.copy(lastCompletedAt = System.currentTimeMillis())
                    } else {
                        it.copy(isCompleted = true, chosenRewardRub = rewardRub)
                    }
                } else it
            }
            saveAll(totalBalanceRub + rewardRub, updated)
            taskForAction = null
        }

        AlertDialog(
            onDismissRequest = { taskForAction = null },
            title = { Text(task.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (task.description.isNotBlank()) {
                        Text(
                            text = task.description,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    if (task.isRemote) {
                        val baseReward = task.effectiveReward
                        val isGeo = task.expectsLocation()
                        val proofHint = if (isGeo) {
                            "Ожидаются координаты из Яндекс-Карт"
                        } else {
                            "Ожидается фотоотчёт от спонсора"
                        }

                        if (task.isScheduledTimeTask) {
                            Text(
                                text = "Награда: +$baseReward ₽ (при просрочке +${baseReward * 2} ₽).\n$proofHint в назначенное время (±5 мин.).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedButton(
                                onClick = {
                                    val cal = Calendar.getInstance().apply { timeInMillis = selectedTargetMillis }
                                    DatePickerDialog(
                                        context,
                                        { _, year, month, dayOfMonth ->
                                            TimePickerDialog(
                                                context,
                                                { _, hourOfDay, minute ->
                                                    val picked = Calendar.getInstance().apply {
                                                        set(year, month, dayOfMonth, hourOfDay, minute, 0)
                                                        set(Calendar.MILLISECOND, 0)
                                                    }
                                                    selectedTargetMillis = picked.timeInMillis
                                                },
                                                cal.get(Calendar.HOUR_OF_DAY),
                                                cal.get(Calendar.MINUTE),
                                                true
                                            ).show()
                                        },
                                        cal.get(Calendar.YEAR),
                                        cal.get(Calendar.MONTH),
                                        cal.get(Calendar.DAY_OF_MONTH)
                                    ).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Дата и время: $formattedTargetDateTime")
                            }
                        } else {
                            val mins = firstOpt?.minutes ?: DEFAULT_REMOTE_MINUTES
                            Text(
                                text = "Время на выполнение: $mins мин.\n$proofHint.\nНаграда: +$baseReward ₽ (при просрочке +${baseReward * 2} ₽).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Button(
                            onClick = {
                                val token = prefs.getString("tg_bot_token", "") ?: ""
                                val chatId = prefs.getString("tg_chat_id", "") ?: ""
                                if (token.isBlank() || chatId.isBlank()) {
                                    Toast.makeText(context, "Сначала настройте Telegram в меню Сервис!", Toast.LENGTH_LONG).show()
                                    return@Button
                                }
                                val reward = task.effectiveReward
                                if (task.isScheduledTimeTask) {
                                    val now = System.currentTimeMillis()
                                    if (selectedTargetMillis <= now) {
                                        Toast.makeText(context, "Выберите время в будущем!", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val deadlineMillis = selectedTargetMillis + TOLERANCE_MS
                                    launchTaskWithTimer(1, reward, customEndMillis = deadlineMillis, targetAtMillis = selectedTargetMillis)
                                    val msg = buildString {
                                        append("📨 Новое запланированное задание!\n\n")
                                        append("📌 ${task.title}\n")
                                        if (task.description.isNotBlank()) append("📝 ${task.description}\n")
                                        append("🗓 Выполнить: $formattedTargetDateTime (±5 мин.)\n")
                                        append("💰 Награда: $reward ₽ (при просрочке — ${reward * 2} ₽)\n\n")
                                        if (isGeo) {
                                            append("📍 В назначенное время (±5 мин.) скопируйте координаты из Яндекс-Карт и отправьте их в этот чат.")
                                        } else {
                                            append("📸 В назначенное время (±5 мин.) отправьте фотоотчёт в этот чат.")
                                        }
                                    }
                                    MainScope().launch(Dispatchers.IO) {
                                        sendTelegramMessageSync(token, chatId, msg)
                                    }
                                } else {
                                    val mins = firstOpt?.minutes ?: DEFAULT_REMOTE_MINUTES
                                    launchTaskWithTimer(mins, reward)
                                    val msg = buildString {
                                        append("📨 Новое дистанционное задание!\n\n")
                                        append("📌 ${task.title}\n")
                                        if (task.description.isNotBlank()) append("📝 ${task.description}\n")
                                        append("⏳ Время на выполнение: $mins мин.\n")
                                        append("💰 Награда: $reward ₽ (при просрочке — ${reward * 2} ₽)\n\n")
                                        if (isGeo) {
                                            append("📍 Скопируйте координаты из Яндекс-Карт и отправьте их в этот чат.")
                                        } else {
                                            append("📸 Отправьте фотоотчёт в этот чат до окончания таймера.")
                                        }
                                    }
                                    MainScope().launch(Dispatchers.IO) {
                                        sendTelegramMessageSync(token, chatId, msg)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Отправить своё желание", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        if (task.isChoiceTask) {
                            Text(
                                text = "Выберите вариант выполнения:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            task.timerOptions.forEach { opt ->
                                Button(
                                    onClick = { launchTaskWithTimer(opt.minutes, opt.rewardRub) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("${opt.minutes} мин. — ${opt.rewardRub} ₽")
                                }
                            }
                        } else if (firstOpt != null) {
                            Text(
                                text = "Награда: +${firstOpt.rewardRub} ₽ • Время: ${firstOpt.minutes} мин.",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Button(
                                onClick = { launchTaskWithTimer(firstOpt.minutes, firstOpt.rewardRub) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Запустить таймер (${firstOpt.minutes} мин.)")
                            }
                        } else {
                            Text(
                                text = "Награда: +${task.rewardRub} ₽",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Button(
                                onClick = { completeTaskImmediately(task.rewardRub) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Выполнено")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { taskForAction = null },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Не сейчас")
                        }
                        if (!task.isGolden) {
                            OutlinedButton(
                                onClick = {
                                    skipTaskForToday(task.id)
                                    taskForAction = null
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Не сегодня")
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {}
        )
    }

    taskForReportReview?.let { task ->
        val baseReward = task.effectiveReward
        val locUrl = task.remoteLocationUrl
        val coordsText = task.remoteCoordinatesText
        val photoPath = task.remotePhotoPath

        AlertDialog(
            onDismissRequest = { taskForReportReview = null },
            title = { Text("Проверка: ${task.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (task.description.isNotBlank()) {
                        Text(task.description, style = MaterialTheme.typography.bodySmall)
                    }

                    if (!locUrl.isNullOrEmpty()) {
                        Text(
                            text = "Спонсор прислал координаты:",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (!coordsText.isNullOrEmpty()) {
                            Text(
                                text = coordsText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = { openMapUrl(context, locUrl) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Открыть на Яндекс-Картах", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!photoPath.isNullOrEmpty()) {
                        val bitmap = remember(photoPath) {
                            try {
                                BitmapFactory.decodeFile(photoPath)
                            } catch (_: Exception) {
                                null
                            }
                        }
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Отчёт спонсора",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Text(
                                text = "Не удалось загрузить изображение отчёта.",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    Text(
                        text = "Одобрить (+$baseReward ₽) или отклонить и удвоить награду (+${baseReward * 2} ₽)?",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = allTasks.map {
                            if (it.id == task.id) {
                                it.copy(
                                    isCompleted = true,
                                    chosenRewardRub = baseReward,
                                    scheduledTargetAt = 0L
                                )
                            } else it
                        }
                        saveAll(totalBalanceRub + baseReward, updated)
                        val token = prefs.getString("tg_bot_token", "") ?: ""
                        val chatId = prefs.getString("tg_chat_id", "") ?: ""
                        if (token.isNotBlank() && chatId.isNotBlank()) {
                            MainScope().launch(Dispatchers.IO) {
                                sendTelegramMessageSync(
                                    token, chatId,
                                    "✅ Отчёт по заданию «${task.title}» одобрен! Начислено: +$baseReward ₽."
                                )
                            }
                        }
                        taskForReportReview = null
                    }
                ) {
                    Text("Одобрить (+$baseReward ₽)")
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        val doubled = baseReward * 2
                        val updated = allTasks.map {
                            if (it.id == task.id) {
                                it.copy(
                                    isCompleted = true,
                                    chosenRewardRub = doubled,
                                    scheduledTargetAt = 0L
                                )
                            } else it
                        }
                        saveAll(totalBalanceRub + doubled, updated)
                        val token = prefs.getString("tg_bot_token", "") ?: ""
                        val chatId = prefs.getString("tg_chat_id", "") ?: ""
                        if (token.isNotBlank() && chatId.isNotBlank()) {
                            MainScope().launch(Dispatchers.IO) {
                                sendTelegramMessageSync(
                                    token, chatId,
                                    "❌ Отчёт по заданию «${task.title}» не принят! Награда удвоена и зачислена: +$doubled ₽."
                                )
                            }
                        }
                        taskForReportReview = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Не одобрить (+${baseReward * 2} ₽)")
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
                        task.isPinnedScheduledActive() -> "Запланированное задание закреплено до назначенного времени. Отменить его и снять с экрана?"
                        isTimerRunning && task.isRemote -> "Спонсор ещё выполняет задание. Остановить таймер и вернуть карточку в активные?"
                        isTimerRunning -> "Отсчёт времени ещё идёт. Остановить таймер и вернуть задание в активные?"
                        isDaily && !task.isRemote -> "Задание на перезарядке (30 мин.). Отменить выполнение и вычесть $rewardToDeduct ₽?"
                        else -> "Задание выполнено. Вернуть его в активные и вычесть $rewardToDeduct ₽?"
                    }
                    Text(info, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isTimerRunning || task.isPinnedScheduledActive()) {
                            scheduleTaskTimerAlarm(context, task, 0, 0, 0L)
                            val updated = allTasks.map {
                                if (it.id == task.id) {
                                    it.copy(
                                        timerEndAt = 0L,
                                        activeTimerMinutes = null,
                                        chosenRewardRub = null,
                                        scheduledTargetAt = 0L,
                                        remotePhotoPath = null,
                                        remoteLocationUrl = null,
                                        remoteCoordinatesText = null
                                    )
                                } else it
                            }
                            saveAll(totalBalanceRub, updated)
                        } else {
                            val updated = allTasks.map {
                                if (it.id == task.id) {
                                    if (isDaily && !task.isRemote) {
                                        it.copy(
                                            lastCompletedAt = 0L,
                                            activeTimerMinutes = null,
                                            chosenRewardRub = null
                                        )
                                    } else {
                                        it.copy(
                                            isCompleted = false,
                                            activeTimerMinutes = null,
                                            chosenRewardRub = null,
                                            scheduledTargetAt = 0L,
                                            remotePhotoPath = null,
                                            remoteLocationUrl = null,
                                            remoteCoordinatesText = null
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

    pendingRetryReport?.let { (amountToSend, titlesToSend) ->
        AlertDialog(
            onDismissRequest = { pendingRetryReport = null },
            title = { Text("Не удалось отправить отчёт") },
            text = {
                Text(
                    "Telegram не ответил. Включите VPN на телефоне и нажмите «Повторить отправку».",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = {
                    val token = prefs.getString("tg_bot_token", "") ?: ""
                    val chatId = prefs.getString("tg_chat_id", "") ?: ""
                    val details = prefs.getString("tg_payout_details", "") ?: ""
                    pendingRetryReport = null
                    MainScope().launch {
                        val res = sendTelegramPayoutReport(
                            botToken = token,
                            chatId = chatId,
                            payoutDetails = details,
                            totalRub = amountToSend,
                            completedTitles = titlesToSend
                        )
                        if (res.isSuccess) {
                            Toast.makeText(context, "Отчёт отправлен в Telegram!", Toast.LENGTH_LONG).show()
                        } else {
                            pendingRetryReport = Pair(amountToSend, titlesToSend)
                        }
                    }
                }) {
                    Text("Повторить отправку")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRetryReport = null }) {
                    Text("Закрыть")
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

@Composable
fun TaskCard(
    title: String,
    priceLabel: String,
    isDone: Boolean,
    isSkipped: Boolean = false,
    isGolden: Boolean = false,
    hasReportForReview: Boolean = false,
    isTimerRunning: Boolean = false,
    onCooldown: Boolean = false,
    timerText: String? = null,
    onClick: () -> Unit
) {
    val containerColor = when {
        hasReportForReview -> Color(0xFFFFECB3)
        isGolden && !isDone && !isSkipped -> Color(0xFFFFF8E1)
        isSkipped -> Color(0xFFE0E0E0)
        isTimerRunning -> Color(0xFFFFF3E0)
        onCooldown -> Color(0xFFE3F2FD)
        isDone -> Color(0xFFE8F5E9)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val contentColor = if (isSkipped) Color(0xFF757575) else MaterialTheme.colorScheme.onSurfaceVariant

    val badgeColor = when {
        hasReportForReview -> Color(0xFFE65100)
        isGolden && !isDone && !isSkipped -> Color(0xFFFFA000)
        isSkipped -> Color(0xFF9E9E9E)
        isTimerRunning -> Color(0xFFEF6C00)
        onCooldown -> Color(0xFF1565C0)
        isDone -> Color(0xFF2E7D32)
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isSkipped) { onClick() },
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSkipped) 0.dp else 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isGolden && !isSkipped) "✨ $title" else title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isGolden || hasReportForReview) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (timerText != null && !isSkipped) {
                    Text(
                        text = timerText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else if (!isDone && !isSkipped) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Запустить",
                        tint = badgeColor
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }

                Text(
                    text = if (isSkipped) "Пропущено" else priceLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor
                )
            }
        }
    }
}
fun sendTelegramMessageWithError(
    botToken: String,
    chatId: String,
    text: String,
    withMenuButton: Boolean = true
): Result<Unit> {
    return try {
        val cleanToken = botToken.trim()
        val cleanChatId = chatId.trim()
        val url = URL("https://telegram.org")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 10000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        val payload = JSONObject().apply {
            put("chat_id", cleanChatId)
            put("text", text)
            if (withMenuButton) {
                val buttonObj = JSONObject().put("text", BTN_CREATE_GOLDEN)
                val rowArray = JSONArray().put(buttonObj)
                val keyboardArray = JSONArray().put(rowArray)
                val replyMarkup = JSONObject()
                    .put("keyboard", keyboardArray)
                    .put("resize_keyboard", true)
                put("reply_markup", replyMarkup)
            }
        }
        conn.outputStream.use { os ->
            os.write(payload.toString().toByteArray(Charsets.UTF_8))
        }
        val code = conn.responseCode
        val body = if (code in 200..299) {
            conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        } else {
            conn.errorStream?.bufferedReader(Charsets.UTF_8)?.readText() ?: "HTTP $code"
        }
        conn.disconnect()
        if (body.trimStart().startsWith("<")) {
            return Result.failure(Exception("Сеть блокирует прямой доступ к api.telegram.org (попробуйте мобильный интернет или другую сеть Wi-Fi)"))
        }
        val json = JSONObject(body)
        if (code in 200..299 && json.optBoolean("ok", false)) {
            Result.success(Unit)
        } else {
            val desc = json.optString("description", "Ошибка Telegram ($code)")
            Result.failure(Exception(desc))
        }
    } catch (e: Exception) {
        Result.failure(Exception(e.localizedMessage ?: "Нет связи с сервером Telegram"))
    }
}
fun sendTelegramMessageSync(botToken: String, chatId: String, text: String, withMenuButton: Boolean = true): Boolean {
    return sendTelegramMessageWithError(botToken, chatId, text, withMenuButton).isSuccess
}

suspend fun sendTelegramPayoutReport(
    botToken: String,
    chatId: String,
    payoutDetails: String,
    totalRub: Int,
    completedTitles: List<String>
): Result<Unit> = withContext(Dispatchers.IO) {
    try {
        val tasksBlock = if (completedTitles.isNotEmpty()) {
            completedTitles.joinToString("\n") { "• $it" }
        } else {
            "• Задания выполнены"
        }
        val detailsLine = if (payoutDetails.isNotBlank()) {
            "\n💳 Реквизиты для перевода:\n$payoutDetails"
        } else {
            ""
        }
        val messageText = """
            💰 Запрос на выплату: $totalRub ₽
            
            Выполненные задания:
            $tasksBlock$detailsLine
        """.trimIndent()

        val ok = sendTelegramMessageSync(botToken, chatId, messageText, withMenuButton = true)
        if (ok) Result.success(Unit) else Result.failure(Exception("Telegram API error"))
    } catch (e: Exception) {
        Result.failure(e)
    }
}

fun downloadTelegramPhotoSync(context: Context, botToken: String, fileId: String): String? {
    return try {
        val getFileUrl = buildTelegramApiUrl(botToken, "getFile?file_id=$fileId")
        val conn1 = (getFileUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
        }
        val code1 = conn1.responseCode
        if (code1 !in 200..299) {
            conn1.disconnect()
            return null
        }
        val respText = conn1.inputStream.bufferedReader(Charsets.UTF_8).readText()
        conn1.disconnect()

        val json = JSONObject(respText)
        if (!json.optBoolean("ok", false)) return null
        val filePath = json.optJSONObject("result")?.optString("file_path") ?: return null

        val downloadUrl = buildTelegramFileUrl(botToken, filePath)
        val conn2 = (downloadUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
        }
        if (conn2.responseCode !in 200..299) {
            conn2.disconnect()
            return null
        }
        val dir = File(context.filesDir, "remote_photos").apply { mkdirs() }
        val localFile = File(dir, "proof_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        conn2.inputStream.use { input ->
            FileOutputStream(localFile).use { output ->
                input.copyTo(output)
            }
        }
        conn2.disconnect()
        localFile.absolutePath
    } catch (_: Exception) {
        null
    }
}

data class TelegramIncomingUpdates(
    val goldenTasks: List<TaskItem>,
    val downloadedPhotoPaths: List<String>,
    val locations: List<Pair<String, String>>
)
suspend fun pollTelegramUpdates(
    context: Context,
    prefs: SharedPreferences,
    botToken: String,
    expectedChatId: String
): TelegramIncomingUpdates = withContext(Dispatchers.IO) {
    val newGoldenTasks = mutableListOf<TaskItem>()
    val newPhotos = mutableListOf<String>()
    val newLocations = mutableListOf<Pair<String, String>>()
    try {
        val lastUpdateId = prefs.getLong("tg_last_update_id", 0L)
        val offsetParam = if (lastUpdateId > 0L) "?offset=${lastUpdateId + 1}&timeout=1" else "?timeout=1"
        val url = buildTelegramApiUrl(botToken, "getUpdates$offsetParam")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            return@withContext TelegramIncomingUpdates(emptyList(), emptyList(), emptyList())
        }
        val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        conn.disconnect()

        val root = JSONObject(responseText)
        if (!root.optBoolean("ok", false)) {
            return@withContext TelegramIncomingUpdates(emptyList(), emptyList(), emptyList())
        }
        val results = root.optJSONArray("result") ?: return@withContext TelegramIncomingUpdates(emptyList(), emptyList(), emptyList())

        var maxUpdateId = lastUpdateId
        var wizardStep = prefs.getInt("tg_golden_wizard_step", 0)
        var draftTitle = prefs.getString("tg_golden_draft_title", "") ?: ""
        var draftDesc = prefs.getString("tg_golden_draft_desc", "") ?: ""

        for (i in 0 until results.length()) {
            val updateObj = results.optJSONObject(i) ?: continue
            val updateId = updateObj.optLong("update_id", 0L)
            if (updateId > maxUpdateId) maxUpdateId = updateId

            val msg = updateObj.optJSONObject("message") ?: continue
            val chatObj = msg.optJSONObject("chat") ?: continue
            val msgChatId = chatObj.optLong("id", 0L).toString()
            if (msgChatId != expectedChatId.trim()) continue

            val locObj = msg.optJSONObject("location")
            if (locObj != null) {
                val lat = locObj.optDouble("latitude", Double.NaN)
                val lon = locObj.optDouble("longitude", Double.NaN)
                if (!lat.isNaN() && !lon.isNaN()) {
                    val coordsDisplay = String.format(Locale.US, "%.6f, %.6f", lat, lon)
                    newLocations.add(Pair(coordsDisplay, buildYandexMapsUrl(lat, lon)))
                }
                continue
            }

            val photoArray = msg.optJSONArray("photo")
            if (photoArray != null && photoArray.length() > 0) {
                val largestPhoto = photoArray.optJSONObject(photoArray.length() - 1)
                val fileId = largestPhoto?.optString("file_id", "") ?: ""
                if (fileId.isNotBlank()) {
                    val localPath = downloadTelegramPhotoSync(context, botToken, fileId)
                    if (localPath != null) {
                        newPhotos.add(localPath)
                    }
                }
                continue
            }

            val text = msg.optString("text", "").trim()
            if (text.isEmpty()) continue

            val parsedCoords = parseCoordinatesFromText(text)
            if (parsedCoords != null && wizardStep == 0 && !text.contains("|")) {
                newLocations.add(parsedCoords)
                continue
            }

            if (text.equals("/start", ignoreCase = true) || text.equals("/menu", ignoreCase = true)) {
                wizardStep = 0
                sendTelegramMessageSync(
                    botToken, expectedChatId,
                    "👋 Меню готово! Нажмите кнопку «$BTN_CREATE_GOLDEN» внизу, чтобы создать задание, или отправьте координаты из Яндекс-Карт / фотоотчёт."
                )
                continue
            }

            if (text.equals("/cancel", ignoreCase = true) || text.equals("Отмена", ignoreCase = true)) {
                wizardStep = 0
                draftTitle = ""
                draftDesc = ""
                sendTelegramMessageSync(botToken, expectedChatId, "❌ Создание Золотой карточки отменено.")
                continue
            }

            if (text == BTN_CREATE_GOLDEN) {
                wizardStep = 1
                draftTitle = ""
                draftDesc = ""
                sendTelegramMessageSync(
                    botToken, expectedChatId,
                    "✨ Создание Золотой карточки (Шаг 1 из 3)\n\nНапишите НАЗВАНИЕ задания (или отправьте /cancel для отмены):"
                )
                continue
            }

            if (text.contains("|") && wizardStep == 0) {
                val parts = text.split("|").map { it.trim() }
                if (parts.size >= 3) {
                    val title = parts.getOrElse(0) { "" }.ifEmpty { "Золотое задание" }
                    val desc = parts.getOrElse(1) { "" }
                    val thirdCol = parts.getOrElse(2) { "" }
                    val parsedTimers = parseTimerOptions(thirdCol)
                    val directReward = thirdCol.filter { it.isDigit() }.toIntOrNull() ?: 500
                    newGoldenTasks.add(
                        TaskItem(
                            id = "golden_${UUID.randomUUID()}",
                            group = GOLDEN_GROUP_NAME,
                            title = title,
                            description = desc,
                            rewardRub = if (parsedTimers.isNotEmpty()) parsedTimers.first().rewardRub else directReward,
                            timerOptions = parsedTimers,
                            isGolden = true
                        )
                    )
                    sendTelegramMessageSync(botToken, expectedChatId, "✨ Золотая карточка «$title» добавлена в список дня!")
                }
                continue
            }

            when (wizardStep) {
                1 -> {
                    draftTitle = text
                    wizardStep = 2
                    sendTelegramMessageSync(
                        botToken, expectedChatId,
                        "📝 Шаг 2 из 3\n\nНапишите ОПИСАНИЕ задания (или отправьте «-», если без описания):"
                    )
                }
                2 -> {
                    draftDesc = if (text == "-") "" else text
                    wizardStep = 3
                    sendTelegramMessageSync(
                        botToken, expectedChatId,
                        "💰 Шаг 3 из 3\n\nУкажите НАГРАДУ в рублях (например: 500) или таймер в формате «15-500»:"
                    )
                }
                3 -> {
                    val parsedTimers = parseTimerOptions(text)
                    val directReward = text.filter { it.isDigit() }.toIntOrNull()
                    if (parsedTimers.isEmpty() && (directReward == null || directReward <= 0)) {
                        sendTelegramMessageSync(
                            botToken, expectedChatId,
                            "⚠️ Укажите сумму числом (например: 500) или таймер (например: 15-500):"
                        )
                    } else {
                        val rewardVal = if (parsedTimers.isNotEmpty()) parsedTimers.first().rewardRub else directReward!!
                        newGoldenTasks.add(
                            TaskItem(
                                id = "golden_${UUID.randomUUID()}",
                                group = GOLDEN_GROUP_NAME,
                                title = draftTitle,
                                description = draftDesc,
                                rewardRub = rewardVal,
                                timerOptions = parsedTimers,
                                isGolden = true
                            )
                        )
                        wizardStep = 0
                        draftTitle = ""
                        draftDesc = ""
                        sendTelegramMessageSync(
                            botToken, expectedChatId,
                            "✨ Готово! Золотая карточка «${newGoldenTasks.last().title}» (+$rewardVal ₽) добавлена в приложение!"
                        )
                    }
                }
            }
        }

        prefs.edit()
            .putLong("tg_last_update_id", maxUpdateId)
            .putInt("tg_golden_wizard_step", wizardStep)
            .putString("tg_golden_draft_title", draftTitle)
            .putString("tg_golden_draft_desc", draftDesc)
            .apply()

        TelegramIncomingUpdates(newGoldenTasks, newPhotos, newLocations)
    } catch (_: Exception) {
        TelegramIncomingUpdates(emptyList(), emptyList(), emptyList())
    }
}

@Composable
fun TelegramSettingsDialog(
    prefs: SharedPreferences,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var botToken by remember { mutableStateOf(prefs.getString("tg_bot_token", "") ?: "") }
    var chatId by remember { mutableStateOf(prefs.getString("tg_chat_id", "") ?: "") }
    var payoutDetails by remember { mutableStateOf(prefs.getString("tg_payout_details", "") ?: "") }
    var isTesting by remember { mutableStateOf(false) }
    var testStatusText by remember { mutableStateOf<String?>(null) }
    var isTestSuccess by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки Telegram") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = botToken,
                    onValueChange = { botToken = it; testStatusText = null },
                    label = { Text("Bot Token (от @BotFather)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = chatId,
                    onValueChange = { chatId = it; testStatusText = null },
                    label = { Text("Chat ID (от @userinfobot)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = payoutDetails,
                    onValueChange = { payoutDetails = it },
                    label = { Text("Реквизиты (карта / СБП)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        if (botToken.isBlank() || chatId.isBlank()) {
                            testStatusText = "Введите Bot Token и Chat ID"
                            isTestSuccess = false
                        } else {
                            isTesting = true
                            testStatusText = null
                            MainScope().launch {
                                val res = withContext(Dispatchers.IO) {
                                    sendTelegramMessageWithError(
                                        botToken,
                                        chatId,
                                        "✅ Связь с приложением настроена! Кнопка «$BTN_CREATE_GOLDEN» добавлена в меню."
                                    )
                                }
                                isTesting = false
                                if (res.isSuccess) {
                                    isTestSuccess = true
                                    testStatusText = "✅ Тестовое сообщение успешно доставлено!"
                                } else {
                                    isTestSuccess = false
                                    testStatusText = "❌ ${res.exceptionOrNull()?.message ?: "Ошибка отправки"}"
                                }
                            }
                        }
                    },
                    enabled = !isTesting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isTesting) "Проверка..." else "Проверить связь")
                }

                testStatusText?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isTestSuccess) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    prefs.edit()
                        .putString("tg_bot_token", botToken.trim())
                        .putString("tg_chat_id", chatId.trim())
                        .putString("tg_payout_details", payoutDetails.trim())
                        .apply()
                    Toast.makeText(context, "Настройки сохранены", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            ) {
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
    isRemote: Boolean,
    forceRefresh: Boolean = false,
    excludeIds: Set<String> = emptySet()
): Set<String> {
    val datePrefKey = if (isRemote) "today_tasks_date_remote" else "today_tasks_date_personal"
    val idsPrefKey = if (isRemote) "today_tasks_ids_remote" else "today_tasks_ids_personal"

    val savedDate = prefs.getString(datePrefKey, "")
    val savedIds = prefs.getStringSet(idsPrefKey, emptySet()) ?: emptySet()
    val scopedTasks = allTasks.filter { it.isRemote == isRemote }
    val validSavedIds = savedIds.filter { id -> scopedTasks.any { it.id == id } }.toSet()

    if (!forceRefresh && savedDate == todayKey && validSavedIds.isNotEmpty()) {
        return validSavedIds
    }

    val goldenIds = scopedTasks.filter { it.isGolden && !it.isCompleted }.map { it.id }.toSet()
    val regularTasks = scopedTasks.filter { !it.isGolden }

    val dailyGroupTasks = regularTasks.filter { it.group.equals(DAILY_GROUP_NAME, ignoreCase = true) }
    val otherGroupTasks = regularTasks.filter { !it.group.equals(DAILY_GROUP_NAME, ignoreCase = true) }

    val chosenIds = mutableSetOf<String>()
    chosenIds.addAll(goldenIds)
    chosenIds.addAll(dailyGroupTasks.map { it.id })

    val groupedOther = otherGroupTasks.groupBy { it.group }
    val poolFromOtherGroups = mutableListOf<TaskItem>()
    for ((_, groupItems) in groupedOther) {
        val candidates = groupItems.filter { it.id !in excludeIds }.ifEmpty { groupItems }
        candidates.randomOrNull()?.let { poolFromOtherGroups.add(it) }
    }

    val remainingSlots = (MAX_DAILY_TASKS - chosenIds.size).coerceAtLeast(0)
    if (remainingSlots > 0 && poolFromOtherGroups.isNotEmpty()) {
        chosenIds.addAll(poolFromOtherGroups.shuffled().take(remainingSlots).map { it.id })
    }

    prefs.edit()
        .putString(datePrefKey, todayKey)
        .putStringSet(idsPrefKey, chosenIds)
        .apply()

    return chosenIds
}
fun parseTimerOptions(raw: String): List<TimerOption> {
    return raw.split(",")
        .mapNotNull { token ->
            val parts = token.trim().split("-")
            if (parts.size == 2) {
                val mins = parts.getOrElse(0) { "" }.trim().toIntOrNull()
                val rub = parts.getOrElse(1) { "" }.trim().toIntOrNull()
                if (mins != null && mins > 0 && rub != null && rub >= 0) {
                    TimerOption(mins, rub)
                } else null
            } else null
        }
}

fun parseTasksFromLines(lines: List<String>, isRemote: Boolean): List<TaskItem> {
    val result = mutableListOf<TaskItem>()
    for ((index, rawLine) in lines.withIndex()) {
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) continue
        val parts = line.split("|").map { it.trim() }
        if (parts.size < 3) continue

        val group = parts.getOrElse(0) { "" }.ifEmpty { "Общие" }
        val title = parts.getOrElse(1) { "" }.ifEmpty { "Задание ${index + 1}" }
        val thirdCol = parts.getOrElse(2) { "" }
        val fourthCol = parts.getOrNull(3) ?: ""
        val fifthCol = parts.getOrNull(4) ?: ""

        val isScheduledTime = fifthCol.equals("время", ignoreCase = true)

        val directReward = thirdCol.filter { it.isDigit() }.toIntOrNull()
        val timersFromThird = parseTimerOptions(thirdCol)
        val timersFromFourth = parseTimerOptions(fourthCol)

        val description: String
        val rewardRub: Int
        val timerOptions: List<TimerOption>

        if (timersFromThird.isNotEmpty()) {
            timerOptions = timersFromThird
            rewardRub = timersFromThird.first().rewardRub
            description = fourthCol
        } else if (directReward != null) {
            rewardRub = directReward
            description = fourthCol
            timerOptions = if (timersFromFourth.isNotEmpty()) {
                timersFromFourth
            } else if (isRemote && !isScheduledTime) {
                listOf(TimerOption(DEFAULT_REMOTE_MINUTES, directReward))
            } else {
                emptyList()
            }
        } else {
            description = thirdCol
            timerOptions = timersFromFourth
            rewardRub = timersFromFourth.firstOrNull()?.rewardRub
                ?: fourthCol.filter { it.isDigit() }.toIntOrNull()
                ?: 100
        }

        val prefix = if (isRemote) "rem" else "per"
        val stableId = "${prefix}_${group.hashCode()}_${title.hashCode()}_$index"

        result.add(
            TaskItem(
                id = stableId,
                group = group,
                title = title,
                description = description,
                rewardRub = rewardRub,
                timerOptions = timerOptions,
                isRemote = isRemote,
                isScheduledTimeTask = isScheduledTime
            )
        )
    }
    return result
}


fun saveAllTasks(prefs: SharedPreferences, tasks: List<TaskItem>) {
    val arr = JSONArray()
    for (t in tasks) {
        val timersArr = JSONArray()
        for (opt in t.timerOptions) {
            timersArr.put(JSONObject().apply {
                put("minutes", opt.minutes)
                put("rewardRub", opt.rewardRub)
            })
        }
        arr.put(JSONObject().apply {
            put("id", t.id)
            put("group", t.group)
            put("title", t.title)
            put("description", t.description)
            put("rewardRub", t.rewardRub)
            put("timerOptions", timersArr)
            put("activeTimerMinutes", t.activeTimerMinutes ?: JSONObject.NULL)
            put("chosenRewardRub", t.chosenRewardRub ?: JSONObject.NULL)
            put("timerEndAt", t.timerEndAt)
            put("isCompleted", t.isCompleted)
            put("lastCompletedAt", t.lastCompletedAt)
            put("isGolden", t.isGolden)
            put("isRemote", t.isRemote)
            put("isScheduledTimeTask", t.isScheduledTimeTask)
            put("scheduledTargetAt", t.scheduledTargetAt)
            put("remotePhotoPath", t.remotePhotoPath ?: JSONObject.NULL)
            put("remoteLocationUrl", t.remoteLocationUrl ?: JSONObject.NULL)
            put("remoteCoordinatesText", t.remoteCoordinatesText ?: JSONObject.NULL)
        })
    }
    prefs.edit().putString("all_tasks_json_v3", arr.toString()).apply()
}

fun loadOrInitAllTasks(context: Context, prefs: SharedPreferences): List<TaskItem> {
    val savedJson = prefs.getString("all_tasks_json_v3", null)
    if (!savedJson.isNullOrBlank()) {
        try {
            val arr = JSONArray(savedJson)
            val list = mutableListOf<TaskItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val timersArr = obj.optJSONArray("timerOptions") ?: JSONArray()
                val timers = mutableListOf<TimerOption>()
                for (j in 0 until timersArr.length()) {
                    val tObj = timersArr.optJSONObject(j) ?: continue
                    timers.add(TimerOption(tObj.optInt("minutes"), tObj.optInt("rewardRub")))
                }
                list.add(
                    TaskItem(
                        id = obj.optString("id"),
                        group = obj.optString("group", "Общие"),
                        title = obj.optString("title"),
                        description = obj.optString("description", ""),
                        rewardRub = obj.optInt("rewardRub", 0),
                        timerOptions = timers,
                        activeTimerMinutes = if (obj.isNull("activeTimerMinutes")) null else obj.optInt("activeTimerMinutes"),
                        chosenRewardRub = if (obj.isNull("chosenRewardRub")) null else obj.optInt("chosenRewardRub"),
                        timerEndAt = obj.optLong("timerEndAt", 0L),
                        isCompleted = obj.optBoolean("isCompleted", false),
                        lastCompletedAt = obj.optLong("lastCompletedAt", 0L),
                        isGolden = obj.optBoolean("isGolden", false),
                        isRemote = obj.optBoolean("isRemote", false),
                        isScheduledTimeTask = obj.optBoolean("isScheduledTimeTask", false),
                        scheduledTargetAt = obj.optLong("scheduledTargetAt", 0L),
                        remotePhotoPath = if (obj.isNull("remotePhotoPath")) null else obj.optString("remotePhotoPath"),
                        remoteLocationUrl = if (obj.isNull("remoteLocationUrl")) null else obj.optString("remoteLocationUrl"),
                        remoteCoordinatesText = if (obj.isNull("remoteCoordinatesText")) null else obj.optString("remoteCoordinatesText")
                    )
                )
            }
            if (list.isNotEmpty()) return list
        } catch (_: Exception) {
        }
    }

    val personalLines = try {
        context.assets.open("tasks.txt").bufferedReader(Charsets.UTF_8).readLines()
    } catch (_: Exception) {
        emptyList()
    }
    val remoteLines = try {
        context.assets.open("remote_tasks.txt").bufferedReader(Charsets.UTF_8).readLines()
    } catch (_: Exception) {
        emptyList()
    }

    val initialList = parseTasksFromLines(personalLines, isRemote = false) +
        parseTasksFromLines(remoteLines, isRemote = true)
    saveAllTasks(prefs, initialList)
    return initialList
}
