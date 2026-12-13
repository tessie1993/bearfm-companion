package com.thefirmwarehub.fm1.domain.poly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Polyrhythm ring geometry and trigger maths. */
class PolyrhythmTest {

    private fun assertPhases(expected: List<Double>, poly: Polyrhythm, rotation: Double) {
        val actual = poly.dots(rotation).map { it.phase }
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (want, got) -> assertEquals(want, got, 1e-9) }
    }

    @Test
    fun `a four pulse ring spaces its dots a quarter turn apart`() {
        val poly = Polyrhythm(listOf(PolyRing(4)))
        assertPhases(listOf(0.0, 0.25, 0.5, 0.75), poly, 0.0)
        assertPhases(listOf(0.25, 0.5, 0.75, 0.0), poly, 0.25)
    }

    @Test
    fun `dots wrap below one`() {
        val poly = Polyrhythm(listOf(PolyRing(3)))
        val dots = poly.dots(0.9)
        assertEquals(3, dots.size)
        assertTrue(dots.all { it.phase >= 0.0 && it.phase < 1.0 })
        assertEquals(0.9, dots[0].phase, 1e-9)
    }

    @Test
    fun `muted rings produce no dots`() {
        val poly = Polyrhythm(listOf(PolyRing(4, muted = true), PolyRing(3)))
        val dots = poly.dots(0.0)
        assertEquals(3, dots.size)
        assertTrue(dots.all { it.ring == 1 })
    }

    @Test
    fun `note offsets shift the note and clamp to midi`() {
        val poly = Polyrhythm(
            listOf(
                PolyRing(1, noteOffset = 5),
                PolyRing(1, noteOffset = -10),
                PolyRing(1, noteOffset = 100),
                PolyRing(1, noteOffset = -100),
            ),
            baseNote = 60,
        )
        assertEquals(listOf(65, 50, 127, 0), poly.dots(0.0).map { it.note })
    }

    @Test
    fun `a four ring wrapping from 0_9 to 0_1 fires exactly one dot`() {
        val poly = Polyrhythm(listOf(PolyRing(4)))
        val fired = poly.triggers(0.9, 0.1)
        assertEquals(1, fired.size)
        assertEquals(0, fired[0].ring)
        assertEquals(0, fired[0].index)
        assertEquals(0.1, fired[0].phase, 1e-9)
    }

    @Test
    fun `no wrap fires nothing`() {
        val poly = Polyrhythm(listOf(PolyRing(4), PolyRing(3)))
        assertTrue(poly.triggers(0.1, 0.15).isEmpty())
        assertTrue(poly.triggers(0.2, 0.2).isEmpty())
    }

    @Test
    fun `a full loop fires every dot once`() {
        val poly = Polyrhythm(listOf(PolyRing(4), PolyRing(3)))
        val fired = poly.triggers(0.0, 1.0)
        assertEquals(7, fired.size)
        assertEquals(7, fired.map { it.ring to it.index }.toSet().size)
    }

    @Test
    fun `reversed rotation fires on the backward wrap`() {
        val poly = Polyrhythm(listOf(PolyRing(4)))
        val fired = poly.triggers(0.1, 0.9)
        assertEquals(1, fired.size)
        assertEquals(0, fired[0].index)
        assertEquals(0.9, fired[0].phase, 1e-9)
    }

    @Test
    fun `density counts only unmuted pulses`() {
        val poly = Polyrhythm(listOf(PolyRing(4), PolyRing(3, muted = true), PolyRing(5)))
        assertEquals(3, poly.ringCount())
        assertEquals(9, poly.density())
    }

    @Test
    fun `pulse counts clamp to the supported range`() {
        assertEquals(1, PolyRing(0).activePulses)
        assertEquals(32, PolyRing(99).activePulses)
        assertEquals(1, Polyrhythm(listOf(PolyRing(0))).dots(0.0).size)
        assertEquals(32, Polyrhythm(listOf(PolyRing(40))).dots(0.0).size)
    }
}
