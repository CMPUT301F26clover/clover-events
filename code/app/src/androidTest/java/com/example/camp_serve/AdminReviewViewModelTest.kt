package com.example.camp_serve.ui.admin.campsites

import com.example.camp_serve.data.CampsiteRepository
import com.example.camp_serve.data.TempReviewRepo
import com.example.camp_serve.model.Campsite
import com.example.camp_serve.model.Review
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for [AdminReviewsViewModel] covering US 03.09.01 and US 03.10.01.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AdminReviewsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun load_populatesReviewsAndCampsiteNameForSelectedCampsite() = runTest {
        val reviewRepo = TempReviewRepo()
        // TempReviewRepo starts with "res-02" for "camp-02" (rating = 4).
        // Add a second review for "camp-02" and one for a different campsite.
        val secondReview = Review(
            id = "res-03",
            campsiteId = "camp-02",
            campsiteName = "Maligne Ridge",
            entrantId = "entrant-02",
            entrantName = "Jordan Lee",
            rating = 2,
            text = "Inappropriate policy-violating comment",
            createdAt = 2L
        )
        val otherCampsiteReview = Review(
            id = "res-99",
            campsiteId = "camp-99",
            campsiteName = "Banff Pines",
            entrantId = "entrant-03",
            entrantName = "Taylor Chen",
            rating = 5,
            text = "Amazing stay!",
            createdAt = 3L
        )
        reviewRepo.saveReview(secondReview)
        reviewRepo.saveReview(otherCampsiteReview)

        val campsiteRepo = FakeCampsiteRepo(
            listOf(
                Campsite(id = "camp-02", name = "Maligne Ridge", rating = 3.0),
                Campsite(id = "camp-99", name = "Banff Pines", rating = 5.0)
            )
        )

        val vm = AdminReviewsViewModel(
            campsiteId = "camp-02",
            reviewRepo = reviewRepo,
            campsiteRepo = campsiteRepo
        )
        advanceUntilIdle()

        assertFalse(vm.isLoading)
        assertNull(vm.error)
        assertEquals("Maligne Ridge", vm.campsiteName)
        assertEquals(2, vm.reviews.size)
        assertTrue(vm.reviews.all { it.campsiteId == "camp-02" })
    }

    @Test
    fun remove_deletesReviewRecalculatesAverageRatingAndSetsConfirmationMessage() = runTest {
        val reviewRepo = TempReviewRepo() // contains "res-02" (camp-02, rating = 4)
        val violatingReview = Review(
            id = "res-03",
            campsiteId = "camp-02",
            campsiteName = "Maligne Ridge",
            entrantId = "entrant-02",
            entrantName = "Jordan Lee",
            rating = 1,
            text = "Spam and abusive language",
            createdAt = 2L
        )
        reviewRepo.saveReview(violatingReview)

        val campsiteRepo = FakeCampsiteRepo(
            listOf(Campsite(id = "camp-02", name = "Maligne Ridge", rating = 2.5))
        )

        val vm = AdminReviewsViewModel(
            campsiteId = "camp-02",
            reviewRepo = reviewRepo,
            campsiteRepo = campsiteRepo
        )
        advanceUntilIdle()

        // Admin confirms removal of the violating rating/review
        vm.remove(violatingReview)
        advanceUntilIdle()

        // 1. Removed from repository and UI list
        assertNull(reviewRepo.getReviewForReservation("res-03"))
        assertEquals(1, vm.reviews.size)
        assertEquals("res-02", vm.reviews.single().id)

        // 2. Campsite rating summary recalculated from remaining review (4.0)
        val updatedCampsite = campsiteRepo.getCampsite("camp-02")
        assertEquals(4.0, updatedCampsite?.rating ?: 0.0, 0.001)

        // 3. Confirmation message emitted and can be cleared
        assertEquals("Rating and review removed", vm.message)
        vm.messageShown()
        assertNull(vm.message)
    }

    @Test
    fun remove_lastReviewSetsCampsiteRatingSummaryToZero() = runTest {
        val reviewRepo = TempReviewRepo() // only "res-02" for "camp-02"
        val campsiteRepo = FakeCampsiteRepo(
            listOf(Campsite(id = "camp-02", name = "Maligne Ridge", rating = 4.0))
        )

        val vm = AdminReviewsViewModel(
            campsiteId = "camp-02",
            reviewRepo = reviewRepo,
            campsiteRepo = campsiteRepo
        )
        advanceUntilIdle()

        val soleReview = vm.reviews.single()
        vm.remove(soleReview)
        advanceUntilIdle()

        assertTrue(vm.reviews.isEmpty())
        assertEquals(0.0, campsiteRepo.getCampsite("camp-02")?.rating ?: -1.0, 0.001)
        assertEquals("Rating and review removed", vm.message)
    }

    /**
     * Lightweight in-memory [CampsiteRepository] for unit tests.
     */
    private class FakeCampsiteRepo(initial: List<Campsite>) : CampsiteRepository {
        private val items = initial.associateBy { it.id }.toMutableMap()

        override suspend fun getAllCampsites(): List<Campsite> = items.values.toList()

        override suspend fun getCampsitesForOwner(ownerId: String): List<Campsite> =
            items.values.filter { it.ownerId == ownerId }

        override suspend fun getCampsite(id: String): Campsite? = items[id]

        override suspend fun addCampsite(campsite: Campsite) {
            items[campsite.id] = campsite
        }

        override suspend fun updateCampsite(campsite: Campsite) {
            items[campsite.id] = campsite
        }

        override suspend fun deleteCampsite(id: String) {
            items.remove(id)
        }
    }
}