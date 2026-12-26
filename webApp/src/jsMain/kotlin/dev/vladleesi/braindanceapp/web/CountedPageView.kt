// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** How a page is counted: its [name], and its [path] without a username or the ID of a list. */
@JsExport
class CountedPageView internal constructor(
    val name: String,
    val path: String,
)
