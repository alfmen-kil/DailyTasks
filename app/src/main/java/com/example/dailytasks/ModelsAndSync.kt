package com.example.dailytasks

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

const val REPORT_GROUP_NAME = "Отчётные"
const val GOLDEN_GROUP_NAME = "Золотая карточка"
const val MAX_DAILY_TASKS = 5
const val DEFAULT_REMOTE_MINUTES = 15
const val TOLERANCE_MS = 5 * 60 * 1000L
const val TIMER_CHANNEL_ID = "daily_tasks_timer_channel_v3"
const val CHAT_CHANNEL_ID = "daily_tasks_chat_channel_v1"
const val SYNC_SERVICE_CHANNEL_ID = "daily_tasks_sync_service_v1"
const val SYNC_SERVICE_NOTIFICATION_ID = 1001

enum class AppSound(val rawResName: String) {
    TIMER_START("timer_start"),
    TIMER_FINISH("timer_finish"),
    GET_MONEY("get_money"),
    CHAT_MESSAGE("chat_message")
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
    val dissatisfiedRewardRub: Int? = null,
    val timerOptions: List<TimerOption> = emptyList(),
    val activeTimerMinutes: Int? = null,
    val chosenRewardRub: Int? = null,
    val timerEndAt: Long = 0L,
    val isCompleted: Boolean = false,
    val isGolden: Boolean = false,
    val isRemote: Boolean = false,
    val isReportCard: Boolean = false,
    val isScheduledTimeTask: Boolean = false,
    val scheduledTargetAt: Long = 0L,
    val remoteSyncId: String? = null,
    val remotePhotoUrl: String? = null,
    val remoteLocationUrl: String? = null,
    val remoteCoordinatesText: String? = null,
    val isRemoteSeen: Boolean = false,
    val isRemoteUploading: Boolean = false
) {
    val isReportTask: Boolean
        get() = isReportCard ||
            group.trim().equals("Отчётные", ignoreCase = true) ||
            group.trim().equals("Отчетные", ignoreCase = true)

    val isSatisfactionTask: Boolean
        get() = dissatisfiedRewardRub != null && !isReportTask

    val isChoiceTask: Boolean
        get() = timerOptions.size > 1

    val isSponsorDeliverable: Boolean
        get() = isReportTask

    val effectiveReward: Int
        get() = chosenRewardRub ?: timerOptions.firstOrNull()?.rewardRub ?: rewardRub

    val hasReportForReview: Boolean
        get() = isReportTask && !isCompleted && (!remotePhotoUrl.isNullOrEmpty() || !remoteLocationUrl.isNullOrEmpty())

    val isWaitingForReport: Boolean
    get() = isReportTask && !isCompleted && !hasReportForReview && (timerEndAt > 0L || isRemoteUploading || !remoteSyncId.isNullOrBlank())

    fun expectsLocation(): Boolean {
        val text = "$group $title $description".lowercase(Locale.getDefault())
        return text.contains("геолокац") || text.contains("геопозиц") || text.contains("координат")
    }

    fun isPinnedScheduledActive(): Boolean {
        return isReportTask && isScheduledTimeTask && !isCompleted && (scheduledTargetAt > 0L || hasReportForReview)
    }
}

data class SyncRecord(
    val id: String,
    val itemType: String,
    val title: String,
    val description: String,
    val rewardRub: Int,
    val timerOptions: String,
    val expectsLocation: Boolean,
    val isScheduled: Boolean,
    val scheduledTargetAt: Long,
    val timerEndAt: Long,
    val status: String,
    val photoUrl: String,
    val locationUrl: String,
    val coordinatesText: String,
    val payoutDetails: String,
    val createdAt: Long
)

fun buildYandexMapsUrl(lat: Double, lon: Double): String {
    val latStr = String.format(Locale.US, "%.6f", lat)
    val lonStr = String.format(Locale.US, "%.6f", lon)
    return "https://yandex.ru/maps/?pt=$lonStr,$latStr&z=16&l=map"
}

fun parseCoordinatesList(rawCoords: String?, mapUrl: String?): List<Pair<Double, Double>> {
    val result = mutableListOf<Pair<Double, Double>>()

    if (!rawCoords.isNullOrBlank()) {
        val pairs = rawCoords.split(";")
        for (pair in pairs) {
            val parts = pair.split(",").map { it.trim().toDoubleOrNull() }
            val lat = parts.getOrNull(0)
            val lon = parts.getOrNull(1)
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                result.add(lat to lon)
            }
        }
    }

    if (result.isEmpty() && !mapUrl.isNullOrBlank()) {
        val ptMatch = Regex(
            "(?:pt=|ll=|point%5D=|point\\]=)(-?\\d+\\.\\d+)\\s*(?:,|%2C)\\s*(-?\\d+\\.\\d+)",
            RegexOption.IGNORE_CASE
        ).find(mapUrl)
        val lon = ptMatch?.groupValues?.getOrElse(1) { "" }?.toDoubleOrNull()
        val lat = ptMatch?.groupValues?.getOrElse(2) { "" }?.toDoubleOrNull()
        if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
            result.add(lat to lon)
        }
    }

    return result
}

