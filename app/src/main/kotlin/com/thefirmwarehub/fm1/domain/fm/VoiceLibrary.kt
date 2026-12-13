/*
 * A small start-up voice bank for the Studio, built from the DX7 INIT voice
 * with the FM-1 Workbench's codec. Nothing here is sampled or copied from a
 * commercial bank: every preset is generated from parameter values.
 */
package com.thefirmwarehub.fm1.domain.fm

import kotlin.random.Random

/** One factory preset shown in the Studio's voice strip. */
data class FmVoicePreset(val name: String, val tag: String, val voice: IntArray)

/**
 * Factory voices and a mutation helper. A voice is the 155-value VCED array
 * that [Dx7] reads and writes.
 */
object VoiceLibrary {

    private data class Op(
        val level: Int,
        val coarse: Int,
        val fine: Int = 0,
        val detune: Int = 7,
        val rates: IntArray = intArrayOf(99, 99, 99, 99),
        val levels: IntArray = intArrayOf(99, 99, 99, 0),
        val keyVel: Int = 0,
        val ams: Int = 0,
    )

    private fun build(
        name: String,
        algorithm: Int,
        feedback: Int,
        ops: Map<Int, Op>,
        transpose: Int = 24,
    ): IntArray {
        val v = Dx7.initVoice(name)
        v[Dx7.ALG] = (algorithm - 1).coerceIn(0, 31)
        v[Dx7.FB] = feedback.coerceIn(0, 7)
        v[Dx7.paramIndex(null, "TRNP")] = transpose.coerceIn(0, 48)
        for ((n, spec) in ops) {
            Dx7.setOpLevel(v, n, spec.level)
            Dx7.setOpRatio(v, n, spec.coarse, spec.fine, spec.detune)
            Dx7.setOpEnvelope(v, n, spec.rates, spec.levels)
            v[Dx7.paramIndex(n, "KVS")] = spec.keyVel.coerceIn(0, 7)
            v[Dx7.paramIndex(n, "AMS")] = spec.ams.coerceIn(0, 3)
        }
        return Dx7.clamp(v)
    }

