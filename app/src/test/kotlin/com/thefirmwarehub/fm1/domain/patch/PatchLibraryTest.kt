package com.thefirmwarehub.fm1.domain.patch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Patch-bay model, JSON codec and tidy-up helpers. */
class PatchLibraryTest {

    private val patch = StudioPatch(
        name = "Test Patch",
        cables = listOf(
            PatchCable("LFO 1", target = 12, depth = 62),
            PatchCable("Envelope", target = 99, depth = 0, on = false),
        ),
        lfo1Wave = "SQUARE",
        lfo1Rate = 7,
        macros = listOf(0, 32, 64, 127),
    )

    @Test
    fun `encode and decode round-trip a patch`() {
        assertEquals(patch, PatchLibrary.decode(PatchLibrary.encode(patch)))
    }

    @Test
    fun `encoded json is pretty printed and keeps defaults`() {
        val json = PatchLibrary.encode(StudioPatch("Defaults"))
        assertTrue(json.contains("\n"))
        assertTrue(json.contains("\"lfo1Wave\""))
        assertTrue(json.contains("\"SINE\""))
        assertTrue(json.contains("\"macros\""))
    }

    @Test
    fun `unknown json keys are ignored`() {
        val json = """{"name":"Future","cables":[],"warpDrive":9,"nested":{"x":1}}"""
        val decoded = PatchLibrary.decode(json)
        assertEquals("Future", decoded?.name)
        assertEquals(emptyList<PatchCable>(), decoded?.cables)
    }

    @Test
    fun `malformed json decodes to null`() {
        assertNull(PatchLibrary.decode("{ not json"))
        assertNull(PatchLibrary.decode("""{"name": 42}"""))
        assertNull(PatchLibrary.decode(""))
    }

    @Test
    fun `built-in patches are named uniquely and carry cables`() {
        assertTrue(PatchLibrary.builtIn.size >= 4)
        val names = PatchLibrary.builtIn.map { it.name }
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.all { it.isNotBlank() })
        assertTrue(PatchLibrary.builtIn.all { it.cables.size in 2..4 })
    }

    @Test
    fun `sanitize clamps out-of-range cables and macros`() {
        val wild = StudioPatch(
            name = "Wild",
            cables = listOf(
                PatchCable("LFO 1", target = 200, depth = 140),
                PatchCable("LFO 2", target = -4, depth = -20),
            ),
            macros = listOf(-1, 64, 300),
        )
        val tidy = PatchLibrary.sanitize(wild)
        assertEquals(listOf(127, 0), tidy.cables.map { it.target })
        assertEquals(listOf(100, 0), tidy.cables.map { it.depth })
        assertEquals(listOf(0, 64, 127), tidy.macros)
        assertEquals("Wild", tidy.name)
    }

    @Test
    fun `cable clamped keeps target and depth in range`() {
        val cable = PatchCable("Macro 1", target = 999, depth = -1).clamped()
        assertEquals(127, cable.target)
        assertEquals(0, cable.depth)
        assertEquals("Macro 1", cable.source)
        assertTrue(cable.on)
    }

    @Test
    fun `rename trims and rejects blank names`() {
        assertEquals("Bassline", PatchLibrary.rename(patch, "  Bassline  ").name)
        assertEquals(patch.name, PatchLibrary.rename(patch, "   ").name)
        assertEquals(patch.name, PatchLibrary.rename(patch, "").name)
    }

    @Test
    fun `rename keeps the rest of the patch`() {
        assertEquals(patch.copy(name = "Renamed"), PatchLibrary.rename(patch, "Renamed"))
    }

    @Test
    fun `empty patch round-trips`() {
        val empty = StudioPatch("Empty")
        val decoded = PatchLibrary.decode(PatchLibrary.encode(empty))
        assertEquals(empty, decoded)
        assertEquals(emptyList<PatchCable>(), decoded?.cables)
        assertEquals(List(4) { 64 }, decoded?.macros)
    }
}
