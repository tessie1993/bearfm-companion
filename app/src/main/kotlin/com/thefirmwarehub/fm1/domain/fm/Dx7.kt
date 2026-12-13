/*
 * DX7 voice codec, ported from the FM-1 Workbench's `core/Dx7.kt`
 * (https://github.com/thegiantsnail/fm1-workbench-public, GPL-3.0), itself
 * ported from the hardware-verified web app's `dx7.js`.
 *
 * A voice is a VCED parameter array: 155 values (OP6 first, 21 per operator;
 * globals from 126; name 145..154). The FM-1 accepts DX7 parameter-change
 * SysEx, which is how the Studio sends edits without the 20-450 ms stall of a
 * full VCED dump. Attribution lives in NOTICE.md.
 */
package com.thefirmwarehub.fm1.domain.fm

object Dx7 {
    val OP_FIELDS = listOf(
        "R1", "R2", "R3", "R4", "L1", "L2", "L3", "L4", "BP", "LD", "RD", "LC", "RC",
        "RS", "AMS", "KVS", "OL", "MODE", "FC", "FF", "DT",
    )
    val OP_MAX = intArrayOf(99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 99, 3, 3, 7, 3, 7, 99, 1, 31, 99, 14)
    val G_FIELDS = listOf(
        "PR1", "PR2", "PR3", "PR4", "PL1", "PL2", "PL3", "PL4", "ALG", "FB", "OKS",
        "LFS", "LFD", "LPMD", "LAMD", "LFKS", "LFW", "LPMS", "TRNP",
    )
    val G_MAX = intArrayOf(99, 99, 99, 99, 99, 99, 99, 99, 31, 7, 1, 99, 99, 99, 99, 1, 5, 7, 48)

    const val SIZE = 155
    const val ALG = 134
    const val FB = 135
    const val OPMASK = 155

    /** VCED index of an operator field (op = 1..6) or of a global field (op = null). */
    fun paramIndex(op: Int?, field: String): Int =
        if (op == null) {
            126 + G_FIELDS.indexOf(field).also { require(it >= 0) { "unknown field $field" } }
        } else {
            require(op in 1..6) { "operator must be 1..6" }
            (6 - op) * 21 + OP_FIELDS.indexOf(field).also { require(it >= 0) { "unknown field $field" } }
        }

    /** Maximum value of VCED parameter [i] (names: 127, op mask: 63). */
    fun maxOf(i: Int): Int = when {
        i < 126 -> OP_MAX[i % 21]
        i < 145 -> G_MAX[i - 126]
        i < 155 -> 127
        else -> 63
    }

    fun paramName(i: Int): String = when {
        i < 126 -> "OP${6 - i / 21}.${OP_FIELDS[i % 21]}"
        i < 145 -> G_FIELDS[i - 126]
        i == 155 -> "OPMASK"
        else -> "NAME${i - 145}"
    }

    fun cleanName(s: String): String =
        s.map { if (it.code in 0x20..0x7e) it else ' ' }.joinToString("").take(10).padEnd(10, ' ')

    fun name(v: IntArray): String = String(CharArray(10) { v[145 + it].toChar() }).trim()

    fun setName(v: IntArray, n: String) {
        cleanName(n).forEachIndexed { i, c -> v[145 + i] = c.code }
    }

    /** DX7 "INIT VOICE": OP1 at full level, everything else neutral. */
    fun initVoice(name: String = "INIT VOICE"): IntArray {
        val v = IntArray(SIZE)
        val op = intArrayOf(99, 99, 99, 99, 99, 99, 99, 0, 39, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 7)
        for (n in 0 until 6) op.copyInto(v, n * 21)
        v[paramIndex(1, "OL")] = 99
        intArrayOf(99, 99, 99, 99, 50, 50, 50, 50, 0, 0, 1, 35, 0, 0, 0, 1, 0, 3, 24).copyInto(v, 126)
        setName(v, name)
        return v
    }

    /** Clamp every parameter into its DX7 range and clean the name. */
    fun clamp(v: IntArray): IntArray {
        val out = IntArray(SIZE)
        for (i in 0 until 145) out[i] = v[i].coerceIn(0, maxOf(i))
        setName(out, String(CharArray(10) { (v[145 + it] and 0xFFFF).toChar() }))
        return out
    }

    fun checksum(data: IntArray): Int = (128 - (data.sum() and 127)) and 127

    fun paramSysex(p: Int, value: Int, ch: Int = 0): IntArray =
        intArrayOf(0xF0, 0x43, 0x10 or ch, (p shr 7) and 3, p and 127, value and 127, 0xF7)

    /** Six operator output levels, OP1 first. */
    fun opLevels(v: IntArray): IntArray = IntArray(6) { v[(5 - it) * 21 + 16] }

