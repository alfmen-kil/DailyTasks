package com.example.dailytasks

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

@Composable
fun EmbeddedOsmMap(points: List<Pair<Double, Double>>, modifier: Modifier = Modifier) {
    val context = LocalContext.current

    remember {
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

    val esriStreetSource = remember {
        object : OnlineTileSourceBase(
            "EsriWorldStreetMap",
            0,
            19,
            256,
            ".jpg",
            arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/")
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val z = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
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
                .height(250.dp)
                .clip(RoundedCornerShape(14.dp)),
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

                        val box = BoundingBox.fromGeoPoints(geoPoints)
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
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Открыть в Яндекс.Картах", fontWeight = FontWeight.SemiBold)
            }
        }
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
                        if (rec.timerEndAt > 0L) {
                            val sec = remMs / 1000L
                            val m = sec / 60L
                            val s = sec % 60L
                            String.format(Locale.getDefault(), "Активно • %02d:%02d", m, s)
                        } else {
                            "Активно • без таймера"
                        }
                    }
                    rec.status == "submitted" -> "На проверке у Клиента"
                    rec.status == "approved" -> "Одобрено (+${rec.rewardRub} ₽)"
                    rec.status == "rejected" -> "Отклонено (x2: +${rec.rewardRub} ₽)"
                    rec.status == "cancelled" -> "Отменено Клиентом"
                    rec.status == "gps_failed" -> "Отменено (нет сигнала GPS)"
                    else -> rec.status
                }

                val cardContainer = if (isActive) {
                    TaskStatusColors.activeContainer()
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                }
                val cardBorderColor = if (isActive) {
                    TaskStatusColors.activeAccent().copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, cardBorderColor),
                    colors = CardDefaults.cardColors(containerColor = cardContainer)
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
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "+${rec.rewardRub} ₽",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isActive && rec.description.isNotBlank()) {
                            Text(
                                text = rec.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (rec.isScheduled && rec.scheduledTargetAt > 0L) {
                            val fmt = SimpleDateFormat("dd.MM в HH:mm", Locale.getDefault()).format(Date(rec.scheduledTargetAt))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = TaskStatusColors.activeAccent(),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Назначенное время: $fmt (±5 мин.)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TaskStatusColors.activeAccent()
                                )
                            }
                        }
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isActive) TaskStatusColors.activeAccent() else TaskStatusColors.doneAccent()
                        )

                        if (isActive) {
                            val isWithinScheduledWindow = if (rec.isScheduled && rec.scheduledTargetAt > 0L) {
                                abs(nowMillis - rec.scheduledTargetAt) <= TOLERANCE_MS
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
                                                            description = "Задание «${rec.title}» автоматически отменено: не удалось определить GPS ($errReason).",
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
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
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
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(if (isUploading && activeUploadTaskId == rec.id) "Загрузка..." else "Фото с камеры")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            activeUploadTaskId = rec.id
                                            galleryPickerLauncher.launch("image/*")
                                        },
                                        enabled = isWithinScheduledWindow && !isUploading,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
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
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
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
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TaskStatusColors.goldenAccent().copy(alpha = 0.6f)),
                colors = CardDefaults.cardColors(containerColor = TaskStatusColors.goldenContainer())
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = TaskStatusColors.goldenAccent()
                        )
                        Text(
                            text = "Создать Золотую карточку",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedTextField(
                        value = gTitle,
                        onValueChange = { gTitle = it },
                        label = { Text("Название задания") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gDesc,
                        onValueChange = { gDesc = it },
                        label = { Text("Описание (необязательно)") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gRewardOrTimer,
                        onValueChange = { gRewardOrTimer = it },
                        label = { Text("Награда (500) или таймер (15-500)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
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
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TaskStatusColors.goldenAccent(),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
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
                val payContainer = when {
                    isPaid -> TaskStatusColors.doneContainer()
                    isForgiven -> TaskStatusColors.goldenContainer()
                    else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                }
                val payBorder = when {
                    isPaid -> TaskStatusColors.doneAccent().copy(alpha = 0.5f)
                    isForgiven -> TaskStatusColors.goldenAccent().copy(alpha = 0.5f)
                    else -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, payBorder),
                    colors = CardDefaults.cardColors(containerColor = payContainer)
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = TaskStatusColors.goldenAccent(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Клиент простил эту выплату",
                                        color = TaskStatusColors.goldenAccent(),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            isPaid -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = TaskStatusColors.doneAccent(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Выплачено",
                                        color = TaskStatusColors.doneAccent(),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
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
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Отметить как оплачено", fontWeight = FontWeight.Bold)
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
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sbKey,
                    onValueChange = { sbKey = it; testStatusText = null },
                    label = { Text("Publishable / anon Key") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isSponsorRole) {
                    OutlinedTextField(
                        value = payoutDetails,
                        onValueChange = { payoutDetails = it },
                        label = { Text("Реквизиты (карта / СБП)") },
                        shape = RoundedCornerShape(12.dp),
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
                                    testStatusText = "Связь с Supabase установлена!"
                                } else {
                                    isTestSuccess = false
                                    testStatusText = res.exceptionOrNull()?.message ?: "Ошибка подключения"
                                }
                            }
                        }
                    },
                    enabled = !isTesting,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isTesting) "Проверка..." else "Проверить связь")
                }

                testStatusText?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isTestSuccess) TaskStatusColors.doneAccent() else MaterialTheme.colorScheme.error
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
