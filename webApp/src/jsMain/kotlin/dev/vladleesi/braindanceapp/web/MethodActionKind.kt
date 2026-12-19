// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** The action at the end of a sign-in method's row. */
@JsExport
enum class MethodActionKind {
    AddEmail,
    SetPassword,
    ChangePassword,
    Connect,
    Remove,
}
