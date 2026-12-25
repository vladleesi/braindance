// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The client's name and bio rules against what the backend's own `ProfileRules` answered for the same text. The
 * corpus was made by running the backend's code (`displayName` and `bio`) over text drawn from combining marks,
 * decomposed letters, Hangul jamo, joiners, emoji, blank-line runs, line endings, tags, private use and padding. The
 * client must never refuse what the backend accepts, and must count it the same. Over 3,000,000 such texts,
 * run the same way, it refused none of them, and accepted 324,076 that the backend refuses, which the backend then
 * refuses. A lone surrogate is mangled by the Kotlin/JS compiler in a literal, and only texts the backend refuses
 * hold one, so those cases check nothing there.
 */
class ProfileRulesBackendCorpusTest {
    private fun client(case: BackendCase): String? =
        if (case.bio) ProfileRules.cleanBio(case.text) else ProfileRules.cleanDisplayName(case.text)

    @Test
    fun theClientAcceptsEverythingTheBackendAcceptsAndCountsItTheSame() {
        for (case in backendCorpus.filter { it.serverAccepts }) {
            val label = "${if (case.bio) "bio" else "name"} ${case.text.map { it.code.toString(16) }}"
            val kept = client(case)
            assertNotNull(kept, label)
            // The order of combining marks is what the platforms' own NFC may differ in (Apple's does not reorder
            // them), so the form is compared on the JVM, in ProfileRulesStoredFormTest, and here its length.
            assertEquals(case.stored?.length, kept.length, label)
        }
    }

    @Test
    fun theCorpusHoldsBothKindsOfAnswer() {
        assertNotNull(backendCorpus.firstOrNull { it.serverAccepts && it.bio })
        assertNotNull(backendCorpus.firstOrNull { it.serverAccepts && !it.bio })
        assertNotNull(backendCorpus.firstOrNull { !it.serverAccepts })
    }

    @Test
    fun twentyOneLettersTypedAsLetterAndAccentCountTwentyOneAsTheBackendDoes() {
        val name = "e\u0301".repeat(21)
        assertEquals(42, name.length)
        assertEquals("\u00e9".repeat(21), ProfileRules.cleanDisplayName(name))
        assertEquals(21, ProfileRules.displayNameLength(name))
    }

    @Test
    fun twentyHangulSyllablesTypedAsJamoCountTwentyAsTheBackendDoes() {
        val name = "\u1112\u1161\u11ab".repeat(20)
        assertEquals(60, name.length)
        assertEquals("\ud55c".repeat(20), ProfileRules.cleanDisplayName(name))
        assertEquals(20, ProfileRules.displayNameLength(name))
    }

    @Test
    fun aNameStillNeedsToFitAfterNormalization() {
        assertNull(ProfileRules.cleanDisplayName("e\u0301".repeat(41)))
        assertNull(ProfileRules.cleanDisplayName("a".repeat(41)))
        assertNotNull(ProfileRules.cleanDisplayName("a".repeat(40)))
        // More than four times the limit before normalization can never fit, and is refused before it is normalized.
        assertNull(ProfileRules.cleanDisplayName("a".repeat(161)))
    }

    @Test
    fun aBioCountsAfterFoldingItsBlankLinesAndNormalizing() {
        val bio = "a".repeat(79) + "\n".repeat(1999) + "b".repeat(79)
        assertEquals("a".repeat(79) + "\n\n" + "b".repeat(79), ProfileRules.cleanBio(bio))
        assertEquals(160, ProfileRules.bioLength(bio))
        assertEquals("one\ntwo", ProfileRules.cleanBio("one\r\ntwo"))
        assertNull(ProfileRules.cleanBio("a".repeat(161)))
    }
}
