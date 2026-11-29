package com.example.camp_serve.ui.owner.lotteries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camp_serve.model.Lottery
import com.example.camp_serve.model.NotificationStatus
import com.example.camp_serve.service.NotificationService
import com.example.camp_serve.ui.theme.CampPurple
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/*
 * NotifyWaitlist.kt
 * Lets a campsite owner send a notification to everyone on one of their lotteries'
 * waitlists. An empty notification shows an error and is not sent;
 * entrants who turned notifications off don't receive it. The notification is saved so
 * the owner can review it later, and a confirmation is shown after sending.
 * Outstanding issues: none.
 */

/**
 * "Notify Waitlist" button, its notification dialog and the confirmation after sending.
 *
 * @param lottery the lottery, loaded with its waitlist
 * @param ownerId the owner viewing it
 * @param notificationService sends the notification
 */
@Composable
fun NotifyWaitlistSection(
    lottery: Lottery,
    ownerId: String,
    notificationService: NotificationService,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var composing by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmation by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PillButton(
            "Notify Waitlist",
            onClick = {
                error = null
                confirmation = null
                composing = true
            }
        )
        confirmation?.let {
            Text(it, color = CampPurple, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }

    if (composing) {
        NotifyWaitlistDialog(
            sending = sending,
            error = error,
            onDismiss = { if (!sending) composing = false },
            onSend = { message ->
                if (message.isBlank()) {
                    error = NotificationService.EMPTY_NOTIFICATION
                    return@NotifyWaitlistDialog
                }
                if (lottery.getWaitingList(ownerId).isEmpty()) {
                    error = NO_ONE_ON_WAITLIST
                    return@NotifyWaitlistDialog
                }
                sending = true
                error = null
                scope.launch {
                    try {
                        val sent = notificationService.sendToWaitlist(lottery, ownerId, message)
                        confirmation = sentConfirmation(
                            delivered = sent.count { it.status == NotificationStatus.SENT },
                            optedOut = sent.count { it.status == NotificationStatus.OPTED_OUT }
                        )
                        composing = false
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: IllegalArgumentException) {
                        error = e.message
                    } catch (_: Exception) {
                        error = "Could not send. Check your connection and try again."
                    } finally {
                        sending = false
                    }
                }
            }
        )
    }
}

/** Error shown when no one has joined the waitlist yet. */
const val NO_ONE_ON_WAITLIST = "No one has joined the waitlist yet."

/** Confirmation shown after the owner sends a waitlist notification. */
fun sentConfirmation(delivered: Int, optedOut: Int): String {
    val sent = "Notification sent to $delivered ${if (delivered == 1) "entrant" else "entrants"}."
    return if (optedOut == 0) sent
    else "$sent $optedOut opted out of notifications and did not receive it."
}

/** Lets the owner write the notification. */
@Composable
private fun NotifyWaitlistDialog(
    sending: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit
) {
    var message by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notify waitlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Everyone on this lottery's waitlist will get this notification, " +
                        "except entrants who turned notifications off.",
                    fontSize = 13.sp,
                    color = Color.Gray
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    placeholder = { Text("Write a notification") },
                    isError = error != null,
                    shape = RoundedCornerShape(8.dp),
                    colors = lotteryFieldColors(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp)
                )
                FieldError(error)
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { onSend(message) }, enabled = !sending) {
                Text(if (sending) "Sending…" else "Send")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !sending) { Text("Cancel") }
        }
    )
}
