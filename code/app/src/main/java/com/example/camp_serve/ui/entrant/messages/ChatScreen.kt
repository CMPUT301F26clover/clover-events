package com.example.camp_serve.ui.entrant.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.camp_serve.data.MessageLogRepository
import com.example.camp_serve.data.MessageRepository
import com.example.camp_serve.data.ReservationRecordRepository
import com.example.camp_serve.data.TempMessageRepo
import com.example.camp_serve.data.TempReservationRecordRepo
import com.example.camp_serve.model.Message
import com.example.camp_serve.model.MessageLog
import com.example.camp_serve.model.ROLE_ENTRANT
import com.example.camp_serve.model.ROLE_OWNER
import com.example.camp_serve.model.Reservation
import com.example.camp_serve.service.canMessage
import com.example.camp_serve.service.senderLabel
import com.example.camp_serve.service.validateMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/*
 * ChatScreen.kt
 * The chat about one reservation. Used by entrants to message the campsite
 * owner (US 01.14.01) and by owners to message the entrant (US 02.12.01).
 * Messages show up live. Empty messages are not sent. When an owner sends a
 * message it is also logged so admins can review it (US 03.12.01).
 * Outstanding issues: owner names are not stored on reservations, so the admin
 * log shows "Campsite owner" for the sender.
 */

/**
 * Chat screen for one reservation.
 *
 * @param reservationId id of the reservation the chat is about
 * @param viewerRole "entrant" or "owner", who is looking at the chat
 * @param viewerId the viewer's id; they must be the reservation's entrant or owner
 * @param reservationRepository where the reservation is loaded from
 * @param messageRepository where messages are loaded from and sent to
 * @param messageLogRepository where owner messages are logged for admins
 * @param onBack called when the back button is tapped
 */
@Composable
fun ChatScreen(
    reservationId: String,
    viewerRole: String,
    viewerId: String,
    reservationRepository: ReservationRecordRepository,
    messageRepository: MessageRepository,
    messageLogRepository: MessageLogRepository,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {}
) {
    var loading by remember { mutableStateOf(true) }
    var reservation by remember { mutableStateOf<Reservation?>(null) }
    var messages by remember { mutableStateOf<List<Message>>(emptyList()) }
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(reservationId) {
        reservation = reservationRepository.getReservation(reservationId)
        loading = false
    }

    // follow the chat so new messages appear right away
    LaunchedEffect(reservationId) {
        try {
            messageRepository.observeMessages(reservationId).collect { messages = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = "Could not load messages."
        }
    }

    // keep the newest message in view
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("< Back")
        }

        val current = reservation
        if (loading) {
            CircularProgressIndicator()
        } else if (current == null) {
            Text("Reservation not found.")
        } else if (!canMessage(current, viewerRole, viewerId)) {
            Text("You can only message about your own reservations.")
        } else {
            // title like the storyboard: the entrant's name for the owner
            var title = "Campsite owner"
            if (viewerRole == ROLE_OWNER) {
                title = current.entrantName
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = current.campsiteName + " - " + current.startDate + " to " + current.endDate,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (messages.isEmpty()) {
                Text("No messages yet.")
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f)
            ) {
                items(messages) { message ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = senderLabel(message, viewerRole),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(text = message.text)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                },
                label = { Text("Type a Message") },
                placeholder = { Text("Hello...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("message_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(onClick = {
                    val trimmed = text.trim()
                    val error = validateMessage(trimmed)
                    if (error != null) {
                        status = error
                    } else {
                        scope.launch {
                            try {
                                val now = System.currentTimeMillis()
                                messageRepository.sendMessage(
                                    Message(
                                        reservationId = current.id,
                                        campsiteId = current.campsiteId,
                                        campsiteName = current.campsiteName,
                                        entrantId = current.entrantId,
                                        entrantName = current.entrantName,
                                        ownerId = current.ownerId,
                                        senderRole = viewerRole,
                                        text = trimmed,
                                        sentAt = now
                                    )
                                )
                                // owner messages are also logged so admins can review them
                                if (viewerRole == ROLE_OWNER) {
                                    runCatching {
                                        messageLogRepository.addMessageLog(
                                            MessageLog(
                                                ownerId = current.ownerId,
                                                ownerName = "Campsite owner",
                                                entrantId = current.entrantId,
                                                entrantName = current.entrantName,
                                                campsite = current.campsiteName,
                                                content = trimmed,
                                                sentAt = now
                                            )
                                        )
                                    }

                                }
                                text = ""
                                status = "Message sent."
                            } catch (e: Exception) {
                                status = "Could not send your message. Try again."
                            }
                        }
                    }
                }) {
                    Text("Send")
                }
            }
        }

        if (status != "") {
            Text(status)
        }
    }
}

/** Does nothing. Only used so the previews below don't need Firestore. */
private class PreviewMessageLogRepo : MessageLogRepository {
    override suspend fun getAllMessageLogs(): List<MessageLog> = emptyList()
    override suspend fun addMessageLog(log: MessageLog) {}
}

/** Preview of [ChatScreen] as the campsite owner sees it for Android Studio's design view. */
@Preview(showBackground = true)
@Composable
fun ChatScreenOwnerPreview() {
    ChatScreen(
        reservationId = "res-01",
        viewerRole = ROLE_OWNER,
        viewerId = "fake-owner-01",
        reservationRepository = TempReservationRecordRepo(),
        messageRepository = TempMessageRepo(),
        messageLogRepository = PreviewMessageLogRepo()
    )
}

/** Preview of [ChatScreen] as the entrant sees it for Android Studio's design view. */
@Preview(showBackground = true)
@Composable
fun ChatScreenEntrantPreview() {
    ChatScreen(
        reservationId = "res-01",
        viewerRole = ROLE_ENTRANT,
        viewerId = "fake-id-01",
        reservationRepository = TempReservationRecordRepo(),
        messageRepository = TempMessageRepo(),
        messageLogRepository = PreviewMessageLogRepo()
    )
}