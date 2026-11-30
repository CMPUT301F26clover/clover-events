package com.example.camp_serve.service

import com.example.camp_serve.data.CampsiteRepository
import com.example.camp_serve.data.LotteryCancellation
import com.example.camp_serve.data.OwnerRepository
import com.example.camp_serve.data.ReservationRecordRepository
import com.example.camp_serve.data.UserAccountRepository
import com.example.camp_serve.model.UserRole
import com.example.camp_serve.service.todayString
import kotlinx.coroutines.CancellationException

/*
 * OwnerRemovalService.kt
 * Removes a campsite owner who breaks the app policy, and everything attached to them
 * (US 03.xx "remove campsite owners").
 * The app has no payment fields, so cancelling a reservation is the refund.
 * Outstanding issues: entrants whose reservations are cancelled are not notified;
 * they see "cancelled" on My Reservations.
 */

/**
 * What a removal did, for the confirmation message.
 *
 * @property lotteriesCancelled lotteries closed
 * @property reservationsCancelled active or upcoming reservations cancelled
 * @property campsitesDeleted campsites deleted
 */
data class OwnerRemovalResult(
    val lotteriesCancelled: Int,
    val reservationsCancelled: Int,
    val campsitesDeleted: Int
) {
    /** Text for the admin's snackbar, e.g. "Removed Sam. Cancelled 2 lotteries ...". */
    fun summary(ownerName: String): String =
        "Removed $ownerName. Cancelled ${count(lotteriesCancelled, "lottery", "lotteries")} " +
                "and ${count(reservationsCancelled, "reservation", "reservations")}, " +
                "deleted ${count(campsitesDeleted, "campsite", "campsites")}."

    private fun count(n: Int, one: String, many: String) = "$n " + if (n == 1) one else many
}

/**
 * Removes an owner and cascades to their lotteries, reservations and campsites.
 *
 * The steps run in a safe order. The owner is locked out first and the profile is
 * deleted last, so if a step fails the owner stays in the admin list and removing
 * them again finishes the job (every step can be repeated).
 *
 * @param accounts the users collection, used to check for admins and take the owner role away
 * @param owners the owner profiles
 * @param campsites the campsites
 * @param reservations the saved reservations
 * @param lotteries cancels lotteries
 * @param deleteImage deletes a campsite's stored photo; a failure does not stop the removal
 * @param today today's date as "YYYY-MM-DD", to tell upcoming from past stays
 */
class OwnerRemovalService(
    private val accounts: UserAccountRepository,
    private val owners: OwnerRepository,
    private val campsites: CampsiteRepository,
    private val reservations: ReservationRecordRepository,
    private val lotteries: LotteryCancellation,
    private val deleteImage: suspend (String) -> Unit = {},
    private val today: () -> String = ::todayString
) {

    /**
     * Removes one campsite owner.
     *
     * @param ownerId the owner's id (their device id)
     * @return what was cancelled and deleted
     * @throws IllegalArgumentException if the account is an admin; nothing is changed
     */
    suspend fun removeOwner(ownerId: String): OwnerRemovalResult {
        require(ownerId.isNotBlank()) { "Owner id must not be blank." }
        require(UserRole.ADMIN !in accounts.getRoles(ownerId)) {
            "Admin accounts can't be removed."
        }

        // 1. lock them out first
        accounts.removeOwnerRole(ownerId)

        // 2. cancel active and upcoming reservations at their campsites
        val ownerCampsites = campsites.getCampsitesForOwner(ownerId)
        val cancelled = cancelReservations(ownerId, ownerCampsites.map { it.id })

        // 3. cancel their lotteries
        val lotteriesCancelled = lotteries.cancelForOwner(ownerId)

        // 4. delete their campsites and photos
        for (campsite in ownerCampsites) {
            if (campsite.imageUrl.isNotBlank()) {
                try {
                    deleteImage(campsite.imageUrl)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // a photo that can't be deleted does not stop the removal
                }
            }
            campsites.deleteCampsite(campsite.id)
        }

        // 5. delete the profile last, so a failure above leaves them in the list
        owners.deleteOwner(ownerId)

        return OwnerRemovalResult(lotteriesCancelled, cancelled, ownerCampsites.size)
    }

    /** Cancels reservations that are still active and not over, by owner or by campsite. */
    private suspend fun cancelReservations(ownerId: String, campsiteIds: List<String>): Int {
        val found = linkedMapOf<String, com.example.camp_serve.model.Reservation>()
        for (r in reservations.getReservationsForOwner(ownerId)) found[r.id] = r
        for (campsiteId in campsiteIds) {
            for (r in reservations.getReservationsForCampsite(campsiteId)) found[r.id] = r
        }
        val now = today()
        var count = 0
        for (r in found.values) {
            if (r.status == "active" && r.endDate >= now) {
                reservations.updateStatus(r.id, "cancelled")
                count++
            }
        }
        return count
    }
}