// SPDX-License-Identifier: MPL-2.0

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** The picker's phase. */
@JsExport
enum class PickerKind {
    Closed,
    Loading,
    Failed,
    Open,
}
