package com.thefirmwarehub.fm1.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The byte-stream parser behind the Studio's MIDI input. */
class MidiStreamTest {

    private fun parse(vararg packets: ByteArray): List<MidiEvent> {
        val events = mutableListOf<MidiEvent>()
        val parser = MidiStreamParser { events.add(it) }
        packets.forEach(parser::feed)
        return events
    }

    @Test
    fun `notes survive packet boundaries and running status`() {
        val events = parse(
            byteArrayOf(0x90.toByte(), 60, 100),
            byteArrayOf(64, 90),                      // running status, new note
            byteArrayOf(0x80.toByte(), 60, 0),        // explicit note off
        )
        assertEquals(
            listOf(
                MidiEvent.NoteOn(0, 60, 100),
                MidiEvent.NoteOn(0, 64, 90),
                MidiEvent.NoteOff(0, 60),
            ),
            events,
        )
    }

    @Test
    fun `a split message is not emitted twice`() {
        val events = parse(byteArrayOf(0x90.toByte(), 60), byteArrayOf(100))
        assertEquals(listOf(MidiEvent.NoteOn(0, 60, 100)), events)
    }

    @Test
    fun `note on with zero velocity is a note off`() {
        assertEquals(listOf(MidiEvent.NoteOff(0, 61)), parse(byteArrayOf(0x90.toByte(), 61, 0)))
    }

    @Test
    fun `the FM-1 sends fixed velocity ninety on channel one`() {
        val events = parse(byteArrayOf(0x90.toByte(), 72, 90))
        assertEquals(MidiEvent.NoteOn(0, 72, 90), events.single())
    }

    @Test
    fun `controllers programs and bends are decoded`() {
        val events = parse(
            byteArrayOf(0xB0.toByte(), 1, 80),
            byteArrayOf(0xC0.toByte(), 5),
            byteArrayOf(0xE0.toByte(), 0, 64),        // centre
            byteArrayOf(0xE0.toByte(), 0, 96),        // up
        )
        assertEquals(
            listOf(
                MidiEvent.Control(0, 1, 80),
                MidiEvent.Program(0, 5),
                MidiEvent.PitchBend(0, 0),
                MidiEvent.PitchBend(0, 4096),
            ),
            events,
        )
    }

    @Test
    fun `realtime bytes do not break running status or sysex`() {
        val events = parse(
            byteArrayOf(0x90.toByte(), 60, 100),
            byteArrayOf(0xF8.toByte(), 64, 90),
            byteArrayOf(0xF0.toByte(), 0x43, 0x10, 0xF8.toByte(), 0x01, 0xF7.toByte()),
        )
        assertEquals(MidiEvent.NoteOn(0, 60, 100), events[0])
        assertEquals(MidiEvent.Clock, events[1])
        assertEquals(MidiEvent.NoteOn(0, 64, 90), events[2])
        assertEquals(MidiEvent.Clock, events[3])
        val sysex = events[4] as MidiEvent.SysEx
        assertTrue(sysex.bytes.contentEquals(intArrayOf(0xF0, 0x43, 0x10, 0x01, 0xF7)))
    }

    @Test
    fun `transport is recognised`() {
        val events = parse(byteArrayOf(0xFA.toByte(), 0xFB.toByte(), 0xFC.toByte()))
        assertEquals(listOf(MidiEvent.Start, MidiEvent.Continue, MidiEvent.Stop), events)
    }
}
