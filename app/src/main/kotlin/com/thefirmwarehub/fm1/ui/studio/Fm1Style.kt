/*
 * The FM-1 rack look, taken from the instrument's own firmware UI: near-black
 * ground, thin-bordered module cards, a status LED per module, tick-ring knobs
 * and a patched-cable field. The Studio wraps itself in [Fm1Scheme] so it keeps
 * this identity whatever the phone's wallpaper theme is.
 */
package com.thefirmwarehub.fm1.ui.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thefirmwarehub.fm1.domain.play.LfoWave
import com.thefirmwarehub.fm1.domain.play.ModSource
import com.thefirmwarehub.fm1.domain.play.ModTarget
import com.thefirmwarehub.fm1.domain.play.PatchRoute
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The FM-1 firmware palette: studio-dark panels with signal-colour accents. */
object Fm1 {
    val Ground = Color(0xFF0A0E13)
    val Panel = Color(0xFF10161D)
    val PanelRaised = Color(0xFF161E27)
    val Line = Color(0xFF1F2B36)
    val Text = Color(0xFFDCE6EC)
    val TextDim = Color(0xFF9AA9B5)
    val Cyan = Color(0xFF22D3EE)
    val Teal = Color(0xFF2DD4BF)
    val Magenta = Color(0xFFF472B6)
    val Amber = Color(0xFFF59E0B)
    val Green = Color(0xFF34D399)
    val Violet = Color(0xFFA78BFA)
    val Red = Color(0xFFF87171)
    val Blue = Color(0xFF60A5FA)

    /** One colour per patch cable, in route order. */
    val Cable = listOf(Cyan, Magenta, Amber, Green)
}

val Fm1Scheme = darkColorScheme(
    primary = Fm1.Cyan,
    onPrimary = Color(0xFF00212A),
    primaryContainer = Color(0xFF083344),
    onPrimaryContainer = Fm1.Cyan,
    secondary = Fm1.Teal,
    onSecondary = Color(0xFF00201C),
    secondaryContainer = Color(0xFF042F2E),
    onSecondaryContainer = Fm1.Teal,
    tertiary = Fm1.Magenta,
    onTertiary = Color(0xFF2A0A18),
    background = Fm1.Ground,
    onBackground = Fm1.Text,
    surface = Fm1.Panel,
    onSurface = Fm1.Text,
    surfaceVariant = Fm1.PanelRaised,
    onSurfaceVariant = Fm1.TextDim,
    outline = Fm1.Line,
    error = Fm1.Red,
)

/** The rack's backdrop: a deep gradient with two faint accent glows. */
@Composable
fun RackBackground(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Fm1.Ground, Color(0xFF0C141B), Color(0xFF0A0E13)),
            ),
        )
        val cyanCenter = Offset(size.width * 0.15f, size.height * 0.04f)
        val cyanRadius = size.width * 0.75f
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Fm1.Cyan.copy(alpha = 0.07f), Color.Transparent),
                center = cyanCenter,
                radius = cyanRadius,
            ),
            radius = cyanRadius,
            center = cyanCenter,
        )
        val violetCenter = Offset(size.width * 0.92f, size.height * 0.34f)
        val violetRadius = size.width * 0.65f
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Fm1.Violet.copy(alpha = 0.06f), Color.Transparent),
                center = violetCenter,
                radius = violetRadius,
            ),
            radius = violetRadius,
            center = violetCenter,
        )
    }
}

/**
 * A firmware-style module card: title, optional subtitle, a status LED and the
 * module's controls. [running] draws the firmware's Running/Stopped pill.
 */
