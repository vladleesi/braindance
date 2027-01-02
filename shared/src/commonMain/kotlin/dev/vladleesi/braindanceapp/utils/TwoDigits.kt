// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

private const val DIGITS = 2

/** A place or a count as the design's numerals write it: "07", "12", and "104" as it is. */
internal fun twoDigits(number: Int): String = number.toString().padStart(DIGITS, '0')
