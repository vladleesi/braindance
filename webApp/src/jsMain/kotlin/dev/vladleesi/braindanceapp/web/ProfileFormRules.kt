// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.profile.ProfileRules
import kotlin.js.JsExport

/**
 * The limits the public profile's text fields keep, which their counters show, and the counts the backend makes. A
 * field never cuts what is typed: the backend counts after Unicode normalization, so the count of text as typed can be
 * up to four times the count it keeps.
 */
@JsExport
class ProfileFormRules internal constructor() {
    val maxDisplayName: Int = ProfileRules.MAX_DISPLAY_NAME_LENGTH
    val maxBio: Int = ProfileRules.MAX_BIO_LENGTH
    val maxHandle: Int = ProfileRules.MAX_HANDLE_LENGTH

    /** How many characters the backend counts in a display name as typed. */
    fun displayNameLength(text: String): Int = ProfileRules.displayNameLength(text)

    /** How many characters the backend counts in a bio as typed. */
    fun bioLength(text: String): Int = ProfileRules.bioLength(text)
}
