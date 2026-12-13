package com.thefirmwarehub.fm1.ui.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thefirmwarehub.fm1.data.store.SettingsStore
import com.thefirmwarehub.fm1.domain.fm.Dx7
import com.thefirmwarehub.fm1.domain.fm.VoiceLibrary
import com.thefirmwarehub.fm1.domain.music.Scale
import com.thefirmwarehub.fm1.domain.music.Theory
import com.thefirmwarehub.fm1.domain.physics.FractalField
import com.thefirmwarehub.fm1.domain.physics.FractalKind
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
import kotlin.random.Random

/** A step division for the Quantum Dial: how long one sequencer step lasts. */
data class StepDivision(val label: String, val beats: Double)

val STEP_DIVISIONS = listOf(
    StepDivision("1/4", 1.0),
    StepDivision("1/8", 0.5),
    StepDivision("1/8T", 1.0 / 3.0),
    StepDivision("1/16", 0.25),
    StepDivision("1/16T", 1.0 / 6.0),
    StepDivision("1/32", 0.125),
    StepDivision("1/32T", 1.0 / 12.0),
    StepDivision("1/64", 0.0625),
)

/** One row of the groovebox: a scale degree, an octave and sixteen steps. */
data class StudioTrack(
    val name: String,
    val degree: Int,
    val octaveShift: Int,
    val steps: List<Boolean>,
    val mute: Boolean = false,
)