    /** Writes an operator's carrier/modulator level. */
    fun setOpLevel(v: IntArray, op: Int, level: Int) {
        v[paramIndex(op, "OL")] = level.coerceIn(0, 99)
    }

    /** Sets an operator to a ratio (MODE 0) with a coarse/fine pair and detune. */
    fun setOpRatio(v: IntArray, op: Int, coarse: Int, fine: Int = 0, detune: Int = 7) {
        v[paramIndex(op, "MODE")] = 0
        v[paramIndex(op, "FC")] = coarse.coerceIn(0, 31)
        v[paramIndex(op, "FF")] = fine.coerceIn(0, 99)
        v[paramIndex(op, "DT")] = detune.coerceIn(0, 14)
    }

    /** Sets a four-stage level and rate envelope on one operator. */
    fun setOpEnvelope(v: IntArray, op: Int, rates: IntArray, levels: IntArray) {
        require(rates.size == 4 && levels.size == 4)
        rates.forEachIndexed { i, r -> v[paramIndex(op, "R${i + 1}")] = r.coerceIn(0, 99) }
        levels.forEachIndexed { i, l -> v[paramIndex(op, "L${i + 1}")] = l.coerceIn(0, 99) }
    }

    // ---- algorithms: modulation edges "from>to" and feedback operator, DX7 algorithms 1..32 ----
    data class Algorithm(val edges: List<Pair<Int, Int>>, val fb: Int, val carriers: List<Int>)

    private val ALG_SRC = listOf(
        "2>1,6>5,5>4,4>3|6", "2>1,6>5,5>4,4>3|2", "3>2,2>1,6>5,5>4|6", "3>2,2>1,6>5,5>4|6",
        "2>1,4>3,6>5|6", "2>1,4>3,6>5|6", "2>1,4>3,5>3,6>5|6", "2>1,4>3,5>3,6>5|4",
        "2>1,4>3,5>3,6>5|2", "3>2,2>1,5>4,6>4|3", "3>2,2>1,5>4,6>4|6", "2>1,4>3,5>3,6>3|2",
        "2>1,4>3,5>3,6>3|6", "2>1,4>3,5>4,6>4|6", "2>1,4>3,5>4,6>4|2", "2>1,3>1,4>3,5>1,6>5|6",
        "2>1,3>1,4>3,5>1,6>5|2", "2>1,3>1,4>1,5>4,6>5|3", "3>2,2>1,6>4,6>5|6", "3>1,3>2,5>4,6>4|3",
        "3>1,3>2,6>4,6>5|3", "2>1,6>3,6>4,6>5|6", "3>2,6>4,6>5|6", "6>3,6>4,6>5|6",
        "6>4,6>5|6", "3>2,5>4,6>4|6", "3>2,5>4,6>4|3", "2>1,5>4,4>3|5",
        "4>3,6>5|6", "5>4,4>3|5", "6>5|6", "|6",
    )

    val ALGS: List<Algorithm> = ALG_SRC.map { s ->
        val (e, fb) = s.split("|")
        val edges = if (e.isEmpty()) emptyList() else e.split(",").map { p ->
            p.split(">").let { it[0].toInt() to it[1].toInt() }
        }
        Algorithm(edges, fb.toInt(), (1..6).filter { o -> edges.none { it.first == o } })
    }

    /** The rounded mean of the modulators' levels, or null for an algorithm with no modulator (32). */
    fun brightMean(alg: Int, levels: IntArray): Int? {
        val mods = (1..6).filter { it !in ALGS[alg].carriers }
        return if (mods.isEmpty()) null else (2 * mods.sumOf { levels[it - 1] } + mods.size) / (2 * mods.size)
    }

    /** FM-1+VA's brightness law, applied to a voice's operator levels. */
    fun brighten(alg: Int, levels: IntArray, v: Int): IntArray {
        val mean = brightMean(alg, levels) ?: return levels.copyOf()
        val target = Math.round(v * 99 / 127.0).toInt()
        return IntArray(6) { i ->
            if (i + 1 in ALGS[alg].carriers) levels[i] else (levels[i] + target - mean).coerceIn(0, 99)
        }
    }

    /** Human label for a frequency ratio, used by the editor. */
    fun freqLabel(v: IntArray, op: Int): String {
        val o = (6 - op) * 21
        val fc = v[o + 18]
        val ff = v[o + 19]
        return if (v[o + 17] == 1) {
            val f = Math.pow(10.0, (fc and 3).toDouble()) * Math.pow(10.0, ff / 100.0)
            "%.${if (f < 10) 3 else if (f < 100) 2 else 1}f Hz".format(f)
        } else {
            "×%.2f".format((if (fc == 0) 0.5 else fc.toDouble()) * (1 + ff / 100.0))
        }
    }
}
