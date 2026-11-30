package com.example.camp_serve.model

import kotlin.random.Random

/*
 * Lottery.kt
 * The Lottery model: a campsite owner's lottery with its registration and booking
 * periods, waiting list, winner count and draw results. It checks every rule
 * (who can join, leave, edit or draw, and when); saving it is LotteryRepository's job.
 * A lottery can be shared: the owner who created it can invite other campsite owners,
 * who then list their own campsites in it. All campsites share one waiting list.
 */

/**
 * A campsite lottery. Times are Unix epoch milliseconds, with inclusive
 * starts and exclusive ends. The waiting list is the pool of registered entrants.
 *
 * Use LotteryRepository for persistent changes and LotteryDrawService.start(id)
 * to monitor a stored lottery. Owner IDs must come from the authenticated caller.
 *
 * @property id the lottery's id in Firestore
 * @property ownerId the campsite owner's id
 * @param campsites distinct campsites belonging to the owner or a partner owner
 * @param registrationStart inclusive registration start in epoch milliseconds
 * @param registrationEnd exclusive registration end in epoch milliseconds
 * @param bookingStart inclusive booking start in epoch milliseconds
 * @param bookingEnd exclusive booking end in epoch milliseconds
 * @param winnerCount maximum number of winners per draw
 * @param waitlistCapacity maximum registered entrants, or null for no limit
 * @param invitedOwnerIds other owners invited to list campsites, who have not answered yet
 * @param partnerOwnerIds other owners who accepted and listed their campsites
 * @throws IllegalArgumentException if the ID or configuration is invalid
 */
