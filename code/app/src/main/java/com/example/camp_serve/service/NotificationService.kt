package com.example.camp_serve.service

import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.data.FirestoreEntrantRepo
import com.example.camp_serve.data.FirestoreNotificationLogRepo
import com.example.camp_serve.data.FirestoreNotificationRepo
import com.example.camp_serve.data.NotificationLogRepository
import com.example.camp_serve.data.NotificationRepository
import com.example.camp_serve.model.Entrant
import com.example.camp_serve.model.Lottery
import com.example.camp_serve.model.LotteryResult
import com.example.camp_serve.model.Notification
import com.example.camp_serve.model.NotificationLog
import com.example.camp_serve.model.NotificationStatus
import com.example.camp_serve.model.NotificationType
import com.example.camp_serve.model.Reservation
import kotlinx.coroutines.CancellationException
import java.util.UUID

/*
 * NotificationService.kt builds and saves notifications for entrants.
 * - Win notices after a draw
 * - "Not selected" notices after a draw
 * - Waitlist notifications from the owner
 * - Reservation confirmations and cancellations
 * Entrants who turned notifications off are saved as OPTED_OUT: they get
 * no alert, but the draw result itself is still saved on the lottery.
 * Every notification is also written to the admin notification log.
 *
 * Outstanding issues: draw notifications are written after the draw is saved.
 * The draw service retries the notification hook a limited number of times, but
 * there is no durable retry if those attempts fail or the process stops.
 */

/**
 * Sends notifications by saving them to a [NotificationRepository].
 *
 * The repositories are only created when first used, so local tests that never send
 * anything can call `NotificationService()` without Firebase.
 *
 * @param repository where notifications are saved; Firestore by default
 * @param entrantRepository used to look up names and opt-outs; Firestore by default
 * @param logRepository the admin notification log (US 03.08.01); Firestore by default
 * @param clock current time in Unix epoch milliseconds
 * @param newId makes a unique id for each waitlist notification
 */
