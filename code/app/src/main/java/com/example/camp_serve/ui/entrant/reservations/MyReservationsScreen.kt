package com.example.camp_serve.ui.entrant.reservations

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.camp_serve.data.ReservationRecordRepository
import com.example.camp_serve.data.TempReservationRecordRepo
import com.example.camp_serve.model.Reservation
import com.example.camp_serve.service.activeReservations
import com.example.camp_serve.service.cancelledReservations
import com.example.camp_serve.service.pastReservations
import com.example.camp_serve.service.todayString
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row

/*
 * MyReservationsScreen.kt
 * Shows an entrant their active reservations (US 01.06.01), their past
 * reservations (US 01.06.02) and cancelled ones. Tapping an active
 * reservation lets the entrant cancel it (US 01.07.01). Active and cancelled
 * ones have a button to view the confirmation (US 01.05.01), and past ones
 * have a button to rate and review the stay (US 01.13.01, US 01.13.02).
 * Outstanding issues: none.
 */

/**
 * Lists the entrant's reservations in three sections: active, past and cancelled.
 *
 * @param repository where reservations are loaded from and updated
 * @param entrantId the entrant's device id
 * @param today today's date as "YYYY-MM-DD" (tests can pass a fixed date)
 * @param onReservationClick called when the entrant taps a past reservation (opens rate / review)
 * @param onConfirmationClick called when the entrant taps "View confirmation"
 * @param onMessageClick called when the entrant taps "Message owner" on an active reservation
 */
@Composable
fun MyReservationsScreen(
    repository: ReservationRecordRepository,
    entrantId: String,
    modifier: Modifier = Modifier,
    today: String = todayString(),
    onReservationClick: (Reservation) -> Unit = {},
    onConfirmationClick: (Reservation) -> Unit = {},
    onMessageClick: (Reservation) -> Unit = {}
) {
    var loading by remember { mutableStateOf(true) }
    var allReservations by remember { mutableStateOf<List<Reservation>>(emptyList()) }
    val scope = rememberCoroutineScope()

    // the reservation the entrant tapped to cancel, null means no dialog
    var reservationToCancel by remember { mutableStateOf<Reservation?>(null) }

    // load this entrant's reservations when the screen opens
    LaunchedEffect(entrantId) {
        allReservations = repository.getReservationsForEntrant(entrantId)
        loading = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "My Reservations",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))

        if (loading) {
            CircularProgressIndicator()
        } else {
            val active = activeReservations(allReservations, today)
            val past = pastReservations(allReservations, today)
            val cancelled = cancelledReservations(allReservations)

            // active section (tap one to cancel it, or view its confirmation)
            Text(text = "Active", fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            if (active.isEmpty()) {
                Text("No active reservations.")
            } else {
                Text("Tap a reservation to cancel it.")
                Spacer(modifier = Modifier.height(8.dp))
                for (reservation in active) {
                    ReservationRow(
                        reservation,
                        onClick = { reservationToCancel = reservation },
                        buttonText = "View confirmation",
                        onButtonClick = { onConfirmationClick(reservation) },
                        secondButtonText = "Message owner",
                        onSecondButtonClick = { onMessageClick(reservation) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // past section (each one has a button to rate / review the stay)
            Text(text = "Past", fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            if (past.isEmpty()) {
                Text("No past reservations.")
            } else {
                for (reservation in past) {
                    ReservationRow(
                        reservation,
                        onClick = { onReservationClick(reservation) },
                        buttonText = "Rate / review this stay",
                        onButtonClick = { onReservationClick(reservation) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // cancelled section (cancelled by the entrant or rejected by the owner)
            Text(text = "Cancelled", fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            if (cancelled.isEmpty()) {
                Text("No cancelled reservations.")
            } else {
                for (reservation in cancelled) {
                    ReservationRow(
                        reservation,
                        buttonText = "View confirmation",
                        onButtonClick = { onConfirmationClick(reservation) }
                    )
                }
            }
        }

        // confirm before cancelling (US 01.07.01)
        val toCancel = reservationToCancel
        if (toCancel != null) {
            AlertDialog(
                onDismissRequest = { reservationToCancel = null },
                title = { Text("Cancel this reservation?") },
                text = { Text(toCancel.campsiteName + ", " + toCancel.startDate + " to " + toCancel.endDate) },
                confirmButton = {
                    TextButton(onClick = {
                        reservationToCancel = null
                        scope.launch {
                            repository.updateStatus(toCancel.id, "cancelled")
                            // reload so the screen shows the new status
                            allReservations = repository.getReservationsForEntrant(entrantId)
                        }
                    }) {
                        Text("Yes, cancel")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { reservationToCancel = null }) {
                        Text("Keep it")
                    }
                }
            )
        }
    }
}

/**
 * One reservation in a list: campsite name, dates and status.
 * Also used by the owner's reservation screens.
 *
 * @param reservation the reservation to show
 * @param showEntrant true to also show who booked it (owner screens)
 * @param onClick called when the row is tapped
 * @param buttonText text for an optional button under the details; null means no button
 * @param onButtonClick called when that button is tapped
 * @param secondButtonText text for an optional second button next to it; null means none
 * @param onSecondButtonClick called when the second button is tapped
 */
@Composable
fun ReservationRow(
    reservation: Reservation,
    showEntrant: Boolean = false,
    onClick: () -> Unit = {},
    buttonText: String? = null,
    onButtonClick: () -> Unit = {},
    secondButtonText: String? = null,
    onSecondButtonClick: () -> Unit = {}
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = reservation.campsiteName, fontWeight = FontWeight.Bold)
            Text(text = reservation.startDate + " to " + reservation.endDate)
            if (showEntrant) {
                Text(text = "Booked by: " + reservation.entrantName)
            }
            Text(text = "Status: " + reservation.status)
            // optional buttons, e.g. "View confirmation", "Message owner"
            if (buttonText != null || secondButtonText != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (buttonText != null) {
                        Button(onClick = onButtonClick) {
                            Text(buttonText)
                        }
                    }
                    if (secondButtonText != null) {
                        Button(onClick = onSecondButtonClick) {
                            Text(secondButtonText)
                        }
                    }
                }
            }
        }
    }
}

/** Preview of [MyReservationsScreen] for Android Studio's design view. */
@Preview(showBackground = true)
@Composable
fun MyReservationsScreenPreview() {
    MyReservationsScreen(
        repository = TempReservationRecordRepo(),
        entrantId = "fake-id-01",
        today = "2026-11-25"
    )
}