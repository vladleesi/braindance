// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.Passkey
import dev.vladleesi.braindanceapp.utils.formatShortDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** The passkeys of the Account page: their order, kinds and days, and whether adding one is offered. */
class AccountPasskeyRowsTest {
    private fun passkeys(
        vararg listed: Passkey,
        deviceIds: List<String> = emptyList(),
        step: PasskeyStep = PasskeyStep.Idle,
        unread: Boolean = false,
        options: AccountRowOptions = options(),
        zone: TimeZone = Utc,
    ) = rowsOf(
        stateOf(loaded(passkeys = listed.toList(), passkeysUnread = unread), deviceIds, step),
        options,
        zone = zone,
    ).passkeys

    @Test
    fun theNewestComesFirstAndAnUnknownDateComesLast() {
        val rows =
            passkeys(
                passkey("old", createdAt = Instant.parse("2026-11-01T00:00:00Z")),
                passkey("unknown", createdAt = null),
                passkey("new", createdAt = Instant.parse("2026-12-10T00:00:00Z")),
                passkey("middle", createdAt = Instant.parse("2026-12-01T00:00:00Z")),
            ).rows

        assertEquals(listOf("new", "middle", "old", "unknown"), rows.map { it.id })
    }

    @Test
    fun passkeysMadeAtTheSameMomentKeepTheirOrder() {
        val sameMoment = Instant.parse("2026-12-01T00:00:00Z")

        val rows = passkeys(passkey("a", sameMoment), passkey("b", sameMoment), passkey("c", sameMoment)).rows

        assertEquals(listOf("a", "b", "c"), rows.map { it.id })
    }

    @Test
    fun securityKeyThenSyncedThenThisDeviceThenDeviceOnly() {
        val rows =
            passkeys(
                passkey("device-only"),
                passkey("this-device"),
                passkey("synced", synced = true),
                passkey("both", synced = true, securityKey = true),
                deviceIds = listOf("this-device"),
            ).rows.associate { it.id to it.kind }

        assertEquals(AccountPasskeyRow.Kind.SecurityKey, rows["both"], "a security key wins over synced")
        assertEquals(AccountPasskeyRow.Kind.Synced, rows["synced"])
        assertEquals(AccountPasskeyRow.Kind.ThisDevice, rows["this-device"])
        assertEquals(AccountPasskeyRow.Kind.DeviceOnly, rows["device-only"])
    }

    @Test
    fun withOneKnownDeviceIdOnlyThatRowIsMarkedAndOnlyWhenSyncedOrAKey() {
        val rows =
            passkeys(
                passkey("synced", synced = true),
                passkey("key", securityKey = true),
                passkey("plain"),
                passkey("other-synced", synced = true),
                deviceIds = listOf("synced"),
            ).rows.associate { it.id to it.marksThisDevice }

        assertEquals(mapOf("synced" to true, "key" to false, "plain" to false, "other-synced" to false), rows)

        val key = passkeys(passkey("key", securityKey = true), passkey("plain"), deviceIds = listOf("key")).rows
        assertEquals(listOf(true, false), key.map { it.marksThisDevice })
    }

    @Test
    fun aPasskeyHeldOnlyHereHasTheThisDeviceKindAndNoMark() {
        val row = passkeys(passkey("plain"), deviceIds = listOf("plain")).rows.single()

        assertEquals(AccountPasskeyRow.Kind.ThisDevice, row.kind)
        assertEquals(false, row.marksThisDevice)
    }

    @Test
    fun withTwoKnownDeviceIdsNothingIsMarked() {
        val rows =
            passkeys(
                passkey("a", synced = true),
                passkey("b", synced = true),
                passkey("c"),
                deviceIds = listOf("a", "b"),
            ).rows

        assertEquals(listOf(false, false, false), rows.map { it.marksThisDevice })
        assertEquals(AccountPasskeyRow.Kind.DeviceOnly, rows.single { it.id == "c" }.kind)
    }

