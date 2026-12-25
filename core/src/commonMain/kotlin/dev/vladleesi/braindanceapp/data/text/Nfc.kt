// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.text

/**
 * [text] in Unicode normalization form C, as the backend stores a profile's name and bio, so a form counts a name the
 * way the backend does: "e" and a combining acute accent are one character there, and one here.
 */
internal expect fun toNfc(text: String): String
