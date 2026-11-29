package com.example.dailytasks

import android.Manifest
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.ContentResolver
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
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import java.io.File
import java.io.FileOutputStream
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
    val lastCompletedAt: Long = 0L,
    val isGolden: Boolean = false,
    val isRemote: Boolean = false,
    val isScheduledTimeTask: Boolean = false,
    val scheduledTargetAt: Long = 0L,
    val remotePhotoPath: String? = null,
    val remoteLocationUrl: String? = null
) {
    val isChoiceTask: Boolean get() = timerOptions.size > 1
    val hasTimer: Boolean get() = timerOptions.isNotEmpty()
    val effectiveReward: Int get() = chosenRewardRub ?: rewardRub
    val hasReportForReview: Boolean
        get() = isRemote && !isCompleted && (!remotePhotoPath.isNullOrEmpty() || !remoteLocationUrl.isNullOrEmpty())
}

const val DAILY_GROUP_NAME = "Повседневные"
const val GOLDEN_GROUP_NAME = "Золотая карточка"
const val DAILY_COOLDOWN_MS = 30 * 60_000L
const val TOLERANCE_MS = 5 * 60_000L
const val MAX_DAILY_TASKS = 5
const val DEFAULT_REMOTE_MINUTES = 15
const val TIMER_CHANNEL_ID = "daily_tasks_final_channel_v3"
const val PREFS_NAME = "dailytasks_final_prefs_v3"
const val BTN_CREATE_GOLDEN = "✨ Создать Золотую карточку"

fun buildTelegramApiUrl(botToken: String, method: String): URL {
    val cleanToken = botToken.trim()
    val baseHost = "https://" + "api." + "telegram.org" + "/bot"
    return URL(baseHost + cleanToken + "/" + method)
}

fun buildTelegramFileUrl(botToken: String, filePath: String): URL {
    val cleanToken = botToken.trim()
    val baseHost = "https://" + "api." + "telegram.org" + "/file/bot"
    return URL(baseHost + cleanToken + "/" + filePath)
}

fun buildYandexMapsUrl(lat: Double, lon: Double): String {
    return "https://" + "yandex.ru/maps/?pt=$lon,$lat&z=16&l=map"
}

fun openMapUrl(context: Context, mapUrl: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(mapUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        android.widget.Toast.makeText(context, "Не удалось открыть карту", android.widget.Toast.LENGTH_SHORT).show()
    }
}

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
    val title = if (task.isRemote) {
        "Спонсор просрочил: ${task.title}"
    } else {
        "Время вышло: ${task.title}"
    }
    val text = if (task.isRemote) {
        "Время истекло! Начислена двойная сумма +${reward * 2} ₽"
    } else {
        "Прошло $minutes мин. Начислено +$reward ₽"
    }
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

fun TaskItem.expectsLocation(): Boolean {
    return isRemote && description.contains("геопозиц", ignoreCase = true)
}