@SuppressLint("MissingPermission")
suspend fun getVerifiedGpsCoordinates(context: Context): Result<Pair<String, String>> {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return Result.failure(Exception("Служба геолокации недоступна"))

    val isGpsOn = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
    val isNetOn = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    if (!isGpsOn && !isNetOn) {
        return Result.failure(Exception("Включите Геолокацию (GPS) в шторке телефона!"))
    }

    val activeProviders = buildList {
        if (isGpsOn) add(LocationManager.GPS_PROVIDER)
        if (isNetOn) add(LocationManager.NETWORK_PROVIDER)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) {
            add(LocationManager.FUSED_PROVIDER)
        }
    }

    val now = System.currentTimeMillis()
    var freshestCached: Location? = null
    for (p in activeProviders) {
        val loc = try { lm.getLastKnownLocation(p) } catch (_: Exception) { null }
        if (loc != null &&
            (loc.latitude != 0.0 || loc.longitude != 0.0) &&
            (now - loc.time) <= 60_000L &&
            (!loc.hasAccuracy() || loc.accuracy <= 80f)
        ) {
            if (freshestCached == null || loc.time > freshestCached.time) {
                freshestCached = loc
            }
        }
    }
    if (freshestCached != null) {
        val coordsDisplay = String.format(Locale.US, "%.6f, %.6f", freshestCached.latitude, freshestCached.longitude)
        return Result.success(Pair(coordsDisplay, buildYandexMapsUrl(freshestCached.latitude, freshestCached.longitude)))
    }

    var bestReceived: Location? = null
    val freshLocation = withTimeoutOrNull(12_000L) {
        suspendCancellableCoroutine<Location> { cont ->
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (location.latitude == 0.0 && location.longitude == 0.0) return
                    val currentBestAcc = bestReceived?.accuracy ?: Float.MAX_VALUE
                    val newAcc = if (location.hasAccuracy()) location.accuracy else 50f
                    if (bestReceived == null || newAcc < currentBestAcc) {
                        bestReceived = location
                    }
                    if (newAcc <= 80f) {
                        lm.removeUpdates(this)
                        if (cont.isActive) {
                            cont.resumeWith(Result.success(location))
                        }
                    }
                }
                override fun onProviderDisabled(provider: String) {}
                override fun onProviderEnabled(provider: String) {}
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }

            var subscribedAny = false
            for (p in activeProviders) {
                try {
                    lm.requestLocationUpdates(
                        p,
                        500L,
                        0f,
                        listener,
                        Looper.getMainLooper()
                    )
                    subscribedAny = true
                } catch (_: Exception) {
                }
            }

            if (!subscribedAny && cont.isActive) {
                cont.resumeWith(Result.failure(Exception("Не удалось запустить поиск геопозиции")))
            }

            cont.invokeOnCancellation {
                lm.removeUpdates(listener)
            }
        }
    }

    val finalLoc = freshLocation ?: bestReceived
    return when {
        finalLoc == null -> {
            Result.failure(Exception("Не удалось определить геопозицию. Включите Wi-Fi и GPS или подойдите к окну"))
        }
        finalLoc.hasAccuracy() && finalLoc.accuracy > 150f -> {
            Result.failure(Exception("Слишком слабый сигнал (погрешность ${finalLoc.accuracy.toInt()} м). Попробуйте ещё раз"))
        }
        else -> {
            val coordsDisplay = String.format(Locale.US, "%.6f, %.6f", finalLoc.latitude, finalLoc.longitude)
            Result.success(Pair(coordsDisplay, buildYandexMapsUrl(finalLoc.latitude, finalLoc.longitude)))
        }
    }
}

fun openMapUrl(context: Context, mapUrl: String, fallbackCoords: String? = null) {
    val cleanUrl = mapUrl.trim()
    val ptMatch = Regex(
        "(?:pt=|ll=|point%5D=|point\\]=)(-?\\d+\\.\\d+)\\s*(?:,|%2C)\\s*(-?\\d+\\.\\d+)",
        RegexOption.IGNORE_CASE
    ).find(cleanUrl)
    var lon = ptMatch?.groupValues?.getOrElse(1) { "" }
    var lat = ptMatch?.groupValues?.getOrElse(2) { "" }

    if ((lon.isNullOrEmpty() || lat.isNullOrEmpty()) && !fallbackCoords.isNullOrBlank()) {
        val parts = fallbackCoords.split(",").map { it.trim() }
        if (parts.size >= 2) {
            lat = parts[0]
            lon = parts[1]
        }
    }

    if (!lon.isNullOrEmpty() && !lat.isNullOrEmpty()) {
        val yandexAppLinks = listOf(
            "yandexmaps://maps.yandex.ru/?pt=$lon,$lat&z=16&l=map",
            "https://yandex.ru/maps/?pt=$lon,$lat&z=16&l=map",
            "geo:$lat,$lon?q=$lat,$lon"
        )
        for (link in yandexAppLinks) {
            try {
                val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse(link)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (!link.startsWith("geo:")) {
                        setPackage("ru.yandex.yandexmaps")
                    }
                }
                context.startActivity(appIntent)
                return
            } catch (_: Exception) {
            }
        }
    }

    try {
        val webFallback = if (!lon.isNullOrEmpty() && !lat.isNullOrEmpty()) {
            "https://yandex.ru/maps/?pt=$lon,$lat&z=16&l=map"
        } else {
            cleanUrl
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webFallback)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(webIntent)
    } catch (_: Exception) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Координаты", fallbackCoords ?: cleanUrl))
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

fun vibrateIfScreenOff(context: Context) {
    try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) {
            val pattern = longArrayOf(0, 350, 150, 350)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createWaveform(pattern, -1)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(pattern, -1)
                }
            }
        }
    } catch (_: Exception) {
    }
}