class NotificationService(
    repository: NotificationRepository? = null,
    entrantRepository: EntrantRepository? = null,
    logRepository: NotificationLogRepository? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    private val storage by lazy { repository ?: FirestoreNotificationRepo() }

    // Only getEntrantsByIds is used, which does not depend on the repo's own entrant id.
    private val entrants by lazy { entrantRepository ?: FirestoreEntrantRepo("notification-service") }

    private val logs by lazy { logRepository ?: FirestoreNotificationLogRepo() }

    /**
     * Notifies every winner and every entrant who was not selected
     * in a saved draw. Each entrant gets exactly one notice per draw;
     * calling this again for the same draw overwrites the same documents instead of
     * adding more.
     *
     * @param lottery the lottery that was drawn
     * @param result the saved draw result
     * @return the notifications that were saved (empty if no one joined)
     */
    suspend fun sendDrawResult(lottery: Lottery, result: LotteryResult): List<Notification> {
        val everyone = (result.winnerIds + result.loserIds).distinct()
        if (everyone.isEmpty()) return emptyList()
        val profiles = profiles(everyone)
        val notifications = buildDrawNotifications(lottery, result, optedOut(profiles), clock())
        storage.saveAll(notifications)
        log(notifications, profiles)
        return notifications
    }

    /**
     * Sends the owner's notification to every entrant on a lottery's waitlist.
     * Entrants who turned notifications off are saved as OPTED_OUT and don't receive it.
     *
     * @param lottery the lottery, loaded with its waitlist
     * @param ownerId the owner sending it; must own the lottery
     * @param message what to send
     * @return the notifications that were saved, one per entrant on the waitlist
     * @throws IllegalArgumentException if the notification is empty or the sender is not the owner
     */
    suspend fun sendToWaitlist(
        lottery: Lottery,
        ownerId: String,
        message: String
    ): List<Notification> {
        require(message.isNotBlank()) { EMPTY_NOTIFICATION }
        require(ownerId == lottery.ownerId) { "Only the lottery's owner can notify its waitlist." }
        val recipients = lottery.getWaitingList(ownerId).map { it.id }.distinct()
        if (recipients.isEmpty()) return emptyList()
        val profiles = profiles(recipients)
        val notifications = buildWaitlistNotifications(
            lottery = lottery,
            message = message,
            recipients = recipients,
            optedOut = optedOut(profiles),
            now = clock(),
            batchId = newId()
        )
        storage.saveAll(notifications)
        log(notifications, profiles)
        return notifications
    }

    /**
     * Tells the entrant their reservation is confirmed, or that it was cancelled
     * (by them) or rejected (by the owner). Sending the same update twice saves the
     * same notification again instead of a second one.
     *
     * @param reservation the reservation, with its current status
     * @return the saved notification
     */
    suspend fun sendReservationUpdate(reservation: Reservation): Notification {
        val profiles = profiles(listOf(reservation.entrantId))
        val notification = buildReservationNotification(reservation, optedOut(profiles), clock())
        storage.saveAll(listOf(notification))
        log(listOf(notification), profiles)
        return notification
    }

    /** Entrant profiles by id. Entrants with no profile are simply missing. */
    private suspend fun profiles(ids: List<String>): Map<String, Entrant> =
        entrants.getEntrantsByIds(ids).associateBy { it.id }

    /** Ids of entrants who turned notifications off. Entrants with no profile get notified. */
    private fun optedOut(profiles: Map<String, Entrant>): Set<String> =
        profiles.values.filter { !it.notificationEnabled }.map { it.id }.toSet()

    /**
     * Writes one admin log entry per notification. A log that fails to save does not
     * undo the notification; the entrant has already been notified.
     */
    private suspend fun log(notifications: List<Notification>, profiles: Map<String, Entrant>) {
        notifications.forEach { notification ->
            try {
                logs.addNotificationLog(
                    toLog(notification, profiles[notification.recipientId]?.name.orEmpty())
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // best effort: the notification itself is saved
            }
        }
    }

    companion object {
        /** Error shown when the owner tries to send an empty notification. */
        const val EMPTY_NOTIFICATION = "Write a notification before sending."

        /** Log status for a delivered notification. */
        const val LOG_SENT = "sent"

        /** Log status for a notification skipped because of the opt-out. */
        const val LOG_OPTED_OUT = "not sent (opted out)"

        /** The campsite name(s) used in notifications. */
        fun campsiteLabel(lottery: Lottery): String =
            lottery.campsites.joinToString(", ") { it.name.ifBlank { "Campsite" } }
                .ifBlank { "Campsite" }

        fun winMessage(campsite: String): String =
            "You won the lottery for $campsite! Open My Wins to choose your campsite and " +
                "dates during the booking period."

        /** The text of a reservation update for its current status. */
        fun reservationMessage(reservation: Reservation): String {
            val stay = "${reservation.startDate} to ${reservation.endDate}"
            return when (reservation.status) {
                "cancelled" -> "Your reservation at ${reservation.campsiteName} for $stay was cancelled. " +
                    "Confirmation number: ${reservation.id}."
                "rejected" -> "The campsite owner cancelled your reservation at ${reservation.campsiteName} " +
                    "for $stay. Confirmation number: ${reservation.id}."
                else -> "Your reservation at ${reservation.campsiteName} for $stay is confirmed. " +
                    "Confirmation number: ${reservation.id}."
            }
        }

        /**
         * One notification for a reservation update, with a fixed id per reservation and
         * status. Sent by the system on behalf of the campsite's owner.
         */
        fun buildReservationNotification(
            reservation: Reservation,
            optedOut: Set<String>,
            now: Long
        ): Notification {
            val cancelled = reservation.status == "cancelled" || reservation.status == "rejected"
            return Notification(
                id = "reservation-${reservation.id}-${reservation.status}",
                batchId = "reservation-${reservation.id}-${reservation.status}",
                recipientId = reservation.entrantId,
                senderId = reservation.ownerId,
                lotteryId = reservation.lotteryId,
                campsiteName = reservation.campsiteName,
                type = if (cancelled) NotificationType.SYSTEM_CANCELLED else NotificationType.SYSTEM_RESERVED,
                message = reservationMessage(reservation),
                sentAt = now,
                status = statusFor(reservation.entrantId, optedOut)
            )
        }

        fun loseMessage(campsite: String): String =
            "You were not selected in the lottery for $campsite this time."

        /** Fixed id for one entrant's notice from one draw, so it is never saved twice. */
        fun drawNotificationId(lotteryId: String, drawNumber: Long, entrantId: String): String =
            "draw-$lotteryId-$drawNumber-$entrantId"

        /**
         * Builds one win notice per winner and one "not selected" notice per other
         * entrant, sent by the system on behalf of the lottery's owner.
         */
        fun buildDrawNotifications(
            lottery: Lottery,
            result: LotteryResult,
            optedOut: Set<String>,
            now: Long
        ): List<Notification> {
            val campsite = campsiteLabel(lottery)
            val winners = result.winnerIds.distinct()
            val losers = result.loserIds.distinct().filter { it !in winners }
            fun build(id: String, type: NotificationType, message: String, batch: String) =
                Notification(
                    id = drawNotificationId(lottery.id, result.drawNumber, id),
                    batchId = "draw-${lottery.id}-${result.drawNumber}-$batch",
                    recipientId = id,
                    senderId = lottery.ownerId,
                    lotteryId = lottery.id,
                    campsiteName = campsite,
                    type = type,
                    message = message,
                    sentAt = now,
                    status = statusFor(id, optedOut)
                )
            return winners.map { build(it, NotificationType.SYSTEM_WIN, winMessage(campsite), "win") } +
                losers.map { build(it, NotificationType.SYSTEM_LOSE, loseMessage(campsite), "lose") }
        }

        /** Builds one waitlist notification per recipient, all sharing [batchId]. */
        fun buildWaitlistNotifications(
            lottery: Lottery,
            message: String,
            recipients: List<String>,
            optedOut: Set<String>,
            now: Long,
            batchId: String
        ): List<Notification> {
            val campsite = campsiteLabel(lottery)
            return recipients.distinct().map { id ->
                Notification(
                    id = "$batchId-$id",
                    batchId = batchId,
                    recipientId = id,
                    senderId = lottery.ownerId,
                    lotteryId = lottery.id,
                    campsiteName = campsite,
                    type = NotificationType.OWNER,
                    message = message.trim(),
                    sentAt = now,
                    status = statusFor(id, optedOut)
                )
            }
        }

        /**
         * The admin log entry for a notification. It reuses the notification's id, so
         * logging the same notification twice does not create a second entry.
         */
        fun toLog(notification: Notification, recipientName: String): NotificationLog =
            NotificationLog(
                id = notification.id,
                recipientId = notification.recipientId,
                recipientName = recipientName,
                campsite = notification.campsiteName,
                message = notification.message,
                sentAt = notification.sentAt,
                status = if (notification.status == NotificationStatus.SENT) LOG_SENT else LOG_OPTED_OUT
            )

        private fun statusFor(id: String, optedOut: Set<String>) =
            if (id in optedOut) NotificationStatus.OPTED_OUT else NotificationStatus.SENT
    }
}