fun TaskItem.isPinnedScheduledActive(): Boolean {
    return isRemote && isScheduledTimeTask && scheduledTargetAt > 0L && !isCompleted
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
        mutableStateOf(getOrGenerateTodayTaskIds(prefs, activeDayKey, allTasks, isRemote = false))
    }
    var todayRemoteTaskIds by remember {
        mutableStateOf(getOrGenerateTodayTaskIds(prefs, activeDayKey, allTasks, isRemote = true))
    }
    var skippedTodayIds by remember {
        mutableStateOf(prefs.getStringSet("skipped_$activeDayKey", emptySet())?.toSet() ?: emptySet())
    }
    var selectedTab by remember { mutableIntStateOf(0) }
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

    fun resetCurrentProgressOnly() {
        clearAllTimerRepeats(context, prefs)
        val resetTasks = allTasks.map { task ->
            if (task.timerEndAt > 0L) scheduleTaskTimerAlarm(context, task, 0, 0, 0L)
            task.copy(
                isCompleted = false,
                timerEndAt = 0L,
                lastCompletedAt = 0L,
                activeTimerMinutes = null,
                chosenRewardRub = null,
                scheduledTargetAt = 0L,
                remotePhotoPath = null,
                remoteLocationUrl = null
            )
        }
        skippedTodayIds = emptySet()
        showRewardCelebration = false
        prefs.edit().remove("skipped_$activeDayKey").apply()
        saveAll(0, resetTasks, activeDayKey)
    }

    fun resetMidnightNewDay(newDayKey: String) {
        activeDayKey = newDayKey
        clearAllTimerRepeats(context, prefs)
        val cleanedTasks = allTasks.filter { !it.isGolden }.map { task ->
            if (task.isPinnedScheduledActive()) {
                task
            } else {
                if (task.timerEndAt > 0L) scheduleTaskTimerAlarm(context, task, 0, 0, 0L)
                task.copy(
                    isCompleted = false,
                    timerEndAt = 0L,
                    lastCompletedAt = 0L,
                    activeTimerMinutes = null,
                    chosenRewardRub = null,
                    scheduledTargetAt = 0L,
                    remotePhotoPath = null,
                    remoteLocationUrl = null
                )
            }
        }
        val pinnedIds = cleanedTasks.filter { it.isPinnedScheduledActive() }.map { it.id }.toSet()
        skippedTodayIds = emptySet()
        showRewardCelebration = false
        prefs.edit().remove("skipped_$newDayKey").apply()
        saveAll(0, cleanedTasks, newDayKey)
        todayTaskIds = getOrGenerateTodayTaskIds(prefs, newDayKey, cleanedTasks, isRemote = false, forceRefresh = true)
        todayRemoteTaskIds = getOrGenerateTodayTaskIds(prefs, newDayKey, cleanedTasks, isRemote = true, forceRefresh = true) + pinnedIds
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
            delay(3000L)
            val token = prefs.getString("tg_bot_token", "") ?: ""
            val chatId = prefs.getString("tg_chat_id", "") ?: ""
            if (token.isNotBlank() && chatId.isNotBlank()) {
                val incoming = pollTelegramUpdates(context, prefs, token, chatId)
                var updatedList = allTasks
                var hasChanges = false
                val now = System.currentTimeMillis()

                if (incoming.goldenTasks.isNotEmpty()) {
                    playSoundSignal(context, AppSound.TIMER_START)
                    updatedList = updatedList + incoming.goldenTasks
                    val updatedTodayIds = todayTaskIds + incoming.goldenTasks.map { it.id }
                    todayTaskIds = updatedTodayIds
                    prefs.edit().putStringSet("today_tasks_ids_personal", updatedTodayIds).apply()
                    hasChanges = true

                    val titles = incoming.goldenTasks.joinToString(", ") { it.title }
                    showLoudNotification(
                        context,
                        (now % 100000).toInt(),
                        "✨ Новая Золотая карточка!",
                        titles
                    )
                }

                for (locUrl in incoming.locationUrls) {
                    val targetGeoTask = updatedList.firstOrNull {
                        it.isRemote && it.id in todayRemoteTaskIds && !it.isCompleted &&
                            it.expectsLocation() && !it.hasReportForReview && it.timerEndAt > 0L
                    } ?: updatedList.firstOrNull {
                        it.isRemote && it.id in todayRemoteTaskIds && !it.isCompleted &&
                            it.expectsLocation() && !it.hasReportForReview
                    }

                    if (targetGeoTask != null) {
                        if (targetGeoTask.isScheduledTimeTask && targetGeoTask.scheduledTargetAt > 0L &&
                            now < (targetGeoTask.scheduledTargetAt - TOLERANCE_MS)
                        ) {
                            val fmtTime = SimpleDateFormat("dd.MM в HH:mm", Locale.getDefault()).format(Date(targetGeoTask.scheduledTargetAt))
                            MainScope().launch(Dispatchers.IO) {
                                sendTelegramMessageSync(
                                    token, chatId,
                                    "⏳ Слишком рано! Геопозицию по заданию «${targetGeoTask.title}» нужно прислать $fmtTime (±5 мин.).",
                                    withMenuButton = true
                                )
                            }
                            continue
                        }

                        scheduleTaskTimerAlarm(context, targetGeoTask, 0, 0, 0L)
                        playSoundSignal(context, AppSound.TIMER_FINISH)
                        updatedList = updatedList.map {
                            if (it.id == targetGeoTask.id) {
                                it.copy(timerEndAt = 0L, remoteLocationUrl = locUrl)
                            } else it
                        }
                        hasChanges = true
                        showLoudNotification(
                            context,
                            targetGeoTask.id.hashCode(),
                            "📍 Геопозиция от спонсора!",
                            "Проверьте координаты: ${targetGeoTask.title}"
                        )
                        MainScope().launch(Dispatchers.IO) {
                            sendTelegramMessageSync(
                                token, chatId,
                                "📍 Геопозиция получена! Отправлена на проверку по заданию «${targetGeoTask.title}».",
                                withMenuButton = true
                            )
                        }
                    } else {
                        MainScope().launch(Dispatchers.IO) {
                            sendTelegramMessageSync(
                                token, chatId,
                                "ℹ️ Сейчас нет активного задания, ожидающего геопозицию.",
                                withMenuButton = true
                            )
                        }
                    }
                }

                for (photoPath in incoming.downloadedPhotoPaths) {
                    val targetPhotoTask = updatedList.firstOrNull {
                        it.isRemote && it.id in todayRemoteTaskIds && !it.isCompleted &&
                            !it.expectsLocation() && !it.hasReportForReview && it.timerEndAt > 0L
                    } ?: updatedList.firstOrNull {
                        it.isRemote && it.id in todayRemoteTaskIds && !it.isCompleted &&
                            !it.expectsLocation() && !it.hasReportForReview
                    }

                    if (targetPhotoTask != null) {
                        if (targetPhotoTask.isScheduledTimeTask && targetPhotoTask.scheduledTargetAt > 0L &&
                            now < (targetPhotoTask.scheduledTargetAt - TOLERANCE_MS)
                        ) {
                            val fmtTime = SimpleDateFormat("dd.MM в HH:mm", Locale.getDefault()).format(Date(targetPhotoTask.scheduledTargetAt))
                            MainScope().launch(Dispatchers.IO) {
                                sendTelegramMessageSync(
                                    token, chatId,
                                    "⏳ Слишком рано! Фотоотчёт по заданию «${targetPhotoTask.title}» нужно прислать $fmtTime (±5 мин.).",
                                    withMenuButton = true
                                )
                            }
                            continue
                        }

                        scheduleTaskTimerAlarm(context, targetPhotoTask, 0, 0, 0L)
                        playSoundSignal(context, AppSound.TIMER_FINISH)
                        updatedList = updatedList.map {
                            if (it.id == targetPhotoTask.id) {
                                it.copy(timerEndAt = 0L, remotePhotoPath = photoPath)
                            } else it
                        }
                        hasChanges = true
                        showLoudNotification(
                            context,
                            targetPhotoTask.id.hashCode(),
                            "📸 Фотоотчёт от спонсора!",
                            "Проверьте выполнение: ${targetPhotoTask.title}"
                        )
                        MainScope().launch(Dispatchers.IO) {
                            sendTelegramMessageSync(
                                token, chatId,
                                "📸 Фото получено! Отправлено на проверку по заданию «${targetPhotoTask.title}».",
                                withMenuButton = true
                            )
                        }
                    } else {
                        val waitingGeo = updatedList.firstOrNull {
                            it.isRemote && it.id in todayRemoteTaskIds && !it.isCompleted && it.expectsLocation() && it.timerEndAt > 0L
                        }
                        if (waitingGeo != null) {
                            MainScope().launch(Dispatchers.IO) {
                                sendTelegramMessageSync(
                                    token, chatId,
                                    "📍 По заданию «${waitingGeo.title}» ожидается именно геопозиция (через скрепку → Геопозиция), а не фото.",
                                    withMenuButton = true
                                )
                            }
                        }
                    }
                }

                if (hasChanges) {
                    saveAll(totalBalanceRub, updatedList)
                }
            }
        }
    }
            // Ежесекундный цикл: отслеживание полуночи 00:00 и окончания таймеров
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

                    val allActiveIds = todayTaskIds + todayRemoteTaskIds
                    val finishedTimers = allTasks.filter {
                        it.id in allActiveIds && it.timerEndAt > 0L && current >= it.timerEndAt
                    }
                    if (finishedTimers.isNotEmpty()) {
                        playSoundSignal(context, AppSound.TIMER_FINISH)
                        var addedRub = 0
                        val updated = allTasks.map { task ->
                            if (task.id in allActiveIds && task.timerEndAt > 0L && current >= task.timerEndAt) {
                                val baseReward = task.effectiveReward
                                val mins = task.activeTimerMinutes ?: task.timerOptions.firstOrNull()?.minutes ?: DEFAULT_REMOTE_MINUTES

                                if (task.isRemote) {
                                    // Спонсор просрочил время выполнения (или окно +5 мин.) -> удваиваем награду!
                                    val doubled = baseReward * 2
                                    addedRub += doubled
                                    showLoudNotification(
                                        context,
                                        task.id.hashCode(),
                                        "⏰ Спонсор просрочил: ${task.title}",
                                        "Время вышло! Начислена двойная сумма +$doubled ₽"
                                    )
                                    val token = prefs.getString("tg_bot_token", "") ?: ""
                                    val chatId = prefs.getString("tg_chat_id", "") ?: ""
                                    if (token.isNotBlank() && chatId.isNotBlank()) {
                                        MainScope().launch(Dispatchers.IO) {
                                            sendTelegramMessageSync(
                                                token, chatId,
                                                "⏰ Время на задание «${task.title}» истекло! Сумма удвоена: +$doubled ₽.",
                                                withMenuButton = true
                                            )
                                        }
                                    }
                                    task.copy(timerEndAt = 0L, chosenRewardRub = doubled, isCompleted = true)
                                } else {
                                    addedRub += baseReward
                                    showLoudNotification(
                                        context,
                                        task.id.hashCode(),
                                        "Время вышло: ${task.title}",
                                        "Прошло $mins мин. Начислено +$baseReward ₽"
                                    )
                                    val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
                                    if (isDaily) {
                                        task.copy(timerEndAt = 0L, lastCompletedAt = current)
                                    } else {
                                        task.copy(timerEndAt = 0L, isCompleted = true)
                                    }
                                }
                            } else task
                        }
                        saveAll(totalBalanceRub + addedRub, updated)
                    }
                }
            }

            var taskForAction by remember { mutableStateOf<TaskItem?>(null) }
            var taskForUndo by remember { mutableStateOf<TaskItem?>(null) }
            var taskForReportReview by remember { mutableStateOf<TaskItem?>(null) }
            var showServiceMenu by remember { mutableStateOf(false) }
            var showTelegramSettings by remember { mutableStateOf(false) }
            var pendingRetryReport by remember { mutableStateOf<Pair<Int, List<String>>?>(null) }

            fun skipTaskForToday(taskId: String) {
                val updatedSkipped = skippedTodayIds + taskId
                skippedTodayIds = updatedSkipped
                prefs.edit().putStringSet("skipped_$activeDayKey", updatedSkipped).apply()
            }

            val personalFilePicker = rememberLauncherForActivityResult(
                ActivityResultContracts.GetContent()
            ) { uri: Uri? ->
                if (uri != null) {
                    try {
                        val lines = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.readLines()
                            .orEmpty()
                        val imported = parseTasksFromLines(lines, isRemote = false)
                        if (imported.isNotEmpty()) {
                            clearAllTimerRepeats(context, prefs)
                            allTasks.filter { !it.isRemote && it.timerEndAt > 0L }.forEach { scheduleTaskTimerAlarm(context, it, 0, 0, 0L) }
                            val keptRemote = allTasks.filter { it.isRemote }
                            val merged = keptRemote + imported
                            saveAll(totalBalanceRub, merged)
                            todayTaskIds = getOrGenerateTodayTaskIds(prefs, activeDayKey, merged, isRemote = false, forceRefresh = true)
                            android.widget.Toast.makeText(
                                context, "Личные задачи обновлены: ${imported.size} шт.", android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            android.widget.Toast.makeText(
                                context, "Не найдено задач в нужном формате", android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(context, "Ошибка чтения файла", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val remoteFilePicker = rememberLauncherForActivityResult(
                ActivityResultContracts.GetContent()
            ) { uri: Uri? ->
                if (uri != null) {
                    try {
                        val lines = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.readLines()
                            .orEmpty()
                        val imported = parseTasksFromLines(lines, isRemote = true)
                        if (imported.isNotEmpty()) {
                            clearAllTimerRepeats(context, prefs)
                            allTasks.filter { it.isRemote && !it.isPinnedScheduledActive() && it.timerEndAt > 0L }
                                .forEach { scheduleTaskTimerAlarm(context, it, 0, 0, 0L) }
                            val keptPersonalAndPinned = allTasks.filter { !it.isRemote || it.isPinnedScheduledActive() }
                            val pinnedIds = keptPersonalAndPinned.filter { it.isPinnedScheduledActive() }.map { it.id }.toSet()
                            val merged = keptPersonalAndPinned + imported
                            saveAll(totalBalanceRub, merged)
                            todayRemoteTaskIds = getOrGenerateTodayTaskIds(prefs, activeDayKey, merged, isRemote = true, forceRefresh = true) + pinnedIds
                            android.widget.Toast.makeText(
                                context, "Дистанционные задачи обновлены: ${imported.size} шт.", android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            android.widget.Toast.makeText(
                                context, "Не найдено задач в нужном формате", android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(context, "Ошибка чтения файла", android.widget.Toast.LENGTH_SHORT).show()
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
                                    val allActiveIds = todayTaskIds + todayRemoteTaskIds
                                    val doneTitles = allTasks
                                        .filter { it.id in allActiveIds && it.id !in skippedTodayIds && it.isCompleted }
                                        .map { "${it.title} (+${it.effectiveReward} ₽)" }
                                    val earnedAmount = totalBalanceRub

                                    MainScope().launch {
                                        val res = sendTelegramPayoutReport(
                                            botToken = token,
                                            chatId = chatId,
                                            payoutDetails = details,
                                            totalRub = earnedAmount,
                                            completedTitles = doneTitles
                                        )
                                        if (res.isSuccess) {
                                            android.widget.Toast.makeText(
                                                context, "Отчёт отправлен в Telegram!", android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            pendingRetryReport = Pair(earnedAmount, doneTitles)
                                        }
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
                    Column {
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
                                                val prevPersonal = todayTaskIds
                                                val prevRemote = todayRemoteTaskIds
                                                clearAllTimerRepeats(context, prefs)
                                                val resetList = allTasks.filter { !it.isGolden }.map { task ->
                                                    if (task.isPinnedScheduledActive()) {
                                                        task
                                                    } else {
                                                        if (task.timerEndAt > 0L) scheduleTaskTimerAlarm(context, task, 0, 0, 0L)
                                                        task.copy(
                                                            isCompleted = false,
                                                            timerEndAt = 0L,
                                                            lastCompletedAt = 0L,
                                                            activeTimerMinutes = null,
                                                            chosenRewardRub = null,
                                                            scheduledTargetAt = 0L,
                                                            remotePhotoPath = null,
                                                            remoteLocationUrl = null
                                                        )
                                                    }
                                                }
                                                val pinnedIds = resetList.filter { it.isPinnedScheduledActive() }.map { it.id }.toSet()
                                                skippedTodayIds = emptySet()
                                                prefs.edit().remove("skipped_$activeDayKey").apply()
                                                saveAll(totalBalanceRub, resetList)
                                                todayTaskIds = getOrGenerateTodayTaskIds(
                                                    prefs, activeDayKey, resetList, isRemote = false, forceRefresh = true, excludeIds = prevPersonal
                                                )
                                                todayRemoteTaskIds = getOrGenerateTodayTaskIds(
                                                    prefs, activeDayKey, resetList, isRemote = true, forceRefresh = true, excludeIds = prevRemote
                                                ) + pinnedIds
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
                                            text = { Text("Загрузить мои задачи") },
                                            onClick = {
                                                showServiceMenu = false
                                                personalFilePicker.launch("text/*")
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Загрузить дистанционные задачи") },
                                            onClick = {
                                                showServiceMenu = false
                                                remoteFilePicker.launch("text/*")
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
                                text = { Text("Мои задания") }
                            )
                            val pendingReportsCount = allTasks.count {
                                (it.id in todayRemoteTaskIds || it.isPinnedScheduledActive()) && it.hasReportForReview
                            }
                            Tab(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                text = {
                                    Text(if (pendingReportsCount > 0) "Дистанционные ($pendingReportsCount 📩)" else "Дистанционные")
                                }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                val visibleTasks = remember(allTasks, selectedTab, todayTaskIds, todayRemoteTaskIds) {
                    if (selectedTab == 0) {
                        allTasks.filter { it.id in todayTaskIds }
                    } else {
                        allTasks.filter { it.id in todayRemoteTaskIds || it.isPinnedScheduledActive() }
                    }
                }

                val allTodayIds = todayTaskIds + todayRemoteTaskIds
                val activeForTodayClaim = allTasks.filter {
                    it.id in allTodayIds && it.id !in skippedTodayIds && !it.isPinnedScheduledActive()
                }
                val allCompleted = activeForTodayClaim.isNotEmpty() && activeForTodayClaim.all { task ->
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
                    items(visibleTasks, key = { it.id }) { task ->
                        val isDaily = task.group.equals(DAILY_GROUP_NAME, ignoreCase = true)
                        val isSkipped = task.id in skippedTodayIds

                        val timerRemainingMs = task.timerEndAt - nowMillis
                        val isTimerRunning = task.timerEndAt > 0L && timerRemainingMs > 0L

                        val cooldownRemainingMs = (task.lastCompletedAt + DAILY_COOLDOWN_MS) - nowMillis
                        val onCooldown = isDaily && task.lastCompletedAt > 0L && cooldownRemainingMs > 0L
                        val isDone = if (isDaily) onCooldown else task.isCompleted

                        val activeTimerText = when {
                            !task.remoteLocationUrl.isNullOrEmpty() && !isDone -> "📍 Гео"
                            !task.remotePhotoPath.isNullOrEmpty() && !isDone -> "📸 Фото"
                            task.isPinnedScheduledActive() && task.scheduledTargetAt > 0L -> {
                                val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(task.scheduledTargetAt))
                                "📅 $fmt"
                            }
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

                        val priceLabel = if (task.isChoiceTask && task.chosenRewardRub == null && !isDone && !isTimerRunning && !task.hasReportForReview) {
                            "по выбору"
                        } else {
                            "+${task.effectiveReward} ₽"
                        }

                        TaskCard(
                            title = task.title,
                            priceLabel = priceLabel,
                            isDone = isDone,
                            isSkipped = isSkipped,
                            isGolden = task.isGolden,
                            hasReportForReview = task.hasReportForReview,
                            isTimerRunning = isTimerRunning || task.isPinnedScheduledActive(),
                            onCooldown = onCooldown,
                            timerText = activeTimerText,
                            onClick = {
                                if (!isSkipped) {
                                    when {
                                        task.hasReportForReview -> taskForReportReview = task
                                        isDone || isTimerRunning || task.isPinnedScheduledActive() -> taskForUndo = task
                                        else -> taskForAction = task
                                    }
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
            val isGeo = task.expectsLocation()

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
                            val infoText = when {
                                task.isScheduledTimeTask -> "Назначьте дату и время (±5 мин.) • Награда: +${task.rewardRub} ₽ (при просрочке или отказе: +${task.rewardRub * 2} ₽)"
                                task.isRemote -> {
                                    val mins = singleTimer?.minutes ?: DEFAULT_REMOTE_MINUTES
                                    val rew = singleTimer?.rewardRub ?: task.rewardRub
                                    "Время спонсору: $mins мин. • Награда: +$rew ₽ (при просрочке или отказе: +${rew * 2} ₽)"
                                }
                                singleTimer != null -> "Таймер: ${singleTimer.minutes} мин. • Награда: +${singleTimer.rewardRub} ₽"
                                else -> "Награда: +${task.rewardRub} ₽"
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
                        if (task.isRemote && task.isScheduledTimeTask) {
                            Button(
                                onClick = {
                                    val token = prefs.getString("tg_bot_token", "") ?: ""
                                    val chatId = prefs.getString("tg_chat_id", "") ?: ""
                                    if (token.isBlank() || chatId.isBlank()) {
                                        android.widget.Toast.makeText(
                                            context, "Сначала укажите токен и Chat ID в Настройках Telegram", android.widget.Toast.LENGTH_LONG
                                        ).show()
                                        return@Button
                                    }
                                    val cal = Calendar.getInstance()
                                    DatePickerDialog(
                                        context,
                                        { _, year, month, dayOfMonth ->
                                            TimePickerDialog(
                                                context,
                                                { _, hourOfDay, minute ->
                                                    val chosenCal = Calendar.getInstance().apply {
                                                        set(year, month, dayOfMonth, hourOfDay, minute, 0)
                                                        set(Calendar.MILLISECOND, 0)
                                                    }
                                                    val targetMillis = chosenCal.timeInMillis
                                                    if (targetMillis <= System.currentTimeMillis()) {
                                                        android.widget.Toast.makeText(
                                                            context, "Выберите время в будущем", android.widget.Toast.LENGTH_SHORT
                                                        ).show()
                                                        return@TimePickerDialog
                                                    }
                                                    playSoundSignal(context, AppSound.TIMER_START)
                                                    val deadlineMillis = targetMillis + TOLERANCE_MS
                                                    val updated = allTasks.map {
                                                        if (it.id == task.id) {
                                                            it.copy(
                                                                scheduledTargetAt = targetMillis,
                                                                timerEndAt = deadlineMillis,
                                                                chosenRewardRub = task.rewardRub,
                                                                remotePhotoPath = null,
                                                                remoteLocationUrl = null
                                                            )
                                                        } else it
                                                    }
                                                    scheduleTaskTimerAlarm(context, task, 0, task.rewardRub, deadlineMillis)
                                                    saveAll(totalBalanceRub, updated)
                                                    taskForAction = null

                                                    val fmtStr = SimpleDateFormat("dd.MM.yyyy в HH:mm", Locale.getDefault()).format(Date(targetMillis))
                                                    val reportInstruction = if (isGeo) {
                                                        "📍 Пришлите вашу геопозицию (через скрепку → Геопозиция) в этот чат в окно ±5 минут от назначенного времени!"
                                                    } else {
                                                        "📸 Пришлите фотоотчёт в этот чат в окно ±5 минут от назначенного времени!"
                                                    }
                                                    MainScope().launch(Dispatchers.IO) {
                                                        val msg = buildString {
                                                            appendLine("📅 Запланированное задание для спонсора!")
                                                            appendLine()
                                                            appendLine("📌 Задание: ${task.title}")
                                                            if (task.description.isNotBlank()) {
                                                                appendLine("📝 Описание: ${task.description}")
                                                            }
                                                            appendLine("🕒 Время выполнения: $fmtStr (±5 мин.)")
                                                            appendLine("💰 Награда: ${task.rewardRub} ₽ (при просрочке или отказе: ${task.rewardRub * 2} ₽)")
                                                            appendLine()
                                                            append(reportInstruction)
                                                        }
                                                        sendTelegramMessageSync(token, chatId, msg, withMenuButton = true)
                                                    }
                                                },
                                                cal.get(Calendar.HOUR_OF_DAY),
                                                cal.get(Calendar.MINUTE),
                                                true
                                            ).show()
                                        },
                                        cal.get(Calendar.YEAR),
                                        cal.get(Calendar.MONTH),
                                        cal.get(Calendar.DAY_OF_MONTH)
                                    ).apply {
                                        datePicker.minDate = System.currentTimeMillis() - 1000L
                                    }.show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Выбрать дату и время")
                            }
                        } else if (task.isRemote) {
                            val optionsToShow = if (task.timerOptions.isNotEmpty()) {
                                task.timerOptions
                            } else {
                                listOf(TimerOption(DEFAULT_REMOTE_MINUTES, task.rewardRub))
                            }
                            optionsToShow.forEach { option ->
                                Button(
                                    onClick = {
                                        val token = prefs.getString("tg_bot_token", "") ?: ""
                                        val chatId = prefs.getString("tg_chat_id", "") ?: ""
                                        if (token.isBlank() || chatId.isBlank()) {
                                            android.widget.Toast.makeText(
                                                context, "Сначала укажите токен и Chat ID в Настройках Telegram", android.widget.Toast.LENGTH_LONG
                                            ).show()
                                            return@Button
                                        }
                                        playSoundSignal(context, AppSound.TIMER_START)
                                        val endAt = System.currentTimeMillis() + (option.minutes * 60_000L)
                                        val updated = allTasks.map {
                                            if (it.id == task.id) {
                                                it.copy(
                                                    activeTimerMinutes = option.minutes,
                                                    chosenRewardRub = option.rewardRub,
                                                    timerEndAt = endAt,
                                                    remotePhotoPath = null,
                                                    remoteLocationUrl = null
                                                )
                                            } else it
                                        }
                                        scheduleTaskTimerAlarm(context, task, option.minutes, option.rewardRub, endAt)
                                        saveAll(totalBalanceRub, updated)
                                        taskForAction = null

                                        val reportInstruction = if (isGeo) {
                                            "📍 Пришлите вашу геопозицию (через скрепку → Геопозиция) в этот чат до истечения времени!"
                                        } else {
                                            "📸 Пришлите фотоотчёт прямо в этот чат до истечения времени!"
                                        }
                                        MainScope().launch(Dispatchers.IO) {
                                            val msg = buildString {
                                                appendLine("🎯 Новое дистанционное задание для спонсора!")
                                                appendLine()
                                                appendLine("📌 Задание: ${task.title}")
                                                if (task.description.isNotBlank()) {
                                                    appendLine("📝 Описание: ${task.description}")
                                                }
                                                appendLine("⏳ Отведено времени: ${option.minutes} мин.")
                                                appendLine("💰 Награда: ${option.rewardRub} ₽ (при просрочке или отказе: ${option.rewardRub * 2} ₽)")
                                                appendLine()
                                                append(reportInstruction)
                                            }
                                            sendTelegramMessageSync(token, chatId, msg, withMenuButton = true)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (optionsToShow.size > 1) {
                                            "Отправить (${option.minutes} мин. — ${option.rewardRub} ₽)"
                                        } else {
                                            "Отправить спонсору (${option.minutes} мин.)"
                                        }
                                    )
                                }
                            }
                        } else if (task.isChoiceTask) {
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

        taskForReportReview?.let { task ->
            val baseReward = task.effectiveReward
            val doubledReward = baseReward * 2
            val hasGeo = !task.remoteLocationUrl.isNullOrEmpty()
            val photoBitmap = remember(task.remotePhotoPath) {
                try {
                    task.remotePhotoPath?.let { path ->
                        if (File(path).exists()) BitmapFactory.decodeFile(path) else null
                    }
                } catch (_: Exception) {
                    null
                }
            }

            AlertDialog(
                onDismissRequest = { taskForReportReview = null },
                title = { Text(if (hasGeo) "Геопозиция: ${task.title}" else "Фотоотчёт: ${task.title}") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (hasGeo) {
                            OutlinedButton(
                                onClick = { openMapUrl(context, task.remoteLocationUrl!!) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.LocationOn, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Открыть на Яндекс-Картах")
                            }
                        } else if (photoBitmap != null) {
                            Image(
                                bitmap = photoBitmap.asImageBitmap(),
                                contentDescription = "Фотоотчёт спонсора",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Text("Отчёт получен, но предпросмотр недоступен.")
                        }
                        Text(
                            text = "Если одобрить — начислится +$baseReward ₽.\nЕсли не одобрить — начислится двойная сумма +$doubledReward ₽.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                confirmButton = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                val updated = allTasks.map {
                                    if (it.id == task.id) {
                                        it.copy(
                                            isCompleted = true,
                                            chosenRewardRub = baseReward,
                                            scheduledTargetAt = 0L,
                                            remotePhotoPath = null,
                                            remoteLocationUrl = null
                                        )
                                    } else it
                                }
                                saveAll(totalBalanceRub + baseReward, updated)
                                taskForReportReview = null

                                val token = prefs.getString("tg_bot_token", "") ?: ""
                                val chatId = prefs.getString("tg_chat_id", "") ?: ""
                                if (token.isNotBlank() && chatId.isNotBlank()) {
                                    MainScope().launch(Dispatchers.IO) {
                                        sendTelegramMessageSync(
                                            token, chatId,
                                            "✅ Отчёт по заданию «${task.title}» одобрен! Зачислено +$baseReward ₽.",
                                            withMenuButton = true
                                        )
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Одобрить (+$baseReward ₽)")
                        }

                        Button(
                            onClick = {
                                val updated = allTasks.map {
                                    if (it.id == task.id) {
                                        it.copy(
                                            isCompleted = true,
                                            chosenRewardRub = doubledReward,
                                            scheduledTargetAt = 0L,
                                            remotePhotoPath = null,
                                            remoteLocationUrl = null
                                        )
                                    } else it
                                }
                                saveAll(totalBalanceRub + doubledReward, updated)
                                taskForReportReview = null

                                val token = prefs.getString("tg_bot_token", "") ?: ""
                                val chatId = prefs.getString("tg_chat_id", "") ?: ""
                                if (token.isNotBlank() && chatId.isNotBlank()) {
                                    MainScope().launch(Dispatchers.IO) {
                                        sendTelegramMessageSync(
                                            token, chatId,
                                            "❌ Отчёт по заданию «${task.title}» не одобрен! Сумма удвоена: +$doubledReward ₽.",
                                            withMenuButton = true
                                        )
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Не одобрить (+$doubledReward ₽)")
                        }

                        TextButton(
                            onClick = { taskForReportReview = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Посмотреть позже")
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
                            task.isPinnedScheduledActive() -> "Запланированное задание закреплено до назначенного времени. Отменить его и снять с экрана?"
                            isTimerRunning && task.isRemote -> "Спонсор ещё выполняет задание. Остановить таймер и вернуть карточку в активные?"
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
                                            remoteLocationUrl = null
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
                                                chosenRewardRub = null,
                                                scheduledTargetAt = 0L,
                                                remotePhotoPath = null,
                                                remoteLocationUrl = null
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
                    Text("Проверьте, включён ли VPN и подключение к интернету, затем нажмите «Повторить отправку».")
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
                                android.widget.Toast.makeText(
                                    context, "Отчёт отправлен в Telegram!", android.widget.Toast.LENGTH_LONG
                                ).show()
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
}

@Composable
fun TaskCard(
    title: String,
    priceLabel: String,
    isDone: Boolean,
    isSkipped: Boolean,
    isGolden: Boolean,
    hasReportForReview: Boolean,
    isTimerRunning: Boolean,
    onCooldown: Boolean,
    timerText: String?,
    onClick: () -> Unit
) {
    val cardColor = when {
        isSkipped -> Color(0xFFE0E0E0)
        isDone -> Color(0xFFAEE571)
        hasReportForReview -> Color(0xFFFFECB3)
        isGolden -> Color(0xFFFFD54F)
        else -> Color(0xFFE1F5FE)
    }

    val contentColor = when {
        isSkipped -> Color(0xFF9E9E9E)
        else -> Color.Black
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
                fontWeight = if (isGolden || hasReportForReview) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (timerText != null && (isTimerRunning || onCooldown || hasReportForReview)) {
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
                    color = when {
                        isDone || isSkipped -> contentColor
                        isGolden -> Color(0xFF6D4C00)
                        else -> Color(0xFF0277BD)
                    }
                )
            }
        }
    }
}

data class IncomingTelegramBatch(
    val goldenTasks: List<TaskItem>,
    val downloadedPhotoPaths: List<String>,
    val locationUrls: List<String>
)

fun sendTelegramMessageSync(botToken: String, chatId: String, text: String, withMenuButton: Boolean = true): Boolean {
    return try {
        val url = buildTelegramApiUrl(botToken, "sendMessage")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        val body = JSONObject().apply {
            put("chat_id", chatId.trim())
            put("text", text)
            if (withMenuButton) {
                val btnRow = JSONArray().put(JSONObject().put("text", BTN_CREATE_GOLDEN))
                val keyboard = JSONArray().put(btnRow)
                put("reply_markup", JSONObject().apply {
                    put("keyboard", keyboard)
                    put("resize_keyboard", true)
                })
            }
        }.toString()
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        conn.disconnect()
        code in 200..299
    } catch (_: Exception) {
        false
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
            return@withContext Result.failure(Exception("Не указан токен или Chat ID"))
        }
        val tasksBlock = if (completedTitles.isNotEmpty()) {
            completedTitles.joinToString("\n") { "• $it" }
        } else {
            "• Все задания дня выполнены"
        }
        val resolvedPaymentInfo = payoutDetails.trim().replace("[SUM]", totalRub.toString())
        val messageText = buildString {
            appendLine("🎉 Задания дня выполнены!")
            appendLine()
            appendLine("💰 К выплате: $totalRub ₽")
            if (resolvedPaymentInfo.isNotBlank()) {
                if (resolvedPaymentInfo.startsWith("http://") || resolvedPaymentInfo.startsWith("https://")) {
                    appendLine("🔗 Ссылка для оплаты:")
                    appendLine(resolvedPaymentInfo)
                } else {
                    appendLine("💳 Куда перевести: $resolvedPaymentInfo")
                }
            }
            appendLine()
            appendLine("Выполнено сегодня:")
            append(tasksBlock)
        }
        val ok = sendTelegramMessageSync(botToken, chatId, messageText, withMenuButton = true)
        if (ok) Result.success(Unit) else Result.failure(Exception("Ошибка сети или API Telegram"))
    } catch (e: Exception) {
        Result.failure(e)
    }
}

fun downloadTelegramPhotoSync(context: Context, botToken: String, fileId: String): String? {
    return try {
        val infoUrl = buildTelegramApiUrl(botToken, "getFile?file_id=$fileId")
        val infoConn = (infoUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        if (infoConn.responseCode !in 200..299) {
            infoConn.disconnect()
            return null
        }
        val infoJson = JSONObject(infoConn.inputStream.bufferedReader(Charsets.UTF_8).readText())
        infoConn.disconnect()

        val filePath = infoJson.optJSONObject("result")?.optString("file_path", "") ?: ""
        if (filePath.isEmpty()) return null

        val fileUrl = buildTelegramFileUrl(botToken, filePath)
        val fileConn = (fileUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        if (fileConn.responseCode !in 200..299) {
            fileConn.disconnect()
            return null
        }

        val outFile = File(context.cacheDir, "remote_photo_${System.currentTimeMillis()}.jpg")
        fileConn.inputStream.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        }
        fileConn.disconnect()
        outFile.absolutePath
    } catch (_: Exception) {
        null
    }
}

suspend fun pollTelegramUpdates(
    context: Context,
    prefs: SharedPreferences,
    botToken: String,
    allowedChatId: String
): IncomingTelegramBatch = withContext(Dispatchers.IO) {
    val createdTasks = mutableListOf<TaskItem>()
    val downloadedPhotos = mutableListOf<String>()
    val locations = mutableListOf<String>()
    try {
        val lastOffset = prefs.getLong("tg_update_offset", 0L)
        val url = buildTelegramApiUrl(botToken, "getUpdates?offset=$lastOffset&timeout=1")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 5_000
        }
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            return@withContext IncomingTelegramBatch(emptyList(), emptyList(), emptyList())
        }
        val responseStr = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        conn.disconnect()

        val root = JSONObject(responseStr)
        if (!root.optBoolean("ok", false)) return@withContext IncomingTelegramBatch(emptyList(), emptyList(), emptyList())
        val results = root.optJSONArray("result") ?: return@withContext IncomingTelegramBatch(emptyList(), emptyList(), emptyList())
        var maxUpdateId = lastOffset - 1

        for (i in 0 until results.length()) {
            val upd = results.getJSONObject(i)
            val updId = upd.optLong("update_id", 0L)
            if (updId > maxUpdateId) maxUpdateId = updId

            val msg = upd.optJSONObject("message") ?: continue
            val chatObj = msg.optJSONObject("chat") ?: continue
            val incomingChatId = chatObj.optLong("id", 0L).toString()
            if (incomingChatId != allowedChatId.trim()) continue

            val locObj = msg.optJSONObject("location")
            if (locObj != null) {
                val lat = locObj.optDouble("latitude", Double.NaN)
                val lon = locObj.optDouble("longitude", Double.NaN)
                if (!lat.isNaN() && !lon.isNaN()) {
                    locations.add(buildYandexMapsUrl(lat, lon))
                }
                continue
            }

            val photoArray = msg.optJSONArray("photo")
            if (photoArray != null && photoArray.length() > 0) {
                val largestPhoto = photoArray.getJSONObject(photoArray.length() - 1)
                val fileId = largestPhoto.optString("file_id", "")
                if (fileId.isNotEmpty()) {
                    val savedPath = downloadTelegramPhotoSync(context, botToken, fileId)
                    if (savedPath != null) {
                        downloadedPhotos.add(savedPath)
                    }
                }
                continue
            }

            val text = msg.optString("text", "").trim()
            if (text.isEmpty()) continue

            if (text.contains("yandex.ru/maps", ignoreCase = true) || text.contains("yandex.com/maps", ignoreCase = true)) {
                val extractedUrl = text.split("\\s+".toRegex()).firstOrNull { it.startsWith("http") } ?: text
                locations.add(extractedUrl)
                continue
            }

            val step = prefs.getInt("tg_wizard_step", 0)

            if (text.contains("|")) {
                val parts = text.split("|")
                if (parts.size >= 3) {
                    val title = parts.getOrNull(0)?.trim().orEmpty()
                    val desc = parts.getOrNull(1)?.trim().orEmpty().let { if (it == "-") "" else it }
                    val reward = parts.getOrNull(2)?.trim()?.toIntOrNull() ?: 0
                    val fifthCol = parts.getOrNull(3)?.trim().let { if (it == "-") "" else it }
                    val options = parseTimerOptions(fifthCol, reward)
                    if (title.isNotEmpty() && (reward > 0 || options.isNotEmpty())) {
                        createdTasks.add(
                            TaskItem(
                                id = UUID.randomUUID().toString(),
                                group = GOLDEN_GROUP_NAME,
                                title = title,
                                description = desc,
                                rewardRub = reward,
                                timerOptions = options,
                                isGolden = true
                            )
                        )
                        prefs.edit().putInt("tg_wizard_step", 0).apply()
                        sendTelegramMessageSync(botToken, allowedChatId, "✨ Золотая карточка «$title» отправлена!")
                    } else {
                        sendTelegramMessageSync(botToken, allowedChatId, "Ошибка формата. Укажите сумму > 0 или тарифы вида 1-100,3-300.")
                    }
                }
                continue
            }

            if (text == "/start" || text == "/menu") {
                prefs.edit().putInt("tg_wizard_step", 0).apply()
                sendTelegramMessageSync(botToken, allowedChatId, "Бот готов! Нажмите кнопку ниже, чтобы создать Золотую карточку на день:")
                continue
            }

            if (text == BTN_CREATE_GOLDEN) {
                prefs.edit().putInt("tg_wizard_step", 1).apply()
                sendTelegramMessageSync(botToken, allowedChatId, "1/4. Введите название Золотой карточки:")
                continue
            }

            when (step) {
                1 -> {
                    prefs.edit().putString("tg_wiz_title", text).putInt("tg_wizard_step", 2).apply()
                    sendTelegramMessageSync(botToken, allowedChatId, "2/4. Введите описание (или отправьте «-», если без описания):")
                }
                2 -> {
                    val desc = if (text == "-") "" else text
                    prefs.edit().putString("tg_wiz_desc", desc).putInt("tg_wizard_step", 3).apply()
                    sendTelegramMessageSync(botToken, allowedChatId, "3/4. Введите сумму награды в рублях (или 0, если цена зависит от времени на следующем шаге):")
                }
                3 -> {
                    val reward = text.toIntOrNull()
                    if (reward == null || reward < 0) {
                        sendTelegramMessageSync(botToken, allowedChatId, "Введите число (например, 500 или 0):")
                    } else {
                        prefs.edit().putInt("tg_wiz_reward", reward).putInt("tg_wizard_step", 4).apply()
                        sendTelegramMessageSync(botToken, allowedChatId, "4/4. Введите таймер в минутах (например: 10), тарифы (например: 1-100,3-300) или «-», если без таймера:")
                    }
                }
                4 -> {
                    val title = prefs.getString("tg_wiz_title", "") ?: ""
                    val desc = prefs.getString("tg_wiz_desc", "") ?: ""
                    val reward = prefs.getInt("tg_wiz_reward", 0)
                    val fifthCol = if (text == "-") "" else text
                    val options = parseTimerOptions(fifthCol, reward)

                    if (reward <= 0 && options.isEmpty()) {
                        sendTelegramMessageSync(botToken, allowedChatId, "Сумма равна 0, поэтому нужно указать тарифы (например: 1-100,3-300). Попробуйте ещё раз:")
                    } else {
                        createdTasks.add(
                            TaskItem(
                                id = UUID.randomUUID().toString(),
                                group = GOLDEN_GROUP_NAME,
                                title = title,
                                description = desc,
                                rewardRub = reward,
                                timerOptions = options,
                                isGolden = true
                            )
                        )
                        prefs.edit().putInt("tg_wizard_step", 0).apply()
                        sendTelegramMessageSync(botToken, allowedChatId, "✨ Золотая карточка «$title» создана и отправлена в приложение!")
                    }
                }
            }
        }

        if (maxUpdateId >= lastOffset) {
            prefs.edit().putLong("tg_update_offset", maxUpdateId + 1).apply()
        }
    } catch (_: Exception) {
    }
    IncomingTelegramBatch(createdTasks, downloadedPhotos, locations)
}

@Composable
fun TelegramSettingsDialog(
    prefs: SharedPreferences,
    onDismiss: () -> Unit
) {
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
                    label = { Text("Ссылка для оплаты или карта/СБП") },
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
                                "Успешно! Кнопка «Создать Золотую карточку» отправлена в чат."
                            } else {
                                "Ошибка: проверьте VPN, токен и Chat ID."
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
                val cleanTok = token.trim()
                val cleanChat = chatId.trim()
                prefs.edit()
                    .putString("tg_bot_token", cleanTok)
                    .putString("tg_chat_id", cleanChat)
                    .putString("tg_payout_details", cardDetails.trim())
                    .apply()
                if (cleanTok.isNotBlank() && cleanChat.isNotBlank()) {
                    MainScope().launch(Dispatchers.IO) {
                        sendTelegramMessageSync(
                            cleanTok,
                            cleanChat,
                            "Связь с приложением настроена! Нажмите кнопку ниже, чтобы создать Золотую карточку на день:",
                            withMenuButton = true
                        )
                    }
                }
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
    isRemote: Boolean,
    forceRefresh: Boolean = false,
    excludeIds: Set<String> = emptySet()
): Set<String> {
    val suffix = if (isRemote) "remote" else "personal"
    val savedDate = prefs.getString("today_tasks_date_$suffix", "")
    val savedIds = prefs.getStringSet("today_tasks_ids_$suffix", null)
    if (!forceRefresh && savedDate == todayKey && !savedIds.isNullOrEmpty()) {
        return savedIds.toSet()
    }

    val pool = allTasks.filter { !it.isGolden && it.isRemote == isRemote }
    val grouped = pool.groupBy { it.group }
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
        .putString("today_tasks_date_$suffix", todayKey)
        .putStringSet("today_tasks_ids_$suffix", selectedSet)
        .apply()
    return selectedSet
}

fun parseTimerOptions(rawFifthCol: String?, defaultReward: Int): List<TimerOption> {
    val cleaned = rawFifthCol?.trim().orEmpty()
    if (cleaned.isEmpty() || cleaned.equals("время", ignoreCase = true)) return emptyList()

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

fun parseTasksFromLines(lines: List<String>, isRemote: Boolean = false): List<TaskItem> {
    return lines.mapNotNull { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) return@mapNotNull null
        val parts = line.split("|")
        if (parts.size < 4) return@mapNotNull null
        val reward = parts.getOrNull(3)?.trim()?.toIntOrNull() ?: 0
        val fifthRaw = parts.getOrNull(4)?.trim().orEmpty()
        val isScheduled = fifthRaw.equals("время", ignoreCase = true)
        val options = parseTimerOptions(fifthRaw, reward)
        if (reward <= 0 && options.isEmpty()) return@mapNotNull null

        TaskItem(
            id = UUID.randomUUID().toString(),
            group = parts.getOrNull(0)?.trim().orEmpty(),
            title = parts.getOrNull(1)?.trim().orEmpty(),
            description = parts.getOrNull(2)?.trim().orEmpty(),
            rewardRub = reward,
            timerOptions = options,
            isRemote = isRemote,
            isScheduledTimeTask = isScheduled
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
            put("isGolden", task.isGolden)
            put("isRemote", task.isRemote)
            put("isScheduledTimeTask", task.isScheduledTimeTask)
            put("scheduledTargetAt", task.scheduledTargetAt)
            put("remotePhotoPath", task.remotePhotoPath ?: "")
            put("remoteLocationUrl", task.remoteLocationUrl ?: "")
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
            val photoPath = obj.optString("remotePhotoPath", "")
            val locUrl = obj.optString("remoteLocationUrl", "")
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
                    lastCompletedAt = obj.optLong("lastCompletedAt", 0L),
                    isGolden = obj.optBoolean("isGolden", false),
                    isRemote = obj.optBoolean("isRemote", false),
                    isScheduledTimeTask = obj.optBoolean("isScheduledTimeTask", false),
                    scheduledTargetAt = obj.optLong("scheduledTargetAt", 0L),
                    remotePhotoPath = photoPath.ifEmpty { null },
                    remoteLocationUrl = locUrl.ifEmpty { null }
                )
            )
        }
        return list
    }

    val personalTasks = try {
        val lines = context.assets.open("tasks.txt").bufferedReader(Charsets.UTF_8).readLines()
        parseTasksFromLines(lines, isRemote = false)
    } catch (_: Exception) {
        emptyList()
    }

    val remoteTasks = try {
        val lines = context.assets.open("remote_tasks.txt").bufferedReader(Charsets.UTF_8).readLines()
        parseTasksFromLines(lines, isRemote = true)
    } catch (_: Exception) {
        emptyList()
    }

    val initialTasks = personalTasks + remoteTasks
    saveAllTasks(prefs, initialTasks)
    return initialTasks
}
