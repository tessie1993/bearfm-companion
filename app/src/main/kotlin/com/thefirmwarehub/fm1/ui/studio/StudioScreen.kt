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
import androidx.compose.foundation.shape.CircleShape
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
import com.thefirmwarehub.fm1.domain.physics.FractalKind
import com.thefirmwarehub.fm1.domain.play.ArpMode
import com.thefirmwarehub.fm1.domain.play.ChordMode
import com.thefirmwarehub.fm1.domain.play.LfoWave

/** One colour per sequencer row, so tracks stay recognisable at a glance. */
private val TrackColors = listOf(
    Color(0xFF22D3EE),
    Color(0xFF7C5CFF),
    Color(0xFFF472B6),
    Color(0xFFF59E0B),
    Color(0xFF34D399),
    Color(0xFF60A5FA),
    Color(0xFFA3E635),
    Color(0xFFFB7185),
)

/**
 * The Studio: what the FM-1 is, the voice it plays, a sequencer, the theory
 * pads, a keyboard and a physics modulation source — all on one live link.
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Studio")
                        Text(
                            ui.identity ?: if (ui.connected) "USB-MIDI" else "no FM-1 linked",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ui.connected) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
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
                        Dot(
                            if (ui.connected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            8.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                        TextButton(onClick = { vm.panic() }, enabled = ui.connected) {
                            Text("PANIC", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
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
                        TheoryCard(ui, vm)
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SequencerCard(ui, vm)
                        KeyboardCard(ui, vm)
                        PatchBayCard(ui, vm)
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
                    SequencerCard(ui, vm)
                    TheoryCard(ui, vm)
                    KeyboardCard(ui, vm)
                    PatchBayCard(ui, vm)
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Link
// ---------------------------------------------------------------------------

@Composable
private fun ConnectionCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    StudioCard(
        title = "Link",
        subtitle = ui.port ?: "class-compliant USB-MIDI",
        accent = MaterialTheme.colorScheme.secondary,
        trailing = {
            Text(
                if (ui.connected) "live" else "offline",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = if (ui.connected) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        Text(
            ui.identity ?: "Plug the FM-1 in, then Connect. One app can hold the FM-1's MIDI port at a time, " +
                "so the Device screen releases this link before it probes or flashes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        accent = if (port == ui.port) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        enabled = !ui.connecting,
                    )
                }
            }
        }
        if (ui.error != null) {
            Text(
                ui.error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.connect(null) }, enabled = !ui.connecting) {
                Text(if (ui.connecting) "Connecting…" else "Connect")
            }
            OutlinedButton(onClick = { vm.refreshPorts() }) { Text("Scan") }
            OutlinedButton(onClick = { vm.disconnect() }, enabled = ui.connected) { Text("Disconnect") }
        }
    }
}

// ---------------------------------------------------------------------------
// Voice
// ---------------------------------------------------------------------------

@Composable
private fun VoiceCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    StudioCard(
        title = "Voice",
        subtitle = "${ui.voiceName} · algorithm ${ui.algorithm} · feedback ${ui.feedback}",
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
                    label = { Text(preset.name) },
                )
            }
            TinyButton("Dice", onClick = { vm.mutateVoice() }, accent = MaterialTheme.colorScheme.tertiary)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(112.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AlgorithmDiagram(
                algorithm = ui.algorithm,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            SpectralTrail(
                levels = ui.levels.toIntArray(),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Knob("alg", ui.algorithm, 1, 32, { vm.setAlgorithm(it) }, accent = MaterialTheme.colorScheme.secondary)
            Knob("fb", ui.feedback, 0, 7, { vm.setFeedback(it) })
            Knob("tone", ui.brightness, 0, 127, { vm.setBrightness(it) })
            Knob("vol", ui.volume, 0, 127, { vm.setVolume(it) })
        }
        Text(
            "Tone follows the FM-1+VA brightness law: modulators move together, carriers stay put. " +
                "On stock firmware the parameter changes still land.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// Sequencer
// ---------------------------------------------------------------------------

@Composable
private fun SequencerCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    StudioCard(
        title = "Sequencer",
        subtitle = "${ui.bpm} bpm · ${STEP_DIVISIONS[ui.divisionIndex].label} · swing ${ui.swing}%",
        accent = MaterialTheme.colorScheme.tertiary,
        trailing = {
            TinyButton(
                if (ui.playing) "Stop" else "Play",
                onClick = { vm.toggleTransport() },
                accent = if (ui.playing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
            )
        },
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuantumDial(ui.divisionIndex, { vm.setDivision(it) })
            Knob("bpm", ui.bpm, 40, 220, { vm.setBpm(it) }, accent = MaterialTheme.colorScheme.tertiary)
            Knob("swing", ui.swing, 0, 80, { vm.setSwing(it) })
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f, fill = true),
            ) {
                TinyButton(
                    "ratchet ×${ui.ratchet}",
                    onClick = { vm.cycleRatchet() },
                    accent = MaterialTheme.colorScheme.tertiary,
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
// Theory
// ---------------------------------------------------------------------------

@Composable
private fun TheoryCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    StudioCard(
        title = "Theory",
        subtitle = "${Theory.ROOTS[ui.rootPc]} ${ui.scale.label} · octave ${ui.octave}",
        accent = MaterialTheme.colorScheme.secondary,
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
                    accent = if (pc == ui.rootPc) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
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
                    accent = if (scale == ui.scale) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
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
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                ) {
                    Column(
                        Modifier.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            pad.roman,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            pad.label,
                            style = MaterialTheme.typography.bodySmall,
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Play-along
// ---------------------------------------------------------------------------

@Composable
private fun PlayCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    StudioCard(
        title = "Play",
        subtitle = if (ui.arpOn) {
            "arp ${ui.arpMode.label} · ${ARP_RATES[ui.arpRate].label} · ${ui.arpOctaves} oct"
        } else {
            "chord ${ui.chordMode.label} · " + if (ui.scaleLock) "scale lock" else "free notes"
        },
        accent = MaterialTheme.colorScheme.primary,
        trailing = {
            Switch(checked = ui.arpOn, onCheckedChange = { vm.toggleArp() })
        },
    ) {
        Text(
            "The FM-1 sends its own keys up this cable, so the arpeggiator runs off the hardware " +
                "keyboard. Scale lock also folds the on-screen keys and every chord into the mode.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
                    accent = if (mode == ui.arpMode) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Knob(
                "rate",
                ui.arpRate,
                0,
                ARP_RATES.lastIndex,
                { vm.setArpRate(it) },
                accent = MaterialTheme.colorScheme.primary,
                valueText = ARP_RATES[ui.arpRate].label,
            )
            Knob("oct", ui.arpOctaves, 1, 4, { vm.setArpOctaves(it) })
            Knob("gate", ui.arpGate, 5, 95, { vm.setArpGate(it) }, valueText = "${ui.arpGate}%")
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TinyButton(
                    if (ui.latch) "latch on" else "latch off",
                    onClick = { vm.toggleLatch() },
                    accent = if (ui.latch) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TinyButton(
                    if (ui.scaleLock) "scale lock" else "scale free",
                    onClick = { vm.toggleScaleLock() },
                    accent = if (ui.scaleLock) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TinyButton(
                    if (ui.clockOut) "clock out" else "clock off",
                    onClick = { vm.toggleClock() },
                    accent = if (ui.clockOut) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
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
                    accent = if (mode == ui.chordMode) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Keyboard
// ---------------------------------------------------------------------------

@Composable
private fun KeyboardCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    StudioCard(
        title = "Keys",
        subtitle = "channel 9 · ${ui.lastMidi ?: "waiting for the FM-1"}",
        accent = MaterialTheme.colorScheme.primary,
        trailing = {
            if (ui.hwKeys.isNotEmpty()) {
                Text(
                    "${ui.hwKeys.size} on FM-1",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        },
    ) {
        Piano(
            startMidi = 12 * (ui.octave + 1),
            octaves = 2,
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp),
            activeNotes = ui.hwKeys + ui.heldKeys,
            onNoteOn = { vm.noteOn(it) },
            onNoteOff = { vm.noteOff(it) },
        )
        Text(
            "Keys you press on the FM-1 light up here; keys you press here play the FM-1 on " +
                "channel 9, leaving its own keyboard on channel 1.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// Modular patch bay
// ---------------------------------------------------------------------------

@Composable
private fun PatchBayCard(ui: StudioViewModel.Ui, vm: StudioViewModel) {
    val a by vm.modA.collectAsState()
    val b by vm.modB.collectAsState()
    StudioCard(
        title = "Patch bay",
        subtitle = "source → CC · ${ui.routes.count { it.on }} of ${ui.routes.size} cables patched",
        accent = MaterialTheme.colorScheme.secondary,
        trailing = {
            Switch(checked = ui.modOn, onCheckedChange = { vm.toggleMod() })
        },
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "LFO 1",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(42.dp),
                    )
                    LfoWave.entries.forEach { wave ->
                        TinyButton(
                            wave.label,
                            onClick = { vm.setLfoWave(wave) },
                            accent = if (wave == ui.lfoWave) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "LFO 2",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(42.dp),
                    )
                    LfoWave.entries.forEach { wave ->
                        TinyButton(
                            wave.label,
                            onClick = { vm.setLfoWave(wave, second = true) },
                            accent = if (wave == ui.lfoWave2) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TinyButton(
                    "1 · ${LFO_RATES[ui.lfoRate].label}",
                    onClick = { vm.setLfoRate((ui.lfoRate + 1) % LFO_RATES.size) },
                    accent = MaterialTheme.colorScheme.secondary,
                )
                TinyButton(
                    "2 · ${LFO_RATES[ui.lfoRate2].label}",
                    onClick = { vm.setLfoRate((ui.lfoRate2 + 1) % LFO_RATES.size, second = true) },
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
                    accent = if (route.on) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "→",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TinyButton(
                    route.target.label,
                    onClick = { vm.cycleRouteTarget(index) },
                    accent = if (route.on) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Knob(
                    "depth",
                    route.depth,
                    0,
                    100,
                    { vm.setRouteDepth(index, it) },
                    modifier = Modifier.weight(1f),
                    accent = MaterialTheme.colorScheme.secondary,
                    valueText = "${route.depth}%",
                )
                Switch(checked = route.on, onCheckedChange = { vm.toggleRoute(index) })
            }
        }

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
                    accent = if (kind == ui.fractalKind) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FractalScope(
            kind = ui.fractalKind,
            a = a,
            b = b,
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "physics ${(a * 127).toInt()} / ${(b * 127).toInt()}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.tertiary,
            )
            Text(
                "wheel ${ui.modWheel}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
