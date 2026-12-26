// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import kotlin.math.abs
import kotlin.math.max

/**
 * A QR Code (ISO/IEC 18004) for [text] in byte mode at error correction level M, the smallest version that holds it.
 * Used for the authenticator app's `otpauth://` link. Version, size, and the module grid are fixed once built.
 *
 * Throws [IllegalArgumentException] when [text] does not fit version 40.
 */
class QrCode private constructor(
    val version: Int,
    private val modules: BooleanArray,
) {
    /** Modules per side, without the quiet zone. */
    val size: Int = version * MODULES_PER_VERSION_STEP + BASE_SIZE

    /** Whether the module at column [x], row [y] is dark; false outside the grid. */
    operator fun get(
        x: Int,
        y: Int,
    ): Boolean = x in 0 until size && y in 0 until size && modules[y * size + x]

    companion object {
        /** [encode], or null when [text] does not fit any version, so a caller can leave the code out. */
        fun encodeOrNull(text: String): QrCode? =
            try {
                encode(text)
            } catch (
                @Suppress("SwallowedException") error: IllegalArgumentException,
            ) {
                null
            }

        fun encode(text: String): QrCode {
            val data = text.encodeToByteArray()
            val version = smallestVersion(data.size)
            val codewords = interleaveWithErrorCorrection(dataCodewords(data, version), version)
            return QrBuilder(version, codewords).build()
        }

        private fun smallestVersion(byteCount: Int): Int {
            for (version in MIN_VERSION..MAX_VERSION) {
                val capacityBits = dataCodewordCount(version) * BITS_PER_BYTE
                if (MODE_BITS + countBits(version) + byteCount * BITS_PER_BYTE <= capacityBits) return version
            }
            throw IllegalArgumentException("Text is too long for a QR code")
        }

        private fun countBits(version: Int) =
            if (version <=
                LAST_SMALL_COUNT_VERSION
            ) {
                COUNT_BITS_SMALL
            } else {
                COUNT_BITS_LARGE
            }

        private fun dataCodewords(
            data: ByteArray,
            version: Int,
        ): ByteArray {
            val bits = BitBuffer()
            bits.append(BYTE_MODE, MODE_BITS)
            bits.append(data.size, countBits(version))
            data.forEach { bits.append(it.toInt() and BYTE_MASK, BITS_PER_BYTE) }
            val capacityBits = dataCodewordCount(version) * BITS_PER_BYTE
            bits.append(0, minOf(MODE_BITS, capacityBits - bits.length))
            bits.append(0, (BITS_PER_BYTE - bits.length % BITS_PER_BYTE) % BITS_PER_BYTE)
            var pad = PAD_FIRST
            while (bits.length < capacityBits) {
                bits.append(pad, BITS_PER_BYTE)
                pad = if (pad == PAD_FIRST) PAD_SECOND else PAD_FIRST
            }
            return bits.toBytes()
        }

        /** Splits the data into the version's blocks, adds each block's Reed-Solomon code, and interleaves them. */
        private fun interleaveWithErrorCorrection(
            data: ByteArray,
            version: Int,
        ): ByteArray {
            val blockCount = BLOCKS[version]
            val eccLength = ECC_PER_BLOCK[version]
            val rawCodewords = rawModuleCount(version) / BITS_PER_BYTE
            val shortBlocks = blockCount - rawCodewords % blockCount
            val shortBlockLength = rawCodewords / blockCount
            val divisor = reedSolomonDivisor(eccLength)
            var offset = 0
            val blocks =
                List(blockCount) { index ->
                    val dataLength = shortBlockLength - eccLength + if (index < shortBlocks) 0 else 1
                    val block = data.copyOfRange(offset, offset + dataLength)
                    offset += dataLength
                    val ecc = reedSolomonRemainder(block, divisor)
                    // Short blocks get a placeholder so every block has the same length for interleaving.
                    (if (index < shortBlocks) block + 0 else block) + ecc
                }
            val result = ByteArray(rawCodewords)
            var next = 0
            for (column in blocks[0].indices) {
                for ((index, block) in blocks.withIndex()) {
                    if (column != shortBlockLength - eccLength || index >= shortBlocks) result[next++] = block[column]
                }
            }
            return result
        }

        private fun dataCodewordCount(version: Int) =
            rawModuleCount(version) / BITS_PER_BYTE - ECC_PER_BLOCK[version] * BLOCKS[version]

        /** Modules that carry data or error correction: everything but finder, timing, alignment, and format areas. */
        private fun rawModuleCount(version: Int): Int {
            var result = (BASE_AREA_STEP * version + BASE_AREA_OFFSET) * version + BASE_AREA_CONSTANT
            if (version >= 2) {
                val alignment = version / ALIGNMENT_STEP + 2
                result -= (ALIGNMENT_AREA * alignment - ALIGNMENT_AREA_OFFSET) * alignment - ALIGNMENT_AREA_CONSTANT
                if (version >= VERSION_INFO_FROM) result -= VERSION_INFO_MODULES
            }
            return result
        }

        private fun reedSolomonDivisor(degree: Int): ByteArray {
            val result = ByteArray(degree)
            result[degree - 1] = 1
            var root = 1
            repeat(degree) {
                for (index in result.indices) {
                    result[index] = multiply(result[index].toInt() and BYTE_MASK, root).toByte()
                    if (index + 1 < result.size) {
                        result[index] = (result[index].toInt() xor result[index + 1].toInt()).toByte()
                    }
                }
                root = multiply(root, 2)
            }
            return result
        }

        private fun reedSolomonRemainder(
            data: ByteArray,
            divisor: ByteArray,
        ): ByteArray {
            val result = ByteArray(divisor.size)
            for (byte in data) {
                val factor = (byte.toInt() xor result[0].toInt()) and BYTE_MASK
                result.copyInto(result, 0, 1)
                result[result.lastIndex] = 0
                for (index in result.indices) {
                    result[index] =
                        (result[index].toInt() xor multiply(divisor[index].toInt() and BYTE_MASK, factor)).toByte()
                }
            }
            return result
        }

        /** Multiplication in GF(2^8) with the QR polynomial x^8 + x^4 + x^3 + x^2 + 1. */
        private fun multiply(
            x: Int,
            y: Int,
        ): Int {
            var product = 0
            for (bit in BITS_PER_BYTE - 1 downTo 0) {
                product = (product shl 1) xor ((product ushr (BITS_PER_BYTE - 1)) * GF_POLYNOMIAL)
                product = product xor (((y ushr bit) and 1) * x)
            }
            return product
        }

        private const val MIN_VERSION = 1
        private const val MAX_VERSION = 40
        private const val BASE_SIZE = 17
        private const val MODULES_PER_VERSION_STEP = 4
        private const val BITS_PER_BYTE = 8
        private const val BYTE_MASK = 0xFF
        private const val BYTE_MODE = 0b0100
        private const val MODE_BITS = 4
        private const val COUNT_BITS_SMALL = 8
        private const val COUNT_BITS_LARGE = 16
        private const val LAST_SMALL_COUNT_VERSION = 9
        private const val PAD_FIRST = 0xEC
        private const val PAD_SECOND = 0x11
        private const val GF_POLYNOMIAL = 0x11D
        private const val BASE_AREA_STEP = 16
        private const val BASE_AREA_OFFSET = 128
        private const val BASE_AREA_CONSTANT = 64
        private const val ALIGNMENT_STEP = 7
        private const val ALIGNMENT_AREA = 25
        private const val ALIGNMENT_AREA_OFFSET = 10
        private const val ALIGNMENT_AREA_CONSTANT = 55
        private const val VERSION_INFO_FROM = 7
        private const val VERSION_INFO_MODULES = 36

        // Level M, indexed by version (index 0 is unused): error correction codewords per block and block count.
        private val ECC_PER_BLOCK =
            intArrayOf(
                -1,
                10,
                16,
                26,
                18,
                24,
                16,
                18,
                22,
                22,
                26,
                30,
                22,
                22,
                24,
                24,
                28,
                28,
                26,
                26,
                26,
                26,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
                28,
            )
        private val BLOCKS =
            intArrayOf(
                -1,
                1,
                1,
                1,
                2,
                2,
                4,
                4,
                4,
                5,
                5,
                5,
                8,
                9,
                9,
                10,
                10,
                11,
                13,
                14,
                16,
                17,
                17,
                18,
                20,
                21,
                23,
                25,
                26,
                28,
                29,
                31,
                33,
                35,
                37,
                38,
                40,
                43,
                45,
                47,
                49,
            )
    }

    private class BitBuffer {
        private val bits = mutableListOf<Boolean>()
        val length: Int get() = bits.size

        fun append(
            value: Int,
            count: Int,
        ) {
            for (bit in count - 1 downTo 0) bits += ((value ushr bit) and 1) == 1
        }

        fun toBytes(): ByteArray =
            ByteArray(bits.size / BITS_PER_BYTE) { index ->
                var byte = 0
                for (bit in 0 until BITS_PER_BYTE) {
                    byte =
                        (byte shl 1) or if (bits[index * BITS_PER_BYTE + bit]) 1 else 0
                }
                byte.toByte()
            }
    }

    /** Draws the function patterns, places [codewords], and keeps the mask with the lowest penalty. */
    private class QrBuilder(
        private val version: Int,
        private val codewords: ByteArray,
    ) {
        private val size = version * MODULES_PER_VERSION_STEP + BASE_SIZE
        private val modules = BooleanArray(size * size)
        private val isFunction = BooleanArray(size * size)

        fun build(): QrCode {
            drawFunctionPatterns()
            placeCodewords()
            var bestMask = 0
            var bestPenalty = Int.MAX_VALUE
            for (mask in 0 until MASK_COUNT) {
                applyMask(mask)
                drawFormatBits(mask)
                val penalty = penalty()
                if (penalty < bestPenalty) {
                    bestMask = mask
                    bestPenalty = penalty
                }
                applyMask(mask)
            }
            applyMask(bestMask)
            drawFormatBits(bestMask)
            return QrCode(version, modules)
        }

        private fun set(
            x: Int,
            y: Int,
            dark: Boolean,
        ) {
            modules[y * size + x] = dark
            isFunction[y * size + x] = true
        }

        private fun dark(
            x: Int,
            y: Int,
        ) = modules[y * size + x]

        private fun drawFunctionPatterns() {
            for (index in 0 until size) {
                set(TIMING, index, index % 2 == 0)
                set(index, TIMING, index % 2 == 0)
            }
            drawFinder(FINDER_CENTER, FINDER_CENTER)
            drawFinder(size - FINDER_CENTER - 1, FINDER_CENTER)
            drawFinder(FINDER_CENTER, size - FINDER_CENTER - 1)
            val positions = alignmentPositions()
            for (row in positions.indices) {
                for (column in positions.indices) {
                    val atFinder =
                        (row == 0 && column == 0) ||
                            (row == 0 && column == positions.lastIndex) ||
                            (row == positions.lastIndex && column == 0)
                    if (!atFinder) drawAlignment(positions[column], positions[row])
                }
            }
            drawFormatBits(0)
            drawVersionBits()
        }

        private fun drawFinder(
            centerX: Int,
            centerY: Int,
        ) {
            for (dy in -FINDER_REACH..FINDER_REACH) {
                for (dx in -FINDER_REACH..FINDER_REACH) {
                    val x = centerX + dx
                    val y = centerY + dy
                    if (x !in 0 until size || y !in 0 until size) continue
                    val distance = max(abs(dx), abs(dy))
                    set(x, y, distance != FINDER_LIGHT_RING && distance != FINDER_REACH)
                }
            }
        }

        private fun drawAlignment(
            centerX: Int,
            centerY: Int,
        ) {
            for (dy in -ALIGNMENT_REACH..ALIGNMENT_REACH) {
                for (dx in -ALIGNMENT_REACH..ALIGNMENT_REACH) {
                    set(centerX + dx, centerY + dy, max(abs(dx), abs(dy)) != 1)
                }
            }
        }

        private fun alignmentPositions(): List<Int> {
            if (version == 1) return emptyList()
            val count = version / ALIGNMENT_STEP_COUNT + 2
            val step =
                if (version == SPECIAL_STEP_VERSION) {
                    SPECIAL_STEP
                } else {
                    (version * MODULES_PER_VERSION_STEP + count * 2 + 1) / (count * 2 - 2) * 2
                }
            val result = mutableListOf(TIMING)
            var position = size - ALIGNMENT_EDGE
            while (result.size < count) {
                result.add(1, position)
                position -= step
            }
            return result
        }

        /** Error correction level M is `00`; both copies of the 15 format bits sit around the finder patterns. */
        private fun drawFormatBits(mask: Int) {
            var remainder = mask
            repeat(FORMAT_CHECK_BITS) {
                remainder = (remainder shl 1) xor ((remainder ushr (FORMAT_CHECK_BITS - 1)) * FORMAT_POLYNOMIAL)
            }
            val bits = ((mask shl FORMAT_CHECK_BITS) or remainder) xor FORMAT_MASK
            FORMAT_FIRST_COPY.forEachIndexed { index, (x, y) -> set(x, y, bit(bits, index)) }
            for (index in 0 until FORMAT_SPLIT) set(size - 1 - index, FORMAT_LINE, bit(bits, index))
            for (index in FORMAT_SPLIT until FORMAT_BITS) set(FORMAT_LINE, size - FORMAT_BITS + index, bit(bits, index))
            // The one module that is always dark.
            set(FORMAT_LINE, size - FORMAT_LINE, true)
        }

        private fun drawVersionBits() {
            if (version < VERSION_INFO_FROM_VERSION) return
            var remainder = version
            repeat(VERSION_CHECK_BITS) {
                remainder = (remainder shl 1) xor ((remainder ushr (VERSION_CHECK_BITS - 1)) * VERSION_POLYNOMIAL)
            }
            val bits = (version shl VERSION_CHECK_BITS) or remainder
            for (i in 0 until VERSION_BITS) {
                val a = size - VERSION_BLOCK_OFFSET + i % VERSION_BLOCK_WIDTH
                val b = i / VERSION_BLOCK_WIDTH
                set(a, b, bit(bits, i))
                set(b, a, bit(bits, i))
            }
        }

        private fun bit(
            value: Int,
            index: Int,
        ) = ((value ushr index) and 1) != 0

        /** Fills the free modules in the standard zigzag: two columns at a time from the right, skipping column 6. */
        private fun placeCodewords() {
            var next = 0
            var right = size - 1
            while (right >= 1) {
                if (right == TIMING) right = TIMING - 1
                for (vertical in 0 until size) {
                    for (offset in 0..1) {
                        val x = right - offset
                        val upward = ((right + 1) and 2) == 0
                        val y = if (upward) size - 1 - vertical else vertical
                        if (!isFunction[y * size + x] && next < codewords.size * BITS_PER_BYTE) {
                            modules[y * size + x] =
                                bit(codewords[next / BITS_PER_BYTE].toInt(), BITS_PER_BYTE - 1 - next % BITS_PER_BYTE)
                            next++
                        }
                    }
                }
                right -= 2
            }
        }

        private fun applyMask(mask: Int) {
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val invert = MASKS[mask](x, y)
                    if (invert && !isFunction[y * size + x]) modules[y * size + x] = !modules[y * size + x]
                }
            }
        }

        /** The standard's four penalty rules: long runs, 2x2 blocks, finder-like runs, and dark/light balance. */
        private fun penalty(): Int {
            var result = 0
            for (line in 0 until size) {
                result += runPenalty { index -> dark(index, line) }
                result += runPenalty { index -> dark(line, index) }
                result += finderLikePenalty { index -> dark(index, line) }
                result += finderLikePenalty { index -> dark(line, index) }
            }
            for (y in 0 until size - 1) {
                for (x in 0 until size - 1) {
                    val color = dark(x, y)
                    if (color == dark(x + 1, y) && color == dark(x, y + 1) && color == dark(x + 1, y + 1)) {
                        result += PENALTY_BLOCK
                    }
                }
            }
            val total = size * size
            val darkCount = modules.count { it }
            val deviation =
                (abs(darkCount * BALANCE_DARK_WEIGHT - total * BALANCE_TOTAL_WEIGHT) + total - 1) / total - 1
            return result + deviation * PENALTY_BALANCE
        }

        private fun runPenalty(darkAt: (Int) -> Boolean): Int {
            var result = 0
            var length = 1
            for (index in 1 until size) {
                if (darkAt(index) == darkAt(index - 1)) {
                    length++
                    if (length == RUN_MIN) {
                        result += PENALTY_RUN
                    } else if (length > RUN_MIN) {
                        result++
                    }
                } else {
                    length = 1
                }
            }
            return result
        }

        /** A 1:1:3:1:1 dark-light run with four light modules on one side looks like a finder pattern to a scanner. */
        private fun finderLikePenalty(darkAt: (Int) -> Boolean): Int {
            var result = 0
            for (start in 0..size - FINDER_LIKE.size) {
                val matches = FINDER_LIKE.indices.all { darkAt(start + it) == FINDER_LIKE[it] }
                val reversed = FINDER_LIKE.indices.all { darkAt(start + it) == FINDER_LIKE[FINDER_LIKE.lastIndex - it] }
                if (matches || reversed) result += PENALTY_FINDER
            }
            return result
        }

        private companion object {
            const val MASK_COUNT = 8
            const val TIMING = 6
            const val FINDER_CENTER = 3
            const val FINDER_REACH = 4
            const val FINDER_LIGHT_RING = 2
            const val ALIGNMENT_REACH = 2
            const val ALIGNMENT_STEP_COUNT = 7
            const val ALIGNMENT_EDGE = 7
            const val SPECIAL_STEP_VERSION = 32
            const val SPECIAL_STEP = 26
            const val FORMAT_BITS = 15
            const val FORMAT_CHECK_BITS = 10
            const val FORMAT_POLYNOMIAL = 0x537
            const val FORMAT_MASK = 0x5412
            const val VERSION_INFO_FROM_VERSION = 7
            const val VERSION_CHECK_BITS = 12
            const val VERSION_POLYNOMIAL = 0x1F25
            const val VERSION_BITS = 18
            const val VERSION_BLOCK_OFFSET = 11
            const val VERSION_BLOCK_WIDTH = 3
            const val FORMAT_LINE = 8
            const val FORMAT_SPLIT = 8
            const val BALANCE_DARK_WEIGHT = 20
            const val BALANCE_TOTAL_WEIGHT = 10
            const val PENALTY_RUN = 3
            const val PENALTY_BLOCK = 3
            const val PENALTY_FINDER = 40
            const val PENALTY_BALANCE = 10
            const val RUN_MIN = 5

            /** Where the first copy of the format bits goes, in bit order: down column 8, then along row 8. */
            val FORMAT_FIRST_COPY: List<Pair<Int, Int>> =
                (0..5).map { 8 to it } + (8 to 7) + (8 to 8) + (7 to 8) + (9..14).map { 14 - it to 8 }

            /** The eight data masks of the standard: a module flips where the rule holds at its column and row. */
            val MASKS: List<(Int, Int) -> Boolean> =
                listOf(
                    { x, y -> (x + y) % 2 == 0 },
                    { _, y -> y % 2 == 0 },
                    { x, _ -> x % 3 == 0 },
                    { x, y -> (x + y) % 3 == 0 },
                    { x, y -> (x / 3 + y / 2) % 2 == 0 },
                    { x, y -> x * y % 2 + x * y % 3 == 0 },
                    { x, y -> (x * y % 2 + x * y % 3) % 2 == 0 },
                    { x, y -> ((x + y) % 2 + x * y % 3) % 2 == 0 },
                )

            /** Light, light, light, light, then dark-light-dark-dark-dark-light-dark. */
            val FINDER_LIKE =
                listOf(false, false, false, false, true, false, true, true, true, false, true)
        }
    }
}
