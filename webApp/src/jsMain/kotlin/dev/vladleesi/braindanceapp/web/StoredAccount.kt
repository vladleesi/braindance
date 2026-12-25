// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

@JsExport
class StoredAccount internal constructor(
    val kind: StoredAccountKind,
    val userId: String?,
)
