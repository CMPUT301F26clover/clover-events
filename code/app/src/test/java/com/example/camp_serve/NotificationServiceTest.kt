package com.example.camp_serve

import com.example.camp_serve.data.LotteryRepository
import com.example.camp_serve.data.NotificationAlertRepo
import com.example.camp_serve.model.AlertType
import com.example.camp_serve.model.Campsite
import com.example.camp_serve.model.Lottery
import com.example.camp_serve.model.LotteryResult
import com.example.camp_serve.model.NotificationStatus
import com.example.camp_serve.model.Notification
import com.example.camp_serve.model.NotificationType
import com.example.camp_serve.model.pendingPushes
import com.example.camp_serve.model.timeAgo
import com.example.camp_serve.model.toSentNotifications
import com.example.camp_serve.service.LotteryDrawService
import com.example.camp_serve.service.NotificationService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/*
 * NotificationServiceTest.kt
 * Unit tests for notifications sent after a lottery draw
 * the notification opt-out, owner notifications to a waitlist
 * the owner's sent notifications and device notifications.
 */
class NotificationServiceTest {

    private val repo = FakeNotificationRepository()
    private val logs = FakeNotificationLogRepository()
    private val profiles = FakeEntrantProfiles()
    private val service = NotificationService(repo, profiles, logs, clock = { 1_000 }, newId = { "batch-1" })

    private fun lottery(id: String = "lottery") = Lottery(
        id = id, ownerId = "owner",
        campsites = listOf(Campsite(id = "site", ownerId = "owner", name = "Banff Ridge Camp")),
        registrationStart = 100, registrationEnd = 200,
        bookingStart = 300, bookingEnd = 400, winnerCount = 2
    )

    /** Draws a lottery with five entrants and returns it with its result. */
    private fun drawnLottery(entrants: Int = 5, id: String = "lottery"): Pair<Lottery, LotteryResult> {
        val lottery = lottery(id)
        repeat(entrants) { lottery.join("e$it", 100) }
        val (winners, losers) = lottery.drawIfReady(200, Random(3))!!
        return lottery to LotteryResult("r1", lottery.id, winners, losers, 200, lottery.drawNumber)
    }

    @Test
    fun onlyWinnersGetOneWinNoticeEach() = runBlocking {
        val (lottery, result) = drawnLottery()

        service.sendDrawResult(lottery, result)

        val wins = repo.all.filter { it.type == NotificationType.SYSTEM_WIN }
        assertEquals(result.winnerIds.toSet(), wins.map { it.recipientId }.toSet())
        assertEquals(result.winnerIds.size, wins.size)
        // identifies the campsite and says the entrant won
        assertTrue(wins.all { it.campsiteName == "Banff Ridge Camp" && "won" in it.message })
    }

    @Test
    fun sendingTheSameDrawTwiceSendsEachNoticeOnce() = runBlocking {
        val (lottery, result) = drawnLottery()

        service.sendDrawResult(lottery, result)
        service.sendDrawResult(lottery, result)

        assertEquals(5, repo.all.size)
        assertEquals(5, logs.saved.size)
    }

    @Test
    fun onlyEntrantsWhoWereNotSelectedGetOneLoseNoticeEach() = runBlocking {
        val (lottery, result) = drawnLottery()

        service.sendDrawResult(lottery, result)

        val losses = repo.all.filter { it.type == NotificationType.SYSTEM_LOSE }
        assertEquals(result.loserIds.toSet(), losses.map { it.recipientId }.toSet())
        assertEquals(result.loserIds.size, losses.size)
        // identifies the campsite and says the entrant was not selected
        assertTrue(losses.all { it.campsiteName == "Banff Ridge Camp" && "not selected" in it.message })
        // every entrant gets exactly one notice: a win or a loss, never both
        assertEquals(5, repo.all.map { it.recipientId }.toSet().size)
    }

    @Test
    fun emptyWaitlistSendsNothing() = runBlocking {
        val (lottery, result) = drawnLottery(entrants = 0)

        assertTrue(service.sendDrawResult(lottery, result).isEmpty())
        assertTrue(repo.all.isEmpty())
    }

