// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

/** What a switch that did not save says under itself. */
enum class ProfileSwitchMessage {
    /** The first change needs a username. The switch goes back, and focus goes to Username. */
    UsernameRequired,

    /** Moderation hid the profile, so it cannot be turned on. */
    Hidden,
    TooManyRequests,

    /** The change did not save. The switch went back, and the page reads the profile again. */
    Failed,
}
