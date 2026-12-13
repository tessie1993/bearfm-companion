package com.thefirmwarehub.fm1.domain

import com.thefirmwarehub.fm1.domain.fm.Dx7
import com.thefirmwarehub.fm1.domain.fm.VoiceLibrary
import com.thefirmwarehub.fm1.domain.music.Scale
import com.thefirmwarehub.fm1.domain.music.Theory
import com.thefirmwarehub.fm1.domain.physics.FractalField
import com.thefirmwarehub.fm1.domain.physics.FractalKind
import com.thefirmwarehub.fm1.domain.physics.Physics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The Studio's pure maths: the DX7 voice codec, the voice bank and theory/physics helpers. */
class StudioDomainTest {

    // ---- DX7 layout -------------------------------------------------------

    @Test
    fun `vcEd layout matches the DX7 spec`() {
        assertEquals(0, Dx7.paramIndex(6, "R1"))
        assertEquals(121, Dx7.paramIndex(1, "OL"))
        assertEquals(105, Dx7.paramIndex(1, "R1"))
        assertEquals(Dx7.ALG, Dx7.paramIndex(null, "ALG"))
        assertEquals(Dx7.FB, Dx7.paramIndex(null, "FB"))
        assertEquals("OP1.R1", Dx7.paramName(105))
        assertEquals("OP6.R1", Dx7.paramName(0))
        assertEquals("ALG", Dx7.paramName(134))
        assertEquals("OPMASK", Dx7.paramName(155))
    }

    @Test
    fun `parameters clamp to their DX7 maxima`() {
        assertEquals(31, Dx7.maxOf(Dx7.ALG))
        assertEquals(7, Dx7.maxOf(Dx7.FB))
        assertEquals(48, Dx7.maxOf(144))
        assertEquals(127, Dx7.maxOf(150))
        assertEquals(63, Dx7.maxOf(155))

        val wild = IntArray(Dx7.SIZE) { 999 }
        val clamped = Dx7.clamp(wild)
        assertTrue(clamped.take(145).all { it >= 0 })
        assertEquals(31, clamped[Dx7.ALG])
        assertEquals(7, clamped[Dx7.FB])
        assertEquals(48, clamped[Dx7.paramIndex(null, "TRNP")])
    }

    @Test
    fun `names round-trip and clean to the ten character field`() {
        val v = Dx7.initVoice("A very long voice name")
        assertEquals("A very lon", Dx7.name(v))
        Dx7.setName(v, "Caf\u00e9\u0001")
        assertEquals("Caf", Dx7.name(v))
        assertEquals(155, v.size)
    }

    @Test
    fun `init voice is the DX7 init patch`() {
        val v = Dx7.initVoice()
        assertEquals("INIT VOICE", Dx7.name(v))
        assertEquals(0, v[Dx7.ALG])
        assertEquals(0, v[Dx7.FB])
        assertEquals(99, v[Dx7.paramIndex(1, "OL")])
        assertEquals(0, v[Dx7.paramIndex(2, "OL")])
        assertEquals(24, v[Dx7.paramIndex(null, "TRNP")])
    }

    @Test
    fun `there are thirty-two algorithms with the right carriers`() {
        assertEquals(32, Dx7.ALGS.size)
        assertEquals(listOf(1, 3), Dx7.ALGS[0].carriers)
        assertEquals(listOf(1, 3), Dx7.ALGS[1].carriers)
        assertEquals(listOf(1, 4, 5), Dx7.ALGS[18].carriers)
        assertEquals((1..6).toList(), Dx7.ALGS[31].carriers)
        assertTrue(Dx7.ALGS[31].edges.isEmpty())
        assertNull(Dx7.brightMean(31, IntArray(6) { 99 }))
    }

    @Test
    fun `parameter sysex is a seven byte DX7 message`() {
        val msg = Dx7.paramSysex(134, 5)
        assertEquals(0xF0, msg[0])
        assertEquals(0x43, msg[1])
        assertEquals(0x10, msg[2])
        assertEquals(1, msg[3])
        assertEquals(6, msg[4])
        assertEquals(5, msg[5])
        assertEquals(0xF7, msg[6])
        assertEquals(7, msg.size)
        assertEquals(122, Dx7.checksum(intArrayOf(1, 2, 3)))
    }

    @Test
    fun `brightness moves modulators and leaves carriers alone`() {
        val levels = intArrayOf(80, 20, 60, 30, 70, 40)   // algorithm 1: carriers 1 and 3
        val bright = Dx7.brighten(0, levels, 127)
        assertEquals(levels[0], bright[0])
        assertEquals(levels[2], bright[2])
        for (i in listOf(1, 3, 4, 5)) {
            assertTrue("op ${i + 1} should open up", bright[i] >= levels[i])
        }
        val dark = Dx7.brighten(0, levels, 0)
        for (i in listOf(1, 3, 4, 5)) {
            assertTrue("op ${i + 1} should close down", dark[i] <= levels[i])
        }
        assertEquals(0, dark[1])
    }

    @Test
    fun `brightness keeps the mean it is given`() {
        val levels = intArrayOf(80, 20, 60, 30, 70, 40)
        val mean = Dx7.brightMean(0, levels)!!
        // v whose target level is the existing mean: the voice must not move.
        val v = Math.round(mean * 127 / 99.0).toInt()
        val same = Dx7.brighten(0, levels, v)
        assertTrue(same.contentEquals(levels))
    }

