// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

/** Only the asked games that are in the library. */
@Serializable
class StandingsAnswer(
    val games: List<LibraryStanding>,
)
