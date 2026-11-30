package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.camp_serve.data.CampsiteRepository
import com.example.camp_serve.data.LotteryRepository
import com.example.camp_serve.data.OwnerRepository
import com.example.camp_serve.data.TempEntrantRepo
import com.example.camp_serve.model.Campsite
import com.example.camp_serve.model.Lottery
import com.example.camp_serve.model.LotteryResult
import com.example.camp_serve.model.Owner
import com.example.camp_serve.model.WaitingList
import com.example.camp_serve.ui.owner.lotteries.CreateLotteryScreen
import com.example.camp_serve.ui.owner.lotteries.LotteryDetailScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.random.Random

/*
 * SharedLotteryScreensTest.kt
 * Intent tests for shared lotteries: the invite option on the Create Lottery form, and an
 * invited campsite owner accepting (with their own campsite) or declining on the lottery's page.
 */
class SharedLotteryScreensTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val day = 24L * 60 * 60 * 1000
    private val now = System.currentTimeMillis()
    private val hostSite = Campsite(id = "lake", ownerId = "host", name = "Lake Site")
    private val partnerSite = Campsite(id = "pine", ownerId = "partner", name = "Pine Site")

    private val owners = listOf(
        Owner(id = "host", name = "Hana Host"),
        Owner(id = "partner", name = "Pat Partner")
    )

    /** A lottery with registration open now, where "partner" is invited. */
    private fun sharedLottery() = Lottery(
        id = "shared", ownerId = "host", campsites = listOf(hostSite),
        registrationStart = now - day, registrationEnd = now + 2 * day,
        bookingStart = now + 3 * day, bookingEnd = now + 5 * day,
        winnerCount = 1, invitedOwnerIds = listOf("partner")
    )

    private fun showDetail(repository: SharedLotteryRepository) {
        composeTestRule.setContent {
            LotteryDetailScreen(
                lotteryRepository = repository,
                entrantRepository = TempEntrantRepo(),
                ownerId = "partner",
                lotteryId = "shared",
                onEditClick = {},
                onBackClick = {},
                campsiteRepository = OwnerCampsites(listOf(partnerSite)),
                ownerRepository = Owners(owners)
            )
        }
    }

    // the Create Lottery form lists other owners to invite, but not the signed-in owner
    @Test
    fun createForm_offersToInviteOtherOwners() {
        composeTestRule.setContent {
            CreateLotteryScreen(
                lotteryRepository = SharedLotteryRepository(sharedLottery()),
                campsiteRepository = OwnerCampsites(listOf(hostSite)),
                ownerId = "host",
                preselectedCampsiteId = null,
                onCreated = {},
                onCancel = {},
                ownerRepository = Owners(owners)
            )
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTextCount("Pat Partner") > 0
        }
        composeTestRule.onNodeWithText("Invite Other Campsite Owners (Optional)").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithTextCount("Hana Host"))
    }

    // an invited owner picks their campsite and accepts; it is added to the shared lottery
    @Test
    fun invitedOwner_acceptsWithTheirCampsite() {
        val repository = SharedLotteryRepository(sharedLottery())
        showDetail(repository)

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTextCount("Hana Host invited you to list your campsites in this lottery.") > 0
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) { composeTestRule.onAllNodesWithTextCount("Pine Site") > 0 }
        composeTestRule.onNodeWithText("Pine Site").performClick()
        composeTestRule.onNodeWithText("Accept").performClick()

        composeTestRule.onNodeWithText("Your Campsites in This Lottery").assertIsDisplayed()
        val saved = repository.lottery.value
        assertTrue(saved.isParticipant("partner"))
        assertEquals(listOf("lake", "pine"), saved.campsites.map { it.id })
    }

    // accepting without choosing a campsite shows an error and changes nothing
    @Test
    fun invitedOwner_mustChooseACampsite() {
        val repository = SharedLotteryRepository(sharedLottery())
        showDetail(repository)

        composeTestRule.onNodeWithText("Accept").performClick()

        composeTestRule.onNodeWithText("Choose at least one of your campsites").assertIsDisplayed()
        assertTrue(repository.lottery.value.isInvited("partner"))
    }

    // declining removes the invitation
    @Test
    fun invitedOwner_declines() {
        val repository = SharedLotteryRepository(sharedLottery())
        showDetail(repository)

        composeTestRule.onNodeWithText("Decline").performClick()

        composeTestRule.onNodeWithText("You are not part of this lottery.").assertIsDisplayed()
        assertFalse(repository.lottery.value.isInvited("partner"))
        assertEquals(listOf("lake"), repository.lottery.value.campsites.map { it.id })
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}

