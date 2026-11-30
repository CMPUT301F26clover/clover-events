package com.example.camp_serve.ui.entrant.reserve

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.data.WinsRepository
import com.example.camp_serve.data.sampleOffer
import com.example.camp_serve.model.CampsiteOffer
import com.example.camp_serve.model.Reservation
import com.example.camp_serve.model.StayDates
import com.example.camp_serve.service.NotificationService
import com.example.camp_serve.service.notifyQuietly
import com.example.camp_serve.ui.theme.CampserveTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/*
 * ReserveScreen.kt
 * The screen a lottery winner opens from My Wins: choose a campsite (any campsite in
 * the lottery, from any owner), choose the nights from the dates still free, accept the
 * campsite rules, then reserve or decline the win.
 * Reserving saves the reservation, sends a confirmation notification and
 * opens the confirmation screen, where it can be downloaded as a CSV.
 * Outstanding issues: none.
 */

/**
 * Loads one win and shows [ReserveScreen]. Reserving and declining are saved through
 * [winsRepository].
 *
 * @param winsRepository loads the win and saves the answer
 * @param lotteryId the lottery that was won
 * @param entrantId id of the signed-in entrant
 * @param entrantRepository loads the entrant's name for the reservation
 * @param notificationService sends the confirmation notification; none is sent when null
 * @param onReserved called with the saved reservation
 * @param onDeclined called after the win is declined
 * @param onBack called when the entrant taps Back
 */
