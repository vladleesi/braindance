// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

/**
 * Something that holds data for the signed-in account in memory and must drop it when the session ends. The session
 * manager calls every listener from inside its own lock, before it publishes the new state, so an implementation only
 * clears: it never suspends, takes a lock, or reads the session. It is not told why the session ended, so what it
 * may keep until the player leaves on purpose is deleted by an [AccountLeftListener].
 */
fun interface SessionEndListener {
    fun sessionEnded()
}
