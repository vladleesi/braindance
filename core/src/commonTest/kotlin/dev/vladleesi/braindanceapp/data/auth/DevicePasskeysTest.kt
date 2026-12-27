// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlin.test.Test
import kotlin.test.assertEquals

class DevicePasskeysTest {
    @Test
    fun onlyPasskeyIdsSurviveAndNothingThrows() {
        val huge = "a".repeat(10_000)
        val ids = listOf("p1", "", "has space", "semi;colon", "<script>", huge, "ok-ID-2", "p1", "ünï")

        assertEquals(listOf("p1", "ok-ID-2"), DevicePasskeys.sanitize(ids))
        assertEquals(emptyList(), DevicePasskeys.sanitize(null))
        assertEquals(emptyList(), DevicePasskeys.sanitize(listOf(huge)))
    }

    @Test
    fun theNewestTwentyAreKeptAndTheOldestAreDropped() {
        val many = (1..25).map { "p$it" }

        val kept = DevicePasskeys.sanitize(many)

        assertEquals(20, kept.size)
        assertEquals("p6", kept.first())
        assertEquals("p25", kept.last())
    }

    @Test
    fun rememberingAnIdAgainMovesItToTheNewestWithoutRepeating() {
        assertEquals(listOf("b", "a"), DevicePasskeys.remember(listOf("a", "b"), listOf("a")))
        assertEquals(listOf("a", "b"), DevicePasskeys.remember(listOf("a"), listOf("b")))
        assertEquals(listOf("a"), DevicePasskeys.remember(listOf("a"), listOf("not an id!")), "invalid ids are refused")
    }

    @Test
    fun pruningKeepsOnlyWhatTheAccountStillLists() {
        assertEquals(listOf("a", "b"), DevicePasskeys.prune(listOf("a", "b"), listOf("a", "b", "c")))
        assertEquals(emptyList(), DevicePasskeys.prune(listOf("a"), emptyList()))
    }

    @Test
    fun whenAnyRememberedPasskeyIsGoneNothingIsKnownAboutTheDeviceAnyMore() {
        assertEquals(emptyList(), DevicePasskeys.prune(listOf("a", "b"), listOf("b", "c")))
    }
}
