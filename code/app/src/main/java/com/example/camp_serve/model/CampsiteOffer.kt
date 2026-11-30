package com.example.camp_serve.model

/*
 * CampsiteOffer.kt
 * What a lottery winner is offered to reserve: one campsite from the lottery they
 * won, the nights still free at it and the rules they must accept
 *. A lottery with several campsites gives one
 * offer per campsite; the winner reserves one of them.
 * Outstanding issues: none.
 */

/**
 * A stay, from first night to last night.
 *
 * @property startDate first night, as "YYYY-MM-DD" (the format Reservation uses)
 * @property endDate last night, as "YYYY-MM-DD"
 */
data class StayDates(
    val startDate: String = "",
    val endDate: String = ""
) {
    /** Text shown to the entrant, e.g. "2027-07-04 to 2027-07-06". */
    val label: String get() = "$startDate to $endDate"
}

/**
 * What a lottery winner is offered.
 *
 * @property id unique id of the offer
 * @property campsiteId id of the campsite being offered
 * @property campsite name of the campsite
 * @property ownerId id of the campsite's owner
 * @property availableDates nights still free at the campsite, one [StayDates] per night
 * @property rules rules and policies the entrant must accept
 * @property lotteryId the lottery the entrant won
 * @property drawNumber the draw the entrant won in
 * @property bookingStart when the winner can start reserving, in epoch milliseconds
 * @property bookingEnd when reserving closes, in epoch milliseconds
 * @property price price per night, or 0 if not set
 */
data class CampsiteOffer(
    val id: String = "",
    val campsiteId: String = "",
    val campsite: String = "",
    val ownerId: String = "",
    val availableDates: List<StayDates> = emptyList(),
    val rules: String = "",
    val lotteryId: String = "",
    val drawNumber: Long = 0,
    val bookingStart: Long = 0,
    val bookingEnd: Long = Long.MAX_VALUE,
    val price: Double = 0.0
)