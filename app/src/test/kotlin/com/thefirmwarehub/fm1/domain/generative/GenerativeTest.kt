package com.thefirmwarehub.fm1.domain.generative

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Generative modulation sources: automata, attractors and euclid gates. */
class GenerativeTest {

    @Test
    fun `automaton is deterministic for the same seed`() {
        val a = CellularAutomaton(rule = 30, width = 32, seed = 7L)
        val b = CellularAutomaton(rule = 30, width = 32, seed = 7L)
        repeat(20) { assertEquals(a.step(), b.step()) }
        assertEquals(a.value(), b.value(), 0f)
    }

    @Test
    fun `different seeds start from different rows`() {
        val a = CellularAutomaton(rule = 30, seed = 7L)
        val b = CellularAutomaton(rule = 30, seed = 8L)
        assertNotEquals(a.row(), b.row())
        assertNotEquals(a.step(), b.step())
    }

    @Test
    fun `rule 90 draws a checkerboard from a single seed`() {
        val ca = CellularAutomaton(rule = 90, width = 32, seed = 1L)
        assertEquals(listOf(0), ca.row().live())
        for (generation in 1..15) {
            val live = ca.step().live()
            assertTrue(live.isNotEmpty())
            for (cell in live) {
                assertTrue(
                    "cell $cell at generation $generation",
                    (cell + generation) % 2 == 0,
                )
            }
            assertTrue(live.zipWithNext().none { (a, b) -> b - a == 1 })
        }
    }

    @Test
    fun `value is the live fraction and stays in range`() {
        for (rule in CellularAutomaton.CLASSIC_RULES) {
            val ca = CellularAutomaton(rule = rule, width = 33, seed = 0xABCDEFL)
            repeat(200) {
                val row = ca.step()
                val value = ca.value()
                assertTrue("rule $rule value $value", value in 0f..1f)
                assertEquals(row.count { it }.toFloat() / 33f, value, 1e-6f)
            }
        }
    }

    @Test
    fun `classic rules are the wolfram favourites`() {
        assertEquals(listOf(30, 90, 110, 150), CellularAutomaton.CLASSIC_RULES)
    }

    @Test
    fun `rule is masked to eight bits`() {
        assertEquals(30, CellularAutomaton(rule = 30 + 256, seed = 1L).rule)
    }

    @Test
    fun `edges wrap so the width is exact`() {
        val ca = CellularAutomaton(rule = 90, width = 5, seed = 1L)
        assertEquals(listOf(true, false, false, false, false), ca.row())
        assertEquals(listOf(false, true, false, false, true), ca.step())
        assertEquals(5, ca.step().size)
    }

    @Test
    fun `wide rows keep every cell`() {
        val ca = CellularAutomaton(rule = 30, width = 100, seed = -1L)
        assertEquals(100, ca.row().size)
        assertTrue(ca.row().all { it })
        assertEquals(100, ca.step().size)
    }

    @Test
    fun `attractor points stay in the unit square`() {
        for (kind in AttractorKind.entries) {
            var x = 0.1
            var y = 0.2
            repeat(500) {
                val point = Attractors.next(kind, x, y)
                assertTrue("$kind x ${point.x}", point.x in 0f..1f)
                assertTrue("$kind y ${point.y}", point.y in 0f..1f)
                x = point.x.toDouble()
                y = point.y.toDouble()
            }
        }
    }

    @Test
    fun `attractors are pure and deterministic`() {
        for (kind in AttractorKind.entries) {
            assertEquals(Attractors.next(kind, 0.3, 0.7), Attractors.next(kind, 0.3, 0.7))
        }
    }

    @Test
    fun `four pulses are four on the floor`() {
        assertEquals(listOf(0, 4, 8, 12), euclidean(16, 4).live())
    }

    @Test
    fun `three pulses are the tresillo`() {
        val pattern = euclidean(16, 3)
        assertEquals(listOf(0, 6, 11), pattern.live())
        assertEquals(3, pattern.count { it })
    }

    @Test
    fun `every pulse count spreads evenly`() {
        for (pulses in 1..15) {
            val pattern = euclidean(16, pulses)
            assertEquals(pulses, pattern.count { it })
            val hits = pattern.live()
            val gaps = hits.mapIndexed { index, at ->
                val next = if (index == hits.lastIndex) hits.first() + 16 else hits[index + 1]
                next - at
            }
            assertTrue("E(16,$pulses) gaps $gaps", gaps.max() - gaps.min() <= 1)
        }
    }

    @Test
    fun `offset rotates the euclid`() {
        assertEquals(rotate(euclidean(16, 5), 2), euclidean(16, 5, offset = 2))
    }

    @Test
    fun `rotate wraps both directions`() {
        val pattern = listOf(true, false, false, false)
        assertEquals(listOf(false, false, false, true), rotate(pattern, 1))
        assertEquals(listOf(false, true, false, false), rotate(pattern, -1))
        assertEquals(pattern, rotate(pattern, 4))
        assertEquals(emptyList<Boolean>(), rotate(emptyList(), 3))
    }

    @Test
    fun `euclid clamps its arguments`() {
        assertTrue(euclidean(16, 0).none { it })
        assertTrue(euclidean(16, 99).all { it })
        assertTrue(euclidean(0, 3).isEmpty())
    }

    /** Indexes of the true gates. */
    private fun List<Boolean>.live(): List<Int> = indices.filter { this[it] }
}
