// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

/**
 * Who a public profile is. [name] is the display name, or the [handle] when the owner set none. [joined] is the month
 * the account was made, such as "March 2026".
 */
data class ProfileHeader(
    val handle: String,
    val name: String,
    val bio: String?,
    val joined: String,
)
