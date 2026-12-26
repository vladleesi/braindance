// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import kotlin.test.Test
import kotlin.test.assertEquals

class ChoiceFoldingTest {
    private val versions = listOf("Base game", "GOTY", "Complete", "Next-Gen")

    @Test
    fun aPhoneShowsOneOrTwoChoicesAsTheyAre() {
        assertEquals(listOf("Base game"), foldedChoices(listOf("Base game"), maxShown = 1, selectedIndex = 0))
        assertEquals(versions.take(2), foldedChoices(versions.take(2), maxShown = 1, selectedIndex = 1))
    }

    @Test
    fun moreThanTwoCollapseToTheSelectedOne() {
        assertEquals(listOf("Base game"), foldedChoices(versions, maxShown = 1, selectedIndex = 0))
        assertEquals(listOf("Complete"), foldedChoices(versions, maxShown = 1, selectedIndex = 2))
    }

    @Test
    fun aPhoneShowsTwoEditionsAndAWideRowFour() {
        assertEquals(2, COMPACT_SHOWN_EDITIONS)
        assertEquals(4, WIDE_SHOWN_EDITIONS)
    }

    @Test
    fun editionsFoldBehindTheLimitWithTheOneInViewAlwaysShown() {
        val many = (1..10).map { "Edition $it" }
        assertEquals(many.take(4), foldedChoices(many, WIDE_SHOWN_EDITIONS, selectedIndex = 2))
        assertEquals(many.take(3) + "Edition 9", foldedChoices(many, WIDE_SHOWN_EDITIONS, selectedIndex = 8))
        assertEquals(many.take(2), foldedChoices(many, COMPACT_SHOWN_EDITIONS, selectedIndex = 1))
        assertEquals(listOf("Edition 1", "Edition 7"), foldedChoices(many, COMPACT_SHOWN_EDITIONS, selectedIndex = 6))
    }

    @Test
    fun nothingFoldsWhenOnlyOneWouldBeHidden() {
        val five = (1..5).map { "Edition $it" }
        assertEquals(five, foldedChoices(five, WIDE_SHOWN_EDITIONS, selectedIndex = 4), "one hidden saves nothing")
        val three = five.take(3)
        assertEquals(three, foldedChoices(three, COMPACT_SHOWN_EDITIONS, selectedIndex = 2))
    }

    @Test
    fun theTabsStillFoldToTheSelectedOneAlone() {
        assertEquals(1, COMPACT_SHOWN_CHOICES)
        assertEquals(listOf("Complete"), foldedChoices(versions, COMPACT_SHOWN_CHOICES, selectedIndex = 2))
    }
}
