package com.kelvincb.cepillarte.brushing

import com.kelvincb.cepillarte.brushing.Landmark
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrushingDetectorTest {
    private fun point(x: Float, y: Float) = Landmark(x, y, 0.9f)

    /** Face at the top centre of a 480x640 frame, shoulders 200 px apart. */
    private fun frame(hand: Landmark?) = BrushingFrame(
        nose = point(240f, 200f),
        mouthLeft = point(225f, 240f),
        mouthRight = point(255f, 240f),
        leftShoulder = point(140f, 330f),
        rightShoulder = point(340f, 330f),
        handPoints = listOfNotNull(hand),
    )

    private fun run(detector: BrushingDetector, seconds: Int, hand: (Int) -> Landmark?): BrushingSignal {
        var last = BrushingSignal(false, false, false, false)
        // 15 frames per second.
        for (i in 0 until seconds * 15) last = detector.onFrame(frame(hand(i)), i * 66L)
        return last
    }

    @Test
    fun handScrubbingAtTheMouthCountsAsBrushing() {
        val signal = run(BrushingDetector(), seconds = 3) { i -> point(if (i % 2 == 0) 230f else 260f, 245f) }
        assertTrue(signal.faceVisible)
        assertTrue(signal.handAtMouth)
        assertTrue(signal.brushing)
    }

    @Test
    fun stillHandAtTheMouthIsNotBrushing() {
        val signal = run(BrushingDetector(), seconds = 3) { point(245f, 245f) }
        assertTrue(signal.handAtMouth)
        assertFalse(signal.brushing)
    }

    @Test
    fun handMovingFarFromTheMouthIsNotBrushing() {
        val signal = run(BrushingDetector(), seconds = 3) { i -> point(if (i % 2 == 0) 100f else 140f, 560f) }
        assertTrue(signal.faceVisible)
        assertFalse(signal.handAtMouth)
        assertFalse(signal.brushing)
    }

    @Test
    fun noPersonIsNotBrushing() {
        val detector = BrushingDetector()
        var signal = BrushingSignal(true, true, true, true)
        for (i in 0 until 30) signal = detector.onFrame(null, i * 66L)
        assertFalse(signal.faceVisible)
        assertFalse(signal.brushing)
    }

    @Test
    fun brushingStopsBeingSeenSoonAfterTheHandLeaves() {
        val detector = BrushingDetector()
        run(detector, seconds = 3) { i -> point(if (i % 2 == 0) 230f else 260f, 245f) }
        var signal = BrushingSignal(false, false, false, true)
        for (i in 45 until 45 + 30) signal = detector.onFrame(frame(null), i * 66L)
        assertFalse(signal.brushing)
    }
}
