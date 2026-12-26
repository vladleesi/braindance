// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** The hint under the Passkeys row while Add is offered. */
@JsExport
enum class PasskeyNoteKind {
    Opening,
    Saving,
    NoneYet,
}
