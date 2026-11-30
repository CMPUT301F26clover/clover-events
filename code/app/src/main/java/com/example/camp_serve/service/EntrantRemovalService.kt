package com.example.camp_serve.service

import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.data.LotteryWaitlistRemoval
import com.example.camp_serve.data.ReservationRecordRepository
import com.example.camp_serve.data.UserAccountRepository
import com.example.camp_serve.model.UserRole
import com.example.camp_serve.service.todayString

/*
 * EntrantRemovalService.kt
 * Removes an entrant profile that breaks the app policy, and the reservations
 * attached to it (US 03.02.01 "remove profiles").
 * Outstanding issues: a lottery whose registration has ended keeps the entrant in its
 * history, and the owners of the cancelled reservations are not notified; they see
 * "cancelled".
 */

/**
 * What an entrant removal did, for the confirmation message.
 *
 * @property reservationsCancelled active or upcoming reservations cancelled
 * @property waitlistsLeft lottery waiting lists the entrant was taken off
 */
data class EntrantRemovalResult(
    val reservationsCancelled: Int,
    val waitlistsLeft: Int = 0
) {
    /** Text for the admin's snackbar, e.g. "Removed Cole. Cancelled 1 reservation and ...". */
    fun summary(entrantName: String): String =
        "Removed $entrantName. Cancelled ${count(reservationsCancelled, "reservation", "reservations")} " +
                "and removed from ${count(waitlistsLeft, "waiting list", "waiting lists")}."

    private fun count(n: Int, one: String, many: String) = "$n " + if (n == 1) one else many
}

/**
 * Removes an entrant and cancels their active and upcoming reservations.
 *
 * The steps run in a safe order: the entrant role is taken away first and the
 * profile is deleted last, so if a step fails the entrant stays in the admin list
 * and removing them again finishes the job (every step can be repeated).
 *
 * @param accounts the users collection, used to check for admins and take the entrant role away
 * @param entrants the entrant profiles
 * @param reservations the saved reservations
 * @param waitlists takes the entrant off lottery waiting lists; does nothing by default
 * @param today today's date as "YYYY-MM-DD", to tell upcoming from past stays
 */
class EntrantRemovalService(
    private val accounts: UserAccountRepository,
    private val entrants: EntrantRepository,
    private val reservations: ReservationRecordRepository,
    private val waitlists: LotteryWaitlistRemoval = LotteryWaitlistRemoval { 0 },
    private val today: () -> String = ::todayString
) {

    /**
     * Removes one entrant.
     *
     * @param entrantId the entrant's id (their device id)
     * @return what was cancelled
     * @throws IllegalArgumentException if the account is an admin; nothing is changed
     */
    suspend fun removeEntrant(entrantId: String): EntrantRemovalResult {
        require(entrantId.isNotBlank()) { "Entrant id must not be blank." }
        require(UserRole.ADMIN !in accounts.getRoles(entrantId)) {
            "Admin accounts can't be removed."
        }

        // 1. take the entrant role away first
        accounts.removeEntrantRole(entrantId)

        // 2. cancel active and upcoming reservations
        val now = today()
        var cancelled = 0
        for (r in reservations.getReservationsForEntrant(entrantId)) {
            if (r.status == "active" && r.endDate >= now) {
                reservations.updateStatus(r.id, "cancelled")
                cancelled++
            }
        }

        // 3. take them off lottery waiting lists
        val waitlistsLeft = waitlists.removeEntrant(entrantId)

        // 4. delete the profile last, so a failure above leaves them in the list
        entrants.deleteEntrant(entrantId)

        return EntrantRemovalResult(cancelled, waitlistsLeft)
    }
}