@Composable
fun ReserveRoute(
    winsRepository: WinsRepository,
    lotteryId: String,
    entrantId: String,
    entrantRepository: EntrantRepository,
    modifier: Modifier = Modifier,
    notificationService: NotificationService? = null,
    onReserved: (Reservation) -> Unit = {},
    onDeclined: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var offers by remember { mutableStateOf<List<CampsiteOffer>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(lotteryId, entrantId) {
        try {
            offers = winsRepository.getWins(entrantId).filter { it.lotteryId == lotteryId }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            loadFailed = true
        }
    }

    val loaded = offers
    when {
        loadFailed -> Message("Could not load this win. Check your connection and try again.", modifier)
        loaded == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        loaded.isEmpty() -> Message("This win is no longer available.", modifier)
        else -> ReserveScreen(
            offers = loaded,
            busy = saving,
            error = error,
            modifier = modifier,
            onBack = onBack,
            onReserve = { offer, stay ->
                saving = true
                error = null
                scope.launch {
                    try {
                        val name = entrantRepository.getEntrant().name.trim()
                        if (name.isBlank()) {
                            error = "Add your name in your profile before reserving."
                            return@launch
                        }
                        val reservation = winsRepository.reserve(offer, stay, entrantId, name)
                        notificationService?.let { notifyQuietly(reservation, it) }
                        onReserved(reservation)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: IllegalStateException) {
                        error = e.message ?: "Could not reserve. Please try again."
                    } catch (_: Exception) {
                        error = "Could not save your reservation. Check your connection and try again."
                    } finally {
                        saving = false
                    }
                }
            },
            onDecline = {
                saving = true
                error = null
                scope.launch {
                    try {
                        winsRepository.declineWin(lotteryId, entrantId)
                        onDeclined()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: IllegalStateException) {
                        error = e.message ?: "Could not decline. Please try again."
                    } catch (_: Exception) {
                        error = "Could not save your answer. Check your connection and try again."
                    } finally {
                        saving = false
                    }
                }
            }
        )
    }
}

/**
 * The Reserve form, like the storyboard: campsites to choose from, the free nights of
 * the chosen campsite, a summary, the rules with an "I agree" checkbox, and Decline and
 * Reserve buttons. Reserve stays disabled until [canReserve] allows it.
 *
 * Nights are picked by tapping the first night, then the last night.
 *
 * @param offers one offer per campsite in the win
 * @param onReserve called with the chosen campsite and stay
 * @param onDecline called when the entrant declines the win
 * @param busy true while saving, which disables both buttons
 * @param error message to show, or null
 * @param now current time, used to check the booking period
 * @param onBack called when the entrant taps Back; no Back button when null
 */
@Composable
fun ReserveScreen(
    offers: List<CampsiteOffer>,
    onReserve: (CampsiteOffer, StayDates) -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    error: String? = null,
    now: Long = System.currentTimeMillis(),
    onBack: (() -> Unit)? = null
) {
    var chosenId by remember(offers) { mutableStateOf(offers.singleOrNull()?.id) }
    var first by remember(chosenId) { mutableStateOf<String?>(null) }
    var last by remember(chosenId) { mutableStateOf<String?>(null) }
    var accepted by remember { mutableStateOf(false) }
    val chosen = offers.firstOrNull { it.id == chosenId }
    val stay = pickedStay(first, last)
    val note = offers.firstOrNull()?.let { bookingNote(it, now) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
            Text("Reserve", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        }
        note?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        SectionTitle(if (offers.size > 1) "Choose a campsite" else "Campsite")
        offers.forEach { offer ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("campsite-${offer.campsiteId}")
                    .selectable(selected = offer.id == chosenId, role = Role.RadioButton, onClick = { chosenId = offer.id })
            ) {
                RadioButton(selected = offer.id == chosenId, onClick = null)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(offer.campsite, fontWeight = FontWeight.Bold)
                    val details = listOfNotNull(
                        if (offer.price > 0) "$" + String.format(java.util.Locale.US, "%.0f", offer.price) + "/night" else null,
                        when (offer.availableDates.size) {
                            0 -> "no nights left"
                            1 -> "1 night free"
                            else -> "${offer.availableDates.size} nights free"
                        }
                    )
                    Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (chosen != null) {
            HorizontalDivider()
            SectionTitle("Available dates")
            val free = chosen.availableDates.map { it.startDate }
            if (free.isEmpty()) {
                Text("No free nights are left at this campsite. Choose another campsite or decline.")
            } else {
                Text("Tap your first night, then your last night.", style = MaterialTheme.typography.bodySmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    free.forEach { night ->
                        val inStay = stay != null && night >= stay.startDate && night <= stay.endDate
                        FilterChip(
                            selected = inStay,
                            onClick = {
                                val picked = pickNight(first, last, night, free)
                                first = picked.first
                                last = picked.second
                            },
                            label = { Text(night) },
                            modifier = Modifier.testTag("night-$night")
                        )
                    }
                }
            }
        }

        if (chosen != null && stay != null) {
            HorizontalDivider()
            SectionTitle("Summary")
            Text(staySummary(chosen, stay))
        }

        HorizontalDivider()
        SectionTitle("Rules and policies")
        Text(chosen?.rules?.ifBlank { null } ?: "The campsite owner hasn't added any rules.")
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = accepted, role = Role.Checkbox, onValueChange = { accepted = it })
        ) {
            Checkbox(checked = accepted, onCheckedChange = null)
            Spacer(Modifier.width(8.dp))
            Text("I've read and agree to the campsite rules and regulations")
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            OutlinedButton(onClick = onDecline, enabled = !busy) { Text("Decline") }
            Spacer(Modifier.width(12.dp))
            Button(
                onClick = { if (chosen != null && stay != null) onReserve(chosen, stay) },
                enabled = !busy && canReserve(chosen, stay, accepted, now),
                modifier = Modifier.testTag("reserve-button")
            ) {
                Text(if (busy) "Saving…" else "Reserve")
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Message(text: String, modifier: Modifier) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(text) }
}

/** Preview of [ReserveScreen] for Android Studio's design view. */
@Preview(showBackground = true)
@Composable
private fun ReserveScreenPreview() {
    CampserveTheme {
        ReserveScreen(
            offers = listOf(sampleOffer, sampleOffer.copy(id = "2", campsiteId = "campsite-2", campsite = "Mountain View Site")),
            onReserve = { _, _ -> },
            onDecline = {}
        )
    }
}