fun ensureTimerNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        if (manager.getNotificationChannel(TIMER_CHANNEL_ID) == null) {
            val timerChannel = NotificationChannel(
                TIMER_CHANNEL_ID,
                "Таймер и задания",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Уведомления о заданиях и таймерах"
                enableVibration(true)
                val customUri = Uri.parse("android.resource://${context.packageName}/raw/${AppSound.TIMER_FINISH.rawResName}")
                setSound(customUri, audioAttrs)
            }
            manager.createNotificationChannel(timerChannel)
        }

        if (manager.getNotificationChannel(CHAT_CHANNEL_ID) == null) {
            val chatChannel = NotificationChannel(
                CHAT_CHANNEL_ID,
                "Сообщения в чате",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Уведомления о новых сообщениях в чате"
                enableVibration(true)
                val chatUri = Uri.parse("android.resource://${context.packageName}/raw/${AppSound.CHAT_MESSAGE.rawResName}")
                setSound(chatUri, audioAttrs)
            }
            manager.createNotificationChannel(chatChannel)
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
        val pendingResult = goAsync()
        MainScope().launch(Dispatchers.IO) {
            try {
                val prefs = context.getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE)
                val allTasks = loadOrInitAllTasks(context, prefs)
                val target = allTasks.find { it.id == taskId } ?: return@launch

                if (target.timerEndAt > 0L && !target.isCompleted) {
                    val syncId = target.remoteSyncId
                    val sbUrl = prefs.getString("sb_url", "") ?: ""
                    val sbKey = prefs.getString("sb_key", "") ?: ""

                    if (!syncId.isNullOrBlank() && sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                        val serverRecords = supabaseFetchAllRecords(sbUrl, sbKey)
                        val serverRec = serverRecords.firstOrNull { it.id == syncId }
                        if (serverRec != null && serverRec.status == "gps_failed") {
                            val updated = allTasks.map {
                                if (it.id == target.id) {
                                    it.copy(
                                        timerEndAt = 0L,
                                        activeTimerMinutes = null,
                                        chosenRewardRub = null,
                                        scheduledTargetAt = 0L,
                                        remoteSyncId = null,
                                        remotePhotoUrl = null,
                                        remoteLocationUrl = null,
                                        remoteCoordinatesText = null,
                                        isRemoteSeen = false
                                    )
                                } else it
                            }
                            saveAllTasks(prefs, updated)
                            return@launch
                        }
                        if (serverRec != null && serverRec.status == "uploading") {
                            val updated = allTasks.map {
                                if (it.id == target.id) {
                                    it.copy(
                                        timerEndAt = 0L,
                                        isRemoteUploading = true
                                    )
                                } else it
                            }
                            saveAllTasks(prefs, updated)
                            return@launch
                        }
                        if (serverRec != null && (serverRec.status == "submitted" || serverRec.status == "approved")) {
                            val updated = allTasks.map {
                                if (it.id == target.id) {
                                    it.copy(
                                        timerEndAt = 0L,
                                        remotePhotoUrl = serverRec.photoUrl.ifBlank { it.remotePhotoUrl },
                                        remoteLocationUrl = serverRec.locationUrl.ifBlank { it.remoteLocationUrl },
                                        remoteCoordinatesText = serverRec.coordinatesText.ifBlank { it.remoteCoordinatesText }
                                    )
                                } else it
                            }
                            saveAllTasks(prefs, updated)
                            playSoundSignal(context, AppSound.CHAT_MESSAGE)
                            vibrateIfScreenOff(context)
                            return@launch
                        }
                    }

                    val baseReward = target.effectiveReward
                    val penaltyReward = target.dissatisfiedRewardRub ?: (baseReward * 2)
                    val finalReward = if (target.isSponsorDeliverable) penaltyReward else baseReward

                    val currentBalance = prefs.getInt("total_balance_rub", 0)

                    val updated = allTasks.map {
                        if (it.id == target.id) {
                            it.copy(
                                timerEndAt = 0L,
                                activeTimerMinutes = null,
                                chosenRewardRub = finalReward,
                                scheduledTargetAt = 0L,
                                isCompleted = true
                            )
                        } else it
                    }
                    prefs.edit().putInt("total_balance_rub", currentBalance + finalReward).apply()
                    saveAllTasks(prefs, updated)

                    playSoundSignal(context, AppSound.TIMER_FINISH)
                    vibrateIfScreenOff(context)
                    val notifTitle = if (target.isSponsorDeliverable) "Спонсор не уложился в срок: ${target.title}" else target.title
                    showTimerFinishedNotification(context, notifTitle, finalReward)

                    if (!syncId.isNullOrBlank() && sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                        supabasePatchRecord(
                            sbUrl, sbKey, syncId,
                            JSONObject().put("status", "expired").put("reward_rub", finalReward)
                        )
                    }
                }
            } finally {
                pendingResult.finish()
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

fun supabaseCleanUrl(rawUrl: String): String = rawUrl.trim().trimEnd('/')

fun supabaseTestConnection(rawUrl: String, rawKey: String): Result<Unit> {
    return try {
        val baseUrl = supabaseCleanUrl(rawUrl)
        val key = rawKey.trim()
        val url = URL("$baseUrl/rest/v1/sync_items?select=id&limit=1")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("apikey", key)
            setRequestProperty("Authorization", "Bearer $key")
        }
        val code = conn.responseCode
        val body = if (code in 200..299) {
            conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        } else {
            conn.errorStream?.bufferedReader(Charsets.UTF_8)?.readText() ?: "HTTP $code"
        }
        conn.disconnect()
        if (code in 200..299) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("Ошибка Supabase ($code): $body"))
        }
    } catch (e: Exception) {
        Result.failure(Exception(e.localizedMessage ?: "Нет соединения с Supabase"))
    }
}

fun supabaseInsertRecord(rawUrl: String, rawKey: String, record: SyncRecord): Boolean {
    return try {
        val baseUrl = supabaseCleanUrl(rawUrl)
        val key = rawKey.trim()
        val url = URL("$baseUrl/rest/v1/sync_items")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 10000
            doOutput = true
            setRequestProperty("apikey", key)
            setRequestProperty("Authorization", "Bearer $key")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Prefer", "return=minimal")
        }
        val payload = JSONObject().apply {
            put("id", record.id)
            put("item_type", record.itemType)
            put("title", record.title)
            put("description", record.description)
            put("reward_rub", record.rewardRub)
            put("timer_options", record.timerOptions)
            put("expects_location", record.expectsLocation)
            put("is_scheduled", record.isScheduled)
            put("scheduled_target_at", record.scheduledTargetAt)
            put("timer_end_at", record.timerEndAt)
            put("status", record.status)
            put("photo_url", record.photoUrl)
            put("location_url", record.locationUrl)
            put("coordinates_text", record.coordinatesText)
            put("payout_details", record.payoutDetails)
            put("created_at", record.createdAt)
        }
        conn.outputStream.use { os ->
            os.write(payload.toString().toByteArray(Charsets.UTF_8))
        }
        val code = conn.responseCode
        conn.disconnect()
        code in 200..299
    } catch (_: Exception) {
        false
    }
}

