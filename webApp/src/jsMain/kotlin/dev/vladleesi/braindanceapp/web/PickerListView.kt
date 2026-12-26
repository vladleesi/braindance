// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** A list in the picker. */
@JsExport
class PickerListView internal constructor(
    val id: String,
    val name: String,
    val count: Int,
    val countText: String,
    val ticked: Boolean,
)