class Lottery(
    val id: String,
    val ownerId: String,
    campsites: List<Campsite>,
    registrationStart: Long,
    registrationEnd: Long,
    bookingStart: Long,
    bookingEnd: Long,
    winnerCount: Int,
    waitlistCapacity: Int? = null,
    invitedOwnerIds: List<String> = emptyList(),
    partnerOwnerIds: List<String> = emptyList()
) {
    /** Lifecycle state; OPEN also includes the period before registration starts. */
    enum class State { OPEN, DRAWN, BOOKING, CLOSED }

    /** Campsites included in this lottery. */
    var campsites: List<Campsite> = campsites.toList()
        private set
    /** Inclusive registration start in Unix epoch milliseconds. */
    var registrationStart: Long = registrationStart
        private set
    /** Exclusive scheduled registration end in Unix epoch milliseconds. */
    var registrationEnd: Long = registrationEnd
        private set
    /** Inclusive booking start in Unix epoch milliseconds. */
    var bookingStart: Long = bookingStart
        private set
    /** Exclusive booking end in Unix epoch milliseconds. */
    var bookingEnd: Long = bookingEnd
        private set
    /** Maximum winners selected per draw. */
    var winnerCount: Int = winnerCount
        private set
    /** Maximum registrations, or null for no limit. */
    var waitlistCapacity: Int? = waitlistCapacity
        private set
    /** Current lifecycle state. */
    var state: State = State.OPEN
        private set

    /** Other owners invited to this lottery who have not accepted or declined yet. */
    var invitedOwnerIds: List<String> = invitedOwnerIds.distinct()
        private set
    /** Other owners who accepted an invitation and listed their campsites. */
    var partnerOwnerIds: List<String> = partnerOwnerIds.distinct()
        private set

    /** Every owner taking part: the owner who created it, then the partners. */
    val ownerIds: List<String>
        get() = listOf(ownerId) + partnerOwnerIds

    /** Number of completed draws, including redraws. */
    var drawNumber: Long = 0
        private set

    /** Entrant IDs selected in the latest draw. */
    var winnerIds: List<String> = emptyList()
        private set
    /** Entrant IDs not selected in the latest draw. */
    var loserIds: List<String> = emptyList()
        private set

    private val waitingList = WaitingList(id, ownerId, waitlistCapacity)

    init {
        require(id.isNotBlank()) { "Lottery ID must not be blank." }
        validateOwners(this.invitedOwnerIds, this.partnerOwnerIds)
        validate(campsites, registrationStart, registrationEnd, bookingStart,
            bookingEnd, winnerCount, waitlistCapacity)
    }

    /**
     * Registers an entrant during the registration window.
     * @param entrantId identifier of the entrant to register
     * @param now current epoch time in milliseconds
     * @throws IllegalStateException if registration is not open or the list cannot accept the entrant
     */
    @Synchronized
    fun join(entrantId: String, now: Long = System.currentTimeMillis()) {
        check(state == State.OPEN && now >= registrationStart && now < registrationEnd) {
            "Registration is not open."
        }
        waitingList.addEntrant(entrantId, now)
    }

    /**
     * Removes an entrant before registration ends while the lottery is open.
     * @param entrantId identifier of the entrant to remove
     * @param now current epoch time in milliseconds
     * @return true if the entrant was removed
     * @throws IllegalStateException if the lottery is no longer open or registration has ended
     */
    @Synchronized
    fun leave(entrantId: String, now: Long = System.currentTimeMillis()): Boolean {
        check(state == State.OPEN && now < registrationEnd) {
            "Registration has ended."
        }
        return waitingList.removeEntrant(entrantId)
    }

    /**
     * Checks an entrant's registration without exposing the full waiting list.
     * @param entrantId identifier to look up
     * @return whether the entrant is registered
     */
    @Synchronized
    fun isOnWaitingList(entrantId: String): Boolean =
        waitingList.snapshot().any { it.id == entrantId }

    /**
     * Returns the registered entries to the owner.
     * @param requesterId identifier of the requesting owner
     * @return a snapshot of the waiting list
     * @throws IllegalArgumentException if the requester is not the owner
     */
    @Synchronized
    fun getWaitingList(requesterId: String): List<WaitingList.Entry> =
        // only owners taking part can view this; partners see the shared list
        waitingList.getEntrants(if (requesterId in partnerOwnerIds) ownerId else requesterId)

    /**
     * Updates an open lottery after validating the complete proposed configuration.
     * Unspecified values retain their current values.
     * @param requesterId identifier of the owner making the change
     * @param campsites the requester's campsites; partners' campsites are kept as they are
     * @param registrationStart inclusive registration start in epoch milliseconds
     * @param registrationEnd exclusive registration end in epoch milliseconds, after [now]
     * @param bookingStart inclusive booking start in epoch milliseconds
     * @param bookingEnd exclusive booking end in epoch milliseconds
     * @param winnerCount maximum number of winners
     * @param waitlistCapacity maximum registered entrants, or null for no limit
     * @param invitedOwnerIds owners invited who have not answered yet
     * @param now current epoch time in milliseconds
     * @throws IllegalArgumentException if the requester or proposed configuration is invalid
     * @throws IllegalStateException if the lottery can no longer be updated
     */
    @Synchronized
    fun update(
        requesterId: String,
        campsites: List<Campsite> = this.campsites,
        registrationStart: Long = this.registrationStart,
        registrationEnd: Long = this.registrationEnd,
        bookingStart: Long = this.bookingStart,
        bookingEnd: Long = this.bookingEnd,
        winnerCount: Int = this.winnerCount,
        waitlistCapacity: Int? = this.waitlistCapacity,
        invitedOwnerIds: List<String> = this.invitedOwnerIds,
        now: Long = System.currentTimeMillis()
    ) {
        require(requesterId == ownerId) { "Only the owner can update the lottery." }
        check(state == State.OPEN && now < this.registrationEnd) {
            "The lottery can no longer be updated."
        }
        val merged = mergeOwnCampsites(requesterId, campsites)
        val invited = invitedOwnerIds.distinct()
        validateOwners(invited, partnerOwnerIds)
        validate(merged, registrationStart, registrationEnd, bookingStart,
            bookingEnd, winnerCount, waitlistCapacity)
        require(registrationEnd > now) { "Registration must end in the future." }
        waitingList.updateCapacity(waitlistCapacity)
        this.campsites = merged
        this.invitedOwnerIds = invited
        this.registrationStart = registrationStart
        this.registrationEnd = registrationEnd
        this.bookingStart = bookingStart
        this.bookingEnd = bookingEnd
        this.winnerCount = winnerCount
        this.waitlistCapacity = waitlistCapacity
    }

    /**
     * Advances the state according to the booking dates and returns it.
     * OPEN includes scheduled registration; [join] also checks its start time.
     * @param now current epoch time in milliseconds
     * @return the refreshed state
     */
    @Synchronized
    fun refreshState(now: Long = System.currentTimeMillis()): State {
        state = when {
            now >= bookingEnd -> State.CLOSED
            state == State.CLOSED -> State.CLOSED
            state == State.OPEN -> State.OPEN
            now >= bookingStart -> State.BOOKING
            else -> State.DRAWN
        }
        return state
    }

    /**
     * Checks whether an entrant is a winner in the booking period, refreshing state first.
     * @param entrantId identifier of the entrant
     * @param now current epoch time in milliseconds
     * @return true if the entrant can book
     */
    @Synchronized
    fun canBook(entrantId: String, now: Long = System.currentTimeMillis()): Boolean =
        refreshState(now) == State.BOOKING && entrantId in winnerIds

    /**
     * Draws once registration has ended, unless the lottery is no longer open.
     * @param now current epoch time in milliseconds
     * @param random random source used to shuffle entrants
     * @return winner and loser IDs, or null if no draw is due
     */
    @Synchronized
    internal fun drawIfReady(now: Long, random: Random): Pair<List<String>, List<String>>? {
        refreshState(now)
        if (state != State.OPEN || now < registrationEnd) return null
        return select(random, now)
    }

    /**
     * Immediately selects winners from the current waiting list and closes registration.
     * @param requesterId identifier of the owner requesting the draw
     * @param now current epoch time in milliseconds
     * @param random random source used to shuffle entrants
     * @return winner and loser IDs
     * @throws IllegalArgumentException if the requester is not the owner
     * @throws IllegalStateException if the lottery is not open, registration has not started, or booking has ended
     */
    @Synchronized
    internal fun drawNow(requesterId: String, now: Long, random: Random): Pair<List<String>, List<String>> {
        require(requesterId == ownerId) { "Only the owner can draw the lottery." }
        check(state == State.OPEN && now >= registrationStart && now < bookingEnd) {
            "This lottery cannot be drawn now."
        }
        return select(random, now)
    }

    /**
     * Replaces the entire selection, including during the booking window.
     * @param requesterId identifier of the owner requesting the redraw
     * @param now current epoch time in milliseconds
     * @param random random source used to shuffle entrants
     * @return winner and loser IDs
     * @throws IllegalArgumentException if the requester is not the owner
     * @throws IllegalStateException if the lottery cannot be redrawn
     */
    @Synchronized
    internal fun redraw(
        requesterId: String,
        now: Long,
        random: Random
    ): Pair<List<String>, List<String>> {
        require(requesterId == ownerId) { "Only the owner can redraw the lottery." }
        refreshState(now)
        check(state == State.DRAWN || state == State.BOOKING) {
            "Only a drawn lottery with an unexpired booking period can be redrawn."
        }
        return select(random, now)
    }

    /**
     * Shuffles registered entrants, updates the selection and advances the draw number.
     * @param random random source used for the shuffle
     * @param now current epoch time in milliseconds
     * @return snapshots of winner and loser IDs
     */
    private fun select(random: Random, now: Long): Pair<List<String>, List<String>> {
        val ids = waitingList.snapshot().map { it.id }.shuffled(random)
        // If fewer than N entrants registered, everyone wins.
        winnerIds = ids.take(winnerCount)
        loserIds = ids.drop(winnerCount)
        state = if (now >= bookingStart) State.BOOKING else State.DRAWN
        drawNumber++
        return winnerIds.toList() to loserIds.toList()
    }

    /**
     * Restores a fresh lottery from a consistent saved snapshot.
     * @param savedState previously stored lifecycle state
     * @param entrants registered entries and their timestamps
     * @param winners selected winner IDs
     * @param losers selected loser IDs
     * @param drawNumber number of completed draws
     * @throws IllegalArgumentException if the saved snapshot is inconsistent
     */
    @Synchronized
    internal fun restore(
        savedState: State,
        entrants: List<WaitingList.Entry>,
        winners: List<String>,
        losers: List<String>,
        drawNumber: Long
    ) {
        require(waitingList.snapshot().isEmpty()) { "Restore requires a fresh lottery." }
        val entrantIds = entrants.map { it.id }
        val selectedIds = winners + losers
        require(entrantIds.distinct().size == entrantIds.size) { "Duplicate stored entrant." }
        require(drawNumber >= 0) { "Invalid draw number." }
        if (drawNumber == 0L) {
            require(savedState == State.OPEN || savedState == State.CLOSED)
            require(selectedIds.isEmpty()) { "An undrawn lottery cannot have selections." }
        } else {
            require(savedState != State.OPEN) { "A drawn lottery cannot be open." }
            require(winners.size == minOf(winnerCount, entrants.size))
            require(selectedIds.distinct().size == selectedIds.size)
            require(selectedIds.toSet() == entrantIds.toSet()) { "Stored selection is incomplete." }
        }
        entrants.forEach { waitingList.addEntrant(it.id, it.timestamp) }
        state = savedState
        winnerIds = winners.toList()
        loserIds = losers.toList()
        this.drawNumber = drawNumber
    }

    /**
     * Validates ownership, campsite uniqueness, time windows and capacity settings.
     * @param campsites campsites included in the lottery
     * @param registrationStart inclusive registration start in epoch milliseconds
     * @param registrationEnd exclusive registration end in epoch milliseconds
     * @param bookingStart inclusive booking start in epoch milliseconds
     * @param bookingEnd exclusive booking end in epoch milliseconds
     * @param winnerCount maximum number of winners
     * @param waitlistCapacity maximum registered entrants, or null for no limit
     * @throws IllegalArgumentException if any configuration value is invalid
     */
    /** True if [ownerId] was invited and has not answered yet. */
    @Synchronized
    fun isInvited(ownerId: String): Boolean = ownerId in invitedOwnerIds

    /** True if [ownerId] created this lottery or accepted an invitation to it. */
    @Synchronized
    fun isParticipant(ownerId: String): Boolean = ownerId in ownerIds

    /**
     * An invited owner accepts and lists one or more of their own campsites.
     *
     * @param ownerId the invited owner
     * @param campsites the owner's campsites to add; at least one
     * @param now current epoch time in milliseconds
     * @throws IllegalArgumentException if the owner wasn't invited or a campsite isn't theirs
     * @throws IllegalStateException if registration has closed
     */
    @Synchronized
    fun acceptInvite(ownerId: String, campsites: List<Campsite>, now: Long = System.currentTimeMillis()) {
        require(ownerId in invitedOwnerIds) { "This owner was not invited to the lottery." }
        check(state == State.OPEN && now < registrationEnd) { "The lottery can no longer be updated." }
        require(campsites.isNotEmpty()) { "Choose at least one of your campsites." }
        require(campsites.all { it.ownerId == ownerId }) { "Owners can only add their own campsites." }
        val partners = partnerOwnerIds + ownerId
        val merged = this.campsites + campsites
        require(merged.all { it.ownerId in listOf(this.ownerId) + partners })
        require(merged.map { it.id }.distinct().size == merged.size) { "Campsites must not be repeated." }
        this.partnerOwnerIds = partners
        this.invitedOwnerIds = invitedOwnerIds - ownerId
        this.campsites = merged
    }

    /**
     * An invited owner turns the invitation down.
     *
     * @param ownerId the invited owner
     * @throws IllegalArgumentException if the owner wasn't invited
     */
    @Synchronized
    fun declineInvite(ownerId: String) {
        require(ownerId in invitedOwnerIds) { "This owner was not invited to the lottery." }
        this.invitedOwnerIds = invitedOwnerIds - ownerId
    }

    /**
     * A partner owner changes which of their own campsites are in the lottery.
     * Choosing none takes them out of the lottery.
     *
     * @param ownerId the partner owner
     * @param campsites the partner's campsites to keep listed
     * @param now current epoch time in milliseconds
     * @throws IllegalArgumentException if the owner isn't a partner or a campsite isn't theirs
     * @throws IllegalStateException if registration has closed
     */
    @Synchronized
    fun setPartnerCampsites(ownerId: String, campsites: List<Campsite>, now: Long = System.currentTimeMillis()) {
        require(ownerId in partnerOwnerIds) { "Only partner owners can change their campsites here." }
        check(state == State.OPEN && now < registrationEnd) { "The lottery can no longer be updated." }
        require(campsites.all { it.ownerId == ownerId }) { "Owners can only add their own campsites." }
        val merged = this.campsites.filter { it.ownerId != ownerId } + campsites
        require(merged.map { it.id }.distinct().size == merged.size) { "Campsites must not be repeated." }
        this.campsites = merged
        if (campsites.isEmpty()) partnerOwnerIds = partnerOwnerIds - ownerId
    }

    /**
     * Replaces the requester's own campsites and keeps everyone else's.
     * Other owners' campsites may be passed back unchanged but not added.
     */
    private fun mergeOwnCampsites(requesterId: String, campsites: List<Campsite>): List<Campsite> {
        require(campsites.all { it.ownerId == requesterId || it in this.campsites }) {
            "Owners can only add or remove their own campsites."
        }
        return this.campsites.filter { it.ownerId != requesterId } +
            campsites.filter { it.ownerId == requesterId }
    }

    private fun validateOwners(invited: List<String>, partners: List<String>) {
        require((invited + partners).all { it.isNotBlank() && it != ownerId }) {
            "Invited owners must be other campsite owners."
        }
        require(invited.none { it in partners }) { "An owner cannot be invited and a partner." }
    }

    private fun validate(
        campsites: List<Campsite>,
        registrationStart: Long,
        registrationEnd: Long,
        bookingStart: Long,
        bookingEnd: Long,
        winnerCount: Int,
        waitlistCapacity: Int?
    ) {
        require(ownerId.isNotBlank()) { "Owner ID must not be blank." }
        require(campsites.isNotEmpty()) { "At least one campsite is required." }
        require(campsites.all { it.id.isNotBlank() && it.ownerId in ownerIds }) {
            "Every campsite must have an ID and belong to an owner in the lottery."
        }
        require(campsites.any { it.ownerId == ownerId }) {
            "The lottery's owner must list at least one of their campsites."
        }
        require(campsites.map { it.id }.distinct().size == campsites.size) {
            "Campsites must not be repeated."
        }
        require(registrationStart < registrationEnd) { "Registration period is invalid." }
        require(registrationEnd <= bookingStart && bookingStart < bookingEnd) {
            "Booking must follow registration and end after it starts."
        }
        require(winnerCount > 0) { "Winner count must be positive." }
        require(waitlistCapacity == null || waitlistCapacity >= 0) {
            "Waitlist capacity must not be negative."
        }
    }
}
