// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import dev.vladleesi.braindanceapp.utils.currentLocalDate
import dev.vladleesi.braindanceapp.utils.formatDateOmittingThisYear
import kotlinx.datetime.LocalDate

/**
 * What day it is, asked each time a row is composed so a change of year or time zone shows at the next one. A test
 * gives its own day.
 */
internal val LocalLibraryToday = compositionLocalOf<() -> LocalDate> { { currentLocalDate() } }

/**
 * The day a row's game was added as "Dec 14", with the year only when it is not this year, or null when the row has
 * no date to show: a move or a removal since the page was read has made it out of date.
 */
@Composable
internal fun LibraryItem.addedText(): String? = addedOn?.formatDateOmittingThisYear(LocalLibraryToday.current())
