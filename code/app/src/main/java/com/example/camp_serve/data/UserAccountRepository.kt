package com.example.camp_serve.data

import com.example.camp_serve.model.UserRole

/*
 * UserAccountRepository.kt
 * Reads and changes a device's account in the "users" collection (the roles
 * UserRole.determineUserRoles works out). Used by the admin to remove owners
 * and entrants (US 03.02.01).
 */

/**
 * Loads roles and updates role removal flags on a user account.
 */
interface UserAccountRepository {

    /**
     * Gets the roles saved for one account.
     *
     * @param id the account's device id
     * @return its roles, empty if the account has no document
     */
    suspend fun getRoles(id: String): Set<UserRole>

    /**
     * Gets the ids of every admin account, so the admin screen can hide Remove for them.
     *
     * @return the admins' ids
     */
    suspend fun getAdminIds(): Set<String>

    /**
     * Takes away the campsite owner role and marks the owner as removed.
     * The account stays an entrant. The document is kept on purpose, because
     * UserRole.determineUserRoles would otherwise make a new owner for the device.
     *
     * @param id the account's device id
     */
    suspend fun removeOwnerRole(id: String)

    /**
     * Takes away the entrant role and marks the entrant as removed.
     *
     * @param id the account's device id
     */
    suspend fun removeEntrantRole(id: String)
}