    @Test
    fun `operator levels and ratios are readable`() {
        val v = Dx7.initVoice()
        Dx7.setOpLevel(v, 3, 55)
        Dx7.setOpRatio(v, 2, 7, 50, 6)
        val levels = Dx7.opLevels(v)
        assertEquals(55, levels[2])
        assertEquals(7, v[Dx7.paramIndex(2, "FC")])
        assertEquals(50, v[Dx7.paramIndex(2, "FF")])
        assertEquals(6, v[Dx7.paramIndex(2, "DT")])
        assertEquals("×10.50", Dx7.freqLabel(v, 2))
    }

    // ---- voice bank -------------------------------------------------------

    @Test
    fun `the factory bank is well formed and clamped`() {
        assertTrue(VoiceLibrary.presets.size >= 6)
        for (preset in VoiceLibrary.presets) {
            val voice = preset.voice
            assertEquals(155, voice.size)
            assertTrue(Dx7.clamp(voice).contentEquals(voice))
            assertEquals(preset.name, Dx7.name(voice))
            assertTrue(voice[Dx7.ALG] in 0..31)
            assertTrue(voice[Dx7.FB] in 0..7)
        }
        val names = VoiceLibrary.presets.map { it.name }
        assertEquals(names.distinct(), names)
    }

    @Test
    fun `mutation stays inside the DX7 ranges`() {
        val base = VoiceLibrary.presets[1].voice
        repeat(20) { seed ->
            val mutant = VoiceLibrary.mutate(base, kotlin.random.Random(seed.toLong()))
            assertEquals(155, mutant.size)
            assertTrue(Dx7.clamp(mutant).contentEquals(mutant))
            assertTrue("a mutation should change something", mutant.count { it != base[it] } > 0)
        }
    }

    // ---- theory -----------------------------------------------------------

    @Test
    fun `note maths uses C4 = 60`() {
        assertEquals(60, Theory.midi(0, 4, 0))
        assertEquals(69, Theory.midi(9, 4, 0))
        assertEquals("C4", Theory.noteName(60))
        assertEquals("F#3", Theory.noteName(54))
    }

    @Test
    fun `scale degrees wrap by octave`() {
        assertEquals(60, Theory.scaleMidi(0, Scale.MAJOR, 4, 0))
        assertEquals(72, Theory.scaleMidi(0, Scale.MAJOR, 4, 7))
        assertEquals(74, Theory.scaleMidi(0, Scale.MAJOR, 4, 8))
        assertEquals(70, Theory.scaleMidi(0, Scale.MINOR, 4, 6))
    }

    @Test
    fun `quantisation snaps to the nearest scale note`() {
        assertEquals(60, Theory.quantize(61, 0, Scale.MAJOR))
        assertEquals(62, Theory.quantize(63, 0, Scale.MAJOR))
        assertEquals(67, Theory.quantize(67, 0, Scale.MAJOR))
        assertTrue(Theory.inScale(67, 0, Scale.MAJOR))
        assertFalse(Theory.inScale(68, 0, Scale.MAJOR))
    }

    @Test
    fun `diatonic triads spell the right chords`() {
        assertEquals(listOf(60, 64, 67), Theory.chordMidi(0, Scale.MAJOR, 4, 0))
        assertEquals(listOf(62, 65, 69), Theory.chordMidi(0, Scale.MAJOR, 4, 1))
        assertEquals("C", Theory.chordLabel(0, Scale.MAJOR, 0))
        assertEquals("Am", Theory.chordLabel(0, Scale.MAJOR, 5))
        assertEquals("G", Theory.chordLabel(0, Scale.MAJOR, 4))
        assertEquals("Bdim", Theory.chordLabel(0, Scale.MAJOR, 6))
    }

    @Test
    fun `pads offer I IV V vi in major and i iv v VI in minor`() {
        val major = Theory.pads(0, Scale.MAJOR, 4)
        assertEquals(listOf("I", "IV", "V", "vi"), major.map { it.roman })
        assertEquals(listOf("C", "F", "G", "Am"), major.map { it.label })
        assertEquals(listOf(0, 3, 4, 5), major.map { it.degree })

        val minor = Theory.pads(9, Scale.MINOR, 4)
        assertEquals(listOf("i", "iv", "v", "VI"), minor.map { it.roman })
        assertEquals("Am", minor[0].label)
        assertEquals("Dm", minor[1].label)
        assertEquals("Em", minor[2].label)
        assertEquals("F", minor[3].label)
    }

    // ---- physics modulation ----------------------------------------------

    @Test
    fun `fractal trails stay in the unit square and are deterministic`() {
        for (kind in FractalKind.entries) {
            val a = FractalField(kind, seed = 7L).trail(120)
            val b = FractalField(kind, seed = 7L).trail(120)
            assertEquals(120, a.size)
            assertEquals(a, b)
            assertTrue(a.all { it.x in 0f..1f && it.y in 0f..1f })
        }
    }

    @Test
    fun `fractal outputs cover the range`() {
        for (kind in FractalKind.entries) {
            val field = FractalField(kind, seed = 3L)
            val values = List(400) { field.nextPair() }
            assertTrue(values.all { (x, y) -> x in 0f..1f && y in 0f..1f })
            assertTrue("${kind.label} should not be constant", values.map { it.first }.distinct().size > 10)
        }
    }

    @Test
    fun `damped pendulum starts at its amplitude and decays`() {
        val start = Physics.pendulumAngle(0.0, amplitude = 0.6)
        assertEquals(0.6, start, 1e-12)
        val later = (1..20).map { Physics.pendulumAngle(it * 0.25, damping = 0.15) }
        assertTrue(later.all { abs(it) < 0.6 })
        assertTrue(abs(later.last()) < abs(later.first()))
    }
}
