/*
 * Groovebox maths: the drum lanes, euclidean fills and pattern generators.
 * Pure Kotlin so the step logic is unit-tested without a device.
 */
package com.thefirmwarehub.fm1.domain.groove

/** The eight drum lanes of the groovebox, mapped to GM drum notes. */
enum class Drum(val label: String, val short: String, val note: Int) {
    KICK("Kick", "BD", 36),
    SNARE("Snare", "SD", 38),
    CLOSED_HAT("Closed hat", "CH", 42),
    OPEN_HAT("Open hat", "OH", 46),
    CLAP("Clap", "CP", 39),
    LOW_TOM("Low tom", "LT", 45),
    HIGH_TOM("High tom", "HT", 50),
    PERC("Perc", "PC", 56),
}

/** One drum lane: its instrument, sixteen steps and a mute. */
data class GrooveTrack(
    val drum: Drum,
    val steps: List<Boolean> = List(Groove.STEPS) { false },
    val mute: Boolean = false,
)

object Groove {
    const val STEPS = 16

    /**
     * Euclidean rhythm: [pulses] hits spread as evenly as possible over
     * [steps], starting at [offset]. E(16, 4) is four-on-the-floor, E(16, 3)
     * is the tresillo.
     */
    fun euclidean(steps: Int = STEPS, pulses: Int, offset: Int = 0): List<Boolean> {
        if (steps <= 0) return emptyList()
        val p = pulses.coerceIn(0, steps)
        return List(steps) { i ->
            val at = (i + offset).mod(steps)
            at * p % steps < p
        }
    }

    /** Rotates a pattern left by [by] steps (right when negative). */
    fun rotate(pattern: List<Boolean>, by: Int): List<Boolean> {
        if (pattern.isEmpty()) return pattern
        val n = by.mod(pattern.size)
        return pattern.drop(n) + pattern.take(n)
    }

    /**
     * A weighted random pattern for [tracks] lanes: downbeats are likelier,
     * the kick lane extra so. The same [seed] always yields the same groove.
     */
    fun dice(tracks: Int, seed: Long, density: Double = 0.25): List<List<Boolean>> {
        val random = kotlin.random.Random(seed)
        return List(tracks) { track ->
            List(STEPS) { step ->
                val weight = when {
                    step % 4 == 0 -> density * 1.8
                    track == 0 -> density * 1.2
                    else -> density
                }
                random.nextDouble() < weight
            }
        }
    }

    /** Velocity for a step; accents are louder but never clip past MIDI. */
    fun velocity(accent: Boolean, base: Int = 100): Int =
        (if (accent) base + 27 else base).coerceIn(1, 127)
}
