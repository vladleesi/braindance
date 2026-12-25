// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlin.test.Test
import kotlin.test.assertEquals

/** The form the client keeps is the backend's, text for text: both normalize with the JVM's own NFC. */
class ProfileRulesStoredFormTest {
    @Test
    fun theClientKeepsTheFormTheBackendKeepsForEveryTextItAccepts() {
        for (case in backendCorpus.filter { it.serverAccepts }) {
            val kept = if (case.bio) ProfileRules.cleanBio(case.text) else ProfileRules.cleanDisplayName(case.text)
            assertEquals(
                case.stored,
                kept,
                "${if (case.bio) "bio" else "name"} ${case.text.map { it.code.toString(16) }}",
            )
        }
    }
}
