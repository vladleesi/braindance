// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/**
 * Whether the library can show anything: the session is unknown, it could not be read, nobody is signed in, or someone
 * is.
 */
@JsExport
enum class LibraryAccountKind {
    Unknown,
    Unreadable,
    SignedOut,
    SignedIn,
}
