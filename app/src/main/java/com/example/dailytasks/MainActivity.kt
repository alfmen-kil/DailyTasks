package com.example.dailytasks

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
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
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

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
                        it.isRemote && (it.id in todayRemoteTaskIds || it.isPinnedScheduledActive()) &&
                            !it.isCompleted && it.expectsLocation() && !it.hasReportForReview && it.timerEndAt > 0L
                    } ?: updatedList.firstOrNull {
                        it.isRemote && (it.id in todayRemoteTaskIds || it.isPinnedScheduledActive()) &&
                            !it.isCompleted && it.expectsLocation() && !it.hasReportForReview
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
                // 3. Входящие фотоотчёты (для карточек БЕЗ слова "Геопозиция")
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