/** One shared lottery kept in memory; changes use the same rules as Firestore. */
private class SharedLotteryRepository(initial: Lottery) : LotteryRepository {
    val lottery = MutableStateFlow(initial)

    // a new copy each time so the screen sees the change
    private fun change(action: (Lottery) -> Unit) {
        val current = lottery.value
        action(current)
        lottery.value = Lottery(
            id = current.id, ownerId = current.ownerId, campsites = current.campsites,
            registrationStart = current.registrationStart, registrationEnd = current.registrationEnd,
            bookingStart = current.bookingStart, bookingEnd = current.bookingEnd,
            winnerCount = current.winnerCount, waitlistCapacity = current.waitlistCapacity,
            invitedOwnerIds = current.invitedOwnerIds, partnerOwnerIds = current.partnerOwnerIds
        )
    }

    override suspend fun acceptInvite(id: String, ownerId: String, campsites: List<Campsite>) =
        change { it.acceptInvite(ownerId, campsites) }
    override suspend fun declineInvite(id: String, ownerId: String) =
        change { it.declineInvite(ownerId) }
    override suspend fun setPartnerCampsites(id: String, ownerId: String, campsites: List<Campsite>) =
        change { it.setPartnerCampsites(ownerId, campsites) }

    override fun observeLottery(id: String): Flow<Lottery?> = lottery
    override fun observeLotteriesForOwner(ownerId: String): Flow<List<Lottery>> = lottery.map { listOf(it) }
    override fun observeOpenLotteriesForCampsite(campsiteId: String, ownerId: String): Flow<List<Lottery>> =
        lottery.map { listOf(it) }
    override suspend fun getLottery(id: String): Lottery? = lottery.value
    override suspend fun createLottery(lottery: Lottery): Unit = error("Not used")
    override suspend fun updateLottery(lottery: Lottery, requesterId: String): Unit = error("Not used")
    override suspend fun joinLottery(id: String, entrantId: String): Unit = error("Not used")
    override suspend fun leaveLottery(id: String, entrantId: String): Boolean = error("Not used")
    override suspend fun getWaitingList(id: String, requesterId: String): List<WaitingList.Entry> =
        error("Not used")
    override suspend fun getResults(lotteryId: String): List<LotteryResult> = error("Not used")
    override suspend fun advance(id: String, random: Random): LotteryRepository.Progress = error("Not used")
    override suspend fun redraw(id: String, requesterId: String, random: Random): LotteryRepository.Progress =
        error("Not used")
    override fun observeChanges(id: String): Flow<Unit> = error("Not used")
}

/** Campsites for whichever owner asks. */
private class OwnerCampsites(private val campsites: List<Campsite>) : CampsiteRepository {
    override suspend fun getAllCampsites(): List<Campsite> = campsites
    override suspend fun getCampsitesForOwner(ownerId: String): List<Campsite> =
        campsites.filter { it.ownerId == ownerId }
    override suspend fun getCampsite(id: String): Campsite? = campsites.firstOrNull { it.id == id }
    override suspend fun addCampsite(campsite: Campsite): Unit = error("Not used")
    override suspend fun updateCampsite(campsite: Campsite): Unit = error("Not used")
    override suspend fun deleteCampsite(id: String): Unit = error("Not used")
}

/** A fixed list of campsite owners. */
private class Owners(private val owners: List<Owner>) : OwnerRepository {
    override suspend fun getOwner(): Owner = owners.first()
    override suspend fun getAllOwners(): List<Owner> = owners
    override suspend fun updateOwner(owner: Owner): Unit = error("Not used")
    override suspend fun deleteOwner(id: String): Unit = error("Not used")
}
