// SPDX-License-Identifier: MPL-2.0

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** What a list's header shows. */
@JsExport
class ListHeaderView internal constructor(
    val id: String,
    val name: String,
    val description: String?,
    val count: Int,
    val countText: String,
)
