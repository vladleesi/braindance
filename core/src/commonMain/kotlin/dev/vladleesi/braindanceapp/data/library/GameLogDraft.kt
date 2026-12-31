// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * A log being edited: [saved] as the server holds it and [edited] as the player has it, with the hours as typed. A
 * field is touched when the two differ, and only touched fields are sent. The start and finish dates count as one
 * field, so that two devices that each change one of them cannot leave a finish before its start.
 *
 * [unconfirmed] is what a save sent when neither its answer nor the check after it came, so the server may hold it. A
 * field that differs from it is touched too, also when the player set it back to what [saved] holds.
 */
data class GameLogDraft(
    val saved: GameLog,
    val edited: GameLog = saved,
    val hoursText: String = hoursText(saved.hours),
    val unconfirmed: GameLog? = null,
) {
    private val hoursAreANumber: Boolean get() = hoursText.isBlank() || parseHours(hoursText) != null

    private val datesAreTouched: Boolean get() = isTouched { startedOn to finishedOn }

    private fun <T> isTouched(value: GameLog.() -> T): Boolean =
        edited.value() != saved.value() || (unconfirmed != null && edited.value() != unconfirmed.value())

    val isChanged: Boolean get() = !hoursAreANumber || change() != null

    fun edit(change: GameLog.() -> GameLog): GameLogDraft = copy(edited = edited.change())

    /** Takes what the player typed as the hours. Text that is not a number of hours stays, and stops the save. */
    fun withHours(text: String): GameLogDraft {
        val hours = if (text.isBlank()) null else parseHours(text) ?: edited.hours
        return copy(edited = edited.copy(hours = hours), hoursText = text)
    }

    /** What stops the save, or null. Dates the player did not touch are not sent, so they are not judged. */
    fun problem(today: LocalDate): LogProblem? =
        when {
            !hoursAreANumber -> LogProblem.Hours
            datesAreTouched -> LogDates.problem(edited.startedOn, edited.finishedOn, today)
            else -> null
        }

    /** The fields to send, or null when the player touched none. */
    fun change(): LibraryEntryChange? {
        val status = sent(saved.status, edited.status) { JsonPrimitive(it.apiName) }
        val rating = sent(saved.rating, edited.rating) { JsonPrimitive(it) }
        val hours = sent(saved.hours, edited.hours) { JsonPrimitive(it) }
        val platformId = sent(saved.platformId, edited.platformId) { JsonPrimitive(it) }
        val startedOn = sentDay(edited.startedOn)
        val finishedOn = sentDay(edited.finishedOn)
        val notes = sent(saved.noteText.ifEmpty { null }, edited.noteText.ifEmpty { null }) { JsonPrimitive(it) }
        val copy = sent(saved.copy, edited.copy) { Json.encodeToJsonElement(OwnedCopy.serializer(), it) }
        val editionId = sent(saved.editionId, edited.editionId) { JsonPrimitive(it) }
        // The server takes true or nothing.
        val allAchievements =
            sent(saved.allAchievements.takeIf { it }, edited.allAchievements.takeIf { it }) { JsonPrimitive(it) }
        val fields =
            arrayOf(status, rating, hours, platformId, startedOn, finishedOn, notes, copy, editionId, allAchievements)
        if (fields.all { it == null }) return null
        return LibraryEntryChange(
            status = status,
            rating = rating,
            hours = hours,
            platformId = platformId,
            startedOn = startedOn,
            finishedOn = finishedOn,
            notes = notes,
            ownedCopy = copy,
            editionId = editionId,
            allAchievements = allAchievements,
        )
    }

    /** The draft over [onto], a newer version of the entry: touched fields stay, the others follow [onto]. */
    fun rebased(onto: GameLog): GameLogDraft {
        fun <T> kept(value: GameLog.() -> T): T = if (isTouched(value)) edited.value() else onto.value()

        val next =
            onto.copy(
                status = kept { status },
                rating = kept { rating },
                hours = kept { hours },
                platformId = kept { platformId },
                startedOn = if (datesAreTouched) edited.startedOn else onto.startedOn,
                finishedOn = if (datesAreTouched) edited.finishedOn else onto.finishedOn,
                notes = kept { noteText },
                copy = kept { copy },
                editionId = kept { editionId },
                allAchievements = kept { allAchievements },
            )
        val keepsHoursText = !hoursAreANumber || isTouched { hours }
        return GameLogDraft(onto, next, if (keepsHoursText) hoursText else hoursText(onto.hours))
    }

    /**
     * Whether [log], just read, holds for a touched field a value this draft never knew: not the one it opened with,
     * not the one it last sent and not the one the player has now. Another device wrote it, so sending the draft
     * before the player has seen it would lose it.
     */
    fun replacesUnseen(log: GameLog): Boolean {
        fun <T> isUnseen(value: GameLog.() -> T): Boolean {
            val held = log.value()
            // What was sent counts only when something was: a null there is a field another device cleared.
            val wasSent = unconfirmed != null && held == unconfirmed.value()
            val isKnown = held == saved.value() || held == edited.value() || wasSent
            return isTouched(value) && !isKnown
        }
        return isUnseen { status } ||
            isUnseen { rating } ||
            isUnseen { hours } ||
            isUnseen { platformId } ||
            isUnseen { startedOn to finishedOn } ||
            isUnseen { noteText } ||
            isUnseen { copy } ||
            isUnseen { editionId } ||
            isUnseen { allAchievements }
    }

    /** Whether [log] already holds every field the player touched, so that there is nothing left to save. */
    fun matches(log: GameLog): Boolean = rebased(log).change() == null

    /** The notes as every comparison and save takes them: blank notes are none. */
    private val GameLog.noteText: String get() = notes.ifBlank { "" }

    private fun sentDay(day: String?): JsonElement? =
        if (datesAreTouched) day?.let(::JsonPrimitive) ?: JsonNull else null

    private fun <T : Any> sent(
        before: T?,
        after: T?,
        encode: (T) -> JsonElement,
    ): JsonElement? = if (before == after) null else after?.let(encode) ?: JsonNull

    companion object {
        /** The server keeps one decimal, and at most 99999.9. */
        private val HOURS = Regex("""\d{1,5}([.,]\d?)?""")

        private fun parseHours(text: String): Double? =
            text
                .trim()
                .takeIf(HOURS::matches)
                ?.replace(',', '.')
                ?.toDouble()

        /** Hours as a field shows them: "42" or "42.5", and empty for none. */
        fun hoursText(hours: Double?): String =
            when {
                hours == null -> ""
                hours % 1.0 == 0.0 -> hours.toLong().toString()
                else -> hours.toString()
            }
    }
}
