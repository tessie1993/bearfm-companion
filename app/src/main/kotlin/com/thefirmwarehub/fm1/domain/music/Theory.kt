/*
 * Music-theory helpers for the Studio: scales, degree spelling, diatonic
 * triads and nearest-note quantisation. Pure Kotlin so the sequencer, the
 * chord pads and the keyboard all agree on the same notes.
 */
package com.thefirmwarehub.fm1.domain.music

/** The scales the Studio offers, as semitone offsets from the root. */
enum class Scale(val label: String, val steps: IntArray) {
    MAJOR("Major", intArrayOf(0, 2, 4, 5, 7, 9, 11)),
    MINOR("Minor", intArrayOf(0, 2, 3, 5, 7, 8, 10)),
    DORIAN("Dorian", intArrayOf(0, 2, 3, 5, 7, 9, 10)),
    PHRYGIAN("Phrygian", intArrayOf(0, 1, 3, 5, 7, 8, 10)),
    LYDIAN("Lydian", intArrayOf(0, 2, 4, 6, 7, 9, 11)),
    MIXOLYDIAN("Mixolydian", intArrayOf(0, 2, 4, 5, 7, 9, 10)),
    HARMONIC_MINOR("Harmonic", intArrayOf(0, 2, 3, 5, 7, 8, 11)),
    PENTATONIC("Pentatonic", intArrayOf(0, 2, 4, 7, 9)),
    MINOR_PENTATONIC("Min. pent.", intArrayOf(0, 3, 5, 7, 10)),
    BLUES("Blues", intArrayOf(0, 3, 5, 6, 7, 10)),
}

/** A triad shown on a chord pad. */
data class ChordPad(val roman: String, val label: String, val notes: List<Int>, val degree: Int)

object Theory {

    val ROOTS = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    private val NAMES = ROOTS

    /** MIDI note for a pitch class at a scientific octave (C4 = 60). */
    fun midi(rootPc: Int, octave: Int, semitone: Int): Int =
        12 * (octave + 1) + rootPc + semitone

    /** A scale degree, wrapping octave by octave. Degree 0 is the root. */
    fun scaleMidi(rootPc: Int, scale: Scale, octave: Int, degree: Int): Int {
        val n = scale.steps.size
        val oct = Math.floorDiv(degree, n)
        val idx = Math.floorMod(degree, n)
        return midi(rootPc, octave + oct, scale.steps[idx])
    }

    /** Nearest note in the scale, keeping the note's octave where possible. */
    fun quantize(note: Int, rootPc: Int, scale: Scale): Int {
        val relative = Math.floorMod(note - rootPc, 12)
        val best = scale.steps.minBy { s ->
            val d = Math.abs(s - relative)
            minOf(d, 12 - d)
        }
        var delta = best - relative
        if (delta > 6) delta -= 12
        if (delta < -6) delta += 12
        return note + delta
    }

    /** True when [note] already belongs to the scale. */
    fun inScale(note: Int, rootPc: Int, scale: Scale): Boolean =
        scale.steps.contains(Math.floorMod(note - rootPc, 12))

    /** A diatonic triad on [degree] (stacked scale thirds). */
    fun chordMidi(rootPc: Int, scale: Scale, octave: Int, degree: Int): List<Int> =
        listOf(degree, degree + 2, degree + 4).map { scaleMidi(rootPc, scale, octave, it) }

    /** The four chords most useful as pads: I, IV, V and vi (or VI in minor). */
    fun pads(rootPc: Int, scale: Scale, octave: Int): List<ChordPad> {
        val degrees = if (scale == Scale.MINOR || scale == Scale.HARMONIC_MINOR) {
            listOf(0 to "i", 3 to "iv", 4 to "v", 5 to "VI")
        } else {
            listOf(0 to "I", 3 to "IV", 4 to "V", 5 to "vi")
        }
        return degrees.map { (degree, roman) ->
            val notes = chordMidi(rootPc, scale, octave, degree)
            ChordPad(roman, chordLabel(rootPc, scale, degree), notes, degree)
        }
    }

    /** "Cm", "F", "G7"... from the scale degree's actual thirds. */
    fun chordLabel(rootPc: Int, scale: Scale, degree: Int): String {
        val notes = chordMidi(rootPc, scale, 4, degree)
        val root = notes.first()
        val third = Math.floorMod(notes[1] - root, 12)
        val fifth = Math.floorMod(notes[2] - root, 12)
        val quality = when {
            third == 3 && fifth == 6 -> "dim"
            third == 3 -> "m"
            third == 4 && fifth == 8 -> "aug"
            third == 4 -> ""
            third == 2 -> "sus2"
            third == 5 -> "sus4"
            else -> ""
        }
        return NAMES[Math.floorMod(root, 12)] + quality
    }

    /** Human note label, e.g. "F#3". */
    fun noteName(note: Int): String = NAMES[Math.floorMod(note, 12)] + (note / 12 - 1)

    /** Scale degrees as note names, for the theory strip. */
    fun degreeNames(rootPc: Int, scale: Scale, octave: Int): List<String> =
        scale.steps.indices.map { noteName(scaleMidi(rootPc, scale, octave, it)) }
}
