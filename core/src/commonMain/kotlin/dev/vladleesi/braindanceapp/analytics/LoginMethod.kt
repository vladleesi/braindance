// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

/** How a sign-in started, as the `method` parameter of `sign_up` and `login` spells it. */
enum class LoginMethod(
    val value: String,
) {
    Google("google"),
    Apple("apple"),
    Email("email"),
    Passkey("passkey"),
}
