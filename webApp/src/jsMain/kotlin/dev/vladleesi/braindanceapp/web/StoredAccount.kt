// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

@JsExport
class StoredAccount internal constructor(
    val kind: StoredAccountKind,
    val userId: String?,
)
