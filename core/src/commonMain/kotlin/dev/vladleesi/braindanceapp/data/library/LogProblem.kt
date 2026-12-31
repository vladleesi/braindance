// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** What is wrong with a log, or why it was not read or saved. */
enum class LogProblem {
    /** The time played is not a number of hours from 0 to 99999.9 with one decimal at most. */
    Hours,
    StartOutOfRange,
    FinishOutOfRange,
    FinishBeforeStart,

    /** The game left the collection on another device, so there is no entry to save to. */
    NotInCollection,

    /** Another device changed the entry since it was read. */
    ChangedElsewhere,
    Network,
    TooManyRequests,
    Unavailable,

    /** The server does not know a field this app sends: it is older than the app. */
    OlderServer,
    Refused,
}
