package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.example.camp_serve.data.LotteryRepository
import com.example.camp_serve.data.TempCampsiteRepo
import com.example.camp_serve.data.TempEntrantRepo
import com.example.camp_serve.data.TempOwnerRepo
import com.example.camp_serve.data.TempReservationRecordRepo
import com.example.camp_serve.model.Lottery
import com.example.camp_serve.model.LotteryResult
import com.example.camp_serve.model.WaitingList
import com.example.camp_serve.ui.owner.OwnerApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import kotlin.random.Random

/*
 * OwnerNavigationTest.kt
 * Intent tests for the campsite owner's bottom bar: every tab (Campsites, Lotteries,
 * Reservations, Notifications, Profile) opens its screen. Uses in-memory repositories,
 * so no Firestore is needed.
 */
class OwnerNavigationTest {
    @get:Rule
    val rule = createComposeRule()

    private fun launch() {
        rule.setContent {
            OwnerApp(
                ownerId = "fake-owner-01",
                repository = TempCampsiteRepo(),
                lotteryRepository = NoLotteries(),
                entrantRepository = TempEntrantRepo(),
                reservationRepository = TempReservationRecordRepo(),
                ownerRepository = TempOwnerRepo(),
                notificationRepository = TestNotificationRepository(),
                monitorDraws = false
            )
        }
    }

    private fun tab(label: String) = rule.onNodeWithContentDescription(label)

    @Test
    fun startsOnCampsites() {
        launch()
        rule.onNodeWithText("Grande Cache Cookhouse Site").assertIsDisplayed()
    }

    @Test
    fun lotteriesTabOpensTheLotteriesList() {
        launch()
        tab("Lotteries").tapTab()
        rule.onNodeWithText("Create lottery").assertIsDisplayed()
        rule.onNodeWithText("You haven't created any lotteries yet.").assertIsDisplayed()
    }

    @Test
    fun reservationsTabOpensTheReservationsList() {
        launch()
        tab("Reservations").tapTab()
        rule.onNodeWithText("Cancelled").assertIsDisplayed()
    }

    @Test
    fun notificationsTabOpensSentNotifications() {
        launch()
        tab("Notifications").tapTab()
        rule.onNodeWithText("Sent notifications").assertIsDisplayed()
    }

    @Test
    fun everyTabCanReturnToCampsites() {
        launch()
        listOf("Lotteries", "Reservations", "Notifications", "Profile").forEach { label ->
            tab(label).tapTab()
            tab("Campsites").tapTab()
            rule.onNodeWithText("Grande Cache Cookhouse Site").assertIsDisplayed()
        }
    }
}

/** A lottery repository where the owner has no lotteries yet. */
private class NoLotteries : LotteryRepository {
    override fun observeLotteriesForOwner(ownerId: String): Flow<List<Lottery>> = flowOf(emptyList())
    override fun observeOpenLotteriesForCampsite(campsiteId: String, ownerId: String): Flow<List<Lottery>> =
        flowOf(emptyList())
    override fun observeLottery(id: String): Flow<Lottery?> = flowOf(null)
    override suspend fun getLottery(id: String): Lottery? = null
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
    override fun observeChanges(id: String): Flow<Unit> = flowOf()
}
