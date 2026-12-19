// SPDX-License-Identifier: MPL-2.0

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** A status with how many games have it, as a link to its page. */
@JsExport
class StatusCount internal constructor(
    val status: LibraryStatusKey,
    val count: Int,
    val countText: String,
    val path: String,
)
