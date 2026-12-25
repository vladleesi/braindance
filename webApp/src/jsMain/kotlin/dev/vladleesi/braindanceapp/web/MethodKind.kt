// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** A sign-in method the Account page can list. The web never lists [Apple], but the page names it all the same. */
@JsExport
enum class MethodKind {
    Email,
    Google,
    Apple,
}
