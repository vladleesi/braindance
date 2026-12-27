// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** The IGDB image sizes the web app shows. TypeScript knows each one's width, which is display detail. */
@JsExport
enum class ImageSize {
    CoverSmall2x,
    CoverBig,
    CoverP720,
    EventLogoBig2x,
    EventLogoP720,
    ScreenshotMed,
    ScreenshotBig,
    ScreenshotP720,
    ScreenshotP1080,
    ScreenshotP1080Double,
}
