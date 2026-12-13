/*
 * The play-along maths: arpeggiator cycles, chord memory and the modular
 * patch bay's sources. Pure Kotlin so the Studio's performance controls are
 * unit-tested without a device.
 */
package com.thefirmwarehub.fm1.domain.play

import com.thefirmwarehub.fm1.domain.music.Scale
import com.thefirmwarehub.fm1.domain.music.Theory
import kotlin.random.Random

/** How the arpeggiator walks the notes it is holding. */
enum class ArpMode(val label: String) {
    UP("up"),
    DOWN("down"),
    UPDOWN("up/down"),
    DOWNUP("down/up"),
    RANDOM("random"),
    AS_PLAYED("order"),
}

/** Chord memory applied to a key press. */
enum class ChordMode(val label: String, val notes: Int) {
    OFF("off", 1),
    TRIAD("triad", 3),
    SEVENTH("7th", 4),
    POWER("5th", 2),
    OCTAVE("octave", 2),
}

/** A modulation source on the patch bay. */
enum class ModSource(val label: String, val short: String) {
    LFO1("LFO 1", "lfo1"),
    LFO2("LFO 2", "lfo2"),
    PHYSICS("Physics", "phys"),
    MOD_WHEEL("Mod wheel", "wheel"),
    CELLS("Cells", "cell"),
    ATTRACTOR("Attractor", "attr"),
    EUCLID("Euclid", "eucl"),
}

/** A destination on the FM-1, always a MIDI CC. */
enum class ModTarget(val label: String, val cc: Int) {
    MOD_WHEEL("CC1 mod", 1),
    BRIGHTNESS("CC74 tone", 74),
    VOLUME("CC7 vol", 7),
    FEEDBACK("CC71 fb", 71),
}

/** One patch cable: source -> target, with a unipolar depth (0-100). */
data class PatchRoute(
    val source: ModSource = ModSource.LFO1,
    val target: ModTarget = ModTarget.MOD_WHEEL,
    val depth: Int = 40,
    val on: Boolean = false,
)

enum class LfoWave(val label: String) {
    SINE("sin"),
    TRIANGLE("tri"),
    SAW("saw"),
    SQUARE("sqr"),
}

object Play {

    /**
     * One pass of the arpeggiator: the held notes, stacked over [octaves], in
     * the order [mode] asks for. `UPDOWN` does not repeat the endpoints, so a
     * four-note chord yields six steps.
     */
    fun arpCycle(
        held: List<Int>,
        octaves: Int,
        mode: ArpMode,
        random: Random = Random.Default,
    ): List<Int> {
        if (held.isEmpty()) return emptyList()
        val base = if (mode == ArpMode.AS_PLAYED) held.distinct() else held.distinct().sorted()
        val notes = buildList {
            for (octave in 0 until octaves.coerceIn(1, 4)) {
                for (note in base) add((note + 12 * octave).coerceAtMost(127))
            }
        }
        return when (mode) {
            ArpMode.UP, ArpMode.AS_PLAYED -> notes
            ArpMode.DOWN -> notes.asReversed()
            ArpMode.UPDOWN -> notes + notes.asReversed().drop(1).dropLast(1)
            ArpMode.DOWNUP -> notes.asReversed() + notes.drop(1).dropLast(1)
            ArpMode.RANDOM -> notes.shuffled(random)
        }
    }

    /** Snaps [note] to the scale when [locked], otherwise returns it unchanged. */
    fun lock(note: Int, locked: Boolean, rootPc: Int, scale: Scale): Int =
        if (locked) Theory.quantize(note, rootPc, scale) else note

    /**
     * The notes sent for one key: the key itself, or a chord stacked in the
     * selected scale (so every chord is diatonic rather than a fixed shape).
     */
    fun chordNotes(
        note: Int,
        mode: ChordMode,
        rootPc: Int,
        scale: Scale,
        locked: Boolean,
    ): List<Int> {
        val key = lock(note, locked, rootPc, scale)
        return when (mode) {
            ChordMode.OFF -> listOf(key)
            ChordMode.POWER -> listOf(key, key + 7, key + 12)
            ChordMode.OCTAVE -> listOf(key, key + 12)
            ChordMode.TRIAD, ChordMode.SEVENTH -> diatonic(key, mode.notes, rootPc, scale)
        }.filter { it in 0..127 }.distinct()
    }

    private fun diatonic(note: Int, size: Int, rootPc: Int, scale: Scale): List<Int> {
        val relative = Math.floorMod(note - rootPc, 12)
        val degree = scale.steps.indexOf(relative).let { if (it < 0) 0 else it }
        val octave = note / 12 - 1
        return (0 until size).map { Theory.scaleMidi(rootPc, scale, octave, degree + it * 2) }
    }

    /** A bipolar LFO in 0..1 at [phase] (0..1). */
    fun lfo(wave: LfoWave, phase: Double): Float {
        val p = phase - kotlin.math.floor(phase)
        val f = p.toFloat()
        val v = when (wave) {
            LfoWave.SINE -> (kotlin.math.sin(p * 2.0 * Math.PI) * 0.5 + 0.5)
            LfoWave.TRIANGLE -> if (f < 0.5f) f * 2f else 2f - f * 2f
            LfoWave.SAW -> f
            LfoWave.SQUARE -> if (f < 0.5f) 1f else 0f
        }
        return v.toFloat().coerceIn(0f, 1f)
    }

    /** A unipolar depth applied to a 0..1 source, as a 0..127 CC value. */
    fun cc(source: Float, depth: Int): Int =
        (source.coerceIn(0f, 1f) * depth.coerceIn(0, 100) / 100f * 127f)
            .toInt().coerceIn(0, 127)
}
