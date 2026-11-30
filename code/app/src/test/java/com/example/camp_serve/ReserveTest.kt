package com.example.camp_serve

import com.example.camp_serve.data.TempAlertRepo
import com.example.camp_serve.data.TempReservationRecordRepo
import com.example.camp_serve.data.TempWinsRepo
import com.example.camp_serve.data.buildReservation
import com.example.camp_serve.data.sampleOffer
import com.example.camp_serve.model.AlertType
import com.example.camp_serve.model.Reservation
import com.example.camp_serve.model.StayDates
import com.example.camp_serve.model.StayNights
import com.example.camp_serve.service.NotificationService
import com.example.camp_serve.ui.entrant.reserve.bookingNote
import com.example.camp_serve.ui.entrant.reserve.canReserve
import com.example.camp_serve.ui.entrant.reserve.groupByLottery
import com.example.camp_serve.ui.entrant.reserve.pickNight
import com.example.camp_serve.ui.entrant.reserve.staySummary
import com.example.camp_serve.model.NotificationStatus
import com.example.camp_serve.model.NotificationType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/*
 * ReserveTest.kt
 * Unit tests for reserving a lottery win: free nights, picking the first and last
 * night, when Reserve is enabled, the booking period, building the reservation, the
 * in-memory wins repository (one reservation per win, no double-booked nights,
 * declining), and the reservation confirmation and cancellation notifications.
 */
class ReserveTest {
    private val stay = StayDates("2027-07-04", "2027-07-06")
    private val free = listOf("2027-07-04", "2027-07-05", "2027-07-06", "2027-07-11")

    @Test
    fun nights_coverEveryDateFromFirstToLast() {
        assertEquals(listOf("2027-07-04", "2027-07-05", "2027-07-06"), StayNights.of(stay))
        assertEquals(listOf("2026-12-31", "2027-01-01"), StayNights.between("2026-12-31", "2027-01-01"))
        assertTrue(StayNights.between("2027-07-06", "2027-07-04").isEmpty())
        assertTrue(StayNights.between("2027-02-30", "2027-03-01").isEmpty())
    }

    @Test
    fun freeNights_skipPastBookedAndInvalidDates() {
        val configured = listOf("2027-07-06", "2027-07-04", "2026-01-01", "2027-07-05", "not a date", "2027-07-04")
        assertEquals(
            listOf("2027-07-04", "2027-07-06"),
            StayNights.free(configured, booked = setOf("2027-07-05"), today = "2027-01-01")
        )
    }

    @Test
    fun stayFor_needsEveryNightFree() {
        assertEquals(stay, StayNights.stayFor("2027-07-04", "2027-07-06", free))
        assertNull(StayNights.stayFor("2027-07-04", "2027-07-11", free))
    }

    @Test
    fun pickNight_firstThenLastAndStartsOverOtherwise() {
        assertEquals("2027-07-04" to null, pickNight(null, null, "2027-07-04", free))
        assertEquals("2027-07-04" to "2027-07-06", pickNight("2027-07-04", null, "2027-07-06", free))
        // a gap in between starts a new stay
        assertEquals("2027-07-11" to null, pickNight("2027-07-04", null, "2027-07-11", free))
        // an earlier night starts over
        assertEquals("2027-07-04" to null, pickNight("2027-07-05", null, "2027-07-04", free))
        // after a full stay, the next tap starts over
        assertEquals("2027-07-05" to null, pickNight("2027-07-04", "2027-07-06", "2027-07-05", free))
    }

    @Test
    fun canReserve_needsCampsiteStayRulesAndOpenBooking() {
        assertFalse(canReserve(null, stay, true, now = 0))
        assertFalse(canReserve(sampleOffer, null, true, now = 0))
        assertFalse(canReserve(sampleOffer, stay, false, now = 0))
        assertTrue(canReserve(sampleOffer, stay, true, now = 0))
        val notYet = sampleOffer.copy(bookingStart = 100)
        assertFalse(canReserve(notYet, stay, true, now = 50))
        assertNotNull(bookingNote(notYet, now = 50))
        assertNull(bookingNote(notYet, now = 150))
        // a night that isn't free can't be reserved
        assertFalse(canReserve(sampleOffer, StayDates("2027-07-04", "2027-07-11"), true, now = 0))
    }

    @Test
    fun summary_showsCampsiteDatesNightsAndPrice() {
        assertEquals("Lakeview Campsite · 2027-07-04 to 2027-07-06 · 3 nights · $195", staySummary(sampleOffer, stay))
    }

