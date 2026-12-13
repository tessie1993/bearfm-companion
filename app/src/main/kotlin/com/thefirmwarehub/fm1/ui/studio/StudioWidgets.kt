package com.thefirmwarehub.fm1.ui.studio

import android.graphics.Paint
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thefirmwarehub.fm1.domain.fm.Dx7
import com.thefirmwarehub.fm1.domain.physics.FractalField
import com.thefirmwarehub.fm1.domain.physics.FractalKind
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Surfaces
// ---------------------------------------------------------------------------

@Composable
fun StudioCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.18f)),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        color = accent,
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                trailing?.invoke()
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

// ---------------------------------------------------------------------------
// Knob
// ---------------------------------------------------------------------------

@Composable
fun Knob(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    valueText: String = value.toString(),
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val range = (max - min).coerceAtLeast(1)
    val normalized = ((value - min).toFloat() / range).coerceIn(0f, 1f)
    val dragState = rememberDraggableState { delta ->
        change((current - (delta / 2.2f) * range / 100f).roundToInt().coerceIn(min, max))
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            Modifier
                .size(58.dp)
                .draggable(state = dragState, orientation = androidx.compose.foundation.gestures.Orientation.Vertical),
        ) {
            val stroke = 5.dp.toPx()
            val inset = stroke
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = accent.copy(alpha = 0.16f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = accent,
                startAngle = 135f,
                sweepAngle = 270f * normalized,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            val angle = Math.toRadians((135f + 270f * normalized).toDouble())
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f - stroke * 1.6f
            drawLine(
                color = accent,
                start = center,
                end = Offset(
                    center.x + (radius * kotlin.math.cos(angle)).toFloat(),
                    center.y + (radius * kotlin.math.sin(angle)).toFloat(),
                ),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(accent.copy(alpha = 0.35f), 3.dp.toPx(), center)
        }
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            letterSpacing = 0.6.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            valueText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = accent,
            fontFamily = FontFamily.Monospace,
        )
    }
}

// ---------------------------------------------------------------------------
// Algorithm diagram
// ---------------------------------------------------------------------------