fun supabasePatchRecord(rawUrl: String, rawKey: String, recordId: String, updates: JSONObject): Boolean {
    return try {
        val baseUrl = supabaseCleanUrl(rawUrl)
        val key = rawKey.trim()
        val encodedId = URLEncoder.encode(recordId, "UTF-8")
        val itemUrl = URL("$baseUrl/rest/v1/sync_items?id=eq.$encodedId")

        val getConn = (itemUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("apikey", key)
            setRequestProperty("Authorization", "Bearer $key")
        }
        val getCode = getConn.responseCode
        if (getCode !in 200..299) {
            getConn.disconnect()
            return false
        }
        val currentBody = getConn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        getConn.disconnect()

        val arr = JSONArray(currentBody)
        if (arr.length() == 0) return false
        val mergedObj = arr.getJSONObject(0)

        val currentServerStatus = mergedObj.optString("status")
        if (updates.optString("timer_options") == "seen" && currentServerStatus != "active") {
            return true
        }
        if (updates.optString("status") == "expired" &&
            (currentServerStatus == "uploading" || currentServerStatus == "submitted" || currentServerStatus == "approved")
        ) {
            return true
        }

        val keys = updates.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            mergedObj.put(k, updates.get(k))
        }

        val putConn = (itemUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 10000
            readTimeout = 10000
            doOutput = true
            setRequestProperty("apikey", key)
            setRequestProperty("Authorization", "Bearer $key")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Prefer", "return=minimal")
        }
        putConn.outputStream.use { os ->
            os.write(mergedObj.toString().toByteArray(Charsets.UTF_8))
        }
        val putCode = putConn.responseCode
        putConn.disconnect()
        putCode in 200..299
    } catch (_: Exception) {
        false
    }
}

fun supabaseFetchAllRecords(rawUrl: String, rawKey: String): List<SyncRecord> {
    return try {
        val baseUrl = supabaseCleanUrl(rawUrl)
        val key = rawKey.trim()
        val url = URL("$baseUrl/rest/v1/sync_items?select=*&order=created_at.desc&limit=150")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("apikey", key)
            setRequestProperty("Authorization", "Bearer $key")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            return emptyList()
        }
        val text = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        conn.disconnect()
        val arr = JSONArray(text)
        val list = mutableListOf<SyncRecord>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(
                SyncRecord(
                    id = obj.optString("id"),
                    itemType = obj.optString("item_type"),
                    title = obj.optString("title"),
                    description = obj.optString("description", ""),
                    rewardRub = obj.optInt("reward_rub", 0),
                    timerOptions = obj.optString("timer_options", ""),
                    expectsLocation = obj.optBoolean("expects_location", false),
                    isScheduled = obj.optBoolean("is_scheduled", false),
                    scheduledTargetAt = obj.optLong("scheduled_target_at", 0L),
                    timerEndAt = obj.optLong("timer_end_at", 0L),
                    status = obj.optString("status", "pending"),
                    photoUrl = obj.optString("photo_url", ""),
                    locationUrl = obj.optString("location_url", ""),
                    coordinatesText = obj.optString("coordinates_text", ""),
                    payoutDetails = obj.optString("payout_details", ""),
                    createdAt = obj.optLong("created_at", 0L)
                )
            )
        }
        list.reversed()
    } catch (_: Exception) {
        emptyList()
    }
}

fun supabaseSyncBalance(rawUrl: String, rawKey: String, balanceRub: Int, dayKey: String) {
    if (rawUrl.isBlank() || rawKey.isBlank()) return
    val updates = JSONObject()
        .put("reward_rub", balanceRub)
        .put("title", dayKey)
        .put("created_at", System.currentTimeMillis())
    val patched = supabasePatchRecord(rawUrl, rawKey, "day_balance_state", updates)
    if (!patched) {
        supabaseInsertRecord(
            rawUrl,
            rawKey,
            SyncRecord(
                id = "day_balance_state",
                itemType = "balance",
                title = dayKey,
                description = "Баланс дня",
                rewardRub = balanceRub,
                timerOptions = "",
                expectsLocation = false,
                isScheduled = false,
                scheduledTargetAt = 0L,
                timerEndAt = 0L,
                status = "active",
                photoUrl = "",
                locationUrl = "",
                coordinatesText = "",
                payoutDetails = "",
                createdAt = System.currentTimeMillis()
            )
        )
    }
}

fun getBatteryLevelPercent(context: Context): Int {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 100
}

fun supabaseSyncChatRead(rawUrl: String, rawKey: String, isSponsor: Boolean, readTimestamp: Long) {
    if (rawUrl.isBlank() || rawKey.isBlank() || readTimestamp <= 0L) return
    val docId = if (isSponsor) "chat_read_sponsor" else "chat_read_client"
    val roleTitle = if (isSponsor) "Спонсор" else "Клиент"
    val updates = JSONObject()
        .put("title", roleTitle)
        .put("created_at", readTimestamp)
    val patched = supabasePatchRecord(rawUrl, rawKey, docId, updates)
    if (!patched) {
        supabaseInsertRecord(
            rawUrl,
            rawKey,
            SyncRecord(
                id = docId,
                itemType = "chat_read",
                title = roleTitle,
                description = "Время прочтения чата",
                rewardRub = 0,
                timerOptions = "",
                expectsLocation = false,
                isScheduled = false,
                scheduledTargetAt = 0L,
                timerEndAt = 0L,
                status = "read",
                photoUrl = "",
                locationUrl = "",
                coordinatesText = "",
                payoutDetails = "",
                createdAt = readTimestamp
            )
        )
    }
}

