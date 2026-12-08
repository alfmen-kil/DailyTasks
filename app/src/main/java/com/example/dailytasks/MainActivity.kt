package com.example.dailytasks

import android.Manifest
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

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
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        super.onCreate(savedInstanceState)
        ensureTimerNotificationChannel(this)
        startSyncForegroundService(this)
        setContent {
            val prefs = remember { getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE) }
            val systemDark = isSystemInDarkTheme()
            var darkThemeOverride by remember {
                val saved = prefs.getInt("dark_theme_mode", 0) // 0 = авто, 1 = светлая, 2 = тёмная
                mutableIntStateOf(saved)
            }
            val useDarkTheme = when (darkThemeOverride) {
                1 -> false
                2 -> true
                else -> systemDark
            }

            DailyTasksTheme(darkTheme = useDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TaskTrackerApp(
                        darkThemeMode = darkThemeOverride,
                        onCycleThemeMode = {
                            val next = (darkThemeOverride + 1) % 3
                            darkThemeOverride = next
                            prefs.edit().putInt("dark_theme_mode", next).apply()
                        }
                    )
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
fun TaskTrackerApp(
    darkThemeMode: Int = 0,
    onCycleThemeMode: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("daily_tasks_prefs", Context.MODE_PRIVATE) }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { }
    )
    LaunchedEffect(Unit) {
        val needed = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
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
    var showPersonalVault by rememberSaveable { mutableStateOf(false) }
    var showServiceMenu by remember { mutableStateOf(false) }
    var showPartnerTelemetryDialog by remember { mutableStateOf(false) }
    var lastReadChatTime by remember {
        mutableLongStateOf(prefs.getLong(if (isSponsorRole) "last_read_chat_sponsor" else "last_read_chat_client", 0L))
    }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var myLastSyncSuccessAt by remember { mutableLongStateOf(0L) }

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

    val currentIsSponsor by rememberUpdatedState(isSponsorRole)

    LaunchedEffect(Unit) {
        var heartbeatCounter = 0

        while (true) {
            val sbUrl = prefs.getString("sb_url", "") ?: ""
            val sbKey = prefs.getString("sb_key", "") ?: ""
            if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
                if (heartbeatCounter % 3 == 0) {
                    val tel = collectDeviceTelemetry(context)
                    withContext(Dispatchers.IO) {
                        supabaseSyncPresence(sbUrl, sbKey, currentIsSponsor, tel)
                    }
                }
                heartbeatCounter++

                val records = withContext(Dispatchers.IO) { supabaseFetchAllRecords(sbUrl, sbKey) }
                if (records.isNotEmpty() || syncRecords.isNotEmpty()) {
                    syncRecords = records
                }
                if (records.isNotEmpty()) {
                    myLastSyncSuccessAt = System.currentTimeMillis()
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

                    val uploadingRecs = records.filter { it.itemType == "remote_task" && it.status == "uploading" }
                    for (uRec in uploadingRecs) {
                        val targetTask = currentList.firstOrNull {
                            it.remoteSyncId == uRec.id && !it.isCompleted && !it.hasReportForReview && (!it.isRemoteUploading || it.timerEndAt > 0L)
                        }
                        if (targetTask != null) {
                            scheduleTaskTimerAlarm(context, targetTask, 0, 0, 0L)
                            currentList = currentList.map {
                                if (it.id == targetTask.id) {
                                    it.copy(
                                        timerEndAt = 0L,
                                        isRemoteUploading = true
                                    )
                                } else it
                            }
                            listChanged = true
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
                                        isRemoteUploading = false,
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
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFFFFE082), Color(0xFFFFCA28))
                    )
                )
                .clickable { showRewardCelebration = false }
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = Color(0xFF4E342E),
                    modifier = Modifier.size(64.dp)
                )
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
                        containerColor = Color(0xFF1B6D4C),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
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

    val allActiveTasksForDay = remember(allTasks, todayTaskIds, todayRemoteTaskIds, skippedTodayIds) {
        allTasks.filter {
            (it.id in todayTaskIds || it.id in todayRemoteTaskIds || it.isGolden || it.isPinnedScheduledActive()) &&
                it.id !in skippedTodayIds
        }
    }
    val completedDayCount = allActiveTasksForDay.count { it.isCompleted }
    val totalDayCount = allActiveTasksForDay.size
    val dayProgressRatio by animateFloatAsState(
        targetValue = if (totalDayCount > 0) completedDayCount.toFloat() / totalDayCount.toFloat() else 0f,
        label = "day_progress"
    )

        Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 8.dp)
            ) {
                val clientRec = syncRecords.firstOrNull { it.id == "presence_client" }
                val sponsorRec = syncRecords.firstOrNull { it.id == "presence_sponsor" }

                val clientTs = if (!isSponsorRole && myLastSyncSuccessAt > (clientRec?.createdAt ?: 0L)) {
                    myLastSyncSuccessAt
                } else {
                    clientRec?.createdAt ?: 0L
                }
                val sponsorTs = if (isSponsorRole && myLastSyncSuccessAt > (sponsorRec?.createdAt ?: 0L)) {
                    myLastSyncSuccessAt
                } else {
                    sponsorRec?.createdAt ?: 0L
                }

                val isClientOnline = clientTs > 0L && (nowMillis - clientTs) <= 45_000L
                val isSponsorOnline = sponsorTs > 0L && (nowMillis - sponsorTs) <= 45_000L

                val clientTimeText = remember(clientTs) {
                    if (clientTs <= 0L) "—" else SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(clientTs))
                }
                val sponsorTimeText = remember(sponsorTs) {
                    if (sponsorTs <= 0L) "—" else SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(sponsorTs))
                }

                val clientTelemetry = remember(clientRec?.description) {
                    parseTelemetryFromJson(clientRec?.description ?: "")
                }
                val sponsorTelemetry = remember(sponsorRec?.description) {
                    parseTelemetryFromJson(sponsorRec?.description ?: "")
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Баланс: $totalBalanceRub ₽",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Box {
                        TextButton(onClick = { showServiceMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Сервис", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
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
                                val themeLabel = when (darkThemeMode) {
                                    1 -> "Тема: Светлая"
                                    2 -> "Тема: Тёмная"
                                    else -> "Тема: Авто"
                                }
                                DropdownMenuItem(
                                    text = { Text(themeLabel) },
                                    onClick = {
                                        showServiceMenu = false
                                        onCycleThemeMode()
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
                                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    text = { Text("Личный сейф") },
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Плашка Клиента
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = isSponsorRole && clientTs > 0L) {
                                showPartnerTelemetryDialog = true
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (isClientOnline) Color(0xFF2E7D32) else MaterialTheme.colorScheme.outline)
                            )
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Клиент",
                                tint = if (isClientOnline) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = clientTimeText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            val cBat = clientRec?.rewardRub
                            if (cBat != null && clientTs > 0L) {
                                val cCharge = if (clientTelemetry?.isCharging == true) "⚡" else ""
                                Text(
                                    text = "$cBat%$cCharge",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (cBat <= 15) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Плашка Спонсора
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isSponsorRole && sponsorTs > 0L) {
                                showPartnerTelemetryDialog = true
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (isSponsorOnline) Color(0xFF2E7D32) else MaterialTheme.colorScheme.outline)
                            )
                            Icon(
                                imageVector = Icons.Rounded.WorkspacePremium,
                                contentDescription = "Спонсор",
                                tint = if (isSponsorOnline) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = sponsorTimeText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            val sBat = sponsorRec?.rewardRub
                            if (sBat != null && sponsorTs > 0L) {
                                val sCharge = if (sponsorTelemetry?.isCharging == true) "⚡" else ""
                                Text(
                                    text = "$sBat%$sCharge",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sBat <= 15) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (!isSponsorRole && totalDayCount > 0) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Прогресс дня",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$completedDayCount из $totalDayCount",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { dayProgressRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }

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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(displayedTasks, key = { it.id }) { task ->
                            val isSkipped = task.id in skippedTodayIds
                            val remainingTimerMs = (task.timerEndAt - nowMillis).coerceAtLeast(0L)
                            val isTimerRunning = remainingTimerMs > 0L
                            val isDone = task.isCompleted

                            val seenMark = if (task.isReportTask && task.isRemoteSeen) " ✓✓" else ""
                            val activeTimerText = when {
                                task.hasReportForReview -> "Проверить"
                                task.isRemoteUploading -> "Фото загружается..."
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
                                groupName = task.group,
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

                    val allTasksDoneForPayout = allActiveTasksForDay.isNotEmpty() && allActiveTasksForDay.all { t ->
                        t.isCompleted
                    }

                    if (totalBalanceRub > 0 && allTasksDoneForPayout) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .animateContentSize()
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
                            shape = RoundedCornerShape(16.dp),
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
            title = { Text(task.title, fontWeight = FontWeight.Bold) },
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
                                shape = RoundedCornerShape(12.dp),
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
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null)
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
                            shape = RoundedCornerShape(12.dp),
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
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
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
                                    shape = RoundedCornerShape(12.dp),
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
                                shape = RoundedCornerShape(12.dp),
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
                                shape = RoundedCornerShape(12.dp),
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
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Не сейчас")
                        }
                        if (!task.isGolden) {
                            OutlinedButton(
                            onClick = { taskForAction = null },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Не сейчас")
                        }
                        OutlinedButton(
                            onClick = {
                                skipTaskForToday(task.id)
                                taskForAction = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Не сегодня")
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
                title = { Text("Проверка: ${task.title}", fontWeight = FontWeight.Bold) },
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
                                    shape = RoundedCornerShape(12.dp),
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
                        },
                        shape = RoundedCornerShape(12.dp)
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
                        shape = RoundedCornerShape(12.dp),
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
            title = { Text(task.title, fontWeight = FontWeight.Bold) },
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
                    shape = RoundedCornerShape(12.dp),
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

    if (showPartnerTelemetryDialog) {
        val partnerId = if (isSponsorRole) "presence_client" else "presence_sponsor"
        val partnerName = if (isSponsorRole) "Клиента" else "Спонсора"
        val partnerRec = syncRecords.firstOrNull { it.id == partnerId }
        val tel = parseTelemetryFromJson(partnerRec?.description ?: "")

        AlertDialog(
            onDismissRequest = { showPartnerTelemetryDialog = false },
            title = { Text("Состояние $partnerName", fontWeight = FontWeight.Bold) },
            text = {
                if (tel == null) {
                    Text("Подробные данные появятся после следующего обновления устройства $partnerName.")
                } else {
                    val screenDuration = if (tel.screenStateSince > 0L) {
                        formatDurationShort(nowMillis - tel.screenStateSince)
                    } else {
                        "неизвестно"
                    }
                    val screenLabel = when (tel.screenState) {
                        "off" -> "Экран выключен ($screenDuration)"
                        "locked" -> "Экран блокировки ($screenDuration)"
                        else -> "Разблокирован ($screenDuration)"
                    }
                    val chargeLabel = if (tel.isCharging) "На зарядке (${tel.batteryPercent}%)" else "От батареи (${tel.batteryPercent}%)"
                    val soundLabel = when (tel.ringerMode) {
                        "silent" -> "Без звука"
                        "vibrate" -> "Только вибрация"
                        else -> "Звук включён"
                    }
                    val netLabel = when (tel.networkType) {
                        "wifi" -> "Wi-Fi"
                        "mobile" -> "Мобильный интернет"
                        "none" -> "Нет сети"
                        else -> "Другое подключение"
                    }
                    val stepsLabel = if (tel.stepsToday >= 0) "${tel.stepsToday} шагов" else "Нет данных (не выдано разрешение)"

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("📱 Экран: $screenLabel", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("🔋 Питание: $chargeLabel", style = MaterialTheme.typography.bodyMedium)
                        Text("🔔 Звук: $soundLabel", style = MaterialTheme.typography.bodyMedium)
                        Text("🌐 Сеть: $netLabel", style = MaterialTheme.typography.bodyMedium)
                        Text("👟 Активность: $stepsLabel", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPartnerTelemetryDialog = false }) {
                    Text("Закрыть", fontWeight = FontWeight.Bold)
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
                        ActivityCompat.requestPermissions(act, arrayOf(Manifest.permission.CAMERA), 2003)
                        Toast.makeText(act, "Разрешите доступ к камере и нажмите ещё раз", Toast.LENGTH_SHORT).show()
                        return@PersonalVaultScreen
                    }
                    val file = File(act.cacheDir, "vault_tmp_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(act, "${act.packageName}.fileprovider", file)
                    MainActivity.pendingVaultCameraFile = file
                    MainActivity.vaultIsPickingMediaState.value = true
                    val camIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                        putExtra(MediaStore.EXTRA_OUTPUT, uri)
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
                        setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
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
fun TaskCard(
    title: String,
    groupName: String,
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
        val targetBg = when {
            hasReportForReview -> TaskStatusColors.reviewBg()
            isGolden && !isDone && !isSkipped -> TaskStatusColors.goldenBgStart()
            isSkipped -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            isTimerRunning -> TaskStatusColors.runningBg()
            isDone -> TaskStatusColors.doneBg()
            else -> MaterialTheme.colorScheme.surface
        }
        val animatedBg by animateColorAsState(targetValue = targetBg, label = "card_bg")
    
        val targetBorder = when {
            hasReportForReview -> TaskStatusColors.reviewAccent()
            isGolden && !isDone && !isSkipped -> TaskStatusColors.goldenAccent()
            isSkipped -> MaterialTheme.colorScheme.outlineVariant
            isTimerRunning -> TaskStatusColors.runningAccent()
            isDone -> TaskStatusColors.doneAccent()
            else -> MaterialTheme.colorScheme.outlineVariant
        }
        val animatedBorder by animateColorAsState(targetValue = targetBorder, label = "card_border")
    
        val badgeColor = when {
            hasReportForReview -> TaskStatusColors.reviewAccent()
            isGolden && !isDone && !isSkipped -> TaskStatusColors.goldenAccent()
            isSkipped -> MaterialTheme.colorScheme.onSurfaceVariant
            isTimerRunning -> TaskStatusColors.runningAccent()
            isDone -> TaskStatusColors.doneAccent()
            else -> MaterialTheme.colorScheme.primary
        }
    
        val contentColor = if (isSkipped) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    
        val statusIcon = when {
            hasReportForReview -> Icons.Rounded.RateReview
            isGolden && !isDone && !isSkipped -> Icons.Rounded.Star
            isTimerRunning -> Icons.Rounded.Schedule
            isDone -> Icons.Rounded.CheckCircle
            isReportCard -> Icons.Rounded.Assignment
            else -> null
        }
    
        val cardShape = RoundedCornerShape(16.dp)
        val goldenGradient = if (isGolden && !isDone && !isSkipped) {
            Brush.horizontalGradient(
                listOf(TaskStatusColors.goldenBgStart(), TaskStatusColors.goldenBgEnd())
            )
        } else null
    
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .clickable(enabled = !isSkipped) { onClick() },
            shape = cardShape,
            border = BorderStroke(if (isGolden || hasReportForReview || isTimerRunning) 1.5.dp else 1.dp, animatedBorder),
            colors = CardDefaults.cardColors(
                containerColor = if (goldenGradient != null) Color.Transparent else animatedBg
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isSkipped) 0.dp else 2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (goldenGradient != null) Modifier.background(goldenGradient) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (statusIcon != null && !isSkipped) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }
    
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isGolden || hasReportForReview) FontWeight.Bold else FontWeight.SemiBold,
                        color = contentColor
                    )
                    if (groupName.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = groupName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
    
                Spacer(modifier = Modifier.width(12.dp))
    
                Column(horizontalAlignment = Alignment.End) {
                    if (timerText != null && !isSkipped) {
                        Text(
                            text = timerText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (timerText == null && !isDone && !isSkipped) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Запустить",
                                tint = badgeColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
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
    }
