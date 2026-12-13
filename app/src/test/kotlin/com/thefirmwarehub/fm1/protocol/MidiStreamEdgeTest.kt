package com.thefirmwarehub.fm1.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Edge cases of the byte-stream parser that the main suite does not pin down. */
class MidiStreamEdgeTest {

    private fun parse(vararg packets: ByteArray): List<MidiEvent> {
        val events = mutableListOf<MidiEvent>()
        val parser = MidiStreamParser { events.add(it) }
        packets.forEach(parser::feed)
        return events
    }

    @Test
    fun `a message fed one byte at a time emits exactly one event`() {
        val events = mutableListOf<MidiEvent>()
        val parser = MidiStreamParser { events.add(it) }
        byteArrayOf(0x90.toByte(), 60, 100).forEach { parser.feed(it.toInt()) }
        assertEquals(listOf(MidiEvent.NoteOn(0, 60, 100)), events)
    }

    @Test
    fun `realtime bytes inside running status data do not break the message`() {
        val events = parse(
            byteArrayOf(0x90.toByte(), 60, 0xF8.toByte(), 100), // clock between note and velocity
            byteArrayOf(64, 0xFA.toByte(), 90),                 // running status, start mid-message
        )
        assertEquals(
            listOf(
                MidiEvent.Clock,
                MidiEvent.NoteOn(0, 60, 100),
                MidiEvent.Start,
                MidiEvent.NoteOn(0, 64, 90),
            ),
            events,
        )
    }

    @Test
    fun `a new status byte aborts a partial message`() {
        val events = parse(byteArrayOf(0x90.toByte(), 60, 0xB0.toByte(), 7, 100))
        assertEquals(listOf(MidiEvent.Control(0, 7, 100)), events)
    }

    @Test
    fun `a sysex aborted by a new status byte is not emitted`() {
        val events = parse(byteArrayOf(0xF0.toByte(), 0x43, 0x10, 0x90.toByte(), 60, 100))
        assertEquals(listOf(MidiEvent.NoteOn(0, 60, 100)), events)
    }

    @Test
    fun `an oversized sysex is capped at MAX_SYSEX`() {
        val events = mutableListOf<MidiEvent>()
        val parser = MidiStreamParser { events.add(it) }
        parser.feed(0xF0)
        repeat(MidiStreamParser.MAX_SYSEX * 2) { parser.feed(0x01) }
        parser.feed(0xF7)

        val sysex = events.single() as MidiEvent.SysEx
        // The buffer holds 0xF0 plus at most MAX_SYSEX - 1 data bytes; 0xF7 is then appended.
        assertEquals(MidiStreamParser.MAX_SYSEX + 1, sysex.bytes.size)
        assertEquals(0xF0, sysex.bytes.first())
        assertEquals(0xF7, sysex.bytes.last())
    }

    @Test
    fun `system common data bytes are not mistaken for running status`() {
        val events = parse(
            byteArrayOf(0x90.toByte(), 60, 100),
            byteArrayOf(0xF1.toByte(), 1),      // MTC quarter frame: one ignored data byte
            byteArrayOf(0xF2.toByte(), 2, 3),   // song position: two ignored data bytes
            byteArrayOf(0xF3.toByte(), 4),      // song select: one ignored data byte
        )
        // None of 1, 2, 3, 4 may complete a running-status note on.
        assertEquals(listOf(MidiEvent.NoteOn(0, 60, 100)), events)
    }

    @Test
    fun `aftertouch takes two data bytes and channel pressure one`() {
        val events = parse(
            byteArrayOf(0xA3.toByte(), 60, 70),
            byteArrayOf(0xD5.toByte(), 80, 90), // one byte per message, so 90 is a second pressure
        )
        assertEquals(
            listOf(
                MidiEvent.Aftertouch(3, 60, 70),
                MidiEvent.ChannelPressure(5, 80),
                MidiEvent.ChannelPressure(5, 90),
            ),
            events,
        )
    }

    @Test
    fun `pitch bend extremes decode to minus 8192 and 8191`() {
        val events = parse(
            byteArrayOf(0xE0.toByte(), 0, 0),
            byteArrayOf(0xE0.toByte(), 127, 127),
        )
        assertEquals(
            listOf(MidiEvent.PitchBend(0, -8192), MidiEvent.PitchBend(0, 8191)),
            events,
        )
    }

    @Test
    fun `active sensing and reset realtime bytes are dropped`() {
        val events = parse(
            byteArrayOf(0x90.toByte(), 60, 0xFE.toByte(), 0xFF.toByte(), 100),
            byteArrayOf(0xF0.toByte(), 0x43, 0xFE.toByte(), 0xFF.toByte(), 0xF7.toByte()),
        )
        assertEquals(2, events.size)
        assertEquals(MidiEvent.NoteOn(0, 60, 100), events[0])
        val sysex = events[1] as MidiEvent.SysEx
        assertTrue(sysex.bytes.contentEquals(intArrayOf(0xF0, 0x43, 0xF7)))
    }
}
