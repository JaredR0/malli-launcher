package com.agetech.malli.data

/**
 * Generador estándar ISO/IEC 18004 de códigos QR en Kotlin puro (0 dependencias externas).
 * Soporta Modo Byte (UTF-8), Nivel L, Versiones 1..6 (hasta 134 bytes, suficiente para URLs de portal médico).
 */
object QrCodeEncoder {

    data class QrMatrix(val size: Int, val modules: Array<BooleanArray>)

    private data class Spec(
        val version: Int,
        val totalDataBytes: Int,
        val ecPerBlock: Int,
        val blocks: Int,
        val dataPerBlock: Int,
        val alignCoords: IntArray
    )

    private val SPECS = arrayOf(
        Spec(1, 19, 7, 1, 19, intArrayOf()),
        Spec(2, 34, 10, 1, 34, intArrayOf(6, 18)),
        Spec(3, 55, 15, 1, 55, intArrayOf(6, 22)),
        Spec(4, 80, 20, 1, 80, intArrayOf(6, 26)),
        Spec(5, 108, 26, 1, 108, intArrayOf(6, 30)),
        Spec(6, 136, 18, 2, 68, intArrayOf(6, 34))
    )

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) gfExp[i] = gfExp[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int = if (a == 0 || b == 0) 0 else gfExp[gfLog[a] + gfLog[b]]

    private fun rsGenerator(deg: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until deg) {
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

    private fun rsEncode(data: IntArray, ecCount: Int): IntArray {
        val gen = rsGenerator(ecCount)
        val rem = IntArray(ecCount)
        for (b in data) {
            val factor = b xor rem[0]
            for (j in 0 until ecCount - 1) rem[j] = rem[j + 1]
            rem[ecCount - 1] = 0
            if (factor != 0) {
                for (j in 0 until ecCount) rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return rem
    }

    fun encode(text: String): QrMatrix {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val spec = SPECS.firstOrNull { 4 + 8 + bytes.size * 8 <= it.totalDataBytes * 8 }
            ?: SPECS.last()

        val bits = ArrayList<Int>(spec.totalDataBytes * 8)
        fun pushBits(value: Int, len: Int) {
            for (i in len - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        pushBits(0b0100, 4)
        pushBits(bytes.size.coerceAtMost(spec.totalDataBytes - 2), 8)
        for (i in 0 until bytes.size.coerceAtMost(spec.totalDataBytes - 2)) {
            pushBits(bytes[i].toInt() and 0xFF, 8)
        }
        val maxBits = spec.totalDataBytes * 8
        repeat(minOf(4, maxBits - bits.size)) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)

        val data = ArrayList<Int>(spec.totalDataBytes)
        for (i in bits.indices step 8) {
            var b = 0
            for (j in 0 until 8) b = (b shl 1) or bits[i + j]
            data.add(b)
        }
        val pad = intArrayOf(0xEC, 0x11)
        var pi = 0
        while (data.size < spec.totalDataBytes) {
            data.add(pad[pi % 2])
            pi++
        }

        val dataBlocks = ArrayList<IntArray>()
        val ecBlocks = ArrayList<IntArray>()
        var off = 0
        repeat(spec.blocks) {
            val blk = IntArray(spec.dataPerBlock) { data[off + it] }
            off += spec.dataPerBlock
            dataBlocks.add(blk)
            ecBlocks.add(rsEncode(blk, spec.ecPerBlock))
        }

        val codewords = ArrayList<Int>()
        for (i in 0 until spec.dataPerBlock) {
            for (blk in dataBlocks) codewords.add(blk[i])
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ec in ecBlocks) codewords.add(ec[i])
        }

        val size = spec.version * 4 + 17
        val mat = Array(size) { BooleanArray(size) }
        val isFunc = Array(size) { BooleanArray(size) }

        fun setFunc(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                mat[r][c] = dark
                isFunc[r][c] = true
            }
        }

        fun placeFinder(row: Int, col: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val inOuter = dr in 0..6 && dc in 0..6
                    val border = dr == 0 || dr == 6 || dc == 0 || dc == 6
                    val center = dr in 2..4 && dc in 2..4
                    setFunc(row + dr, col + dc, inOuter && (border || center))
                }
            }
        }
        placeFinder(0, 0)
        placeFinder(0, size - 7)
        placeFinder(size - 7, 0)

        for (r in spec.alignCoords) {
            for (c in spec.alignCoords) {
                if (!isFunc[r][c]) {
                    for (dr in -2..2) {
                        for (dc in -2..2) {
                            setFunc(r + dr, c + dc, maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc)) != 1)
                        }
                    }
                }
            }
        }

        for (i in 8 until size - 8) {
            if (!isFunc[6][i]) setFunc(6, i, i % 2 == 0)
            if (!isFunc[i][6]) setFunc(i, 6, i % 2 == 0)
        }
        setFunc(size - 8, 8, true)

        for (i in 0..8) if (i != 6) { isFunc[8][i] = true; isFunc[i][8] = true }
        for (i in size - 8 until size) { isFunc[8][i] = true; isFunc[i][8] = true }

        var bitIdx = 0
        val totalBits = codewords.size * 8
        var upward = true
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (step in 0 until size) {
                val r = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val c = right - dx
                    if (!isFunc[r][c]) {
                        val dark = if (bitIdx < totalBits) {
                            ((codewords[bitIdx ushr 3] ushr (7 - (bitIdx and 7))) and 1) == 1
                        } else false
                        bitIdx++
                        // Máscara 0: (r + c) % 2 == 0
                        mat[r][c] = if ((r + c) % 2 == 0) !dark else dark
                    }
                }
            }
            upward = !upward
            right -= 2
        }

        // Format info: Nivel L (01) + Máscara 0 (000) -> BCH XOR 0x5412
        val fmtData = 0b01000
        var rem = fmtData shl 10
        for (i in 4 downTo 0) if (((rem ushr (i + 10)) and 1) != 0) rem = rem xor (0x537 shl i)
        val fmtBits = ((fmtData shl 10) or rem) xor 0x5412

        for (i in 0..5) mat[8][i] = ((fmtBits ushr (14 - i)) and 1) == 1
        mat[8][7] = ((fmtBits ushr 8) and 1) == 1
        mat[8][8] = ((fmtBits ushr 7) and 1) == 1
        mat[7][8] = ((fmtBits ushr 6) and 1) == 1
        for (i in 0..5) mat[5 - i][8] = ((fmtBits ushr (5 - i)) and 1) == 1

        for (i in 0 until 8) mat[8][size - 1 - i] = ((fmtBits ushr i) and 1) == 1
        for (i in 0 until 7) mat[size - 1 - i][8] = ((fmtBits ushr (14 - i)) and 1) == 1

        return QrMatrix(size, mat)
    }
}
