package com.kelvincb.cepillarte.brushing

import kotlin.math.hypot

/** Un punto del cuerpo en píxeles de la imagen, con la confianza del detector (0..1). */
data class Landmark(val x: Float, val y: Float, val confidence: Float)

/**
 * The body points the brushing check needs from one camera frame, in upright image coordinates.
 * Any point may be missing when the detector does not see it.
 */
data class BrushingFrame(
    val nose: Landmark?,
    val mouthLeft: Landmark?,
    val mouthRight: Landmark?,
    val leftShoulder: Landmark?,
    val rightShoulder: Landmark?,
    /** Wrist, index and thumb points of both hands. */
    val handPoints: List<Landmark>,
)

data class BrushingSignal(
    /** Face and shoulders are in the picture. */
    val faceVisible: Boolean,
    /** A hand is held at the mouth. */
    val handAtMouth: Boolean,
    /** That hand keeps moving back and forth, the way it does while brushing. */
    val moving: Boolean,
    /** Smoothed verdict: brushing over the last moment, not just in this frame. */
    val brushing: Boolean,
)

/**
 * Decides, frame by frame, whether the person in front of the front camera is brushing their teeth.
 *
 * It cannot see the toothbrush itself. It looks for what brushing does to the body: one hand held
 * at the mouth that keeps making small back-and-forth movements. All distances are divided by the
 * shoulder width, so it works at any distance from the phone, and the hand is measured relative to
 * the mouth, so moving the head or the phone does not count as brushing.
 */
class BrushingDetector(
    private val minConfidence: Float = 0.5f,
    /** How close to the mouth the hand must be, in shoulder widths. */
    private val nearMouth: Float = 0.6f,
    /** How far the hand must travel within [motionWindowMs], in shoulder widths. */
    private val minTravel: Float = 0.25f,
    private val motionWindowMs: Long = 1_200L,
    private val verdictWindowMs: Long = 1_000L,
    /** Share of frames in [verdictWindowMs] that must look like brushing. */
    private val verdictShare: Float = 0.6f,
) {
    private data class HandSample(val atMs: Long, val x: Float, val y: Float)
    private data class FrameVerdict(val atMs: Long, val brushing: Boolean)

    private val handTrail = ArrayDeque<HandSample>()
    private val verdicts = ArrayDeque<FrameVerdict>()

    fun reset() {
        handTrail.clear()
        verdicts.clear()
    }

    fun onFrame(frame: BrushingFrame?, nowMs: Long): BrushingSignal {
        val signal = evaluate(frame, nowMs)
        verdicts.addLast(FrameVerdict(nowMs, signal.handAtMouth && signal.moving))
        while (verdicts.isNotEmpty() && nowMs - verdicts.first().atMs > verdictWindowMs) verdicts.removeFirst()
        val share = verdicts.count { it.brushing }.toFloat() / verdicts.size
        // Needs a few frames before it can say yes, so one lucky frame is never enough.
        val brushing = verdicts.size >= MIN_FRAMES_FOR_VERDICT && share >= verdictShare
        return signal.copy(brushing = brushing)
    }

    private fun evaluate(frame: BrushingFrame?, nowMs: Long): BrushingSignal {
        val none = BrushingSignal(faceVisible = false, handAtMouth = false, moving = false, brushing = false)
        if (frame == null) {
            handTrail.clear()
            return none
        }
        val left = frame.leftShoulder?.takeIf { it.confidence >= minConfidence }
        val right = frame.rightShoulder?.takeIf { it.confidence >= minConfidence }
        val mouthPoints = listOfNotNull(frame.mouthLeft, frame.mouthRight).filter { it.confidence >= minConfidence }
        val nose = frame.nose?.takeIf { it.confidence >= minConfidence }
        if (left == null || right == null || mouthPoints.isEmpty() || nose == null) {
            handTrail.clear()
            return none
        }
        val scale = hypot(right.x - left.x, right.y - left.y)
        if (scale < MIN_SHOULDER_WIDTH_PX) {
            handTrail.clear()
            return none
        }
        val mouthX = mouthPoints.map { it.x }.average().toFloat()
        val mouthY = mouthPoints.map { it.y }.average().toFloat()

        val closest = frame.handPoints
            .filter { it.confidence >= minConfidence }
            .minByOrNull { hypot(it.x - mouthX, it.y - mouthY) }
        val distance = closest?.let { hypot(it.x - mouthX, it.y - mouthY) / scale }
        if (closest == null || distance == null || distance > nearMouth) {
            handTrail.clear()
            return BrushingSignal(faceVisible = true, handAtMouth = false, moving = false, brushing = false)
        }

        // Track the hand relative to the mouth, in shoulder widths.
        handTrail.addLast(HandSample(nowMs, (closest.x - mouthX) / scale, (closest.y - mouthY) / scale))
        while (handTrail.isNotEmpty() && nowMs - handTrail.first().atMs > motionWindowMs) handTrail.removeFirst()
        var travel = 0f
        handTrail.zipWithNext { a, b -> travel += hypot(b.x - a.x, b.y - a.y) }
        val moving = handTrail.size >= MIN_FRAMES_FOR_VERDICT && travel >= minTravel
        return BrushingSignal(faceVisible = true, handAtMouth = true, moving = moving, brushing = false)
    }

    private companion object {
        const val MIN_FRAMES_FOR_VERDICT = 4
        const val MIN_SHOULDER_WIDTH_PX = 20f
    }
}
