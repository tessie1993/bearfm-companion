/*
 * Generative modulation sources for the Studio, after the classic VCV Rack
 * and Dillon Bastan instrument building blocks. They are plain maths (no
 * Android imports) so every shape is deterministic and unit-tested:
 *
 *  - CellularAutomaton: an elementary (Wolfram) cellular automaton, stepped
 *    one row at a time as a rhythmic modulation source;
 *  - Attractors: two-dimensional strange attractors (De Jong, Thomas and
 *    Clifford) normalised to the unit square;
 *  - euclidean / rotate: Bresenham-spread gates for rhythmic patterns.
 *
 * Every source returns booleans or 0..1 floats, so the UI can map them to
 * any parameter without knowing the maths behind them.
 */
package com.thefirmwarehub.fm1.domain.generative

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * An elementary cellular automaton: one row of [width] cells evolved by the
 * eight-bit Wolfram [rule]. Edges wrap, so every row is exactly [width] cells.
 *
 * The [seed] is the first row as a bit mask: bit i sets cell i live, and the
 * 64-bit pattern repeats for rows wider than 64 cells. The default 1L starts
 * from a single cell, which is all the classic rules need to grow their
 * familiar fractals.
 */
class CellularAutomaton(
    rule: Int,
    width: Int = 32,
    seed: Long = 1L,
) {
    /** The rule number, masked to its eight neighbourhood bits. */
    val rule: Int

    /** Cells per row; at least one, so the edge wrap is always defined. */
    val width: Int

    private val words: LongArray

    init {
        this.rule = rule and 0xFF
        this.width = width.coerceAtLeast(1)
        words = LongArray((this.width + Long.SIZE_BITS - 1) / Long.SIZE_BITS)
        for (i in 0 until this.width) {
            if ((seed ushr (i % Long.SIZE_BITS)) and 1L != 0L) set(i, true)
        }
    }

    /** Evolves one generation and returns the new row. */
    fun step(): List<Boolean> {
        val next = LongArray(words.size)
        for (i in 0 until width) {
            val left = if (live(if (i == 0) width - 1 else i - 1)) 1 else 0
            val centre = if (live(i)) 1 else 0
            val right = if (live(if (i == width - 1) 0 else i + 1)) 1 else 0
            val neighbourhood = (left shl 2) or (centre shl 1) or right
            if ((rule ushr neighbourhood) and 1 != 0) {
                val word = i / Long.SIZE_BITS
                next[word] = next[word] or (1L shl (i % Long.SIZE_BITS))
            }
        }
        next.copyInto(words)
        return row()
    }

    /** Fraction of live cells in the current row, 0..1. */
    fun value(): Float {
        var alive = 0
        for (i in 0 until width) if (live(i)) alive++
        return alive.toFloat() / width
    }

    /** The current row, for drawing or debugging without stepping. */
    fun row(): List<Boolean> = List(width) { live(it) }

    private fun live(index: Int): Boolean =
        (words[index / Long.SIZE_BITS] ushr (index % Long.SIZE_BITS)) and 1L != 0L

    private fun set(index: Int, alive: Boolean) {
        val word = index / Long.SIZE_BITS
        val bit = 1L shl (index % Long.SIZE_BITS)
        words[word] = if (alive) words[word] or bit else words[word] and bit.inv()
    }

    companion object {
        /** Wolfram's most useful classic rules for modulation. */
        val CLASSIC_RULES: List<Int> = listOf(30, 90, 110, 150)
    }
}

/** The strange attractors the Studio can draw as modulation. */
enum class AttractorKind {
    DE_JONG,
    THOMAS,
    CLIFFORD,
}

/** A point in the unit square, ready for a Canvas. */
data class AttractorPoint(val x: Float, val y: Float)

/**
 * One-step iterators for the classic two-dimensional attractors. Each call
 * advances a point and normalises it into 0..1; the natural range of every
 * kind is handled here so callers only ever see the unit square:
 *
 *  - [AttractorKind.DE_JONG]: x' = sin(a y) - cos(b x), y' = sin(b x) - cos(a y).
 *    Both components live in -2..2, so they are scaled by (v + 2) / 4.
 *  - [AttractorKind.THOMAS]: x' = sin y - d x, y' = sin x - d y, a forward
 *    Euler step of the classic flow with damping d = 0.08 |b| (0.184 at the
 *    default b = -2.3). The map stays inside ±1 / (1 - d), which is the
 *    scale used here; [a] is unused.
 *  - [AttractorKind.CLIFFORD]: x' = sin(a y) + cos(a x),
 *    y' = sin(b x) + 0.7 cos(b y). x lives in -2..2 and y in -1.7..1.7.
 *
 * The result is clamped, so even wild parameters cannot escape the canvas.
 */
object Attractors {
    /**
     * Advances one point of [kind] from [x], [y] with parameters [a] and [b],
     * returning the next point normalised to 0..1.
     */
    fun next(
        kind: AttractorKind,
        x: Double,
        y: Double,
        a: Double = 1.4,
        b: Double = -2.3,
    ): AttractorPoint = when (kind) {
        AttractorKind.DE_JONG -> {
            val nx = sin(a * y) - cos(b * x)
            val ny = sin(b * x) - cos(a * y)
            AttractorPoint(unit(nx, 2.0), unit(ny, 2.0))
        }
        AttractorKind.THOMAS -> {
            val damping = (abs(b) * THOMAS_DAMPING).coerceIn(0.05, 0.9)
            val bound = 1.0 / (1.0 - damping)
            val nx = sin(y) - damping * x
            val ny = sin(x) - damping * y
            AttractorPoint(unit(nx, bound), unit(ny, bound))
        }
        AttractorKind.CLIFFORD -> {
            val nx = sin(a * y) + cos(a * x)
            val ny = sin(b * x) + CLIFFORD_D * cos(b * y)
            AttractorPoint(unit(nx, 2.0), unit(ny, 1.0 + CLIFFORD_D))
        }
    }

    /** Maps [value] from -[range]..[range] onto 0..1, clamped to the square. */
    private fun unit(value: Double, range: Double): Float =
        ((value + range) / (2.0 * range)).coerceIn(0.0, 1.0).toFloat()

    private const val THOMAS_DAMPING = 0.08
    private const val CLIFFORD_D = 0.7
}

/**
 * Euclidean rhythm: [pulses] gates spread as evenly as possible over
 * [steps] gates, starting at [offset]. The Bresenham form makes E(16, 4)
 * four-on-the-floor and E(16, 3) the tresillo.
 */
fun euclidean(steps: Int, pulses: Int, offset: Int = 0): List<Boolean> {
    if (steps <= 0) return emptyList()
    val p = pulses.coerceIn(0, steps)
    return List(steps) { i ->
        val at = (i + offset).mod(steps)
        at * p % steps < p
    }
}

/** Rotates a pattern left by [by] gates (right when negative). */
fun rotate(pattern: List<Boolean>, by: Int): List<Boolean> {
    if (pattern.isEmpty()) return pattern
    val n = by.mod(pattern.size)
    return pattern.drop(n) + pattern.take(n)
}
