package com.example.dailytasks

import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
    var messageField by remember { mutableStateOf(TextFieldValue("")) }
    var isSending by remember { mutableStateOf(false) }

    val chatMessages = records.filter { it.itemType == "chat" }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val listState = rememberLazyListState()

    val partnerReadDocId = if (senderName == "Спонсор") "chat_read_client" else "chat_read_sponsor"
    val partnerLastReadAt = records.firstOrNull { it.id == partnerReadDocId }?.createdAt ?: 0L

    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    Column(modifier = modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (chatMessages.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Сообщений пока нет. Напишите первым!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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

                val bubbleColor = if (isMine) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }

                val bubbleTextColor = if (isMine) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = bubbleShape,
                        color = bubbleColor,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isMine) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            }
                        ),
                        shadowElevation = 1.dp,
                        modifier = Modifier.widthIn(min = 96.dp, max = 290.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            if (!isMine) {
                                Text(
                                    text = msg.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                            }

                            Text(
                                text = msg.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = bubbleTextColor
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.align(Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = timeFmt.format(Date(msg.createdAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = bubbleTextColor.copy(alpha = 0.7f)
                                )
                                if (isMine) {
                                    Icon(
                                        imageVector = if (isReadByPartner) Icons.Default.DoneAll else Icons.Default.Check,
                                        contentDescription = if (isReadByPartner) "Прочитано" else "Отправлено",
                                        tint = if (isReadByPartner) Color(0xFF0288D1) else bubbleTextColor.copy(alpha = 0.7f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = messageField,
                    onValueChange = { messageField = it },
                    placeholder = { Text("Сообщение...") },
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        autoCorrect = true,
                        keyboardType = KeyboardType.Text
                    ),
                    modifier = Modifier.weight(1f),
                    maxLines = 4
                )

                IconButton(
                    onClick = {
                        val clean = messageField.text.trim()
                        if (clean.isEmpty()) return@IconButton
                        val sbUrl = prefs.getString("sb_url", "") ?: ""
                        val sbKey = prefs.getString("sb_key", "") ?: ""
                        if (sbUrl.isBlank() || sbKey.isBlank()) {
                            Toast.makeText(context, "Настройте Supabase в меню Сервис!", Toast.LENGTH_SHORT).show()
                            return@IconButton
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
                    enabled = !isSending && messageField.text.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Отправить",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
