package com.thefirmwarehub.fm1.domain.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Session behaviour: undo/redo history, pattern slots and step counting. */
class PatternSessionTest {

    private fun pattern(name: String, hit: Boolean = true) =
        StepPattern(name, listOf(listOf(hit, false), listOf(false, hit)))

    @Test
    fun `history walks back and forward again`() {
        val history = History<String>()
        history.reset("a")
        history.push("b")
        history.push("c")

        assertEquals("c", history.current)
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)

        assertEquals("b", history.undo())
        assertEquals("a", history.undo())
        assertFalse(history.canUndo)
        assertTrue(history.canRedo)

        assertEquals("b", history.redo())
        assertEquals("c", history.redo())
        assertFalse(history.canRedo)
        assertEquals("c", history.current)
    }

    @Test
    fun `push clears the redo stack`() {
        val history = History<Int>()
        history.reset(0)
        history.push(1)
        history.push(2)
        assertEquals(1, history.undo())
        assertTrue(history.canRedo)

        history.push(3)
        assertFalse(history.canRedo)
        assertNull(history.redo())
        assertEquals(1, history.undo())
        assertEquals(0, history.undo())
        assertNull(history.undo())
    }

    @Test
    fun `the limit drops the oldest state`() {
        val history = History<Int>(limit = 2)
        history.reset(0)
        history.push(1)
        history.push(2)
        history.push(3)

        assertEquals(2, history.undo())
        assertEquals(1, history.undo())
        assertNull(history.undo())
        assertFalse(history.canUndo)
    }

    @Test
    fun `reset clears both stacks`() {
        val history = History<String>()
        history.reset("a")
        history.push("b")
        history.push("c")
        history.undo()
        assertTrue(history.canUndo)
        assertTrue(history.canRedo)

        history.reset("fresh")
        assertEquals("fresh", history.current)
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertNull(history.undo())
        assertNull(history.redo())
    }

    @Test
    fun `undo and redo at the start return null`() {
        val history = History<Int>()
        assertNull(history.current)
        assertNull(history.undo())
        assertNull(history.redo())

        history.reset(7)
        assertNull(history.undo())
        assertNull(history.redo())
        assertEquals(7, history.current)
    }

    @Test
    fun `slots fill in order then wrap to slot A`() {
        val slots = PatternSlots(capacity = 3)
        assertEquals(0, slots.save(pattern("Kick")))
        assertEquals(1, slots.save(pattern("Snare")))
        assertEquals(2, slots.save(pattern("Hat")))
        assertEquals(listOf("Kick", "Snare", "Hat"), slots.slots.map { it?.name })

        assertEquals(0, slots.save(pattern("Clap")))
        assertEquals(listOf("Clap", "Snare", "Hat"), slots.slots.map { it?.name })
        assertEquals(3, slots.slots.size)
    }

    @Test
    fun `saving fills the first slot freed by clear`() {
        val slots = PatternSlots()
        slots.save(pattern("Kick"))
        slots.save(pattern("Snare"))
        slots.clear(0)

        assertEquals(0, slots.save(pattern("Clap")))
        assertEquals("Clap", slots.load(0)?.name)
        assertEquals("Snare", slots.load(1)?.name)
    }

    @Test
    fun `load copy and clear move patterns between slots`() {
        val slots = PatternSlots()
        val kick = pattern("Kick")
        slots.save(kick)

        assertEquals(kick, slots.load(0))
        assertNull(slots.load(1))
        assertNull(slots.load(99))

        assertTrue(slots.copy(0, 2))
        assertEquals(kick, slots.load(2))
        assertFalse(slots.copy(1, 2))
        assertEquals(kick, slots.load(2))
        assertFalse(slots.copy(0, 42))

        slots.clear(0)
        assertNull(slots.load(0))
        slots.clear(99)
        assertEquals(kick, slots.load(2))
    }

    @Test
    fun `names label occupied and empty slots`() {
        val slots = PatternSlots()
        assertEquals(listOf("A · empty", "B · empty", "C · empty", "D · empty"), slots.names())

        slots.save(pattern("Kick"))
        slots.save(pattern("Snare"))
        assertEquals(listOf("A Kick", "B Snare", "C · empty", "D · empty"), slots.names())
    }

    @Test
    fun `hits counts every active step`() {
        val pattern = StepPattern(
            "Kick",
            listOf(
                listOf(true, false, true, false),
                listOf(false, false, true, true),
            ),
        )
        assertEquals(4, pattern.hits())
        assertEquals(0, StepPattern.empty("Silent").hits())
    }

    @Test
    fun `empty pattern has the requested shape`() {
        val pattern = StepPattern.empty("Blank")
        assertEquals("Blank", pattern.name)
        assertEquals(8, pattern.steps.size)
        assertTrue(pattern.steps.all { it.size == 16 })
        assertTrue(pattern.steps.flatten().none { it })

        val small = StepPattern.empty("Small", tracks = 2, steps = 4)
        assertEquals(listOf(4, 4), small.steps.map { it.size })
    }
}
