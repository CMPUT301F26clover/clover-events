// Defines entrant alerts and their types.
package com.example.camp_serve.model

/** Identifies the event represented by an entrant alert. */
enum class AlertType { WON, LOST, RESERVED, CANCELLED, OWNER_NOTIFICATION }

/**
 * A notification shown to an entrant (US 01.03.01, 01.03.02, 01.05.01, 01.07.02).
 *
 * @property id unique id of the alert
 * @property type the event represented, including owner notifications
 * @property campsite name of the campsite the alert is about
 * @property message text shown to the entrant
 */
data class Alert(
    val id: String = "",
    val type: AlertType = AlertType.LOST,
    val campsite: String = "",
    val message: String = ""
)