// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.CopyKind
import dev.vladleesi.braindanceapp.data.library.ImportMatch
import dev.vladleesi.braindanceapp.data.library.ImportMatchRow
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.toYearCards
import kotlin.math.roundToLong

/**
 * The rows of a list or file, what the server answered for them, and what the player chose where it could not tell.
 * Rows that ask the same are asked about once, and an answer is kept while the draft lasts, so that changed rows ask
 * only what is new.
 */
internal class ImportedRows {
    var rows: List<ImportedRow> = emptyList()
        set(value) {
            field = value
            asked = null
            distinct = null
            byRow = null
            allAsks = null
        }

    /** The questions as last worked out, kept because a list can have thousands of rows. */
    private var asked: List<ImportQuestion>? = null

    /** The rows without the repeated ones, kept for the same reason. */
    private var distinct: List<ImportedRow>? = null

    private var byRow: Map<Int, ImportedRow>? = null

    /** Everything the rows ask, each once, each with its [key]. A list is asked about in many parts. */
    private var allAsks: List<Pair<ImportMatchRow, ImportMatchRow>>? = null

    /** The answers and the choices, both by [key] of what was asked. A null choice leaves the game out. */
    private val answers = HashMap<ImportMatchRow, Answer>()
    val choices = HashMap<ImportMatchRow, GameCardModel?>()

    /** What the server could not answer and is now asked again. */
    private val retrying = HashSet<ImportMatchRow>()

    /** How many rows only repeat another one. */
    val repeated: Int get() = rows.size - distinctRows().size

    private fun distinctRows(): List<ImportedRow> =
        distinct ?: rows.distinctBy { it.copy(row = 0) }.also { distinct = it }

    private fun key(asked: ImportMatchRow) = asked.copy(title = asked.title?.lowercase())

    private fun rowAt(number: Int) = (byRow ?: rows.associateBy { it.row }.also { byRow = it }).getValue(number)

    private fun firstAsk(row: ImportedRow) = ImportMatchRow(row.gameId?.toLong(), row.title)

    /** A game number that did not settle the row is followed by its title alone. */
    private fun secondAsk(row: ImportedRow): ImportMatchRow? {
        if (row.gameId == null || row.title == null) return null
        val unsettled = answers[key(firstAsk(row))]?.match?.result
        val isAskedByTitle = unsettled == ImportMatch.CHOOSE || unsettled == ImportMatch.NOT_FOUND
        return ImportMatchRow(title = row.title).takeIf { isAskedByTitle }
    }

    private fun asks(): List<Pair<ImportMatchRow, ImportMatchRow>> =
        allAsks ?: rows
            .flatMap { listOfNotNull(firstAsk(it), secondAsk(it)) }
            .map { it to key(it) }
            .distinctBy { it.second }
            .also { allAsks = it }

    /** Only an answer about a row with a game number and a title can add a question. */
    private fun forgetSecondAsks() {
        if (rows.any { it.gameId != null && it.title != null }) allAsks = null
    }

    /** What is still to ask, rows with a game number first. */
    fun toAsk(): List<ImportMatchRow> =
        asks().filterNot { isSettled(it.second) }.map { it.first }.sortedBy { it.igdbGameId == null }

    private fun isSettled(key: ImportMatchRow) = key in answers && key !in retrying

    /** How many questions the rows have, and how many of them need no asking. */
    fun progress(): Pair<Int, Int> {
        val all = asks()
        return all.count { isSettled(it.second) } to all.size
    }

    /** Takes the [matches] of [asked], in its order. One that names no game it should is taken for no answer. */
    fun answered(
        asked: List<ImportMatchRow>,
        matches: List<ImportMatch>,
    ) {
        this.asked = null
        for ((question, match) in asked.zip(matches)) {
            val namesGames = match.result == ImportMatch.MATCHED || match.result == ImportMatch.CHOOSE
            val isAnswer = match.result == ImportMatch.NOT_FOUND || (namesGames && match.games.isNotEmpty())
            answers[key(question)] = Answer(if (isAnswer) match else NO_ANSWER)
            retrying -= key(question)
        }
        forgetSecondAsks()
        if (choices.isNotEmpty()) forgetLeftOut(asked.mapTo(HashSet(), ::key))
    }

