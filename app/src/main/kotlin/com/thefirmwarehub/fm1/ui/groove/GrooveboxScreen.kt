package com.thefirmwarehub.fm1.ui.groove

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.thefirmwarehub.fm1.domain.groove.Drum
import com.thefirmwarehub.fm1.domain.groove.Groove
import com.thefirmwarehub.fm1.domain.groove.GrooveTrack
import com.thefirmwarehub.fm1.ui.studio.Dot
import com.thefirmwarehub.fm1.ui.studio.Fm1
import com.thefirmwarehub.fm1.ui.studio.Fm1Scheme
import com.thefirmwarehub.fm1.ui.studio.FmKnob
import com.thefirmwarehub.fm1.ui.studio.LedMeter
import com.thefirmwarehub.fm1.ui.studio.ModuleCard
import com.thefirmwarehub.fm1.ui.studio.TinyButton

/** One colour per drum lane, matching the Studio's track colours. */
private val DrumColors = listOf(
    Fm1.Cyan,
    Fm1.Magenta,
    Fm1.Teal,
    Fm1.Amber,
    Fm1.Violet,
    Fm1.Blue,
    Fm1.Green,
    Fm1.Red,
)

/**
 * The Groovebox: a drum machine companion for the FM-1. Eight GM drum lanes
 * on channel 10, sixteen steps with swing and gate, euclidean fills and pads.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrooveboxScreen(vm: GrooveboxViewModel = hiltViewModel()) {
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
                                "FM-1 GROOVEBOX",
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                ui.identity ?: if (ui.connected) "USB-MIDI · drums on channel 10" else "no FM-1 linked",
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
                                    color = Fm1.Cyan,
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
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LinkCard(ui, vm)
                            TransportCard(ui, vm)
                            PadCard(ui, vm)
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            DrumCard(ui, vm)
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LinkCard(ui, vm)
                        TransportCard(ui, vm)
                        DrumCard(ui, vm)
                        PadCard(ui, vm)
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Link
// ---------------------------------------------------------------------------

@Composable
private fun LinkCard(ui: GrooveboxViewModel.Ui, vm: GrooveboxViewModel) {
    ModuleCard(
        title = "System · Link",
        subtitle = ui.port ?: "class-compliant USB-MIDI",
        accent = Fm1.Teal,
        running = ui.connected,
    ) {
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
            Text(ui.error, style = MaterialTheme.typography.bodySmall, color = Fm1.Red)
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
// Transport
// ---------------------------------------------------------------------------

@Composable
private fun TransportCard(ui: GrooveboxViewModel.Ui, vm: GrooveboxViewModel) {
    val hits = ui.tracks.sumOf { t -> t.steps.count { it } }
    ModuleCard(
        title = "Groove Transport",
        subtitle = "${ui.bpm} bpm · swing ${ui.swing}% · $hits hits",
        accent = Fm1.Amber,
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FmKnob("bpm", ui.bpm, 40, 220, { vm.setBpm(it) }, accent = Fm1.Amber)
            FmKnob("swing", ui.swing, 0, 80, { vm.setSwing(it) }, accent = Fm1.Amber)
            FmKnob("gate", ui.gate, 5, 95, { vm.setGate(it) }, accent = Fm1.Amber, valueText = "${ui.gate}%")
            FmKnob("vel", ui.velocity, 1, 127, { vm.setVelocity(it) }, accent = Fm1.Amber)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TinyButton("dice", onClick = { vm.dice() }, accent = Fm1.Magenta)
                TinyButton("clear", onClick = { vm.clearPattern() })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(Groove.STEPS) { step ->
                    Box(
                        Modifier
                            .size(if (step == ui.currentStep) 7.dp else 5.dp)
                            .background(
                                when {
                                    step == ui.currentStep -> Fm1.Amber
                                    step % 4 == 0 -> Fm1.TextDim
                                    else -> Fm1.Line
                                },
                                CircleShape,
                            ),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (ui.playing) "step ${ui.currentStep + 1} / ${Groove.STEPS}" else "stopped",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = if (ui.playing) Fm1.Amber else Fm1.TextDim,
            )
            LedMeter(if (ui.playing) 0.7f else 0.08f, accent = Fm1.Green)
        }
    }
}

// ---------------------------------------------------------------------------
// Drum machine
// ---------------------------------------------------------------------------

@Composable
private fun DrumCard(ui: GrooveboxViewModel.Ui, vm: GrooveboxViewModel) {
    ModuleCard(
        title = "Drum Machine",
        subtitle = "8 lanes · GM drums · channel 10",
        accent = Fm1.Magenta,
    ) {
        Row(Modifier.width(22.dp)) {
            Text(
                "",
                fontSize = 8.sp,
            )
        }
        ui.tracks.forEachIndexed { index, track ->
            DrumRow(
                track = track,
                color = DrumColors[index % DrumColors.size],
                current = ui.currentStep,
                selected = ui.lastPad == track.drum.short,
                onPad = { vm.playPad(track.drum) },
                onMute = { vm.toggleMute(index) },
                onStep = { step -> vm.toggleStep(index, step) },
                onEuclid = { vm.euclid(index) },
            )
        }
    }
}

@Composable
private fun DrumRow(
    track: GrooveTrack,
    color: Color,
    current: Int,
    selected: Boolean,
    onPad: () -> Unit,
    onMute: () -> Unit,
    onStep: (Int) -> Unit,
    onEuclid: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Surface(
            onClick = onPad,
            modifier = Modifier.width(34.dp),
            shape = RoundedCornerShape(4.dp),
            color = if (selected) color.copy(alpha = 0.3f) else Fm1.PanelRaised,
            border = BorderStroke(1.dp, if (selected) color else Fm1.Line),
        ) {
            Text(
                track.drum.short,
                modifier = Modifier.padding(vertical = 3.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (track.mute) Fm1.TextDim else color,
            )
        }
        Box(
            Modifier
                .size(8.dp)
                .background(if (track.mute) Fm1.Line else color, CircleShape)
                .clickable { onMute() },
        )
        Row(Modifier.weight(1f)) {
            repeat(Groove.STEPS) { step ->
                val on = track.steps.getOrElse(step) { false }
                Box(
                    Modifier
                        .weight(1f)
                        .height(18.dp)
                        .padding(1.dp)
                        .background(
                            when {
                                on && track.mute -> color.copy(alpha = 0.15f)
                                on -> color.copy(alpha = 0.85f)
                                step == current -> Fm1.PanelRaised
                                step % 4 == 0 -> Fm1.Line.copy(alpha = 0.8f)
                                else -> Fm1.Line.copy(alpha = 0.45f)
                            },
                            RoundedCornerShape(3.dp),
                        )
                        .clickable { onStep(step) },
                )
            }
        }
        TinyButton("E", onClick = onEuclid, accent = Fm1.TextDim)
    }
}

// ---------------------------------------------------------------------------
// Pads
// ---------------------------------------------------------------------------

@Composable
private fun PadCard(ui: GrooveboxViewModel.Ui, vm: GrooveboxViewModel) {
    ModuleCard(
        title = "Drum Pads",
        subtitle = ui.lastPad?.let { "last hit $it" } ?: "tap to audition",
        accent = Fm1.Cyan,
    ) {
        for (row in 0 until 2) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (col in 0 until 4) {
                    val index = row * 4 + col
                    val drum = Drum.entries[index]
                    val color = DrumColors[index % DrumColors.size]
                    Surface(
                        onClick = { vm.playPad(drum) },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = if (ui.lastPad == drum.short) color.copy(alpha = 0.28f) else Fm1.PanelRaised,
                        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
                    ) {
                        Column(
                            Modifier.padding(6.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                drum.short,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = color,
                                fontSize = 12.sp,
                            )
                            Text(
                                drum.label,
                                fontSize = 9.sp,
                                color = Fm1.TextDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
