package com.kelvincb.cepillarte.brushing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrushingDetectorTest {
    private val still = FloatArray(16 * 12) { 100f }
    private fun noisy(i: Int, amount: Float) = FloatArray(16 * 12) { 100f + if ((it + i) % 2 == 0) amount else -amount }

    /** 10 cuadros por segundo durante [seconds]. */
    private fun run(
        detector: BrushingDetector,
        seconds: Int,
        face: Boolean = true,
        mouth: (Int) -> FloatArray,
        forehead: (Int) -> FloatArray = { still },
    ): BrushingSignal {
        var last = NO_SIGNAL
        for (i in 0 until seconds * 10) last = detector.onFrame(face, mouth(i), forehead(i), i * 100L)
        return last
    }

    @Test
    fun movimientoEnLaBocaConLaFrenteQuietaEsCepillado() {
        val signal = run(BrushingDetector(), 3, mouth = { noisy(it, 12f) })
        assertTrue(signal.faceVisible)
        assertTrue(signal.brushing)
        assertTrue(signal.level > 0.3f)
    }

    @Test
    fun caraQuietaNoEsCepillado() {
        val signal = run(BrushingDetector(), 3, mouth = { still })
        assertTrue(signal.faceVisible)
        assertFalse(signal.brushing)
    }

    @Test
    fun siTodaLaCaraSeMueveEsElTelefonoYNoCuenta() {
        val signal = run(BrushingDetector(), 3, mouth = { noisy(it, 12f) }, forehead = { noisy(it, 12f) })
        assertFalse(signal.brushing)
    }

    @Test
    fun sinCaraNoHayCepillado() {
        val signal = run(BrushingDetector(), 3, face = false, mouth = { noisy(it, 12f) })
        assertFalse(signal.faceVisible)
        assertFalse(signal.brushing)
    }

    @Test
    fun dejaDeContarPocoDespuesDeParar() {
        val detector = BrushingDetector()
        run(detector, 3, mouth = { noisy(it, 12f) })
        var signal = NO_SIGNAL
        for (i in 30 until 50) signal = detector.onFrame(true, still, still, i * 100L)
        assertFalse(signal.brushing)
    }

    @Test
    fun unaPausaCortaNoCortaElCepillado() {
        val detector = BrushingDetector()
        run(detector, 3, mouth = { noisy(it, 12f) })
        var signal = NO_SIGNAL
        // Tres cuadros quietos (0,3 s) en medio del cepillado.
        for (i in 30 until 33) signal = detector.onFrame(true, still, still, i * 100L)
        assertTrue(signal.brushing)
    }

    @Test
    fun laZonaDeLaBocaSigueALaCara() {
        val sighting = FaceSighting(Box(100f, 100f, 200f, 240f), mouthX = 200f, mouthY = 280f)
        val mouth = mouthRegion(sighting)
        assertEquals(200f, mouth.left + mouth.width / 2, 0.01f)
        assertTrue(mouth.top < 280f && mouth.bottom > 280f)
        val forehead = foreheadRegion(sighting)
        assertTrue(forehead.bottom <= mouth.top)
    }

    @Test
    fun laCuadriculaLeeElBrillo() {
        val w = 64
        val h = 48
        val white = IntArray(w * h) { 0xFFFFFFFF.toInt() }
        val grid = sampleGrid(white, w, h, Box(0f, 0f, 64f, 48f))
        assertNotNull(grid)
        assertEquals(255f, grid!![0], 1f)
        assertNull(sampleGrid(white, w, h, Box(0f, 0f, 4f, 4f)))
    }
}
