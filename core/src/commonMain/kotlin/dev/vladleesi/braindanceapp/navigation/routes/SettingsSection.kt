// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.navigation.routes

/** A part of Settings that has an address of its own. Settings itself, with no part, is `/settings`. */
enum class SettingsSection(
    /** The address, which the web app also serves as a page file. */
    val path: String,
) {
    /** What other people see when they open the player's profile, and who can see it. */
    Profile("/settings/profile"),

    /** Sign-in methods, two-step verification, passkeys, devices, and deleting the account. */
    Security("/settings/security"),

    /** The theme. Signed-out players see only this part. */
    Appearance("/settings/appearance"),
}
