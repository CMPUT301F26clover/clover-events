package com.example.camp_serve.data

import com.example.camp_serve.model.CampsiteOffer
import com.example.camp_serve.model.Reservation
import com.example.camp_serve.model.StayDates
import com.example.camp_serve.model.StayNights

/*
 * WinsRepository.kt
 * An entrant's lottery wins: one offer per campsite in each lottery they won,
 * reserving one campsite and its nights from a win, and
 * declining a win. Also an in-memory version for tests and previews.
 * Outstanding issues: none.
 */

/** Loads an entrant's wins and reserves or declines them. */
interface WinsRepository {
    /**
     * Gets the wins an entrant can still reserve or decline: one offer per campsite,
     * with the nights still free. Wins already reserved or declined are left out.
     *
     * @param entrantId the entrant's device id
     * @return the entrant's campsite offers
     */
    suspend fun getWins(entrantId: String): List<CampsiteOffer>

    /**
     * Declines a whole win, for every campsite in that lottery.
     *
     * @param lotteryId the lottery the entrant won
     * @param entrantId id of the entrant declining
     * @throws IllegalStateException if the win can no longer be declined
     */
    suspend fun declineWin(lotteryId: String, entrantId: String)

    /**
     * Reserves one campsite from a win for the chosen nights. Each win can be used
     * for one reservation, and each night of a campsite can only be booked once.
     *
     * @param offer the campsite chosen from the win
     * @param stay the first and last night chosen
     * @param entrantId id of the entrant reserving
     * @param entrantName name saved on the reservation for the owner's list
     * @return the saved reservation
     * @throws IllegalStateException if booking isn't open, the win was used, or a night was taken
     */
    suspend fun reserve(offer: CampsiteOffer, stay: StayDates, entrantId: String, entrantName: String): Reservation
}

/**
 * Builds the reservation saved when a winner reserves. The rules are marked
 * accepted because the Reserve button is only enabled after they were.
 *
 * @param offer the offer being reserved
 * @param stay the stay the entrant chose
 * @param entrantId id of the entrant who reserved
 * @param entrantName name of the entrant, saved for the owner's list
 * @param id the reservation's id
 */
fun buildReservation(
    offer: CampsiteOffer,
    stay: StayDates,
    entrantId: String,
    entrantName: String,
    id: String = ""
): Reservation = Reservation(
    id = id,
    campsiteId = offer.campsiteId,
    campsiteName = offer.campsite,
    ownerId = offer.ownerId,
    entrantId = entrantId,
    entrantName = entrantName,
    startDate = stay.startDate,
    endDate = stay.endDate,
    status = "active",
    rulesAccepted = true,
    lotteryId = offer.lotteryId
)

/**
 * In-memory [WinsRepository] with the same rules as Firestore.
 *
 * @param offers the wins to start with; two sample offers from one lottery by default
 * @param records where reservations are saved, so they show in reservation lists
 * @param clock current time in epoch milliseconds
 */
class TempWinsRepo(
    offers: List<CampsiteOffer> = listOf(
        sampleOffer,
        sampleOffer.copy(
            id = "2",
            campsiteId = "campsite-2",
            campsite = "Mountain View Site",
            availableDates = listOf("2027-08-01", "2027-08-02", "2027-08-03").map { StayDates(it, it) }
        )
    ),
    private val records: ReservationRecordRepository? = null,
    private val clock: () -> Long = System::currentTimeMillis
) : WinsRepository {
    private val offers = offers.toMutableList()
    private val used = mutableSetOf<Pair<String, String>>()          // (entrant, lottery)
    private val booked = mutableSetOf<Pair<String, String>>()        // (campsite, night)
    private var nextId = 1

    override suspend fun getWins(entrantId: String): List<CampsiteOffer> =
        offers.filter { (entrantId to it.lotteryId) !in used && clock() < it.bookingEnd }
            .map { offer ->
                offer.copy(availableDates = offer.availableDates.filter { (offer.campsiteId to it.startDate) !in booked })
            }

    override suspend fun declineWin(lotteryId: String, entrantId: String) {
        check((entrantId to lotteryId) !in used) { "This win was already used." }
        used.add(entrantId to lotteryId)
    }

    override suspend fun reserve(
        offer: CampsiteOffer, stay: StayDates, entrantId: String, entrantName: String
    ): Reservation {
        val now = clock()
        check(now >= offer.bookingStart && now < offer.bookingEnd) { "Booking is not open for this win." }
        check((entrantId to offer.lotteryId) !in used) { "This win was already used." }
        val current = getWins(entrantId).firstOrNull { it.id == offer.id } ?: error("Offer not found.")
        val free = current.availableDates.map { it.startDate }
        checkNotNull(StayNights.stayFor(stay.startDate, stay.endDate, free)) { "Those nights are no longer free." }
        val reservation = buildReservation(offer, stay, entrantId, entrantName, "temp-win-${nextId++}")
        used.add(entrantId to offer.lotteryId)
        StayNights.of(stay).forEach { booked.add(offer.campsiteId to it) }
        records?.addReservation(reservation)
        return reservation
    }
}