fun supabaseSyncPresence(rawUrl: String, rawKey: String, isSponsor: Boolean, telemetry: DeviceTelemetry) {
    if (rawUrl.isBlank() || rawKey.isBlank()) return
    val docId = if (isSponsor) "presence_sponsor" else "presence_client"
    val roleTitle = if (isSponsor) "Спонсор" else "Клиент"
    val now = System.currentTimeMillis()
    val jsonDesc = JSONObject().apply {
        put("bat", telemetry.batteryPercent)
        put("chg", telemetry.isCharging)
        put("scr", telemetry.screenState)
        put("scr_ts", telemetry.screenStateSince)
        put("snd", telemetry.ringerMode)
        put("net", telemetry.networkType)
        put("stp", telemetry.stepsToday)
    }.toString()

    val updates = JSONObject()
        .put("reward_rub", telemetry.batteryPercent)
        .put("title", roleTitle)
        .put("description", jsonDesc)
        .put("created_at", now)
    val patched = supabasePatchRecord(rawUrl, rawKey, docId, updates)
    if (!patched) {
        supabaseInsertRecord(
            rawUrl,
            rawKey,
            SyncRecord(
                id = docId,
                itemType = "presence",
                title = roleTitle,
                description = jsonDesc,
                rewardRub = telemetry.batteryPercent,
                timerOptions = "",
                expectsLocation = false,
                isScheduled = false,
                scheduledTargetAt = 0L,
                timerEndAt = 0L,
                status = "online",
                photoUrl = "",
                locationUrl = "",
                coordinatesText = "",
                payoutDetails = "",
                createdAt = now
            )
        )
    }
}


fun supabaseClearRemoteTasks(rawUrl: String, rawKey: String, keepSyncIds: Set<String> = emptySet()): Boolean {
    if (rawUrl.isBlank() || rawKey.isBlank()) return false
    return try {
        val baseUrl = supabaseCleanUrl(rawUrl)
        val key = rawKey.trim()
        val filter = if (keepSyncIds.isNotEmpty()) {
            val joined = keepSyncIds.joinToString(",")
            "item_type=eq.remote_task&id=not.in.($joined)"
        } else {
            "item_type=eq.remote_task"
        }
        val url = URL("$baseUrl/rest/v1/sync_items?$filter")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("apikey", key)
            setRequestProperty("Authorization", "Bearer $key")
        }
        val code = conn.responseCode
        conn.disconnect()
        code in 200..299
    } catch (_: Exception) {
        false
    }
}

fun supabaseUploadPhoto(context: Context, rawUrl: String, rawKey: String, imageUri: Uri): String? {
    return try {
        val bytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() } ?: return null
        val baseUrl = supabaseCleanUrl(rawUrl)
        val key = rawKey.trim()
        val fileName = "proof_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
        val uploadUrl = URL("$baseUrl/storage/v1/object/proofs/$fileName")
        val conn = (uploadUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("apikey", key)
            setRequestProperty("Authorization", "Bearer $key")
            setRequestProperty("Content-Type", "image/jpeg")
        }
        conn.outputStream.use { os ->
            os.write(bytes)
        }
        val code = conn.responseCode
        conn.disconnect()
        if (code in 200..299) {
            "$baseUrl/storage/v1/object/public/proofs/$fileName"
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }
}