    val presets: List<FmVoicePreset> by lazy {
        listOf(
            FmVoicePreset("INIT", "sine · alg 1", Dx7.initVoice("INIT")),
            FmVoicePreset(
                "E.PIANO", "tine · alg 5",
                build(
                    "E.PIANO", 5, 4,
                    mapOf(
                        1 to Op(99, 1, keyVel = 2, rates = intArrayOf(99, 55, 70, 45), levels = intArrayOf(99, 82, 70, 0)),
                        2 to Op(74, 14, rates = intArrayOf(99, 45, 0, 0), levels = intArrayOf(99, 55, 0, 0)),
                        3 to Op(91, 1, keyVel = 1, rates = intArrayOf(99, 50, 65, 45), levels = intArrayOf(99, 76, 64, 0)),
                        4 to Op(52, 1, rates = intArrayOf(99, 40, 0, 0), levels = intArrayOf(99, 45, 0, 0)),
                        5 to Op(79, 1, rates = intArrayOf(99, 50, 60, 45), levels = intArrayOf(99, 70, 55, 0)),
                        6 to Op(40, 3, rates = intArrayOf(99, 35, 0, 0), levels = intArrayOf(99, 35, 0, 0)),
                    ),
                ),
            ),
            FmVoicePreset(
                "SUB BASS", "round · alg 16",
                build(
                    "SUB BASS", 16, 6,
                    mapOf(
                        1 to Op(99, 1, rates = intArrayOf(99, 80, 60, 55), levels = intArrayOf(99, 88, 72, 0)),
                        2 to Op(68, 1, rates = intArrayOf(99, 60, 0, 0), levels = intArrayOf(99, 60, 0, 0)),
                        3 to Op(55, 1, rates = intArrayOf(99, 55, 0, 0), levels = intArrayOf(99, 50, 0, 0)),
                        4 to Op(30, 2, rates = intArrayOf(99, 40, 0, 0), levels = intArrayOf(99, 30, 0, 0)),
                        5 to Op(34, 1, rates = intArrayOf(99, 40, 0, 0), levels = intArrayOf(99, 35, 0, 0)),
                        6 to Op(24, 3, rates = intArrayOf(99, 30, 0, 0), levels = intArrayOf(99, 25, 0, 0)),
                    ),
                ),
            ),
            FmVoicePreset(
                "GLASS BELL", "metal · alg 5",
                build(
                    "GLASS BELL", 5, 3,
                    mapOf(
                        1 to Op(99, 1, rates = intArrayOf(99, 30, 24, 30), levels = intArrayOf(99, 70, 0, 0)),
                        2 to Op(58, 7, rates = intArrayOf(99, 28, 18, 20), levels = intArrayOf(99, 48, 0, 0)),
                        3 to Op(82, 1, rates = intArrayOf(99, 34, 26, 30), levels = intArrayOf(99, 60, 0, 0)),
                        4 to Op(46, 11, rates = intArrayOf(99, 24, 16, 20), levels = intArrayOf(99, 40, 0, 0)),
                        5 to Op(72, 1, rates = intArrayOf(99, 38, 28, 30), levels = intArrayOf(99, 52, 0, 0)),
                        6 to Op(38, 14, rates = intArrayOf(99, 20, 14, 18), levels = intArrayOf(99, 32, 0, 0)),
                    ),
                ),
            ),
            FmVoicePreset(
                "BRASS", "swell · alg 22",
                build(
                    "BRASS", 22, 5,
                    mapOf(
                        1 to Op(99, 1, keyVel = 2, rates = intArrayOf(58, 99, 80, 45), levels = intArrayOf(99, 88, 80, 0)),
                        2 to Op(72, 1, rates = intArrayOf(52, 99, 70, 40), levels = intArrayOf(99, 75, 62, 0)),
                        3 to Op(88, 1, rates = intArrayOf(60, 99, 78, 45), levels = intArrayOf(99, 84, 76, 0)),
                        4 to Op(80, 1, rates = intArrayOf(62, 99, 76, 45), levels = intArrayOf(99, 82, 72, 0)),
                        5 to Op(84, 1, rates = intArrayOf(64, 99, 74, 45), levels = intArrayOf(99, 80, 70, 0)),
                        6 to Op(64, 2, rates = intArrayOf(55, 99, 65, 40), levels = intArrayOf(99, 70, 58, 0)),
                    ),
                ),
            ),
            FmVoicePreset(
                "PAD", "additive · alg 32",
                build(
                    "PAD", 32, 0,
                    mapOf(
                        1 to Op(90, 1, rates = intArrayOf(40, 99, 85, 35), levels = intArrayOf(99, 90, 84, 0)),
                        2 to Op(78, 2, rates = intArrayOf(36, 99, 82, 32), levels = intArrayOf(99, 86, 78, 0)),
                        3 to Op(72, 3, rates = intArrayOf(34, 99, 80, 30), levels = intArrayOf(99, 82, 74, 0)),
                        4 to Op(62, 4, rates = intArrayOf(32, 99, 78, 30), levels = intArrayOf(99, 78, 70, 0)),
                        5 to Op(52, 6, rates = intArrayOf(30, 99, 76, 28), levels = intArrayOf(99, 74, 66, 0)),
                        6 to Op(42, 8, rates = intArrayOf(28, 99, 74, 26), levels = intArrayOf(99, 70, 62, 0)),
                    ),
                ),
            ),
        )
    }

    /**
     * A small, musical mutation: every operator's level, fine ratio and
     * detune move a little, and the algorithm can change. Used by the Studio's
     * Dice button so a patch can be explored without an editor full of numbers.
     */
    fun mutate(voice: IntArray, random: Random = Random.Default): IntArray {
        val v = Dx7.clamp(voice)
        val alg = random.nextInt(1, 33)
        v[Dx7.ALG] = alg - 1
        v[Dx7.FB] = random.nextInt(0, 8)
        for (op in 1..6) {
            val oldLevel = v[Dx7.paramIndex(op, "OL")]
            Dx7.setOpLevel(v, op, (oldLevel + random.nextInt(-14, 15)).coerceIn(0, 99))
            val fine = (v[Dx7.paramIndex(op, "FF")] + random.nextInt(-9, 10)).coerceIn(0, 99)
            v[Dx7.paramIndex(op, "FF")] = fine
            val detune = (v[Dx7.paramIndex(op, "DT")] + random.nextInt(-2, 3)).coerceIn(0, 14)
            v[Dx7.paramIndex(op, "DT")] = detune
        }
        return Dx7.clamp(v)
    }
}
