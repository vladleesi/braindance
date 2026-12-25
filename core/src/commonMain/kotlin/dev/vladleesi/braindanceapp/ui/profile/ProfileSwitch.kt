// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

/** The three switches that say who can see the profile. Each saves at once. */
enum class ProfileSwitch {
    /** The profile itself. */
    Public,

    /** The five collection statuses and their games. */
    Games,
    Wishlist,
}
