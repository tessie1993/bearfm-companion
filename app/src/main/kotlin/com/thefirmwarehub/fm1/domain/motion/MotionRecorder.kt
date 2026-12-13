/*
 * Knob-move recording: capture a gesture as timestamped points, then loop it.
 * Pure Kotlin so the recorder is unit-tested without a device.
 */
package com.thefirmwarehub.fm1.domain.motion

import kotlin.math.roundToInt

/** One captured knob position: [value] at [timeMs] on the recorder's clock. */
data class MotionPoint(val timeMs: Long, val value: Int)

/**
 * Records a knob gesture as a list of [MotionPoint]s and plays it back as a
 * loop, the way the knob-move recorder works in a modular rack.
 *
 * While recording, points are coalesced: a repeated value extends the previous
 * point instead of adding a new one, and a point at the same timestamp
 * replaces the previous one. At most [maxPoints] are kept, oldest first out.
 * The recorder is not thread-safe; drive it from one thread at a time.
 */
class MotionRecorder(private val maxPoints: Int = 512) {

    private val take = mutableListOf<MotionPoint>()
    private var recording = false
    private var looping = false

    /** Immutable snapshot of the points captured so far. */
    val points: List<MotionPoint>
        get() = take.toList()

    /** Whether a gesture is being captured right now. */
    val isRecording: Boolean
        get() = recording

    /** Whether [valueAt] is playing the take back as a loop. */
    val isLooping: Boolean
        get() = looping

    /** Length of the take in milliseconds, from its first to its last point. */
    val durationMs: Long
        get() = if (take.size < 2) 0L else take.last().timeMs - take.first().timeMs

    /**
     * Starts a fresh take at [nowMs], dropping any previous points and
     * stopping loop playback.
     */
    fun startRecording(nowMs: Long) {
        take.clear()
        recording = true
        looping = false
    }

    /**
     * Captures [value] at [nowMs] while recording.
     *
     * A point at the same timestamp as the last one replaces it, and a value
     * equal to the last one is coalesced into it. When the take is full, the
     * oldest point is dropped.
     *
     * @return true when a point was stored or updated.
     */
    fun record(nowMs: Long, value: Int): Boolean {
        if (!recording) return false
        val last = take.lastOrNull()
        if (last != null && last.timeMs == nowMs) {
            take[take.lastIndex] = MotionPoint(nowMs, value)
            return true
        }
        if (last != null && last.value == value) return false
        take += MotionPoint(nowMs, value)
        while (take.size > maxPoints) take.removeAt(0)
        return true
    }

    /**
     * Ends the take at [nowMs]. Takes with fewer than two points or no
     * positive duration are discarded; anything else is kept for looping.
     */
    fun stopRecording(nowMs: Long) {
        if (!recording) return
        recording = false
        if (take.size < 2 || durationMs <= 0L) take.clear()
    }

    /**
     * Turns loop playback on or off. Turning it on requires a take of at
     * least two points.
     */
    fun loop(loop: Boolean) {
        if (loop && (take.size < 2 || durationMs <= 0L)) return
        looping = loop
    }

    /** Drops the take and resets recording and looping. */
    fun clear() {
        take.clear()
        recording = false
        looping = false
    }

    /**
     * The interpolated knob value at [nowMs] while looping, or null when not
     * looping or there is no take. Time wraps around the take's duration, and
     * values are interpolated linearly between neighbouring points.
     */
    fun valueAt(nowMs: Long): Int? {
        if (!looping || take.size < 2) return null
        val duration = durationMs
        if (duration <= 0L) return null
        val origin = take.first().timeMs
        val position = (nowMs - origin).mod(duration)
        var previous = take.first()
        for (point in take) {
            val offset = point.timeMs - origin
            if (offset >= position) {
                val from = previous.timeMs - origin
                if (offset == from) return point.value
                val ratio = (position - from).toDouble() / (offset - from)
                return (previous.value + (point.value.toDouble() - previous.value) * ratio).roundToInt()
            }
            previous = point
        }
        return take.last().value
    }
}
