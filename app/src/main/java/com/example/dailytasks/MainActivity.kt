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
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.util.UUID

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

fun TaskItem.expectsLocation(): Boolean {
    return isRemote && description.contains("геопозиц", ignoreCase = true)
}

fun TaskItem.isPinnedScheduledActive(): Boolean {
    return isRemote && isScheduledTimeTask && scheduledTargetAt > 0L && !isCompleted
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
