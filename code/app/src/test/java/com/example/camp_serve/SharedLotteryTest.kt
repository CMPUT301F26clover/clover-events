package com.example.camp_serve

import com.example.camp_serve.data.LotteryDocuments
import com.example.camp_serve.model.Campsite
import com.example.camp_serve.model.Lottery
import com.example.camp_serve.ui.owner.lotteries.DAY_MILLIS
import com.example.camp_serve.ui.owner.lotteries.LotteryForm
import com.example.camp_serve.ui.owner.lotteries.toLottery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/*
 * SharedLotteryTest.kt
 * Unit tests for shared lotteries: inviting other campsite owners, accepting with their
 * own campsites or declining, one shared waiting list for every campsite, and each owner
 * only adding or removing their own campsites.
 */
class SharedLotteryTest {
    private val hostSite = Campsite(id = "lake", ownerId = "host", name = "Lake Site")
    private val partnerSite = Campsite(id = "pine", ownerId = "partner", name = "Pine Site")
    private val partnerSite2 = Campsite(id = "ridge", ownerId = "partner", name = "Ridge Site")
    private val strangerSite = Campsite(id = "far", ownerId = "stranger", name = "Far Site")

    // registration 100-200, booking 300-400
    private fun lottery(invited: List<String> = listOf("partner")) = Lottery(
        id = "shared",
        ownerId = "host",
        campsites = listOf(hostSite),
        registrationStart = 100,
        registrationEnd = 200,
        bookingStart = 300,
        bookingEnd = 400,
        winnerCount = 1,
        invitedOwnerIds = invited
    )

    @Test
    fun invitedOwnerAcceptsWithTheirOwnCampsites() {
        val lottery = lottery()
        assertTrue(lottery.isInvited("partner"))
        assertFalse(lottery.isParticipant("partner"))

        lottery.acceptInvite("partner", listOf(partnerSite, partnerSite2), now = 150)

        assertFalse(lottery.isInvited("partner"))
        assertTrue(lottery.isParticipant("partner"))
        assertEquals(listOf("host", "partner"), lottery.ownerIds)
        assertEquals(listOf("lake", "pine", "ridge"), lottery.campsites.map { it.id })
    }

    @Test
    fun acceptingNeedsAnInvitationOwnCampsitesAndOpenRegistration() {
        val lottery = lottery()
        assertThrows(IllegalArgumentException::class.java) {
            lottery.acceptInvite("stranger", listOf(strangerSite), now = 150)
        }
        assertThrows(IllegalArgumentException::class.java) {
            lottery.acceptInvite("partner", emptyList(), now = 150)
        }
        assertThrows(IllegalArgumentException::class.java) {
            lottery.acceptInvite("partner", listOf(hostSite), now = 150)
        }
        assertThrows(IllegalStateException::class.java) {
            lottery.acceptInvite("partner", listOf(partnerSite), now = 200)
        }
        assertTrue(lottery.isInvited("partner"))
        assertEquals(listOf("lake"), lottery.campsites.map { it.id })
    }

    @Test
    fun decliningRemovesTheInvitationOnly() {
        val lottery = lottery()
        lottery.declineInvite("partner")
        assertFalse(lottery.isInvited("partner"))
        assertFalse(lottery.isParticipant("partner"))
        assertEquals(listOf("lake"), lottery.campsites.map { it.id })
    }

    @Test
    fun everyCampsiteSharesOneWaitingListThatPartnersCanSee() {
        val lottery = lottery()
        lottery.acceptInvite("partner", listOf(partnerSite), now = 120)
        lottery.join("entrant-a", 150)
        lottery.join("entrant-b", 150)

        assertEquals(2, lottery.getWaitingList("host").size)
        assertEquals(2, lottery.getWaitingList("partner").size)
        assertThrows(IllegalArgumentException::class.java) { lottery.getWaitingList("stranger") }
    }

