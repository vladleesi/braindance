// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** The address of an image at one of IGDB's [size]s, derived here and passed the safe-link check. */
@JsExport
class ImageVariant internal constructor(
    val size: ImageSize,
    val url: String,
)