    @Test
    fun winsAreGroupedByLottery() {
        val other = sampleOffer.copy(id = "3", lotteryId = "lottery-2")
        val second = sampleOffer.copy(id = "2", campsiteId = "campsite-2")
        val groups = groupByLottery(listOf(sampleOffer, other, second))
        assertEquals(listOf(listOf("1", "2"), listOf("3")), groups.map { group -> group.map { it.id } })
    }

    @Test
    fun buildReservation_copiesOfferAndEntrantDetails() {
        val reservation = buildReservation(sampleOffer, stay, "device-1", "Cole")
        assertEquals(sampleOffer.campsiteId, reservation.campsiteId)
        assertEquals("Lakeview Campsite", reservation.campsiteName)
        assertEquals(sampleOffer.ownerId, reservation.ownerId)
        assertEquals("device-1", reservation.entrantId)
        assertEquals("Cole", reservation.entrantName)
        assertEquals(stay.startDate, reservation.startDate)
        assertEquals(stay.endDate, reservation.endDate)
        assertEquals("active", reservation.status)
        assertTrue(reservation.rulesAccepted)
        assertEquals("lottery-1", reservation.lotteryId)
    }

    @Test
    fun reservingSavesOneReservationAndUsesUpTheWin() = runBlocking<Unit> {
        val records = TempReservationRecordRepo()
        val wins = TempWinsRepo(records = records)
        assertEquals(2, wins.getWins("entrant").size)

        val saved = wins.reserve(sampleOffer, stay, "entrant", "Cole")

        assertTrue(records.getReservationsForEntrant("entrant").any { it.id == saved.id })
        assertTrue(wins.getWins("entrant").isEmpty())
        assertThrows(IllegalStateException::class.java) {
            runBlocking { wins.reserve(sampleOffer, StayDates("2027-07-11", "2027-07-11"), "entrant", "Cole") }
        }
    }

    @Test
    fun bookedNightsCantBeReservedByAnotherWinner() = runBlocking<Unit> {
        val wins = TempWinsRepo()
        wins.reserve(sampleOffer, stay, "first", "Ann")

        val left = wins.getWins("second").first { it.id == sampleOffer.id }.availableDates.map { it.startDate }
        assertEquals(listOf("2027-07-11", "2027-07-12"), left)
        assertThrows(IllegalStateException::class.java) {
            runBlocking { wins.reserve(sampleOffer, StayDates("2027-07-05", "2027-07-05"), "second", "Bo") }
        }
    }

    @Test
    fun decliningRemovesTheWholeWin() = runBlocking<Unit> {
        val wins = TempWinsRepo()
        wins.declineWin("lottery-1", "entrant")
        assertTrue(wins.getWins("entrant").isEmpty())
        assertThrows(IllegalStateException::class.java) {
            runBlocking { wins.reserve(sampleOffer, stay, "entrant", "Cole") }
        }
    }

    @Test
    fun reservationNotifications_confirmAndCancel() {
        val reservation = Reservation(
            id = "res-1", campsiteName = "Lakeview Campsite", ownerId = "owner",
            entrantId = "entrant", startDate = "2027-07-04", endDate = "2027-07-06", lotteryId = "lottery-1"
        )
        val confirmed = NotificationService.buildReservationNotification(reservation, emptySet(), now = 5)
        assertEquals(NotificationType.SYSTEM_RESERVED, confirmed.type)
        assertEquals("entrant", confirmed.recipientId)
        assertTrue(confirmed.message.contains("is confirmed"))
        assertTrue(confirmed.message.contains("res-1"))

        val cancelled = NotificationService.buildReservationNotification(
            reservation.copy(status = "cancelled"), setOf("entrant"), now = 6
        )
        assertEquals(NotificationType.SYSTEM_CANCELLED, cancelled.type)
        assertEquals(NotificationStatus.OPTED_OUT, cancelled.status)
        assertTrue(cancelled.id != confirmed.id)

        val rejected = NotificationService.reservationMessage(reservation.copy(status = "rejected"))
        assertTrue(rejected.startsWith("The campsite owner cancelled"))
    }

    @Test
    fun tempAlertRepo_returnsAlertsIncludingAWin() = runBlocking<Unit> {
        val alerts = TempAlertRepo().getAlerts()
        assertEquals(4, alerts.size)
        assertTrue(alerts.any { it.type == AlertType.WON })
    }
}
