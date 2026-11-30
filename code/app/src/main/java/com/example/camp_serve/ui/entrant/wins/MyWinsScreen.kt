package com.example.camp_serve.ui.entrant.wins

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.camp_serve.data.WinsRepository
import com.example.camp_serve.model.CampsiteOffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/*
 * MyWinsScreen.kt
 * "My Wins" tab: the entrant's lottery wins, configured campsite dates and a
 * Decline button. The Reserve button is optional.
 * Outstanding issues: online booking is disabled and dates are not checked
 * against existing reservations.
 */

/**
 * Shows the entrant's wins, or a message if they have none.
 *
 * @param repository where the wins are loaded from
 * @param entrantId the entrant's device id
 * @param bookingEnabled whether reservation is available
 * @param onReserveClick called with the offer when the entrant taps Reserve
 */
@Composable
fun MyWinsScreen(
    repository: WinsRepository,
    entrantId: String,
    bookingEnabled: Boolean = true,
    onReserveClick: (CampsiteOffer) -> Unit
) {
    var wins by remember { mutableStateOf<List<CampsiteOffer>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    var decliningId by remember { mutableStateOf<String?>(null) }
    var declineError by remember { mutableStateOf<String?>(null) }

    var loadError by remember { mutableStateOf(false) }
    LaunchedEffect(repository, entrantId) {
        try {
            wins = repository.getWins(entrantId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            loadError = true
        } finally {
            loading = false
        }
    }

    if (loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (loadError) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Could not load your wins. Check your connection and reopen this screen.")
        }
        return
    }

    if (wins.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("You don't have any active lottery wins.")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(wins) { offer ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(offer.campsite, style = MaterialTheme.typography.titleLarge)

                    Spacer(modifier = Modifier.height(8.dp))

                    // #13: View dates available to a winner
                    Text(if (bookingEnabled) "Available Dates:" else "Campsite dates (availability not checked):", style = MaterialTheme.typography.titleSmall)
                    offer.availableDates.forEach { date ->
                        Text("• ${if (date.startDate == date.endDate) date.startDate else date.label}")
                    }

                    if (offer.availableDates.isEmpty()) Text("No campsite dates have been set.")
                    Spacer(modifier = Modifier.height(16.dp))

                    if (!bookingEnabled) {
                        Text("Online booking is not available yet.")
                    }
                    declineError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // #15: Decline a winning opportunity
                        OutlinedButton(
                            enabled = decliningId == null,
                            onClick = {
                                decliningId = offer.id
                                declineError = null
                                scope.launch {
                                    try {
                                        repository.declineWin(offer.id, entrantId)
                                        wins = wins.filter { it.id != offer.id }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        declineError = "Could not decline the offer. Please try again."
                                    } finally {
                                        decliningId = null
                                    }
                                }
                            }
                        ) {
                            Text(if (decliningId == offer.id) "Declining…" else "Decline")
                        }

                        // #14: Choose among multiple wins
                        if (bookingEnabled) Button(onClick = { onReserveClick(offer) }) {
                            Text("Reserve")
                        }
                    }
                }
            }
        }
    }
}