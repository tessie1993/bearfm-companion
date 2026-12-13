package com.thefirmwarehub.fm1.domain.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Knob-move recording: coalescing, take validation, looping and interpolation. */
class MotionRecorderTest {

    /** A stopped, looping take made of [points]. */
    private fun loopingRecorder(vararg points: Pair<Long, Int>): MotionRecorder {
        val recorder = MotionRecorder()
        recorder.startRecording(points.first().first)
        points.forEach { (time, value) -> recorder.record(time, value) }
        recorder.stopRecording(points.last().first)
        recorder.loop(true)
        return recorder
    }

    @Test
    fun `recording stores coalesced points`() {
        val recorder = MotionRecorder()
        recorder.startRecording(0)

        assertTrue(recorder.record(0, 10))
        assertFalse(recorder.record(10, 10))
        assertTrue(recorder.record(20, 20))

        assertEquals(listOf(MotionPoint(0, 10), MotionPoint(20, 20)), recorder.points)
    }

    @Test
    fun `a duplicate timestamp replaces the last point`() {
        val recorder = MotionRecorder()
        recorder.startRecording(0)

        recorder.record(0, 10)
        recorder.record(0, 25)
        assertEquals(listOf(MotionPoint(0, 25)), recorder.points)

        recorder.record(10, 30)
        recorder.record(10, 40)
        assertEquals(listOf(MotionPoint(0, 25), MotionPoint(10, 40)), recorder.points)
    }

    @Test
    fun `max points drops the oldest`() {
        val recorder = MotionRecorder(maxPoints = 3)
        recorder.startRecording(0)
        for (i in 0..4) recorder.record(i * 10L, i)

        assertEquals(
            listOf(MotionPoint(20, 2), MotionPoint(30, 3), MotionPoint(40, 4)),
            recorder.points,
        )
    }

    @Test
    fun `stop keeps a take with two points and a positive duration`() {
        val recorder = MotionRecorder()
        recorder.startRecording(0)
        recorder.record(0, 4)
        recorder.record(120, 8)
        recorder.stopRecording(120)

        assertFalse(recorder.isRecording)
        assertEquals(2, recorder.points.size)
        assertEquals(120L, recorder.durationMs)
    }

    @Test
    fun `stop discards a single point take`() {
        val recorder = MotionRecorder()
        recorder.startRecording(0)
        recorder.record(0, 4)
        recorder.stopRecording(50)

        assertTrue(recorder.points.isEmpty())
        assertEquals(0L, recorder.durationMs)
    }

    @Test
    fun `stop discards a take without a positive duration`() {
        val recorder = MotionRecorder()
        recorder.startRecording(0)
        recorder.record(100, 1)
        recorder.record(50, 2)
        recorder.stopRecording(100)

        assertTrue(recorder.points.isEmpty())
    }

    @Test
    fun `loop only turns on when a take exists`() {
        val recorder = MotionRecorder()
        recorder.loop(true)
        assertFalse(recorder.isLooping)

        recorder.startRecording(0)
        recorder.record(0, 1)
        recorder.record(100, 2)
        recorder.stopRecording(100)

        recorder.loop(true)
        assertTrue(recorder.isLooping)
        recorder.loop(false)
        assertFalse(recorder.isLooping)
    }

    @Test
    fun `value at interpolates between points`() {
        val recorder = loopingRecorder(0L to 20, 100L to 120)

        assertEquals(20, recorder.valueAt(0))
        assertEquals(45, recorder.valueAt(25))
        assertEquals(70, recorder.valueAt(50))
        assertEquals(95, recorder.valueAt(75))
    }

    @Test
    fun `value at wraps at the end of the loop`() {
        val recorder = loopingRecorder(0L to 0, 100L to 100)

        assertEquals(recorder.valueAt(0), recorder.valueAt(100))
        assertEquals(recorder.valueAt(50), recorder.valueAt(150))
        assertEquals(recorder.valueAt(50), recorder.valueAt(-50))
        assertEquals(0, recorder.valueAt(100))
    }

    @Test
    fun `value at is null when not looping`() {
        val recorder = MotionRecorder()
        recorder.startRecording(0)
        recorder.record(0, 1)
        recorder.record(10, 2)
        recorder.stopRecording(10)

        assertNull(recorder.valueAt(5))
    }

    @Test
    fun `record is ignored when not recording`() {
        val recorder = MotionRecorder()
        assertFalse(recorder.record(0, 10))
        assertTrue(recorder.points.isEmpty())

        recorder.startRecording(0)
        recorder.record(0, 1)
        recorder.record(10, 2)
        recorder.stopRecording(10)

        assertFalse(recorder.record(20, 3))
        assertEquals(2, recorder.points.size)
    }

    @Test
    fun `start recording clears the previous take`() {
        val recorder = loopingRecorder(0L to 1, 10L to 2)
        recorder.startRecording(20)

        assertTrue(recorder.points.isEmpty())
        assertTrue(recorder.isRecording)
        assertFalse(recorder.isLooping)
    }

    @Test
    fun `points is an immutable snapshot`() {
        val recorder = MotionRecorder()
        recorder.startRecording(0)
        recorder.record(0, 1)
        val snapshot = recorder.points

        recorder.record(10, 2)

        assertEquals(1, snapshot.size)
        assertEquals(2, recorder.points.size)
    }

    @Test
    fun `stop is a no-op when not recording`() {
        val recorder = loopingRecorder(0L to 1, 10L to 2)
        val points = recorder.points

        recorder.stopRecording(999)

        assertFalse(recorder.isRecording)
        assertEquals(points, recorder.points)
    }

    @Test
    fun `clear resets everything`() {
        val recorder = loopingRecorder(0L to 1, 10L to 2)
        recorder.clear()

        assertTrue(recorder.points.isEmpty())
        assertFalse(recorder.isRecording)
        assertFalse(recorder.isLooping)
        assertEquals(0L, recorder.durationMs)
        assertNull(recorder.valueAt(0))
    }
}
