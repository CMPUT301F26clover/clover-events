package com.example.camp_serve.service

import com.example.camp_serve.data.ReservationRecordRepository
import com.example.camp_serve.model.Reservation
import kotlinx.coroutines.CancellationException

/*
 * ReservationNotices.kt
 * Sends the entrant a notification when their reservation is cancelled by them
 * or rejected by the campsite owner, by wrapping the repository the
 * reservation screens already use. Confirmations of new reservations are sent by the
 * Reserve screen. The confirmation screen also offers the same details as a CSV file.
 * Outstanding issues: if the notification fails to save, the status change still stands
 * and no notification is retried.
 */

/**
 * A [ReservationRecordRepository] that also notifies the entrant after a reservation is
 * cancelled or rejected. Everything else goes straight to [records].
 *
 * @param records where reservations are actually saved
 * @param notifications sends the notification; created only when first needed
 */
class ReservationNotices(
    private val records: ReservationRecordRepository,
    notifications: NotificationService? = null
) : ReservationRecordRepository by records {
    private val notices by lazy { notifications ?: NotificationService() }

    override suspend fun updateStatus(id: String, status: String) {
        records.updateStatus(id, status)
        if (status == "cancelled" || status == "rejected") {
            notifyQuietly(records.getReservation(id) ?: return, notices)
        }
    }
}

/**
 * Sends a reservation update, without letting a failed notification undo the change
 * the entrant or owner just made.
 *
 * @param reservation the reservation with its new status
 * @param notifications the notification service to use
 * @return true if the notification was saved
 */
suspend fun notifyQuietly(reservation: Reservation, notifications: NotificationService): Boolean = try {
    notifications.sendReservationUpdate(reservation)
    true
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    false
}
