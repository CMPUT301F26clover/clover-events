// Defines the source of alerts shown to entrants.
package com.example.camp_serve.data

import com.example.camp_serve.model.Alert

/** Loads alerts displayed to an entrant. */
interface AlertRepository {
    suspend fun getAlerts(): List<Alert>
}