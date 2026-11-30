package com.example.camp_serve.ui.entrant.wins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.camp_serve.data.WinsRepository
import com.example.camp_serve.model.CampsiteOffer
import com.example.camp_serve.ui.entrant.reserve.bookingNote
import com.example.camp_serve.ui.entrant.reserve.groupByLottery
import com.example.camp_serve.ui.entrant.reserve.isBookingOpen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/*
 * MyWinsScreen.kt
 * "My Wins" tab: one card per lottery the entrant won and hasn't reserved or declined,
 * listing its campsites (from every owner in the lottery). "Choose campsite and dates"
 * opens the Reserve screen during the booking period, and
 * Decline gives the win up after a confirmation.
 * Outstanding issues: none.
 */

/**
 * Shows the entrant's wins, or a message if they have none.
 *
 * @param repository where the wins are loaded from and declined
 * @param entrantId the entrant's device id
 * @param onReserveClick called with the lottery's id when the entrant wants to reserve
 * @param now current time, used to check each booking period
 */
@Composable
fun MyWinsScreen(
    repository: WinsRepository,
    entrantId: String,
    onReserveClick: (String) -> Unit,
    now: Long = System.currentTimeMillis()
) {
    var wins by remember { mutableStateOf<List<List<CampsiteOffer>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var toDecline by remember { mutableStateOf<String?>(null) }
    var declining by remember { mutableStateOf(false) }
    var declineError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repository, entrantId) {
        try {
            wins = groupByLottery(repository.getWins(entrantId))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            loadError = true
        } finally {
            loading = false
        }
    }

    when {
        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        loadError -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Could not load your wins. Check your connection and reopen this screen.")
        }
        else -> Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("My Wins", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            declineError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (wins.isEmpty()) {
                Text("You don't have any lottery wins waiting for an answer.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(wins, key = { it.first().lotteryId }) { offers ->
                        WinCard(offers, now, onReserve = { onReserveClick(offers.first().lotteryId) },
                            onDecline = { toDecline = offers.first().lotteryId }, enabled = !declining)
                    }
                }
            }
        }
    }

    // confirm before declining, since a declined win can't be reserved later
    val lotteryId = toDecline
    if (lotteryId != null) {
        AlertDialog(
            onDismissRequest = { if (!declining) toDecline = null },
            title = { Text("Decline this win?") },
            text = { Text("You won't be able to reserve any campsite from this lottery afterwards.") },
            confirmButton = {
                TextButton(enabled = !declining, onClick = {
                    declining = true
                    declineError = null
                    scope.launch {
                        try {
                            repository.declineWin(lotteryId, entrantId)
                            wins = wins.filter { it.first().lotteryId != lotteryId }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            declineError = "Could not decline the win. Please try again."
                        } finally {
                            declining = false
                            toDecline = null
                        }
                    }
                }) { Text("Yes, decline") }
            },
            dismissButton = { TextButton(enabled = !declining, onClick = { toDecline = null }) { Text("Keep it") } }
        )
    }
}

/** One win: its campsites, booking period note and the two actions. */
@Composable
private fun WinCard(
    offers: List<CampsiteOffer>,
    now: Long,
    onReserve: () -> Unit,
    onDecline: () -> Unit,
    enabled: Boolean
) {
    val first = offers.first()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("You won!", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(offers.joinToString(", ") { it.campsite }, style = MaterialTheme.typography.titleLarge)
            Text(
                if (offers.size > 1) "Choose one of these ${offers.size} campsites and your dates."
                else "Choose your dates at this campsite."
            )
            bookingNote(first, now)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                OutlinedButton(onClick = onDecline, enabled = enabled) { Text("Decline") }
                Button(onClick = onReserve, enabled = enabled && isBookingOpen(first, now)) {
                    Text("Choose campsite and dates")
                }
            }
        }
    }
}