@Composable
fun AlgorithmDiagram(
    algorithm: Int,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.secondary,
) {
    val alg = Dx7.ALGS[(algorithm - 1).coerceIn(0, 31)]
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    }
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val pad = 8.dp.toPx()
        val depth = IntArray(7)
        repeat(7) {
            for ((from, to) in alg.edges) {
                if (depth[from] < depth[to] + 1) depth[from] = depth[to] + 1
            }
        }
        val maxDepth = (1..6).maxOf { depth[it] }
        val rows = (0..maxDepth).map { d -> (1..6).filter { depth[it] == d } }
        val maxCount = rows.maxOf { it.size }
        val gap = 4.dp.toPx()
        val boxW = minOf(24.dp.toPx(), (size.width - pad * 2 - gap * (maxCount - 1)) / maxCount)
        val boxH = 17.dp.toPx()
        val rowGap = if (maxDepth == 0) 0f else (size.height - pad * 2 - boxH) / maxDepth
        val centers = HashMap<Int, Offset>()
        rows.forEachIndexed { rowIndex, ops ->
            val totalW = ops.size * boxW + (ops.size - 1) * gap
            val startX = (size.width - totalW) / 2f
            val y = size.height - pad - boxH / 2f - rowIndex * rowGap
            ops.forEachIndexed { i, op ->
                centers[op] = Offset(startX + i * (boxW + gap) + boxW / 2f, y)
            }
        }

        // edges first, under the boxes
        for ((from, to) in alg.edges) {
            val a = centers[from] ?: continue
            val b = centers[to] ?: continue
            drawLine(
                color = accent.copy(alpha = 0.42f),
                start = Offset(a.x, a.y + boxH / 2f),
                end = Offset(b.x, b.y - boxH / 2f),
                strokeWidth = 1.3.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(accent.copy(alpha = 0.5f), 1.7.dp.toPx(), Offset(b.x, b.y - boxH / 2f))
        }

        paint.textSize = 9.sp.toPx()
        for (op in 1..6) {
            val c = centers[op] ?: continue
            val carrier = op in alg.carriers
            val fill = if (carrier) accent.copy(alpha = 0.9f) else surfaceVariant
            drawRoundRect(
                color = fill,
                topLeft = Offset(c.x - boxW / 2f, c.y - boxH / 2f),
                size = Size(boxW, boxH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
            )
            drawRoundRect(
                color = if (carrier) accent else accent.copy(alpha = 0.28f),
                topLeft = Offset(c.x - boxW / 2f, c.y - boxH / 2f),
                size = Size(boxW, boxH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
                style = Stroke(1.dp.toPx()),
            )
            paint.color = if (carrier) android.graphics.Color.rgb(0, 33, 42)
            else onSurfaceVariant.toArgbCompat()
            drawContext.canvas.nativeCanvas.drawText(
                op.toString(),
                c.x,
                c.y + paint.textSize * 0.36f,
                paint,
            )
        }

        // feedback loop
        val fb = centers[alg.fb]
        if (fb != null) {
            val left = fb.x + boxW / 2f
            drawRoundRect(
                color = accent.copy(alpha = 0.5f),
                topLeft = Offset(left + 1.dp.toPx(), fb.y - boxH / 2f - 2.dp.toPx()),
                size = Size(6.dp.toPx(), boxH + 4.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
                style = Stroke(1.2.dp.toPx()),
            )
        }
    }
}

/** Local conversion so the Canvas text paint does not depend on Compose internals. */
private fun Color.toArgbCompat(): Int =
    android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

// ---------------------------------------------------------------------------
// Spectral trail
// ---------------------------------------------------------------------------

@Composable
fun SpectralTrail(
    levels: IntArray,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.secondary,
) {
    val reduceMotion = rememberReducedMotion()
    val phase = if (reduceMotion) {
        0.3f
    } else {
        val transition = rememberInfiniteTransition(label = "spectral")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        ).value
    }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER } }
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val labelH = 10.dp.toPx()
        val usableH = size.height - labelH
        val gap = 4.dp.toPx()
        val barW = (size.width - gap * 5) / 6f
        paint.textSize = 8.sp.toPx()
        paint.color = onSurfaceVariant.toArgbCompat()
        for (i in 0 until 6) {
            val level = levels.getOrElse(i) { 0 }.coerceIn(0, 99) / 99f
            val x = i * (barW + gap)
            val h = usableH * level
            val top = usableH - h
            // ghost trail above the bar
            for (g in 1..4) {
                val alpha = (0.20f - g * 0.04f) * (0.6f + 0.4f * kotlin.math.sin((phase + g * 0.12f) * Math.PI * 2).toFloat())
                if (alpha > 0f) {
                    drawRect(
                        color = accent.copy(alpha = alpha.coerceAtLeast(0f)),
                        topLeft = Offset(x, (top - g * 2.5.dp.toPx()).coerceAtLeast(0f)),
                        size = Size(barW, 2.dp.toPx()),
                    )
                }
            }
            drawRoundRect(
                color = accent.copy(alpha = 0.18f),
                topLeft = Offset(x, 0f),
                size = Size(barW, usableH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
            )
            drawRoundRect(
                color = accent.copy(alpha = 0.35f + 0.55f * level),
                topLeft = Offset(x, top),
                size = Size(barW, h.coerceAtLeast(1.5.dp.toPx())),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
            )
            drawContext.canvas.nativeCanvas.drawText(
                "${i + 1}",
                x + barW / 2f,
                size.height - 1.dp.toPx(),
                paint,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Step grid
// ---------------------------------------------------------------------------

@Composable
fun StepGrid(
    tracks: List<StudioTrack>,
    currentStep: Int,
    colors: List<Color>,
    onToggle: (track: Int, step: Int) -> Unit,
    onMute: (track: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    val cell: Dp = 25.dp
    Row(modifier) {
        Column {
            Spacer(Modifier.height(18.dp))
            tracks.forEachIndexed { i, track ->
                Row(
                    Modifier.height(cell),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable { onMute(i) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (track.mute) Icons.AutoMirrored.Filled.VolumeOff
                            else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (track.mute) "Unmute ${track.name}" else "Mute ${track.name}",
                            tint = if (track.mute) MaterialTheme.colorScheme.error
                            else colors.getOrElse(i) { MaterialTheme.colorScheme.primary },
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        track.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (track.mute) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(42.dp),
                    )
                }
            }
        }
        Column(Modifier.horizontalScroll(scroll)) {
            Row(Modifier.width(cell * 16f)) {
                repeat(16) { step ->
                    Box(
                        Modifier
                            .width(cell)
                            .height(18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (step % 4 == 0) "${step / 4 + 1}" else "·",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 8.sp,
                            color = when {
                                step == currentStep -> MaterialTheme.colorScheme.primary
                                step % 4 == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
                        )
                    }
                }
            }
            tracks.forEachIndexed { trackIndex, track ->
                Row(Modifier.width(cell * 16f)) {
                    repeat(16) { step ->
                        val on = track.steps.getOrElse(step) { false }
                        val color = colors.getOrElse(trackIndex) { MaterialTheme.colorScheme.primary }
                        Box(
                            Modifier
                                .width(cell)
                                .height(cell)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    when {
                                        on && track.mute -> color.copy(alpha = 0.15f)
                                        on -> color.copy(alpha = 0.85f)
                                        step == currentStep -> MaterialTheme.colorScheme.surfaceVariant
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    },
                                )
                                .border(
                                    width = if (step == currentStep) 1.dp else 0.dp,
                                    color = if (step == currentStep) color.copy(alpha = 0.7f)
                                    else Color.Transparent,
                                    shape = RoundedCornerShape(5.dp),
                                )
                                .clickable { onToggle(trackIndex, step) },
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Quantum dial
// ---------------------------------------------------------------------------

@Composable
fun QuantumDial(
    index: Int,
    onIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.tertiary,
) {
    val current by rememberUpdatedState(index)
    val change by rememberUpdatedState(onIndex)
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val surface = MaterialTheme.colorScheme.surface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(70.dp)
                .pointerInput(Unit) {
                    var acc = 0f
                    val threshold = 24.dp.toPx()
                    detectDragGestures { ch, drag ->
                        acc += drag.y
                        while (acc > threshold) {
                            change((current + 1) % STEP_DIVISIONS.size)
                            acc -= threshold
                        }
                        while (acc < -threshold) {
                            change((current + STEP_DIVISIONS.size - 1) % STEP_DIVISIONS.size)
                            acc += threshold
                        }
                        ch.consume()
                    }
                },
        ) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f - 2.dp.toPx()
            drawCircle(surfaceVariant, r, c)
            drawCircle(accent.copy(alpha = 0.2f), r, c, style = Stroke(1.dp.toPx()))
            repeat(STEP_DIVISIONS.size) { i ->
                val start = -90f + i * 45f
                val selected = i == index
                drawArc(
                    color = when {
                        selected -> accent
                        i % 2 == 0 -> accent.copy(alpha = 0.28f)
                        else -> onSurfaceVariant.copy(alpha = 0.18f)
                    },
                    startAngle = start + 2f,
                    sweepAngle = 41f,
                    useCenter = true,
                )
            }
            drawCircle(surface, r * 0.52f, c)
            drawCircle(accent.copy(alpha = 0.55f), r * 0.52f, c, style = Stroke(1.dp.toPx()))
            val angle = Math.toRadians((-90f + index * 45f + 20f).toDouble())
            drawLine(
                color = accent,
                start = c,
                end = Offset(
                    c.x + (r * 0.42f * kotlin.math.cos(angle)).toFloat(),
                    c.y + (r * 0.42f * kotlin.math.sin(angle)).toFloat(),
                ),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(accent, 2.5.dp.toPx(), c)
        }
        Text(
            STEP_DIVISIONS[index].label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = accent,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            "step rate",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// Piano
// ---------------------------------------------------------------------------

@Composable
fun Piano(
    startMidi: Int,
    octaves: Int = 2,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    activeNotes: Set<Int> = emptySet(),
    onNoteOn: (Int) -> Unit,
    onNoteOff: (Int) -> Unit,
) {
    var pressed by remember { mutableStateOf<Int?>(null) }
    val noteOn by rememberUpdatedState(onNoteOn)
    val noteOff by rememberUpdatedState(onNoteOff)
    val whiteSemis = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    val blackSemis = intArrayOf(1, 3, 6, 8, 10)
    val whiteCount = octaves * 7

    Canvas(
        modifier.pointerInput(startMidi) {
            fun noteAt(x: Float, y: Float): Int? {
                val whiteW = size.width.toFloat() / whiteCount
                val blackW = whiteW * 0.62f
                val blackH = size.height * 0.62f
                val whiteIndex = (x / whiteW).toInt().coerceIn(0, whiteCount - 1)
                val inOct = whiteIndex % 7
                val base = startMidi + 12 * (whiteIndex / 7)
                if (y <= blackH && inOct in intArrayOf(0, 1, 3, 4, 5)) {
                    val boundary = (whiteIndex + 1) * whiteW
                    if (abs(x - boundary) <= blackW / 2f) {
                        val semis = intArrayOf(1, 3, 6, 8, 10)
                        val which = when (inOct) {
                            0 -> 0
                            1 -> 1
                            3 -> 2
                            4 -> 3
                            else -> 4
                        }
                        return base + semis[which]
                    }
                }
                if (y <= blackH && inOct in intArrayOf(1, 2, 4, 5, 6)) {
                    val boundary = whiteIndex * whiteW
                    if (abs(x - boundary) <= blackW / 2f) {
                        val semis = intArrayOf(1, 3, 6, 8, 10)
                        val which = when (inOct) {
                            1 -> 0
                            2 -> 1
                            4 -> 2
                            5 -> 3
                            else -> 4
                        }
                        return base + semis[which]
                    }
                }
                return base + whiteSemis[inOct]
            }

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var note = noteAt(down.position.x, down.position.y)
                if (note != null) {
                    pressed = note
                    noteOn(note)
                }
                down.consume()
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val next = noteAt(change.position.x, change.position.y)
                    if (next != null && next != note) {
                        note?.let(noteOff)
                        note = next
                        pressed = next
                        noteOn(next)
                    }
                    change.consume()
                }
                note?.let(noteOff)
                pressed = null
            }
        },
    ) {
        val whiteW = size.width / whiteCount
        val blackW = whiteW * 0.62f
        val blackH = size.height * 0.62f
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        val density = this
        whitePaint.textSize = 8.sp.toPx()
        for (i in 0 until whiteCount) {
            val note = startMidi + 12 * (i / 7) + whiteSemis[i % 7]
            val x = i * whiteW
            val isPressed = note == pressed || note in activeNotes
            drawRoundRect(
                color = if (isPressed) accent.copy(alpha = 0.55f) else Color(0xFFF4EFE6),
                topLeft = Offset(x + 0.7f, 0f),
                size = Size(whiteW - 1.4f, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
            )
            drawRoundRect(
                color = Color(0xFF17131F).copy(alpha = 0.35f),
                topLeft = Offset(x + 0.7f, 0f),
                size = Size(whiteW - 1.4f, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
                style = Stroke(0.8.dp.toPx()),
            )
            if (i % 7 == 0) {
                whitePaint.color = android.graphics.Color.argb(150, 40, 32, 52)
                drawContext.canvas.nativeCanvas.drawText(
                    "C${(note / 12) - 1}",
                    x + whiteW / 2f,
                    size.height - 5.dp.toPx(),
                    whitePaint,
                )
            }
        }
        for (oct in 0 until octaves) {
            for ((which, semi) in blackSemis.withIndex()) {
                val whiteIndex = when (which) {
                    0 -> 0
                    1 -> 1
                    2 -> 3
                    3 -> 4
                    else -> 5
                }
                val note = startMidi + oct * 12 + semi
                val x = (oct * 7 + whiteIndex + 1) * whiteW - blackW / 2f
                val isPressed = note == pressed || note in activeNotes
                drawRoundRect(
                    color = if (isPressed) accent else Color(0xFF16121E),
                    topLeft = Offset(x, 0f),
                    size = Size(blackW, blackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5.dp.toPx()),
                )
                drawRoundRect(
                    color = accent.copy(alpha = if (isPressed) 0.9f else 0.25f),
                    topLeft = Offset(x, 0f),
                    size = Size(blackW, blackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5.dp.toPx()),
                    style = Stroke(0.8.dp.toPx()),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Fractal / physics scope
// ---------------------------------------------------------------------------

@Composable
fun FractalScope(
    kind: FractalKind,
    a: Float,
    b: Float,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.secondary,
) {
    val trail = remember(kind) { FractalField(kind, seed = 11L).trail(540) }
    val grid = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)
    Canvas(modifier) {
        val pad = 6.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        for (i in 0..4) {
            drawLine(
                color = grid,
                start = Offset(pad, pad + h * i / 4f),
                end = Offset(pad + w, pad + h * i / 4f),
                strokeWidth = 0.7.dp.toPx(),
            )
            drawLine(
                color = grid,
                start = Offset(pad + w * i / 4f, pad),
                end = Offset(pad + w * i / 4f, pad + h),
                strokeWidth = 0.7.dp.toPx(),
            )
        }
        trail.forEachIndexed { i, p ->
            if (i > 0) {
                val prev = trail[i - 1]
                drawLine(
                    color = accent.copy(alpha = 0.06f + 0.6f * (i.toFloat() / trail.size)),
                    start = Offset(pad + prev.x * w, pad + (1f - prev.y) * h),
                    end = Offset(pad + p.x * w, pad + (1f - p.y) * h),
                    strokeWidth = 1.1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        drawCircle(
            color = accent.copy(alpha = 0.25f),
            radius = 8.dp.toPx(),
            center = Offset(pad + a * w, pad + (1f - b) * h),
        )
        drawCircle(
            color = accent,
            radius = 3.dp.toPx(),
            center = Offset(pad + a * w, pad + (1f - b) * h),
        )
    }
}

// ---------------------------------------------------------------------------
// Small helpers
// ---------------------------------------------------------------------------

@Composable
fun TinyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    selected: Boolean? = null,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected?.let { this.selected = it }
            },
        color = accent.copy(
            alpha = when {
                !enabled -> 0.05f
                selected == true -> 0.28f
                else -> 0.14f
            },
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            accent.copy(
                alpha = when {
                    !enabled -> 0.12f
                    selected == true -> 0.85f
                    else -> 0.4f
                },
            ),
        ),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            color = if (enabled) accent else accent.copy(alpha = 0.4f),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}

@Composable
fun Dot(color: Color, size: Dp = 7.dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
    )
}
