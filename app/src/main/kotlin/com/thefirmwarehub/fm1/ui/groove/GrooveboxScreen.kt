package com.thefirmwarehub.fm1.ui.groove

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.thefirmwarehub.fm1.domain.groove.Drum
import com.thefirmwarehub.fm1.domain.groove.Groove
import com.thefirmwarehub.fm1.domain.groove.GrooveTrack
import com.thefirmwarehub.fm1.domain.music.Theory
import com.thefirmwarehub.fm1.ui.studio.Dot
import com.thefirmwarehub.fm1.ui.studio.FaderMeter
import com.thefirmwarehub.fm1.ui.studio.Fm1
import com.thefirmwarehub.fm1.ui.studio.Fm1Scheme
import com.thefirmwarehub.fm1.ui.studio.FmKnob
import com.thefirmwarehub.fm1.ui.studio.LedMeter
import com.thefirmwarehub.fm1.ui.studio.ModuleCard
import com.thefirmwarehub.fm1.ui.studio.RackBackground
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

private val MacroLabels = listOf("tone", "fb", "mod", "level")
private val MacroColors = listOf(Fm1.Cyan, Fm1.Magenta, Fm1.Violet, Fm1.Amber)
private val Romans = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII")

/**
 * The Groovebox: a drum machine and performance surface for the FM-1, laid
 * out as a tabbed rack like the firmware's own screens.
 *
 * - **Pads**: a 4×4 matrix (eight drums, eight diatonic chords), macros and an
 *   XY modulation pad.
 * - **Seq**: eight GM drum lanes on channel 10 with euclidean fills.
 * - **Mixer**: one channel strip per lane (CC7 level, CC10 pan, CC74 tone).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrooveboxScreen(vm: GrooveboxViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }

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
                val content: @Composable () -> Unit = {
                    when (tab) {
                        0 -> PadCard(ui, vm)
                        1 -> DrumCard(ui, vm)
                        else -> MixerCard(ui, vm)
                    }
                }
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
                            LinkCard(ui, vm)
                            TransportCard(ui, vm)
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TabBar(tab) { tab = it }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                content()
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TabBar(tab) { tab = it }
                        Column(
                            Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LinkCard(ui, vm)
                            TransportCard(ui, vm)
                            content()
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Tabs
// ---------------------------------------------------------------------------

@Composable
private fun TabBar(tab: Int, onTab: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf("Pad matrix", "Sequencer", "Mixer").forEachIndexed { index, label ->
            TinyButton(
                label,
                onClick = { onTab(index) },
                accent = if (index == tab) Fm1.Cyan else Fm1.TextDim,
                selected = index == tab,
            )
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
                TinyButton("undo", onClick = { vm.undo() }, accent = if (ui.canUndo) Fm1.Cyan else Fm1.TextDim)
                TinyButton("redo", onClick = { vm.redo() }, accent = if (ui.canRedo) Fm1.Cyan else Fm1.TextDim)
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
            LedMeter(ui.activity.maxOrNull() ?: 0f, accent = Fm1.Green)
        }
    }
}

// ---------------------------------------------------------------------------
// Pad matrix
// ---------------------------------------------------------------------------

@Composable
private fun PadCard(ui: GrooveboxViewModel.Ui, vm: GrooveboxViewModel) {
    ModuleCard(
        title = "Pad Matrix",
        subtitle = "${Theory.ROOTS[ui.rootPc]} ${ui.scale.label} · ${ui.chordMode.label} · ${ui.lastPad ?: "tap a pad"}",
        accent = Fm1.Cyan,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(4) { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    repeat(4) { col ->
                        val index = row * 4 + col
                        if (index < Drum.entries.size) {
                            val drum = Drum.entries[index]
                            val color = DrumColors[index % DrumColors.size]
                            MatrixPad(
                                title = drum.label,
                                sub = drum.short,
                                color = color,
                                level = ui.activity[index],
                                selected = ui.lastPad == drum.short,
                                onClick = { vm.playPad(drum) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            val degree = index - Drum.entries.size
                            val label = Theory.chordLabel(ui.rootPc, ui.scale, degree)
                            MatrixPad(
                                title = label,
                                sub = Romans[degree],
                                color = Fm1.Violet,
                                level = if (ui.lastPad == label) 1f else 0f,
                                selected = ui.lastPad == label,
                                onClick = { vm.playChordPad(degree) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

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
            ui.scale.let { _ ->
                com.thefirmwarehub.fm1.domain.music.Scale.entries.forEach { scale ->
                    TinyButton(
                        scale.label,
                        onClick = { vm.setScale(scale) },
                        accent = if (scale == ui.scale) Fm1.Cyan else Fm1.TextDim,
                    )
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            com.thefirmwarehub.fm1.domain.play.ChordMode.entries.forEach { mode ->
                TinyButton(
                    mode.label,
                    onClick = { vm.setChordMode(mode) },
                    accent = if (mode == ui.chordMode) Fm1.Violet else Fm1.TextDim,
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MacroLabels.forEachIndexed { index, label ->
                FmKnob(
                    label,
                    ui.macros[index],
                    0,
                    127,
                    { vm.setMacro(index, it) },
                    accent = MacroColors[index],
                    diameter = 44.dp,
                )
            }
        }

        XyPad(ui, vm)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("x · tone CC74", style = MaterialTheme.typography.labelSmall, color = Fm1.Cyan)
            Text("y · mod CC1", style = MaterialTheme.typography.labelSmall, color = Fm1.Violet)
        }
    }
}

@Composable
private fun MatrixPad(
    title: String,
    sub: String,
    color: Color,
    level: Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(6.dp),
        color = if (selected) color.copy(alpha = 0.22f) else Fm1.PanelRaised,
        border = BorderStroke(if (selected) 2.dp else 1.dp, color.copy(alpha = if (selected) 0.9f else 0.4f)),
    ) {
        Column(
            Modifier
                .padding(5.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.height(2.dp))
            Text(
                title,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) color else Fm1.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Column {
                Text(sub, fontSize = 7.sp, color = Fm1.TextDim, maxLines = 1)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Fm1.Line, RoundedCornerShape(1.dp)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(level.coerceIn(0f, 1f))
                            .height(2.dp)
                            .background(color, RoundedCornerShape(1.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun XyPad(ui: GrooveboxViewModel.Ui, vm: GrooveboxViewModel) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(132.dp)
            .background(Fm1.PanelRaised, RoundedCornerShape(6.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        vm.xy(offset.x / size.width, 1f - offset.y / size.height)
                    },
                ) { change, _ ->
                    change.consume()
                    vm.xy(change.position.x / size.width, 1f - change.position.y / size.height)
                }
            },
    ) {
        for (i in 1..3) {
            drawLine(Fm1.Line, Offset(size.width * i / 4, 0f), Offset(size.width * i / 4, size.height), 1f)
            drawLine(Fm1.Line, Offset(0f, size.height * i / 4), Offset(size.width, size.height * i / 4), 1f)
        }
        val dot = Offset(size.width * ui.xyX, size.height * (1f - ui.xyY))
        drawLine(
            Fm1.Cyan.copy(alpha = 0.22f),
            Offset(size.width / 2f, size.height / 2f),
            dot,
            2.dp.toPx(),
        )
        drawCircle(Fm1.Cyan.copy(alpha = 0.14f), 16.dp.toPx(), dot)
        drawCircle(Fm1.Cyan.copy(alpha = 0.3f), 9.dp.toPx(), dot)
        drawCircle(Fm1.Cyan, 4.dp.toPx(), dot)
        drawLine(Fm1.Cyan.copy(alpha = 0.55f), Offset(dot.x - 18.dp.toPx(), dot.y), Offset(dot.x + 18.dp.toPx(), dot.y), 1f)
        drawLine(Fm1.Cyan.copy(alpha = 0.55f), Offset(dot.x, dot.y - 18.dp.toPx()), Offset(dot.x, dot.y + 18.dp.toPx()), 1f)
    }
}

// ---------------------------------------------------------------------------
// Sequencer
// ---------------------------------------------------------------------------

@Composable
private fun DrumCard(ui: GrooveboxViewModel.Ui, vm: GrooveboxViewModel) {
    ModuleCard(
        title = "Drum Machine",
        subtitle = "8 lanes · GM drums · channel 10" + (ui.solo?.let { " · solo ${it + 1}" } ?: ""),
        accent = Fm1.Magenta,
    ) {
        ui.tracks.forEachIndexed { index, track ->
            DrumRow(
                track = track,
                color = DrumColors[index % DrumColors.size],
                current = ui.currentStep,
                solo = ui.solo == index,
                onPad = { vm.playPad(track.drum) },
                onMute = { vm.toggleMute(index) },
                onSolo = { vm.toggleSolo(index) },
                onStep = { step -> vm.toggleStep(index, step) },
                onEuclid = { vm.euclid(index) },
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TinyButton("save slot", onClick = { vm.saveSlot() }, accent = Fm1.Cyan)
            ui.slotNames.forEachIndexed { index, name ->
                TinyButton(
                    name.take(12),
                    onClick = { vm.loadSlot(index) },
                    accent = if (ui.slotFilled[index]) Fm1.Cyan else Fm1.TextDim,
                )
            }
        }
    }
}

@Composable
private fun DrumRow(
    track: GrooveTrack,
    color: Color,
    current: Int,
    solo: Boolean,
    onPad: () -> Unit,
    onMute: () -> Unit,
    onSolo: () -> Unit,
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
            color = Fm1.PanelRaised,
            border = BorderStroke(1.dp, color.copy(alpha = 0.6f)),
        ) {
            Text(
                track.drum.short,
                modifier = Modifier.padding(vertical = 3.dp),
                textAlign = TextAlign.Center,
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
        TinyButton("S", onClick = onSolo, accent = if (solo) Fm1.Teal else Fm1.TextDim)
        TinyButton("E", onClick = onEuclid, accent = Fm1.TextDim)
    }
}

// ---------------------------------------------------------------------------
// Mixer
// ---------------------------------------------------------------------------

@Composable
private fun MixerCard(ui: GrooveboxViewModel.Ui, vm: GrooveboxViewModel) {
    ModuleCard(
        title = "Multi-track Mixer",
        subtitle = "level CC7 · pan CC10 · tone CC74 · master on ch 1",
        accent = Fm1.Teal,
        running = ui.connected,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ui.tracks.forEachIndexed { index, track ->
                ChannelStrip(
                    name = track.drum.short,
                    color = DrumColors[index % DrumColors.size],
                    volume = ui.channelVolume[index],
                    pan = ui.channelPan[index],
                    tone = ui.channelTone[index],
                    activity = ui.activity[index],
                    muted = track.mute,
                    solo = ui.solo == index,
                    onVolume = { vm.setChannelVolume(index, it) },
                    onPan = { vm.setChannelPan(index, it) },
                    onTone = { vm.setChannelTone(index, it) },
                    onMute = { vm.toggleMute(index) },
                    onSolo = { vm.toggleSolo(index) },
                )
            }
            MasterStrip(ui, vm)
        }
    }
}

@Composable
private fun ChannelStrip(
    name: String,
    color: Color,
    volume: Int,
    pan: Int,
    tone: Int,
    activity: Float,
    muted: Boolean,
    solo: Boolean,
    onVolume: (Int) -> Unit,
    onPan: (Int) -> Unit,
    onTone: (Int) -> Unit,
    onMute: () -> Unit,
    onSolo: () -> Unit,
) {
    Column(
        Modifier.width(58.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            name,
            modifier = Modifier
                .fillMaxWidth()
                .background(color.copy(alpha = 0.14f), RoundedCornerShape(3.dp))
                .padding(vertical = 3.dp),
            textAlign = TextAlign.Center,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
        )
        FmKnob("pan", pan, 0, 127, onPan, accent = color, diameter = 34.dp)
        FmKnob("tone", tone, 0, 127, onTone, accent = color, diameter = 34.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            MiniToggle("M", muted, Fm1.Amber, onMute)
            MiniToggle("S", solo, Fm1.Teal, onSolo)
        }
        FaderMeter(
            value = volume,
            onChange = onVolume,
            activity = activity,
            accent = color,
            modifier = Modifier
                .width(28.dp)
                .height(104.dp),
        )
        Text(
            "$volume",
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            color = Fm1.TextDim,
        )
    }
}

@Composable
private fun MasterStrip(ui: GrooveboxViewModel.Ui, vm: GrooveboxViewModel) {
    val activity = ui.activity.maxOrNull() ?: 0f
    Column(
        Modifier.width(58.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            "MASTER",
            modifier = Modifier
                .fillMaxWidth()
                .background(Fm1.Amber.copy(alpha = 0.14f), RoundedCornerShape(3.dp))
                .padding(vertical = 3.dp),
            textAlign = TextAlign.Center,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Fm1.Amber,
            maxLines = 1,
        )
        FmKnob("vol", ui.masterVolume, 0, 127, { vm.setMasterVolume(it) }, accent = Fm1.Amber, diameter = 40.dp)
        LedMeter(activity, segments = 12, accent = Fm1.Green)
        FaderMeter(
            value = ui.masterVolume,
            onChange = { vm.setMasterVolume(it) },
            activity = activity,
            accent = Fm1.Amber,
            modifier = Modifier
                .width(28.dp)
                .height(104.dp),
        )
        Text(
            "${ui.masterVolume}",
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            color = Fm1.TextDim,
        )
    }
}

@Composable
private fun MiniToggle(label: String, on: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .width(20.dp)
            .height(14.dp)
            .background(
                if (on) color.copy(alpha = 0.3f) else Fm1.PanelRaised,
                RoundedCornerShape(2.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = if (on) color else Fm1.TextDim,
        )
    }
}
