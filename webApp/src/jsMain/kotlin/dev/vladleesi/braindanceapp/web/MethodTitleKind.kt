// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** Which name a sign-in method's row has. */
@JsExport
enum class MethodTitleKind {
    EmailAndPassword,
    EmailNoPassword,
    Google,
    Apple,
}
