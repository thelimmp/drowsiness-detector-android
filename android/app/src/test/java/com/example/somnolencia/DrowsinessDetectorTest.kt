package com.example.somnolencia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DrowsinessDetectorTest {

    @Test
    fun normalBlink_doesNotTriggerAlarm() {
        val detector = DrowsinessDetector(windowMs = 3000L, triggerRatio = 0.80f, releaseRatio = 0.50f, minFrames = 8)
        var t = 0L
        // 3 seconds of open eyes with a brief 300 ms blink in the middle
        while (t <= 3200L) {
            val closed = t in 1200L..1500L
            assertFalse("Blink at t=$t should not trigger alarm", detector.update(t, closed))
            t += 150L
        }
        assertFalse(detector.alarmActive)
        assertTrue(detector.closedRatio < 0.25f)
    }

    @Test
    fun sustainedClosedEyes_triggersAlarmWhenWindowFull() {
        val detector = DrowsinessDetector(windowMs = 3000L, triggerRatio = 0.80f, releaseRatio = 0.50f, minFrames = 8)
        var active = false
        for (t in 0L..3000L step 200L) {
            active = detector.update(t, true)
        }
        assertTrue(active)
        assertTrue(detector.alarmActive)
        assertEquals(1.0f, detector.closedRatio, 0.001f)
    }

    @Test
    fun incompleteWindow_doesNotTriggerEvenIfAllClosed() {
        val detector = DrowsinessDetector(windowMs = 3000L, triggerRatio = 0.80f, releaseRatio = 0.50f, minFrames = 8)
        for (t in 0L..2000L step 200L) {
            assertFalse(detector.update(t, true))
        }
        assertFalse(detector.alarmActive)
    }

    @Test
    fun tooFewFrames_doesNotTriggerAlarm() {
        val detector = DrowsinessDetector(windowMs = 3000L, triggerRatio = 0.80f, releaseRatio = 0.50f, minFrames = 8)
        assertFalse(detector.update(0L, true))
        assertFalse(detector.update(1000L, true))
        assertFalse(detector.update(2000L, true))
        assertFalse(detector.update(2900L, true))
        assertFalse(detector.alarmActive)
    }

    @Test
    fun hysteresis_keepsAlarmActiveUntilBelowReleaseRatio() {
        val detector = DrowsinessDetector(windowMs = 1000L, triggerRatio = 0.80f, releaseRatio = 0.50f, minFrames = 5)
        // Fill window with 10 closed frames (0..1000 step 100 -> 11 frames)
        for (t in 0L..1000L step 100L) {
            detector.update(t, true)
        }
        assertTrue(detector.alarmActive)

        // Add 4 open frames -> still >= 50% closed, alarm must stay active
        for (t in 1100L..1400L step 100L) {
            assertTrue("Expected hysteresis to keep alarm active at t=$t", detector.update(t, false))
        }
        // Add more open frames until closed ratio drops below 0.50
        var active = true
        for (t in 1500L..2000L step 100L) {
            active = detector.update(t, false)
        }
        assertFalse(active)
        assertFalse(detector.alarmActive)
    }

    @Test
    fun slidingWindow_evictsExpiredSamples() {
        val detector = DrowsinessDetector(windowMs = 1000L, triggerRatio = 0.80f, releaseRatio = 0.50f, minFrames = 4)
        for (t in 0L..1000L step 200L) {
            detector.update(t, true)
        }
        assertTrue(detector.alarmActive)
        // Jump far ahead with open eyes: old closed samples expire immediately
        val active = detector.update(5000L, false)
        assertFalse(active)
        assertEquals(0.0f, detector.closedRatio, 0.001f)
    }

    @Test
    fun reset_clearsAllState() {
        val detector = DrowsinessDetector(windowMs = 1000L, triggerRatio = 0.80f, releaseRatio = 0.50f, minFrames = 4)
        for (t in 0L..1000L step 200L) {
            detector.update(t, true)
        }
        assertTrue(detector.alarmActive)

        detector.reset()
        assertFalse(detector.alarmActive)
        assertEquals(0.0f, detector.closedRatio, 0.001f)
    }

    @Test
    fun customParameters_behaveAccurately() {
        val detector = DrowsinessDetector(windowMs = 1000L, triggerRatio = 0.70f, releaseRatio = 0.30f, minFrames = 4)
        // 10 frames: 7 closed, 3 open -> 70% closed triggers alarm
        val closedSeq = listOf(true, true, true, false, true, true, false, true, false, true, true)
        var active = false
        closedSeq.forEachIndexed { idx, isClosed ->
            active = detector.update(idx * 100L, isClosed)
        }
        assertTrue(active)
        assertTrue(detector.closedRatio in 0f..1f)
    }

    @Test
    fun quantizedModelAsset_existsAndIsCompact() {
        val model = File("src/main/assets/modelo_ojos.tflite")
        assertTrue("modelo_ojos.tflite missing at ${model.absolutePath}", model.exists())
        val kb = model.length() / 1024.0
        assertTrue("Expected INT8 model < 50 KB, got $kb KB", kb in 10.0..50.0)
    }
}
