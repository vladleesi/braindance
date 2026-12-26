// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api

import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.data.games.TopGamesResponse
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class GameFeedDecodingTest {
    @Test
    fun compactFeedCardsDecodeIntoGameItems() {
        // The exact shape served by /v1/games/anticipated.
        val feedJson =
            """[{"id":1942,"name":"The Witcher 3: Wild Hunt","cover":{"url":"//images.igdb.com/t_thumb/co1.jpg"}},""" +
                """{"id":7,"name":"No Cover"}]"""
        val games = backendJson.decodeFromString<List<GameItem>>(feedJson)
        assertEquals(listOf(1942, 7), games.map { it.id })
        assertEquals("//images.igdb.com/t_thumb/co1.jpg", games.first().cover?.url)
        assertNull(games.first().platforms)
        assertNull(games.last().cover)
    }

    @Test
    fun theTopGamesAnswerDecodesItsYearAndCompactCards() {
        val json =
            """{"year":2026,"games":[{"id":5,"name":"Top","cover":{"url":"//images.igdb.com/t_thumb/co5.jpg"}}]}"""
        val answer = backendJson.decodeFromString<TopGamesResponse>(json)
        assertEquals(2026, answer.year)
        assertEquals(listOf(5), answer.games.map { it.id })
    }

    @Test
    fun anAnswerWithoutItsYearOrGamesIsRejected() {
        assertFailsWith<SerializationException> {
            backendJson.decodeFromString<TopGamesResponse>("""{"games":[]}""")
        }
        assertFailsWith<SerializationException> { backendJson.decodeFromString<TopGamesResponse>("""{"year":2026}""") }
        assertFailsWith<SerializationException> { backendJson.decodeFromString<TopGamesResponse>("[]") }
    }

    @Test
    fun theWeeksGamesDecodeTheirReleaseDay() {
        // The exact shape served by /v1/games/this-week.
        val json =
            """[{"id":9,"name":"Soon","cover":{"url":"//images.igdb.com/t_thumb/co9.jpg"},""" +
                """"first_release_date":1798761600}]"""
        val games = backendJson.decodeFromString<List<GameItem>>(json)
        assertEquals(1_798_761_600L, games.single().firstReleaseDate)
    }

    @Test
    fun malformedJsonIsRejected() {
        // Unquoted keys and values were accepted while lenient parsing was on.
        assertFailsWith<SerializationException> { backendJson.decodeFromString<List<GameItem>>("[{id:1,name:A}]") }
    }
}
