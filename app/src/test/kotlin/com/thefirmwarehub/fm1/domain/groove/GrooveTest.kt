package com.thefirmwarehub.fm1.domain.groove

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Groovebox pattern maths. */
class GrooveTest {

    @Test
    fun `four on the floor is the four pulse euclid`() {
        val pattern = Groove.euclidean(16, 4)
        assertEquals(listOf(0, 4, 8, 12), pattern.indices.filter { pattern[it] })
    }

    @Test
    fun `three pulses spread as a tresillo`() {
        val pattern = Groove.euclidean(16, 3)
        assertEquals(listOf(0, 6, 11), pattern.indices.filter { pattern[it] })
        assertEquals(3, pattern.count { it })
    }

    @Test
    fun `euclid clamps its arguments`() {
        assertFalse(Groove.euclidean(16, 0).any { it })
        assertTrue(Groove.euclidean(16, 99).all { it })
        assertTrue(Groove.euclidean(0, 3).isEmpty())
    }

    @Test
    fun `every pulse count spreads evenly`() {
        for (p in 1..15) {
            val pattern = Groove.euclidean(16, p)
            assertEquals(p, pattern.count { it })
            val gaps = pattern.indices.filter { pattern[it] }.zipWithNext { a, b -> b - a }
            if (gaps.isNotEmpty()) {
                assertTrue("E(16,$p) gaps $gaps", gaps.max() - gaps.min() <= 1)
            }
        }
    }

    @Test
    fun `offset rotates the euclid`() {
        assertEquals(Groove.rotate(Groove.euclidean(16, 5), 2), Groove.euclidean(16, 5, offset = 2))
    }

    @Test
    fun `rotate wraps both directions`() {
        val pattern = listOf(true, false, false, false)
        assertEquals(listOf(false, false, false, true), Groove.rotate(pattern, 1))
        assertEquals(listOf(false, true, false, false), Groove.rotate(pattern, -1))
        assertEquals(pattern, Groove.rotate(pattern, 4))
    }

    @Test
    fun `dice is deterministic per seed`() {
        assertEquals(Groove.dice(8, seed = 42), Groove.dice(8, seed = 42))
    }

    @Test
    fun `dice respects the density extremes`() {
        assertTrue(Groove.dice(8, seed = 1, density = 0.0).flatten().none { it })
        assertTrue(Groove.dice(8, seed = 1, density = 1.0).flatten().all { it })
    }

    @Test
    fun `velocity accents and never clips`() {
        assertTrue(Groove.velocity(true) > Groove.velocity(false))
        assertEquals(127, Groove.velocity(true, base = 127))
        assertEquals(1, Groove.velocity(false, base = 0))
    }
}
