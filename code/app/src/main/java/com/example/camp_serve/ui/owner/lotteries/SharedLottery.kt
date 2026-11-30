package com.example.camp_serve.ui.owner.lotteries

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camp_serve.data.CampsiteRepository
import com.example.camp_serve.data.LotteryRepository
import com.example.camp_serve.model.Campsite
import com.example.camp_serve.model.Lottery
import com.example.camp_serve.model.Owner
import com.example.camp_serve.ui.theme.CampPurple
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/*
 * SharedLottery.kt
 * Shared lotteries, where several campsite owners list campsites in one lottery:
 * the "Invite Other Campsite Owners" part of the lottery form, the invitation an
 * invited owner accepts (choosing their campsites) or declines, and the section where
 * a partner owner changes which of their own campsites are listed.
 * Every campsite in a shared lottery uses the same waiting list.
 * Outstanding issues: owners are listed by the name on their profile, so owners who
 * haven't filled in a name show as "Owner" with the start of their id.
 */

/** Name shown for an owner in invite lists. */
internal fun ownerLabel(owner: Owner): String =
    owner.name.ifBlank { "Owner ${owner.id.take(6)}" }

/** Name shown for an owner id, using the loaded owners when available. */
internal fun ownerLabel(ownerId: String, owners: List<Owner>): String =
    owners.firstOrNull { it.id == ownerId }?.let { ownerLabel(it) } ?: "Owner ${ownerId.take(6)}"

/**
 * Checkboxes for inviting other campsite owners to list their campsites in the lottery.
 *
 * @param owners every other campsite owner
 * @param selected owners ticked to be invited
 * @param partnerIds owners who already accepted; shown as joined and can't be unticked
 * @param onChange called with the new set of owners to invite
 */
@Composable
internal fun InviteOwnersSection(
    owners: List<Owner>,
    selected: Set<String>,
    partnerIds: List<String>,
    onChange: (Set<String>) -> Unit
) {
    SectionLabel("Invite Other Campsite Owners (Optional)")
    Text(
        "Invited owners can add their own campsites to this lottery. " +
            "Entrants from any of its campsites join the same waitlist.",
        fontSize = 12.sp,
        color = Color.Gray
    )
    owners.forEach { owner ->
        val joined = owner.id in partnerIds
        val checked = joined || owner.id in selected
        // the whole row can be tapped, not just the box
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().toggleable(
                value = checked,
                enabled = !joined,
                role = Role.Checkbox,
                onValueChange = { isChecked ->
                    onChange(if (isChecked) selected + owner.id else selected - owner.id)
                }
            )
        ) {
            Checkbox(
                checked = checked,
                enabled = !joined,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(checkedColor = CampPurple)
            )
            Text(ownerLabel(owner) + if (joined) " (joined)" else "", fontSize = 14.sp)
        }
    }
}

/**
 * The shared-lottery part of a lottery's page. What it shows depends on the viewer:
 * an invited owner gets the invitation, a partner owner manages their own campsites,
 * and the owner who created it sees who was invited and who joined.
 *
 * @param lottery the lottery being shown
 * @param ownerId the signed-in owner
 * @param lotteryRepository saves the owner's answer and campsite changes
 * @param campsiteRepository loads the viewer's own campsites to choose from
 * @param owners other owners' profiles, used to show names
 * @param now current time, used to know whether registration is still open
 */
@Composable
internal fun SharedLotterySection(
    lottery: Lottery,
    ownerId: String,
    lotteryRepository: LotteryRepository,
    campsiteRepository: CampsiteRepository?,
    owners: List<Owner>,
    now: Long
) {
    when {
        lottery.isInvited(ownerId) -> InvitationSection(lottery, ownerId, lotteryRepository, campsiteRepository, owners, now)
        ownerId in lottery.partnerOwnerIds -> PartnerCampsitesSection(lottery, ownerId, lotteryRepository, campsiteRepository, owners, now)
        lottery.invitedOwnerIds.isNotEmpty() || lottery.partnerOwnerIds.isNotEmpty() -> SharedOwnersSummary(lottery, owners)
    }
}

/** For the creator: which owners joined and which still have to answer. */
@Composable
private fun SharedOwnersSummary(lottery: Lottery, owners: List<Owner>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (lottery.partnerOwnerIds.isNotEmpty()) {
            InfoLine("Shared with", lottery.partnerOwnerIds.joinToString(", ") { ownerLabel(it, owners) })
        }
        if (lottery.invitedOwnerIds.isNotEmpty()) {
            InfoLine("Waiting for", lottery.invitedOwnerIds.joinToString(", ") { ownerLabel(it, owners) })
        }
    }
}

