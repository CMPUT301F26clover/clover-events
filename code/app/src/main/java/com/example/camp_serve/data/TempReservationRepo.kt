package com.example.camp_serve.data

import com.example.camp_serve.model.CampsiteOffer
import com.example.camp_serve.model.StayDates

/*
 * TempReservationRepo.kt
 * Sample offer data for previews and the unfinished Reserve route.
 * Outstanding issues: the route still uses this sample instead of a selected
 * Firestore offer; its campsite and owner IDs are not real.
 */

/** A sample win at Lakeview Campsite with three stays to choose from, for tests and previews. */
val sampleOffer = CampsiteOffer(
    id = "1",
    campsiteId = "campsite-1",
    campsite = "Lakeview Campsite",
    ownerId = "owner-1",
    availableDates = listOf(
        StayDates("2027-07-04", "2027-07-06"),
        StayDates("2027-07-11", "2027-07-13"),
        StayDates("2027-07-18", "2027-07-20")
    ),
    rules = "Quiet hours 10 PM to 7 AM. No open fires during a fire ban. " +
            "Cancellations must be made 48 hours before arrival."
)

/** Fake [ReservationRepository] that returns [sampleOffer] and saves nothing. */
class TempReservationRepo : ReservationRepository {
    override suspend fun getOffer(): CampsiteOffer = sampleOffer
    override suspend fun reserve(offerId: String, stay: StayDates) {}
    override suspend fun decline(offerId: String) {}
}