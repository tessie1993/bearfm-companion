package com.thefirmwarehub.fm1.ui.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thefirmwarehub.fm1.data.store.SettingsStore
import com.thefirmwarehub.fm1.domain.fm.Dx7
import com.thefirmwarehub.fm1.domain.fm.VoiceLibrary
import com.thefirmwarehub.fm1.domain.generative.AttractorKind
import com.thefirmwarehub.fm1.domain.generative.Attractors
import com.thefirmwarehub.fm1.domain.generative.CellularAutomaton
import com.thefirmwarehub.fm1.domain.generative.euclidean
import com.thefirmwarehub.fm1.domain.motion.MotionRecorder
import com.thefirmwarehub.fm1.domain.music.Scale
import com.thefirmwarehub.fm1.domain.music.Theory
import com.thefirmwarehub.fm1.domain.patch.PatchLibrary
import com.thefirmwarehub.fm1.domain.physics.FractalField
import com.thefirmwarehub.fm1.domain.physics.FractalKind
import com.thefirmwarehub.fm1.domain.poly.PolyRing
import com.thefirmwarehub.fm1.domain.poly.Polyrhythm
import com.thefirmwarehub.fm1.domain.play.ArpMode
import com.thefirmwarehub.fm1.domain.play.ChordMode
import com.thefirmwarehub.fm1.domain.play.LfoWave
import com.thefirmwarehub.fm1.domain.play.ModSource
import com.thefirmwarehub.fm1.domain.play.ModTarget
import com.thefirmwarehub.fm1.domain.play.PatchRoute
import com.thefirmwarehub.fm1.domain.play.Play
import com.thefirmwarehub.fm1.hardware.LiveSession
import com.thefirmwarehub.fm1.protocol.MidiEvent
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

/** Arp rates: the workbench's 1/1 … 1/32T set, without the two slowest. */
val ARP_RATES = listOf(
    StepDivision("1/4", 1.0),
    StepDivision("1/4T", 2.0 / 3.0),
    StepDivision("1/8", 0.5),
    StepDivision("1/8T", 1.0 / 3.0),
    StepDivision("1/16", 0.25),
    StepDivision("1/16T", 1.0 / 6.0),
    StepDivision("1/32", 0.125),
    StepDivision("1/32T", 1.0 / 12.0),
)

