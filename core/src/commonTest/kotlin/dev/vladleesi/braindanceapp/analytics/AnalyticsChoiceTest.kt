// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class AnalyticsChoiceTest {
    private fun utc(text: String) = Instant.parse(text)

    private val given = utc("2026-12-26T10:15:00Z")
    private val version = AnalyticsChoice.TEXT_VERSION

    @Test
    fun theTermsAreSixMonthsForNoThanksAndTwelveForAllowUnderTextVersionTwo() {
        assertEquals(6, AnalyticsChoice.DENY_LASTS_MONTHS)
        assertEquals(12, AnalyticsChoice.ALLOW_LASTS_MONTHS)
        assertEquals(2, AnalyticsChoice.TEXT_VERSION)
    }

    @Test
    fun anAnswerToTheWordsBeforeImportsWereCountedIsAskedAgain() {
        assertNull(AnalyticsChoice.isAllowed("allow-2026-12-26-1", given))
        assertNull(AnalyticsChoice.isAllowed("deny-2026-12-26-1", given))
    }

    @Test
    fun anAnswerIsWrittenWithItsUtcDayAndTheTextVersion() {
        assertEquals("allow-2026-12-26-$version", AnalyticsChoice.toStore(true, given))
        assertEquals("deny-2026-12-26-$version", AnalyticsChoice.toStore(false, given))
        // 23:30 the evening before in UTC-6 is already the next day in UTC.
        assertEquals("allow-2026-12-27-$version", AnalyticsChoice.toStore(true, utc("2026-12-27T05:30:00Z")))
        assertEquals("deny-2026-12-26-$version", AnalyticsChoice.toStore(false, utc("2026-12-26T23:59:59Z")))
    }

    @Test
    fun aWrittenAnswerReadsBackOnTheDayItWasGiven() {
        assertEquals(true, AnalyticsChoice.isAllowed(AnalyticsChoice.toStore(true, given), given))
        assertEquals(false, AnalyticsChoice.isAllowed(AnalyticsChoice.toStore(false, given), given))
        assertEquals("2026-12-26", AnalyticsChoice.answeredOn(AnalyticsChoice.toStore(true, given), given))
    }

    @Test
    fun aNoHoldsForSixMonthsAndIsAskedAgainOnTheDay() {
        val stored = "deny-2026-12-26-$version"
        assertEquals(false, AnalyticsChoice.isAllowed(stored, utc("2027-06-25T23:59:59Z")), "the last day it holds")
        assertNull(AnalyticsChoice.isAllowed(stored, utc("2027-06-26T00:00:00Z")), "six months to the day")
        assertNull(AnalyticsChoice.isAllowed(stored, utc("2028-01-01T00:00:00Z")))
    }

    @Test
    fun anAllowHoldsForTwelveMonthsAndIsAskedAgainOnTheDay() {
        val stored = "allow-2026-12-26-$version"
        assertEquals(
            true,
            AnalyticsChoice.isAllowed(stored, utc("2027-06-26T00:00:00Z")),
            "past the six months of a no",
        )
        assertEquals(true, AnalyticsChoice.isAllowed(stored, utc("2027-12-25T23:59:59Z")), "the last day it holds")
        assertNull(AnalyticsChoice.isAllowed(stored, utc("2027-12-26T00:00:00Z")), "twelve months to the day")
    }

    @Test
    fun monthsAreCalendarMonthsEvenAcrossAShortOne() {
        // 31 August plus six months is 28 February, not a count of 30-day months.
        val stored = "deny-2026-08-31-$version"
        assertEquals(false, AnalyticsChoice.isAllowed(stored, utc("2027-02-27T12:00:00Z")))
        assertNull(AnalyticsChoice.isAllowed(stored, utc("2027-02-28T00:00:00Z")))
        // 29 February plus twelve months is 28 February.
        val leap = "allow-2028-02-29-$version"
        assertEquals(true, AnalyticsChoice.isAllowed(leap, utc("2029-02-27T00:00:00Z")))
        assertNull(AnalyticsChoice.isAllowed(leap, utc("2029-02-28T00:00:00Z")))
    }

    @Test
    fun anAnswerFromADayThatHasNotComeIsNoAnswer() {
        val stored = "allow-2026-12-27-$version"
        assertNull(AnalyticsChoice.isAllowed(stored, utc("2026-12-26T23:00:00Z")), "an hour before the day")
        assertNull(AnalyticsChoice.isAllowed(stored, utc("2026-12-26T00:00:00Z")))
        assertEquals(true, AnalyticsChoice.isAllowed(stored, utc("2026-12-27T00:00:00Z")))
        assertNull(AnalyticsChoice.isAllowed("deny-2099-01-01-$version", given), "a far future day")
    }

    @Test
    fun anAnswerGivenUnderAnotherTextVersionAsksAgain() {
        assertNull(AnalyticsChoice.isAllowed("allow-2026-12-26-${version + 1}", given))
        assertNull(AnalyticsChoice.isAllowed("deny-2026-12-26-${version + 1}", given))
        assertNull(AnalyticsChoice.isAllowed("allow-2026-12-26-0", given))
        assertNull(AnalyticsChoice.answeredOn("allow-2026-12-26-${version + 1}", given))
    }

    @Test
    fun anythingMalformedIsNoAnswer() {
        val malformed =
            listOf(
                null,
                "",
                "allow",
                "allow-2026-12-26",
                "allow-2026-12-26-",
                "allow-2026-12-26-x",
                "allow-2026-12-26-1x",
                "allow-2026-12-26-1234",
                "ALLOW-2026-12-26-$version",
                "yes-2026-12-26-$version",
                "allow-2026-02-30-$version",
                "allow-2026-13-01-$version",
                "allow-2026-00-10-$version",
                "allow-2026-1-1-$version",
                "allow-26-12-26-$version",
                "allow-+2026-12-26-$version",
                "allow-2026-12-26-$version ",
                " allow-2026-12-26-$version",
                "allow-2026-12-26-$version\n",
                "allow-2026-12-26-$version-deny",
                "allow-٢٠٢٦-12-26-$version",
                "<script>",
                "a".repeat(10_000),
            )
        for (word in malformed) {
            assertNull(AnalyticsChoice.isAllowed(word, given), "'$word'")
            assertNull(AnalyticsChoice.answeredOn(word, given), "'$word'")
        }
    }
}
