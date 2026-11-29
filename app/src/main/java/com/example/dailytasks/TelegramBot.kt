package com.example.dailytasks

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.util.UUID

data class IncomingTelegramBatch(
    val goldenTasks: List<TaskItem>,
    val downloadedPhotoPaths: List<String>,
    val locationUrls: List<String>
)

fun sendTelegramMessageSync(
    botToken: String,
    chatId: String,
    text: String,
    withMenuButton: Boolean = true
): Boolean {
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
            // Быстрый ввод Золотой карточки одной строкой: Название | Описание | Сумма | Таймер(или 1-100,3-300)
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
