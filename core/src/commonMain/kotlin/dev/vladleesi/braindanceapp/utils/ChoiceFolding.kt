// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

// How a row of choices, such as a game's editions and updates, folds behind "Show N more" on every platform, so the
// row stays short and the choice that is made stays in sight. Top-level rather than an object, which the web's
// Kotlin chunk would carry as a class.

/** Tabs a phone shows before "Show N more": the selected one, so the row stays one line. */
const val COMPACT_SHOWN_CHOICES = 1

/** Editions a phone shows before "+N more". The edition in view is always among them. */
const val COMPACT_SHOWN_EDITIONS = 2

/** Editions a wider layout shows before "+N more". The edition in view is always among them. */
const val WIDE_SHOWN_EDITIONS = 4

/**
 * The choices a folded row shows: all of them when at most one would be hidden, since "Show 1 more" takes the room the
 * choice would, otherwise the first [maxShown] in order, with the one at [selectedIndex] in the last place if it is not
 * among them.
 */
fun <T> foldedChoices(
    choices: List<T>,
    maxShown: Int,
    selectedIndex: Int,
): List<T> {
    if (choices.size <= maxShown + 1) return choices
    val first = choices.subList(0, maxShown)
    return if (selectedIndex < maxShown) first else first.subList(0, maxShown - 1) + choices[selectedIndex]
}