    @Test
    fun addIsOfferedOnlyWhenTheDeviceHoldsNoneOfTheListedPasskeys() {
        val listed = arrayOf(passkey("a"), passkey("b"))

        assertEquals(AccountPasskeys.Add.Offered, passkeys(*listed).add, "no known ids")
        assertEquals(AccountPasskeys.Add.Hidden, passkeys(*listed, deviceIds = listOf("a")).add, "one known and listed")
        assertEquals(
            AccountPasskeys.Add.Hidden,
            passkeys(*listed, deviceIds = listOf("a", "b")).add,
            "all known and listed",
        )
        assertEquals(
            AccountPasskeys.Add.Offered,
            passkeys(*listed, deviceIds = listOf("a", "gone")).add,
            "one known id is not on the account, so the device may hold none",
        )
        assertEquals(
            AccountPasskeys.Add.Offered,
            passkeys(*listed, deviceIds = listOf("gone")).add,
            "an unknown id is a hint that no longer holds",
        )
    }

    @Test
    fun withNoPasskeysAddIsOfferedWhenSupportedAndUnsupportedOtherwise() {
        assertEquals(AccountPasskeys.Add.Offered, passkeys().add)
        assertEquals(AccountPasskeys.Add.Unsupported, passkeys(options = options(passkeysSupported = false)).add)
    }

    @Test
    fun whenPasskeysAreListedAndAddIsNotSupportedNothingIsOffered() {
        val rows = passkeys(passkey("a"), options = options(passkeysSupported = false))

        assertEquals(AccountPasskeys.Add.Hidden, rows.add)
        assertEquals(1, rows.rows.size)
        assertNull(rows.note)
    }

    @Test
    fun anUnreadListHasNoRowsNoAddAndNoNoteEvenWhileAnAddIsUnderWay() {
        PasskeyStep.entries.forEach { step ->
            val unread = passkeys(passkey("a"), unread = true, step = step, deviceIds = listOf("x"))

            assertEquals(AccountPasskeys(emptyList(), AccountPasskeys.Add.Unread, note = null), unread, "$step")
        }
    }

    @Test
    fun theNoteSaysWhatAddingIsDoingOrThatThereAreNone() {
        val one = passkey("a")

        assertEquals(AccountPasskeys.Note.Opening, passkeys(step = PasskeyStep.Opening).note)
        assertEquals(AccountPasskeys.Note.Saving, passkeys(step = PasskeyStep.Saving).note)
        assertEquals(AccountPasskeys.Note.Opening, passkeys(one, step = PasskeyStep.Opening).note)
        assertEquals(AccountPasskeys.Note.NoneYet, passkeys().note)
        assertNull(passkeys(one).note, "some are listed and nothing is under way")
    }

    @Test
    fun noNoteShowsWhereAddIsNotOffered() {
        val one = passkey("a")

        assertNull(passkeys(options = options(passkeysSupported = false)).note, "unsupported")
        assertNull(passkeys(one, deviceIds = listOf("a"), step = PasskeyStep.Saving).note, "hidden")
    }

    @Test
    fun datesAreTheDaysInTheZoneWithNoneForANeverUsedPasskey() {
        val row =
            passkeys(
                passkey(
                    "a",
                    createdAt = Instant.parse("2026-12-05T23:30:00Z"),
                    lastUsedAt = Instant.parse("2026-12-31T23:59:59Z"),
                ),
                zone = offset(1),
            ).rows.single()

        assertEquals(LocalDate(2026, 12, 6), row.addedOn)
        assertEquals(LocalDate(2027, 1, 1), row.lastUsedOn)
        assertNull(passkeys(passkey("b", lastUsedAt = null)).rows.single().lastUsedOn)
        assertNull(passkeys(passkey("c", createdAt = null)).rows.single().addedOn)
    }

    @Test
    fun theSameMomentIsOnDifferentDaysInDifferentZones() {
        val moment = Instant.parse("2026-12-05T23:30:00Z")
        val days =
            listOf(-12, 0, 1, 14).map { hours ->
                passkeys(passkey("a", createdAt = moment), zone = offset(hours)).rows.single().addedOn
            }

        assertEquals(
            listOf(LocalDate(2026, 12, 5), LocalDate(2026, 12, 5), LocalDate(2026, 12, 6), LocalDate(2026, 12, 6)),
            days,
        )
        assertEquals("Dec 5, 2026", days.first()?.formatShortDate())
        assertEquals("Dec 6, 2026", days.last()?.formatShortDate())
    }

    @Test
    fun aLocalMidnightIsThatDay() {
        val midnight = Instant.parse("2026-12-05T23:00:00Z")

        val day = passkeys(passkey("a", createdAt = midnight), zone = offset(1)).rows.single().addedOn

        assertEquals(LocalDate(2026, 12, 6), day)
    }
}
