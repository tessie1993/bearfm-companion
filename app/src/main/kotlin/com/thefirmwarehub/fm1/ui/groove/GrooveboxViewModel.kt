package com.thefirmwarehub.fm1.ui.groove

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thefirmwarehub.fm1.data.store.SettingsStore
import com.thefirmwarehub.fm1.domain.groove.Drum
import com.thefirmwarehub.fm1.domain.groove.Groove
import com.thefirmwarehub.fm1.domain.groove.GrooveTrack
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
    )

    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui.asStateFlow()

    private var seqJob: Job? = null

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
        if (live.familyPorts().isNotEmpty()) connect(saved.ifBlank { null })
    }

    fun onLeave() {
        stop()
        live.panic()
        live.disconnect()
    }

    fun refreshPorts() {
        val ports = live.familyPorts()
        _ui.update {
            it.copy(
                ports = ports,
                error = when {
                    !live.isAvailable() -> "This phone has no USB-MIDI service."
                    ports.isEmpty() -> "No FM-1 found. Plug in USB and tap Scan."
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
                    it.copy(error = live.state.value.error ?: "No FM-1 answered. Replug the USB cable and scan again.")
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

    // ---- pads -------------------------------------------------------------

    /** Auditions a drum lane: a short note on the drum channel. */
    fun playPad(drum: Drum) {
        val velocity = _ui.value.velocity
        live.noteOn(drum.note, velocity, DRUM_CHANNEL)
        _ui.update { it.copy(lastPad = drum.short) }
        viewModelScope.launch {
            delay(140)
            live.noteOff(drum.note, DRUM_CHANNEL)
        }
    }

    // ---- pattern ----------------------------------------------------------

    fun toggleStep(track: Int, step: Int) {
        _ui.update { s ->
            val t = s.tracks.getOrNull(track) ?: return@update s
            val steps = t.steps.toMutableList()
            steps[step] = !steps[step]
            s.copy(tracks = s.tracks.toMutableList().also { it[track] = t.copy(steps = steps) })
        }
    }

    fun toggleMute(track: Int) {
        _ui.update { s ->
            val t = s.tracks.getOrNull(track) ?: return@update s
            s.copy(tracks = s.tracks.toMutableList().also { it[track] = t.copy(mute = !t.mute) })
        }
    }

    /** Fills a lane with the next euclidean pulse count, cycling 2..8. */
    fun euclid(track: Int) {
        _ui.update { s ->
            val t = s.tracks.getOrNull(track) ?: return@update s
            val hits = t.steps.count { it }
            val pulses = if (hits in 2..7) hits + 1 else 2
            val steps = Groove.euclidean(Groove.STEPS, pulses)
            s.copy(tracks = s.tracks.toMutableList().also { it[track] = t.copy(steps = steps) })
        }
    }

    fun dice() {
        val rolled = Groove.dice(Ui().tracks.size, System.currentTimeMillis(), density = 0.22)
        _ui.update { s ->
            s.copy(
                tracks = s.tracks.mapIndexed { i, t -> t.copy(steps = rolled.getOrElse(i) { t.steps }) },
            )
        }
    }

    fun clearPattern() {
        _ui.update { s ->
            s.copy(tracks = s.tracks.map { it.copy(steps = List(Groove.STEPS) { false }) })
        }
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
                for (track in s.tracks) {
                    if (track.mute || !track.steps[step]) continue
                    val note = track.drum.note
                    live.noteOn(note, s.velocity, DRUM_CHANNEL)
                    viewModelScope.launch {
                        delay(gate / 1_000_000)
                        live.noteOff(note, DRUM_CHANNEL)
                    }
                }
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

        fun defaultTracks(): List<GrooveTrack> = Drum.entries.map { GrooveTrack(it) }
    }
}