/** LFO cycle lengths in beats, from eight bars down to one beat. */
val LFO_RATES = listOf(
    StepDivision("8 bars", 32.0),
    StepDivision("4 bars", 16.0),
    StepDivision("2 bars", 8.0),
    StepDivision("1 bar", 4.0),
    StepDivision("1/2", 2.0),
    StepDivision("1 beat", 1.0),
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
        val modOn: Boolean = false,
        // play-along
        val hwKeys: Set<Int> = emptySet(),
        val heldKeys: Set<Int> = emptySet(),
        val lastMidi: String? = null,
        val arpOn: Boolean = false,
        val arpMode: ArpMode = ArpMode.UP,
        val arpOctaves: Int = 1,
        val arpRate: Int = 4,
        val arpGate: Int = 55,
        val latch: Boolean = false,
        val chordMode: ChordMode = ChordMode.OFF,
        val scaleLock: Boolean = false,
        val clockOut: Boolean = false,
        // patch bay
        val lfoWave: LfoWave = LfoWave.SINE,
        val lfoRate: Int = 3,
        val lfoWave2: LfoWave = LfoWave.TRIANGLE,
        val lfoRate2: Int = 5,
        val routes: List<PatchRoute> = defaultRoutes(),
        val modWheel: Int = 0,
        // motion recorder
        val motionValue: Int = 64,
        val motionRecording: Boolean = false,
        val motionLooping: Boolean = false,
        val motionPoints: Int = 0,
        // polyrhythm
        val polyOn: Boolean = false,
        val polyRotation: Float = 0f,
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
    private var arpJob: Job? = null
    private var clockJob: Job? = null

    /** Notes the arpeggiator is holding, in the order they were pressed. */
    private val held = LinkedHashSet<Int>()

    /** Keys physically down, from the app or the FM-1. */
    private val physical = HashSet<Int>()

    /** What a key press actually sent, so chord notes are released correctly. */
    private val sentNotes = HashMap<Int, List<Int>>()

    private var arpNote: Int? = null
    private var lastCc = HashMap<ModTarget, Int>()

    /** Generative sources for the patch bay, advanced in the modulation loop. */
    private val automaton = CellularAutomaton(rule = 30, width = 32, seed = 0x1D3L)
    private val euclidPattern = euclidean(16, 5)
    private var euclidStep = 0
    private var attractorX = 0.3f
    private var attractorY = 0.3f

    /** Records a knob gesture and loops it back out as CC1. */
    private val motion = MotionRecorder()
    private var motionJob: Job? = null

    /** Four rings of orbiting dots; each dot crossing the top plays a note. */
    private val poly = Polyrhythm(
        listOf(
            PolyRing(3),
            PolyRing(4, noteOffset = 4),
            PolyRing(5, noteOffset = 7),
            PolyRing(7, noteOffset = 11),
        ),
    )
    private var polyJob: Job? = null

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
        viewModelScope.launch {
            live.hardwareNotes.collect { keys ->
                _ui.update { it.copy(hwKeys = keys) }
            }
        }
        viewModelScope.launch {
            live.modWheel.collect { wheel ->
                _ui.update { it.copy(modWheel = wheel) }
            }
        }
        viewModelScope.launch {
            live.events.collect(::onMidi)
        }
    }

    // ---- MIDI input -------------------------------------------------------

    private fun onMidi(event: MidiEvent) {
        when (event) {
            is MidiEvent.NoteOn -> {
                _ui.update { it.copy(lastMidi = "${Theory.noteName(event.note)} · ${event.velocity}") }
                if (event.channel != PERFORM_CHANNEL && _ui.value.arpOn) hold(event.note)
            }
            is MidiEvent.NoteOff -> {
                if (event.channel != PERFORM_CHANNEL && _ui.value.arpOn) release(event.note)
            }
            is MidiEvent.Control ->
                _ui.update { it.copy(lastMidi = "CC ${event.controller} · ${event.value}") }
            is MidiEvent.PitchBend ->
                _ui.update { it.copy(lastMidi = "bend ${event.value}") }
            is MidiEvent.Program ->
                _ui.update { it.copy(lastMidi = "program ${event.program}") }
            else -> Unit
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
        stopSequencer()
        stopArp()
        stopModulation()
        stopClock()
        stopMotionLoop()
        stopPoly()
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
        stopArp()
        stopModulation()
        stopClock()
        live.panic()
        live.disconnect()
        _ui.update { it.copy(arpOn = false, modOn = false, clockOut = false, heldKeys = emptySet()) }
    }

    fun panic() {
        stopSequencer()
        stopArp()
        live.panic()
    }

    private fun stopClock() {
        clockJob?.cancel()
        clockJob = null
        if (_ui.value.clockOut) {
            live.stop()
            _ui.update { it.copy(clockOut = false) }
        }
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
            notes.forEachIndexed { i, n -> live.noteOn(n, (92 - i * 4).coerceAtLeast(60), PERFORM_CHANNEL) }
            delay(500)
            notes.forEach { live.noteOff(it, PERFORM_CHANNEL) }
        }
    }

    // ---- keyboard and play-along ------------------------------------------

    fun noteOn(note: Int, velocity: Int = 100) {
        val s = _ui.value
        if (s.arpOn) {
            hold(note)
            return
        }
        physical.add(note)
        val notes = Play.chordNotes(note, s.chordMode, s.rootPc, s.scale, s.scaleLock)
        sentNotes[note] = notes
        notes.forEach { live.noteOn(it, velocity, PERFORM_CHANNEL) }
        _ui.update { it.copy(heldKeys = physical.toSet()) }
    }

    fun noteOff(note: Int) {
        if (_ui.value.arpOn) {
            release(note)
            return
        }
        physical.remove(note)
        (sentNotes.remove(note) ?: listOf(note)).forEach { live.noteOff(it, PERFORM_CHANNEL) }
        _ui.update { it.copy(heldKeys = physical.toSet()) }
    }

    fun toggleArp() {
        val on = !_ui.value.arpOn
        sentNotes.values.flatten().forEach { live.noteOff(it, PERFORM_CHANNEL) }
        sentNotes.clear()
        physical.clear()
        held.clear()
        _ui.update { it.copy(arpOn = on, heldKeys = emptySet()) }
        if (on) restartArp() else stopArp()
    }

    fun setArpMode(mode: ArpMode) {
        _ui.update { it.copy(arpMode = mode) }
        restartArp()
    }

    fun setArpOctaves(octaves: Int) {
        _ui.update { it.copy(arpOctaves = octaves.coerceIn(1, 4)) }
        restartArp()
    }

    fun setArpRate(index: Int) {
        _ui.update { it.copy(arpRate = index.coerceIn(0, ARP_RATES.lastIndex)) }
    }

    fun setArpGate(gate: Int) {
        _ui.update { it.copy(arpGate = gate.coerceIn(5, 95)) }
    }

    fun toggleLatch() {
        val on = !_ui.value.latch
        _ui.update { it.copy(latch = on) }
        if (!on) {
            held.retainAll(physical)
            if (held.isEmpty()) stopArp()
        }
    }

    fun setChord(mode: ChordMode) = _ui.update { it.copy(chordMode = mode) }

    fun toggleScaleLock() = _ui.update { it.copy(scaleLock = !it.scaleLock) }

    private fun hold(note: Int) {
        val s = _ui.value
        if (s.latch && physical.isEmpty()) {
            held.clear()
            arpNote?.let { live.noteOff(it, PERFORM_CHANNEL) }
            arpNote = null
        }
        physical.add(note)
        held.add(note)
        _ui.update { it.copy(heldKeys = physical.toSet()) }
        restartArp()
    }

    private fun release(note: Int) {
        physical.remove(note)
        if (!_ui.value.latch) {
            held.remove(note)
            if (held.isEmpty()) stopArp()
        }
        _ui.update { it.copy(heldKeys = physical.toSet()) }
    }

    private fun restartArp() {
        if (!_ui.value.arpOn) return
        if (held.isEmpty()) {
            stopArp()
            return
        }
        if (arpJob?.isActive == true) return
        arpJob = viewModelScope.launch(Dispatchers.Default) {
            var cycle = Play.arpCycle(held.toList(), _ui.value.arpOctaves, _ui.value.arpMode)
            var index = 0
            try {
                while (isActive) {
                    val s = _ui.value
                    if (!s.arpOn || held.isEmpty()) break
                    if (cycle.isEmpty() || index >= cycle.size) {
                        cycle = Play.arpCycle(held.toList(), s.arpOctaves, s.arpMode)
                        index = 0
                        if (cycle.isEmpty()) break
                    }
                    val note = Play.lock(cycle[index], s.scaleLock, s.rootPc, s.scale)
                    val stepMs = 60_000.0 / s.bpm * ARP_RATES[s.arpRate].beats
                    val gate = (stepMs * s.arpGate / 100.0).toLong().coerceAtLeast(12)
                    arpNote = note
                    live.noteOn(note, 100, PERFORM_CHANNEL)
                    delay(gate)
                    live.noteOff(note, PERFORM_CHANNEL)
                    arpNote = null
                    delay((stepMs - gate).toLong().coerceAtLeast(8))
                    index++
                }
            } finally {
                arpNote?.let { live.noteOff(it, PERFORM_CHANNEL) }
                arpNote = null
            }
        }
    }

    private fun stopArp() {
        arpJob?.cancel()
        arpJob = null
        arpNote?.let { live.noteOff(it, PERFORM_CHANNEL) }
        arpNote = null
    }

    // ---- MIDI clock out ---------------------------------------------------

    fun toggleClock() {
        val on = !_ui.value.clockOut
        _ui.update { it.copy(clockOut = on) }
        clockJob?.cancel()
        clockJob = null
        if (on) {
            live.start()
            clockJob = viewModelScope.launch(Dispatchers.Default) {
                var nextAt = System.nanoTime()
                while (isActive) {
                    val interval = 60_000_000_000.0 / _ui.value.bpm / 24.0
                    val wait = nextAt - System.nanoTime()
                    if (wait > 0) delay((wait / 1_000_000).coerceAtLeast(1))
                    live.clock()
                    nextAt += interval.toLong()
                    if (nextAt < System.nanoTime()) nextAt = System.nanoTime()
                }
            }
        } else {
            live.stop()
        }
    }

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

    // ---- modular patch bay ------------------------------------------------

    fun setFractal(kind: FractalKind) {
        _ui.update { it.copy(fractalKind = kind) }
        if (_ui.value.modOn) restartModulation()
    }

    fun toggleMod() {
        val on = !_ui.value.modOn
        _ui.update { it.copy(modOn = on) }
        if (on) restartModulation() else stopModulation()
    }

    fun setLfoWave(wave: LfoWave, second: Boolean = false) = _ui.update {
        if (second) it.copy(lfoWave2 = wave) else it.copy(lfoWave = wave)
    }

    fun setLfoRate(index: Int, second: Boolean = false) = _ui.update {
        val i = index.coerceIn(0, LFO_RATES.lastIndex)
        if (second) it.copy(lfoRate2 = i) else it.copy(lfoRate = i)
    }

    fun cycleRouteSource(index: Int) = _ui.update { s ->
        val route = s.routes.getOrNull(index) ?: return@update s
        val next = ModSource.entries[(route.source.ordinal + 1) % ModSource.entries.size]
        s.copy(routes = s.routes.toMutableList().also { it[index] = route.copy(source = next) })
    }

    fun cycleRouteTarget(index: Int) = _ui.update { s ->
        val route = s.routes.getOrNull(index) ?: return@update s
        val next = ModTarget.entries[(route.target.ordinal + 1) % ModTarget.entries.size]
        s.copy(routes = s.routes.toMutableList().also { it[index] = route.copy(target = next) })
    }

    fun setRouteDepth(index: Int, depth: Int) = _ui.update { s ->
        val route = s.routes.getOrNull(index) ?: return@update s
        s.copy(
            routes = s.routes.toMutableList()
                .also { it[index] = route.copy(depth = depth.coerceIn(0, 100)) },
        )
    }

    fun toggleRoute(index: Int) = _ui.update { s ->
        val route = s.routes.getOrNull(index) ?: return@update s
        s.copy(routes = s.routes.toMutableList().also { it[index] = route.copy(on = !route.on) })
    }

    /** Loads a built-in patch: cables, LFO shapes and rates. */
    fun loadPatch(index: Int) {
        val patch = PatchLibrary.builtIn.getOrNull(index) ?: return
        val clean = PatchLibrary.sanitize(patch)
        val cables = clean.cables.map { cable ->
            PatchRoute(
                source = ModSource.entries.firstOrNull {
                    it.name == cable.source || it.short.equals(cable.source, ignoreCase = true)
                } ?: ModSource.LFO1,
                target = ModTarget.entries.firstOrNull { it.cc == cable.target } ?: ModTarget.MOD_WHEEL,
                depth = cable.depth,
                on = cable.on,
            )
        }.take(4)
        _ui.update { s ->
            s.copy(
                routes = (cables + defaultRoutes()).take(4),
                lfoWave = LfoWave.entries.firstOrNull { it.name == clean.lfo1Wave } ?: s.lfoWave,
                lfoRate = clean.lfo1Rate.coerceIn(0, LFO_RATES.lastIndex),
                lfoWave2 = LfoWave.entries.firstOrNull { it.name == clean.lfo2Wave } ?: s.lfoWave2,
                lfoRate2 = clean.lfo2Rate.coerceIn(0, LFO_RATES.lastIndex),
            )
        }
        if (_ui.value.modOn) restartModulation()
    }

    // ---- motion recorder --------------------------------------------------

    /** Turns the motion knob; records it while armed, otherwise sends CC1. */
    fun setMotionValue(value: Int) {
        val v = value.coerceIn(0, 127)
        if (motion.isRecording) {
            motion.record(System.currentTimeMillis(), v)
            _ui.update { it.copy(motionValue = v, motionPoints = motion.points.size) }
        } else {
            _ui.update { it.copy(motionValue = v) }
            if (!motion.isLooping) live.cc(1, v)
        }
    }

    fun toggleMotionRecord() {
        val now = System.currentTimeMillis()
        if (motion.isRecording) {
            motion.stopRecording(now)
            motion.loop(motion.durationMs > 0)
            _ui.update {
                it.copy(
                    motionRecording = false,
                    motionLooping = motion.isLooping,
                    motionPoints = motion.points.size,
                )
            }
            if (motion.isLooping) startMotionLoop() else stopMotionLoop()
        } else {
            stopMotionLoop()
            motion.loop(false)
            motion.startRecording(now)
            _ui.update { it.copy(motionRecording = true, motionLooping = false, motionPoints = 0) }
        }
    }

    fun toggleMotionLoop() {
        if (motion.points.size < 2) return
        motion.loop(!motion.isLooping)
        _ui.update { it.copy(motionLooping = motion.isLooping) }
        if (motion.isLooping) startMotionLoop() else stopMotionLoop()
    }

    fun clearMotion() {
        stopMotionLoop()
        motion.clear()
        _ui.update { it.copy(motionRecording = false, motionLooping = false, motionPoints = 0) }
    }

    private fun startMotionLoop() {
        stopMotionLoop()
        motionJob = viewModelScope.launch(Dispatchers.Default) {
            var last = -1
            while (isActive) {
                val v = motion.valueAt(System.currentTimeMillis())
                if (v != null && v != last) {
                    live.cc(1, v)
                    last = v
                    _ui.update { it.copy(motionValue = v) }
                }
                delay(30)
            }
        }
    }

    private fun stopMotionLoop() {
        motionJob?.cancel()
        motionJob = null
    }

    // ---- polyrhythm -------------------------------------------------------

    fun togglePoly() {
        val on = !_ui.value.polyOn
        _ui.update { it.copy(polyOn = on) }
        if (on) startPoly() else stopPoly()
    }

    private fun startPoly() {
        if (polyJob?.isActive == true) return
        polyJob = viewModelScope.launch(Dispatchers.Default) {
            var rotation = _ui.value.polyRotation.toDouble()
            var last = System.nanoTime()
            val active = HashMap<Int, Long>()
            try {
                while (isActive) {
                    val now = System.nanoTime()
                    val dt = ((now - last) / 1_000_000_000.0).coerceIn(0.0, 0.25)
                    last = now
                    val prev = rotation
                    rotation = (rotation + dt / POLY_SECONDS_PER_TURN) % 1.0
                    val nowMs = System.currentTimeMillis()
                    for (dot in poly.triggers(prev, rotation)) {
                        live.noteOn(dot.note, 96, PERFORM_CHANNEL)
                        active[dot.note] = nowMs
                    }
                    val due = active.filterValues { nowMs - it >= 90 }.keys.toList()
                    for (note in due) {
                        active.remove(note)
                        live.noteOff(note, PERFORM_CHANNEL)
                    }
                    _ui.update { it.copy(polyRotation = rotation.toFloat()) }
                    delay(33)
                }
            } finally {
                active.keys.forEach { live.noteOff(it, PERFORM_CHANNEL) }
            }
        }
    }

    private fun stopPoly() {
        polyJob?.cancel()
        polyJob = null
    }

    private fun restartModulation() {
        stopModulation()
        modJob = viewModelScope.launch(Dispatchers.Default) {
            val field = FractalField(_ui.value.fractalKind, System.currentTimeMillis())
            var phase1 = 0.0
            var phase2 = 0.0
            var last = System.nanoTime()
            while (isActive) {
                val s = _ui.value
                val now = System.nanoTime()
                val dt = ((now - last) / 1_000_000_000.0).coerceIn(0.0, 0.25)
                last = now
                val cycle1 = 60.0 / s.bpm * LFO_RATES[s.lfoRate].beats
                val cycle2 = 60.0 / s.bpm * LFO_RATES[s.lfoRate2].beats
                phase1 = (phase1 + dt / cycle1) % 1.0
                phase2 = (phase2 + dt / cycle2) % 1.0
                val (a, b) = field.nextPair()
                _modA.value = a
                _modB.value = b
                automaton.step()
                val cells = automaton.value()
                val point = Attractors.next(AttractorKind.DE_JONG, attractorX.toDouble(), attractorY.toDouble())
                attractorX = point.x
                attractorY = point.y
                euclidStep = (euclidStep + 1) % euclidPattern.size
                if (s.modOn) {
                    val sources = mapOf(
                        ModSource.LFO1 to Play.lfo(s.lfoWave, phase1),
                        ModSource.LFO2 to Play.lfo(s.lfoWave2, phase2),
                        ModSource.PHYSICS to a,
                        ModSource.MOD_WHEEL to (s.modWheel / 127f),
                        ModSource.CELLS to cells,
                        ModSource.ATTRACTOR to point.x,
                        ModSource.EUCLID to if (euclidPattern[euclidStep]) 1f else 0f,
                    )
                    for (route in s.routes) {
                        if (!route.on) continue
                        val value = Play.cc(sources[route.source] ?: 0f, route.depth)
                        if (lastCc[route.target] != value) {
                            live.cc(route.target.cc, value)
                            lastCc[route.target] = value
                        }
                    }
                }
                delay(24)
            }
        }
    }

    private fun stopModulation() {
        modJob?.cancel()
        modJob = null
        lastCc.clear()
        _modA.value = 0.5f
        _modB.value = 0.5f
    }

    override fun onCleared() {
        seqJob?.cancel()
        modJob?.cancel()
        arpJob?.cancel()
        clockJob?.cancel()
        motionJob?.cancel()
        polyJob?.cancel()
        live.panic()
        live.disconnect()
        super.onCleared()
    }

    companion object {
        const val STEPS = 16
        const val PERFORM_CHANNEL = 8

        /** One revolution of the polyrhythm rings. */
        const val POLY_SECONDS_PER_TURN = 8.0

        fun defaultRoutes(): List<PatchRoute> = listOf(
            PatchRoute(ModSource.LFO1, ModTarget.MOD_WHEEL, 35, true),
            PatchRoute(ModSource.LFO2, ModTarget.BRIGHTNESS, 30, false),
            PatchRoute(ModSource.PHYSICS, ModTarget.MOD_WHEEL, 50, false),
            PatchRoute(ModSource.MOD_WHEEL, ModTarget.BRIGHTNESS, 70, false),
        )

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