    /** What the player left out is what they saw then. A title asked again is theirs to decide on once more. */
    private fun forgetLeftOut(askedNow: Set<ImportMatchRow>) {
        for (row in rows) {
            val chosen = key(firstAsk(row))
            if (chosen !in choices || choices[chosen] != null) continue
            if (chosen in askedNow || secondAsk(row)?.let { key(it) in askedNow } == true) choices.remove(chosen)
        }
    }

    fun askAgain() {
        retrying += answers.filterValues { it.match.result == ImportMatch.UNAVAILABLE }.keys
    }

    /** The player goes on without the rest of the answers. */
    fun giveUpAsking() {
        asked = null
        for (ask in toAsk()) answers[key(ask)] = Answer(NO_ANSWER)
        retrying.clear()
        forgetSecondAsks()
    }

    /**
     * What the server said about [row]: the title's answer, unless that found nothing and the number did. A title that
     * was never answered says more than a number that found nothing: nothing says that the game is not there.
     */
    private fun answer(row: ImportedRow): Answer? {
        val byNumber = answers[key(firstAsk(row))]
        val byTitle = secondAsk(row)?.let { answers[key(it)] } ?: return byNumber
        val isUnknown = byTitle.match.result == ImportMatch.UNAVAILABLE && byNumber?.cards.isNullOrEmpty()
        return if (byTitle.cards.isNotEmpty() || isUnknown) byTitle else byNumber
    }

    private fun gameOf(row: ImportedRow): GameCardModel? {
        val asked = key(firstAsk(row))
        if (asked in choices) return choices[asked]
        return answer(row)?.takeIf { it.match.result == ImportMatch.MATCHED }?.cards?.firstOrNull()
    }

    /** The titles the server could not tell the game of, those with the most hours first, then in the list's order. */
    fun questions(): List<ImportQuestion> = asked ?: workOutQuestions().also { asked = it }

    private fun workOutQuestions(): List<ImportQuestion> =
        rows
            .groupBy { key(firstAsk(it)) }
            .mapNotNull { (asked, same) ->
                val answer = answer(same.first())
                if (answer == null || answer.match.result == ImportMatch.MATCHED) return@mapNotNull null
                ImportQuestion(
                    row = same.first().row,
                    title = same.first().title,
                    rows = same.size,
                    hours = same.sumOf { it.hours ?: 0.0 },
                    result = answer.match.result,
                    games = answer.cards,
                    choice = choices[asked],
                    leftOut = asked in choices && choices[asked] == null,
                )
            }.sortedByDescending { it.hours }

    /** Gives the question of [row] the player's [game], or leaves it out with null. */
    fun choose(
        row: Int,
        game: GameCardModel?,
    ) {
        val asking = rows.firstOrNull { it.row == row } ?: return
        val chosen = key(firstAsk(asking))
        choices[chosen] = game
        // The questions stay the same ones, so only the one with this title changes, and none is worked out again.
        val title = asking.title?.lowercase()
        asked =
            asked?.map {
                val isChosen = it.title?.lowercase() == title && key(firstAsk(rowAt(it.row))) == chosen
                if (isChosen) it.copy(choice = game, leftOut = game == null) else it
            }
    }

    /**
     * For every row that was taken for a game, repeated ones too, its number and then the game's. It is one pass over
     * the rows, as a file can have thousands of games.
     */
    fun gameRows(): List<Int> = rows.flatMap { row -> gameOf(row)?.let { listOf(row.row, it.id) }.orEmpty() }

    /** Every row that was taken for the game [gameId] is taken for [game] instead. */
    fun change(
        gameId: Int,
        game: GameCardModel,
    ) = rows.filter { gameOf(it)?.id == gameId }.forEach { choose(it.row, game) }

