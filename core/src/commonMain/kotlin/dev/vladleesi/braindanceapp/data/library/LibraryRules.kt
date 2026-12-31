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

    /**
     * How many games to ask for, for a page of a shelf or list: one page's worth, or all the [shown] ones where a first
     * page is read again, up to the most the server puts on a page.
     */
    fun pageSize(shown: Int): Int = shown.coerceIn(PAGE_SIZE, MAX_PAGE_SIZE)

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

    /**
     * Whether [text] can follow `/u/{handle}/lists/` in a public address: a whole list ID ([isListId]) or its first
     * [SHORT_ID_LENGTH] characters. The shape is one pattern with an optional tail, never a choice between the two
     * forms, because Kotlin/JS's `matches` can stop at the first choice that matches and so refuse a whole ID. Only
     * the player's own addresses and the API's own routes stay strict ([isListId]).
     */
    fun isPublicListAddress(text: String): Boolean =
        (text.length == SHORT_ID_LENGTH || text.length == UUID_LENGTH) &&
            PUBLIC_ADDRESS.matches(text) &&
            text != NIL_UUID

    private val DESCRIPTION_CONTROLS = setOf('\n', '\t', '\r')

    /** The characters of a list ID that a public link may use in place of the whole ID. */
    const val SHORT_ID_LENGTH = 8
    private const val PAGE_SIZE = 48
    private const val MAX_PAGE_SIZE = 100
    private const val UUID_LENGTH = 36
    private const val NIL_UUID = "00000000-0000-0000-0000-000000000000"
    private val UUID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    private val PUBLIC_ADDRESS = Regex("[0-9a-f]{8}((-[0-9a-f]{4}){3}-[0-9a-f]{12})?")
}
