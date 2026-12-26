// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.text.RefusedText
import dev.vladleesi.braindanceapp.data.text.toNfc

/**
 * What the public profile's text fields accept, so a form refuses a bad value before the backend does and every
 * platform counts the same way. The backend checks the same rules in its own `ProfileRules`, and counts the way it
 * does: a name or a bio is trimmed, brought to NFC, and then counted in UTF-16 units, so text that the backend accepts
 * is never refused here. A form never cuts what is typed, since a count before NFC can be up to four times the count
 * after it. Reserved usernames (such as `settings` or any name with `braindance` in it) and taken ones only the backend
 * can tell.
 */
object ProfileRules {
    const val MAX_DISPLAY_NAME_LENGTH = 40
    const val MAX_BIO_LENGTH = 160
    const val MIN_HANDLE_LENGTH = 3
    const val MAX_HANDLE_LENGTH = 30

    /**
     * The most that NFC can shorten text: the longest canonical decomposition of a character is four code points. Text
     * longer than a field's maximum times this can never fit, so it is refused before it is normalized.
     */
    private const val RAW_LENGTH_FACTOR = 4

    /** A username as it will be stored: 3 to 30 of A-Z, a-z, 0-9, and underscore, trimmed. Null when it is not. */
    fun cleanHandle(text: String): String? =
        text.trim().takeIf { it.length in MIN_HANDLE_LENGTH..MAX_HANDLE_LENGTH && it.all(::isHandleChar) }

    /** A display name as it will be stored: trimmed, in NFC, up to 40 characters, one line. Empty means "none". */
    fun cleanDisplayName(text: String): String? =
        text.takeIf { it.trim().length <= MAX_DISPLAY_NAME_LENGTH * RAW_LENGTH_FACTOR }?.let(::storedName)?.takeIf {
            it.length <= MAX_DISPLAY_NAME_LENGTH && !RefusedText.isRefused(it)
        }

    /**
     * A bio as it will be stored: trimmed, in NFC, up to 160 characters, with line breaks allowed. `\r\n` becomes `\n`,
     * and three or more line breaks in a row become two. Empty means "none".
     */
    fun cleanBio(text: String): String? =
        text.takeIf { foldedBio(it).length <= MAX_BIO_LENGTH * RAW_LENGTH_FACTOR }?.let(::storedBio)?.takeIf {
            it.length <= MAX_BIO_LENGTH && !RefusedText.isRefused(it, BIO_CONTROLS)
        }

    /** How many characters the backend counts in [text] as a display name, for a counter: after trim and NFC. */
    fun displayNameLength(text: String): Int = storedName(text).length

    /** How many characters the backend counts in [text] as a bio, for a counter: after folding, trim and NFC. */
    fun bioLength(text: String): Int = storedBio(text).length

    /** Whether the form's values differ from what is [saved], so Save has something to send. */
    fun isChanged(
        saved: OwnProfile,
        displayName: String,
        handle: String,
        bio: String,
    ): Boolean =
        storedName(displayName) != saved.displayName.orEmpty() ||
            handle.trim() != saved.handle.orEmpty() ||
            storedBio(bio) != saved.bio.orEmpty()

    private fun isHandleChar(char: Char) = char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char == '_'

    private fun storedName(text: String): String = toNfc(text.trim()).trim()

    private fun storedBio(text: String): String = toNfc(foldedBio(text)).trim()

    private fun foldedBio(text: String): String =
        text.trim().replace("\r\n", "\n").replace(BLANK_LINES, "\n".repeat(LONGEST_BLANK_LINE_RUN))

    private const val LONGEST_BLANK_LINE_RUN = 2
    private val BLANK_LINES = Regex("\n{${LONGEST_BLANK_LINE_RUN + 1},}")
    private val BIO_CONTROLS = setOf('\n')
}
