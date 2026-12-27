// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.ui.account.AccountHeading
import kotlin.js.JsExport

/**
 * Who is signed in. [label] is the account's first address, else its profile name or username, and never the name
 * the person signed up with. [signedInWith] is how this device signed
 * in, when known.
 */
@JsExport
class AccountInfo internal constructor(
    heading: AccountHeading,
    account: Account,
) {
    val label: String = heading.label
    val signedInWith: SignInMethodKind? = heading.signedInWith?.toView()
    val authenticatorOn: Boolean = account.authenticatorApp
    val recoveryCodesLeft: Int = account.recoveryCodesLeft
    val hasPassword: Boolean = account.hasPassword
    val passkeyCount: Int = account.passkeys
}
