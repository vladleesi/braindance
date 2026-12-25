// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** A sign-in method. [address] is set only when [detail] is [MethodDetailKind.Address]. */
@JsExport
class MethodRow internal constructor(
    val kind: MethodKind,
    val title: MethodTitleKind,
    val detail: MethodDetailKind,
    val address: String?,
    val action: MethodActionKind,
)
