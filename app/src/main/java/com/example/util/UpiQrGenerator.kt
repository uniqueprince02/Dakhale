package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin, zero-dependency QR Code generator (ISO/IEC 18004, Byte mode, ECC Level M)
 * supporting Versions 1–8 (up to 152 UTF-8 bytes) for local offline UPI QR rendering.
 */
object UpiQrGenerator {

    private class VersionSpec(
        val ecPerBlock: Int,
        val g1Count: Int,
        val g1Len: Int,
        val g2Count: Int,
        val g2Len: Int,
        val alignment: IntArray
    )

    private val VERSION_TABLE_M = mapOf(
        1 to VersionSpec(10, 1, 16, 0, 0, intArrayOf()),
        2 to VersionSpec(16, 1, 28, 0, 0, intArrayOf(6, 18)),
        3 to VersionSpec(26, 1, 44, 0, 0, intArrayOf(6, 22)),
        4 to VersionSpec(18, 2, 32, 0, 0, intArrayOf(6, 26)),
        5 to VersionSpec(24, 2, 43, 0, 0, intArrayOf(6, 30)),
        6 to VersionSpec(16, 4, 27, 0, 0, intArrayOf(6, 34)),
        7 to VersionSpec(18, 4, 31, 0, 0, intArrayOf(6, 22, 38)),
        8 to VersionSpec(22, 2, 38, 2, 39, intArrayOf(6, 24, 42))
    )

