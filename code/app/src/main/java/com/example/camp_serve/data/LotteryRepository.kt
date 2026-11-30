// Defines lottery persistence and draw operations.
package com.example.camp_serve.data

import com.example.camp_serve.model.Campsite
import com.example.camp_serve.model.Lottery
import com.example.camp_serve.model.LotteryResult
import com.example.camp_serve.model.WaitingList
import kotlinx.coroutines.flow.Flow
import kotlin.random.Random

/**
 * Persistent lottery operations. Use these methods for shared data rather than
 * saving a locally edited waiting list over another device's registrations.
 * Failures propagate to the caller; transactional mutations require connectivity.
 */
interface LotteryRepository {
    /** An updated lottery and, if a draw occurred, its committed result. */
    data class Progress(val lottery: Lottery, val result: LotteryResult? = null)

    suspend fun createLottery(lottery: Lottery)
    suspend fun getLottery(id: String): Lottery?

    /**
     * Observes undrawn lottery configurations for this campsite, including scheduled
     * registrations. Callers must check the registration dates before offering a join.
     * These snapshots do not include the private waiting list.
     */
    fun observeOpenLotteriesForCampsite(campsiteId: String, ownerId: String): Flow<List<Lottery>>

    /**
     * Observes every lottery this owner created, in any state, including each one's
     * waiting list and selection. Emits again when an entrant joins or leaves.
     * Also includes shared lotteries the owner joined or was invited to.
     * Only call this for the authenticated owner; waiting lists are private to them.
     */
    fun observeLotteriesForOwner(ownerId: String): Flow<List<Lottery>>

    /**
     * Observes one lottery with its waiting list, emitting again whenever its settings
     * change or an entrant joins or leaves. Emits null if the lottery does not exist.
     */
    fun observeLottery(id: String): Flow<Lottery?>

    /** Applies configuration only, preserving the latest stored entrants and selections. */
    suspend fun updateLottery(lottery: Lottery, requesterId: String)
    suspend fun joinLottery(id: String, entrantId: String)
    suspend fun leaveLottery(id: String, entrantId: String): Boolean
    suspend fun getWaitingList(id: String, requesterId: String): List<WaitingList.Entry>
    suspend fun getResults(lotteryId: String): List<LotteryResult>

    /** Draws once when due, or advances booking/closed state without another draw. */
    suspend fun advance(id: String, random: Random = Random.Default): Progress
    suspend fun drawNow(id: String, requesterId: String, random: Random = Random.Default): Progress =
        throw UnsupportedOperationException("Immediate draws are not supported.")
    suspend fun redraw(id: String, requesterId: String, random: Random = Random.Default): Progress

    /**
     * An invited owner accepts and lists their campsites in the shared lottery.
     *
     * @param id the lottery's id
     * @param ownerId the invited owner
     * @param campsites the owner's own campsites to add; at least one
     */
    suspend fun acceptInvite(id: String, ownerId: String, campsites: List<Campsite>): Unit =
        throw UnsupportedOperationException("Shared lotteries are not supported.")

    /**
     * An invited owner turns down the invitation.
     *
     * @param id the lottery's id
     * @param ownerId the invited owner
     */
    suspend fun declineInvite(id: String, ownerId: String): Unit =
        throw UnsupportedOperationException("Shared lotteries are not supported.")

    /**
     * A partner owner changes which of their campsites are listed. None removes them.
     *
     * @param id the lottery's id
     * @param ownerId the partner owner
     * @param campsites the owner's own campsites to keep listed
     */
    suspend fun setPartnerCampsites(id: String, ownerId: String, campsites: List<Campsite>): Unit =
        throw UnsupportedOperationException("Shared lotteries are not supported.")

    /** Configuration/state invalidations, including an initial event on subscription. */
    fun observeChanges(id: String): Flow<Unit>
}
