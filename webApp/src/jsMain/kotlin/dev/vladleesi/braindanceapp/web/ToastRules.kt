// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.common.ToastTimes
import kotlin.js.JsExport

/** How long a toast stays, in milliseconds, the same as in the apps. */
@JsExport
class ToastRules internal constructor() {
    val shownMillis: Int = ToastTimes.PLAIN_MILLIS
    val shownWithActionMillis: Int = ToastTimes.WITH_ACTION_MILLIS
}
