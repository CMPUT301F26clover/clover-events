// Manages entrants waiting for a lottery.
package com.example.camp_serve.model

/**
 * Registration pool for one lottery. A null [capacity] means unlimited entrants.
 * Timestamps are Unix epoch milliseconds. Returned lists are snapshots.
 *
 * @property lotteryId identifier of the lottery
 * @param ownerId identifier authorized to view the entries
 * @param capacity maximum entries, or null for no limit
 * @throws IllegalArgumentException if an identifier is blank or capacity is negative
 */
class WaitingList(
    val lotteryId: String,
    private val ownerId: String,
    capacity: Int? = null
) {
    /**
     * A registered entrant and their join time.
     * @property id entrant identifier
     * @property timestamp join time in Unix epoch milliseconds
     */
    data class Entry(val id: String = "", val timestamp: Long = 0)

    /** Maximum number of entries, or null if unlimited. */
    var capacity: Int? = capacity
        private set

    private val entries = linkedMapOf<String, Entry>()

    init {
        require(lotteryId.isNotBlank()) { "Lottery ID must not be blank." }
        require(ownerId.isNotBlank()) { "Owner ID must not be blank." }
        require(capacity == null || capacity >= 0) { "Capacity must not be negative." }
    }

    /**
     * Adds an entrant with a join timestamp.
     * @param id nonblank entrant identifier
     * @param timestamp join time in Unix epoch milliseconds
     * @throws IllegalArgumentException if the ID is blank
     * @throws IllegalStateException if the entrant is already registered or the list is full
     */
    @Synchronized
    fun addEntrant(id: String, timestamp: Long = System.currentTimeMillis()) {
        require(id.isNotBlank()) { "Entrant ID must not be blank." }
        check(id !in entries) { "Entrant has already joined." }
        val limit = capacity
        check(limit == null || entries.size < limit) { "Waiting list is full." }
        entries[id] = Entry(id, timestamp)
    }

    /** Removes [id] and returns whether an entry was removed. */
    @Synchronized
    fun removeEntrant(id: String): Boolean = entries.remove(id) != null

    /**
     * Returns a snapshot of entries to the owner.
     * @param requesterId identifier of the requesting owner
     * @return entries in registration order
     * @throws IllegalArgumentException if the requester is not the owner
     */
    @Synchronized
    fun getEntrants(requesterId: String): List<Entry> {
        require(requesterId == ownerId) { "Only the owner can view the waiting list." }
        return snapshot()
    }

    /** Returns the entries in registration order as a snapshot. */
    @Synchronized
    internal fun snapshot(): List<Entry> = entries.values.toList()

    /**
     * Sets the maximum entry count; null removes the limit.
     * @param capacity new limit, or null for unlimited entries
     * @throws IllegalArgumentException if the limit is below the current entry count
     */
    @Synchronized
    internal fun updateCapacity(capacity: Int?) {
        require(capacity == null || capacity >= entries.size) {
            "Capacity cannot be smaller than the existing waiting list."
        }
        this.capacity = capacity
    }
}
