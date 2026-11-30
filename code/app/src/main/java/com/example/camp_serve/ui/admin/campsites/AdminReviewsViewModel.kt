// Loads and removes campsite ratings and reviews for the administrator (US 03.09.01, US 03.10.01).
package com.example.camp_serve.ui.admin.campsites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.camp_serve.data.CampsiteRepository
import com.example.camp_serve.data.FirestoreCampsiteRepo
import com.example.camp_serve.data.FirestoreReviewRepo
import com.example.camp_serve.data.ReviewRepository
import com.example.camp_serve.model.Review
import com.example.camp_serve.service.averageRating
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Loads campsite ratings and written reviews and allows an administrator to remove
 * entries that violate app policy while keeping the campsite's rating summary updated.
 */
class AdminReviewsViewModel(
    private val campsiteId: String,
    private val reviewRepo: ReviewRepository = FirestoreReviewRepo(),
    private val campsiteRepo: CampsiteRepository = FirestoreCampsiteRepo()
) : ViewModel() {

    var campsiteName by mutableStateOf("")
        private set

    var reviews by mutableStateOf<List<Review>>(emptyList())
        private set

    var isLoading by mutableStateOf(true)
        private set

    var isRemoving by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    /** One-time message for the screen to show, e.g. "Rating and review removed". */
    var message by mutableStateOf<String?>(null)
        private set

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            isLoading = true
            try {
                val campsite = campsiteRepo.getCampsite(campsiteId)
                val loadedReviews = reviewRepo.getReviewsForCampsite(campsiteId)
                campsiteName = campsite?.name?.ifBlank { campsiteId }
                    ?: loadedReviews.firstOrNull()?.campsiteName?.ifBlank { campsiteId }
                            ?: campsiteId
                reviews = loadedReviews
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Could not load ratings and reviews"
            } finally {
                isLoading = false
            }
        }
    }

    /**
     * Deletes the rating/review from the repository, recalculates the campsite's
     * average rating, updates the campsite record, and removes it from the displayed list.
     */
    fun remove(review: Review) {
        if (isRemoving) return
        viewModelScope.launch {
            isRemoving = true
            try {
                reviewRepo.deleteReview(review.id)
                val remaining = reviewRepo.getReviewsForCampsite(campsiteId)
                val updatedAverage = averageRating(remaining)
                campsiteRepo.getCampsite(campsiteId)?.let { campsite ->
                    campsiteRepo.updateCampsite(campsite.copy(rating = updatedAverage))
                }
                reviews = remaining
                message = "Rating and review removed"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Couldn't remove rating/review: ${e.message}"
            } finally {
                isRemoving = false
            }
        }
    }

    fun messageShown() {
        message = null
    }
}