package com.thefirmwarehub.fm1.domain.play

import com.thefirmwarehub.fm1.domain.music.Scale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Play-along maths: arp cycles, chord memory, scale lock and the patch bay. */
class PlayTest {

    @Test
    fun `up plays the held notes over every octave`() {
        val cycle = Play.arpCycle(listOf(64, 60, 67), octaves = 2, ArpMode.UP)
        assertEquals(listOf(60, 64, 67, 72, 76, 79), cycle)
    }

    @Test
    fun `down is the reverse of up`() {
        assertEquals(
            Play.arpCycle(listOf(60, 64, 67), 2, ArpMode.UP).asReversed(),
            Play.arpCycle(listOf(60, 64, 67), 2, ArpMode.DOWN),
        )
    }

    @Test
    fun `up down does not repeat the endpoints`() {
        val cycle = Play.arpCycle(listOf(60, 64, 67, 72), 1, ArpMode.UPDOWN)
        assertEquals(listOf(60, 64, 67, 72, 67, 64), cycle)
    }

    @Test
    fun `down up starts at the top`() {
        val cycle = Play.arpCycle(listOf(60, 64, 67, 72), 1, ArpMode.DOWNUP)
        assertEquals(listOf(72, 67, 64, 60, 64, 67), cycle)
    }

    @Test
    fun `as played keeps the order of the chord`() {
        assertEquals(
            listOf(67, 60, 64),
            Play.arpCycle(listOf(67, 60, 64), 1, ArpMode.AS_PLAYED),
        )
    }

    @Test
    fun `random uses every note exactly once per cycle`() {
        val cycle = Play.arpCycle(listOf(60, 64, 67), 2, ArpMode.RANDOM, Random(7))
        assertEquals(listOf(60, 64, 67, 72, 76, 79), cycle.sorted())
    }

    @Test
    fun `octaves are clamped and notes never exceed midi`() {
        val cycle = Play.arpCycle(listOf(120, 127), 4, ArpMode.UP)
        assertTrue(cycle.all { it in 0..127 })
        assertEquals(127, cycle.first { it == 127 })
    }

    @Test
    fun `an empty hold yields no arp steps`() {
        assertTrue(Play.arpCycle(emptyList(), 2, ArpMode.UP).isEmpty())
    }

    @Test
    fun `scale lock folds a chromatic key into the mode`() {
        // C# in C major is quantised to C or D, and the choice is stable.
        val locked = Play.lock(61, locked = true, rootPc = 0, scale = Scale.MAJOR)
        assertEquals(60, locked)
        assertEquals(61, Play.lock(61, locked = false, rootPc = 0, scale = Scale.MAJOR))
    }

    @Test
    fun `a triad is diatonic rather than a fixed shape`() {
        // D in C major: D F A (minor), not D F# A.
        assertEquals(
            listOf(62, 65, 69),
            Play.chordNotes(62, ChordMode.TRIAD, rootPc = 0, scale = Scale.MAJOR, locked = false),
        )
        // C in C major: C E G.
        assertEquals(
            listOf(60, 64, 67),
            Play.chordNotes(60, ChordMode.TRIAD, rootPc = 0, scale = Scale.MAJOR, locked = false),
        )
    }

    @Test
    fun `a seventh adds the diatonic fourth`() {
        assertEquals(
            listOf(60, 64, 67, 71),
            Play.chordNotes(60, ChordMode.SEVENTH, rootPc = 0, scale = Scale.MAJOR, locked = false),
        )
    }

    @Test
    fun `power and octave chords are fixed intervals`() {
        assertEquals(listOf(60, 67, 72), Play.chordNotes(60, ChordMode.POWER, 0, Scale.MAJOR, false))
        assertEquals(listOf(60, 72), Play.chordNotes(60, ChordMode.OCTAVE, 0, Scale.MAJOR, false))
        assertEquals(listOf(60), Play.chordNotes(60, ChordMode.OFF, 0, Scale.MAJOR, false))
    }

    @Test
    fun `a locked chord is built on the quantised key`() {
        assertEquals(
            Play.chordNotes(60, ChordMode.TRIAD, 0, Scale.MAJOR, false),
            Play.chordNotes(61, ChordMode.TRIAD, 0, Scale.MAJOR, true),
        )
    }

    @Test
    fun `lfo waves stay in range and hit their extremes`() {
        for (wave in LfoWave.entries) {
            for (i in 0..100) {
                val v = Play.lfo(wave, i / 100.0)
                assertTrue("$wave at $i was $v", v in 0f..1f)
            }
        }
        assertEquals(1f, Play.lfo(LfoWave.SQUARE, 0.1), 0.001f)
        assertEquals(0f, Play.lfo(LfoWave.SQUARE, 0.6), 0.001f)
        assertEquals(0.5f, Play.lfo(LfoWave.SAW, 0.5), 0.001f)
    }

    @Test
    fun `depth scales the cc value`() {
        assertEquals(0, Play.cc(0f, 100))
        assertEquals(127, Play.cc(1f, 100))
        assertEquals(63, Play.cc(1f, 50))
        assertEquals(0, Play.cc(0.5f, 0))
        assertNotEquals(0, Play.cc(0.5f, 100))
    }
}
