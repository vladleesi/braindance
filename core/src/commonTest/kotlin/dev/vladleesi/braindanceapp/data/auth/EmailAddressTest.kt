// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmailAddressTest {
    @Test
    fun ordinaryAddressesPass() {
        listOf(
            "you@example.com",
            "  you@example.com  ",
            "you@example.com\n",
            "first.last+tag@sub.example.co.uk",
            "名前@例え.jp",
            "o'brien@example.org",
        ).forEach { assertTrue(isPlausibleEmail(it), it) }
    }

    @Test
    fun obviousMistakesFail() {
        listOf(
            "",
            " ",
            "you",
            "you@",
            "@example.com",
            "you@example",
            "you@.com",
            "you@example.",
            "you@exa..mple.com",
            "you@@example.com",
            "you@exa@mple.com",
            "you @example.com",
            "you@exa\u0000mple.com",
            "you@exa\nmple.com",
            "a@b.c",
        ).forEach { assertFalse(isPlausibleEmail(it), "'$it'") }
    }

    @Test
    fun theLengthLimitIsTheStandards() {
        val local = "a".repeat(MAX_EMAIL_LENGTH - "@example.com".length)
        assertTrue(isPlausibleEmail("$local@example.com"))
        assertFalse(isPlausibleEmail("a$local@example.com"))
    }
}
