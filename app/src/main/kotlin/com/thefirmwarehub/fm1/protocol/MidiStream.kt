package com.thefirmwarehub.fm1.protocol

/**
 * One message from the FM-1's MIDI output, or from any controller on the same
 * USB link. The FM-1 is class-compliant, so its keys, encoders and clock all
 * arrive here as ordinary MIDI.
 */
sealed interface MidiEvent {
    val channel: Int

    data class NoteOn(override val channel: Int, val note: Int, val velocity: Int) : MidiEvent
    data class NoteOff(override val channel: Int, val note: Int) : MidiEvent
    data class Control(override val channel: Int, val controller: Int, val value: Int) : MidiEvent
    data class Program(override val channel: Int, val program: Int) : MidiEvent

    /** Bend in the MIDI range, -8192 (down) .. 8191 (up). */
    data class PitchBend(override val channel: Int, val value: Int) : MidiEvent
    data class Aftertouch(override val channel: Int, val note: Int, val pressure: Int) : MidiEvent
    data class ChannelPressure(override val channel: Int, val pressure: Int) : MidiEvent
    data class SysEx(val bytes: IntArray) : MidiEvent {
        override val channel: Int get() = 0
    }

    data object Clock : MidiEvent {
        override val channel: Int get() = 0
    }

    data object Start : MidiEvent {
        override val channel: Int get() = 0
    }

    data object Continue : MidiEvent {
        override val channel: Int get() = 0
    }

    data object Stop : MidiEvent {
        override val channel: Int get() = 0
    }
}

/**
 * A byte-stream MIDI parser: USB packets do not respect message boundaries, and
 * a device may use running status, so bytes are accumulated until a complete
 * message can be emitted. Realtime bytes (clock, start, stop) are recognised
 * anywhere, including inside a SysEx.
 *
 * Pure Kotlin so the parser is unit-tested without a device.
 */
class MidiStreamParser(
    private val onEvent: (MidiEvent) -> Unit,
) {
    private var status = 0
    private val data = IntArray(2)
    private var count = 0
    private var expected = 0
    private val sysex = ArrayList<Int>(64)

    fun feed(packet: ByteArray) {
        for (b in packet) feed(b.toInt() and 0xFF)
    }

    fun feed(byte: Int) {
        val b = byte and 0xFF

        // Realtime may be interleaved with any other message, even SysEx.
        if (b >= 0xF8) {
            when (b) {
                0xF8 -> onEvent(MidiEvent.Clock)
                0xFA -> onEvent(MidiEvent.Start)
                0xFB -> onEvent(MidiEvent.Continue)
                0xFC -> onEvent(MidiEvent.Stop)
                // 0xF9, 0xFD, 0xFE (active sensing), 0xFF: no musical meaning here.
            }
            return
        }

        if (b and 0x80 != 0) {
            when (b) {
                0xF0 -> {
                    status = 0xF0
                    sysex.clear()
                    sysex.add(0xF0)
                    count = 0
                    expected = 0
                }
                0xF7 -> {
                    if (status == 0xF0 && sysex.size > 1) {
                        sysex.add(0xF7)
                        onEvent(MidiEvent.SysEx(sysex.toIntArray()))
                    }
                    sysex.clear()
                    status = 0
                    count = 0
                    expected = 0
                }
                0xF1, 0xF3 -> startSystem(1)
                0xF2 -> startSystem(2)
                0xF4, 0xF5, 0xF6 -> startSystem(0)
                else -> startChannel(b)
            }
            return
        }

        // Data byte.
        if (status == 0xF0) {
            if (sysex.size < MAX_SYSEX) sysex.add(b)
            return
        }
        if (status == 0 || expected == 0) return
        data[count++] = b
        if (count == expected) {
            emitChannel()
            count = 0
        }
    }

    /** Abandons a partial message (called when the link is re-opened). */
    fun reset() {
        status = 0
        count = 0
        expected = 0
        sysex.clear()
    }

    private fun startSystem(length: Int) {
        status = 0
        count = 0
        expected = 0
        // Song select / song position / MTC quarter frame carry data we ignore.
        // Status is cleared so their data bytes are not mistaken for running
        // status; they are dropped until the next status byte.
    }

    private fun startChannel(s: Int) {
        status = s
        count = 0
        expected = when (s and 0xF0) {
            0xC0, 0xD0 -> 1
            else -> 2
        }
    }

    private fun emitChannel() {
        val channel = status and 0x0F
        when (status and 0xF0) {
            0x80 -> onEvent(MidiEvent.NoteOff(channel, data[0]))
            0x90 -> if (data[1] == 0) {
                onEvent(MidiEvent.NoteOff(channel, data[0]))
            } else {
                onEvent(MidiEvent.NoteOn(channel, data[0], data[1]))
            }
            0xA0 -> onEvent(MidiEvent.Aftertouch(channel, data[0], data[1]))
            0xB0 -> onEvent(MidiEvent.Control(channel, data[0], data[1]))
            0xC0 -> onEvent(MidiEvent.Program(channel, data[0]))
            0xD0 -> onEvent(MidiEvent.ChannelPressure(channel, data[0]))
            0xE0 -> onEvent(
                MidiEvent.PitchBend(channel, ((data[1] shl 7) or data[0]) - 8192),
            )
        }
    }

    companion object {
        /** Identity replies are tiny; this only guards against runaway input. */
        const val MAX_SYSEX = 4096
    }
}