class SyncForegroundService : Service(), android.hardware.SensorEventListener {
    private val serviceScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO
    )
    private var serviceJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var sensorManager: android.hardware.SensorManager? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "DailyTasks::SyncWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire()
        }

        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val newState = when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> "off"
                    Intent.ACTION_SCREEN_ON -> "locked"
                    Intent.ACTION_USER_PRESENT -> "unlocked"
                    else -> return
                }
                updateStoredScreenState(ctx, newState)
                val prefs = ctx.getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE)
                val sbUrl = prefs.getString("sb_url", "") ?: ""
                val sbKey = prefs.getString("sb_key", "") ?: ""
                val isSponsor = prefs.getBoolean("is_sponsor_role", false)
                if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                    serviceScope.launch {
                        val tel = collectDeviceTelemetry(ctx)
                        supabaseSyncPresence(sbUrl, sbKey, isSponsor, tel)
                    }
                }
            }
        }
        registerReceiver(screenReceiver, filter)

        try {
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as? android.hardware.SensorManager
            val stepSensor = sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_STEP_COUNTER)
            if (stepSensor != null) {
                sensorManager?.registerListener(this, stepSensor, android.hardware.SensorManager.SENSOR_DELAY_NORMAL)
            }
        } catch (_: Exception) {
        }
    }

    override fun onSensorChanged(event: android.hardware.SensorEvent?) {
        if (event?.sensor?.type == android.hardware.Sensor.TYPE_STEP_COUNTER) {
            val totalSinceBoot = event.values.firstOrNull()?.toInt() ?: return
            val prefs = getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE)
            val todayKey = getTodayDateKey()
            val savedDate = prefs.getString("steps_date_key", "")
            var baseline = prefs.getInt("steps_boot_baseline", -1)
            if (savedDate != todayKey || baseline < 0 || totalSinceBoot < baseline) {
                baseline = totalSinceBoot
                prefs.edit()
                    .putString("steps_date_key", todayKey)
                    .putInt("steps_boot_baseline", baseline)
                    .putInt("steps_today_count", 0)
                    .apply()
            } else {
                val stepsToday = (totalSinceBoot - baseline).coerceAtLeast(0)
                prefs.edit().putInt("steps_today_count", stepsToday).apply()
            }
        }
    }

    override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}


    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNotification()
        if (wakeLock?.isHeld != true) {
            wakeLock?.acquire()
        }
        if (serviceJob?.isActive != true) {
            startPollingLoop()
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val restartIntent = Intent(applicationContext, SyncForegroundService::class.java)
        val pendingIntent = PendingIntent.getService(
            applicationContext,
            1002,
            restartIntent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + 3000L,
            pendingIntent
        )
        super.onTaskRemoved(rootIntent)
    }

    private fun startForegroundNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (manager.getNotificationChannel(SYNC_SERVICE_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    SYNC_SERVICE_CHANNEL_ID,
                    "Фоновая синхронизация",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Поддержание связи для получения сообщений и заданий в фоне"
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, SYNC_SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("DailyTasks")
            .setContentText("Синхронизация активна")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingOpen)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                SYNC_SERVICE_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(SYNC_SERVICE_NOTIFICATION_ID, notification)
        }
    }

    private fun startPollingLoop() {
        val prefs = getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE)
        serviceJob = serviceScope.launch {
            var heartbeatCounter = 0
            while (true) {
                val sbUrl = prefs.getString("sb_url", "") ?: ""
                val sbKey = prefs.getString("sb_key", "") ?: ""
                val isSponsor = prefs.getBoolean("is_sponsor_role", false)

                if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                    if (heartbeatCounter % 2 == 0) {
                        val tel = collectDeviceTelemetry(this@SyncForegroundService)
                        supabaseSyncPresence(sbUrl, sbKey, isSponsor, tel)
                    }
                    heartbeatCounter++

                    val records = supabaseFetchAllRecords(sbUrl, sbKey)
                    if (records.isNotEmpty()) {
                        if (!isSponsor) {
                            val failedGpsIds = records
                                .filter { it.itemType == "remote_task" && it.status == "gps_failed" }
                                .map { it.id }
                                .toSet()
                            if (failedGpsIds.isNotEmpty()) {
                                val localTasks = loadOrInitAllTasks(this@SyncForegroundService, prefs)
                                var resetChanged = false
                                val updatedLocal = localTasks.map { task ->
                                    if (task.remoteSyncId in failedGpsIds && !task.isCompleted) {
                                        resetChanged = true
                                        scheduleTaskTimerAlarm(this@SyncForegroundService, task, 0, 0, 0L)
                                        task.copy(
                                            timerEndAt = 0L,
                                            activeTimerMinutes = null,
                                            chosenRewardRub = null,
                                            scheduledTargetAt = 0L,
                                            remoteSyncId = null,
                                            remotePhotoUrl = null,
                                            remoteLocationUrl = null,
                                            remoteCoordinatesText = null,
                                            isRemoteSeen = false
                                        )
                                    } else task
                                }
                                if (resetChanged) {
                                    saveAllTasks(prefs, updatedLocal)
                                }
                            }

                            val submittedRecs = records.filter { it.itemType == "remote_task" && it.status == "submitted" }
                            if (submittedRecs.isNotEmpty()) {
                                val localTasks = loadOrInitAllTasks(this@SyncForegroundService, prefs)
                                var localChanged = false
                                val updatedLocal = localTasks.map { task ->
                                    val match = submittedRecs.firstOrNull {
                                        it.id == task.remoteSyncId && !task.isCompleted && !task.hasReportForReview
                                    }
                                    if (match != null) {
                                        localChanged = true
                                        scheduleTaskTimerAlarm(this@SyncForegroundService, task, 0, 0, 0L)
                                        task.copy(
                                            timerEndAt = 0L,
                                            remotePhotoUrl = match.photoUrl.ifBlank { null },
                                            remoteLocationUrl = match.locationUrl.ifBlank { null },
                                            remoteCoordinatesText = match.coordinatesText.ifBlank { null }
                                        )
                                    } else task
                                }
                                if (localChanged) {
                                    saveAllTasks(prefs, updatedLocal)
                                }
                            }
                        }

                        val currentEventKeys = records.map { "${it.id}:${it.status}" }.toSet()
                        val savedKnown = prefs.getStringSet("known_sync_event_keys_v2", null)
                        if (savedKnown == null) {
                            prefs.edit().putStringSet("known_sync_event_keys_v2", currentEventKeys).apply()
                        } else {
                            val newRecords = records.filter { "${it.id}:${it.status}" !in savedKnown }
                            if (newRecords.isNotEmpty()) {
                                prefs.edit().putStringSet("known_sync_event_keys_v2", currentEventKeys).apply()
                                val myRoleName = if (isSponsor) "Спонсор" else "Клиент"
                                val hasNewIncomingChat = newRecords.any { it.itemType == "chat" && it.title != myRoleName }
                                val hasNewSponsorEvent = isSponsor && newRecords.any {
                                    (it.itemType == "remote_task" && it.status == "active") ||
                                        (it.itemType == "payout" && it.status == "pending")
                                }
                                val hasNewClientEvent = !isSponsor && newRecords.any {
                                    (it.itemType == "golden" && it.status == "pending") ||
                                        (it.itemType == "remote_task" && it.status == "submitted")
                                }

                                if (hasNewIncomingChat || hasNewSponsorEvent || hasNewClientEvent) {
                                    val isSubmittedReport = !isSponsor && newRecords.any {
                                        it.itemType == "remote_task" && it.status == "submitted"
                                    }
                                    val useChatSound = hasNewIncomingChat || isSubmittedReport
                                    val soundToPlay = if (useChatSound) AppSound.CHAT_MESSAGE else AppSound.TIMER_FINISH
                                    val channelToUse = if (useChatSound) CHAT_CHANNEL_ID else TIMER_CHANNEL_ID

                                    playSoundSignal(this@SyncForegroundService, soundToPlay)
                                    vibrateIfScreenOff(this@SyncForegroundService)
                                    val pushTitle = when {
                                        hasNewIncomingChat -> "Новое сообщение в чате"
                                        isSponsor -> "Новое задание от Клиента"
                                        else -> "Новое событие от Спонсора"
                                    }
                                    val pushBody = newRecords.lastOrNull()?.title ?: "Откройте приложение"
                                    ensureTimerNotificationChannel(this@SyncForegroundService)
                                    val openIntent = Intent(this@SyncForegroundService, MainActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    }
                                    val pendingOpen = PendingIntent.getActivity(
                                        this@SyncForegroundService,
                                        System.currentTimeMillis().toInt(),
                                        openIntent,
                                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                                    )
                                    val customUri = Uri.parse("android.resource://${packageName}/raw/${soundToPlay.rawResName}")
                                    val notification = NotificationCompat.Builder(this@SyncForegroundService, channelToUse)
                                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                                        .setContentTitle(pushTitle)
                                        .setContentText(pushBody)
                                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                                        .setAutoCancel(true)
                                        .setSound(customUri)
                                        .setContentIntent(pendingOpen)
                                        .build()
                                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                                    manager.notify(System.currentTimeMillis().toInt(), notification)
                                }
                            }
                        }
                    }
                }
                delay(10000L)
            }
        }
    }

    override fun onDestroy() {
        serviceJob?.cancel()
        try {
            screenReceiver?.let { unregisterReceiver(it) }
            sensorManager?.unregisterListener(this)
        } catch (_: Exception) {
        }
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
        super.onDestroy()
    }
}

