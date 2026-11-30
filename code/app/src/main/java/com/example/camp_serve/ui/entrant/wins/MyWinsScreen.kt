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

@Composable
fun MyWinsScreen(
    repository: WinsRepository,
    entrantId: String,
    onReserveClick: (CampsiteOffer) -> Unit
) {
    var wins by remember { mutableStateOf<List<CampsiteOffer>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        wins = repository.getWins(entrantId)
        loading = false
    }

    if (loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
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
                    Text("Available Dates:", style = MaterialTheme.typography.titleSmall)
                    offer.availableDates.forEach { date ->
                        Text("• ${date.label}")
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // #15: Decline a winning opportunity
                        OutlinedButton(
                            onClick = {
                                // In a real app, we'd launch a coroutine to call repository.declineWin(offer.id)
                                // For now, we'll just remove it from the local list
                                wins = wins.filter { it.id != offer.id }
                            }
                        ) {
                            Text("Decline")
                        }

                        // #14: Choose among multiple wins
                        Button(onClick = { onReserveClick(offer) }) {
                            Text("Reserve")
                        }
                    }
                }
            }
        }
    }
}