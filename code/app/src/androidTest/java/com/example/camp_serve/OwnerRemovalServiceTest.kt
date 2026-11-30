package com.example.camp_serve

import com.example.camp_serve.data.LotteryCancellation
import com.example.camp_serve.data.TempCampsiteRepo
import com.example.camp_serve.data.TempOwnerRepo
import com.example.camp_serve.data.TempReservationRecordRepo
import com.example.camp_serve.data.UserAccountRepository
import com.example.camp_serve.model.Campsite
import com.example.camp_serve.model.UserRole
import com.example.camp_serve.service.OwnerRemovalService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/*
 * OwnerRemovalServiceTest.kt
 * Tests for OwnerRemovalService, used when an admin removes a campsite owner: the owner
 * loses the role and profile, their lotteries and upcoming reservations are cancelled,
 * and their campsites deleted. Admins can't be removed. Uses fakes and Temp repos.
 */

class OwnerRemovalServiceTest {

    // fake users collection: remembers who lost the owner role
    private class FakeAccounts(private val admins: Set<String> = emptySet()) : UserAccountRepository {
        val ownerRoleRemoved = mutableListOf<String>()
        val entrantRoleRemoved = mutableListOf<String>()

        override suspend fun getRoles(id: String): Set<UserRole> =
            if (id in admins) setOf(UserRole.ENTRANT, UserRole.ADMIN) else UserRole.DEFAULT_ROLES

        override suspend fun getAdminIds(): Set<String> = admins

        override suspend fun removeOwnerRole(id: String) {
            ownerRoleRemoved.add(id)
        }

        override suspend fun removeEntrantRole(id: String) {
            entrantRoleRemoved.add(id)
        }
    }

    // fake lotteries: pretends each owner has 2 open lotteries
    private class FakeLotteries(private val fails: Boolean = false) : LotteryCancellation {
        val cancelledFor = mutableListOf<String>()
        override suspend fun cancelForOwner(ownerId: String): Int {
            if (fails) throw IllegalStateException("Firestore is down")
            cancelledFor.add(ownerId)
            return 2
        }
    }

    private val campsites = TempCampsiteRepo()
    private val owners = TempOwnerRepo()
    private val reservations = TempReservationRecordRepo()
    private val deletedImages = mutableListOf<String>()

    // today is fixed so the tests don't break when the demo dates pass
    private fun service(
        accounts: UserAccountRepository = FakeAccounts(),
        lotteries: LotteryCancellation = FakeLotteries(),
        deleteImage: suspend (String) -> Unit = { deletedImages.add(it) }
    ) = OwnerRemovalService(
        accounts = accounts,
        owners = owners,
        campsites = campsites,
        reservations = reservations,
        lotteries = lotteries,
        deleteImage = deleteImage,
        today = { "2026-11-30" }
    )

    @Test
    fun removeOwner_removesEverythingAttachedToThem() = runBlocking {
        val accounts = FakeAccounts()
        val lotteries = FakeLotteries()

        val result = service(accounts, lotteries).removeOwner("fake-owner-01")

        // locked out, profile gone
        assertEquals(listOf("fake-owner-01"), accounts.ownerRoleRemoved)
        assertEquals(listOf("fake-owner-02"), owners.getAllOwners().map { it.id })
        // lotteries cancelled
        assertEquals(listOf("fake-owner-01"), lotteries.cancelledFor)
        assertEquals(2, result.lotteriesCancelled)
        // upcoming reservation cancelled; past, cancelled and rejected ones left alone
        assertEquals("cancelled", reservations.getReservation("res-01")?.status)
        assertEquals("active", reservations.getReservation("res-02")?.status)
        assertEquals("cancelled", reservations.getReservation("res-03")?.status)
        assertEquals("rejected", reservations.getReservation("res-04")?.status)
        assertEquals(1, result.reservationsCancelled)
        // campsites deleted
        assertTrue(campsites.getAllCampsites().isEmpty())
        assertEquals(2, result.campsitesDeleted)
    }

    @Test
    fun removeOwner_admin_isRefusedAndChangesNothing() = runBlocking {
        val accounts = FakeAccounts(admins = setOf("fake-owner-01"))
        try {
            service(accounts).removeOwner("fake-owner-01")
            fail("an admin must not be removed")
        } catch (e: IllegalArgumentException) {
            // expected
        }
        assertTrue(accounts.ownerRoleRemoved.isEmpty())
        assertEquals(2, owners.getAllOwners().size)
        assertEquals(2, campsites.getAllCampsites().size)
        assertEquals("active", reservations.getReservation("res-01")?.status)
    }

    @Test
    fun removeOwner_leavesOtherOwnersAlone() = runBlocking {
        val result = service().removeOwner("fake-owner-02")

        assertEquals(0, result.campsitesDeleted)
        assertEquals(0, result.reservationsCancelled)
        assertEquals(listOf("fake-owner-01"), owners.getAllOwners().map { it.id })
        assertEquals(2, campsites.getAllCampsites().size)
        assertEquals("active", reservations.getReservation("res-01")?.status)
    }

    @Test
    fun removeOwner_photoThatFailsToDelete_doesNotStopTheRemoval() = runBlocking {
        campsites.addCampsite(
            Campsite(id = "camp-photo", ownerId = "fake-owner-02", name = "Photo Site",
                imageUrl = "https://example.com/photo.jpg")
        )

        val result = service(deleteImage = { throw IllegalStateException("storage is down") })
            .removeOwner("fake-owner-02")

        assertEquals(1, result.campsitesDeleted)
        assertEquals(null, campsites.getCampsite("camp-photo"))
        assertEquals(listOf("fake-owner-01"), owners.getAllOwners().map { it.id })
    }

    @Test
    fun removeOwner_deletesThePhotoOfEachCampsite() = runBlocking {
        campsites.addCampsite(
            Campsite(id = "camp-photo", ownerId = "fake-owner-02", name = "Photo Site",
                imageUrl = "https://example.com/photo.jpg")
        )

        service().removeOwner("fake-owner-02")

        assertEquals(listOf("https://example.com/photo.jpg"), deletedImages)
    }

    @Test
    fun removeOwner_failureLeavesProfileSoItCanBeRetried() = runBlocking {
        try {
            service(lotteries = FakeLotteries(fails = true)).removeOwner("fake-owner-01")
            fail("the failure should be passed on")
        } catch (e: IllegalStateException) {
            // expected
        }
        // still in the list, so the admin can try again
        assertEquals(2, owners.getAllOwners().size)

        // retrying with a working service finishes the job
        service().removeOwner("fake-owner-01")
        assertEquals(listOf("fake-owner-02"), owners.getAllOwners().map { it.id })
    }

    @Test
    fun summary_readsCorrectlyForOneAndMany() {
        val many = com.example.camp_serve.service.OwnerRemovalResult(2, 3, 1)
        assertEquals(
            "Removed Sam. Cancelled 2 lotteries and 3 reservations, deleted 1 campsite.",
            many.summary("Sam")
        )
        val one = com.example.camp_serve.service.OwnerRemovalResult(1, 1, 2)
        assertEquals(
            "Removed Sam. Cancelled 1 lottery and 1 reservation, deleted 2 campsites.",
            one.summary("Sam")
        )
    }
}