@HiltViewModel
class StudioViewModel @Inject constructor(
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
        val voiceIndex: Int = 1,
        val voiceName: String = "E.PIANO",
        val algorithm: Int = 5,
        val feedback: Int = 4,
        val levels: List<Int> = VoiceLibrary.presets[1].let { Dx7.opLevels(it.voice).toList() },
        val brightness: Int = 64,
        val volume: Int = 100,
        val rootPc: Int = 0,
        val scale: Scale = Scale.MAJOR,
        val octave: Int = 3,
        val bpm: Int = 112,
        val swing: Int = 0,
        val divisionIndex: Int = 3,
        val playing: Boolean = false,
        val currentStep: Int = -1,
        val ratchet: Int = 1,
        val tracks: List<StudioTrack> = defaultTracks(),
        val fractalKind: FractalKind = FractalKind.LORENZ,
        val fractalOn: Boolean = false,
    )

    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui.asStateFlow()

    /** Normalised outputs of the physics source; read only by the scope card. */
    private val _modA = MutableStateFlow(0.5f)
    val modA: StateFlow<Float> = _modA.asStateFlow()
    private val _modB = MutableStateFlow(0.5f)
    val modB: StateFlow<Float> = _modB.asStateFlow()

    private var activeVoice: IntArray = VoiceLibrary.presets[1].voice.copyOf()
    private var seqJob: Job? = null
    private var modJob: Job? = null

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
        stopSequencer()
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
            stopSequencer()
            val ok = live.connect(port)
            if (ok) {
                val actual = live.state.value.port ?: port ?: ""
                settings.save(settings.load().copy(devicePort = actual))
                _ui.update { it.copy(error = null) }
                live.sendVoice(activeVoice, withName = false)
                live.cc(7, _ui.value.volume)
            } else {
                refreshPorts()
                _ui.update {
                    it.copy(error = live.state.value.error ?: "No FM-1 answered. Replug the USB cable and scan again.")
                }
            }
        }
    }

    fun disconnect() {
        stopSequencer()
        live.panic()
        live.disconnect()
    }

    fun panic() {
        live.panic()
    }

    // ---- voice ------------------------------------------------------------

    fun selectPreset(index: Int) {
        val preset = VoiceLibrary.presets.getOrNull(index) ?: return
        activeVoice = preset.voice.copyOf()
        _ui.update {
            it.copy(
                voiceIndex = index,
                voiceName = preset.name,
                algorithm = activeVoice[Dx7.ALG] + 1,
                feedback = activeVoice[Dx7.FB],
                levels = Dx7.opLevels(activeVoice).toList(),
                brightness = 64,
            )
        }
        sendVoice()
    }

    fun mutateVoice() {
        activeVoice = VoiceLibrary.mutate(activeVoice)
        _ui.update {
            it.copy(
                voiceIndex = -1,
                voiceName = "MUTANT",
                algorithm = activeVoice[Dx7.ALG] + 1,
                feedback = activeVoice[Dx7.FB],
                levels = Dx7.opLevels(activeVoice).toList(),
            )
        }
        sendVoice()
    }

    fun sendVoice() {
        viewModelScope.launch(Dispatchers.IO) {
            if (_ui.value.connected) live.sendVoice(activeVoice, withName = false)
        }
    }

    fun setAlgorithm(algorithm: Int) {
        val alg = algorithm.coerceIn(1, 32)
        activeVoice[Dx7.ALG] = alg - 1
        _ui.update { it.copy(algorithm = alg) }
        live.setAlgorithm(alg)
    }

    fun setFeedback(feedback: Int) {
        val fb = feedback.coerceIn(0, 7)
        activeVoice[Dx7.FB] = fb
        _ui.update { it.copy(feedback = fb) }
        live.setFeedback(fb)
    }

    fun setBrightness(value: Int) {
        val v = value.coerceIn(0, 127)
        val alg = activeVoice[Dx7.ALG].coerceIn(0, 31)
        val next = Dx7.brighten(alg, Dx7.opLevels(activeVoice), v)
        for (op in 1..6) Dx7.setOpLevel(activeVoice, op, next[op - 1])
        _ui.update { it.copy(brightness = v, levels = Dx7.opLevels(activeVoice).toList()) }
        live.setBrightness(v)
    }

    fun setVolume(value: Int) {
        val v = value.coerceIn(0, 127)
        _ui.update { it.copy(volume = v) }
        live.cc(7, v)
    }

    // ---- theory -----------------------------------------------------------

    fun setRoot(rootPc: Int) = _ui.update { it.copy(rootPc = Math.floorMod(rootPc, 12)) }

    fun setScale(scale: Scale) = _ui.update { it.copy(scale = scale) }

    fun setOctave(octave: Int) = _ui.update { it.copy(octave = octave.coerceIn(1, 6)) }

    /** Plays the diatonic triad on [degree] (used by the I / IV / V / vi pads). */
    fun playChord(degree: Int) {
        val s = _ui.value
        val notes = Theory.chordMidi(s.rootPc, s.scale, s.octave + 1, degree)
        viewModelScope.launch {
            notes.forEachIndexed { i, n -> live.noteOn(n, (92 - i * 4).coerceAtLeast(60), 8) }
            delay(500)
            notes.forEach { live.noteOff(it, 8) }
        }
    }

    // ---- keyboard ---------------------------------------------------------

    fun noteOn(note: Int, velocity: Int = 100) = live.noteOn(note, velocity, 8)

    fun noteOff(note: Int) = live.noteOff(note, 8)

    // ---- sequencer --------------------------------------------------------

    fun setBpm(bpm: Int) = _ui.update { it.copy(bpm = bpm.coerceIn(40, 220)) }

    fun setSwing(swing: Int) = _ui.update { it.copy(swing = swing.coerceIn(0, 80)) }

    fun setDivision(index: Int) = _ui.update { it.copy(divisionIndex = index.coerceIn(0, STEP_DIVISIONS.lastIndex)) }

    fun cycleRatchet() = _ui.update { it.copy(ratchet = if (it.ratchet >= 4) 1 else it.ratchet + 1) }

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

    fun dice() {
        val random = Random(System.currentTimeMillis())
        _ui.update { s ->
            s.copy(
                tracks = s.tracks.mapIndexed { i, t ->
                    val density = 0.18 + i * 0.025
                    t.copy(steps = List(16) { random.nextDouble() < density })
                },
            )
        }
    }

    fun clearPattern() {
        _ui.update { s -> s.copy(tracks = s.tracks.map { it.copy(steps = List(16) { false }) }) }
    }

    fun toggleTransport() {
        if (_ui.value.playing) stopSequencer() else startSequencer()
    }

    private fun startSequencer() {
        if (!_ui.value.connected) {
            _ui.update { it.copy(error = "Connect the FM-1 before starting the sequencer.") }
            return
        }
        if (seqJob?.isActive == true) return
        _ui.update { it.copy(playing = true, error = null) }
        seqJob = viewModelScope.launch(Dispatchers.Default) {
            var step = 0
            var nextAt = System.nanoTime()
            while (isActive) {
                val s = _ui.value
                val div = STEP_DIVISIONS[s.divisionIndex]
                val stepMs = 60_000.0 / s.bpm * div.beats
                val swing = if (step % 2 == 1) stepMs * s.swing / 100.0 * 0.5 else 0.0
                val target = nextAt + (swing * 1_000_000).toLong()
                val wait = target - System.nanoTime()
                if (wait > 0) delay((wait / 1_000_000).coerceAtLeast(1))
                _ui.update { it.copy(currentStep = step) }
                triggerStep(s, step, stepMs)
                nextAt += (stepMs * 1_000_000).roundToLong()
                if (nextAt < System.nanoTime()) nextAt = System.nanoTime()
                step = (step + 1) % 16
            }
        }
    }

    private fun triggerStep(s: Ui, step: Int, stepMs: Double) {
        for ((index, track) in s.tracks.withIndex()) {
            if (track.mute || !track.steps[step]) continue
            val note = Theory.scaleMidi(s.rootPc, s.scale, s.octave + track.octaveShift, track.degree)
            val channel = index.coerceIn(0, 7)
            val gate = (stepMs * 0.55).toLong().coerceAtLeast(20)
            if (s.ratchet <= 1) {
                live.noteOn(note, 100, channel)
                viewModelScope.launch {
                    delay(gate)
                    live.noteOff(note, channel)
                }
            } else {
                viewModelScope.launch {
                    val slice = (stepMs / s.ratchet).coerceAtLeast(40.0)
                    for (r in 0 until s.ratchet) {
                        val n = (note + if (r == 0) 0 else 12).coerceAtMost(127)
                        live.noteOn(n, (112 - r * 8).coerceAtLeast(64), channel)
                        delay((slice * 0.5).toLong().coerceAtLeast(15))
                        live.noteOff(n, channel)
                        if (r < s.ratchet - 1) delay((slice * 0.5).toLong().coerceAtLeast(15))
                    }
                }
            }
        }
    }

    private fun stopSequencer() {
        seqJob?.cancel()
        seqJob = null
        if (_ui.value.playing || _ui.value.currentStep >= 0) {
            _ui.update { it.copy(playing = false, currentStep = -1) }
        }
    }

    // ---- physics modulation ----------------------------------------------

    fun setFractal(kind: FractalKind) {
        _ui.update { it.copy(fractalKind = kind) }
        if (_ui.value.fractalOn) restartModulation()
    }

    fun toggleFractal() {
        val on = !_ui.value.fractalOn
        _ui.update { it.copy(fractalOn = on) }
        if (on) restartModulation() else stopModulation()
    }

    private fun restartModulation() {
        stopModulation()
        modJob = viewModelScope.launch(Dispatchers.Default) {
            val field = FractalField(_ui.value.fractalKind, System.currentTimeMillis())
            while (isActive) {
                val (a, b) = field.nextPair()
                _modA.value = a
                _modB.value = b
                if (_ui.value.connected) {
                    live.cc(1, (a * 127).toInt().coerceIn(0, 127))
                    if (_ui.value.fractalKind == FractalKind.ENTANGLEMENT) {
                        live.cc(74, (b * 127).toInt().coerceIn(0, 127))
                    }
                }
                delay(48)
            }
        }
    }

    private fun stopModulation() {
        modJob?.cancel()
        modJob = null
        _modA.value = 0.5f
        _modB.value = 0.5f
    }

    override fun onCleared() {
        seqJob?.cancel()
        modJob?.cancel()
        live.panic()
        live.disconnect()
        super.onCleared()
    }

    companion object {
        const val STEPS = 16

        fun defaultTracks(): List<StudioTrack> {
            fun pattern(vararg on: Int) = List(STEPS) { it in on }
            return listOf(
                StudioTrack("SUB", 0, -1, pattern(0, 4, 8, 12)),
                StudioTrack("BASS", 0, 0, pattern(0, 3, 6, 10, 12, 14)),
                StudioTrack("PAD", 2, 0, pattern(0, 8)),
                StudioTrack("PLUCK", 4, 0, pattern(2, 6, 10, 14)),
                StudioTrack("LEAD", 4, 1, pattern(4, 7, 12, 15)),
                StudioTrack("BELL", 6, 0, pattern(3, 11)),
                StudioTrack("AIR", 2, 1, pattern(1, 5, 9, 13)),
                StudioTrack("PERC", 0, 1, pattern(2, 6, 10, 14)),
            )
        }
    }
}
