// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The text rules screens apply before sending, which the backend enforces again. */
class LibraryRulesTest {
    @Test
    fun aNameIsTrimmedAndBetweenOneAndSixtyUnits() {
        assertEquals("Co-op nights", LibraryRules.cleanName("  Co-op nights \t"))
        assertEquals("a".repeat(60), LibraryRules.cleanName("a".repeat(60)))
        assertNull(LibraryRules.cleanName("a".repeat(61)))
        assertNull(LibraryRules.cleanName(""))
        assertNull(LibraryRules.cleanName(" \n "))
        assertEquals("a", LibraryRules.cleanName(" a "))
        assertEquals(
            "a".repeat(60),
            LibraryRules.cleanName("  " + "a".repeat(60) + "  "),
            "length counts after the trim",
        )
    }

    @Test
    fun aNameHasNoControlCharactersSoNoLineBreaks() {
        listOf(
            "two\nlines",
            "tab\there",
            "bell\u0007",
            "nul\u0000",
            "carriage\rreturn",
            "del\u007f",
            "c1\u0085x",
        ).forEach {
            assertNull(
                LibraryRules.cleanName(it),
                it
                    .map { char ->
                        if (char.isISOControl()) '?' else char
                    }.joinToString(""),
            )
        }
    }

    @Test
    fun lengthsCountUtf16UnitsSoANameTheScreenAcceptsFitsTheDatabase() {
        // 30 emoji are 60 units and 30 code points: accepted, and within the database's 60 characters.
        assertEquals("😀".repeat(30), LibraryRules.cleanName("😀".repeat(30)))
        // 31 are 62 units: refused here, though the database would count 31.
        assertNull(LibraryRules.cleanName("😀".repeat(31)))
        assertEquals(300, LibraryRules.cleanDescription("😀".repeat(150))?.length)
        assertNull(LibraryRules.cleanDescription("😀".repeat(151)))
    }

    @Test
    fun aDescriptionMayHaveLineBreaksAndTabsButNoOtherControlCharacters() {
        assertEquals("line one\nline two\tend", LibraryRules.cleanDescription(" line one\nline two\tend "))
        assertEquals("", LibraryRules.cleanDescription("   "), "an empty description means none: send null")
        assertEquals("d".repeat(300), LibraryRules.cleanDescription("d".repeat(300)))
        assertNull(LibraryRules.cleanDescription("d".repeat(301)))
        assertNull(LibraryRules.cleanDescription("bell\u0007"))
    }

    @Test
    fun aSearchIsTrimmedAndAtMostOneHundredUnits() {
        assertEquals("zelda", LibraryRules.cleanSearch("  zelda "))
        assertEquals("x".repeat(100), LibraryRules.cleanSearch("x".repeat(100)))
        assertNull(LibraryRules.cleanSearch("x".repeat(101)))
        assertNull(LibraryRules.cleanSearch(""))
        assertNull(LibraryRules.cleanSearch("   "))
        assertNull(LibraryRules.cleanSearch("a\u0000b"))
        assertEquals(
            "100% a_b \\ c",
            LibraryRules.cleanSearch("100% a_b \\ c"),
            "wildcards are the backend's to escape",
        )
    }

    @Test
    fun aListIdIsALowercaseCanonicalUuidThatIsNotNil() {
        assertTrue(LibraryRules.isListId("0c2a1d2e-5b1e-4d6f-9a31-6a2f2f6f5c11"))
        listOf(
            "",
            "0C2A1D2E-5B1E-4D6F-9A31-6A2F2F6F5C11",
            "0c2a1d2e5b1e4d6f9a316a2f2f6f5c11",
            "{0c2a1d2e-5b1e-4d6f-9a31-6a2f2f6f5c11}",
            "0c2a1d2e-5b1e-4d6f-9a31-6a2f2f6f5c11 ",
            "00000000-0000-0000-0000-000000000000",
            "not-a-uuid",
        ).forEach { assertFalse(LibraryRules.isListId(it), it) }
    }

    @Test
    fun aPublicListAddressIsAWholeListIdOrItsFirstEightCharacters() {
        val whole = "0c2a1d2e-5b1e-4d6f-9a31-6a2f2f6f5c11"
        // The whole ID must pass on every platform: Kotlin/JS reads a pattern that is two choices by its first.
        assertTrue(LibraryRules.isPublicListAddress(whole))
        assertTrue(LibraryRules.isPublicListAddress(whole.take(8)))
        assertTrue(LibraryRules.isPublicListAddress("00000000"), "eight zeros are an ordinary start")
        assertTrue(LibraryRules.isPublicListAddress("ffffffff"))
        listOf(
            "",
            "0c2a1d2",
            "0C2A1D2E",
            "0c2a1d2e5",
            "0c2a1d2e-",
            "0c2a1d2e-5b1e",
            "0c2a1d2e-5b1e-4d6f-9a31",
            "0c2a1d2e-5b1e-4d6f-9a31-6a2f2f6f5c1",
            "0c2a1d2e-5b1e-4d6f-9a31-6a2f2f6f5c111",
            "0c2a1d2e5b1e4d6f9a316a2f2f6f5c11",
            whole.uppercase(),
            "$whole ",
            " 0c2a1d2e",
            "0c2a1d2g",
            "0c2a1d2e/",
            "0c2a1d2e.",
            "\u0660".repeat(8),
            "\uFF10".repeat(8),
            "00000000-0000-0000-0000-000000000000",
        ).forEach { assertFalse(LibraryRules.isPublicListAddress(it), it) }
    }

    @Test
    fun aPlayersOwnListIdsStayWholeLowercaseAndNeverEightCharacters() {
        assertFalse(LibraryRules.isListId("0c2a1d2e"))
        assertFalse(LibraryRules.isListId("00000000"))
        assertFalse(LibraryRules.isListId("0c2a1d2e-"))
    }

    @Test
    fun aListNameAndDescriptionRefuseWhatADisplayNameRefuses() {
        val tag = "\uDB40\uDC01"
        for (text in listOf(
            "blank\u2800",
            "grapheme\u034Fjoiner",
            "tag${tag}x",
            "style\uFE0Fx",
            "lone\uD800",
        )) {
            assertNull(LibraryRules.cleanName(text), text.map { it.code.toString(16) }.toString())
            assertNull(LibraryRules.cleanDescription(text), text.map { it.code.toString(16) }.toString())
        }
        assertEquals("Co-op \u2764\uFE0F", LibraryRules.cleanName("Co-op \u2764\uFE0F"))
        assertEquals("one\ntwo\tthree", LibraryRules.cleanDescription("one\ntwo\tthree"), "its own controls stay")
    }
}
