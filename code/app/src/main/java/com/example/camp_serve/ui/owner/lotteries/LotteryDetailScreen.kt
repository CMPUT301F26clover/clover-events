package com.example.camp_serve.ui.owner.lotteries

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camp_serve.data.CampsiteRepository
import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.data.LotteryRepository
import com.example.camp_serve.data.OwnerRepository
import com.example.camp_serve.model.Lottery
import com.example.camp_serve.model.Owner
import com.example.camp_serve.model.WaitingList
import com.example.camp_serve.service.NotificationService
import com.example.camp_serve.ui.theme.CampPurple
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/*
 * LotteryDetailScreen.kt
 * One lottery as its owner sees it: its periods, number of winners and the live
 * waitlist of entrants with their names and when they joined (US 02.09.01),
 * plus the Edit Lottery option while it can still be edited,
 * and a Notify Waitlist option to notify everyone on it.
 * Shared lotteries are also shown to invited and partner owners (see SharedLottery.kt);
 * editing, drawing and notifying stay with the owner who created the lottery.
 */

/**
 * @param onEditClick called when the owner taps Edit Lottery
 * @param notificationService sends waitlist notifications; Notify Waitlist is hidden when null
 * @param campsiteRepository loads the viewer's campsites when they answer an invitation
 *   or change their campsites in a shared lottery
 * @param ownerRepository loads other owners' names for shared lotteries
 */
@Composable
fun LotteryDetailScreen(
    lotteryRepository: LotteryRepository,
    entrantRepository: EntrantRepository,
    ownerId: String,
    lotteryId: String,
    onEditClick: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    notificationService: NotificationService? = null,
    campsiteRepository: CampsiteRepository? = null,
    ownerRepository: OwnerRepository? = null
) {
    var lottery by remember { mutableStateOf<Lottery?>(null) }
    var notPartOfIt by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var names by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Live: re-emits whenever an entrant joins or leaves, or the settings change.
    LaunchedEffect(lotteryId, retry) {
        loading = true
        loadFailed = false
        try {
            lotteryRepository.observeLottery(lotteryId).collect {
                // the creator, partner owners and invited owners can open it
                lottery = it?.takeIf { saved -> saved.isParticipant(ownerId) || saved.isInvited(ownerId) }
                notPartOfIt = it != null && lottery == null // e.g. after declining or leaving
                loading = false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            loadFailed = true
            loading = false
        }
    }

    val current = lottery
    val entries: List<WaitingList.Entry> = remember(current) {
        current?.takeIf { it.isParticipant(ownerId) }
            ?.getWaitingList(ownerId)?.sortedBy { it.timestamp } ?: emptyList()
    }

    // other owners' names, only needed for shared lotteries
    var owners by remember { mutableStateOf<List<Owner>>(emptyList()) }
    val shared = current != null && (current.partnerOwnerIds.isNotEmpty() || current.invitedOwnerIds.isNotEmpty())
    LaunchedEffect(shared, ownerRepository) {
        if (!shared || ownerRepository == null) return@LaunchedEffect
        owners = try {
            ownerRepository.getAllOwners()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList() // names are optional
        }
    }

    // Look up names only for entrants we haven't seen yet.
    LaunchedEffect(entries.map { it.id }.toSet()) {
        val missing = entries.map { it.id }.filter { it !in names }
        if (missing.isEmpty()) return@LaunchedEffect
        try {
            val found = entrantRepository.getEntrantsByIds(missing).associate { it.id to it.name }
            names = names + missing.associateWith { found[it].orEmpty() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Names are optional; rows fall back to a placeholder.
        }
    }

    // Refresh the Edit button and status when registration opens or closes.
    LaunchedEffect(current?.registrationStart, current?.registrationEnd) {
        val lot = current ?: return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            val next = listOf(lot.registrationStart, lot.registrationEnd).filter { it > now }.minOrNull() ?: break
            delay(minOf(next - now, 60_000L).coerceAtLeast(1L).milliseconds)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        LotteryHeader(title = current?.title() ?: "Lottery", onBack = onBackClick)

        when {
            loading -> CenteredLoading()
            loadFailed -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Could not load the lottery. Check your connection and try again.", color = Color.Gray)
                TextButton(onClick = { retry++ }) { Text("Retry") }
            }
            current == null && notPartOfIt -> CenteredMessage("You are not part of this lottery.")
            current == null -> CenteredMessage("Lottery not found.")
            current.isInvited(ownerId) -> Column(Modifier.verticalScroll(rememberScrollState())) {
                LotterySummary(current, entries.size, now)
                SharedLotterySection(current, ownerId, lotteryRepository, campsiteRepository, owners, now)
            }
            else -> {
                LotterySummary(current, entries.size, now)
                SharedLotterySection(current, ownerId, lotteryRepository, campsiteRepository, owners, now)

                Text(
                    text = "Waitlist (${entries.size})",
                    color = CampPurple,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp)
                )

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (entries.isEmpty()) {
                        Text(
                            "No entrants have joined the waitlist yet.",
                            color = Color.Gray,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp)
                        )
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                                WaitlistRow(
                                    name = names[entry.id].orEmpty(),
                                    joinedAt = entry.timestamp,
                                    isWinner = entry.id in current.winnerIds,
                                    shaded = index % 2 == 0
                                )
                            }
                        }
                    }
                }

                // notify everyone on the waitlist
                if (notificationService != null && current.ownerId == ownerId) {
                    NotifyWaitlistSection(current, ownerId, notificationService)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (current.ownerId != ownerId) {
                        // partner owners change only their campsites, above
                    } else if (current.isEditable(now)) {
                        PillButton("Edit Lottery", onClick = { onEditClick(current.id) })
                    } else {
                        Text(
                            "Registration has closed, so this lottery can no longer be edited.",
                            color = Color.Gray,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

/** The light purple block at the top: periods, winners, waitlist size and status. */
@Composable
private fun LotterySummary(lottery: Lottery, entrants: Int, now: Long) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LotteryRowTint)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        InfoLine("Registration", LotteryDates.formatPeriod(lottery.registrationStart, lottery.registrationEnd))
        InfoLine("Booking", LotteryDates.formatPeriod(lottery.bookingStart, lottery.bookingEnd))
        InfoLine("Winners", lottery.winnerCount.toString())
        InfoLine(
            "Waitlist",
            lottery.waitlistCapacity?.let { "$entrants of $it" } ?: "$entrants (no limit)"
        )
        InfoLine("Status", lottery.statusText(now))
        Spacer(Modifier.height(6.dp))
        Text(
            "Winners are drawn automatically when registration closes.",
            fontSize = 12.sp,
            color = Color.Gray
        )
    }
}

/** One entrant on the waitlist: name and when they joined. */
@Composable
private fun WaitlistRow(name: String, joinedAt: Long, isWinner: Boolean, shaded: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (shaded) LotteryRowTint else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name.ifBlank { "Unnamed entrant" }, fontSize = 15.sp)
            Text(
                "Joined ${LotteryDates.formatInstant(joinedAt)}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isWinner) {
            Icon(
                Icons.Outlined.EmojiEvents,
                contentDescription = null,
                tint = CampPurple,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text("Winner", color = CampPurple, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