    /** Leaves out the titles still to choose a game for. What was not found or not looked up stays as it is. */
    fun leaveRest() {
        val open = questions().filter { it.isOpen && it.result == ImportMatch.CHOOSE }
        for (question in open) choices[key(firstAsk(rowAt(question.row)))] = null
        asked = null
    }

    /** The rows that have a game, one entry for each game, in the order of its first row. */
    fun games(): List<ImportedGame> {
        val plays = LinkedHashMap<Int, Pair<GameCardModel, MutableList<ImportedRow>>>()
        for (row in distinctRows()) {
            val game = gameOf(row) ?: continue
            plays.getOrPut(game.id) { game to mutableListOf() }.second += row
        }
        return plays.values.map { (game, rows) -> join(game, rows) }
    }

    private fun join(
        game: GameCardModel,
        plays: List<ImportedRow>,
    ): ImportedGame {
        // A status from the file goes before an answer, then the order of [STATUS_RANK].
        val main = plays.minWith(compareBy({ !it.statusFromFile }, { STATUS_RANK.indexOf(it.status) }))

        // One value of each row that has it, in the order of the rows.
        fun <T : Any> valuesOf(value: (ImportedRow) -> T?): List<T> = plays.mapNotNull(value)
        var notes: String? = null
        var notesLeftOut = false
        for (note in valuesOf { it.notes }) {
            val joined = notes?.let { "$it\n\n$note" } ?: note
            if (joined.length <= ImportedRow.MAX_NOTES_LENGTH) notes = joined else notesLeftOut = true
        }
        val startedOn = valuesOf { it.startedOn }.minOrNull()
        val finishedOn = valuesOf { it.finishedOn }.maxOrNull()
        val datesDropped = startedOn != null && finishedOn != null && finishedOn < startedOn
        val hours = valuesOf { it.hours }
        return ImportedGame(
            game = game,
            status = main.status,
            statusFromFile = main.statusFromFile,
            plays = plays.size,
            verdict = valuesOf { it.verdict }.lastOrNull(),
            hours = hours.takeIf { it.isNotEmpty() }?.let { tenths(it.sum()).coerceAtMost(ImportedRow.MAX_HOURS) },
            platformId = valuesOf { it.platformId }.lastOrNull(),
            startedOn = startedOn.takeUnless { datesDropped },
            finishedOn = finishedOn.takeUnless { datesDropped },
            notes = notes,
            noteShortened = plays.any { it.noteShortened },
            notesLeftOut = notesLeftOut,
            datesDropped = datesDropped,
            ownedCopy = joinCopies(valuesOf { it.ownedCopy }),
            allAchievements = plays.any { it.allAchievements },
        )
    }

    private fun tenths(hours: Double): Double = (hours * TENTHS).roundToLong() / TENTHS

    /** A digital copy goes before a physical one, a subscription and a borrowed one, with every store of its kind. */
    private fun joinCopies(copies: List<OwnedCopy>): OwnedCopy? {
        val kind = CopyKind.entries.firstOrNull { kind -> copies.any { it.kind == kind.apiName } } ?: return null
        return OwnedCopy(kind.apiName, copies.filter { it.kind == kind.apiName }.flatMap { it.places }.distinct())
    }

    /** What the server said, with the cards of its games, made once. */
    private class Answer(
        val match: ImportMatch,
    ) {
        val cards = match.games.toYearCards()
    }

    private companion object {
        val NO_ANSWER = ImportMatch(ImportMatch.UNAVAILABLE, emptyList())
        const val TENTHS = 10.0
        val STATUS_RANK =
            listOf(
                LibraryStatus.Playing,
                LibraryStatus.Completed,
                LibraryStatus.Paused,
                LibraryStatus.Dropped,
                LibraryStatus.Backlog,
                LibraryStatus.Wishlist,
            )
    }
}