fun startSyncForegroundService(context: Context) {
    val intent = Intent(context, SyncForegroundService::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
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

    val reportGroupTasks = regularTasks.filter {
        it.isReportCard || it.group.equals(REPORT_GROUP_NAME, ignoreCase = true)
    }
    val otherGroupTasks = regularTasks.filter {
        !it.isReportCard && !it.group.equals(REPORT_GROUP_NAME, ignoreCase = true)
    }

    val chosenIds = mutableSetOf<String>()
    chosenIds.addAll(goldenIds)
    chosenIds.addAll(reportGroupTasks.map { it.id })

    val groupedOther = otherGroupTasks.groupBy { it.group }
    val poolFromOtherGroups = mutableListOf<TaskItem>()
    for ((_, groupItems) in groupedOther) {
        val candidates = groupItems.filter { it.id !in excludeIds }.ifEmpty { groupItems }
        candidates.randomOrNull()?.let { poolFromOtherGroups.add(it) }
    }

    val remainingSlots = if (isRemote) {
        MAX_DAILY_TASKS
    } else {
        (MAX_DAILY_TASKS - chosenIds.size).coerceAtLeast(0)
    }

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
        if (parts.size < 4) continue

        val group = parts.getOrElse(0) { "" }.ifEmpty { "Общие" }
        val title = parts.getOrElse(1) { "" }.ifEmpty { "Задание ${index + 1}" }
        val description = parts.getOrElse(2) { "" }
        val fourthCol = parts.getOrElse(3) { "" }
        val fifthCol = parts.getOrNull(4) ?: ""

        val isReportGroup = group.equals("Отчётные", ignoreCase = true) ||
            group.equals("Отчетные", ignoreCase = true)
        val isScheduledTime = fifthCol.equals("время", ignoreCase = true)
        val isExplicitTimer = fifthCol.equals("таймер", ignoreCase = true)
        val timersFromFifth = parseTimerOptions(fifthCol)
        val customMinutes = if (timersFromFifth.isEmpty()) fifthCol.filter { it.isDigit() }.toIntOrNull() else null

        val dashTokens = fourthCol.split("-").map { it.trim() }
        val isSingleDashPair = !fourthCol.contains(",") &&
            dashTokens.size == 2 &&
            dashTokens[0].toIntOrNull() != null &&
            dashTokens[1].toIntOrNull() != null

        val rewardRub: Int
        val dissatisfiedRewardRub: Int?
        val timerOptions: List<TimerOption>

        if (timersFromFifth.isNotEmpty()) {
            timerOptions = timersFromFifth
            rewardRub = timersFromFifth.first().rewardRub
            dissatisfiedRewardRub = null
        } else if (isExplicitTimer) {
            val parsedTimers = parseTimerOptions(fourthCol)
            timerOptions = parsedTimers
            rewardRub = parsedTimers.firstOrNull()?.rewardRub ?: (fourthCol.filter { it.isDigit() }.toIntOrNull() ?: 100)
            dissatisfiedRewardRub = null
        } else if (isSingleDashPair) {
            rewardRub = dashTokens[0].toInt()
            dissatisfiedRewardRub = dashTokens[1].toInt()
            timerOptions = when {
                isScheduledTime -> emptyList()
                customMinutes != null && customMinutes > 0 -> listOf(TimerOption(customMinutes, rewardRub))
                else -> emptyList()
            }
        } else {
            val directReward = fourthCol.filter { it.isDigit() }.toIntOrNull() ?: 100
            rewardRub = directReward
            dissatisfiedRewardRub = null
            timerOptions = when {
                isScheduledTime -> emptyList()
                customMinutes != null && customMinutes > 0 -> listOf(TimerOption(customMinutes, directReward))
                else -> emptyList()
            }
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
                dissatisfiedRewardRub = dissatisfiedRewardRub,
                timerOptions = timerOptions,
                isRemote = isRemote,
                isReportCard = isReportGroup,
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
            put("dissatisfiedRewardRub", t.dissatisfiedRewardRub ?: JSONObject.NULL)
            put("timerOptions", timersArr)
            put("activeTimerMinutes", t.activeTimerMinutes ?: JSONObject.NULL)
            put("chosenRewardRub", t.chosenRewardRub ?: JSONObject.NULL)
            put("timerEndAt", t.timerEndAt)
            put("isCompleted", t.isCompleted)
            put("isGolden", t.isGolden)
            put("isRemote", t.isRemote)
            put("isReportCard", t.isReportCard)
            put("isScheduledTimeTask", t.isScheduledTimeTask)
            put("scheduledTargetAt", t.scheduledTargetAt)
            put("remoteSyncId", t.remoteSyncId ?: JSONObject.NULL)
            put("remotePhotoUrl", t.remotePhotoUrl ?: JSONObject.NULL)
            put("remoteLocationUrl", t.remoteLocationUrl ?: JSONObject.NULL)
            put("remoteCoordinatesText", t.remoteCoordinatesText ?: JSONObject.NULL)
            put("isRemoteSeen", t.isRemoteSeen)
            put("isRemoteUploading", t.isRemoteUploading)
        })
    }
    prefs.edit().putString("all_tasks_json_v5", arr.toString()).apply()
}