/** For an invited owner: pick campsites and accept, or decline. */
@Composable
private fun InvitationSection(
    lottery: Lottery,
    ownerId: String,
    lotteryRepository: LotteryRepository,
    campsiteRepository: CampsiteRepository?,
    owners: List<Owner>,
    now: Long
) {
    val scope = rememberCoroutineScope()
    var selected by remember(lottery.id) { mutableStateOf<Set<String>>(emptySet()) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val mine = rememberOwnCampsites(campsiteRepository, ownerId, lottery)

    Column(
        Modifier.fillMaxWidth().background(LotteryRowTint).padding(16.dp)
    ) {
        Text(
            "${ownerLabel(lottery.ownerId, owners)} invited you to list your campsites in this lottery.",
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp
        )
        if (!lottery.isEditable(now)) {
            Text("Registration has closed, so this invitation can no longer be accepted.", color = Color.Gray, fontSize = 13.sp)
        } else {
            CampsiteChoices(mine, selected) { selected = it }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
            PillButton("Decline", secondary = true, enabled = !saving, onClick = {
                saving = true
                message = null
                scope.launch {
                    message = saveOrError("decline the invitation") {
                        lotteryRepository.declineInvite(lottery.id, ownerId)
                    }
                    saving = false
                }
            })
            if (lottery.isEditable(now)) {
                Spacer(Modifier.width(12.dp))
                PillButton("Accept", enabled = !saving, onClick = {
                    val chosen = mine.orEmpty().filter { it.id in selected }
                    if (chosen.isEmpty()) {
                        message = "Choose at least one of your campsites"
                        return@PillButton
                    }
                    saving = true
                    message = null
                    scope.launch {
                        message = saveOrError("accept the invitation") {
                            lotteryRepository.acceptInvite(lottery.id, ownerId, chosen)
                        }
                        saving = false
                    }
                })
            }
        }
    }
}

/** For a partner owner: change which of their campsites are listed, or leave. */
@Composable
private fun PartnerCampsitesSection(
    lottery: Lottery,
    ownerId: String,
    lotteryRepository: LotteryRepository,
    campsiteRepository: CampsiteRepository?,
    owners: List<Owner>,
    now: Long
) {
    val scope = rememberCoroutineScope()
    val listed = lottery.campsites.filter { it.ownerId == ownerId }
    var selected by remember(lottery.id, listed) { mutableStateOf(listed.map { it.id }.toSet()) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val mine = rememberOwnCampsites(campsiteRepository, ownerId, lottery)

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        InfoLine("Shared by", ownerLabel(lottery.ownerId, owners))
        SectionLabel("Your Campsites in This Lottery")
        if (!lottery.isEditable(now)) {
            listed.forEach { Text("• " + it.name.ifBlank { "Unnamed campsite" }, fontSize = 14.sp) }
            return@Column
        }
        // campsites already listed stay choosable even if the owner's list fails to load
        val choices = (mine.orEmpty() + listed).distinctBy { it.id }
        CampsiteChoices(choices, selected) { selected = it }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        PillButton(
            text = if (selected.isEmpty()) "Leave Lottery" else "Save My Campsites",
            enabled = !saving && selected != listed.map { it.id }.toSet(),
            onClick = {
                saving = true
                message = null
                scope.launch {
                    message = saveOrError("update your campsites") {
                        lotteryRepository.setPartnerCampsites(
                            lottery.id, ownerId, choices.filter { it.id in selected }
                        )
                    }
                    saving = false
                }
            }
        )
    }
}

/** One checkbox per campsite. */
@Composable
private fun CampsiteChoices(campsites: List<Campsite>?, selected: Set<String>, onChange: (Set<String>) -> Unit) {
    when {
        campsites == null -> Text("Loading your campsites…", color = Color.Gray, fontSize = 13.sp)
        campsites.isEmpty() -> Text("Register a campsite first to add it to this lottery.", color = Color.Gray, fontSize = 13.sp)
        else -> campsites.forEach { site ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().toggleable(
                    value = site.id in selected,
                    role = Role.Checkbox,
                    onValueChange = { onChange(if (it) selected + site.id else selected - site.id) }
                )
            ) {
                Checkbox(
                    checked = site.id in selected,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(checkedColor = CampPurple)
                )
                Text(site.name.ifBlank { "Unnamed campsite" }, fontSize = 14.sp)
            }
        }
    }
}

/**
 * The viewer's own campsites that aren't already in the lottery under someone else,
 * or null while loading. Empty if they can't be loaded.
 */
@Composable
private fun rememberOwnCampsites(
    campsiteRepository: CampsiteRepository?,
    ownerId: String,
    lottery: Lottery
): List<Campsite>? {
    var campsites by remember(ownerId) { mutableStateOf<List<Campsite>?>(null) }
    LaunchedEffect(ownerId, campsiteRepository) {
        campsites = try {
            campsiteRepository?.getCampsitesForOwner(ownerId).orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
    return campsites?.filter { site -> lottery.campsites.none { it.id == site.id && it.ownerId != ownerId } }
}

/** Runs a save and returns an error message for the owner, or null if it worked. */
private suspend fun saveOrError(action: String, save: suspend () -> Unit): String? = try {
    save()
    null
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    val messages = generateSequence<Throwable>(e) { it.cause }.mapNotNull { it.message }.toList()
    when {
        "The lottery can no longer be updated." in messages ->
            "Registration for this lottery has closed, so this can no longer be changed."
        "Lottery not found." in messages -> "This lottery no longer exists."
        else -> "Could not $action. Check your connection and try again."
    }
}
