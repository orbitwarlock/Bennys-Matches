package com.apexsports.app.core

/**
 * Compact, zero-dependency ISO/IEC 18004 QR Code encoder (Byte mode, Error Correction Level M,
 * Versions 1..5 â€” supports up to 84 UTF-8 bytes, ideal for local URLs like
 * "http://192.168.1.42:8765/setup" or "http://10.0.0.46:8765/watch").
 */
object QrCodeEncoder {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val totalCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val numBlocks: Int,
        val alignmentCenters: IntArray
    )

    // ISO/IEC 18004 EC Level M specs (Versions 1..5)
    private val VERSION_SPECS = listOf(
        VersionSpec(1, 21, 26, 10, 1, intArrayOf()),
        VersionSpec(2, 25, 44, 16, 1, intArrayOf(6, 18)),
        VersionSpec(3, 29, 70, 26, 1, intArrayOf(6, 22)),
        VersionSpec(4, 33, 100, 18, 2, intArrayOf(6, 26)),
        VersionSpec(5, 37, 134, 24, 2, intArrayOf(6, 30))
    )

    // Precomputed GF(256) exp/log tables with primitive polynomial 0x11D
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    fun encode(text: String): Array<BooleanArray> {
        val dataBytes = text.toByteArray(Charsets.ISO_8859_1)
        val spec = VERSION_SPECS.firstOrNull { spec ->
            val dataCapacity = spec.totalCodewords - spec.ecCodewordsPerBlock * spec.numBlocks
            val headerBits = 4 + 8 // mode (0100) + byte count (8 bits for v1..v9)
            (headerBits + dataBytes.size * 8) <= dataCapacity * 8
        } ?: error("QR payload too long (${dataBytes.size} bytes, max 84)")

        val dataCapacity = spec.totalCodewords - spec.ecCodewordsPerBlock * spec.numBlocks
        val dataCodewords = buildDataCodewords(dataBytes, dataCapacity)
        val interleaved = interleaveWithEc(dataCodewords, spec)

        val size = spec.size
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        // 1. Finder patterns + separators
        placeFinderPattern(modules, isFunction, 0, 0)
        placeFinderPattern(modules, isFunction, size - 7, 0)
        placeFinderPattern(modules, isFunction, 0, size - 7)

        // 2. Timing patterns
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            setFunc(modules, isFunction, i, 6, dark)
            setFunc(modules, isFunction, 6, i, dark)
        }

        // 3. Alignment patterns
        val centers = spec.alignmentCenters
        for (cy in centers) {
            for (cx in centers) {
                if ((cx <= 8 && cy <= 8) || (cx <= 8 && cy >= size - 8) || (cx >= size - 8 && cy <= 8)) continue
                placeAlignmentPattern(modules, isFunction, cx, cy)
            }
        }

        // 4. Reserve format information areas + dark module
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in size - 8 until size) {
            isFunction[8][i] = true
            isFunction[i][8] = true
        }
        setFunc(modules, isFunction, 8, size - 8, true) // Dark module

        // 5. Place data bits in zig-zag order
        placeDataBits(modules, isFunction, interleaved)

        // 6. Pick best mask (0..7) by penalty score
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0..7) {
            val trial = Array(size) { r -> modules[r].clone() }
            applyMask(trial, isFunction, mask)
            writeFormatInfo(trial, mask) // EC Level M = 00
            val p = computePenalty(trial)
            if (p < bestPenalty) {
                bestPenalty = p
                bestMask = mask
            }
        }
        applyMask(modules, isFunction, bestMask)
        writeFormatInfo(modules, bestMask)
        return modules
    }

    private fun buildDataCodewords(data: ByteArray, capacity: Int): ByteArray {
        val bits = ArrayList<Int>(capacity * 8)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        appendBits(0b0100, 4) // Byte mode
        appendBits(data.size, 8)
        for (b in data) appendBits(b.toInt() and 0xFF, 8)
        val remaining = capacity * 8 - bits.size
        appendBits(0, minOf(4, remaining))
        while (bits.size % 8 != 0) bits.add(0)

        val out = ByteArray(capacity)
        var idx = 0
        var pos = 0
        while (pos < bits.size) {
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[pos + b]
            out[idx++] = v.toByte()
            pos += 8
        }
        val pad = byteArrayOf(0xEC.toByte(), 0x11.toByte())
        var pIdx = 0
        while (idx < capacity) {
            out[idx++] = pad[pIdx and 1]
            pIdx++
        }
        return out
    }

    private fun interleaveWithEc(data: ByteArray, spec: VersionSpec): ByteArray {
        val blockCount = spec.numBlocks
        val blockLen = data.size / blockCount
        val dataBlocks = Array(blockCount) { b -> data.copyOfRange(b * blockLen, (b + 1) * blockLen) }
        val gen = rsGeneratorPoly(spec.ecCodewordsPerBlock)
        val ecBlocks = Array(blockCount) { b -> rsComputeRemainder(dataBlocks[b], gen) }

        val result = ByteArray(spec.totalCodewords)
        var r = 0
        for (i in 0 until blockLen) {
            for (b in 0 until blockCount) result[r++] = dataBlocks[b][i]
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (b in 0 until blockCount) result[r++] = ecBlocks[b][i]
        }
        return result
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeRemainder(data: ByteArray, gen: IntArray): ByteArray {
        val ecLen = gen.size - 1
        val rem = IntArray(ecLen)
        for (byte in data) {
            val factor = (byte.toInt() and 0xFF) xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            for (i in 0 until ecLen) {
                rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return ByteArray(ecLen) { rem[it].toByte() }
    }

    private fun setFunc(m: Array<BooleanArray>, f: Array<BooleanArray>, x: Int, y: Int, dark: Boolean) {
        m[y][x] = dark
        f[y][x] = true
    }

    private fun placeFinderPattern(m: Array<BooleanArray>, f: Array<BooleanArray>, left: Int, top: Int) {
        val size = m.size
        for (dy in -1..7) {
            for (dx in -1..7) {
                val x = left + dx
                val y = top + dy
                if (x !in 0 until size || y !in 0 until size) continue
                val inOuter = dx in 0..6 && dy in 0..6
                val dark = inOuter && (dx == 0 || dx == 6 || dy == 0 || dy == 6 || (dx in 2..4 && dy in 2..4))
                setFunc(m, f, x, y, dark)
            }
        }
    }

    private fun placeAlignmentPattern(m: Array<BooleanArray>, f: Array<BooleanArray>, cx: Int, cy: Int) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dark = dx == -2 || dx == 2 || dy == -2 || dy == 2 || (dx == 0 && dy == 0)
                setFunc(m, f, cx + dx, cy + dy, dark)
            }
        }
    }

    private fun placeDataBits(m: Array<BooleanArray>, f: Array<BooleanArray>, data: ByteArray) {
        val size = m.size
        var bitIdx = 0
        val totalBits = data.size * 8
        var up = true
        var col = size - 1
        while (col >= 1) {
            if (col == 6) col-- // Skip vertical timing column
            for (step in 0 until size) {
                val y = if (up) size - 1 - step else step
                for (dx in 0..1) {
                    val x = col - dx
                    if (!f[y][x]) {
                        val dark = if (bitIdx < totalBits) {
                            ((data[bitIdx ushr 3].toInt() ushr (7 - (bitIdx and 7))) and 1) != 0
                        } else false
                        m[y][x] = dark
                        bitIdx++
                    }
                }
            }
            up = !up
            col -= 2
        }
    }

    private fun applyMask(m: Array<BooleanArray>, f: Array<BooleanArray>, mask: Int) {
        val size = m.size
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (f[y][x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> ((y / 2) + (x / 3)) % 2 == 0
                    5 -> (x * y) % 2 + (x * y) % 3 == 0
                    6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
                    else -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
                }
                if (invert) m[y][x] = !m[y][x]
            }
        }
    }

    private fun writeFormatInfo(m: Array<BooleanArray>, mask: Int) {
        val size = m.size
        // EC Level M = 00
        val data = (0b00 shl 3) or mask
        var rem = data shl 10
        for (i in 4 downTo 0) {
            if ((rem and (1 shl (i + 10))) != 0) rem = rem xor (0x537 shl i)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        // Copy 1: top-left around finder
        for (i in 0..5) m[8][i] = getBit(bits, 14 - i)
        m[8][7] = getBit(bits, 8)
        m[8][8] = getBit(bits, 7)
        m[7][8] = getBit(bits, 6)
        for (i in 9..14) m[14 - i][8] = getBit(bits, 14 - i)

        // Copy 2: bottom-left & top-right
        for (i in 0..6) m[size - 1 - i][8] = getBit(bits, 14 - i)
        for (i in 7..14) m[8][size - 15 + i] = getBit(bits, 14 - i)
    }

    private fun getBit(v: Int, index: Int): Boolean = ((v ushr index) and 1) != 0

    private fun computePenalty(m: Array<BooleanArray>): Int {
        val size = m.size
        var score = 0
        // Adjacent modules in row/col (N1)
        for (y in 0 until size) {
            var run = 1
            for (x in 1 until size) {
                if (m[y][x] == m[y][x - 1]) {
                    run++
                    if (run == 5) score += 3 else if (run > 5) score++
                } else run = 1
            }
        }
        for (x in 0 until size) {
            var run = 1
            for (y in 1 until size) {
                if (m[y][x] == m[y - 1][x]) {
                    run++
                    if (run == 5) score += 3 else if (run > 5) score++
                } else run = 1
            }
        }
        // 2x2 blocks (N2)
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = m[y][x]
                if (m[y][x + 1] == c && m[y + 1][x] == c && m[y + 1][x + 1] == c) score += 3
            }
        }
        return score
    }
}
