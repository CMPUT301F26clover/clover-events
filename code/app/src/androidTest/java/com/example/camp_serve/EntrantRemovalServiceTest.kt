package com.example.camp_serve

import com.example.camp_serve.data.LotteryWaitlistRemoval
import com.example.camp_serve.data.ReservationRecordRepository
import com.example.camp_serve.data.TempEntrantRepo
import com.example.camp_serve.data.TempReservationRecordRepo
import com.example.camp_serve.data.UserAccountRepository
import com.example.camp_serve.model.UserRole
import com.example.camp_serve.service.EntrantRemovalResult
import com.example.camp_serve.service.EntrantRemovalService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EntrantRemovalServiceTest {

    // fake users collection: remembers who lost the entrant role
    private class FakeAccounts(private val admins: Set<String> = emptySet()) : UserAccountRepository {
        val entrantRoleRemoved = mutableListOf<String>()
        override suspend fun getRoles(id: String): Set<UserRole> =
            if (id in admins) setOf(UserRole.ENTRANT, UserRole.ADMIN) else UserRole.DEFAULT_ROLES
        override suspend fun getAdminIds(): Set<String> = admins
        override suspend fun removeOwnerRole(id: String) {}
        override suspend fun removeEntrantRole(id: String) { entrantRoleRemoved.add(id) }
    }

    // a reservation repo whose status updates fail, everything else works
    private class FailingUpdates(real: ReservationRecordRepository) :
        ReservationRecordRepository by real {
        override suspend fun updateStatus(id: String, status: String) {
            throw IllegalStateException("Firestore is down")
        }
    }

    // fake waiting lists: pretends the entrant is on 2 of them
    private class FakeWaitlists : LotteryWaitlistRemoval {
        val removedFor = mutableListOf<String>()
        override suspend fun removeEntrant(entrantId: String): Int {
            removedFor.add(entrantId)
            return 2
        }
    }

    private val entrants = TempEntrantRepo()
    private val reservations = TempReservationRecordRepo()

    // today is fixed so the tests don't break when the demo dates pass
    private fun service(
        accounts: UserAccountRepository = FakeAccounts(),
        reservationRepo: ReservationRecordRepository = reservations,
        waitlists: LotteryWaitlistRemoval = LotteryWaitlistRemoval { 0 }
    ) = EntrantRemovalService(
        accounts = accounts,
        entrants = entrants,
        reservations = reservationRepo,
        waitlists = waitlists,
        today = { "2026-11-30" }
    )

    @Test
    fun removeEntrant_takesThemOffWaitingLists() = runBlocking {
        val waitlists = FakeWaitlists()

        val result = service(waitlists = waitlists).removeEntrant("fake-id-01")

        assertEquals(listOf("fake-id-01"), waitlists.removedFor)
        assertEquals(2, result.waitlistsLeft)
    }

    @Test
    fun removeEntrant_admin_isNotTakenOffWaitingLists() = runBlocking {
        val waitlists = FakeWaitlists()
        try {
            service(FakeAccounts(admins = setOf("fake-id-01")), waitlists = waitlists)
                .removeEntrant("fake-id-01")
            fail("an admin must not be removed")
        } catch (e: IllegalArgumentException) {
            // expected
        }
        assertTrue(waitlists.removedFor.isEmpty())
    }

    @Test
    fun removeEntrant_removesTheProfileAndCancelsUpcomingReservations() = runBlocking {
        val accounts = FakeAccounts()

        val result = service(accounts).removeEntrant("fake-id-01")

        assertEquals(listOf("fake-id-01"), accounts.entrantRoleRemoved)
        assertTrue(entrants.getAllEntrants().isEmpty())
        // upcoming reservation cancelled; the past one is left alone
        assertEquals("cancelled", reservations.getReservation("res-01")?.status)
        assertEquals("active", reservations.getReservation("res-02")?.status)
        assertEquals(1, result.reservationsCancelled)
    }

    @Test
    fun removeEntrant_leavesOtherEntrantsReservationsAlone() = runBlocking {
        service().removeEntrant("fake-id-01")

        assertEquals("cancelled", reservations.getReservation("res-03")?.status)
        assertEquals("rejected", reservations.getReservation("res-04")?.status)
    }

    @Test
    fun removeEntrant_otherEntrant_keepsTheSampleProfile() = runBlocking {
        val result = service().removeEntrant("fake-id-03")

        assertEquals(0, result.reservationsCancelled)
        assertEquals(1, entrants.getAllEntrants().size)
        assertEquals("active", reservations.getReservation("res-01")?.status)
    }

    @Test
    fun removeEntrant_admin_isRefusedAndChangesNothing() = runBlocking {
        val accounts = FakeAccounts(admins = setOf("fake-id-01"))
        try {
            service(accounts).removeEntrant("fake-id-01")
            fail("an admin must not be removed")
        } catch (e: IllegalArgumentException) {
            // expected
        }
        assertTrue(accounts.entrantRoleRemoved.isEmpty())
        assertEquals(1, entrants.getAllEntrants().size)
        assertEquals("active", reservations.getReservation("res-01")?.status)
    }

    @Test
    fun removeEntrant_failureLeavesProfileSoItCanBeRetried() = runBlocking {
        try {
            service(reservationRepo = FailingUpdates(reservations)).removeEntrant("fake-id-01")
            fail("the failure should be passed on")
        } catch (e: IllegalStateException) {
            // expected
        }
        // still in the list, so the admin can try again
        assertEquals(1, entrants.getAllEntrants().size)

        // retrying with a working service finishes the job
        service().removeEntrant("fake-id-01")
        assertTrue(entrants.getAllEntrants().isEmpty())
        assertEquals("cancelled", reservations.getReservation("res-01")?.status)
    }

    @Test
    fun summary_readsCorrectlyForOneAndMany() {
        assertEquals(
            "Removed Cole. Cancelled 1 reservation and removed from 1 waiting list.",
            EntrantRemovalResult(1, 1).summary("Cole")
        )
        assertEquals(
            "Removed Cole. Cancelled 0 reservations and removed from 0 waiting lists.",
            EntrantRemovalResult(0).summary("Cole")
        )
        assertEquals(
            "Removed Cole. Cancelled 3 reservations and removed from 2 waiting lists.",
            EntrantRemovalResult(3, 2).summary("Cole")
        )
    }
}