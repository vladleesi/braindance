// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** What a sign-in method's row says under its name. [Address] shows [MethodRow.address]. */
@JsExport
enum class MethodDetailKind {
    Address,
    Connected,
    NotConnected,
    NotAdded,
}
