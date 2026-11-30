package com.example.camp_serve.data

import android.util.Base64
import com.example.camp_serve.model.Campsite
import com.example.camp_serve.model.CampsiteOffer
import com.example.camp_serve.model.Reservation
import com.example.camp_serve.model.StayDates
import com.example.camp_serve.model.StayNights
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/*
 * FirestoreWinsRepo.kt
 * Builds an entrant's offers from the lotteries they won and the current campsite
 * details, and reserves or declines a win in Firestore.
 * Booked nights are kept in "bookedNights/{campsiteId}_{night}", so two winners can
 * never book the same night: reserving checks and writes them in one transaction,
 * and FirestoreReservationRecordRepo frees them when a reservation is cancelled or rejected.
 * Outstanding issues: reservations made before booked nights were tracked only block
 * their nights in the dates shown, not inside the reserving transaction.
 */

/**
 * Loads, reserves and declines lottery wins in Firestore.
 *
 * @param db Firestore instance containing lotteries, campsites and reservations
 * @param clock supplies the current time in Unix epoch milliseconds
 */
class FirestoreWinsRepo(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val clock: () -> Long = System::currentTimeMillis
) : WinsRepository {
    /** Encodes an identifier so it is safe inside other ids and navigation routes. */
    private fun encodeId(id: String): String =
        Base64.encodeToString(id.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private fun validId(id: String): String {
        require(id.isNotBlank() && '/' !in id && id != "." && id != "..") { "Invalid id." }
        return id
    }

    /** The entrant's decline of one lottery win. */
    private fun declineDoc(entrantId: String, lotteryId: String) =
        db.collection("entrants").document(entrantId).collection("declinedWins").document(encodeId(lotteryId))

    /** The one reservation a win can be used for. */
    private fun winReservationId(lotteryId: String, entrantId: String) =
        "win_${encodeId(lotteryId)}_${encodeId(entrantId)}"

    private fun nightDoc(campsiteId: String, night: String) =
        db.collection(BOOKED_NIGHTS).document("${campsiteId}_$night")

    /** Whether a saved lottery still lets this winner reserve or decline. */
    private fun isActiveWin(lottery: LotteryDocument, entrantId: String, now: Long): Boolean =
        entrantId in lottery.winnerIds && lottery.drawNumber > 0 &&
            lottery.state != "CLOSED" && now < lottery.bookingEnd

    /**
     * Loads unexpired wins that weren't reserved or declined, with each campsite's free nights.
     * @param entrantId identifier of the winning entrant
     * @return one offer per campsite in each won lottery
     * @throws IllegalArgumentException if the entrant ID is invalid
     * @throws Exception if a Firestore read fails
     */
    override suspend fun getWins(entrantId: String): List<CampsiteOffer> {
        validId(entrantId)
        val now = clock()
        val today = StayNights.today(now)
        val snapshots = db.collection("lotteries").whereArrayContains("winnerIds", entrantId).get().await()
        val offers = mutableListOf<CampsiteOffer>()
        for (snapshot in snapshots.documents) {
            val lottery = snapshot.toObject(LotteryDocument::class.java) ?: continue
            if (!isActiveWin(lottery, entrantId, now)) continue
            val declined = declineDoc(entrantId, snapshot.id).get().await()
            if (declined.getLong("drawNumber") == lottery.drawNumber) continue
            val used = db.collection("reservations").document(winReservationId(snapshot.id, entrantId)).get().await()
            if (used.exists()) continue
            val owners = listOf(lottery.ownerId) + lottery.partnerOwnerIds
            for (site in lottery.campsites) {
                if (site.id.isBlank()) continue
                val current = db.collection("campsites").document(site.id).get().await()
                    .toObject(Campsite::class.java) ?: continue
                // the campsite must still belong to the owner who listed it in this lottery
                if (current.ownerId != site.ownerId || current.ownerId !in owners) continue
                val free = StayNights.free(current.availableDates, bookedNights(site.id), today)
                offers.add(CampsiteOffer(
                    id = "${encodeId(snapshot.id)}:${encodeId(site.id)}",
                    campsiteId = site.id,
                    campsite = current.name,
                    ownerId = current.ownerId,
                    availableDates = free.map { StayDates(it, it) },
                    rules = current.rules,
                    lotteryId = snapshot.id,
                    drawNumber = lottery.drawNumber,
                    bookingStart = lottery.bookingStart,
                    bookingEnd = lottery.bookingEnd,
                    price = current.price
                ))
            }
        }
        return offers
    }

    /** Nights already booked at a campsite, including reservations made before nights were tracked. */
    private suspend fun bookedNights(campsiteId: String): Set<String> {
        val tracked = db.collection(BOOKED_NIGHTS).whereEqualTo("campsiteId", campsiteId).get().await()
            .documents.mapNotNull { it.getString("night") }
        val reserved = db.collection("reservations").whereEqualTo("campsiteId", campsiteId).get().await()
            .documents.filter { it.getString("status") == "active" }
            .flatMap { StayNights.between(it.getString("startDate").orEmpty(), it.getString("endDate").orEmpty()) }
        return (tracked + reserved).toSet()
    }

    /**
     * Saves a decline for the current draw after checking the entrant is still a winner
     * who hasn't reserved.
     * @param lotteryId the lottery the entrant won
     * @param entrantId identifier of the entrant declining the win
     * @throws IllegalArgumentException if an identifier is invalid
     * @throws IllegalStateException if the win is no longer active
     */
    override suspend fun declineWin(lotteryId: String, entrantId: String) {
        validId(entrantId)
        val lotteryRef = db.collection("lotteries").document(validId(lotteryId))
        val reservationRef = db.collection("reservations").document(winReservationId(lotteryId, entrantId))
        val declineRef = declineDoc(entrantId, lotteryId)
        db.runTransaction { transaction ->
            val lottery = transaction.get(lotteryRef).toObject(LotteryDocument::class.java)
            val reserved = transaction.get(reservationRef).exists()
            check(lottery != null && isActiveWin(lottery, entrantId, clock()) && !reserved) {
                "This win can no longer be declined."
            }
            transaction.set(declineRef, mapOf("lotteryId" to lotteryId,
                "drawNumber" to lottery.drawNumber, "declinedAt" to clock()))
        }.await()
    }

    /**
     * Reserves one campsite from a win in a single transaction: checks the win, the
     * booking period and every night, then saves the reservation and its booked nights.
     * @throws IllegalStateException with a message for the entrant if it can't be reserved
     */
    override suspend fun reserve(
        offer: CampsiteOffer, stay: StayDates, entrantId: String, entrantName: String
    ): Reservation {
        validId(entrantId)
        val nights = StayNights.of(stay)
        check(nights.isNotEmpty()) { "Choose the nights you want to stay." }
        val lotteryRef = db.collection("lotteries").document(validId(offer.lotteryId))
        val campsiteRef = db.collection("campsites").document(validId(offer.campsiteId))
        val reservationRef = db.collection("reservations").document(winReservationId(offer.lotteryId, entrantId))
        val declineRef = declineDoc(entrantId, offer.lotteryId)
        val nightRefs = nights.map { nightDoc(offer.campsiteId, it) }
        return db.runTransaction { transaction ->
            // all reads first, as Firestore requires
            val lottery = transaction.get(lotteryRef).toObject(LotteryDocument::class.java)
            val campsite = transaction.get(campsiteRef).toObject(Campsite::class.java)
            val alreadyUsed = transaction.get(reservationRef).exists()
            val declined = transaction.get(declineRef).getLong("drawNumber")
            val taken = nightRefs.any { transaction.get(it).exists() }
            val now = clock()

            check(lottery != null && isActiveWin(lottery, entrantId, now) && declined != lottery.drawNumber) {
                "This win is no longer active."
            }
            check(now >= lottery.bookingStart) { "Booking for this win hasn't opened yet." }
            check(!alreadyUsed) { "You already reserved a campsite from this win." }
            val listed = lottery.campsites.firstOrNull { it.id == offer.campsiteId }
            check(listed != null && campsite != null && campsite.ownerId == listed.ownerId &&
                campsite.ownerId in listOf(lottery.ownerId) + lottery.partnerOwnerIds) {
                "This campsite is no longer part of the lottery."
            }
            val today = StayNights.today(now)
            check(nights.all { it >= today && it in campsite.availableDates } && !taken) {
                "Some of those nights are no longer available. Choose other dates."
            }
            val reservation = buildReservation(
                offer.copy(campsite = campsite.name, ownerId = campsite.ownerId),
                stay, entrantId, entrantName, reservationRef.id
            )
            transaction.set(reservationRef, reservation)
            nightRefs.zip(nights).forEach { (ref, night) ->
                transaction.set(ref, mapOf("campsiteId" to offer.campsiteId, "night" to night,
                    "reservationId" to reservationRef.id))
            }
            reservation
        }.await()
    }

    companion object {
        /** Collection of booked nights, one document per campsite and night. */
        const val BOOKED_NIGHTS = "bookedNights"
    }
}
