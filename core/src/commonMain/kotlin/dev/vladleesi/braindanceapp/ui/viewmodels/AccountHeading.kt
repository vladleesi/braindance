// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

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
