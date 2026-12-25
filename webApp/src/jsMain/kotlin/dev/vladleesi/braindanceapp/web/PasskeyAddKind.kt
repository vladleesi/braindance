// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** What the Account page offers for adding a passkey. */
@JsExport
enum class PasskeyAddKind {
    /** The list could not be read: Try again is offered, and Add is not. */
    Unread,

    /** Add is offered. */
    Offered,

    /** No passkey is listed and this browser cannot add one. */
    Unsupported,

    /** Passkeys are listed and Add is not offered. */
    Hidden,
}
