// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The grid was also decoded with an independent decoder (Apple's CoreImage) for every version at its capacity; these
 * tests keep the structure from drifting.
 */
class QrCodeTest {
    @Test
    fun theSmallestVersionThatHoldsTheBytesIsUsed() {
        // Byte-mode capacity at error correction level M, from the standard.
        val capacities = mapOf(1 to 14, 2 to 26, 7 to 122, 8 to 152, 10 to 213, 40 to 2331)
        for ((version, capacity) in capacities) {
            assertEquals(version, QrCode.encode("a".repeat(capacity)).version, "$capacity bytes")
            if (version < MAX_VERSION) {
                assertEquals(version + 1, QrCode.encode("a".repeat(capacity + 1)).version, "${capacity + 1} bytes")
            }
        }
    }

    @Test
    fun textThatFitsNoVersionIsRefused() {
        assertFailsWith<IllegalArgumentException> { QrCode.encode("a".repeat(2332)) }
    }

    @Test
    fun encodeOrNullLeavesOutWhatDoesNotFit() {
        assertEquals(1, assertNotNull(QrCode.encodeOrNull("a")).version)
        assertNull(QrCode.encodeOrNull("a".repeat(MAX_BYTES + 1)))
        assertNull(QrCode.encodeOrNull("é".repeat(MAX_BYTES)), "twice the bytes")
    }

    @Test
    fun multiByteCharactersCountAsTheirUtf8Bytes() {
        // 8 characters, 16 bytes: needs version 2 (version 1 holds 14).
        assertEquals(2, QrCode.encode("é".repeat(8)).version)
    }

    @Test
    fun theGridHasTheFixedPatterns() {
        val code = QrCode.encode(OTPAUTH)
        assertEquals(code.version * 4 + 17, code.size)
        for ((cornerX, cornerY) in listOf(0 to 0, code.size - 7 to 0, 0 to code.size - 7)) {
            for (dy in 0 until 7) {
                for (dx in 0 until 7) {
                    val outerEdge = dx == 0 || dx == 6 || dy == 0 || dy == 6
                    val center = dx in 2..4 && dy in 2..4
                    assertEquals(outerEdge || center, code[cornerX + dx, cornerY + dy], "finder at $cornerX,$cornerY")
                }
            }
        }
        // Timing patterns alternate between the finders.
        for (index in 8 until code.size - 8) {
            assertEquals(index % 2 == 0, code[index, 6], "row timing $index")
            assertEquals(index % 2 == 0, code[6, index], "column timing $index")
        }
        assertTrue(code[8, code.size - 8], "the dark module")
    }

    @Test
    fun bothCopiesOfTheFormatInformationAgreeAndPassTheirCheck() {
        val code = QrCode.encode(OTPAUTH)
        val first =
            (0..5).map { code[8, it] } + code[8, 7] + code[8, 8] + code[7, 8] + (9..14).map { code[14 - it, 8] }
        val second = (0..7).map { code[code.size - 1 - it, 8] } + (8..14).map { code[8, code.size - 15 + it] }
        assertEquals(first, second)
        val bits = first.foldIndexed(0) { index, value, dark -> if (dark) value or (1 shl index) else value }
        val unmasked = bits xor FORMAT_MASK
        // Level M is 00, so the five data bits are the mask number; the remaining ten bits are their BCH check.
        val data = unmasked ushr FORMAT_CHECK_BITS
        var remainder = data
        repeat(FORMAT_CHECK_BITS) { remainder = (remainder shl 1) xor ((remainder ushr 9) * FORMAT_POLYNOMIAL) }
        assertEquals(remainder, unmasked and ((1 shl FORMAT_CHECK_BITS) - 1))
        assertTrue(data < MASK_COUNT, "level M with a mask from 0 to 7")
    }

    @Test
    fun theSameTextAlwaysMakesTheSameCode() {
        val first = QrCode.encode(OTPAUTH)
        val second = QrCode.encode(OTPAUTH)
        for (y in 0 until first.size) {
            for (x in 0 until first.size) assertEquals(first[x, y], second[x, y])
        }
    }

    @Test
    fun readingOutsideTheGridIsLight() {
        val code = QrCode.encode("a")
        assertFalse(code[-1, 0])
        assertFalse(code[0, code.size])
    }

    private companion object {
        const val OTPAUTH =
            "otpauth://totp/Braindance%3Aplayer%40example.com?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP" +
                "&issuer=Braindance&algorithm=SHA1&digits=6&period=30"
        const val MAX_VERSION = 40
        const val MAX_BYTES = 2331
        const val FORMAT_MASK = 0x5412
        const val FORMAT_CHECK_BITS = 10
        const val FORMAT_POLYNOMIAL = 0x537
        const val MASK_COUNT = 8
    }
}