fun loadOrInitAllTasks(context: Context, prefs: SharedPreferences): List<TaskItem> {
    val savedJson = prefs.getString("all_tasks_json_v5", null)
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
                        dissatisfiedRewardRub = if (obj.isNull("dissatisfiedRewardRub")) null else obj.optInt("dissatisfiedRewardRub"),
                        timerOptions = timers,
                        activeTimerMinutes = if (obj.isNull("activeTimerMinutes")) null else obj.optInt("activeTimerMinutes"),
                        chosenRewardRub = if (obj.isNull("chosenRewardRub")) null else obj.optInt("chosenRewardRub"),
                        timerEndAt = obj.optLong("timerEndAt", 0L),
                        isCompleted = obj.optBoolean("isCompleted", false),
                        isGolden = obj.optBoolean("isGolden", false),
                        isRemote = obj.optBoolean("isRemote", false),
                        isReportCard = obj.optBoolean("isReportCard", false),
                        isScheduledTimeTask = obj.optBoolean("isScheduledTimeTask", false),
                        scheduledTargetAt = obj.optLong("scheduledTargetAt", 0L),
                        remoteSyncId = if (obj.isNull("remoteSyncId")) null else obj.optString("remoteSyncId"),
                        remotePhotoUrl = if (obj.isNull("remotePhotoUrl")) null else obj.optString("remotePhotoUrl"),
                        remoteLocationUrl = if (obj.isNull("remoteLocationUrl")) null else obj.optString("remoteLocationUrl"),
                        remoteCoordinatesText = if (obj.isNull("remoteCoordinatesText")) null else obj.optString("remoteCoordinatesText"),
                        isRemoteSeen = obj.optBoolean("isRemoteSeen", false),
                        isRemoteUploading = obj.optBoolean("isRemoteUploading", false)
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

data class DeviceTelemetry(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val screenState: String = "unlocked",
    val screenStateSince: Long = 0L,
    val ringerMode: String = "normal",
    val networkType: String = "unknown",
    val stepsToday: Int = -1
)

fun updateStoredScreenState(context: Context, newState: String) {
    val prefs = context.getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE)
    val prevState = prefs.getString("telemetry_screen_state", "")
    if (prevState != newState) {
        prefs.edit()
            .putString("telemetry_screen_state", newState)
            .putLong("telemetry_screen_since", System.currentTimeMillis())
            .apply()
    }
}

fun collectDeviceTelemetry(context: Context): DeviceTelemetry {
    val prefs = context.getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE)

    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val battery = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 100
    val batteryIntent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    val isCharging = plugged != 0

    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
    val isInteractive = pm?.isInteractive ?: true
    val isLocked = km?.isKeyguardLocked ?: false

    val actualScreenState = when {
        !isInteractive -> "off"
        isLocked -> "locked"
        else -> "unlocked"
    }
    val savedState = prefs.getString("telemetry_screen_state", "")
    var savedSince = prefs.getLong("telemetry_screen_since", 0L)
    if (savedState != actualScreenState || savedSince <= 0L) {
        savedSince = System.currentTimeMillis()
        prefs.edit()
            .putString("telemetry_screen_state", actualScreenState)
            .putLong("telemetry_screen_since", savedSince)
            .apply()
    }

    val am = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
    val ringerMode = when (am?.ringerMode) {
        android.media.AudioManager.RINGER_MODE_SILENT -> "silent"
        android.media.AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
        else -> "normal"
    }

    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
    val networkType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        when {
            caps == null -> "none"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            else -> "other"
        }
    } else {
        "other"
    }

    val todayKey = getTodayDateKey()
    val savedStepsDate = prefs.getString("steps_date_key", "")
    val stepsToday = if (savedStepsDate == todayKey) prefs.getInt("steps_today_count", -1) else -1

    return DeviceTelemetry(
        batteryPercent = battery,
        isCharging = isCharging,
        screenState = actualScreenState,
        screenStateSince = savedSince,
        ringerMode = ringerMode,
        networkType = networkType,
        stepsToday = stepsToday
    )
}

fun parseTelemetryFromJson(rawDesc: String): DeviceTelemetry? {
    if (!rawDesc.trim().startsWith("{")) return null
    return try {
        val obj = JSONObject(rawDesc)
        DeviceTelemetry(
            batteryPercent = obj.optInt("bat", 100),
            isCharging = obj.optBoolean("chg", false),
            screenState = obj.optString("scr", "unlocked"),
            screenStateSince = obj.optLong("scr_ts", 0L),
            ringerMode = obj.optString("snd", "normal"),
            networkType = obj.optString("net", "unknown"),
            stepsToday = obj.optInt("stp", -1)
        )
    } catch (_: Exception) {
        null
    }
}

fun formatDurationShort(durationMs: Long): String {
    val totalMins = (durationMs.coerceAtLeast(0L)) / 60_000L
    val hours = totalMins / 60L
    val mins = totalMins % 60L
    return when {
        totalMins < 1L -> "< 1 мин."
        hours == 0L -> "$mins мин."
        mins == 0L -> "$hours ч."
        else -> "$hours ч. $mins мин."
    }
}

