package com.example.dailytasks

import android.Manifest
import android.annotation.SuppressLint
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
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.view.WindowManager
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.util.Base64
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import java.io.ByteArrayOutputStream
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.MapTileIndex
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures

const val REPORT_GROUP_NAME = "Отчётные"
const val GOLDEN_GROUP_NAME = "Золотая карточка"
const val MAX_DAILY_TASKS = 5
const val DEFAULT_REMOTE_MINUTES = 15
const val TOLERANCE_MS = 5 * 60 * 1000L
const val TIMER_CHANNEL_ID = "daily_tasks_timer_channel_v3"
const val CHAT_CHANNEL_ID = "daily_tasks_chat_channel_v1"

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
    val isRemoteSeen: Boolean = false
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
    get() = isReportTask && !isCompleted && !hasReportForReview && (timerEndAt > 0L || !remoteSyncId.isNullOrBlank())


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

    // 1. Парсим текст координат (поддерживает и одну точку, и трек через ";")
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

    // 2. Если в тексте пусто — вытаскиваем точку из ссылки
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

@Composable
fun EmbeddedOsmMap(points: List<Pair<Double, Double>>, modifier: Modifier = Modifier) {
    val context = LocalContext.current

    // Инициализация osmdroid и очистка старого кэша от заглушек
    androidx.compose.runtime.remember {
        val osmConfig = Configuration.getInstance()
        osmConfig.load(context, context.getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE))
        osmConfig.userAgentValue = "DailyTasksTracker/1.0 (Android)"
        val basePath = File(context.cacheDir, "osmdroid").apply { mkdirs() }
        val tileCache = File(basePath, "tiles").apply { mkdirs() }
        tileCache.deleteRecursively()
        tileCache.mkdirs()
        osmConfig.osmdroidBasePath = basePath
        osmConfig.osmdroidTileCache = tileCache
        true
    }

    // Бесплатный сервер Esri World Street Map (не требует API-ключей и не даёт 403)
    // Внимание: у Esri порядок координат в URL — {z}/{y}/{x} (сначала Y, потом X!)
    val esriStreetSource = androidx.compose.runtime.remember {
        object : org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase(
            "EsriWorldStreetMap",
            0,
            19,
            256,
            ".jpg",
            arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/")
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val z = org.osmdroid.util.MapTileIndex.getZoom(pMapTileIndex)
                val x = org.osmdroid.util.MapTileIndex.getX(pMapTileIndex)
                val y = org.osmdroid.util.MapTileIndex.getY(pMapTileIndex)
                return "$baseUrl$z/$y/$x"
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(12.dp)),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(esriStreetSource)
                    setMultiTouchControls(true)
                    setUseDataConnection(true)
                    controller.setZoom(16.0)
                    onResume()
                }
            },
            update = { mapView ->
                mapView.onResume()
                mapView.overlays.clear()
                val geoPoints = points.map { GeoPoint(it.first, it.second) }
                if (geoPoints.isNotEmpty()) {
                    if (geoPoints.size > 1) {
                        val line = Polyline().apply {
                            setPoints(geoPoints)
                            outlinePaint.color = android.graphics.Color.RED
                            outlinePaint.strokeWidth = 8f
                        }
                        mapView.overlays.add(line)

                        val startMarker = Marker(mapView).apply {
                            position = geoPoints.first()
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            title = "Старт"
                        }
                        mapView.overlays.add(startMarker)

                        val endMarker = Marker(mapView).apply {
                            position = geoPoints.last()
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            title = "Финиш"
                        }
                        mapView.overlays.add(endMarker)

                        val box = org.osmdroid.util.BoundingBox.fromGeoPoints(geoPoints)
                        mapView.post {
                            mapView.zoomToBoundingBox(box, true, 60)
                        }
                    } else {
                        mapView.controller.setZoom(16.0)
                        mapView.controller.setCenter(geoPoints.first())

                        val singleMarker = Marker(mapView).apply {
                            position = geoPoints.first()
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            title = "Точка отчёта"
                        }
                        mapView.overlays.add(singleMarker)
                    }
                }
                mapView.invalidate()
            },
            onRelease = { mapView ->
                mapView.onPause()
                mapView.onDetach()
            }
        )

        val targetPoint = points.lastOrNull()
        if (targetPoint != null) {
            OutlinedButton(
                onClick = {
                    val coordsStr = String.format(Locale.US, "%.6f, %.6f", targetPoint.first, targetPoint.second)
                    val yandexUrl = buildYandexMapsUrl(targetPoint.first, targetPoint.second)
                    openMapUrl(context, yandexUrl, coordsStr)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Открыть в Яндекс.Картах")
            }
        }
    }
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

    // 1. Проверяем свежую точку из кэша всех доступных провайдеров (например, если только что открывали Яндекс.Карты)
    val now = System.currentTimeMillis()
    var freshestCached: android.location.Location? = null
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

    // 2. Запрашиваем живые координаты параллельно от спутников GPS и сети/Wi-Fi (ждём до 12 секунд)
    var bestReceived: android.location.Location? = null
    val freshLocation = kotlinx.coroutines.withTimeoutOrNull(12_000L) {
        kotlinx.coroutines.suspendCancellableCoroutine<android.location.Location> { cont ->
            val listener = object : android.location.LocationListener {
                override fun onLocationChanged(location: android.location.Location) {
                    if (location.latitude == 0.0 && location.longitude == 0.0) return
                    val currentBestAcc = bestReceived?.accuracy ?: Float.MAX_VALUE
                    val newAcc = if (location.hasAccuracy()) location.accuracy else 50f
                    if (bestReceived == null || newAcc < currentBestAcc) {
                        bestReceived = location
                    }
                    // Принимаем координату, как только точность стала лучше 80 метров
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
                        android.os.Looper.getMainLooper()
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
        val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        // Проверяем: если экран выключен (isInteractive == false) — запускаем вибрацию
        if (pm != null && !pm.isInteractive) {
            val pattern = longArrayOf(0, 350, 150, 350) // Пауза 0мс, вибро 350мс, пауза 150мс, вибро 350мс
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager
                vm?.defaultVibrator?.vibrate(
                    android.os.VibrationEffect.createWaveform(pattern, -1)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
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

                    // Проверяем в Supabase, не успел ли Спонсор уже сдать отчёт или отменить из-за сбоя GPS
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
        val encodedId = java.net.URLEncoder.encode(recordId, "UTF-8")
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

        // Защита: отметка о просмотре "seen" не перезапишет уже отправленный отчёт
        if (updates.optString("timer_options") == "seen" && mergedObj.optString("status") != "active") {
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
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
    return bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 100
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

fun supabaseSyncPresence(rawUrl: String, rawKey: String, isSponsor: Boolean, batteryPercent: Int) {
    if (rawUrl.isBlank() || rawKey.isBlank()) return
    val docId = if (isSponsor) "presence_sponsor" else "presence_client"
    val roleTitle = if (isSponsor) "Спонсор" else "Клиент"
    val now = System.currentTimeMillis()
    val updates = JSONObject()
        .put("reward_rub", batteryPercent)
        .put("title", roleTitle)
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
                description = "Статус устройства",
                rewardRub = batteryPercent,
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

const val SYNC_SERVICE_CHANNEL_ID = "daily_tasks_sync_service_v1"
const val SYNC_SERVICE_NOTIFICATION_ID = 1001

class SyncForegroundService : android.app.Service() {
    private val serviceScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )
    private var serviceJob: kotlinx.coroutines.Job? = null
    private var wakeLock: android.os.PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): android.os.IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        wakeLock = pm.newWakeLock(
            android.os.PowerManager.PARTIAL_WAKE_LOCK,
            "DailyTasks::SyncWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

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
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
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
                        val myBattery = getBatteryLevelPercent(this@SyncForegroundService)
                        supabaseSyncPresence(sbUrl, sbKey, isSponsor, myBattery)
                    }
                    heartbeatCounter++

                    val records = supabaseFetchAllRecords(sbUrl, sbKey)
                    if (records.isNotEmpty()) {
                        // Если мы Клиент — обрабатываем сбои GPS и сданные отчёты в фоне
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

                        // Отслеживаем связку id + status, чтобы поймать изменение статуса на "submitted"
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


class MainActivity : FragmentActivity() {
    companion object {
        const val REQ_VAULT_CAMERA = 2001
        const val REQ_VAULT_GALLERY = 2002
        const val REQ_VAULT_DELETE_ORIGINALS = 2004
        var pendingVaultCameraFile: File? = null
        var pendingVaultTargetFolder: String = "Общие"
        var vaultIsPickingMediaState = mutableStateOf(false)
        var vaultPhotosVersionState = mutableIntStateOf(0)
        var pendingDeleteOriginalUrisState = mutableStateOf<List<Uri>>(emptyList())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ensureTimerNotificationChannel(this)
        startSyncForegroundService(this)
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

    override fun onResume() {
        super.onResume()
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancelAll()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VAULT_CAMERA) {
            vaultIsPickingMediaState.value = false
            val file = pendingVaultCameraFile
            val targetFolder = pendingVaultTargetFolder
            pendingVaultCameraFile = null
            if (resultCode == RESULT_OK && file != null && file.exists()) {
                MainScope().launch {
                    val added = withContext(Dispatchers.IO) {
                        val bytes = file.readBytes()
                        file.delete()
                        VaultCryptoManager.addEncryptedPhotoFromBytes(this@MainActivity, bytes, targetFolder)
                    }
                    if (added != null) {
                        vaultPhotosVersionState.intValue++
                        Toast.makeText(this@MainActivity, "Фото зашифровано в «$targetFolder»", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                file?.delete()
            }
        } else if (requestCode == REQ_VAULT_GALLERY) {
            vaultIsPickingMediaState.value = false
            val targetFolder = pendingVaultTargetFolder
            if (resultCode == RESULT_OK && data != null) {
                val selectedUris = mutableListOf<Uri>()
                val clipData = data.clipData
                if (clipData != null) {
                    for (i in 0 until clipData.itemCount) {
                        clipData.getItemAt(i)?.uri?.let { selectedUris.add(it) }
                    }
                } else {
                    data.data?.let { selectedUris.add(it) }
                }
                if (selectedUris.isNotEmpty()) {
                    MainScope().launch {
                        val importedUris = withContext(Dispatchers.IO) {
                            val okList = mutableListOf<Uri>()
                            for (uri in selectedUris) {
                                val meta = try {
                                    VaultCryptoManager.addEncryptedPhotoFromUri(this@MainActivity, uri, targetFolder)
                                } catch (_: Exception) {
                                    null
                                }
                                if (meta != null) okList.add(uri)
                            }
                            okList
                        }
                        if (importedUris.isNotEmpty()) {
                            vaultPhotosVersionState.intValue++
                            pendingDeleteOriginalUrisState.value = importedUris
                            Toast.makeText(this@MainActivity, "Добавлено в «$targetFolder»: ${importedUris.size}", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this@MainActivity, "Не удалось прочитать выбранные фото", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        } else if (requestCode == REQ_VAULT_DELETE_ORIGINALS) {
            vaultIsPickingMediaState.value = false
            if (resultCode == RESULT_OK) {
                Toast.makeText(this@MainActivity, "Оригиналы удалены из общей галереи", Toast.LENGTH_SHORT).show()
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

    var isSponsorRole by remember { mutableStateOf(prefs.getBoolean("is_sponsor_role", false)) }
    var currentDayKey by remember { mutableStateOf(getTodayDateKey()) }
    var totalBalanceRub by remember { mutableIntStateOf(prefs.getInt("total_balance_rub", 0)) }
    var allTasks by remember { mutableStateOf(loadOrInitAllTasks(context, prefs)) }
    var syncRecords by remember { mutableStateOf<List<SyncRecord>>(emptyList()) }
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
    var payoutCardExpanded by remember { mutableStateOf(prefs.getBoolean("payout_card_expanded", false)) }
    var activePayoutSyncId by remember { mutableStateOf(prefs.getString("active_payout_sync_id", "") ?: "") }

    var showSupabaseSettings by remember { mutableStateOf(false) }
    var showPersonalVault by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showServiceMenu by remember { mutableStateOf(false) }
    var lastReadChatTime by remember {
        mutableLongStateOf(prefs.getLong(if (isSponsorRole) "last_read_chat_sponsor" else "last_read_chat_client", 0L))
    }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun saveAll(newBalance: Int, updatedAllTasks: List<TaskItem>, pushBalanceToServer: Boolean = true) {
        totalBalanceRub = newBalance
        allTasks = updatedAllTasks
        prefs.edit().putInt("total_balance_rub", newBalance).apply()
        saveAllTasks(prefs, updatedAllTasks)
        if (pushBalanceToServer) {
            val sbUrl = prefs.getString("sb_url", "") ?: ""
            val sbKey = prefs.getString("sb_key", "") ?: ""
            if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                MainScope().launch(Dispatchers.IO) {
                    supabaseSyncBalance(sbUrl, sbKey, newBalance, currentDayKey)
                }
            }
        }
    }

    fun performDailyReset(newDateKey: String) {
        currentDayKey = newDateKey
        val keptGoldenIds = mutableSetOf<String>()
        val keptPinnedRemoteIds = mutableSetOf<String>()
        val keptPinnedSyncIds = mutableSetOf<String>()
        val cleaned = allTasks.mapNotNull { task ->
            when {
                task.isGolden && !task.isCompleted -> {
                    keptGoldenIds.add(task.id)
                    task
                }
                task.isGolden && task.isCompleted -> null
                task.isPinnedScheduledActive() -> {
                    keptPinnedRemoteIds.add(task.id)
                    task.remoteSyncId?.let { keptPinnedSyncIds.add(it) }
                    task
                }
                else -> {
                    scheduleTaskTimerAlarm(context, task, 0, 0, 0L)
                    task.copy(
                        isCompleted = false,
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
        payoutCardExpanded = false
        activePayoutSyncId = ""
        prefs.edit()
            .putStringSet("today_tasks_ids_personal", freshPersonalIds)
            .putStringSet("today_tasks_ids_remote", freshRemoteIds)
            .putString("skipped_date", newDateKey)
            .putStringSet("skipped_ids", emptySet())
            .putBoolean("payout_card_expanded", false)
            .putString("active_payout_sync_id", "")
            .apply()
        skippedTodayIds = emptySet()
        saveAll(0, cleaned)

        val sbUrl = prefs.getString("sb_url", "") ?: ""
        val sbKey = prefs.getString("sb_key", "") ?: ""
        if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
            MainScope().launch(Dispatchers.IO) {
                supabaseClearRemoteTasks(sbUrl, sbKey, keptPinnedSyncIds)
            }
        }
    }

    fun skipTaskForToday(taskId: String) {
        val updatedSkipped = skippedTodayIds + taskId
        skippedTodayIds = updatedSkipped
        prefs.edit()
            .putString("skipped_date", currentDayKey)
            .putStringSet("skipped_ids", updatedSkipped)
            .apply()
    }

    val currentIsSponsor by androidx.compose.runtime.rememberUpdatedState(isSponsorRole)

    LaunchedEffect(Unit) {
        var heartbeatCounter = 0

        while (true) {
            val sbUrl = prefs.getString("sb_url", "") ?: ""
            val sbKey = prefs.getString("sb_key", "") ?: ""
            if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                if (heartbeatCounter % 5 == 0) {
                    val myBattery = getBatteryLevelPercent(context)
                    withContext(Dispatchers.IO) {
                        supabaseSyncPresence(sbUrl, sbKey, currentIsSponsor, myBattery)
                    }
                }
                heartbeatCounter++

                val records = withContext(Dispatchers.IO) { supabaseFetchAllRecords(sbUrl, sbKey) }
                if (records.isNotEmpty() || syncRecords.isNotEmpty()) {
                    syncRecords = records
                }

                val serverBalanceRec = records.firstOrNull { it.id == "day_balance_state" }
                if (serverBalanceRec != null) {
                    val serverBal = if (serverBalanceRec.title == currentDayKey) serverBalanceRec.rewardRub else 0
                    if (serverBal != totalBalanceRub) {
                        totalBalanceRub = serverBal
                        prefs.edit().putInt("total_balance_rub", serverBal).apply()
                    }
                } else if (!currentIsSponsor && totalBalanceRub > 0) {
                    withContext(Dispatchers.IO) {
                        supabaseSyncBalance(sbUrl, sbKey, totalBalanceRub, currentDayKey)
                    }
                }

                if (!currentIsSponsor) {
                    var currentList = allTasks
                    var listChanged = false

                    val goldenRecs = records.filter { it.itemType == "golden" && it.status == "pending" }
                    for (gRec in goldenRecs) {
                        val alreadyExists = currentList.any { it.remoteSyncId == gRec.id }
                        if (!alreadyExists) {
                            val parsedTimers = parseTimerOptions(gRec.timerOptions)
                            val rewardVal = if (parsedTimers.isNotEmpty()) parsedTimers.first().rewardRub else gRec.rewardRub
                            val newGolden = TaskItem(
                                id = "golden_${gRec.id}",
                                group = GOLDEN_GROUP_NAME,
                                title = gRec.title,
                                description = gRec.description,
                                rewardRub = rewardVal,
                                timerOptions = parsedTimers,
                                isGolden = true,
                                remoteSyncId = gRec.id
                            )
                            currentList = listOf(newGolden) + currentList
                            val newPersonalIds = todayTaskIds + newGolden.id
                            todayTaskIds = newPersonalIds
                            prefs.edit().putStringSet("today_tasks_ids_personal", newPersonalIds).apply()
                            listChanged = true
                            playSoundSignal(context, AppSound.TIMER_START)
                            withContext(Dispatchers.IO) {
                                supabasePatchRecord(sbUrl, sbKey, gRec.id, JSONObject().put("status", "accepted"))
                            }
                        }
                    }

                    val failedGpsIds = records
                        .filter { it.itemType == "remote_task" && it.status == "gps_failed" }
                        .map { it.id }
                        .toSet()

                    if (failedGpsIds.isNotEmpty()) {
                        for (t in currentList) {
                            if (t.remoteSyncId in failedGpsIds && !t.isCompleted) {
                                scheduleTaskTimerAlarm(context, t, 0, 0, 0L)
                                listChanged = true
                            }
                        }
                        if (listChanged) {
                            currentList = currentList.map {
                                if (it.remoteSyncId in failedGpsIds && !it.isCompleted) {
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
                        }
                    }

                    val submittedRecs = records.filter { it.itemType == "remote_task" && it.status == "submitted" }
                    for (sRec in submittedRecs) {
                        val targetTask = currentList.firstOrNull { it.remoteSyncId == sRec.id && !it.isCompleted && !it.hasReportForReview }
                        if (targetTask != null) {
                            scheduleTaskTimerAlarm(context, targetTask, 0, 0, 0L)
                            currentList = currentList.map {
                                if (it.id == targetTask.id) {
                                    it.copy(
                                        timerEndAt = 0L,
                                        remotePhotoUrl = sRec.photoUrl.ifBlank { null },
                                        remoteLocationUrl = sRec.locationUrl.ifBlank { null },
                                        remoteCoordinatesText = sRec.coordinatesText.ifBlank { null }
                                    )
                                } else it
                            }
                            listChanged = true
                            playSoundSignal(context, AppSound.CHAT_MESSAGE)
                            vibrateIfScreenOff(context)
                        }
                    }

                    val diskTasks = loadOrInitAllTasks(context, prefs)
                    for (dTask in diskTasks) {
                        val memTask = currentList.firstOrNull { it.id == dTask.id && !it.isCompleted && !it.hasReportForReview }
                        if (memTask != null && dTask.hasReportForReview) {
                            currentList = currentList.map {
                                if (it.id == dTask.id) {
                                    it.copy(
                                        timerEndAt = 0L,
                                        remotePhotoUrl = dTask.remotePhotoUrl,
                                        remoteLocationUrl = dTask.remoteLocationUrl,
                                        remoteCoordinatesText = dTask.remoteCoordinatesText
                                    )
                                } else it
                            }
                            listChanged = true
                        } else if (memTask != null && memTask.remoteSyncId != null && dTask.remoteSyncId == null && !dTask.isCompleted) {
                            currentList = currentList.map {
                                if (it.id == dTask.id) {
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
                            listChanged = true
                        }
                    }

                    val seenActiveIds = records
                        .filter { it.itemType == "remote_task" && it.status == "active" && it.timerOptions == "seen" }
                        .map { it.id }
                        .toSet()

                    if (seenActiveIds.isNotEmpty() && currentList.any { it.remoteSyncId in seenActiveIds && !it.isRemoteSeen }) {
                        currentList = currentList.map {
                            if (it.remoteSyncId in seenActiveIds && !it.isRemoteSeen) {
                                it.copy(isRemoteSeen = true)
                            } else it
                        }
                        listChanged = true
                    }

                    if (listChanged) {
                        saveAll(totalBalanceRub, currentList)
                    }
                }
            }
            delay(3000L)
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
                        val baseReward = task.effectiveReward
                        val penaltyReward = task.dissatisfiedRewardRub ?: (baseReward * 2)
                        val finalReward = if (task.isSponsorDeliverable) penaltyReward else baseReward

                        balanceDelta += finalReward

                        val syncId = task.remoteSyncId
                        val sbUrl = prefs.getString("sb_url", "") ?: ""
                        val sbKey = prefs.getString("sb_key", "") ?: ""
                        if (!syncId.isNullOrBlank() && sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                            MainScope().launch(Dispatchers.IO) {
                                supabasePatchRecord(
                                    sbUrl, sbKey, syncId,
                                    JSONObject().put("status", "expired").put("reward_rub", finalReward)
                                )
                            }
                        }

                        task.copy(
                            timerEndAt = 0L,
                            activeTimerMinutes = null,
                            chosenRewardRub = finalReward,
                            scheduledTargetAt = 0L,
                            isCompleted = true
                        )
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
                        val partnerId = if (isSponsorRole) "presence_client" else "presence_sponsor"
                        val partnerName = if (isSponsorRole) "Клиент" else "Спонсор"
                        val partnerRec = syncRecords.firstOrNull { it.id == partnerId }
                        val partnerServerTs = partnerRec?.createdAt ?: 0L
                        var lastSeenServerTs by remember(partnerId) { mutableLongStateOf(0L) }
                        var localSeenAt by remember(partnerId) { mutableLongStateOf(0L) }
                        if (partnerServerTs > 0L && partnerServerTs != lastSeenServerTs) {
                            lastSeenServerTs = partnerServerTs
                            localSeenAt = System.currentTimeMillis()
                        }
                        val isPartnerOnline = localSeenAt > 0L && (nowMillis - localSeenAt) <= 60_000L
                        val partnerBattery = partnerRec?.rewardRub

                        Column {
                            Text(
                                text = "Баланс: $totalBalanceRub ₽",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isPartnerOnline) "🟢 $partnerName в сети" else "⚪ $partnerName не в сети",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isPartnerOnline) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (partnerBattery != null) {
                                    Text(
                                        text = "🔋 $partnerBattery%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (partnerBattery <= 15) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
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
                                    text = { Text(if (isSponsorRole) "Переключиться на: Клиент" else "Переключиться на: Спонсор") },
                                    onClick = {
                                        showServiceMenu = false
                                        val nextRole = !isSponsorRole
                                        isSponsorRole = nextRole
                                        selectedTab = 0
                                        prefs.edit().putBoolean("is_sponsor_role", nextRole).apply()
                                    }
                                )
                                if (!isSponsorRole) {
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
                                        text = { Text("Сбросить списки по умолчанию") },
                                        onClick = {
                                            showServiceMenu = false
                                            allTasks.forEach { scheduleTaskTimerAlarm(context, it, 0, 0, 0L) }
                                            prefs.edit()
                                                .remove("all_tasks_json_v5")
                                                .remove("today_tasks_date_personal")
                                                .remove("today_tasks_ids_personal")
                                                .remove("today_tasks_date_remote")
                                                .remove("today_tasks_ids_remote")
                                                .remove("skipped_date")
                                                .remove("skipped_ids")
                                                .apply()
                                            val defaultTasks = loadOrInitAllTasks(context, prefs)
                                            todayTaskIds = getOrGenerateTodayTaskIds(
                                                prefs = prefs,
                                                todayKey = currentDayKey,
                                                allTasks = defaultTasks,
                                                isRemote = false,
                                                forceRefresh = true
                                            )
                                            todayRemoteTaskIds = getOrGenerateTodayTaskIds(
                                                prefs = prefs,
                                                todayKey = currentDayKey,
                                                allTasks = defaultTasks,
                                                isRemote = true,
                                                forceRefresh = true
                                            )
                                            skippedTodayIds = emptySet()
                                            saveAll(totalBalanceRub, defaultTasks)
                                            Toast.makeText(context, "Списки сброшены по умолчанию", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Настройки Supabase") },
                                    onClick = {
                                        showServiceMenu = false
                                        showSupabaseSettings = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("🔐 Личный сейф") },
                                    onClick = {
                                        showServiceMenu = false
                                        authenticateForVault(
                                            activity = context as? FragmentActivity,
                                            onSuccess = { showPersonalVault = true },
                                            onError = { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }
                )
                val myRoleName = if (isSponsorRole) "Спонсор" else "Клиент"
                val latestIncomingChatTime = syncRecords
                    .filter { it.itemType == "chat" && it.title != myRoleName }
                    .maxOfOrNull { it.createdAt } ?: 0L

                LaunchedEffect(selectedTab, isSponsorRole, latestIncomingChatTime) {
                    val prefKey = if (isSponsorRole) "last_read_chat_sponsor" else "last_read_chat_client"
                    val savedRead = prefs.getLong(prefKey, 0L)
                    if (selectedTab == 2) {
                        val effectiveRead = maxOf(latestIncomingChatTime, System.currentTimeMillis())
                        if (latestIncomingChatTime > savedRead) {
                            lastReadChatTime = latestIncomingChatTime
                            prefs.edit().putLong(prefKey, latestIncomingChatTime).apply()
                        }
                        val sbUrl = prefs.getString("sb_url", "") ?: ""
                        val sbKey = prefs.getString("sb_key", "") ?: ""
                        if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                            withContext(Dispatchers.IO) {
                                supabaseSyncChatRead(sbUrl, sbKey, isSponsorRole, effectiveRead)
                            }
                        }
                    } else if (savedRead != lastReadChatTime) {
                        lastReadChatTime = savedRead
                    }
                }

                val unreadChatCount = if (selectedTab == 2) {
                    0
                } else {
                    syncRecords.count { it.itemType == "chat" && it.title != myRoleName && it.createdAt > lastReadChatTime }
                }
                val chatTabTitle = if (unreadChatCount > 0) "Чат ($unreadChatCount)" else "Чат"

                val tabTitles = if (!isSponsorRole) {
                    val pendingReviewCount = allTasks.count { it.hasReportForReview }
                    val remoteLabel = if (pendingReviewCount > 0) "Дистанц. ($pendingReviewCount)" else "Дистанц."
                    listOf("Мои", remoteLabel, chatTabTitle)
                } else {
                    val activeCount = syncRecords.count {
                        it.itemType == "remote_task" &&
                            it.status == "active" &&
                            (it.timerEndAt <= 0L || nowMillis < it.timerEndAt)
                    }
                    val tasksLabel = if (activeCount > 0) "Задания ($activeCount)" else "Задания"
                    listOf(tasksLabel, "Выплаты", chatTabTitle)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabTitles.forEachIndexed { index, title ->
                        val isSelected = selectedTab == index
                        Button(
                            onClick = { selectedTab = index },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            elevation = ButtonDefaults.buttonElevation(
                                defaultElevation = if (isSelected) 3.dp else 0.dp
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = title,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (!isSponsorRole) {
            if (selectedTab == 2) {
                ChatScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    senderName = "Клиент",
                    records = syncRecords,
                    prefs = prefs,
                    onMessageSent = { newRec ->
                        syncRecords = syncRecords + newRec
                    }
                )
            } else {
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
                            val isSkipped = task.id in skippedTodayIds
                            val remainingTimerMs = (task.timerEndAt - nowMillis).coerceAtLeast(0L)
                            val isTimerRunning = remainingTimerMs > 0L
                            val isDone = task.isCompleted

                            val seenMark = if (task.isReportTask && task.isRemoteSeen) " ✓✓" else ""
                            val activeTimerText = when {
                                task.hasReportForReview -> "Проверить"
                                isTimerRunning -> {
                                    val totalSec = remainingTimerMs / 1000L
                                    val hrs = totalSec / 3600L
                                    val mins = (totalSec % 3600L) / 60L
                                    val secs = totalSec % 60L
                                    val formatted = if (hrs > 0) {
                                        String.format("%d:%02d:%02d", hrs, mins, secs)
                                    } else {
                                        String.format("%02d:%02d", mins, secs)
                                    }
                                    "$formatted$seenMark"
                                }
                                task.isWaitingForReport -> "Ожидает$seenMark"
                                else -> null
                            }

                            val priceLabel = when {
                                task.hasReportForReview -> "+${task.effectiveReward} ₽"
                                task.isSatisfactionTask && !isDone -> "${task.rewardRub} / ${task.dissatisfiedRewardRub} ₽"
                                task.isChoiceTask && !isDone && !isTimerRunning -> "По выбору"
                                else -> "+${task.effectiveReward} ₽"
                            }

                            TaskCard(
                                title = task.title,
                                priceLabel = priceLabel,
                                isDone = isDone,
                                isSkipped = isSkipped,
                                isGolden = task.isGolden,
                                isReportCard = task.isReportTask,
                                hasReportForReview = task.hasReportForReview,
                                isTimerRunning = isTimerRunning || task.isWaitingForReport,
                                timerText = activeTimerText,
                                onClick = {
                                    when {
                                        task.hasReportForReview -> taskForReportReview = task
                                        !isSkipped -> {
                                            when {
                                                isDone || isTimerRunning || task.isWaitingForReport -> taskForUndo = task
                                                else -> taskForAction = task
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }

                    val allActiveTasksForDay = allTasks.filter {
                        (it.id in todayTaskIds || it.id in todayRemoteTaskIds || it.isGolden || it.isPinnedScheduledActive()) &&
                            it.id !in skippedTodayIds
                    }
                    val allTasksDoneForPayout = allActiveTasksForDay.isNotEmpty() && allActiveTasksForDay.all { t ->
                        t.isCompleted
                    }

                    if (totalBalanceRub > 0 && allTasksDoneForPayout) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .clickable(enabled = !payoutCardExpanded) {
                                    playSoundSignal(context, AppSound.GET_MONEY)
                                    val amountToSend = totalBalanceRub
                                    val completedTodayTitles = allActiveTasksForDay
                                        .map { "${it.title} (+${it.effectiveReward} ₽)" }

                                    val sbUrl = prefs.getString("sb_url", "") ?: ""
                                    val sbKey = prefs.getString("sb_key", "") ?: ""
                                    val details = prefs.getString("sb_payout_details", "") ?: ""
                                    val newPayId = "pay_${UUID.randomUUID()}"

                                    if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                                        val tasksDesc = if (completedTodayTitles.isNotEmpty()) {
                                            completedTodayTitles.joinToString("\n") { "• $it" }
                                        } else {
                                            "• Все задания дня выполнены"
                                        }
                                        val payoutRec = SyncRecord(
                                            id = newPayId,
                                            itemType = "payout",
                                            title = "Запрос на выплату: $amountToSend ₽",
                                            description = tasksDesc,
                                            rewardRub = amountToSend,
                                            timerOptions = "",
                                            expectsLocation = false,
                                            isScheduled = false,
                                            scheduledTargetAt = 0L,
                                            timerEndAt = 0L,
                                            status = "pending",
                                            photoUrl = "",
                                            locationUrl = "",
                                            coordinatesText = "",
                                            payoutDetails = details,
                                            createdAt = System.currentTimeMillis()
                                        )
                                        MainScope().launch(Dispatchers.IO) {
                                            supabaseInsertRecord(sbUrl, sbKey, payoutRec)
                                        }
                                    }
                                    payoutCardExpanded = true
                                    activePayoutSyncId = newPayId
                                    prefs.edit()
                                        .putBoolean("payout_card_expanded", true)
                                        .putString("active_payout_sync_id", newPayId)
                                        .apply()
                                    Toast.makeText(context, "Запрос на выплату отправлен Спонсору!", Toast.LENGTH_SHORT).show()
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFFD32F2F),
                                contentColor = Color.White
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (payoutCardExpanded) {
                                        "Запрос отправлен • $totalBalanceRub ₽"
                                    } else {
                                        "Забрать Деньги ($totalBalanceRub ₽)"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )

                                if (payoutCardExpanded) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                val sbUrl = prefs.getString("sb_url", "") ?: ""
                                                val sbKey = prefs.getString("sb_key", "") ?: ""
                                                if (activePayoutSyncId.isNotBlank() && sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                                                    val payId = activePayoutSyncId
                                                    MainScope().launch(Dispatchers.IO) {
                                                        supabasePatchRecord(sbUrl, sbKey, payId, JSONObject().put("status", "received"))
                                                    }
                                                }
                                                payoutCardExpanded = false
                                                activePayoutSyncId = ""
                                                prefs.edit()
                                                    .putBoolean("payout_card_expanded", false)
                                                    .putString("active_payout_sync_id", "")
                                                    .apply()
                                                saveAll(0, allTasks)
                                                showRewardCelebration = true
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF2E7D32),
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Получила", fontWeight = FontWeight.Bold)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                val sbUrl = prefs.getString("sb_url", "") ?: ""
                                                val sbKey = prefs.getString("sb_key", "") ?: ""
                                                if (activePayoutSyncId.isNotBlank() && sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                                                    val payId = activePayoutSyncId
                                                    MainScope().launch(Dispatchers.IO) {
                                                        supabasePatchRecord(sbUrl, sbKey, payId, JSONObject().put("status", "forgiven"))
                                                    }
                                                }
                                                payoutCardExpanded = false
                                                activePayoutSyncId = ""
                                                prefs.edit()
                                                    .putBoolean("payout_card_expanded", false)
                                                    .putString("active_payout_sync_id", "")
                                                    .apply()
                                                saveAll(0, allTasks)
                                                Toast.makeText(context, "Вы простили Спонсору эту сумму", Toast.LENGTH_SHORT).show()
                                            },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Прощаю", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            when (selectedTab) {
                0 -> SponsorTasksScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    records = syncRecords,
                    nowMillis = nowMillis,
                    prefs = prefs,
                    onRecordUpdated = { updatedRec ->
                        syncRecords = syncRecords.map { if (it.id == updatedRec.id) updatedRec else it }
                    }
                )
                1 -> SponsorGoldenAndPayoutsScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    records = syncRecords,
                    prefs = prefs,
                    onRecordCreated = { newRec ->
                        syncRecords = syncRecords + newRec
                    },
                    onPayoutMarkedPaid = { payId ->
                        syncRecords = syncRecords.map { if (it.id == payId) it.copy(status = "paid") else it }
                    }
                )
                else -> ChatScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    senderName = "Спонсор",
                    records = syncRecords,
                    prefs = prefs,
                    onMessageSent = { newRec ->
                        syncRecords = syncRecords + newRec
                    }
                )
            }
        }
    }

    taskForAction?.let { task ->
        val firstOpt = task.timerOptions.firstOrNull()

        var selectedTargetMillis by remember(task.id) {
            mutableLongStateOf(System.currentTimeMillis() + 60 * 60 * 1000L)
        }
        val formattedTargetDateTime = remember(selectedTargetMillis) {
            SimpleDateFormat("dd.MM.yyyy в HH:mm", Locale.getDefault()).format(Date(selectedTargetMillis))
        }

        fun launchTaskWithTimer(
            minutes: Int,
            rewardRub: Int,
            customEndMillis: Long? = null,
            targetAtMillis: Long = 0L,
            syncId: String? = null
        ) {
            val endMillis = customEndMillis ?: (System.currentTimeMillis() + minutes * 60 * 1000L)
            val effectiveMins = ((endMillis - System.currentTimeMillis()) / 60000L).toInt().coerceAtLeast(1)
            val updated = allTasks.map {
                if (it.id == task.id) {
                    it.copy(
                        activeTimerMinutes = effectiveMins,
                        chosenRewardRub = rewardRub,
                        timerEndAt = endMillis,
                        scheduledTargetAt = targetAtMillis,
                        remoteSyncId = syncId ?: it.remoteSyncId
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
                    it.copy(isCompleted = true, chosenRewardRub = rewardRub)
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

                    if (task.isReportTask) {
                        val baseReward = task.effectiveReward
                        val penaltyReward = task.dissatisfiedRewardRub ?: (baseReward * 2)
                        val isGeo = task.expectsLocation()
                        val proofHint = if (isGeo) {
                            "Ожидаются координаты GPS / Яндекс-Карт"
                        } else {
                            "Ожидается фотоотчёт от спонсора"
                        }

                        if (task.isScheduledTimeTask) {
                            Text(
                                text = "Награда: +$baseReward ₽ (при нарушении +$penaltyReward ₽).\n$proofHint в назначенное время (±5 мин.).",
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
                        } else if (firstOpt != null) {
                            val mins = firstOpt.minutes
                            Text(
                                text = "Время на выполнение: $mins мин.\n$proofHint.\nНаграда: +$baseReward ₽ (при просрочке +$penaltyReward ₽).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                text = "Без ограничения по времени.\n$proofHint.\nНаграда: +$baseReward ₽ (при отклонении +$penaltyReward ₽).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Button(
                            onClick = {
                                val sbUrl = prefs.getString("sb_url", "") ?: ""
                                val sbKey = prefs.getString("sb_key", "") ?: ""
                                if (sbUrl.isBlank() || sbKey.isBlank()) {
                                    Toast.makeText(context, "Сначала настройте Supabase в меню Сервис!", Toast.LENGTH_LONG).show()
                                    return@Button
                                }
                                val reward = task.effectiveReward
                                val newSyncId = "rem_${UUID.randomUUID()}"
                                if (task.isScheduledTimeTask) {
                                    val now = System.currentTimeMillis()
                                    if (selectedTargetMillis <= now) {
                                        Toast.makeText(context, "Выберите время в будущем!", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val deadlineMillis = selectedTargetMillis + TOLERANCE_MS
                                    launchTaskWithTimer(1, reward, customEndMillis = deadlineMillis, targetAtMillis = selectedTargetMillis, syncId = newSyncId)
                                    val rec = SyncRecord(
                                        id = newSyncId,
                                        itemType = "remote_task",
                                        title = task.title,
                                        description = task.description,
                                        rewardRub = reward,
                                        timerOptions = "",
                                        expectsLocation = isGeo,
                                        isScheduled = true,
                                        scheduledTargetAt = selectedTargetMillis,
                                        timerEndAt = deadlineMillis,
                                        status = "active",
                                        photoUrl = "",
                                        locationUrl = "",
                                        coordinatesText = "",
                                        payoutDetails = "",
                                        createdAt = System.currentTimeMillis()
                                    )
                                    Toast.makeText(context, "Отчётное задание отправлено Спонсору!", Toast.LENGTH_SHORT).show()
                                    MainScope().launch(Dispatchers.IO) {
                                        supabaseInsertRecord(sbUrl, sbKey, rec)
                                    }
                                } else {
                                    val mins = firstOpt?.minutes ?: 0
                                    val endMillis = if (mins > 0) System.currentTimeMillis() + mins * 60 * 1000L else 0L
                                    if (endMillis > 0L) {
                                        launchTaskWithTimer(mins, reward, customEndMillis = endMillis, syncId = newSyncId)
                                    } else {
                                        val updated = allTasks.map {
                                            if (it.id == task.id) {
                                                it.copy(
                                                    chosenRewardRub = reward,
                                                    timerEndAt = 0L,
                                                    remoteSyncId = newSyncId
                                                )
                                            } else it
                                        }
                                        playSoundSignal(context, AppSound.TIMER_START)
                                        saveAll(totalBalanceRub, updated)
                                        taskForAction = null
                                    }
                                    val rec = SyncRecord(
                                        id = newSyncId,
                                        itemType = "remote_task",
                                        title = task.title,
                                        description = task.description,
                                        rewardRub = reward,
                                        timerOptions = "",
                                        expectsLocation = isGeo,
                                        isScheduled = false,
                                        scheduledTargetAt = 0L,
                                        timerEndAt = endMillis,
                                        status = "active",
                                        photoUrl = "",
                                        locationUrl = "",
                                        coordinatesText = "",
                                        payoutDetails = "",
                                        createdAt = System.currentTimeMillis()
                                    )
                                    Toast.makeText(context, "Отчётное задание отправлено Спонсору!", Toast.LENGTH_SHORT).show()
                                    MainScope().launch(Dispatchers.IO) {
                                        supabaseInsertRecord(sbUrl, sbKey, rec)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Отправить отчётное задание", fontWeight = FontWeight.Bold)
                        }
                    } else if (task.isSatisfactionTask) {
                        val happyRub = task.rewardRub
                        val unhappyRub = task.dissatisfiedRewardRub ?: happyRub
                        val positiveLabel = if (task.isRemote) "Выполнено (+$happyRub ₽)" else "Довольна (+$happyRub ₽)"
                        val negativeLabel = if (task.isRemote) "Не выполнено (+$unhappyRub ₽)" else "Не довольна (+$unhappyRub ₽)"

                        Text(
                            text = if (task.isRemote) "Отметьте результат выполнения:" else "Оцените выполнение задания:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(
                            onClick = { completeTaskImmediately(happyRub) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2E7D32),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(positiveLabel, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { completeTaskImmediately(unhappyRub) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFD32F2F),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(negativeLabel, fontWeight = FontWeight.Bold)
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
        val rejectReward = task.dissatisfiedRewardRub ?: (baseReward * 2)
        val locUrl = task.remoteLocationUrl
        val coordsText = task.remoteCoordinatesText
        val photoUrl = task.remotePhotoUrl
        val syncId = task.remoteSyncId

        var downloadedBitmap by remember(photoUrl) { mutableStateOf<android.graphics.Bitmap?>(null) }
        var isFullscreenReportPhoto by remember(task.id, photoUrl) { mutableStateOf(false) }
        var reportPhotoRotation by remember(task.id, photoUrl) { mutableStateOf(0f) }
        var reportPhotoScale by remember(task.id, photoUrl) { mutableStateOf(1f) }
        var reportPhotoOffsetX by remember(task.id, photoUrl) { mutableStateOf(0f) }
        var reportPhotoOffsetY by remember(task.id, photoUrl) { mutableStateOf(0f) }

        if (!photoUrl.isNullOrEmpty()) {
            LaunchedEffect(photoUrl) {
                downloadedBitmap = withContext(Dispatchers.IO) {
                    try {
                        URL(photoUrl).openStream().use { BitmapFactory.decodeStream(it) }
                    } catch (_: Exception) {
                        null
                    }
                }
            }
        }

        if (isFullscreenReportPhoto && downloadedBitmap != null) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                        reportPhotoScale = (reportPhotoScale * zoomChange).coerceIn(1f, 5f)
                        if (reportPhotoScale > 1f) {
                            reportPhotoOffsetX += panChange.x
                            reportPhotoOffsetY += panChange.y
                        } else {
                            reportPhotoOffsetX = 0f
                            reportPhotoOffsetY = 0f
                        }
                    }
                    Image(
                        bitmap = downloadedBitmap!!.asImageBitmap(),
                        contentDescription = "Фотоотчёт спонсора во весь экран",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = reportPhotoScale,
                                scaleY = reportPhotoScale,
                                translationX = reportPhotoOffsetX,
                                translationY = reportPhotoOffsetY,
                                rotationZ = reportPhotoRotation
                            )
                            .transformable(state = transformState)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = task.title,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { isFullscreenReportPhoto = false }) {
                            Text("Закрыть", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.75f))
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .align(Alignment.BottomCenter),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                reportPhotoRotation = (reportPhotoRotation + 90f) % 360f
                                reportPhotoScale = 1f
                                reportPhotoOffsetX = 0f
                                reportPhotoOffsetY = 0f
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Повернуть 90°")
                        }
                        OutlinedButton(
                            onClick = { isFullscreenReportPhoto = false },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("К проверке")
                        }
                    }
                }
            }
        } else {
            AlertDialog(
                onDismissRequest = { taskForReportReview = null },
                title = { Text("Проверка: ${task.title}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (task.description.isNotBlank()) {
                            Text(task.description, style = MaterialTheme.typography.bodySmall)
                        }

                        if (!locUrl.isNullOrBlank() || !coordsText.isNullOrBlank()) {
                            val mapPoints = remember(coordsText, locUrl) {
                                parseCoordinatesList(coordsText, locUrl)
                            }
                            if (!coordsText.isNullOrBlank()) {
                                Text(
                                    text = "Координаты: $coordsText",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (mapPoints.isNotEmpty()) {
                                EmbeddedOsmMap(points = mapPoints)
                            } else {
                                Text(
                                    text = "Не удалось распознать координаты на карте",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        if (!photoUrl.isNullOrEmpty()) {
                            if (downloadedBitmap != null) {
                                Image(
                                    bitmap = downloadedBitmap!!.asImageBitmap(),
                                    contentDescription = "Фотоотчёт спонсора",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 260.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { isFullscreenReportPhoto = true },
                                    contentScale = ContentScale.Fit
                                )
                                OutlinedButton(
                                    onClick = { isFullscreenReportPhoto = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Во весь экран и поворот")
                                }
                            } else {
                                Text("Загрузка фотоотчёта...", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        Text(
                            text = "Одобрить (+$baseReward ₽) или не одобрить (+$rejectReward ₽)?",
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
                            val sbUrl = prefs.getString("sb_url", "") ?: ""
                            val sbKey = prefs.getString("sb_key", "") ?: ""
                            if (!syncId.isNullOrBlank() && sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                                MainScope().launch(Dispatchers.IO) {
                                    supabasePatchRecord(
                                        sbUrl, sbKey, syncId,
                                        JSONObject().put("status", "approved").put("reward_rub", baseReward)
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
                            val updated = allTasks.map {
                                if (it.id == task.id) {
                                    it.copy(
                                        isCompleted = true,
                                        chosenRewardRub = rejectReward,
                                        scheduledTargetAt = 0L
                                    )
                                } else it
                            }
                            saveAll(totalBalanceRub + rejectReward, updated)
                            val sbUrl = prefs.getString("sb_url", "") ?: ""
                            val sbKey = prefs.getString("sb_key", "") ?: ""
                            if (!syncId.isNullOrBlank() && sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                                MainScope().launch(Dispatchers.IO) {
                                    supabasePatchRecord(
                                        sbUrl, sbKey, syncId,
                                        JSONObject().put("status", "rejected").put("reward_rub", rejectReward)
                                    )
                                }
                            }
                            taskForReportReview = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Не одобрить (+$rejectReward ₽)")
                    }
                }
            )
        }
    }

    taskForUndo?.let { task ->
        val isTimerRunning = task.timerEndAt > System.currentTimeMillis()
        val rewardToDeduct = task.effectiveReward
        val syncId = task.remoteSyncId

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
                        isTimerRunning && task.isSponsorDeliverable -> "Спонсор ещё выполняет отчётное задание. Остановить таймер и вернуть карточку в активные?"
                        isTimerRunning -> "Отсчёт времени ещё идёт. Остановить таймер и вернуть задание в активные?"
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
                                        remoteSyncId = null,
                                        remotePhotoUrl = null,
                                        remoteLocationUrl = null,
                                        remoteCoordinatesText = null,
                                        isRemoteSeen = false
                                    )
                                } else it
                            }
                            saveAll(totalBalanceRub, updated)
                            val sbUrl = prefs.getString("sb_url", "") ?: ""
                            val sbKey = prefs.getString("sb_key", "") ?: ""
                            if (!syncId.isNullOrBlank() && sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                                MainScope().launch(Dispatchers.IO) {
                                    supabasePatchRecord(sbUrl, sbKey, syncId, JSONObject().put("status", "cancelled"))
                                }
                            }
                        } else {
                            val updated = allTasks.map {
                                if (it.id == task.id) {
                                    it.copy(
                                        isCompleted = false,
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

    if (showSupabaseSettings) {
        SupabaseSettingsDialog(
            prefs = prefs,
            isSponsorRole = isSponsorRole,
            onDismiss = { showSupabaseSettings = false }
        )
    }
        if (showPersonalVault) {
        val isPickingNow by MainActivity.vaultIsPickingMediaState
        val photosVersion by MainActivity.vaultPhotosVersionState
        PersonalVaultScreen(
            isPickingMedia = isPickingNow,
            photosRefreshTrigger = photosVersion,
            onTakePhotoClick = {
                try {
                    val act = context as? MainActivity ?: return@PersonalVaultScreen
                    if (ContextCompat.checkSelfPermission(act, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                        androidx.core.app.ActivityCompat.requestPermissions(act, arrayOf(Manifest.permission.CAMERA), 2003)
                        Toast.makeText(act, "Разрешите доступ к камере и нажмите ещё раз", Toast.LENGTH_SHORT).show()
                        return@PersonalVaultScreen
                    }
                    val file = File(act.cacheDir, "vault_tmp_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(act, "${act.packageName}.fileprovider", file)
                    MainActivity.pendingVaultCameraFile = file
                    MainActivity.vaultIsPickingMediaState.value = true
                    val camIntent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).apply {
                        putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
                        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    }
                    @Suppress("DEPRECATION")
                    act.startActivityForResult(camIntent, MainActivity.REQ_VAULT_CAMERA)
                } catch (e: Exception) {
                    MainActivity.vaultIsPickingMediaState.value = false
                    Toast.makeText(context, "Ошибка камеры: ${e.localizedMessage ?: "недоступна"}", Toast.LENGTH_LONG).show()
                }
            },
            onPickGalleryClick = {
                try {
                    val act = context as? MainActivity ?: return@PersonalVaultScreen
                    MainActivity.vaultIsPickingMediaState.value = true
                    val galleryIntent = Intent(Intent.ACTION_PICK).apply {
                        setDataAndType(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                    @Suppress("DEPRECATION")
                    act.startActivityForResult(
                        Intent.createChooser(galleryIntent, "Выберите фото из галереи"),
                        MainActivity.REQ_VAULT_GALLERY
                    )
                } catch (e: Exception) {
                    MainActivity.vaultIsPickingMediaState.value = false
                    Toast.makeText(context, "Не удалось открыть галерею: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            },
            onClose = { showPersonalVault = false }
        )
    }

}

@Composable
fun SponsorTasksScreen(
    modifier: Modifier,
    records: List<SyncRecord>,
    nowMillis: Long,
    prefs: SharedPreferences,
    onRecordUpdated: (SyncRecord) -> Unit
) {
    val context = LocalContext.current
    var activeUploadTaskId by remember { mutableStateOf<String?>(null) }
    var isUploading by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    var cameraImageUri by remember { mutableStateOf<Uri?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, "Нужно разрешение на доступ к камере", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val taskId = activeUploadTaskId
        val capturedUri = cameraImageUri
        if (success && taskId != null && capturedUri != null) {
            val sbUrl = prefs.getString("sb_url", "") ?: ""
            val sbKey = prefs.getString("sb_key", "") ?: ""
            if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                isUploading = true
                MainScope().launch {
                    val uploadedUrl = withContext(Dispatchers.IO) {
                        supabaseUploadPhoto(context, sbUrl, sbKey, capturedUri)
                    }
                    if (uploadedUrl != null) {
                        val ok = withContext(Dispatchers.IO) {
                            supabasePatchRecord(
                                sbUrl, sbKey, taskId,
                                JSONObject().put("status", "submitted").put("photo_url", uploadedUrl)
                            )
                        }
                        if (ok) {
                            records.find { it.id == taskId }?.let {
                                onRecordUpdated(it.copy(status = "submitted", photoUrl = uploadedUrl))
                            }
                            Toast.makeText(context, "Фотоотчёт отправлен Клиенту!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Ошибка обновления статуса в Supabase", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "Ошибка загрузки фото в облако", Toast.LENGTH_SHORT).show()
                    }
                    isUploading = false
                    activeUploadTaskId = null
                }
            }
        } else {
            activeUploadTaskId = null
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val taskId = activeUploadTaskId
        if (uri != null && taskId != null) {
            val sbUrl = prefs.getString("sb_url", "") ?: ""
            val sbKey = prefs.getString("sb_key", "") ?: ""
            if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                isUploading = true
                MainScope().launch {
                    val uploadedUrl = withContext(Dispatchers.IO) {
                        supabaseUploadPhoto(context, sbUrl, sbKey, uri)
                    }
                    if (uploadedUrl != null) {
                        val ok = withContext(Dispatchers.IO) {
                            supabasePatchRecord(
                                sbUrl, sbKey, taskId,
                                JSONObject().put("status", "submitted").put("photo_url", uploadedUrl)
                            )
                        }
                        if (ok) {
                            records.find { it.id == taskId }?.let {
                                onRecordUpdated(it.copy(status = "submitted", photoUrl = uploadedUrl))
                            }
                            Toast.makeText(context, "Файл из галереи отправлен Клиенту!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Ошибка обновления статуса в Supabase", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "Ошибка загрузки файла в облако", Toast.LENGTH_SHORT).show()
                    }
                    isUploading = false
                    activeUploadTaskId = null
                }
            }
        } else {
            activeUploadTaskId = null
        }
    }

    val remoteTasks = records
        .filter { it.itemType == "remote_task" }
        .sortedWith(
            compareByDescending<SyncRecord> { rec ->
                val isTimeOver = rec.status == "active" && rec.timerEndAt > 0L && nowMillis >= rec.timerEndAt
                rec.status == "active" && !isTimeOver
            }.thenByDescending { it.createdAt }
        )

    if (remoteTasks.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "Пока нет заданий от Клиента",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(remoteTasks, key = { it.id }) { rec ->
                val isTimeOver = rec.status == "active" && rec.timerEndAt > 0L && nowMillis >= rec.timerEndAt
                val isActive = rec.status == "active" && !isTimeOver
                val remMs = (rec.timerEndAt - nowMillis).coerceAtLeast(0L)

                LaunchedEffect(rec.id, isActive, rec.timerOptions) {
                    if (isActive && rec.timerOptions != "seen") {
                        val sbUrl = prefs.getString("sb_url", "") ?: ""
                        val sbKey = prefs.getString("sb_key", "") ?: ""
                        if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                            val ok = withContext(Dispatchers.IO) {
                                supabasePatchRecord(sbUrl, sbKey, rec.id, JSONObject().put("timer_options", "seen"))
                            }
                            if (ok) {
                                onRecordUpdated(rec.copy(timerOptions = "seen"))
                            }
                        }
                    }
                }

                val statusLabel = when {
                    rec.status == "expired" || isTimeOver -> "Просрочено (x2: +${rec.rewardRub * 2} ₽)"
                    rec.status == "active" -> {
                        val sec = remMs / 1000L
                        val m = sec / 60L
                        val s = sec % 60L
                        String.format("Активно • %02d:%02d", m, s)
                    }
                    rec.status == "submitted" -> "На проверке у Клиента"
                    rec.status == "approved" -> "Одобрено (+${rec.rewardRub} ₽)"
                    rec.status == "rejected" -> "Отклонено (x2: +${rec.rewardRub} ₽)"
                    rec.status == "cancelled" -> "Отменено Клиентом"
                    rec.status == "gps_failed" -> "Отменено (нет сигнала GPS)"
                    else -> rec.status
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) Color(0xFFFFF3E0) else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = rec.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "+${rec.rewardRub} ₽",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isActive && rec.description.isNotBlank()) {
                            Text(text = rec.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (rec.isScheduled && rec.scheduledTargetAt > 0L) {
                            val fmt = SimpleDateFormat("dd.MM в HH:mm", Locale.getDefault()).format(Date(rec.scheduledTargetAt))
                            Text(
                                text = "Назначенное время: $fmt (±5 мин.)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFE65100)
                            )
                        }
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isActive) Color(0xFFEF6C00) else Color(0xFF2E7D32)
                        )

                        if (isActive) {
                            val isWithinScheduledWindow = if (rec.isScheduled && rec.scheduledTargetAt > 0L) {
                                kotlin.math.abs(nowMillis - rec.scheduledTargetAt) <= TOLERANCE_MS
                            } else {
                                true
                            }

                            if (rec.isScheduled && !isWithinScheduledWindow) {
                                val openAtFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                                    .format(Date(rec.scheduledTargetAt - TOLERANCE_MS))
                                Text(
                                    text = "Кнопки отправки станут активными с $openAtFmt (за 5 мин. до срока)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (rec.expectsLocation && !rec.isScheduled) {
                                val isLocatingThis = isUploading && activeUploadTaskId == rec.id
                                Button(
                                    onClick = {
                                        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                        if (!hasFine) {
                                            locationPermissionLauncher.launch(
                                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                            )
                                            Toast.makeText(context, "Разрешите точную геолокацию (GPS) и нажмите ещё раз", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        val sbUrl = prefs.getString("sb_url", "") ?: ""
                                        val sbKey = prefs.getString("sb_key", "") ?: ""
                                        isUploading = true
                                        activeUploadTaskId = rec.id
                                        MainScope().launch {
                                            val gpsRes = getVerifiedGpsCoordinates(context)
                                            val gps = gpsRes.getOrNull()
                                            if (gps == null) {
                                                val errReason = gpsRes.exceptionOrNull()?.message ?: "Не удалось определить геопозицию (GPS)"
                                                if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                                                    val cancelledOnServer = withContext(Dispatchers.IO) {
                                                        supabasePatchRecord(
                                                            sbUrl, sbKey, rec.id,
                                                            JSONObject().put("status", "gps_failed")
                                                        )
                                                    }
                                                    if (cancelledOnServer) {
                                                        onRecordUpdated(rec.copy(status = "gps_failed"))
                                                        val warnMsg = SyncRecord(
                                                            id = "msg_${UUID.randomUUID()}",
                                                            itemType = "chat",
                                                            title = "Спонсор",
                                                            description = "⚠️ Задание «${rec.title}» автоматически отменено: не удалось определить GPS ($errReason).",
                                                            rewardRub = 0,
                                                            timerOptions = "",
                                                            expectsLocation = false,
                                                            isScheduled = false,
                                                            scheduledTargetAt = 0L,
                                                            timerEndAt = 0L,
                                                            status = "sent",
                                                            photoUrl = "",
                                                            locationUrl = "",
                                                            coordinatesText = "",
                                                            payoutDetails = "",
                                                            createdAt = System.currentTimeMillis()
                                                        )
                                                        withContext(Dispatchers.IO) {
                                                            supabaseInsertRecord(sbUrl, sbKey, warnMsg)
                                                        }
                                                    }
                                                }
                                                isUploading = false
                                                activeUploadTaskId = null
                                                Toast.makeText(context, "$errReason. Задание отменено у Клиента", Toast.LENGTH_LONG).show()
                                                return@launch
                                            }
                                            val ok = withContext(Dispatchers.IO) {
                                                supabasePatchRecord(
                                                    sbUrl, sbKey, rec.id,
                                                    JSONObject()
                                                        .put("status", "submitted")
                                                        .put("coordinates_text", gps.first)
                                                        .put("location_url", gps.second)
                                                )
                                            }
                                            isUploading = false
                                            activeUploadTaskId = null
                                            if (ok) {
                                                onRecordUpdated(rec.copy(status = "submitted", coordinatesText = gps.first, locationUrl = gps.second))
                                                Toast.makeText(context, "Точные GPS-координаты (${gps.first}) отправлены!", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "Ошибка отправки координат в Supabase", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    enabled = !isUploading,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isLocatingThis) "Поиск спутников GPS..." else "Отправить мою геопозицию",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else if (rec.isScheduled) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                                return@Button
                                            }
                                            val photoFile = File(context.cacheDir, "proof_${System.currentTimeMillis()}.jpg")
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
                                            cameraImageUri = uri
                                            activeUploadTaskId = rec.id
                                            cameraLauncher.launch(uri)
                                        },
                                        enabled = isWithinScheduledWindow && !isUploading,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Send, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(if (isUploading && activeUploadTaskId == rec.id) "Загрузка..." else "Фото с камеры")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            activeUploadTaskId = rec.id
                                            galleryPickerLauncher.launch("image/*")
                                        },
                                        enabled = isWithinScheduledWindow && !isUploading,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Файл из галереи")
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                            return@Button
                                        }
                                        val photoFile = File(context.cacheDir, "proof_${System.currentTimeMillis()}.jpg")
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
                                        cameraImageUri = uri
                                        activeUploadTaskId = rec.id
                                        cameraLauncher.launch(uri)
                                    },
                                    enabled = !isUploading,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (isUploading && activeUploadTaskId == rec.id) "Загрузка..." else "Сделать фотоотчёт")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable
fun SponsorGoldenAndPayoutsScreen(
    modifier: Modifier,
    records: List<SyncRecord>,
    prefs: SharedPreferences,
    onRecordCreated: (SyncRecord) -> Unit,
    onPayoutMarkedPaid: (String) -> Unit
) {
    val context = LocalContext.current
    var gTitle by remember { mutableStateOf("") }
    var gDesc by remember { mutableStateOf("") }
    var gRewardOrTimer by remember { mutableStateOf("500") }
    var isSending by remember { mutableStateOf(false) }

    val payouts = records.filter { it.itemType == "payout" }.reversed()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "✨ Создать Золотую карточку",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF4E342E)
                    )
                    OutlinedTextField(
                        value = gTitle,
                        onValueChange = { gTitle = it },
                        label = { Text("Название задания") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gDesc,
                        onValueChange = { gDesc = it },
                        label = { Text("Описание (необязательно)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gRewardOrTimer,
                        onValueChange = { gRewardOrTimer = it },
                        label = { Text("Награда (500) или таймер (15-500)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (gTitle.isBlank()) {
                                Toast.makeText(context, "Введите название задания", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val parsedTimers = parseTimerOptions(gRewardOrTimer)
                            val directReward = gRewardOrTimer.filter { it.isDigit() }.toIntOrNull()
                            if (parsedTimers.isEmpty() && (directReward == null || directReward <= 0)) {
                                Toast.makeText(context, "Укажите сумму или таймер (например: 15-500)", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val sbUrl = prefs.getString("sb_url", "") ?: ""
                            val sbKey = prefs.getString("sb_key", "") ?: ""
                            if (sbUrl.isBlank() || sbKey.isBlank()) {
                                Toast.makeText(context, "Настройте Supabase в меню Сервис!", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val rewardVal = if (parsedTimers.isNotEmpty()) parsedTimers.first().rewardRub else directReward!!
                            val newRec = SyncRecord(
                                id = "gold_${UUID.randomUUID()}",
                                itemType = "golden",
                                title = gTitle.trim(),
                                description = gDesc.trim(),
                                rewardRub = rewardVal,
                                timerOptions = if (parsedTimers.isNotEmpty()) gRewardOrTimer.trim() else "",
                                expectsLocation = false,
                                isScheduled = false,
                                scheduledTargetAt = 0L,
                                timerEndAt = 0L,
                                status = "pending",
                                photoUrl = "",
                                locationUrl = "",
                                coordinatesText = "",
                                payoutDetails = "",
                                createdAt = System.currentTimeMillis()
                            )
                            isSending = true
                            MainScope().launch {
                                val ok = withContext(Dispatchers.IO) { supabaseInsertRecord(sbUrl, sbKey, newRec) }
                                isSending = false
                                if (ok) {
                                    onRecordCreated(newRec)
                                    gTitle = ""
                                    gDesc = ""
                                    Toast.makeText(context, "Золотая карточка отправлена Клиенту!", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Ошибка отправки в Supabase", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isSending,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFA000)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isSending) "Отправка..." else "Отправить Золотую карточку", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (payouts.isNotEmpty()) {
            item {
                Text(
                    text = "Запросы на выплату от Клиента:",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(payouts, key = { it.id }) { pay ->
                val isPaid = pay.status == "paid" || pay.status == "received"
                val isForgiven = pay.status == "forgiven"
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            isPaid -> Color(0xFFE8F5E9)
                            isForgiven -> Color(0xFFFFF8E1)
                            else -> Color(0xFFFCE4EC)
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = pay.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (pay.description.isNotBlank()) {
                            Text(text = pay.description, style = MaterialTheme.typography.bodySmall)
                        }
                        if (pay.payoutDetails.isNotBlank()) {
                            Text(
                                text = "Реквизиты: ${pay.payoutDetails}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        when {
                            isForgiven -> {
                                Text(text = "💛 Клиент простил эту выплату", color = Color(0xFFF57F17), fontWeight = FontWeight.Bold)
                            }
                            isPaid -> {
                                Text(text = "✅ Выплачено", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                            }
                            else -> {
                                Button(
                                    onClick = {
                                        val sbUrl = prefs.getString("sb_url", "") ?: ""
                                        val sbKey = prefs.getString("sb_key", "") ?: ""
                                        MainScope().launch {
                                            val ok = withContext(Dispatchers.IO) {
                                                supabasePatchRecord(sbUrl, sbKey, pay.id, JSONObject().put("status", "paid"))
                                            }
                                            if (ok) onPayoutMarkedPaid(pay.id)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Отметить как оплачено")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable
fun ChatScreen(
    modifier: Modifier,
    senderName: String,
    records: List<SyncRecord>,
    prefs: SharedPreferences,
    onMessageSent: (SyncRecord) -> Unit
) {
    val context = LocalContext.current
    var messageField by remember {
        mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(""))
    }
    var isSending by remember { mutableStateOf(false) }

    val chatMessages = records.filter { it.itemType == "chat" }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    val partnerReadDocId = if (senderName == "Спонсор") "chat_read_client" else "chat_read_sponsor"
    val partnerLastReadAt = records.firstOrNull { it.id == partnerReadDocId }?.createdAt ?: 0L

    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.scrollToItem(chatMessages.lastIndex)
        }
    }

    Column(modifier = modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (chatMessages.isEmpty()) {
                item {
                    Text(
                        text = "Сообщений пока нет. Напишите первым!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(chatMessages, key = { it.id }) { msg ->
                val isMine = msg.title == senderName
                val isReadByPartner = isMine && partnerLastReadAt >= msg.createdAt

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isMine) Color(0xFFE3F2FD) else Color(0xFFF3E5F5)
                        ),
                        modifier = Modifier.fillMaxWidth(0.82f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = msg.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = timeFmt.format(Date(msg.createdAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isMine) {
                                        Text(
                                            text = if (isReadByPartner) "✓✓" else "✓",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isReadByPartner) Color(0xFF0288D1) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = msg.description, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = messageField,
                onValueChange = { messageField = it },
                placeholder = { Text("Сообщение...") },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    autoCorrect = true,
                    keyboardType = KeyboardType.Text
                ),
                modifier = Modifier.weight(1f),
                maxLines = 3
            )
            Button(
                onClick = {
                    val clean = messageField.text.trim()
                    if (clean.isEmpty()) return@Button
                    val sbUrl = prefs.getString("sb_url", "") ?: ""
                    val sbKey = prefs.getString("sb_key", "") ?: ""
                    if (sbUrl.isBlank() || sbKey.isBlank()) {
                        Toast.makeText(context, "Настройте Supabase в меню Сервис!", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val newMsg = SyncRecord(
                        id = "msg_${UUID.randomUUID()}",
                        itemType = "chat",
                        title = senderName,
                        description = clean,
                        rewardRub = 0,
                        timerOptions = "",
                        expectsLocation = false,
                        isScheduled = false,
                        scheduledTargetAt = 0L,
                        timerEndAt = 0L,
                        status = "sent",
                        photoUrl = "",
                        locationUrl = "",
                        coordinatesText = "",
                        payoutDetails = "",
                        createdAt = System.currentTimeMillis()
                    )
                    isSending = true
                    messageField = androidx.compose.ui.text.input.TextFieldValue("")
                    MainScope().launch {
                        val ok = withContext(Dispatchers.IO) { supabaseInsertRecord(sbUrl, sbKey, newMsg) }
                        isSending = false
                        if (ok) {
                            onMessageSent(newMsg)
                        } else {
                            Toast.makeText(context, "Не удалось отправить сообщение", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = !isSending
            ) {
                Icon(Icons.Default.Send, contentDescription = "Отправить")
            }
        }
    }
}
@Composable
fun SupabaseSettingsDialog(
    prefs: SharedPreferences,
    isSponsorRole: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var sbUrl by remember { mutableStateOf(prefs.getString("sb_url", "") ?: "") }
    var sbKey by remember { mutableStateOf(prefs.getString("sb_key", "") ?: "") }
    var payoutDetails by remember { mutableStateOf(prefs.getString("sb_payout_details", "") ?: "") }
    var isTesting by remember { mutableStateOf(false) }
    var testStatusText by remember { mutableStateOf<String?>(null) }
    var isTestSuccess by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки Supabase") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = sbUrl,
                    onValueChange = { sbUrl = it; testStatusText = null },
                    label = { Text("Project URL (https://...supabase.co)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sbKey,
                    onValueChange = { sbKey = it; testStatusText = null },
                    label = { Text("Publishable / anon Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isSponsorRole) {
                    OutlinedTextField(
                        value = payoutDetails,
                        onValueChange = { payoutDetails = it },
                        label = { Text("Реквизиты (карта / СБП)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (sbUrl.isBlank() || sbKey.isBlank()) {
                            testStatusText = "Введите URL и ключ Supabase"
                            isTestSuccess = false
                        } else {
                            isTesting = true
                            testStatusText = null
                            MainScope().launch {
                                val res = withContext(Dispatchers.IO) {
                                    supabaseTestConnection(sbUrl, sbKey)
                                }
                                isTesting = false
                                if (res.isSuccess) {
                                    isTestSuccess = true
                                    testStatusText = "✅ Связь с Supabase установлена!"
                                } else {
                                    isTestSuccess = false
                                    testStatusText = "❌ ${res.exceptionOrNull()?.message ?: "Ошибка подключения"}"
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
                        .putString("sb_url", sbUrl.trim())
                        .putString("sb_key", sbKey.trim())
                        .putString("sb_payout_details", payoutDetails.trim())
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

@Composable
fun TaskCard(
    title: String,
    priceLabel: String,
    isDone: Boolean,
    isSkipped: Boolean = false,
    isGolden: Boolean = false,
    isReportCard: Boolean = false,
    hasReportForReview: Boolean = false,
    isTimerRunning: Boolean = false,
    timerText: String? = null,
    onClick: () -> Unit
) {
    val containerColor = when {
        hasReportForReview -> Color(0xFFFFECB3)
        isGolden && !isDone && !isSkipped -> Color(0xFFFFF8E1)
        isSkipped -> Color(0xFFE0E0E0)
        isTimerRunning -> Color(0xFFFFF3E0)
        isDone -> Color(0xFFE8F5E9)
        else -> Color(0xFFE1F5FE)
    }

    val contentColor = if (isSkipped) Color(0xFF757575) else Color(0xFF0D2538)

    val badgeColor = when {
        hasReportForReview -> Color(0xFFE65100)
        isGolden && !isDone && !isSkipped -> Color(0xFFFFA000)
        isSkipped -> Color(0xFF9E9E9E)
        isTimerRunning -> Color(0xFFEF6C00)
        isDone -> Color(0xFF2E7D32)
        else -> Color(0xFF0277BD)
    }

    val displayTitle = when {
        isGolden && !isSkipped -> "✨ $title"
        isReportCard && !isSkipped -> "📋 $title"
        else -> title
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
                text = displayTitle,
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
                        isRemoteSeen = obj.optBoolean("isRemoteSeen", false)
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
// ============================================================================
// МОДУЛЬ «ЛИЧНЫЙ СЕЙФ» (ШИФРОВАНИЕ ANDROID KEYSTORE + ПАРОЛИ + ФОТОАЛЬБОМ)
// ============================================================================

data class VaultCredential(
    val id: String,
    val service: String,
    val login: String,
    val password: String,
    val note: String
)

data class VaultPhotoMeta(
    val id: String,
    val fileName: String,
    val createdAt: Long,
    val folder: String = "Общие"
)

object VaultCryptoManager {
    private const val KEY_ALIAS = "DailyTasksPersonalVaultAesKey_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encryptBytes(plainBytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plainBytes)
        return ByteArray(1 + iv.size + cipherText.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(cipherText, 0, this, 1 + iv.size, cipherText.size)
        }
    }

    fun decryptBytes(encryptedBytes: ByteArray): ByteArray {
        if (encryptedBytes.size < 14) return ByteArray(0)
        val ivLength = encryptedBytes[0].toInt() and 0xFF
        val iv = encryptedBytes.copyOfRange(1, 1 + ivLength)
        val cipherText = encryptedBytes.copyOfRange(1 + ivLength, encryptedBytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }

    private fun getVaultDir(context: Context): File {
        return File(context.filesDir, "personal_vault_secure").apply { mkdirs() }
    }

    fun loadCredentials(context: Context): List<VaultCredential> {
        return try {
            val file = File(getVaultDir(context), "creds.enc")
            if (!file.exists()) return emptyList()
            val decrypted = decryptBytes(file.readBytes())
            val arr = JSONArray(String(decrypted, Charsets.UTF_8))
            val list = mutableListOf<VaultCredential>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(
                    VaultCredential(
                        id = obj.optString("id"),
                        service = obj.optString("service"),
                        login = obj.optString("login"),
                        password = obj.optString("password"),
                        note = obj.optString("note", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCredentials(context: Context, items: List<VaultCredential>) {
        try {
            val arr = JSONArray()
            for (item in items) {
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("service", item.service)
                    put("login", item.login)
                    put("password", item.password)
                    put("note", item.note)
                })
            }
            val encrypted = encryptBytes(arr.toString().toByteArray(Charsets.UTF_8))
            File(getVaultDir(context), "creds.enc").writeBytes(encrypted)
        } catch (_: Exception) {
        }
    }

    fun loadFolders(context: Context): List<String> {
        return try {
            val file = File(getVaultDir(context), "folders.enc")
            if (!file.exists()) return listOf("Общие")
            val decrypted = decryptBytes(file.readBytes())
            val arr = JSONArray(String(decrypted, Charsets.UTF_8))
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val name = arr.optString(i).trim()
                if (name.isNotEmpty() && name !in list) list.add(name)
            }
            if ("Общие" !in list) list.add(0, "Общие")
            list
        } catch (_: Exception) {
            listOf("Общие")
        }
    }

    fun saveFolders(context: Context, folders: List<String>) {
        try {
            val normalized = buildList {
                add("Общие")
                for (f in folders) {
                    val clean = f.trim()
                    if (clean.isNotEmpty() && clean != "Общие" && clean != "Все" && clean !in this) {
                        add(clean)
                    }
                }
            }
            val arr = JSONArray()
            normalized.forEach { arr.put(it) }
            val encrypted = encryptBytes(arr.toString().toByteArray(Charsets.UTF_8))
            File(getVaultDir(context), "folders.enc").writeBytes(encrypted)
        } catch (_: Exception) {
        }
    }

    fun loadPhotoList(context: Context): List<VaultPhotoMeta> {
        return try {
            val file = File(getVaultDir(context), "photos_index.enc")
            if (!file.exists()) return emptyList()
            val decrypted = decryptBytes(file.readBytes())
            val arr = JSONArray(String(decrypted, Charsets.UTF_8))
            val list = mutableListOf<VaultPhotoMeta>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fName = obj.optString("fileName")
                if (File(getVaultDir(context), fName).exists()) {
                    list.add(
                        VaultPhotoMeta(
                            id = obj.optString("id"),
                            fileName = fName,
                            createdAt = obj.optLong("createdAt", 0L),
                            folder = obj.optString("folder", "Общие").ifBlank { "Общие" }
                        )
                    )
                }
            }
            list.sortedByDescending { it.createdAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePhotoIndex(context: Context, list: List<VaultPhotoMeta>) {
        try {
            val arr = JSONArray()
            for (p in list) {
                arr.put(JSONObject().apply {
                    put("id", p.id)
                    put("fileName", p.fileName)
                    put("createdAt", p.createdAt)
                    put("folder", p.folder)
                })
            }
            val encrypted = encryptBytes(arr.toString().toByteArray(Charsets.UTF_8))
            File(getVaultDir(context), "photos_index.enc").writeBytes(encrypted)
        } catch (_: Exception) {
        }
    }

    fun movePhotoToFolder(context: Context, photoId: String, targetFolder: String) {
        val cleanFolder = targetFolder.trim().ifBlank { "Общие" }
        val updated = loadPhotoList(context).map {
            if (it.id == photoId) it.copy(folder = cleanFolder) else it
        }
        savePhotoIndex(context, updated)
    }

    fun deleteFolderAndMovePhotos(context: Context, folderToDelete: String) {
        if (folderToDelete == "Общие" || folderToDelete == "Все") return
        val updatedPhotos = loadPhotoList(context).map {
            if (it.folder == folderToDelete) it.copy(folder = "Общие") else it
        }
        savePhotoIndex(context, updatedPhotos)
        val updatedFolders = loadFolders(context).filter { it != folderToDelete }
        saveFolders(context, updatedFolders)
    }

    fun addEncryptedPhotoFromBytes(
        context: Context,
        rawImageBytes: ByteArray,
        folder: String = "Общие"
    ): VaultPhotoMeta? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawImageBytes, 0, rawImageBytes.size, opts)
            var sample = 1
            while (opts.outWidth / sample > 1600 || opts.outHeight / sample > 1600) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(rawImageBytes, 0, rawImageBytes.size, decodeOpts)
            val finalBytes = if (bmp != null) {
                val out = ByteArrayOutputStream()
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                bmp.recycle()
                out.toByteArray()
            } else {
                rawImageBytes
            }

            val id = UUID.randomUUID().toString()
            val fileName = "vimg_${System.currentTimeMillis()}_${id.take(6)}.enc"
            val encrypted = encryptBytes(finalBytes)
            File(getVaultDir(context), fileName).writeBytes(encrypted)
            val cleanFolder = if (folder.isBlank() || folder == "Все") "Общие" else folder
            val meta = VaultPhotoMeta(
                id = id,
                fileName = fileName,
                createdAt = System.currentTimeMillis(),
                folder = cleanFolder
            )
            val updated = listOf(meta) + loadPhotoList(context)
            savePhotoIndex(context, updated)
            meta
        } catch (_: Exception) {
            null
        }
    }

    fun addEncryptedPhotoFromUri(
        context: Context,
        uri: Uri,
        folder: String = "Общие"
    ): VaultPhotoMeta? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
            var sample = 1
            while (opts.outWidth / sample > 1600 || opts.outHeight / sample > 1600) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
            val finalBytes = if (bmp != null) {
                val out = ByteArrayOutputStream()
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                bmp.recycle()
                out.toByteArray()
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            }

            val id = UUID.randomUUID().toString()
            val fileName = "vimg_${System.currentTimeMillis()}_${id.take(6)}.enc"
            val encrypted = encryptBytes(finalBytes)
            File(getVaultDir(context), fileName).writeBytes(encrypted)
            val cleanFolder = if (folder.isBlank() || folder == "Все") "Общие" else folder
            val meta = VaultPhotoMeta(
                id = id,
                fileName = fileName,
                createdAt = System.currentTimeMillis(),
                folder = cleanFolder
            )
            val updated = listOf(meta) + loadPhotoList(context)
            savePhotoIndex(context, updated)
            meta
        } catch (_: Exception) {
            null
        }
    }

    fun decryptPhotoBitmap(context: Context, fileName: String): android.graphics.Bitmap? {
        return try {
            val file = File(getVaultDir(context), fileName)
            if (!file.exists()) return null
            val plainBytes = decryptBytes(file.readBytes())
            BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun rotateEncryptedPhoto90(context: Context, fileName: String): Boolean {
        return try {
            val file = File(getVaultDir(context), fileName)
            if (!file.exists()) return false
            val plainBytes = decryptBytes(file.readBytes())
            val bmp = BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size) ?: return false
            val matrix = android.graphics.Matrix().apply { postRotate(90f) }
            val rotated = android.graphics.Bitmap.createBitmap(
                bmp, 0, 0, bmp.width, bmp.height, matrix, true
            )
            if (rotated !== bmp) {
                bmp.recycle()
            }
            val out = ByteArrayOutputStream()
            rotated.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
            rotated.recycle()
            file.writeBytes(encryptBytes(out.toByteArray()))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun exportPhotoToPublicGallery(
        context: Context,
        fileName: String,
        rotationDegrees: Float = 0f
    ): Boolean {
        return try {
            var bmp = decryptPhotoBitmap(context, fileName) ?: return false
            val normRot = ((rotationDegrees % 360f) + 360f) % 360f
            if (normRot != 0f) {
                val matrix = android.graphics.Matrix().apply { postRotate(normRot) }
                val rotated = android.graphics.Bitmap.createBitmap(
                    bmp, 0, 0, bmp.width, bmp.height, matrix, true
                )
                if (rotated !== bmp) {
                    bmp.recycle()
                    bmp = rotated
                }
            }
            val displayName = "Vault_${System.currentTimeMillis()}.jpg"
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/DailyTasksVault")
                    put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            ) ?: return false

            resolver.openOutputStream(uri)?.use { out ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
            }
            bmp.recycle()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun deletePhoto(context: Context, photo: VaultPhotoMeta) {
        try {
            File(getVaultDir(context), photo.fileName).delete()
            val updated = loadPhotoList(context).filter { it.id != photo.id }
            savePhotoIndex(context, updated)
        } catch (_: Exception) {
        }
    }
}

fun authenticateForVault(
    activity: FragmentActivity?,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    if (activity == null) {
        onError("Ошибка инициализации окна")
        return
    }
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

    val biometricManager = BiometricManager.from(activity)
    if (biometricManager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
        onError("Включите отпечаток пальца или PIN-код блокировки экрана в настройках телефона")
        return
    }

    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                ) {
                    onError(errString.toString())
                }
            }
        }
    )

    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Личный сейф")
        .setSubtitle("Подтвердите личность отпечатком пальца или PIN-кодом")
        .setAllowedAuthenticators(authenticators)
        .build()

    prompt.authenticate(promptInfo)
}
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PersonalVaultScreen(
    isPickingMedia: Boolean,
    photosRefreshTrigger: Int,
    onTakePhotoClick: () -> Unit,
    onPickGalleryClick: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, isPickingMedia) {
        val window = (context as? android.app.Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        val observer = LifecycleEventObserver { _, event ->
            val isRotating = (context as? android.app.Activity)?.isChangingConfigurations == true
            if (event == Lifecycle.Event.ON_STOP && !isPickingMedia && !isRotating) {
                onClose()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var vaultTab by remember { mutableIntStateOf(0) }
    var credentials by remember { mutableStateOf(VaultCryptoManager.loadCredentials(context)) }
    var folders by remember { mutableStateOf(VaultCryptoManager.loadFolders(context)) }
    var selectedFolder by remember { mutableStateOf("Все") }
    var isFolderDropdownExpanded by remember { mutableStateOf(false) }
    var photos by remember(photosRefreshTrigger) { mutableStateOf(VaultCryptoManager.loadPhotoList(context)) }

    var searchQuery by remember { mutableStateOf("") }
    var visiblePasswordIds by remember { mutableStateOf(emptySet<String>()) }
    var expandedCredIds by remember { mutableStateOf(emptySet<String>()) }
    var showAddCredDialog by remember { mutableStateOf(false) }
    var editingCred by remember { mutableStateOf<VaultCredential?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var folderToDelete by remember { mutableStateOf<String?>(null) }

    var fullscreenPhoto by remember { mutableStateOf<VaultPhotoMeta?>(null) }
    var showPhotoControls by remember(fullscreenPhoto != null) { mutableStateOf(true) }
    var photoRotation by remember(fullscreenPhoto?.id) { mutableStateOf(0f) }
    var photoScale by remember(fullscreenPhoto?.id) { mutableStateOf(1f) }
    var photoOffsetX by remember(fullscreenPhoto?.id) { mutableStateOf(0f) }
    var photoOffsetY by remember(fullscreenPhoto?.id) { mutableStateOf(0f) }
    var showMoveFolderDialog by remember { mutableStateOf(false) }
    var photoBitmapVersion by remember { mutableIntStateOf(0) }

    val isFullscreenActive = fullscreenPhoto != null
    DisposableEffect(isFullscreenActive, showPhotoControls) {
        val window = (context as? android.app.Activity)?.window
        val insetsController = window?.let {
            androidx.core.view.WindowCompat.getInsetsController(it, it.decorView)
        }
        if (isFullscreenActive && !showPhotoControls) {
            insetsController?.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            insetsController?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            insetsController?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    val displayedPhotos = remember(photos, selectedFolder) {
        if (selectedFolder == "Все") photos
        else photos.filter { it.folder == selectedFolder }
    }

    fun copyWithAutoClear(label: String, secretText: String, isPassword: Boolean) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, secretText))
        Toast.makeText(
            context,
            if (isPassword) "Пароль скопирован (очистится через 30 сек.)" else "$label скопирован",
            Toast.LENGTH_SHORT
        ).show()
        if (isPassword) {
            MainScope().launch {
                delay(30_000L)
                val current = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
                if (current == secretText) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF2E7D32))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Личный сейф", fontWeight = FontWeight.Bold)
                            }
                        },
                        actions = {
                            TextButton(onClick = onClose) {
                                Text("Закрыть", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val tabs = listOf("Пароли (${credentials.size})", "Фотоальбом (${photos.size})")
                        tabs.forEachIndexed { idx, title ->
                            val selected = vaultTab == idx
                            Button(
                                onClick = { vaultTab = idx },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(title, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (vaultTab == 0) {
                val filtered = remember(credentials, searchQuery) {
                    if (searchQuery.isBlank()) credentials
                    else credentials.filter {
                        it.service.contains(searchQuery, ignoreCase = true) ||
                            it.login.contains(searchQuery, ignoreCase = true) ||
                            it.note.contains(searchQuery, ignoreCase = true)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Поиск по названию...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                editingCred = null
                                showAddCredDialog = true
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Добавить")
                        }
                    }

                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Записей пока нет. Нажмите + чтобы добавить логин и пароль.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.id }) { item ->
                                val isExpanded = item.id in expandedCredIds
                                val isPassVisible = item.id in visiblePasswordIds

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (isExpanded) {
                                                expandedCredIds = expandedCredIds - item.id
                                                visiblePasswordIds = visiblePasswordIds - item.id
                                            } else {
                                                expandedCredIds = expandedCredIds + item.id
                                            }
                                        },
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = item.service,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = if (isExpanded) "▲" else "▼",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (isExpanded) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Логин: ${item.login}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedButton(
                                                    onClick = { copyWithAutoClear("Логин", item.login, false) }
                                                ) {
                                                    Text("Копир.")
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Пароль: ${if (isPassVisible) item.password else "••••••••"}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    OutlinedButton(onClick = {
                                                        visiblePasswordIds = if (isPassVisible) {
                                                            visiblePasswordIds - item.id
                                                        } else {
                                                            visiblePasswordIds + item.id
                                                        }
                                                    }) {
                                                        Text(if (isPassVisible) "Скрыть" else "Показ.")
                                                    }
                                                    Button(
                                                        onClick = { copyWithAutoClear("Пароль", item.password, true) }
                                                    ) {
                                                        Text("Копир.")
                                                    }
                                                }
                                            }

                                            if (item.note.isNotBlank()) {
                                                Text(
                                                    text = "Заметка: ${item.note}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(onClick = {
                                                    editingCred = item
                                                    showAddCredDialog = true
                                                }) {
                                                    Text("Изм.")
                                                }
                                                TextButton(onClick = {
                                                    val updated = credentials.filter { it.id != item.id }
                                                    credentials = updated
                                                    expandedCredIds = expandedCredIds - item.id
                                                    visiblePasswordIds = visiblePasswordIds - item.id
                                                    VaultCryptoManager.saveCredentials(context, updated)
                                                }) {
                                                    Text("Удал.", color = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            val selectedCount = if (selectedFolder == "Все") {
                                photos.size
                            } else {
                                photos.count { it.folder == selectedFolder }
                            }
                            OutlinedButton(
                                onClick = { isFolderDropdownExpanded = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Папка: $selectedFolder ($selectedCount)",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(text = if (isFolderDropdownExpanded) "▲" else "▼")
                                }
                            }

                            DropdownMenu(
                                expanded = isFolderDropdownExpanded,
                                onDismissRequest = { isFolderDropdownExpanded = false }
                            ) {
                                val allTabs = listOf("Все") + folders
                                allTabs.forEach { folderName ->
                                    val countInFolder = if (folderName == "Все") {
                                        photos.size
                                    } else {
                                        photos.count { it.folder == folderName }
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "$folderName ($countInFolder)",
                                                fontWeight = if (selectedFolder == folderName) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            selectedFolder = folderName
                                            isFolderDropdownExpanded = false
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "+ Создать папку",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    onClick = {
                                        isFolderDropdownExpanded = false
                                        showCreateFolderDialog = true
                                    }
                                )
                            }
                        }

                        if (selectedFolder != "Все" && selectedFolder != "Общие") {
                            OutlinedButton(
                                onClick = { folderToDelete = selectedFolder },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Удалить папку")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                MainActivity.pendingVaultTargetFolder = if (selectedFolder == "Все") "Общие" else selectedFolder
                                onTakePhotoClick()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Снять фото")
                        }
                        OutlinedButton(
                            onClick = {
                                MainActivity.pendingVaultTargetFolder = if (selectedFolder == "Все") "Общие" else selectedFolder
                                onPickGalleryClick()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Из галереи")
                        }
                    }

                    if (displayedPhotos.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "В этом разделе пока пусто.\nВсе фото шифруются AES-256 и не видны в общей галерее.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayedPhotos, key = { it.id }) { photo ->
                                var bmp by remember(photo.id, photoBitmapVersion) { mutableStateOf<android.graphics.Bitmap?>(null) }
                                LaunchedEffect(photo.id, photoBitmapVersion) {
                                    bmp = withContext(Dispatchers.IO) {
                                        VaultCryptoManager.decryptPhotoBitmap(context, photo.fileName)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.DarkGray)
                                        .clickable {
                                            showPhotoControls = true
                                            fullscreenPhoto = photo
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp!!.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fullscreenPhoto?.let { photo ->
        val currentPhotoIndex = displayedPhotos.indexOfFirst { it.id == photo.id }
        var fullBmp by remember(photo.id, photoBitmapVersion) { mutableStateOf<android.graphics.Bitmap?>(null) }
        LaunchedEffect(photo.id, photoBitmapVersion) {
            fullBmp = withContext(Dispatchers.IO) {
                VaultCryptoManager.decryptPhotoBitmap(context, photo.fileName)
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(photo.id) {
                        detectTapGestures(
                            onTap = {
                                if (showPhotoControls) {
                                    showPhotoControls = false
                                }
                            },
                            onDoubleTap = {
                                showPhotoControls = true
                            }
                        )
                    }
                    .pointerInput(photo.id, displayedPhotos.size) {
                        var totalHorizontalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalHorizontalDrag = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                if (photoScale <= 1.05f) {
                                    totalHorizontalDrag += dragAmount
                                }
                            },
                            onDragEnd = {
                                if (photoScale <= 1.05f && displayedPhotos.size > 1) {
                                    val idx = displayedPhotos.indexOfFirst { it.id == photo.id }
                                    if (idx >= 0) {
                                        if (totalHorizontalDrag < -80f && idx < displayedPhotos.lastIndex) {
                                            fullscreenPhoto = displayedPhotos[idx + 1]
                                        } else if (totalHorizontalDrag > 80f && idx > 0) {
                                            fullscreenPhoto = displayedPhotos[idx - 1]
                                        }
                                    }
                                }
                            }
                        )
                    }
            ) {
                if (fullBmp != null) {
                    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                        photoScale = (photoScale * zoomChange).coerceIn(1f, 5f)
                        if (photoScale > 1.05f) {
                            photoOffsetX += panChange.x
                            photoOffsetY += panChange.y
                        } else {
                            photoOffsetX = 0f
                            photoOffsetY = 0f
                        }
                    }
                    Image(
                        bitmap = fullBmp!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = photoScale,
                                scaleY = photoScale,
                                translationX = photoOffsetX,
                                translationY = photoOffsetY,
                                rotationZ = photoRotation
                            )
                            .transformable(
                                state = transformState,
                                canPan = { photoScale > 1.05f }
                            )
                    )
                } else {
                    Text(
                        text = "Расшифровка...",
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                if (showPhotoControls) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val counterSuffix = if (currentPhotoIndex >= 0 && displayedPhotos.isNotEmpty()) {
                            " • ${currentPhotoIndex + 1} / ${displayedPhotos.size}"
                        } else {
                            ""
                        }
                        Text(
                            text = "Папка: ${photo.folder}$counterSuffix",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { fullscreenPhoto = null }) {
                            Text("Закрыть", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.75f))
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .align(Alignment.BottomCenter),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    MainScope().launch {
                                        val rotatedOk = withContext(Dispatchers.IO) {
                                            VaultCryptoManager.rotateEncryptedPhoto90(context, photo.fileName)
                                        }
                                        if (rotatedOk) {
                                            photoRotation = 0f
                                            photoScale = 1f
                                            photoOffsetX = 0f
                                            photoOffsetY = 0f
                                            photoBitmapVersion++
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Повернуть 90°", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    MainScope().launch {
                                        val saved = withContext(Dispatchers.IO) {
                                            VaultCryptoManager.exportPhotoToPublicGallery(
                                                context,
                                                photo.fileName,
                                                photoRotation
                                            )
                                        }
                                        Toast.makeText(
                                            context,
                                            if (saved) "Сохранено в общую галерею!" else "Ошибка сохранения в галерею",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("В галерею", maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showMoveFolderDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("В папку...", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    val nextPhotoAfterDelete = if (currentPhotoIndex >= 0 && displayedPhotos.size > 1) {
                                        if (currentPhotoIndex < displayedPhotos.lastIndex) {
                                            displayedPhotos[currentPhotoIndex + 1]
                                        } else {
                                            displayedPhotos[currentPhotoIndex - 1]
                                        }
                                    } else {
                                        null
                                    }
                                    VaultCryptoManager.deletePhoto(context, photo)
                                    photos = VaultCryptoManager.loadPhotoList(context)
                                    fullscreenPhoto = nextPhotoAfterDelete
                                    Toast.makeText(context, "Фото удалено из сейфа", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Удалить", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        if (showMoveFolderDialog) {
            AlertDialog(
                onDismissRequest = { showMoveFolderDialog = false },
                title = { Text("Переместить в раздел") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        folders.forEach { target ->
                            Button(
                                onClick = {
                                    VaultCryptoManager.movePhotoToFolder(context, photo.id, target)
                                    photos = VaultCryptoManager.loadPhotoList(context)
                                    fullscreenPhoto = photo.copy(folder = target)
                                    showMoveFolderDialog = false
                                    Toast.makeText(context, "Перемещено в «$target»", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(target)
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showMoveFolderDialog = false }) {
                        Text("Отмена")
                    }
                }
            )
        }
    }

    if (showCreateFolderDialog) {
        var newFolderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Новый раздел (папка)") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Название раздела") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newFolderName.trim()
                        if (clean.isEmpty() || clean == "Все") {
                            Toast.makeText(context, "Введите корректное название", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val updatedFolders = folders + clean
                        VaultCryptoManager.saveFolders(context, updatedFolders)
                        folders = VaultCryptoManager.loadFolders(context)
                        selectedFolder = clean
                        showCreateFolderDialog = false
                    }
                ) {
                    Text("Создать")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    folderToDelete?.let { delName ->
        AlertDialog(
            onDismissRequest = { folderToDelete = null },
            title = { Text("Удалить раздел «$delName»?") },
            text = { Text("Фотографии из этого раздела не удалятся, а перенесутся в папку «Общие».") },
            confirmButton = {
                Button(
                    onClick = {
                        VaultCryptoManager.deleteFolderAndMovePhotos(context, delName)
                        folders = VaultCryptoManager.loadFolders(context)
                        photos = VaultCryptoManager.loadPhotoList(context)
                        selectedFolder = "Общие"
                        folderToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToDelete = null }) {
                    Text("Отмена")
                }
            }
        )
    }

    val urisToDelete by MainActivity.pendingDeleteOriginalUrisState
    if (urisToDelete.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { MainActivity.pendingDeleteOriginalUrisState.value = emptyList() },
            title = { Text("Удалить оригиналы?") },
            text = {
                Text("Фото успешно зашифрованы в сейф (${urisToDelete.size} шт.). Удалить их оригиналы из общей галереи телефона?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targets = urisToDelete
                        MainActivity.pendingDeleteOriginalUrisState.value = emptyList()
                        val act = context as? MainActivity
                        if (act != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            try {
                                MainActivity.vaultIsPickingMediaState.value = true
                                val pi = android.provider.MediaStore.createDeleteRequest(act.contentResolver, targets)
                                @Suppress("DEPRECATION")
                                act.startIntentSenderForResult(
                                    pi.intentSender,
                                    MainActivity.REQ_VAULT_DELETE_ORIGINALS,
                                    null, 0, 0, 0
                                )
                            } catch (_: Exception) {
                                MainActivity.vaultIsPickingMediaState.value = false
                                Toast.makeText(context, "Не удалось запросить удаление оригиналов", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            MainScope().launch(Dispatchers.IO) {
                                var deleted = 0
                                for (u in targets) {
                                    try {
                                        if (context.contentResolver.delete(u, null, null) > 0) deleted++
                                    } catch (_: Exception) {
                                    }
                                }
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        if (deleted > 0) "Оригиналы удалены: $deleted" else "Удалите оригиналы вручную в галерее",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Удалить оригиналы")
                }
            },
            dismissButton = {
                TextButton(onClick = { MainActivity.pendingDeleteOriginalUrisState.value = emptyList() }) {
                    Text("Оставить")
                }
            }
        )
    }

    if (showAddCredDialog) {
        var service by remember { mutableStateOf(editingCred?.service ?: "") }
        var login by remember { mutableStateOf(editingCred?.login ?: "") }
        var password by remember { mutableStateOf(editingCred?.password ?: "") }
        var note by remember { mutableStateOf(editingCred?.note ?: "") }

        AlertDialog(
            onDismissRequest = { showAddCredDialog = false },
            title = { Text(if (editingCred == null) "Новая запись в сейф" else "Редактировать запись") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = service,
                        onValueChange = { service = it },
                        label = { Text("Сервис / Сайт") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = login,
                        onValueChange = { login = it },
                        label = { Text("Логин / Телефон / Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Пароль") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Заметка (необязательно)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (service.isBlank() || login.isBlank() || password.isBlank()) {
                            Toast.makeText(context, "Заполните сервис, логин и пароль", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val updatedList = if (editingCred == null) {
                            listOf(
                                VaultCredential(
                                    id = UUID.randomUUID().toString(),
                                    service = service.trim(),
                                    login = login.trim(),
                                    password = password.trim(),
                                    note = note.trim()
                                )
                            ) + credentials
                        } else {
                            credentials.map {
                                if (it.id == editingCred!!.id) {
                                    it.copy(
                                        service = service.trim(),
                                        login = login.trim(),
                                        password = password.trim(),
                                        note = note.trim()
                                    )
                                } else it
                            }
                        }
                        credentials = updatedList
                        VaultCryptoManager.saveCredentials(context, updatedList)
                        showAddCredDialog = false
                    }
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCredDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}
