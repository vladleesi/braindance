// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/** What started a run, which decides what it does and what it may skip. */
internal enum class RunKind {
    /** Nothing asked for it: a trigger of the app, which respects backoff. */
    Auto,

    /** The player asked, such as a pull to refresh: it skips backoff but never an active `Retry-After`. */
    User,

    /** The player is signing out: send what is pending and nothing else, because the copy is deleted next. */
    Flush,
}
