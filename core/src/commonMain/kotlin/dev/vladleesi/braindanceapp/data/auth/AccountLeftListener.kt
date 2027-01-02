// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

/**
 * Told when the player leaves the account on purpose: signs out, signs out everywhere, or deletes it. What a session
 * that ended by itself keeps for the same person goes then.
 */
fun interface AccountLeftListener {
    /** [userId] is the account that was left. The answer can be late, when another account is signed in already. */
    fun accountLeft(userId: String)
}
