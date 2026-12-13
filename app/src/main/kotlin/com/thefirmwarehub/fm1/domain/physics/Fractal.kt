/*
 * Deterministic physics/fractal modulation sources for the Studio. They are
 * plain maths (no Android imports) so the shapes are testable and repeatable:
 *
 *  - Lorenz: the classic three-equation convection attractor;
 *  - Clifford: a trigonometric strange attractor with four parameters;
 *  - Pendulum: two damped harmonic oscillators in quadrature (a Lissajous
 *    figure), the simplest physical "scope" that still feels alive.
 *
 * The Studio maps the normalised value to a MIDI controller, and draws the
 * point trail behind the value.
 */
package com.thefirmwarehub.fm1.domain.physics

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class FractalKind(val label: String) {
    LORENZ("Lorenz"),
    CLIFFORD("Clifford"),
    PENDULUM("Pendulum"),
    ENTANGLEMENT("Entangle"),
}

/** A point in the unit square, ready for a Canvas. */
data class ScopePoint(val x: Float, val y: Float)

/**
 * A stateful generator. [next] advances one step and returns a value in
 * 0..1; [trail] builds the fixed shape drawn behind it.
 */
class FractalField(val kind: FractalKind, seed: Long = 1L) {

    private var x = 0.1
    private var y = 0.0
    private var z = 0.0
    private var t = 0.0

    // Entanglement: two coupled damped oscillators.
    private var p1 = 0.9
    private var p2 = -0.6
    private var v1 = 0.0
    private var v2 = 0.0

    private val random = Random(seed)

    init {
        // A little variety between runs without making the maths unpredictable.
        if (seed != 0L) {
            x += random.nextDouble(-0.05, 0.05)
            y += random.nextDouble(-0.05, 0.05)
        }
        repeat(WARMUP) { stepRaw() }
    }

    /** Advances one step; the value is normalised to 0..1. */
    fun next(): Float = nextPair().first

    /**
     * The two outputs of an entangled pair, or the same value twice for the
     * single-state sources. The Studio maps the first to CC 1 (mod wheel) and
     * the second to CC 74 (brightness) when available.
     */
    fun nextPair(): Pair<Float, Float> {
        stepRaw()
        return when (kind) {
            FractalKind.LORENZ -> {
                val a = ((x + 22.0) / 44.0).coerceIn(0.0, 1.0).toFloat()
                val b = (z / 50.0).coerceIn(0.0, 1.0).toFloat()
                a to b
            }
            FractalKind.CLIFFORD -> {
                val a = ((x + 2.5) / 5.0).coerceIn(0.0, 1.0).toFloat()
                val b = ((y + 2.5) / 5.0).coerceIn(0.0, 1.0).toFloat()
                a to b
            }
            FractalKind.PENDULUM -> {
                val a = (0.5 + 0.45 * exp(-0.004 * t) * cos(2.1 * t)).coerceIn(0.0, 1.0).toFloat()
                val b = (0.5 + 0.45 * exp(-0.004 * t) * cos(1.3 * t + 0.7)).coerceIn(0.0, 1.0).toFloat()
                a to b
            }
            FractalKind.ENTANGLEMENT -> {
                ((p1 + 1.0) / 2.0).coerceIn(0.0, 1.0).toFloat() to
                    ((p2 + 1.0) / 2.0).coerceIn(0.0, 1.0).toFloat()
            }
        }
    }

    /** A deterministic trail of [count] points in the unit square. */
    fun trail(count: Int): List<ScopePoint> {
        val out = ArrayList<ScopePoint>(count)
        repeat(count) {
            stepRaw()
            out += when (kind) {
                FractalKind.LORENZ -> ScopePoint(
                    ((x + 22.0) / 44.0).coerceIn(0.0, 1.0).toFloat(),
                    (z / 50.0).coerceIn(0.0, 1.0).toFloat(),
                )
                FractalKind.CLIFFORD -> ScopePoint(
                    ((x + 2.5) / 5.0).coerceIn(0.0, 1.0).toFloat(),
                    ((y + 2.5) / 5.0).coerceIn(0.0, 1.0).toFloat(),
                )
                FractalKind.PENDULUM -> ScopePoint(
                    (0.5 + 0.45 * sin(2.1 * t + 0.4)).toFloat(),
                    (0.5 + 0.45 * sin(1.3 * t) * cos(0.7 * t)).toFloat(),
                )
                FractalKind.ENTANGLEMENT -> ScopePoint(
                    ((p1 + 1.0) / 2.0).coerceIn(0.0, 1.0).toFloat(),
                    ((p2 + 1.0) / 2.0).coerceIn(0.0, 1.0).toFloat(),
                )
            }
        }
        return out
    }

    private fun stepRaw() {
        when (kind) {
            FractalKind.LORENZ -> {
                val dt = 0.004
                val dx = 10.0 * (y - x)
                val dy = x * (28.0 - z) - y
                val dz = x * y - (8.0 / 3.0) * z
                x += dx * dt
                y += dy * dt
                z += dz * dt
            }
            FractalKind.CLIFFORD -> {
                val a = -1.4
                val b = 1.6
                val c = 1.0
                val d = 0.7
                val nx = sin(a * y) + c * cos(a * x)
                val ny = sin(b * x) + d * cos(b * y)
                x = nx
                y = ny
            }
            FractalKind.PENDULUM -> t += 0.035
            FractalKind.ENTANGLEMENT -> {
                val dt = 0.02
                val omega = 2.4
                val coupling = 1.1
                val damping = 0.12
                val a1 = -omega * omega * p1 + coupling * (p2 - p1) - damping * v1
                val a2 = -omega * omega * p2 + coupling * (p1 - p2) - damping * v2
                v1 += a1 * dt
                v2 += a2 * dt
                p1 += v1 * dt
                p2 += v2 * dt
            }
        }
    }

    companion object {
        private const val WARMUP = 250
    }
}

/** The physical model behind the Pendulum mode, useful on its own. */
object Physics {
    /**
     * Angle of a damped pendulum after [seconds], in radians, starting from
     * [amplitude] radians. Small-angle solution; no singularity at 0.
     */
    fun pendulumAngle(
        seconds: Double,
        lengthMetres: Double = 1.0,
        damping: Double = 0.15,
        gravity: Double = 9.81,
        amplitude: Double = 0.6,
    ): Double {
        val omega = kotlin.math.sqrt(gravity / lengthMetres)
        return amplitude * exp(-damping * seconds) * cos(omega * seconds)
    }
}
