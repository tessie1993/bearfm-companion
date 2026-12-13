package com.thefirmwarehub.fm1.ui.groove

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thefirmwarehub.fm1.data.store.SettingsStore
import com.thefirmwarehub.fm1.domain.groove.Drum
import com.thefirmwarehub.fm1.domain.groove.Groove
import com.thefirmwarehub.fm1.domain.groove.GrooveTrack
import com.thefirmwarehub.fm1.domain.music.Scale
import com.thefirmwarehub.fm1.domain.music.Theory
import com.thefirmwarehub.fm1.domain.play.ChordMode
import com.thefirmwarehub.fm1.domain.session.History
import com.thefirmwarehub.fm1.domain.session.PatternSlots
import com.thefirmwarehub.fm1.domain.session.StepPattern
import com.thefirmwarehub.fm1.hardware.LiveSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * The Groovebox: eight drum lanes on channel 10, a 16-step transport with
 * swing and gate, euclidean fills and pattern dice, playing the FM-1 over the
 * same [LiveSession] the Studio uses.
 */
@HiltViewModel
class GrooveboxViewModel @Inject constructor(
    private val live: LiveSession,
    private val settings: SettingsStore,
) : ViewModel() {

    data class Ui(
        val ports: List<String> = emptyList(),
        val connected: Boolean = false,
        val identity: String? = null,
        val port: String? = null,
        val connecting: Boolean = false,
        val error: String? = null,
        val bpm: Int = 120,
        val swing: Int = 0,
        val gate: Int = 55,
        val velocity: Int = 100,
        val playing: Boolean = false,
        val currentStep: Int = -1,
        val tracks: List<GrooveTrack> = defaultTracks(),
        val lastPad: String? = null,
        val solo: Int? = null,
        // mixer: one strip per drum lane, on its own MIDI channel
        val channelVolume: List<Int> = List(DRUM_CHANNEL) { 100 },
        val channelPan: List<Int> = List(DRUM_CHANNEL) { 64 },
        val channelTone: List<Int> = List(DRUM_CHANNEL) { 64 },
        val activity: List<Float> = List(DRUM_CHANNEL) { 0f },
        val masterVolume: Int = 100,
        // pad matrix
        val rootPc: Int = 0,
        val scale: Scale = Scale.MINOR,
        val chordMode: ChordMode = ChordMode.TRIAD,
        val macros: List<Int> = List(4) { 64 },
        val xyX: Float = 0.5f,
        val xyY: Float = 0.5f,
        // pattern session
        val canUndo: Boolean = false,
        val canRedo: Boolean = false,
        val slotNames: List<String> = listOf("A · empty", "B · empty", "C · empty", "D · empty"),
        val slotFilled: List<Boolean> = List(4) { false },
    )

    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui.asStateFlow()

    private var seqJob: Job? = null

    /** Undo/redo over the step pattern, and the phone-side pattern slots. */
    private val history = History<List<GrooveTrack>>()
    private val slots = PatternSlots()
    private var historyReady = false

    init {
        viewModelScope.launch {
            live.state.collect { s ->
                _ui.update {
                    it.copy(
                        connected = s.connected,
                        identity = s.identity,
                        port = s.port,
                        connecting = s.busy,
                        error = s.error ?: it.error,
                    )
                }
            }
        }
    }

    // ---- connection -------------------------------------------------------

    fun onEnter() {
        refreshPorts()
        if (_ui.value.connected) return
        val saved = settings.load().devicePort
        if (live.ports().isNotEmpty()) connect(saved.ifBlank { null })
    }

    fun onLeave() {
        stop()
        live.panic()
        live.disconnect()
    }

    fun refreshPorts() {
        val ports = live.ports()
        _ui.update {
            it.copy(
                ports = ports,
                error = when {
                    !live.isAvailable() -> "This phone has no USB-MIDI service."
                    ports.isEmpty() -> "No MIDI device found. Plug in USB and tap Scan."
                    else -> null
                },
            )
        }
    }

    fun connect(port: String?) {
        viewModelScope.launch {
            stop()
            val ok = live.connect(port)
            if (ok) {
                val actual = live.state.value.port ?: port ?: ""
                settings.save(settings.load().copy(devicePort = actual))
                _ui.update { it.copy(error = null) }
            } else {
                refreshPorts()
                _ui.update {
                    it.copy(error = live.state.value.error ?: "No MIDI device answered. Replug the USB cable and scan again.")
                }
            }
        }
    }

    fun disconnect() {
        stop()
        live.panic()
        live.disconnect()
        _ui.update { it.copy(playing = false, currentStep = -1, lastPad = null) }
    }

    fun panic() {
        stop()
        live.panic()
    }

    // ---- mixer ------------------------------------------------------------

    fun setChannelVolume(index: Int, value: Int) {
        val v = value.coerceIn(0, 127)
        _ui.update { s -> s.copy(channelVolume = s.channelVolume.mapIndexed { i, old -> if (i == index) v else old }) }
        live.cc(7, v, index)
    }

    fun setChannelPan(index: Int, value: Int) {
        val v = value.coerceIn(0, 127)
        _ui.update { s -> s.copy(channelPan = s.channelPan.mapIndexed { i, old -> if (i == index) v else old }) }
        live.cc(10, v, index)
    }

    fun setChannelTone(index: Int, value: Int) {
        val v = value.coerceIn(0, 127)
        _ui.update { s -> s.copy(channelTone = s.channelTone.mapIndexed { i, old -> if (i == index) v else old }) }
        live.cc(74, v, index)
    }

    fun setMasterVolume(value: Int) {
        val v = value.coerceIn(0, 127)
        _ui.update { it.copy(masterVolume = v) }
        live.cc(7, v, 0)
    }

    fun toggleSolo(index: Int) = _ui.update { it.copy(solo = if (it.solo == index) null else index) }

    // ---- pad matrix -------------------------------------------------------

    fun setRoot(pc: Int) = _ui.update { it.copy(rootPc = Math.floorMod(pc, 12)) }

    fun setScale(scale: Scale) = _ui.update { it.copy(scale = scale) }

    fun setChordMode(mode: ChordMode) = _ui.update { it.copy(chordMode = mode) }

    /** A macro knob: tone (CC74), feedback (CC71), mod (CC1) or level (CC7). */
    fun setMacro(index: Int, value: Int) {
        val v = value.coerceIn(0, 127)
        _ui.update { s -> s.copy(macros = s.macros.mapIndexed { i, old -> if (i == index) v else old }) }
        live.cc(MACRO_CCS[index.coerceIn(0, MACRO_CCS.lastIndex)], v)
    }

    /** The XY pad: X is the FM-1's tone (CC74), Y its modulation (CC1). */
    fun xy(x: Float, y: Float) {
        val s = _ui.value
        val nx = x.coerceIn(0f, 1f)
        val ny = y.coerceIn(0f, 1f)
        if (abs(nx - s.xyX) < 0.01f && abs(ny - s.xyY) < 0.01f) return
        _ui.update { it.copy(xyX = nx, xyY = ny) }
        live.cc(74, (nx * 127).roundToInt())
        live.cc(1, (ny * 127).roundToInt())
    }

    /** A diatonic chord pad, built from the current root, scale and chord mode. */
    fun playChordPad(degree: Int) {
        val s = _ui.value
        val base = Theory.chordMidi(s.rootPc, s.scale, 4, degree)
        val notes = when (s.chordMode) {
            ChordMode.SEVENTH -> base + Theory.scaleMidi(s.rootPc, s.scale, 4, degree + 6)
            ChordMode.POWER -> listOf(base[0], base[0] + 7, base[0] + 12)
            ChordMode.OCTAVE -> listOf(base[0], base[0] + 12)
            else -> base
        }.filter { it in 0..127 }.distinct()
        notes.forEach { live.noteOn(it, 96, CHORD_CHANNEL) }
        _ui.update { it.copy(lastPad = Theory.chordLabel(s.rootPc, s.scale, degree)) }
        viewModelScope.launch {
            delay(400)
            notes.forEach { live.noteOff(it, CHORD_CHANNEL) }
        }
    }

    // ---- pads -------------------------------------------------------------

    /** Auditions a drum lane: a short note on the drum channel. */
    fun playPad(drum: Drum) {
        val velocity = _ui.value.velocity
        live.noteOn(drum.note, velocity, DRUM_CHANNEL)
        val lane = Drum.entries.indexOf(drum)
        _ui.update {
            it.copy(
                lastPad = drum.short,
                activity = it.activity.mapIndexed { i, old -> if (i == lane) 1f else old },
            )
        }
        viewModelScope.launch {
            delay(140)
            live.noteOff(drum.note, DRUM_CHANNEL)
        }
    }

    // ---- pattern ----------------------------------------------------------

    /** Applies a step edit and keeps the previous pattern for undo. */
    private fun commit(change: (List<GrooveTrack>) -> List<GrooveTrack>) {
        val s = _ui.value
        if (!historyReady) {
            history.reset(s.tracks)
            historyReady = true
        }
        history.push(change(s.tracks))
        _ui.update {
            it.copy(
                tracks = history.current ?: s.tracks,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
            )
        }
    }

    fun undo() {
        val previous = history.undo() ?: return
        _ui.update { it.copy(tracks = previous, canUndo = history.canUndo, canRedo = history.canRedo) }
    }

    fun redo() {
        val next = history.redo() ?: return
        _ui.update { it.copy(tracks = next, canUndo = history.canUndo, canRedo = history.canRedo) }
    }

    /** Stores the current pattern in the next phone slot. */
    fun saveSlot() {
        val s = _ui.value
        val hits = s.tracks.sumOf { t -> t.steps.count { it } }
        slots.save(StepPattern("Beat $hits", s.tracks.map { it.steps }))
        publishSlots()
    }

    fun loadSlot(index: Int) {
        val pattern = slots.load(index) ?: return
        commit { tracks ->
            tracks.mapIndexed { i, t -> t.copy(steps = pattern.steps.getOrElse(i) { t.steps }) }
        }
    }

    fun clearSlot(index: Int) {
        slots.clear(index)
        publishSlots()
    }

    private fun publishSlots() {
        _ui.update {
            it.copy(
                slotNames = slots.names(),
                slotFilled = slots.slots.map { pattern -> pattern != null },
            )
        }
    }

    fun toggleStep(track: Int, step: Int) = commit { tracks ->
        tracks.mapIndexed { i, t ->
            if (i != track) {
                t
            } else {
                val steps = t.steps.toMutableList()
                steps[step] = !steps[step]
                t.copy(steps = steps)
            }
        }
    }

    fun toggleMute(track: Int) = commit { tracks ->
        tracks.mapIndexed { i, t -> if (i == track) t.copy(mute = !t.mute) else t }
    }

    /** Fills a lane with the next euclidean pulse count, cycling 2..8. */
    fun euclid(track: Int) = commit { tracks ->
        tracks.mapIndexed { i, t ->
            if (i != track) {
                t
            } else {
                val hits = t.steps.count { it }
                val pulses = if (hits in 2..7) hits + 1 else 2
                t.copy(steps = Groove.euclidean(Groove.STEPS, pulses))
            }
        }
    }

    fun dice() {
        val rolled = Groove.dice(Drum.entries.size, System.currentTimeMillis(), density = 0.22)
        commit { tracks ->
            tracks.mapIndexed { i, t -> t.copy(steps = rolled.getOrElse(i) { t.steps }) }
        }
    }

    fun clearPattern() = commit { tracks ->
        tracks.map { it.copy(steps = List(Groove.STEPS) { false }) }
    }

    // ---- transport --------------------------------------------------------

    fun setBpm(bpm: Int) = _ui.update { it.copy(bpm = bpm.coerceIn(40, 220)) }

    fun setSwing(swing: Int) = _ui.update { it.copy(swing = swing.coerceIn(0, 80)) }

    fun setGate(gate: Int) = _ui.update { it.copy(gate = gate.coerceIn(5, 95)) }

    fun setVelocity(velocity: Int) = _ui.update { it.copy(velocity = velocity.coerceIn(1, 127)) }

    fun toggleTransport() {
        if (_ui.value.playing) stop() else start()
    }

    private fun start() {
        if (!_ui.value.connected) {
            _ui.update { it.copy(error = "Connect the FM-1 before starting the groovebox.") }
            return
        }
        if (seqJob?.isActive == true) return
        _ui.update { it.copy(playing = true, error = null) }
        seqJob = viewModelScope.launch(Dispatchers.Default) {
            var step = 0
            var nextAt = System.nanoTime()
            while (isActive) {
                val s = _ui.value
                val stepNs = 60_000_000_000.0 / s.bpm / 4.0
                val swing = if (step % 2 == 1) stepNs * s.swing / 100.0 * 0.5 else 0.0
                val target = nextAt + swing.toLong()
                val wait = target - System.nanoTime()
                if (wait > 0) delay((wait / 1_000_000).coerceAtLeast(1))
                _ui.update { it.copy(currentStep = step) }
                val gate = (stepNs * s.gate / 100.0).toLong().coerceAtLeast(15_000_000L)
                val activity = s.activity.map { it * 0.7f }.toMutableList()
                s.tracks.forEachIndexed { index, track ->
                    val audible = !track.mute && (s.solo == null || s.solo == index)
                    if (!audible || !track.steps[step]) return@forEachIndexed
                    activity[index] = 1f
                    val note = track.drum.note
                    live.noteOn(note, s.velocity, DRUM_CHANNEL)
                    viewModelScope.launch {
                        delay(gate / 1_000_000)
                        live.noteOff(note, DRUM_CHANNEL)
                    }
                }
                _ui.update { it.copy(activity = activity) }
                nextAt += stepNs.roundToLong()
                if (nextAt < System.nanoTime()) nextAt = System.nanoTime()
                step = (step + 1) % Groove.STEPS
            }
        }
    }

    private fun stop() {
        seqJob?.cancel()
        seqJob = null
        if (_ui.value.playing || _ui.value.currentStep >= 0) {
            _ui.update { it.copy(playing = false, currentStep = -1) }
        }
    }

    override fun onCleared() {
        seqJob?.cancel()
        live.panic()
        live.disconnect()
        super.onCleared()
    }

    companion object {
        /** GM drums: MIDI channel 10, zero-based index 9. */
        const val DRUM_CHANNEL = 9

        /** Chord pads play on channel 9, next to the Studio's performance channel. */
        const val CHORD_CHANNEL = 8

        /** CC behind each macro knob: tone, feedback, mod, level. */
        val MACRO_CCS = intArrayOf(74, 71, 1, 7)

        fun defaultTracks(): List<GrooveTrack> = Drum.entries.map { GrooveTrack(it) }
    }
}
