// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.models.games.GameKind
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetails
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetailsState
import dev.vladleesi.braindanceapp.ui.viewmodels.SelectedVariant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A page tells the library about a game only when the game on screen is the one the library follows (C3-14). */
class LibraryHintTest {
    private fun details(
        id: Int = 1942,
        cover: String = "https://images.example/co1.webp",
        adult: Boolean = false,
        variant: SelectedVariant? = null,
    ) = GameDetails(
        id = id,
        name = "The Witcher 3",
        summary = "",
        storyline = "",
        coverImageUrl = cover,
        backdrop = null,
        releaseDate = null,
        platforms = emptyList(),
        stores = emptyList(),
        genres = emptyList(),
        selectedVariant = variant,
        isAdult = adult,
    )

    @Test
    fun aLoadedPageOfTheShownGameGivesItsNameCoverAndNoRelease() {
        val hint = libraryHintFor(GameDetailsState.Success(details()), shownGameId = 1942)

        assertEquals(1942L, hint?.gameId)
        assertEquals("The Witcher 3", hint?.facts?.name)
        assertEquals("https://images.example/co1.webp", hint?.facts?.coverUrl)
        assertEquals(false, hint?.facts?.adult)
        assertNull(hint?.facts?.release)
    }

    @Test
    fun anEditionsPageGivesTheEditionsIdNotTheGames() {
        val edition = details(variant = SelectedVariant(230102, "Free Next-Gen Update", GameKind.UPDATE))

        assertEquals(230102L, libraryHintFor(GameDetailsState.Success(edition), 230102)?.gameId)
        assertNull(libraryHintFor(GameDetailsState.Success(edition), 1942), "the game's own id is not this release")
    }

    @Test
    fun nothingIsGivenWhileSwitchingVersions() {
        assertNull(libraryHintFor(GameDetailsState.Success(details(), isSwitchingVersion = true), 1942))
    }

    @Test
    fun nothingIsGivenWhenTheLoadedReleaseIsNotTheShownOne() {
        assertNull(libraryHintFor(GameDetailsState.Success(details()), shownGameId = 230102))
    }

    @Test
    fun nothingIsGivenBeforeALoadOrAfterAFailure() {
        assertNull(libraryHintFor(GameDetailsState.Loading, 1942))
        assertNull(libraryHintFor(GameDetailsState.NotFound, 1942))
        assertNull(libraryHintFor(GameDetailsState.Error(DataError.Network), 1942))
    }

    @Test
    fun anAdultGameOrOneWithoutACoverHasNoCoverUrl() {
        val adult = libraryHintFor(GameDetailsState.Success(details(adult = true)), 1942)
        assertNull(adult?.facts?.coverUrl)
        assertEquals(true, adult?.facts?.adult)
        assertNull(libraryHintFor(GameDetailsState.Success(details(cover = "")), 1942)?.facts?.coverUrl)
    }
}
