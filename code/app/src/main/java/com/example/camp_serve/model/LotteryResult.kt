// Defines the results of a lottery draw.
package com.example.camp_serve.model

/**
 * A saved lottery draw. Redraws create a new result so earlier selections remain in history.
 *
 * @property id identifier of this result
 * @property lotteryId identifier of the lottery that was drawn
 * @property winnerIds identifiers of entrants selected as winners
 * @property loserIds identifiers of entrants not selected as winners
 * @property drawnAt draw time in Unix epoch milliseconds
 * @property drawNumber sequential number of the draw within the lottery
 */
data class LotteryResult(
    val id: String = "",
    val lotteryId: String = "",
    val winnerIds: List<String> = emptyList(),
    val loserIds: List<String> = emptyList(),
    val drawnAt: Long = 0,
    val drawNumber: Long = 0
)
