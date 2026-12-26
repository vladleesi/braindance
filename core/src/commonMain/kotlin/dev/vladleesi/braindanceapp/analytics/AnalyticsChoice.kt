// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * What a player answered when asked whether visits may be counted, and for how long the answer holds. The answer is
 * kept as a word of three parts, the answer, the UTC day it was given on, and the version of the text that was shown:
 * `allow-2026-12-26-1` or `deny-2026-12-26-1`. Where the word is kept is each platform's own business, and this object
 * only says what it means today. One promise applies to every app: nothing is counted without a current yes.
 */
object AnalyticsChoice {
    /**
     * The version of the text that explains what counting collects. Raise it when that text changes in a way that
     * needs a new answer, and every answer given under an earlier version asks again.
     */
    const val TEXT_VERSION = 1

    /** How many months a No thanks holds before the question comes again. */
    const val DENY_LASTS_MONTHS = 6

    /** How many months an Allow holds before the question comes again. */
    const val ALLOW_LASTS_MONTHS = 12

    private val pattern = Regex("^(allow|deny)-(\\d{4}-\\d{2}-\\d{2})-(\\d{1,3})$")

    /** The answer [stored] holds, as it was given. Null for anything that is not such a word. */
    private class Answer(
        val isAllowed: Boolean,
        val day: LocalDate,
        val textVersion: Int,
    )

    private fun parse(stored: String?): Answer? {
        val parts = stored?.let(pattern::matchEntire)?.groupValues ?: return null
        val day = runCatching { LocalDate.parse(parts[2]) }.getOrNull() ?: return null
        return Answer(isAllowed = parts[1] == "allow", day = day, textVersion = parts[3].toInt())
    }

    private fun Answer.stillHolds(now: Instant): Boolean {
        val today = now.toLocalDateTime(TimeZone.UTC).date
        val months = if (isAllowed) ALLOW_LASTS_MONTHS else DENY_LASTS_MONTHS
        // A day that has not come yet cannot be an answer, since a clock that was wrong would hold it for long.
        return textVersion == TEXT_VERSION && day <= today && today < day.plus(months, DateTimeUnit.MONTH)
    }

    /**
     * What [stored] says on [now]: true for Allow, false for No thanks, and null when the question has to be asked,
     * because nothing was stored, the word is malformed or from a day that has not come, it was given under another
     * version of the text, or it ran out.
     */
    fun isAllowed(
        stored: String?,
        now: Instant,
    ): Boolean? = parse(stored)?.takeIf { it.stillHolds(now) }?.isAllowed

    /** The UTC day, as `2026-12-26`, on which the answer that still holds in [stored] was given, or null for none. */
    fun answeredOn(
        stored: String?,
        now: Instant,
    ): String? = parse(stored)?.takeIf { it.stillHolds(now) }?.day?.toString()

    /** The word to store for an answer given on [now]. */
    fun toStore(
        isAllowed: Boolean,
        now: Instant,
    ): String {
        val day = now.toLocalDateTime(TimeZone.UTC).date
        return "${if (isAllowed) "allow" else "deny"}-$day-$TEXT_VERSION"
    }
}
