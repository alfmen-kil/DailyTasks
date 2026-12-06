package com.example.dailytasks

import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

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
        mutableStateOf(TextFieldValue(""))
    }
    var isSending by remember { mutableStateOf(false) }

    val chatMessages = remember(records) {
        records.filter { it.itemType == "chat" }.asReversed()
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val listState = rememberLazyListState()

    val partnerReadDocId = if (senderName == "Спонсор") "chat_read_client" else "chat_read_sponsor"
    val partnerLastReadAt = records.firstOrNull { it.id == partnerReadDocId }?.createdAt ?: 0L

    val newestMessageId = chatMessages.firstOrNull()?.id
    LaunchedEffect(newestMessageId) {
        if (newestMessageId != null && listState.firstVisibleItemIndex <= 1) {
            listState.scrollToItem(0)
        }
    }

    Column(modifier = modifier) {
        LazyColumn(
            state = listState,
            reverseLayout = true,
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

                val bubbleShape = if (isMine) {
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = 4.dp
                    )
                } else {
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = 4.dp,
                        bottomEnd = 18.dp
                    )
                }

                val bubbleBg = if (isMine) TaskStatusColors.myBubbleBg() else TaskStatusColors.partnerBubbleBg()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = bubbleShape,
                        color = bubbleBg,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(0.82f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = msg.title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = msg.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = timeFmt.format(Date(msg.createdAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isMine) {
                                    Text(
                                        text = if (isReadByPartner) "  ✓✓" else "  ✓",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isReadByPartner) Color(0xFF0288D1) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = messageField,
                onValueChange = { messageField = it },
                placeholder = { Text("Сообщение...") },
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    autoCorrect = true,
                    keyboardType = KeyboardType.Text
                ),
                modifier = Modifier.weight(1f),
                maxLines = 3
            )
            FilledIconButton(
                onClick = {
                    val clean = messageField.text.trim()
                    if (clean.isEmpty()) return@FilledIconButton
                    val sbUrl = prefs.getString("sb_url", "") ?: ""
                    val sbKey = prefs.getString("sb_key", "") ?: ""
                    if (sbUrl.isBlank() || sbKey.isBlank()) {
                        Toast.makeText(context, "Настройте Supabase в меню Сервис!", Toast.LENGTH_SHORT).show()
                        return@FilledIconButton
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
                    messageField = TextFieldValue("")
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
                enabled = !isSending,
                shape = CircleShape,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Отправить")
            }
        }
    }
}
