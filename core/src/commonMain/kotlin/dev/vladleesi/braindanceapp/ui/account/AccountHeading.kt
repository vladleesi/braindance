// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

/**
 * Who the page is about. [label] is the account's first address, else its name, else nothing. [signedInWith] is how
 * this device signed in, null when the session's method is not one the page names.
 */
data class AccountHeading(
    val label: String,
    val signedInWith: SignInMethod?,
) {
    enum class SignInMethod {
        Password,
        Google,
        Apple,
        Passkey,
    }
}
