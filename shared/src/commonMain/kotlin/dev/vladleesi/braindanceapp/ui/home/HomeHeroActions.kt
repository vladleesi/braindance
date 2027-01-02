// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import androidx.compose.runtime.Immutable

/** Where Home's banner leads: its buttons, its link to the page about Braindance, its counts, and its covers. */
@Immutable
@Suppress("LongParameterList")
internal class HomeHeroActions(
    val openDiscover: () -> Unit,
    val openGiveaways: () -> Unit,
    val openReleases: () -> Unit,
    val openEvents: () -> Unit,
    val openAbout: () -> Unit,
    val openGame: (id: Int) -> Unit,
)

/** Actions that do nothing, for previews. */
internal val PreviewHeroActions =
    HomeHeroActions(
        openDiscover = {},
        openGiveaways = {},
        openReleases = {},
        openEvents = {},
        openAbout = {},
        openGame = {},
    )
