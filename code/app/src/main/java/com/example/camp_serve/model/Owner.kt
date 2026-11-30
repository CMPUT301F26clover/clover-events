// Represents a campsite owner's profile and contact details.
package com.example.camp_serve.model

/**
 * A campsite owner's profile and contact details.
 *
 * @property id the owner's unique identifier
 * @property name the owner's name
 * @property email the owner's email address
 * @property phone the owner's phone number
 */
data class Owner(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = ""
)