    @Test
    fun winNoticesAreWrittenToTheAdminLog() = runBlocking {
        val (lottery, result) = drawnLottery()

        service.sendDrawResult(lottery, result)

        val winner = result.winnerIds.first()
        val entry = logs.saved.values.single { it.recipientId == winner }
        assertEquals("Name $winner", entry.recipientName)
        assertEquals("Banff Ridge Camp", entry.campsite)
        assertEquals(1_000L, entry.sentAt)
        assertEquals(NotificationService.LOG_SENT, entry.status)
    }

    @Test
    fun winnerSeesAWonAlert() = runBlocking {
        val (lottery, result) = drawnLottery()
        service.sendDrawResult(lottery, result)

        val alert = NotificationAlertRepo(result.winnerIds.first(), repo).getAlerts().single()

        assertEquals(AlertType.WON, alert.type)
        assertEquals("Banff Ridge Camp", alert.campsite)
    }

    @Test
    fun entrantWhoWasNotSelectedSeesALostAlert() = runBlocking {
        val (lottery, result) = drawnLottery()
        service.sendDrawResult(lottery, result)

        val alert = NotificationAlertRepo(result.loserIds.first(), repo).getAlerts().single()

        assertEquals(AlertType.LOST, alert.type)
        assertEquals("Banff Ridge Camp", alert.campsite)
    }

    @Test
    fun optedOutEntrantsGetNoAlertButAreLogged() = runBlocking {
        val (lottery, result) = drawnLottery()
        val winner = result.winnerIds.first()
        val loser = result.loserIds.first()
        profiles.optedOut += setOf(winner, loser)

        service.sendDrawResult(lottery, result)

        val byRecipient = repo.all.associateBy { it.recipientId }
        assertEquals(NotificationStatus.OPTED_OUT, byRecipient.getValue(winner).status)
        assertEquals(NotificationStatus.OPTED_OUT, byRecipient.getValue(loser).status)
        assertEquals(3, repo.all.count { it.status == NotificationStatus.SENT })
        // no alerts for them
        assertTrue(NotificationAlertRepo(winner, repo).getAlerts().isEmpty())
        assertTrue(NotificationAlertRepo(loser, repo).getAlerts().isEmpty())
        // the draw result itself is still saved on the lottery
        assertTrue(winner in lottery.winnerIds)
        // the admin log shows they were skipped
        assertEquals(NotificationService.LOG_OPTED_OUT, logs.saved.getValue(byRecipient.getValue(winner).id).status)
    }

    @Test
    fun turningNotificationsBackOnDeliversAgain() = runBlocking {
        val (first, firstResult) = drawnLottery(id = "first")
        val entrant = firstResult.winnerIds.first()
        profiles.optedOut += entrant
        service.sendDrawResult(first, firstResult)

        profiles.optedOut -= entrant
        val (second, secondResult) = drawnLottery(id = "second")
        service.sendDrawResult(second, secondResult)

        val alerts = NotificationAlertRepo(entrant, repo).getAlerts()
        assertEquals(1, alerts.size) // only the one sent after turning them back on
    }

    @Test
    fun waitlistNotificationGoesToEveryEntrantExceptOptedOut() = runBlocking {
        val lottery = lottery().apply { listOf("a", "b", "c").forEach { join(it, 150) } }
        profiles.optedOut += "b"

        val sent = service.sendToWaitlist(lottery, "owner", "  Registration closes tomorrow  ")

        assertEquals(listOf("a", "b", "c"), sent.map { it.recipientId })
        assertTrue(sent.all { it.type == NotificationType.OWNER && it.batchId == "batch-1" })
        assertTrue(sent.all { it.message == "Registration closes tomorrow" && it.lotteryId == "lottery" })
        assertEquals(NotificationStatus.OPTED_OUT, sent.single { it.recipientId == "b" }.status)
        // saved for later review, and logged
        assertEquals(3, repo.all.size)
        assertEquals(3, logs.saved.size)
        // entrants see it as a notification from the owner
        assertEquals(AlertType.OWNER_NOTIFICATION, NotificationAlertRepo("a", repo).getAlerts().single().type)
        assertTrue(NotificationAlertRepo("b", repo).getAlerts().isEmpty())
    }

