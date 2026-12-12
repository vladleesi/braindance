// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.SectionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Home's hero covers come from both game rows at random, hold still for one visit, and wait for both rows. */
internal class HeroCoversTest {
    private val context = ViewContext(apiBaseUrl = "", webOrigin = "https://app.example.com", pageOrigin = "")

    private fun game(id: Int) =
        GameCardModel(id, "Game $id", "https://images.igdb.com/igdb/image/upload/t_720p/c$id.jpg")

    private fun cards(vararg ids: Int) = ids.map { GameCard(game(it)) }.toTypedArray()

    private fun covers(
        popular: Array<GameCard>,
        anticipated: Array<GameCard>,
        seed: Int,
    ) = heroCoverPicks(popular, anticipated, seed).map { it.src }

    @Test
    fun picksThreeDistinctGamesFromBothRows() {
        val popular = cards(1, 2, 3, 4, 5)
        val anticipated = cards(6, 7, 8, 3)
        val all = (popular + anticipated).associateBy { it.image?.src }

        val drawn = (0 until 200).map { covers(popular, anticipated, it) }

        drawn.forEach { picks ->
            assertEquals(3, picks.size)
            assertEquals(3, picks.toSet().size, "a game in both rows shows once")
        }
        val shown = drawn.flatten().toSet()
        assertEquals(all.keys, shown, "every game of both rows can be picked")
    }

    @Test
    fun theSameSeedPicksTheSameCoversAndAnotherSeedUsuallyOthers() {
        val popular = cards(1, 2, 3, 4, 5, 6, 7, 8)
        val anticipated = cards(9, 10, 11, 12, 13, 14)

        assertEquals(covers(popular, anticipated, 42), covers(popular, anticipated, 42))
        assertNotEquals(
            (0 until 20).map { covers(popular, anticipated, it) }.toSet().size,
            1,
            "different visits do not all show the same covers",
        )
    }

    @Test
    fun aRowThatFailedOrIsEmptyLeavesTheOther() {
        assertEquals(2, covers(cards(1, 2), emptyArray(), 7).size)
        assertEquals(3, covers(emptyArray(), cards(5, 6, 7, 8), 7).size)
        assertEquals(0, covers(emptyArray(), emptyArray(), 7).size)
    }

    @Test
    fun theHeroWaitsUntilBothRowsHaveFinishedLoading() {
        val loaded = SectionState.Success(listOf(game(1), game(2), game(3)))

        fun view(
            popular: SectionState<GameCardModel>,
            anticipated: SectionState<GameCardModel>,
        ) = HomeView(
            HomeInputs(
                GameSections(popular, SectionState.Loading, anticipated),
                OtherSections(SectionState.Loading, SectionState.Loading, refreshing = false),
            ),
            context,
            coverSeed = 1,
        )

        assertEquals(0, view(loaded, SectionState.Loading).heroCovers.size)
        assertEquals(0, view(SectionState.Loading, loaded).heroCovers.size)
        assertEquals(3, view(loaded, SectionState.Success(emptyList())).heroCovers.size)
        assertEquals(
            3,
            view(SectionState.Error(DataError.Server), loaded).heroCovers.size,
        )
    }
}
