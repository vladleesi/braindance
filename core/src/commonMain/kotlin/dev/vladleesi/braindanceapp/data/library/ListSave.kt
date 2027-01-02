// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/**
 * How saving a list ended, as the form tells the player. The outcomes are plain classes: their copy, equals and
 * printing have no caller, and the web bundle is held to a budget.
 */
sealed interface ListSave {
    /** The server holds what the player typed. */
    object Saved : ListSave

    /** The list changed since the form showed it, so nothing more was sent. [now] is what the server holds. */
    class Changed(
        val now: ListHeader,
    ) : ListSave

    /** The name ([inName]) or the description is not one the library accepts. */
    class Rejected(
        val inName: Boolean,
    ) : ListSave

    /** The answer was lost or unreadable, so it is open whether the server holds it. */
    object Unknown : ListSave

    /** The server refused or could not do it now, which may follow an attempt that was applied. */
    class Refused(
        val tooManyRequests: Boolean,
    ) : ListSave

    /** The list is unknown, deleted, or another account's. */
    object Gone : ListSave
}