    @Test
    fun emptyNotificationOrOtherSenderIsRejected() {
        val lottery = lottery().apply { join("a", 150) }

        val empty = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { service.sendToWaitlist(lottery, "owner", "   ") }
        }
        assertEquals(NotificationService.EMPTY_NOTIFICATION, empty.message)
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { service.sendToWaitlist(lottery, "someone-else", "Hi") }
        }
        assertTrue(repo.all.isEmpty())
    }

    @Test
    fun emptyWaitlistSendsNoNotification() = runBlocking {
        assertTrue(service.sendToWaitlist(lottery(), "owner", "Hello").isEmpty())
        assertTrue(repo.all.isEmpty())
    }

    @Test
    fun sentListGroupsEachSendNewestFirstWithDrawResults() = runBlocking {
        val (lottery, result) = drawnLottery()
        var now = 1_000L
        val service = NotificationService(repo, profiles, logs, clock = { now }, newId = { "msg" })
        profiles.optedOut += result.loserIds.first()
        service.sendDrawResult(lottery, result)
        now = 5_000
        service.sendToWaitlist(lottery, "owner", "Booking opens Jun 9")

        val sent = repo.getSentBy("owner").toSentNotifications()

        // one row per send: the waitlist notification, the win notices, the "not selected" notices
        assertEquals(3, sent.size)
        // newest first
        assertEquals("Booking opens Jun 9", sent.first().message)
        assertEquals(NotificationType.OWNER, sent.first().type)
        assertEquals(4, sent.first().recipients)
        assertEquals(1, sent.first().optedOut)
        // the draw results sent on the owner's behalf are included
        assertEquals(2, sent.single { it.type == NotificationType.SYSTEM_WIN }.recipients)
        assertEquals("lottery", sent.single { it.type == NotificationType.SYSTEM_LOSE }.lotteryId)
        // other owners see nothing of it
        assertTrue(repo.getSentBy("other-owner").isEmpty())
    }

    @Test
    fun timeAgoMatchesTheStoryboard() {
        val hour = 3_600_000L
        assertEquals("Just now", timeAgo(0, 30_000))
        assertEquals("5m ago", timeAgo(0, 5 * 60_000))
        assertEquals("2h ago", timeAgo(0, 2 * hour))
        assertEquals("3d ago", timeAgo(0, 72 * hour))
    }

    @Test
    fun devicePopsUpOnlyNewDeliveredNotificationsOnce() {
        fun n(id: String, at: Long, status: NotificationStatus = NotificationStatus.SENT) =
            Notification(id = id, recipientId = "e", sentAt = at, status = status)
        val list = listOf(
            n("new-2", 300), n("new-1", 200), n("shown", 250),
            n("old", 50), n("opted-out", 260, NotificationStatus.OPTED_OUT)
        )

        val pending = pendingPushes(list, alreadyShown = setOf("shown"), since = 100)

        // oldest first; skips ones already shown, sent before install, or opted out
        assertEquals(listOf("new-1", "new-2"), pending.map { it.id })
    }

    @Test
    fun savedDrawRunsTheNotificationHookAndRetriesAFailure() = runBlocking {
        val (lottery, result) = drawnLottery()
        var attempts = 0
        val draws = LotteryDrawService(
            this,
            repository = CommittedDrawRepository(LotteryRepository.Progress(lottery, result)),
            retryDelayMillis = 1,
            onDrawSaved = { drawn, saved ->
                attempts++
                if (attempts == 1) error("offline")
                service.sendDrawResult(drawn, saved)
            }
        )

        draws.draw("lottery")

        assertEquals(2, attempts)
        assertEquals(5, repo.all.size)
    }
}
