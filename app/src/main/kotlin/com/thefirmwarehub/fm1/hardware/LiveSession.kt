package com.thefirmwarehub.fm1.hardware

import com.thefirmwarehub.fm1.domain.fm.Dx7
import com.thefirmwarehub.fm1.protocol.MidiEvent
import com.thefirmwarehub.fm1.protocol.MidiStreamParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The Studio's live USB-MIDI link. Unlike [FeluccaUpdater] this link stays open
 * for playing: notes, controllers and DX7 parameter changes go out on it, and
 * the identity handshake tells us which firmware is answering.
 *
 * Only one owner may hold the FM-1's input port, so connecting here closes the
 * updater's link, and anything that flashes calls [disconnect] first.
 */
@Singleton
class LiveSession @Inject constructor(
    private val transport: MidiTransport,
    private val updater: FeluccaUpdater,
) {
    data class State(
        val connected: Boolean = false,
        val identity: String? = null,
        val port: String? = null,
        val busy: Boolean = false,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var listenJob: Job? = null

    /** Every message the FM-1 (or a controller on the link) sends. */
    private val _events = MutableSharedFlow<MidiEvent>(extraBufferCapacity = 256)
    val events: SharedFlow<MidiEvent> = _events.asSharedFlow()

    /** Notes held on the FM-1's own keys, for the on-screen keyboard. */
    private val _hardwareNotes = MutableStateFlow<Set<Int>>(emptySet())
    val hardwareNotes: StateFlow<Set<Int>> = _hardwareNotes.asStateFlow()

    /** Incoming CC 1, so the patch bay can use the physical wheel. */
    private val _modWheel = MutableStateFlow(0)
    val modWheel: StateFlow<Int> = _modWheel.asStateFlow()

    /** Note counts keep a note on the FM-1's keys and on USB from colliding. */
    private val noteCounts = HashMap<Int, Int>()

    /** The edit buffer as last sent, 156 values (155 VCED + operator mask). */
    private var mirror: IntArray? = null
    private val sendLock = Any()

    @Volatile
    private var link: MidiLink? = null

    fun familyPorts(): List<String> = transport.familyNames()

    /** Every MIDI port (FM-1 family first), for the Studio's device picker. */
    fun ports(): List<String> = transport.allNames()

    fun isAvailable(): Boolean = transport.isAvailable()

    fun isAlive(): Boolean = link?.lost == false

    /**
     * Opens [portFilter] (a port-name fragment) or the first available port.
     * An FM-1 is identified first; otherwise any MIDI device is opened, so a
     * plain controller can drive the Studio when no FM-1 is attached.
     */
    suspend fun connect(portFilter: String? = null): Boolean = withContext(Dispatchers.IO) {
        _state.update { it.copy(busy = true, error = null) }
        updater.disconnect()
        listenJob?.cancel()
        listenJob = null
        link?.close()
        link = null
        mirror = null
        clearInput()
        val found = try {
            transport.findAndIdentify(portFilter)
                ?: transport.findAny(portFilter)?.let { it to it.portName }
        } catch (e: Exception) {
            null
        }
        if (found == null) {
            _state.value = State(
                error = "No MIDI device found. Check the USB cable and tap Scan.",
            )
            false
        } else {
            link = found.first
            _state.value = State(
                connected = true,
                identity = found.second,
                port = found.first.portName,
            )
            startListening(found.first)
            true
        }
    }

    fun disconnect() {
        listenJob?.cancel()
        listenJob = null
        link?.close()
        link = null
        mirror = null
        clearInput()
        _state.value = State()
    }

    // ---- input ------------------------------------------------------------

    /**
     * Reads the link continuously. The parse is a byte stream: USB packets do
     * not align with messages, and the FM-1 may use running status.
     */
    private fun startListening(opened: MidiLink) {
        listenJob?.cancel()
        listenJob = scope.launch {
            val parser = MidiStreamParser(::receive)
            try {
                while (isActive && link === opened && opened.open) {
                    val packet = opened.read(500) ?: continue
                    parser.feed(packet)
                }
            } catch (_: Exception) {
                // A closed inbox is the normal end of a link.
            }
        }
    }

    private fun receive(event: MidiEvent) {
        when (event) {
            is MidiEvent.NoteOn -> {
                noteCounts[event.note] = (noteCounts[event.note] ?: 0) + 1
                publishKeys()
            }
            is MidiEvent.NoteOff -> {
                val left = (noteCounts[event.note] ?: 1) - 1
                if (left > 0) noteCounts[event.note] = left else noteCounts.remove(event.note)
                publishKeys()
            }
            is MidiEvent.Control -> if (event.controller == 1) _modWheel.value = event.value
            else -> Unit
        }
        _events.tryEmit(event)
    }

    private fun publishKeys() {
        _hardwareNotes.value = noteCounts.keys.toSet()
    }

    private fun clearInput() {
        noteCounts.clear()
        _hardwareNotes.value = emptySet()
        _modWheel.value = 0
    }

    // ---- messages ---------------------------------------------------------

    private fun raw(bytes: IntArray): Boolean {
        if (bytes.isEmpty()) return false
        // The firmware treats these two SysEx messages as loader / OTA commands.
        // Nothing in the app builds them, but never let a controller stream do it.
        if (bytes.size == 6 && bytes[0] == 0xF0 && bytes[1] == 0x22 && bytes[2] == 0x24 &&
            bytes[3] == 0x35 && bytes[5] == 0xF7 && (bytes[4] == 0x7D || bytes[4] == 0x7F)
        ) {
            return false
        }
        val l = link ?: return false
        val data = ByteArray(bytes.size) { bytes[it].toByte() }
        return synchronized(sendLock) { l.send(data) }
    }

    fun noteOn(note: Int, velocity: Int = 100, channel: Int = 0) {
        if (note !in 0..127) return
        raw(intArrayOf(0x90 or (channel and 0x0F), note, velocity.coerceIn(1, 127)))
    }

    fun noteOff(note: Int, channel: Int = 0) {
        if (note !in 0..127) return
        raw(intArrayOf(0x80 or (channel and 0x0F), note, 0))
    }

    fun cc(controller: Int, value: Int, channel: Int = 0) {
        raw(intArrayOf(0xB0 or (channel and 0x0F), controller.coerceIn(0, 127), value.coerceIn(0, 127)))
    }

    /** 24 PPQ clock pulses, for gear that follows the Studio's tempo. */
    fun clock() = raw(intArrayOf(0xF8))

    fun start() = raw(intArrayOf(0xFA))

    fun stop() = raw(intArrayOf(0xFC))

    /** [value] is -8192..8191, the MIDI range. */
    fun pitchBend(value: Int, channel: Int = 0) {
        val v = (value + 8192).coerceIn(0, 16383)
        raw(intArrayOf(0xE0 or (channel and 0x0F), v and 0x7F, (v shr 7) and 0x7F))
    }

    fun sustain(on: Boolean, channel: Int = 0) = cc(64, if (on) 127 else 0, channel)

    /** The FM-1 ignores CC 120/123, so panic is explicit note-offs on all 16 channels. */
    fun panic() {
        for (ch in 0..15) {
            for (note in 0..127) raw(intArrayOf(0x80 or ch, note, 0))
        }
        clearInput()
    }

    // ---- voice editing ----------------------------------------------------

    /** A copy of the device's edit buffer, or null when nothing has been sent. */
    fun currentVoice(): IntArray? = mirror?.copyOfRange(0, Dx7.SIZE)

    /**
     * Sends only the VCED parameters that differ from the mirror. A full VCED
     * dump stalls the FM-1 for 20-450 ms; parameter changes do not (FINDINGS.md).
     */
    suspend fun sendVoice(voice: IntArray, withName: Boolean = true) = withContext(Dispatchers.IO) {
        val v = Dx7.clamp(voice)
        val want = IntArray(156)
        v.copyInto(want, 0, 0, Dx7.SIZE)
        want[144] = 24                     // the device's transpose stays neutral
        want[155] = 63                     // all six operators on
        val previous = mirror
        val indices = buildList {
            for (p in 0..144) if (previous == null || previous[p] != want[p]) add(p)
            if (previous == null || previous[155] != want[155]) add(155)
            if (withName) for (p in 145..154) if (previous == null || previous[p] != want[p]) add(p)
        }
        var sent = 0
        for (p in indices) {
            raw(Dx7.paramSysex(p, want[p]))
            sent++
            if (sent % 24 == 0) delay(2)
        }
        mirror = want
    }

    /** Writes one VCED parameter now (used by the macro knobs). */
    fun setParam(p: Int, value: Int) {
        val v = value.coerceIn(0, Dx7.maxOf(p))
        raw(Dx7.paramSysex(p, v))
        mirror?.let { if (p < it.size) it[p] = v }
    }

    fun setAlgorithm(algorithm: Int) {
        setParam(Dx7.ALG, (algorithm - 1).coerceIn(0, 31))
        cc(58, ((algorithm - 1).coerceIn(0, 31)) * 4)      // FM-1+VA's algorithm knob
    }

    fun setFeedback(feedback: Int) {
        setParam(Dx7.FB, feedback.coerceIn(0, 7))
        cc(71, Math.round(feedback.coerceIn(0, 7) * 127 / 7.0).toInt())
    }

    /**
     * Brightness over the whole voice: the algorithm's modulators move
     * together until their mean reaches the requested level (the FM-1+VA law).
     * On stock firmware the SysEx parameter edits still land.
     */
    fun setBrightness(value: Int) {
        val d = mirror ?: run { cc(74, value); return }
        val alg = d[Dx7.ALG].coerceIn(0, 31)
        val levels = Dx7.opLevels(d)
        val next = Dx7.brighten(alg, levels, value)
        for (op in 1..6) {
            if (next[op - 1] != levels[op - 1]) setParam(Dx7.paramIndex(op, "OL"), next[op - 1])
        }
        cc(74, value)
    }

    fun setProgram(program: Int) {
        raw(intArrayOf(0xC0, program.coerceIn(0, 127)))
        mirror = null
    }
}