    @Test
    fun partnerOnlyChangesTheirOwnCampsitesAndNoneLeavesTheLottery() {
        val lottery = lottery()
        lottery.acceptInvite("partner", listOf(partnerSite, partnerSite2), now = 120)

        lottery.setPartnerCampsites("partner", listOf(partnerSite2), now = 150)
        assertEquals(listOf("lake", "ridge"), lottery.campsites.map { it.id })

        assertThrows(IllegalArgumentException::class.java) {
            lottery.setPartnerCampsites("partner", listOf(hostSite), now = 150)
        }
        assertThrows(IllegalArgumentException::class.java) {
            lottery.setPartnerCampsites("host", listOf(hostSite), now = 150)
        }

        lottery.setPartnerCampsites("partner", emptyList(), now = 150)
        assertFalse(lottery.isParticipant("partner"))
        assertEquals(listOf("lake"), lottery.campsites.map { it.id })
    }

    @Test
    fun hostUpdatesKeepPartnersCampsitesAndCantAddOthers() {
        val lottery = lottery(invited = listOf("partner", "other"))
        lottery.acceptInvite("partner", listOf(partnerSite), now = 120)
        val hostSite2 = Campsite(id = "creek", ownerId = "host", name = "Creek Site")

        lottery.update("host", campsites = listOf(hostSite2), invitedOwnerIds = emptyList(), now = 150)
        assertEquals(setOf("pine", "creek"), lottery.campsites.map { it.id }.toSet())
        assertTrue(lottery.invitedOwnerIds.isEmpty())

        assertThrows(IllegalArgumentException::class.java) {
            lottery.update("host", campsites = listOf(hostSite2, strangerSite), now = 150)
        }
        assertThrows(IllegalArgumentException::class.java) {
            lottery.update("partner", winnerCount = 3, now = 150)
        }
        // the creator must keep at least one of their own campsites
        assertThrows(IllegalArgumentException::class.java) {
            lottery.update("host", campsites = emptyList(), now = 150)
        }
    }

    @Test
    fun onlyTheCreatorCanDraw() {
        val lottery = lottery()
        lottery.acceptInvite("partner", listOf(partnerSite), now = 120)
        lottery.join("entrant", 150)
        assertThrows(IllegalArgumentException::class.java) {
            lottery.drawNow("partner", 150, kotlin.random.Random(1))
        }
    }

    @Test
    fun invitesAndPartnersSurviveSavingAndLoading() {
        val lottery = lottery(invited = listOf("partner", "other"))
        lottery.acceptInvite("partner", listOf(partnerSite), now = 120)
        lottery.join("entrant", 150)

        val documents = LotteryDocuments.capture(lottery)
        assertEquals(setOf("other", "partner"), documents.lottery.participantIds.toSet())
        assertEquals(setOf("other", "partner"), documents.waitingList.participantIds.toSet())

        val restored = documents.restore("shared")
        assertEquals(listOf("other"), restored.invitedOwnerIds)
        assertEquals(listOf("partner"), restored.partnerOwnerIds)
        assertEquals(listOf("lake", "pine"), restored.campsites.map { it.id })
        assertEquals(listOf("entrant"), restored.getWaitingList("partner").map { it.id })
    }

    @Test
    fun formInvitesOtherOwnersAndOnlyEditsTheCreatorsCampsites() {
        val utc = TimeZone.getTimeZone("UTC")
        val form = LotteryForm(
            campsiteIds = setOf("lake", "pine"),
            registrationStartDay = 0,
            registrationEndDay = DAY_MILLIS,
            bookingStartDay = 3 * DAY_MILLIS,
            bookingEndDay = 4 * DAY_MILLIS,
            winners = "1",
            invitedOwnerIds = setOf("partner", "host")
        )
        val created = form.toLottery("id", "host", listOf(hostSite, partnerSite), utc)
        assertEquals(listOf("lake"), created.campsites.map { it.id })
        assertEquals(listOf("partner"), created.invitedOwnerIds)

        val shared = lottery(invited = listOf("partner", "other"))
        shared.acceptInvite("partner", listOf(partnerSite), now = 120)
        val edit = LotteryForm.from(shared, utc)
        assertEquals(setOf("lake"), edit.campsiteIds)
        assertEquals(setOf("other"), edit.invitedOwnerIds)
    }
}
