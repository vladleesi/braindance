// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

/**
 * Where the shared code reports what a player did, after the outcome is known. The app's graph gives every reporter the
 * same [AnalyticsGate].
 */
fun interface Analytics {
    /** Reports [event]. It must return at once and never throw: the caller is a sign-in, a save or a search. */
    fun track(event: AnalyticsEvent)
}
