// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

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