@Composable
fun ModuleCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Color = Fm1.Cyan,
    running: Boolean? = null,
    runningLabel: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = Fm1.Panel,
        border = androidx.compose.foundation.BorderStroke(1.dp, Fm1.Line),
    ) {
        Box(
            Modifier.background(
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.08f), Color.Transparent, Color.Transparent),
                ),
            ),
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(9.dp)
                            .background(accent, RoundedCornerShape(2.dp)),
                    )
                    Spacer(Modifier.width(7.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            title.uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                            color = Fm1.Text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = Fm1.TextDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (running != null) StatusPill(running, runningLabel)
                    trailing?.invoke()
                }
                Spacer(Modifier.height(10.dp))
                content()
            }
        }
    }
}

/** The little LED + label chip in every module header. */
@Composable
fun StatusPill(running: Boolean, label: String? = null) {
    val color = if (running) Fm1.Teal else Fm1.TextDim
    Row(
        Modifier
            .background(Fm1.PanelRaised, RoundedCornerShape(3.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(5.dp).background(color, CircleShape))
        Spacer(Modifier.width(4.dp))
        Text(
            (label ?: if (running) "Running" else "Stopped").uppercase(),
            fontSize = 9.sp,
            letterSpacing = 0.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
    }
}

/**
 * A hardware-style knob: a dashed tick ring, the value arc and a pointer.
 * Drag vertically to change the value, like the FM-1's encoders.
 */
@Composable
fun FmKnob(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Fm1.Cyan,
    valueText: String = value.toString(),
    diameter: androidx.compose.ui.unit.Dp = 50.dp,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val range = (max - min).coerceAtLeast(1)
    val normalized = ((value - min).toFloat() / range).coerceIn(0f, 1f)
    val dragState = rememberDraggableState { delta ->
        change((current - (delta / 2.2f) * range / 100f).roundToInt().coerceIn(min, max))
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label.uppercase(),
            fontSize = 9.sp,
            letterSpacing = 0.6.sp,
            color = Fm1.TextDim,
            maxLines = 1,
        )
        Canvas(
            Modifier
                .size(diameter)
                .draggable(state = dragState, orientation = Orientation.Vertical),
        ) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f - 4.dp.toPx()
            // tick ring
            val ticks = 21
            for (i in 0 until ticks) {
                val angle = Math.toRadians((135.0 + 270.0 * i / (ticks - 1)))
                val lit = i / (ticks - 1f) <= normalized
                drawLine(
                    color = if (lit) accent.copy(alpha = 0.85f) else Fm1.Line,
                    start = Offset(
                        c.x + (cos(angle) * (radius - 3.dp.toPx())).toFloat(),
                        c.y + (sin(angle) * (radius - 3.dp.toPx())).toFloat(),
                    ),
                    end = Offset(
                        c.x + (cos(angle) * radius).toFloat(),
                        c.y + (sin(angle) * radius).toFloat(),
                    ),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            // knob body
            val body = radius - 5.dp.toPx()
            drawCircle(Fm1.PanelRaised, body, c)
            drawCircle(Fm1.Line, body, c, style = Stroke(1.dp.toPx()))
            drawArc(
                color = accent.copy(alpha = 0.55f),
                startAngle = 135f,
                sweepAngle = 270f * normalized,
                useCenter = false,
                topLeft = Offset(c.x - body, c.y - body),
                size = Size(body * 2, body * 2),
                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
            )
            val angle = Math.toRadians((135f + 270f * normalized).toDouble())
            drawLine(
                color = accent,
                start = c,
                end = Offset(
                    c.x + (body * 0.72f * cos(angle)).toFloat(),
                    c.y + (body * 0.72f * sin(angle)).toFloat(),
                ),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(Fm1.TextDim.copy(alpha = 0.7f), 1.6.dp.toPx(), c)
        }
        Text(
            valueText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = accent,
            maxLines = 1,
        )
    }
}

/** A small static preview of an LFO shape, drawn like the firmware's graph. */
@Composable
fun WavePreview(
    wave: LfoWave,
    modifier: Modifier = Modifier,
    accent: Color = Fm1.Cyan,
) {
    Canvas(modifier) {
        // grid
        for (i in 0..4) {
            val x = size.width * i / 4f
            drawLine(Fm1.Line.copy(alpha = 0.7f), Offset(x, 0f), Offset(x, size.height), 1f)
        }
        drawLine(
            Fm1.Line.copy(alpha = 0.7f),
            Offset(0f, size.height / 2f),
            Offset(size.width, size.height / 2f),
            1f,
        )
        val path = Path()
        val steps = 120
        for (i in 0..steps) {
            val phase = i / steps.toDouble() * 2.0
            val v = when (wave) {
                LfoWave.SINE -> (sin(phase * 2 * Math.PI) * 0.5 + 0.5)
                LfoWave.TRIANGLE -> {
                    val f = (phase % 1.0).toFloat()
                    (if (f < 0.5f) f * 2f else 2f - f * 2f).toDouble()
                }
                LfoWave.SAW -> phase % 1.0
                LfoWave.SQUARE -> if (phase % 1.0 < 0.5) 1.0 else 0.0
            }
            val x = size.width * i / steps
            val y = size.height * (1f - v.toFloat() * 0.8f - 0.1f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, accent, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

/**
 * The patch field: source jacks on the left, target jacks on the right, and a
 * cable per enabled route. The rows underneath stay the editable controls.
 */
@Composable
fun PatchField(
    routes: List<PatchRoute>,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val sources = ModSource.entries
        val targets = ModTarget.entries
        val jack = 5.dp.toPx()
        val padY = 12.dp.toPx()
        val leftX = 40.dp.toPx()
        val rightX = size.width - 40.dp.toPx()
        val height = size.height - padY * 2
        fun sourceY(i: Int) = padY + height * i / (sources.size - 1f).coerceAtLeast(1f)
        fun targetY(i: Int) = padY + height * i / (targets.size - 1f).coerceAtLeast(1f)

        // cables first, under the jacks
        routes.forEachIndexed { index, route ->
            if (!route.on) return@forEachIndexed
            val from = Offset(leftX, sourceY(route.source.ordinal))
            val to = Offset(rightX, targetY(route.target.ordinal))
            val color = Fm1.Cable[index % Fm1.Cable.size]
            val sag = 10.dp.toPx() + kotlin.math.abs(to.y - from.y) * 0.35f
            val path = Path().apply {
                moveTo(from.x, from.y)
                cubicTo(
                    from.x + size.width * 0.30f, from.y + sag,
                    to.x - size.width * 0.30f, to.y + sag,
                    to.x, to.y,
                )
            }
            drawPath(path, color.copy(alpha = 0.28f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path, color, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(color, jack * 0.55f, from)
            drawCircle(color, jack * 0.55f, to)
        }

        // jacks
        fun jack(at: Offset, color: Color) {
            drawCircle(Fm1.PanelRaised, jack, at)
            drawCircle(Fm1.Line, jack, at, style = Stroke(1.dp.toPx()))
            drawCircle(color.copy(alpha = 0.7f), jack * 0.4f, at)
        }
        sources.forEachIndexed { i, _ -> jack(Offset(leftX, sourceY(i)), Fm1.TextDim) }
        targets.forEachIndexed { i, _ -> jack(Offset(rightX, targetY(i)), Fm1.TextDim) }

        // labels, with the platform paint like the other diagrams
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.textSize = 9.sp.toPx()
        paint.color = android.graphics.Color.argb(235, 154, 169, 181)
        paint.textAlign = android.graphics.Paint.Align.RIGHT
        sources.forEachIndexed { i, s ->
            drawContext.canvas.nativeCanvas.drawText(
                s.short.uppercase(),
                leftX - jack - 4.dp.toPx(),
                sourceY(i) + paint.textSize * 0.35f,
                paint,
            )
        }
        paint.textAlign = android.graphics.Paint.Align.LEFT
        targets.forEachIndexed { i, t ->
            drawContext.canvas.nativeCanvas.drawText(
                "CC${t.cc}",
                rightX + jack + 4.dp.toPx(),
                targetY(i) + paint.textSize * 0.35f,
                paint,
            )
        }
    }
}

/** A segmented LED meter, as on the firmware's master output. */
@Composable
fun LedMeter(
    value: Float,
    segments: Int = 12,
    modifier: Modifier = Modifier,
    accent: Color = Fm1.Green,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        val lit = (value.coerceIn(0f, 1f) * segments).roundToInt()
        repeat(segments) { i ->
            val color = when {
                i >= segments - 2 -> Fm1.Red
                i >= segments - 4 -> Fm1.Amber
                else -> accent
            }
            Box(
                Modifier
                    .width(4.dp)
                    .height(10.dp)
                    .background(
                        if (i < lit) color else Fm1.Line,
                        RoundedCornerShape(1.dp),
                    ),
            )
        }
    }
}

/**
 * A 3D waterfall wavetable: [frames] single-cycle slices stacked in
 * perspective, each morphing its harmonic emphasis across the six operator
 * [levels] of the current voice. The phase drifts slowly, so the surface
 * breathes while you edit.
 */
@Composable
fun Wavetable3D(
    levels: IntArray,
    modifier: Modifier = Modifier,
    frames: Int = 9,
) {
    val reduceMotion = rememberReducedMotion()
    val phase = if (reduceMotion) {
        0.25f
    } else {
        val transition = rememberInfiniteTransition(label = "wavetable")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        ).value
    }
    Canvas(modifier) {
        val steps = 110
        val count = frames.coerceIn(3, 24)
        val weights = FloatArray(6) { levels.getOrElse(it) { 0 }.coerceIn(0, 99) / 99f }
        for (f in 0 until count) {
            val t = f / (count - 1f)
            val color = wavetableColor(t)
            val baseY = size.height * (0.10f + 0.78f * t)
            val ampY = size.height * (0.16f - 0.05f * t)
            val x0 = size.width * (0.07f + 0.07f * (1f - t))
            val x1 = size.width * (0.93f - 0.07f * (1f - t))
            val center = t * 5f
            val amps = FloatArray(6) { k ->
                val d = k - center
                weights[k] * kotlin.math.exp(-(d * d) / 1.8f)
            }
            val total = amps.sum().coerceAtLeast(0.001f)

            val path = Path()
            for (i in 0..steps) {
                val x = i / steps.toFloat()
                var wave = 0f
                for (k in 0 until 6) {
                    wave += amps[k] * sin(2 * Math.PI * (k + 1) * x + phase * 2 * Math.PI).toFloat()
                }
                wave /= total
                val px = x0 + (x1 - x0) * x
                val py = baseY - wave * ampY
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }

            // Opaque sheet first, so nearer frames occlude the ones behind.
            val sheet = Path().apply {
                addPath(path)
                lineTo(x1, baseY + ampY)
                lineTo(x0, baseY + ampY)
                close()
            }
            drawPath(sheet, Fm1.Panel.copy(alpha = 0.94f))
            drawLine(
                Fm1.Line.copy(alpha = 0.25f + 0.25f * t),
                Offset(x0, baseY),
                Offset(x1, baseY),
                1f,
            )
            drawPath(path, color.copy(alpha = 0.10f + 0.08f * t), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path, color.copy(alpha = 0.55f + 0.4f * t), style = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/** The wavetable's depth gradient: cyan at the back, amber at the front. */
private val WavetableColors = listOf(Fm1.Cyan, Fm1.Blue, Fm1.Violet, Fm1.Magenta, Fm1.Amber)

internal fun wavetableColor(t: Float): Color {
    val scaled = t.coerceIn(0f, 1f) * (WavetableColors.size - 1)
    val index = scaled.toInt().coerceIn(0, WavetableColors.size - 2)
    return androidx.compose.ui.graphics.lerp(
        WavetableColors[index],
        WavetableColors[index + 1],
        scaled - index,
    )
}

/** True when the system's animator duration scale is zero (reduce motion). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}

/**
 * The polyrhythm rings: one circle per pulse count, a dot for every pulse,
 * all orbiting the same centre. The vertical line at the top is the trigger.
 */
@Composable
fun PolyScope(
    rings: List<Int>,
    rotation: Float,
    modifier: Modifier = Modifier,
    colors: List<Color> = Fm1.Cable,
) {
    Canvas(modifier) {
        if (rings.isEmpty()) return@Canvas
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = size.minDimension / 2f - 8.dp.toPx()
        rings.forEachIndexed { ringIndex, pulses ->
            val radius = maxRadius * (ringIndex + 1) / rings.size
            val color = colors[ringIndex % colors.size]
            drawCircle(color.copy(alpha = 0.18f), radius, center, style = Stroke(1.dp.toPx()))
            repeat(pulses.coerceAtLeast(1)) { i ->
                val phase = ((rotation + i.toDouble() / pulses) % 1.0 + 1.0) % 1.0
                val angle = phase * 2 * Math.PI - Math.PI / 2
                val dot = Offset(
                    center.x + (radius * cos(angle)).toFloat(),
                    center.y + (radius * sin(angle)).toFloat(),
                )
                drawCircle(color.copy(alpha = 0.16f), 6.dp.toPx(), dot)
                drawCircle(color, 2.5.dp.toPx(), dot)
            }
        }
        drawLine(
            Fm1.Text.copy(alpha = 0.35f),
            Offset(center.x, 0f),
            Offset(center.x, size.height),
            1.dp.toPx(),
        )
    }
}

/**
 * A mixer channel fader with a peak meter beside it: drag vertically to set
 * [value], the meter shows the channel's [activity].
 */
@Composable
fun FaderMeter(
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    max: Int = 127,
    activity: Float = 0f,
    accent: Color = Fm1.Cyan,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val drag = rememberDraggableState { delta ->
        change((current - delta / 1.6f).roundToInt().coerceIn(0, max))
    }
    Canvas(modifier.draggable(drag, Orientation.Vertical)) {
        val cx = size.width * 0.34f
        val thumb = 8.dp.toPx()
        val usable = (size.height - thumb).coerceAtLeast(1f)
        drawLine(Fm1.Line, Offset(cx, thumb / 2), Offset(cx, size.height - thumb / 2), 3.dp.toPx())
        for (i in 0..8) {
            val y = thumb / 2 + usable * i / 8f
            drawLine(
                Fm1.Line.copy(alpha = 0.7f),
                Offset(cx - 8.dp.toPx(), y),
                Offset(cx - 3.dp.toPx(), y),
                1.dp.toPx(),
            )
        }
        val y = thumb / 2 + usable * (1f - value / max.toFloat())
        drawRoundRect(
            color = accent.copy(alpha = 0.3f),
            topLeft = Offset(cx - 8.dp.toPx(), y - thumb / 2),
            size = Size(16.dp.toPx(), thumb),
            cornerRadius = CornerRadius(2.dp.toPx()),
        )
        drawLine(
            accent,
            Offset(cx - 8.dp.toPx(), y),
            Offset(cx + 8.dp.toPx(), y),
            2.dp.toPx(),
        )
        // peak meter
        val mx = size.width * 0.82f
        val segments = 18
        val segH = size.height / segments
        for (i in 0 until segments) {
            val color = when {
                i >= segments - 2 -> Fm1.Red
                i >= segments - 5 -> Fm1.Amber
                else -> Fm1.Green
            }
            drawRect(
                if (activity.coerceIn(0f, 1f) * segments > i) color else Fm1.Line.copy(alpha = 0.5f),
                Offset(mx, size.height - (i + 1) * segH + 1f),
                Size(3.dp.toPx(), segH - 2f),
            )
        }
    }
}
