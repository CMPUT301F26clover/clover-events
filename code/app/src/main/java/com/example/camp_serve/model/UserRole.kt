package com.example.camp_serve.model

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/*
 * UserRole.kt works out which roles (entrant, campsite owner, admin) a device has.
 * Every new device is saved as an entrant and campsite owner. Admin is only given
 * by setting isAdmin in the device's users document in Firestore.
 */

/**
 * Represents the role of the user on the device.
 */
enum class UserRole {
    /** A person who enters lotteries and makes reservations. */
    ENTRANT,
    /** An administrator who manages app content. */
    ADMIN,
    /** An owner who manages campsites and lotteries. */
    CAMPSITEOWNER;

    companion object {

        /** Roles every new device gets. Admin is only added by hand in Firestore. */
        val DEFAULT_ROLES = setOf(ENTRANT, CAMPSITEOWNER)

        /**
         * Checks whether a Firestore field represents true or one.
         * Numbers are converted to a long before comparison; strings are trimmed.
         *
         * @param value field value to inspect
         * @return true for a true boolean, a number converting to one, or a string of "1" or "true" (case insensitive)
         */
        fun isFlagTrue(value: Any?): Boolean {
            return when (value) {
                is Boolean -> value
                is Number -> value.toLong() == 1L
                is String -> value.trim() == "1" || value.trim().equals("true", ignoreCase = true)
                else -> false
            }
        }

        fun isEntrantRemoved(snapshot: DocumentSnapshot): Boolean =
            isFlagTrue(snapshot.get("entrantRemoved"))

        /**
         * Maps a role string (lowercase/trimmed) to a [UserRole].
         * Defaults to [ENTRANT] for null or unrecognized strings.
         *
         * @param roleStr role name to normalize and map
         * @return the matching role, or [ENTRANT] if no name matches
         */
        fun fromRoleString(roleStr: String?): UserRole {
            return when (roleStr?.lowercase()?.trim()) {
                "admin" -> ADMIN
                "campsiteowner", "campsite_owner", "owner" -> CAMPSITEOWNER
                "entrant" -> ENTRANT
                else -> ENTRANT
            }
        }

        /**
         * Extracts all assigned [UserRole]s from a Firestore document snapshot based on
         * `isEntrant`, `isOwner`, `isCampsiteOwner`, and `isAdmin` flags.
         * If no flag is set and the entrant was not removed, the legacy `role` field is used,
         * defaulting to [ENTRANT].
         *
         * @param snapshot user document containing the role fields
         * @return the roles represented by the document
         */
        fun fromDocument(snapshot: DocumentSnapshot): Set<UserRole> {
            val roles = mutableSetOf<UserRole>()
            val entrantRemoved = isEntrantRemoved(snapshot)
            if (isFlagTrue(snapshot.get("isEntrant")) && !entrantRemoved) roles.add(ENTRANT)
            if (isFlagTrue(snapshot.get("isOwner")) || isFlagTrue(snapshot.get("isCampsiteOwner"))) roles.add(CAMPSITEOWNER)
            if (isFlagTrue(snapshot.get("isAdmin"))) roles.add(ADMIN)

            // puts legacy format (without flags) into UserRole set when entrant wasn't removed
            if (roles.isEmpty() && !entrantRemoved) {
                val roleStr = snapshot.getString("role")
                if (roleStr != null) {
                    val mapped = fromRoleString(roleStr)
                    if (mapped != ENTRANT || !entrantRemoved) {
                        roles.add(mapped)
                    }
                } else {
                    roles.add(ENTRANT)
                }
            }
            return roles
        }

        /**
         * Looks up the user document for [deviceId] and maps it to roles.
         * If the device has no document yet, one is created with entrant and
         * campsite owner roles, and [DEFAULT_ROLES] is returned.
         * If the lookup fails, [DEFAULT_ROLES] is returned.
         *
         * @param deviceId ID of the user device
         * @param loadUser fetches the user's document; defaults to Firestore "users/{deviceId}"
         * @param createUser saves a new user document; defaults to Firestore "users/{deviceId}"
         * @return the roles this device has
         */
        suspend fun determineUserRoles(
            deviceId: String,
            loadUser: suspend (String) -> DocumentSnapshot? = { id ->
                FirebaseFirestore.getInstance().collection("users").document(id).get().await()
            },
            createUser: suspend (String) -> Unit = { id ->
                val newUser = hashMapOf("isEntrant" to true, "isOwner" to true)
                FirebaseFirestore.getInstance().collection("users").document(id).set(newUser).await()
            }
        ): Set<UserRole> {
            return try {
                val snapshot = loadUser(deviceId)
                if (snapshot != null && snapshot.exists()) {
                    // user already exists, so use the roles saved in Firestore
                    fromDocument(snapshot)
                } else {
                    // first time this device opens the app, so save it as entrant + owner
                    createUser(deviceId)
                    DEFAULT_ROLES
                }
            } catch (_: Exception) {
                // if Firestore fails (e.g. no internet), still let them use both views
                DEFAULT_ROLES
            }
        }

        /**
         * Loads or creates a device's user document using the given Firestore instance.
         * Returns [DEFAULT_ROLES] if the lookup or creation fails.
         *
         * @param deviceId ID of the user device
         * @param db the Firestore instance to use
         * @return the roles this device has
         */
        suspend fun determineUserRoles(deviceId: String, db: FirebaseFirestore): Set<UserRole> =
            determineUserRoles(
                deviceId,
                loadUser = { id -> db.collection("users").document(id).get().await() },
                createUser = { id ->
                    val newUser = hashMapOf("isEntrant" to true, "isOwner" to true)
                    db.collection("users").document(id).set(newUser).await()
                }
            )
    }
}