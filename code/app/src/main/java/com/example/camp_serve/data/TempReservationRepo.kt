package com.example.camp_serve.data

import com.example.camp_serve.model.CampsiteOffer
import com.example.camp_serve.model.StayDates

/*
 * TempReservationRepo.kt
 * A sample lottery win for previews and tests (see TempWinsRepo).
 * Outstanding issues: its campsite and owner IDs are not real.
 */

/** A sample win at Lakeview Campsite with five free nights, for tests and previews. */
val sampleOffer = CampsiteOffer(
    id = "1",
    campsiteId = "campsite-1",
    campsite = "Lakeview Campsite",
    ownerId = "owner-1",
    availableDates = listOf("2027-07-04", "2027-07-05", "2027-07-06", "2027-07-11", "2027-07-12")
        .map { StayDates(it, it) },
    lotteryId = "lottery-1",
    price = 65.0,
    rules = "Quiet hours 10 PM to 7 AM. No open fires during a fire ban. " +
            "Cancellations must be made 48 hours before arrival."
)
