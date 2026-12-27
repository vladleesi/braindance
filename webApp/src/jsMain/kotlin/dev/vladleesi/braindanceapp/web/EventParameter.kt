// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** One parameter of a reported event, as the page's counting script takes it. */
@JsExport
class EventParameter internal constructor(
    val name: String,
    val value: String,
)
