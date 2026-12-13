/*
 * Polyrhythm maths: concentric rings of orbiting dots, one pulse count per
 * ring, notes fired as a dot crosses the trigger line at the top.
 * Pure Kotlin so the ring geometry is unit-tested without a device.
 */
package com.thefirmwarehub.fm1.domain.poly

import kotlin.math.floor

/**
 * One ring of the polyrhythm: [pulses] dots per revolution, a MIDI
 * [noteOffset] added to the engine's base note, and a [muted] flag that
 * hides the ring from both drawing and triggering.
 *
 * [pulses] is clamped to [MIN_PULSES]..[MAX_PULSES] wherever the engine uses
 * it, so a ring always carries at least one dot and never more than
 * [MAX_PULSES].
 */
data class PolyRing(
    val pulses: Int,
    val noteOffset: Int = 0,
    val muted: Boolean = false,
) {
    /** [pulses] clamped to the range the engine draws and cycles. */
    val activePulses: Int
        get() = pulses.coerceIn(MIN_PULSES, MAX_PULSES)

    companion object {
        /** Fewest dots a ring can carry. */
        const val MIN_PULSES = 1

        /** Most dots a ring can carry. */
        const val MAX_PULSES = 32
    }
}

/**
 * One orbiting dot: its [ring] index, its [index] within that ring, the
 * [phase] around the circle (0 is the trigger line at the top) and the MIDI
 * [note] it fires.
 */
data class PolyDot(
    val ring: Int,
    val index: Int,
    val phase: Double,
    val note: Int,
)

/**
 * A set of concentric [rings] turning at different speeds, after the
 * PolyRhythm Max for Live device. Every ring is a pulse count; each dot
 * fires its ring's note as it crosses the trigger line at the top.
 * [baseNote] is the MIDI note of a ring with a zero offset.
 */
class Polyrhythm(
    val rings: List<PolyRing>,
    val baseNote: Int = 60,
) {
    /**
     * Every dot of every unmuted ring at [rotation], where one whole number
     * is one full turn. Phases are always 0..1: 0 sits on the trigger line
     * and 1 is the same line after a turn.
     */
    fun dots(rotation: Double): List<PolyDot> {
        val out = ArrayList<PolyDot>()
        rings.forEachIndexed { ringIndex, ring ->
            if (ring.muted) return@forEachIndexed
            val pulses = ring.activePulses
            val note = noteOf(ring)
            for (i in 0 until pulses) {
                out += PolyDot(ringIndex, i, phaseOf(rotation, i, pulses), note)
            }
        }
        return out
    }

    /**
     * The dots that crossed the trigger line between [prevRotation] and
     * [rotation], repeated once per crossing, with their phase at
     * [rotation]. A turn is read the short way round, so 0.9 to 0.1 is a
     * forward wrap of 0.2 while 0.1 to 0.9 is a backward turn of 0.2; a
     * delta of a full turn or more keeps its length, so 0 to 1 fires every
     * dot once.
     */
    fun triggers(prevRotation: Double, rotation: Double): List<PolyDot> {
        val delta = shortestTurn(rotation - prevRotation)
        if (delta == 0.0) return emptyList()
        val lo = minOf(prevRotation, prevRotation + delta)
        val hi = maxOf(prevRotation, prevRotation + delta)
        val out = ArrayList<PolyDot>()
        rings.forEachIndexed { ringIndex, ring ->
            if (ring.muted) return@forEachIndexed
            val pulses = ring.activePulses
            val note = noteOf(ring)
            for (i in 0 until pulses) {
                val offset = i.toDouble() / pulses
                val wraps = (floor(hi + offset) - floor(lo + offset)).toInt()
                if (wraps <= 0) continue
                val dot = PolyDot(ringIndex, i, phaseOf(rotation, i, pulses), note)
                repeat(wraps) { out += dot }
            }
        }
        return out
    }

    /** Number of rings, muted ones included. */
    fun ringCount(): Int = rings.size

    /** Total dots of the unmuted rings, for a density readout. */
    fun density(): Int = rings.sumOf { if (it.muted) 0 else it.activePulses }

    /** MIDI note of [ring], clamped to the valid 0..127 range. */
    private fun noteOf(ring: PolyRing): Int =
        (baseNote + ring.noteOffset).coerceIn(0, 127)

    /** Phase of dot [index] of a [pulses]-dot ring at [rotation], in 0..1. */
    private fun phaseOf(rotation: Double, index: Int, pulses: Int): Double {
        val raw = rotation + index.toDouble() / pulses
        return ((raw % 1.0) + 1.0) % 1.0
    }

    /**
     * Signed turn between two rotations, read the short way round unless it
     * is a full turn or more.
     */
    private fun shortestTurn(raw: Double): Double = when {
        raw >= 1.0 || raw <= -1.0 -> raw
        raw > 0.5 -> raw - 1.0
        raw < -0.5 -> raw + 1.0
        else -> raw
    }
}
