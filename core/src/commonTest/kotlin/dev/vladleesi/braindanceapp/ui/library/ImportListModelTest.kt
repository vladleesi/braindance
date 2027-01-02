// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertNull

/**
 * Random walks through the steps of a list, each the same on every run. In every review along the way, every line of
 * the list is in exactly one place: with a game, or among the titles without one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportListModelTest : ImportFixture() {
    private val history = mutableListOf<String>()

    @Test
    fun everyLineOfAListIsInExactlyOnePlaceAlways() = walkAll(1..30)

    @Test
    fun everyLineOfAListIsInExactlyOnePlaceAlwaysFromSeed31() = walkAll(31..60)

    @Test
    fun everyLineOfAListIsInExactlyOnePlaceAlwaysFromSeed61() = walkAll(61..90)

    @Test
    fun everyLineOfAListIsInExactlyOnePlaceAlwaysFromSeed91() = walkAll(91..120)

    @Test
    fun everyLineOfAListIsInExactlyOnePlaceAlwaysFromSeed121() = walkAll(121..150)

    /** One random history for each of [seeds]. Several tests share them, as a test in the browser has two seconds. */
    private fun walkAll(seeds: IntRange) =
        test {
            open()
            // Some game numbers are unknown to the catalogue, so their rows are asked about by title too.
            server.unknownIds += (FIRST_ID..FIRST_ID + TITLES step 2).map(Int::toLong)
            for (seed in seeds) {
                history.clear()
                server.forgetLookups()
                val lost = walk(Random(seed))
                assertNull(lost, "seed $seed: $lost\n${history.joinToString("\n")}")
                import.leave()
                advanceUntilIdle()
            }
        }

    /** What the first review that miscounts says, or nothing. */
    private suspend fun TestScope.walk(random: Random): String? {
        var rows = someRows(random)
        paste(rows)
        repeat(STEPS) {
            lines(rows)?.let { return it }
            if (random.nextInt(12) == 0) {
                history += "session ends at ${state.step}"
                sessionEndsByItself()
                advanceUntilIdle()
                signIn(ANN)
            }
            if (state.step == ImportStep.Questions) {
                if (random.nextInt(3) == 0) rows = someRows(random)
                fail(random)
                history += "rows ${rows.map { it.title to it.gameId }}"
                import.listSteps.useRows("paste", rows, isNewInput = false)
            } else {
                press(random)
            }
            advanceUntilIdle()
        }
        if (state.step == ImportStep.LookingUp) import.next()
        if (state.step == ImportStep.Match) import.next()
        advanceUntilIdle()
        return lines(rows)
    }

    private fun someRows(random: Random): List<ImportedRow> {
        val titles = LinkedHashSet<String>()
        repeat(random.nextInt(1, TITLES)) {
            titles += "${KINDS.random(random)} ${random.nextInt(1, TITLES)}"
        }
        return titles.mapIndexed { at, title ->
            val number = title.substringAfter(' ').toInt()
            row(at + 1, title = title, gameId = (FIRST_ID + number).takeIf { random.nextInt(4) == 0 })
        }
    }

    private fun fail(random: Random) {
        if (random.nextInt(3) != 0) return
        val failures =
            listOf(
                Lookup.Answer,
                Lookup.NoneAvailable,
                Lookup.Drop,
                Lookup.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", "900"),
            )
        repeat(random.nextInt(1, 5)) { server.lookupQueue += failures.random(random) }
    }

    private fun TestScope.press(random: Random) {
        if (state.step == ImportStep.Review && state.questions.isNotEmpty()) {
            import.search.onSearch("from 1 to $TITLES")
            advanceUntilIdle()
        }
        val question = state.questions.randomOrNull(random)
        val game = state.rows.randomOrNull(random)
        val pick = (question?.games.orEmpty().map { it.id } + null).random(random)
        val found = random.nextInt(1, TITLES)
        val (name, press) =
            when (random.nextInt(6)) {
                0 -> "leave the rest" to { import.listSteps.leaveRest() }
                1 ->
                    "again".also { fail(random) } to { import.listSteps.lookUpAgain() }
                2 -> "back" to { import.back() }
                3 -> "next" to { import.next() }
                4 -> "choose ${question?.title} $pick" to { question?.let { import.listSteps.choose(it.row, pick) } }
                else ->
                    "change ${game?.game?.id} to $found" to {
                        game?.let { import.listSteps.changeGame(it.game.id, found) }
                    }
            }
        history += "${state.step}: $name"
        press()
    }

    /** What is wrong with the count of a review. */
    private fun lines(rows: List<ImportedRow>): String? {
        if (state.step != ImportStep.Review) return null
        val withGame = state.rows.sumOf { it.imported?.plays ?: 0 }
        val without = state.questions.filter { it.choice == null }.sumOf { it.rows }
        return "$withGame with a game and $without without, of ${rows.size}".takeIf { withGame + without != rows.size }
    }

    private companion object {
        const val STEPS = 20
        const val TITLES = 12
        const val FIRST_ID = 200
        val KINDS = listOf("Game", "Game", "game", "Twin", "Flaky", "Lost")
    }
}
