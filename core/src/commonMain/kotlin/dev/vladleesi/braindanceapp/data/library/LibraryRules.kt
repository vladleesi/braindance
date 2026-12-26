// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.text.RefusedText

/**
 * What the library accepts for text, so screens refuse a bad value before the backend does. The backend checks the same
 * rules (its own `cleanListName`, `cleanListDescription`, and search checks), and a value these functions accept always
 * passes its database checks: lengths count UTF-16 units here, and the database counts code points, which are never
 * more.
 */
object LibraryRules {
    const val MAX_NAME_LENGTH = 60
    const val MAX_DESCRIPTION_LENGTH = 300
    const val MAX_SEARCH_LENGTH = 100

    /** A list name as it will be stored: trimmed, 1 to 60 characters, without control characters or line breaks. */
    fun cleanName(text: String): String? =
        text.trim().takeIf { it.length in 1..MAX_NAME_LENGTH && !RefusedText.isRefused(it) }

    /**
     * A list description as it will be stored: trimmed, up to 300 characters, line breaks and tabs allowed. An empty
     * result means "no description": send null instead.
     */
    fun cleanDescription(text: String): String? =
        text.trim().takeIf { it.length <= MAX_DESCRIPTION_LENGTH && !RefusedText.isRefused(it, DESCRIPTION_CONTROLS) }

    /** A search as the backend takes it: trimmed, 1 to 100 characters, without control characters. */
    fun cleanSearch(text: String): String? =
        text.trim().takeIf { it.length in 1..MAX_SEARCH_LENGTH && it.none(Char::isISOControl) }

    /** Whether [text] is a list ID the backend accepts: a lowercase UUID in its canonical form, not the nil UUID. */
    fun isListId(text: String): Boolean = text.length == UUID_LENGTH && UUID.matches(text) && text != NIL_UUID

    private val DESCRIPTION_CONTROLS = setOf('\n', '\t', '\r')

    private const val UUID_LENGTH = 36
    private const val NIL_UUID = "00000000-0000-0000-0000-000000000000"
    private val UUID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
}