    private val EXP = IntArray(512)
    private val LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            EXP[i] = x
            LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11d
        }
        for (j in 255 until 512) {
            EXP[j] = EXP[j - 255]
        }
    }

    /**
     * Builds a UPI URI using an unencoded '@' in `pa=` and omitting `tn=`
     * for maximum compatibility with personal (non-merchant) VPAs.
     */
    fun buildUpiUri(
        upiId: String = SupportConstants.SUPPORT_UPI_ID,
        payeeName: String = SupportConstants.SUPPORT_UPI_NAME,
        amount: Double? = null,
        includeAmount: Boolean = false
    ): String {
        val encodedName = URLEncoder.encode(payeeName, "UTF-8").replace("+", "%20")
        val params = mutableListOf(
            "pa=$upiId",
            "pn=$encodedName",
            "cu=INR"
        )
        if (includeAmount && amount != null && amount > 0.0) {
            params.add("am=" + String.format(Locale.US, "%.2f", amount))
        }
        return "upi://pay?" + params.joinToString("&")
    }

    fun generateBitmap(
        content: String,
        sizePx: Int = 520,
        quietZone: Int = 4,
        foregroundColor: Int = 0xFF1E1815.toInt(),
        backgroundColor: Int = 0xFFFFFFFF.toInt()
    ): Bitmap {
        val matrix = encode(content)
        val count = matrix.size
        val totalModules = count + quietZone * 2
        val scale = sizePx.toFloat() / totalModules

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply { isAntiAlias = false }
        paint.color = backgroundColor
        canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), paint)
        paint.color = foregroundColor

        for (r in 0 until count) {
            for (c in 0 until count) {
                if (matrix[r][c] == 1) {
                    val left = floor((c + quietZone) * scale)
                    val top = floor((r + quietZone) * scale)
                    val right = floor((c + quietZone + 1) * scale)
                    val bottom = floor((r + quietZone + 1) * scale)
                    canvas.drawRect(left, top, right, bottom, paint)
                }
            }
        }
        return bitmap
    }

    fun encode(text: String): Array<IntArray> {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        val version = pickVersion(bytes.size)
        val size = version * 4 + 17
        val spec = VERSION_TABLE_M.getValue(version)
        val codewords = buildCodewords(bytes, spec)

        val bits = IntArray(codewords.size * 8)
        var bi = 0
        for (cw in codewords) {
            for (shift in 7 downTo 0) {
                bits[bi++] = (cw shr shift) and 1
            }
        }

        var bestMatrix: Array<IntArray>? = null
        var bestScore = Int.MAX_VALUE
        for (mask in 0 until 8) {
            val candidate = buildWithMask(size, version, spec.alignment, bits, mask)
            val score = penaltyScore(candidate)
            if (score < bestScore) {
                bestScore = score
                bestMatrix = candidate
            }
        }
        return bestMatrix!!
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return EXP[LOG[a] + LOG[b]]
    }

    private fun polyMul(p: IntArray, q: IntArray): IntArray {
        val r = IntArray(p.size + q.size - 1)
        for (i in p.indices) {
            for (j in q.indices) {
                r[i + j] = r[i + j] xor gfMul(p[i], q[j])
            }
        }
        return r
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            poly = polyMul(poly, intArrayOf(1, EXP[i]))
        }
        return poly
    }

    private fun rsRemainder(data: IntArray, ecCount: Int): IntArray {
        val gen = rsGeneratorPoly(ecCount)
        val res = IntArray(data.size + ecCount)
        System.arraycopy(data, 0, res, 0, data.size)
        for (j in data.indices) {
            val factor = res[j]
            if (factor != 0) {
                for (k in gen.indices) {
                    res[j + k] = res[j + k] xor gfMul(gen[k], factor)
                }
            }
        }
        return res.copyOfRange(data.size, res.size)
    }

    private fun pickVersion(byteLen: Int): Int {
        for (v in 1..8) {
            val spec = VERSION_TABLE_M.getValue(v)
            val totalDataCw = spec.g1Count * spec.g1Len + spec.g2Count * spec.g2Len
            if (byteLen <= totalDataCw - 2) return v
        }
        throw IllegalArgumentException("QR payload too long for versions 1–8 ($byteLen bytes)")
    }

    private fun buildCodewords(bytes: ByteArray, spec: VersionSpec): IntArray {
        val totalDataCw = spec.g1Count * spec.g1Len + spec.g2Count * spec.g2Len
        val bits = ArrayList<Int>(totalDataCw * 8)

        fun pushBits(value: Int, length: Int) {
            for (i in length - 1 downTo 0) bits.add((value shr i) and 1)
        }

        // Byte mode (0100) + 8-bit length (valid for versions 1..9)
        pushBits(0x4, 4)
        pushBits(bytes.size, 8)
        for (b in bytes) pushBits(b.toInt() and 0xFF, 8)

        val maxBits = totalDataCw * 8
        val term = min(4, maxBits - bits.size)
        repeat(term) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)

        val data = ArrayList<Int>(totalDataCw)
        var idx = 0
        while (idx < bits.size) {
            var byte = 0
            for (k in 0 until 8) byte = (byte shl 1) or bits[idx + k]
            data.add(byte)
            idx += 8
        }
        val pad = intArrayOf(0xec, 0x11)
        var pi = 0
        while (data.size < totalDataCw) {
            data.add(pad[pi++ % 2])
        }

        val dataBlocks = ArrayList<IntArray>()
        val ecBlocks = ArrayList<IntArray>()
        var offset = 0
        repeat(spec.g1Count) {
            val blk = IntArray(spec.g1Len) { data[offset + it] }
            offset += spec.g1Len
            dataBlocks.add(blk)
            ecBlocks.add(rsRemainder(blk, spec.ecPerBlock))
        }
        repeat(spec.g2Count) {
            val blk = IntArray(spec.g2Len) { data[offset + it] }
            offset += spec.g2Len
            dataBlocks.add(blk)
            ecBlocks.add(rsRemainder(blk, spec.ecPerBlock))
        }

        val result = ArrayList<Int>(totalDataCw + spec.ecPerBlock * dataBlocks.size)
        val maxDataLen = max(spec.g1Len, spec.g2Len)
        for (di in 0 until maxDataLen) {
            for (blk in dataBlocks) {
                if (di < blk.size) result.add(blk[di])
            }
        }
        for (ei in 0 until spec.ecPerBlock) {
            for (blk in ecBlocks) {
                result.add(blk[ei])
            }
        }
        return result.toIntArray()
    }

    private fun buildWithMask(
        size: Int,
        version: Int,
        align: IntArray,
        bits: IntArray,
        mask: Int
    ): Array<IntArray> {
        val m = Array(size) { IntArray(size) }
        val res = Array(size) { BooleanArray(size) }

        fun setModule(r: Int, c: Int, dark: Boolean, reserve: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                m[r][c] = if (dark) 1 else 0
                if (reserve) res[r][c] = true
            }
        }

        fun drawFinder(r0: Int, c0: Int) {
            for (r in -1..7) {
                for (c in -1..7) {
                    val inOuter = r in 0..6 && c in 0..6
                    val dark = inOuter && (r == 0 || r == 6 || c == 0 || c == 6 || (r in 2..4 && c in 2..4))
                    setModule(r0 + r, c0 + c, dark, true)
                }
            }
        }

        fun drawAlignment(cr: Int, cc: Int) {
            for (r in -2..2) {
                for (c in -2..2) {
                    val dark = abs(r) == 2 || abs(c) == 2 || (r == 0 && c == 0)
                    setModule(cr + r, cc + c, dark, true)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        for (cr in align) {
            for (cc in align) {
                if ((cr <= 8 && cc <= 8) || (cr <= 8 && cc >= size - 8) || (cr >= size - 8 && cc <= 8)) continue
                drawAlignment(cr, cc)
            }
        }

        for (t in 8 until size - 8) {
            if (!res[6][t]) setModule(6, t, t % 2 == 0, true)
            if (!res[t][6]) setModule(t, 6, t % 2 == 0, true)
        }

        setModule(size - 8, 8, true, true)

        for (f in 0..8) {
            res[8][f] = true
            res[f][8] = true
        }
        for (f2 in 0..7) {
            res[size - 1 - f2][8] = true
            res[8][size - 8 + f2] = true
        }
        if (version >= 7) {
            for (vi in 0 until 6) {
                for (vj in 0 until 3) {
                    res[vi][size - 11 + vj] = true
                    res[size - 11 + vj][vi] = true
                }
            }
        }

        var bitIdx = 0
        var up = true
        var col = size - 1
        while (col >= 1) {
            if (col == 6) col--
            for (step in 0 until size) {
                val row = if (up) size - 1 - step else step
                for (dc in 0..1) {
                    val cc = col - dc
                    if (!res[row][cc]) {
                        var bit = if (bitIdx < bits.size) bits[bitIdx++] else 0
                        if (maskFn(mask, row, cc)) bit = bit xor 1
                        m[row][cc] = bit
                    }
                }
            }
            up = !up
            col -= 2
        }

        // Format info (ECC Level M = 00)
        val fData = (0x0 shl 3) or mask
        var rem = fData shl 10
        val gen = 0x537
        for (i in 14 downTo 10) {
            if ((rem shr i) and 1 == 1) rem = rem xor (gen shl (i - 10))
        }
        val fBits = ((fData shl 10) or rem) xor 0x5412
        for (k in 0..5) setModule(8, k, ((fBits shr (14 - k)) and 1) == 1, true)
        setModule(8, 7, ((fBits shr 8) and 1) == 1, true)
        setModule(8, 8, ((fBits shr 7) and 1) == 1, true)
        setModule(7, 8, ((fBits shr 6) and 1) == 1, true)
        for (p in 0..5) setModule(5 - p, 8, ((fBits shr (5 - p)) and 1) == 1, true)
        for (p in 0..6) setModule(size - 1 - p, 8, ((fBits shr (14 - p)) and 1) == 1, true)
        for (q in 0..7) setModule(8, size - 8 + q, ((fBits shr (7 - q)) and 1) == 1, true)

        // Version info (v7+)
        if (version >= 7) {
            var vRem = version shl 12
            val vGen = 0x1f25
            for (i in 17 downTo 12) {
                if ((vRem shr i) and 1 == 1) vRem = vRem xor (vGen shl (i - 12))
            }
            val vBits = (version shl 12) or vRem
            for (k in 0 until 18) {
                val dark = ((vBits shr k) and 1) == 1
                val a = k / 3
                val b = (k % 3) + size - 11
                setModule(a, b, dark, true)
                setModule(b, a, dark, true)
            }
        }
        return m
    }

    private fun maskFn(mask: Int, r: Int, c: Int): Boolean = when (mask) {
        0 -> (r + c) % 2 == 0
        1 -> r % 2 == 0
        2 -> c % 3 == 0
        3 -> (r + c) % 3 == 0
        4 -> (r / 2 + c / 3) % 2 == 0
        5 -> ((r * c) % 2) + ((r * c) % 3) == 0
        6 -> (((r * c) % 2) + ((r * c) % 3)) % 2 == 0
        7 -> (((r + c) % 2) + ((r * c) % 3)) % 2 == 0
        else -> false
    }

    private fun penaltyScore(m: Array<IntArray>): Int {
        val n = m.size
        var score = 0
        for (r in 0 until n) {
            var run = 1
            for (c in 1 until n) {
                if (m[r][c] == m[r][c - 1]) run++ else {
                    if (run >= 5) score += 3 + (run - 5)
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        for (c in 0 until n) {
            var run = 1
            for (r in 1 until n) {
                if (m[r][c] == m[r - 1][c]) run++ else {
                    if (run >= 5) score += 3 + (run - 5)
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        for (r in 0 until n - 1) {
            for (c in 0 until n - 1) {
                val v = m[r][c]
                if (v == m[r][c + 1] && v == m[r + 1][c] && v == m[r + 1][c + 1]) score += 3
            }
        }
        var darkCount = 0
        for (r in 0 until n) {
            for (c in 0 until n) darkCount += m[r][c]
        }
        val ratio = abs((darkCount * 100.0) / (n * n) - 50.0)
        score += (ratio / 5.0).toInt() * 10
        return score
    }
}
