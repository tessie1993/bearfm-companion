package com.thefirmwarehub.fm1.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.thefirmwarehub.fm1.domain.fm.VoiceLibrary
import com.thefirmwarehub.fm1.domain.music.Scale
import com.thefirmwarehub.fm1.domain.music.Theory
import com.thefirmwarehub.fm1.domain.patch.PatchLibrary
import com.thefirmwarehub.fm1.domain.physics.FractalKind
import com.thefirmwarehub.fm1.domain.play.ArpMode
import com.thefirmwarehub.fm1.domain.play.ChordMode
import com.thefirmwarehub.fm1.domain.play.LfoWave

/** One colour per sequencer row, so tracks stay recognisable at a glance. */
private val TrackColors = listOf(
    Fm1.Cyan,
    Fm1.Violet,
    Fm1.Magenta,
    Fm1.Amber,
    Fm1.Green,
    Fm1.Blue,
    Fm1.Teal,
    Fm1.Red,
)

/**
 * The Studio, laid out like the FM-1's own firmware rack: a column of module
 * cards (link, synth engine, arp, LFOs, physics, patch bay, groovebox, scale
 * quantizer, keys), each with a status LED and hardware-style controls.
 *
 * Adaptive: one scrolling column on phones, two on tablets and foldables.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(vm: StudioViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()

    DisposableEffect(Unit) {
        vm.onEnter()
        onDispose { vm.onLeave() }
    }

    MaterialTheme(colorScheme = Fm1Scheme) {
        Scaffold(
            containerColor = Fm1.Ground,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Fm1.Ground,
                        titleContentColor = Fm1.Text,
                    ),
                    title = {
                        Column {
                            Text(
                                "FM-1 STUDIO",
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                ui.identity ?: if (ui.connected) "USB-MIDI" else "no FM-1 linked",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ui.connected) Fm1.Teal else Fm1.TextDim,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            Dot(if (ui.connected) Fm1.Teal else Fm1.Red, 8.dp)
                            Spacer(Modifier.width(6.dp))
                            TextButton(onClick = { vm.panic() }, enabled = ui.connected) {
                                Text(
                                    "PANIC",
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = if (ui.connected) Fm1.Red else Fm1.TextDim,
                                )
                            }
                        }
                    },
                )
            },
        ) { padding ->
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 12.dp),
            ) {
                RackBackground(Modifier.matchParentSize())
                val wide = maxWidth >= 840.dp
                if (wide) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ConnectionCard(ui, vm)
                            VoiceCard(ui, vm)
                            PlayCard(ui, vm)
                            LfoCard(ui, vm)
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PatchBayCard(ui, vm)
                            MotionCard(ui, vm)
                            PolyrhythmCard(ui, vm)
                            SequencerCard(ui, vm)
                            TheoryCard(ui, vm)
                            KeyboardCard(ui, vm)
                            PhysicsCard(ui, vm)
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ConnectionCard(ui, vm)
                        VoiceCard(ui, vm)
                        PlayCard(ui, vm)
                        LfoCard(ui, vm)
                        PatchBayCard(ui, vm)
                        MotionCard(ui, vm)
                        PolyrhythmCard(ui, vm)
                        SequencerCard(ui, vm)
                        TheoryCard(ui, vm)
                        KeyboardCard(ui, vm)
                        PhysicsCard(ui, vm)
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// System · link
// ---------------------------------------------------------------------------

@Composable
private fun ConnectionCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    ModuleCard(
        title = "System · Link",
        subtitle = ui.port ?: "class-compliant USB-MIDI",
        accent = Fm1.Teal,
        running = ui.connected,
    ) {
        Text(
            ui.identity ?: "Plug the FM-1 in, then Connect. One app can hold the FM-1's MIDI port at a time, " +
                "so the Device screen releases this link before it probes or flashes.",
            style = MaterialTheme.typography.bodySmall,
            color = Fm1.TextDim,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (ui.ports.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ui.ports.forEach { port ->
                    TinyButton(
                        port.take(22),
                        onClick = { vm.connect(port) },
                        accent = if (port == ui.port) Fm1.Teal else Fm1.TextDim,
                        enabled = !ui.connecting,
                    )
                }
            }
        }
        if (ui.error != null) {
            Text(
                ui.error,
                style = MaterialTheme.typography.bodySmall,
                color = Fm1.Red,
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TinyButton(
                if (ui.connecting) "connecting" else "connect",
                onClick = { vm.connect(null) },
                accent = Fm1.Teal,
                enabled = !ui.connecting,
            )
            TinyButton("scan", onClick = { vm.refreshPorts() })
            TinyButton(
                "disconnect",
                onClick = { vm.disconnect() },
                accent = Fm1.Red,
                enabled = ui.connected,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Synth engine · FM
// ---------------------------------------------------------------------------

@Composable
private fun VoiceCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    ModuleCard(
        title = "Synth Engine · FM",
        subtitle = "${ui.voiceName} · alg ${ui.algorithm} · fb ${ui.feedback}",
        accent = Fm1.Cyan,
        running = ui.connected,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VoiceLibrary.presets.forEachIndexed { index, preset ->
                FilterChip(
                    selected = index == ui.voiceIndex,
                    onClick = { vm.selectPreset(index) },
                    label = { Text(preset.name, fontSize = 10.sp) },
                )
            }
            TinyButton("Dice", onClick = { vm.mutateVoice() }, accent = Fm1.Magenta)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(104.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AlgorithmDiagram(
                algorithm = ui.algorithm,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                accent = Fm1.Cyan,
            )
            SpectralTrail(
                levels = ui.levels.toIntArray(),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                accent = Fm1.Teal,
            )
        }
        Wavetable3D(
            levels = ui.levels.toIntArray(),
            modifier = Modifier
                .fillMaxWidth()
                .height(118.dp),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FmKnob("alg", ui.algorithm, 1, 32, { vm.setAlgorithm(it) }, accent = Fm1.Cyan)
            FmKnob("fb", ui.feedback, 0, 7, { vm.setFeedback(it) }, accent = Fm1.Cyan)
            FmKnob("tone", ui.brightness, 0, 127, { vm.setBrightness(it) }, accent = Fm1.Cyan)
            FmKnob("vol", ui.volume, 0, 127, { vm.setVolume(it) }, accent = Fm1.Cyan)
        }
    }
}

// ---------------------------------------------------------------------------
// Arp & poly sequencer
// ---------------------------------------------------------------------------

@Composable
private fun PlayCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    ModuleCard(
        title = "Arp & Poly Sequencer",
        subtitle = if (ui.arpOn) {
            "arp ${ui.arpMode.label} · ${ARP_RATES[ui.arpRate].label} · ${ui.arpOctaves} oct"
        } else {
            "chord ${ui.chordMode.label} · " + if (ui.scaleLock) "scale lock" else "free notes"
        },
        accent = Fm1.Magenta,
        running = ui.arpOn,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ArpMode.entries.forEach { mode ->
                TinyButton(
                    mode.label,
                    onClick = { vm.setArpMode(mode) },
                    accent = if (mode == ui.arpMode) Fm1.Magenta else Fm1.TextDim,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FmKnob(
                "rate",
                ui.arpRate,
                0,
                ARP_RATES.lastIndex,
                { vm.setArpRate(it) },
                accent = Fm1.Magenta,
                valueText = ARP_RATES[ui.arpRate].label,
            )
            FmKnob("oct", ui.arpOctaves, 1, 4, { vm.setArpOctaves(it) }, accent = Fm1.Magenta)
            FmKnob("gate", ui.arpGate, 5, 95, { vm.setArpGate(it) }, accent = Fm1.Magenta, valueText = "${ui.arpGate}%")
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TinyButton(
                    if (ui.latch) "latch on" else "latch off",
                    onClick = { vm.toggleLatch() },
                    accent = if (ui.latch) Fm1.Magenta else Fm1.TextDim,
                )
                TinyButton(
                    if (ui.scaleLock) "scale lock" else "scale free",
                    onClick = { vm.toggleScaleLock() },
                    accent = if (ui.scaleLock) Fm1.Cyan else Fm1.TextDim,
                )
                TinyButton(
                    if (ui.clockOut) "clock out" else "clock off",
                    onClick = { vm.toggleClock() },
                    accent = if (ui.clockOut) Fm1.Amber else Fm1.TextDim,
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ChordMode.entries.forEach { mode ->
                TinyButton(
                    mode.label,
                    onClick = { vm.setChord(mode) },
                    accent = if (mode == ui.chordMode) Fm1.Teal else Fm1.TextDim,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// LFO & chaos modulator
// ---------------------------------------------------------------------------

@Composable
private fun LfoCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    ModuleCard(
        title = "LFO & Chaos Modulator",
        subtitle = "lfo1 ${LFO_RATES[ui.lfoRate].label} · lfo2 ${LFO_RATES[ui.lfoRate2].label}",
        accent = Fm1.Violet,
        running = ui.modOn,
    ) {
        LfoRow(
            name = "LFO 1",
            wave = ui.lfoWave,
            rate = ui.lfoRate,
            accent = Fm1.Violet,
            onWave = { vm.setLfoWave(it) },
            onRate = { vm.setLfoRate(it) },
        )
        Spacer(Modifier.height(6.dp))
        LfoRow(
            name = "LFO 2",
            wave = ui.lfoWave2,
            rate = ui.lfoRate2,
            accent = Fm1.Blue,
            onWave = { vm.setLfoWave(it, second = true) },
            onRate = { vm.setLfoRate(it, second = true) },
        )
    }
}

@Composable
private fun LfoRow(
    name: String,
    wave: LfoWave,
    rate: Int,
    accent: Color,
    onWave: (LfoWave) -> Unit,
    onRate: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(96.dp)) {
            Text(
                name,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = accent,
            )
            WavePreview(
                wave = wave,
                accent = accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp),
            )
        }
        Row(
            Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LfoWave.entries.forEach { w ->
                TinyButton(
                    w.label,
                    onClick = { onWave(w) },
                    accent = if (w == wave) accent else Fm1.TextDim,
                )
            }
            TinyButton(
                LFO_RATES[rate].label,
                onClick = { onRate((rate + 1) % LFO_RATES.size) },
                accent = accent,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 4D physics modulator
// ---------------------------------------------------------------------------

@Composable
private fun PhysicsCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    val a by vm.modA.collectAsState()
    val b by vm.modB.collectAsState()
    ModuleCard(
        title = "4D Physics Modulator",
        subtitle = ui.fractalKind.label,
        accent = Fm1.Green,
        running = ui.modOn,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FractalKind.entries.forEach { kind ->
                TinyButton(
                    kind.label,
                    onClick = { vm.setFractal(kind) },
                    accent = if (kind == ui.fractalKind) Fm1.Green else Fm1.TextDim,
                )
            }
        }
        FractalScope(
            kind = ui.fractalKind,
            a = a,
            b = b,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "x ${(a * 127).toInt()} · y ${(b * 127).toInt()}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = Fm1.Green,
            )
            LedMeter(a.coerceIn(0f, 1f), accent = Fm1.Green)
        }
    }
}

// ---------------------------------------------------------------------------
// Modular patch bay
// ---------------------------------------------------------------------------

@Composable
private fun PatchBayCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    ModuleCard(
        title = "Modular Patch Bay",
        subtitle = "${ui.routes.count { it.on }} of ${ui.routes.size} cables · wheel ${ui.modWheel}",
        accent = Fm1.Amber,
        running = ui.modOn,
    ) {
        PatchField(
            routes = ui.routes,
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PatchLibrary.builtIn.forEachIndexed { index, patch ->
                TinyButton(
                    patch.name,
                    onClick = { vm.loadPatch(index) },
                    accent = Fm1.Cable[index % Fm1.Cable.size],
                )
            }
        }
        ui.routes.forEachIndexed { index, route ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TinyButton(
                    route.source.short,
                    onClick = { vm.cycleRouteSource(index) },
                    accent = if (route.on) Fm1.Cable[index % Fm1.Cable.size] else Fm1.TextDim,
                )
                Text(
                    "→",
                    style = MaterialTheme.typography.labelSmall,
                    color = Fm1.TextDim,
                )
                TinyButton(
                    route.target.label,
                    onClick = { vm.cycleRouteTarget(index) },
                    accent = if (route.on) Fm1.Cable[index % Fm1.Cable.size] else Fm1.TextDim,
                )
                FmKnob(
                    "depth",
                    route.depth,
                    0,
                    100,
                    { vm.setRouteDepth(index, it) },
                    modifier = Modifier.weight(1f),
                    accent = Fm1.Cable[index % Fm1.Cable.size],
                    valueText = "${route.depth}%",
                    diameter = 40.dp,
                )
                Switch(checked = route.on, onCheckedChange = { vm.toggleRoute(index) })
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (ui.modOn) "cables live" else "cables idle",
                style = MaterialTheme.typography.labelSmall,
                color = if (ui.modOn) Fm1.Amber else Fm1.TextDim,
            )
            TinyButton(
                if (ui.modOn) "stop" else "run",
                onClick = { vm.toggleMod() },
                accent = Fm1.Amber,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Motion recorder
// ---------------------------------------------------------------------------

@Composable
private fun MotionCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    ModuleCard(
        title = "Motion Recorder",
        subtitle = "${ui.motionPoints} points · " + when {
            ui.motionRecording -> "recording"
            ui.motionLooping -> "looping into CC1"
            else -> "idle"
        },
        accent = Fm1.Blue,
        running = ui.motionLooping || ui.motionRecording,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FmKnob(
                "motion",
                ui.motionValue,
                0,
                127,
                { vm.setMotionValue(it) },
                accent = Fm1.Blue,
                diameter = 64.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TinyButton(
                    if (ui.motionRecording) "stop" else "rec",
                    onClick = { vm.toggleMotionRecord() },
                    accent = if (ui.motionRecording) Fm1.Red else Fm1.Blue,
                )
                TinyButton(
                    if (ui.motionLooping) "loop on" else "loop off",
                    onClick = { vm.toggleMotionLoop() },
                    accent = if (ui.motionLooping) Fm1.Blue else Fm1.TextDim,
                )
                TinyButton("clear", onClick = { vm.clearMotion() })
            }
            Text(
                "Record a knob move, then loop it into CC1 like a rack module.",
                style = MaterialTheme.typography.bodySmall,
                color = Fm1.TextDim,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Polyrhythm
// ---------------------------------------------------------------------------

@Composable
private fun PolyrhythmCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    ModuleCard(
        title = "Polyrhythm",
        subtitle = "3 · 4 · 5 · 7 orbits · one note per dot",
        accent = Fm1.Violet,
        running = ui.polyOn,
        trailing = {
            TinyButton(
                if (ui.polyOn) "Stop" else "Play",
                onClick = { vm.togglePoly() },
                accent = if (ui.polyOn) Fm1.Red else Fm1.Violet,
            )
        },
    ) {
        PolyScope(
            rings = listOf(3, 4, 5, 7),
            rotation = ui.polyRotation,
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// MIDI groovebox
// ---------------------------------------------------------------------------

@Composable
private fun SequencerCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    ModuleCard(
        title = "MIDI Groovebox",
        subtitle = "${ui.bpm} bpm · ${STEP_DIVISIONS[ui.divisionIndex].label} · swing ${ui.swing}%",
        accent = Fm1.Teal,
        running = ui.playing,
        trailing = {
            TinyButton(
                if (ui.playing) "Stop" else "Play",
                onClick = { vm.toggleTransport() },
                accent = if (ui.playing) Fm1.Red else Fm1.Teal,
            )
        },
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuantumDial(ui.divisionIndex, { vm.setDivision(it) }, accent = Fm1.Teal)
            FmKnob("bpm", ui.bpm, 40, 220, { vm.setBpm(it) }, accent = Fm1.Teal)
            FmKnob("swing", ui.swing, 0, 80, { vm.setSwing(it) }, accent = Fm1.Teal)
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f, fill = true),
            ) {
                TinyButton(
                    "ratchet ×${ui.ratchet}",
                    onClick = { vm.cycleRatchet() },
                    accent = Fm1.Teal,
                )
                TinyButton("dice", onClick = { vm.dice() })
                TinyButton("clear", onClick = { vm.clearPattern() })
            }
        }
        StepGrid(
            tracks = ui.tracks,
            currentStep = ui.currentStep,
            colors = TrackColors,
            onToggle = { track, step -> vm.toggleStep(track, step) },
            onMute = { vm.toggleMute(it) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---------------------------------------------------------------------------
// Scale quantizer
// ---------------------------------------------------------------------------

@Composable
private fun TheoryCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    ModuleCard(
        title = "Scale Quantizer",
        subtitle = "${Theory.ROOTS[ui.rootPc]} ${ui.scale.label} · octave ${ui.octave}",
        accent = Fm1.Cyan,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Theory.ROOTS.forEachIndexed { pc, name ->
                TinyButton(
                    name,
                    onClick = { vm.setRoot(pc) },
                    accent = if (pc == ui.rootPc) Fm1.Cyan else Fm1.TextDim,
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Scale.entries.forEach { scale ->
                TinyButton(
                    scale.label,
                    onClick = { vm.setScale(scale) },
                    accent = if (scale == ui.scale) Fm1.Cyan else Fm1.TextDim,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Theory.pads(ui.rootPc, ui.scale, ui.octave + 1).forEach { pad ->
                Surface(
                    onClick = { vm.playChord(pad.degree) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(6.dp),
                    color = Fm1.PanelRaised,
                    border = BorderStroke(1.dp, Fm1.Cyan.copy(alpha = 0.35f)),
                ) {
                    Column(
                        Modifier.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            pad.roman,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Fm1.Cyan,
                        )
                        Text(
                            pad.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = Fm1.Text,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TinyButton("oct −", onClick = { vm.setOctave(ui.octave - 1) })
                TinyButton("oct +", onClick = { vm.setOctave(ui.octave + 1) })
            }
            Text(
                Theory.degreeNames(ui.rootPc, ui.scale, ui.octave + 1).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = Fm1.TextDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Keys & hardware
// ---------------------------------------------------------------------------

@Composable
private fun KeyboardCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    ModuleCard(
        title = "Keys · Hardware",
        subtitle = "channel 9 · ${ui.lastMidi ?: "waiting for the FM-1"}",
        accent = Fm1.Cyan,
        running = ui.connected,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FmKnob("master", ui.volume, 0, 127, { vm.setVolume(it) }, accent = Fm1.Amber)
            FmKnob(
                "preset",
                ui.voiceIndex.coerceAtLeast(0),
                0,
                VoiceLibrary.presets.lastIndex,
                { vm.selectPreset(it) },
                accent = Fm1.Cyan,
                valueText = if (ui.voiceIndex < 0) "edit" else VoiceLibrary.presets[ui.voiceIndex].name.take(6),
            )
            FmKnob("octave", ui.octave, 1, 6, { vm.setOctave(it) }, accent = Fm1.Teal)
            FmKnob("alg", ui.algorithm, 1, 32, { vm.setAlgorithm(it) }, accent = Fm1.Magenta)
        }
        Piano(
            startMidi = 12 * (ui.octave + 1),
            octaves = 2,
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
            accent = Fm1.Cyan,
            activeNotes = ui.hwKeys + ui.heldKeys,
            onNoteOn = { vm.noteOn(it) },
            onNoteOff = { vm.noteOff(it) },
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "FM-1 keys light up here",
                style = MaterialTheme.typography.labelSmall,
                color = Fm1.TextDim,
            )
            if (ui.hwKeys.isNotEmpty()) {
                Text(
                    "${ui.hwKeys.size} held",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = Fm1.Teal,
                )
            }
        }
    }
}
