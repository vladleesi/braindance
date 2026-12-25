// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import kotlin.js.JsExport

/** A part of someone's public profile that has an address, in the order of its tabs. */
@JsExport
enum class UserPart {
    Overview,
    Games,
    Wishlist,
    Lists,
}

internal fun UserSection.toFacade(): UserPart = UserPart.valueOf(name)

internal fun UserPart.toCore(): UserSection = UserSection.valueOf(name)
