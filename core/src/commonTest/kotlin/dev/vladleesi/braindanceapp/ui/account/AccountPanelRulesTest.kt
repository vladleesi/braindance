// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The rules every platform shares for the authenticator setup and the step-up: the one place that decides them. */
class AccountPanelRulesTest {
    private fun loaded(passkeys: Int) =
        AccountLoad.Loaded(
            account = account().copy(passkeys = passkeys),
            sessions = emptyList(),
            passkeys = emptyList(),
        )

    private fun setup(
        otpauthUri: String,
        secret: String = SECRET,
    ) = AccountPanel.AuthenticatorSetup(secret = secret, otpauthUri = otpauthUri)

    /** A link of exactly [length] characters that starts as an authenticator link does. */
    private fun linkOf(length: Int): String = OTPAUTH_START + "a".repeat(length - OTPAUTH_START.length)

    @Test
    fun theStepUpOffersAPasskeyOnlyWhenTheAccountHasOne() {
        assertTrue(offersStepUpPasskey(true, loaded(passkeys = 1)))
        assertTrue(offersStepUpPasskey(true, loaded(passkeys = 4)))
        assertFalse(offersStepUpPasskey(true, loaded(passkeys = 0)), "none on the account")
    }

    @Test
    fun anAccountThatIsNotLoadedStillOffersTheLinkAndTheBackendDecides() {
        assertTrue(offersStepUpPasskey(true, AccountLoad.Loading))
        assertTrue(offersStepUpPasskey(true, AccountLoad.Failed(AuthProblem.Network)))
    }

    @Test
    fun aPlatformWithoutPasskeysNeverOffersOne() {
        assertFalse(offersStepUpPasskey(false, loaded(passkeys = 2)))
        assertFalse(offersStepUpPasskey(false, loaded(passkeys = 0)))
        assertFalse(offersStepUpPasskey(false, AccountLoad.Loading))
        assertFalse(offersStepUpPasskey(false, AccountLoad.Failed(AuthProblem.Network)))
    }

    @Test
    fun aUsualLinkBecomesTheCodeOfVersionEight() {
        assertEquals(USUAL_LINK_LENGTH, USUAL_LINK.length, "the fixture is the link the API sends for a usual email")

        val code = assertNotNull(setup(USUAL_LINK).scannableQrCode())

        assertEquals(8, code.version)
    }

    @Test
    fun aLinkOfAtMostTheCapBecomesACodeAndOneCharacterMoreDoesNot() {
        assertNotNull(setup(linkOf(MAX_LINK_LENGTH - 1)).scannableQrCode(), "one under the cap")
        assertNotNull(setup(linkOf(MAX_LINK_LENGTH)).scannableQrCode(), "exactly the cap")
        assertNull(setup(linkOf(MAX_LINK_LENGTH + 1)).scannableQrCode(), "one over the cap")
        assertEquals(18, assertNotNull(setup(linkOf(MAX_LINK_LENGTH)).scannableQrCode()).version)
    }

    @Test
    fun theLongestLinkTheApiSendsStillBecomesACode() {
        // The longest email the API accepts, 254 characters of which every one needs escaping.
        val email = "!".repeat(64) + "@" + "b".repeat(63) + "." + "b".repeat(63) + "." + "c".repeat(58) + ".io"
        val link = linkFor(email)
        assertEquals(LONGEST_LINK_LENGTH, link.length, "the fixture is the longest link the API sends")

        assertNotNull(setup(link).scannableQrCode())
    }

    @Test
    fun onlyAnAuthenticatorLinkBecomesACode() {
        val refused =
            listOf(
                "OTPAUTH://totp/Braindance:ann@example.test?secret=$SECRET",
                "otpauth:/totp/Braindance",
                "https://example.test/otpauth://totp/Braindance",
                "javascript:alert(1)//otpauth://",
                " otpauth://totp/Braindance",
                "data:text/plain,otpauth://",
                "",
            )
        refused.forEach { link -> assertNull(setup(link).scannableQrCode(), "link: $link") }
        assertNotNull(setup(OTPAUTH_START).scannableQrCode(), "the scheme alone is still an authenticator link")
    }

    @Test
    fun theKeyComesInGroupsOfFour() {
        assertEquals("JBSW Y3DP EHPK 3PXP", setup(USUAL_LINK).keyInGroups())
    }

    @Test
    fun aKeyThatDoesNotFillItsLastGroupEndsWithAShortOne() {
        val key = setup(USUAL_LINK, secret = "A".repeat(33)).keyInGroups()

        assertEquals("AAAA ".repeat(8) + "A", key)
        assertEquals(1, key.substringAfterLast(' ').length)
    }

    @Test
    fun anEmptyKeyIsAnEmptyString() {
        assertEquals("", setup(USUAL_LINK, secret = "").keyInGroups())
    }

    /** The link the API builds for [email]: its label is the issuer, a colon and the email, escaped as a URL does. */
    private fun linkFor(email: String): String {
        val label = "Braindance:$email".map { if (it.isLetterOrDigit() || it in "-_.*") "$it" else escaped(it) }
        return "$OTPAUTH_START${label.joinToString("")}?secret=${"A".repeat(KEY_LENGTH)}&issuer=Braindance" +
            "&algorithm=SHA1&digits=6&period=30"
    }

    private fun escaped(character: Char): String =
        "%" +
            character.code
                .toString(HEX_RADIX)
                .uppercase()
                .padStart(2, '0')

    private companion object {
        const val SECRET = "JBSWY3DPEHPK3PXP"
        const val OTPAUTH_START = "otpauth://totp/"
        const val KEY_LENGTH = 32
        const val HEX_RADIX = 16
        const val MAX_LINK_LENGTH = 512
        const val USUAL_LINK_LENGTH = 141
        const val LONGEST_LINK_LENGTH = 504
        const val USUAL_LINK =
            OTPAUTH_START + "Braindance%3Aplayer%40example.test?secret=JBSWY3DPEHPKJBSWY3DPEHPK3PXP3PXP" +
                "&issuer=Braindance&algorithm=SHA1&digits=6&period=30"
    }
}
