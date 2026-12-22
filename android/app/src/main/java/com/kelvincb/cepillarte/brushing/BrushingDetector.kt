package com.kelvincb.cepillarte.brushing

import kotlin.math.abs

/** Rectángulo en píxeles de la imagen (ya girada a vertical). */
data class Box(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

/** Lo que ve la cámara en un cuadro: la cara y, si hay, el centro de la boca. */
data class FaceSighting(val face: Box, val mouthX: Float?, val mouthY: Float?)

data class BrushingSignal(
    /** Hay una cara frente a la cámara. */
    val faceVisible: Boolean,
    /** Veredicto suavizado: te está viendo cepillarte. */
    val brushing: Boolean,
    /** 0..1, cuánto movimiento hay en la boca comparado con el resto de la cara. Para la barra de la pantalla. */
    val level: Float,
)

val NO_SIGNAL = BrushingSignal(faceVisible = false, brushing = false, level = 0f)

/** Zona de la boca: ancha y baja, para que entren el cepillo, la mano y la mandíbula. */
fun mouthRegion(sighting: FaceSighting): Box {
    val f = sighting.face
    val cx = sighting.mouthX ?: (f.left + f.width / 2)
    val cy = sighting.mouthY ?: (f.top + f.height * 0.78f)
    val w = f.width * 1.3f
    val h = f.height * 0.55f
    return Box(cx - w / 2, cy - h * 0.4f, w, h)
}

/** Zona de la frente: sirve de control, porque si se mueve igual es el teléfono o la cabeza, no el cepillo. */
fun foreheadRegion(sighting: FaceSighting): Box {
    val f = sighting.face
    return Box(f.left + f.width * 0.2f, f.top, f.width * 0.6f, f.height * 0.25f)
}

/**
 * Reduce una zona de la imagen a una cuadrícula pequeña de brillos (0..255), para comparar cuadros.
 * [pixels] son ARGB, fila por fila, de una imagen de [imageWidth] x [imageHeight].
 */
fun sampleGrid(pixels: IntArray, imageWidth: Int, imageHeight: Int, region: Box, cols: Int = 16, rows: Int = 12): FloatArray? {
    val left = region.left.coerceIn(0f, imageWidth - 1f)
    val top = region.top.coerceIn(0f, imageHeight - 1f)
    val right = region.right.coerceIn(0f, imageWidth.toFloat())
    val bottom = region.bottom.coerceIn(0f, imageHeight.toFloat())
    if (right - left < cols || bottom - top < rows) return null
    val cellW = (right - left) / cols
    val cellH = (bottom - top) / rows
    val grid = FloatArray(cols * rows)
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            var sum = 0f
            // Cuatro muestras por celda bastan y son rápidas.
            for (sy in 0..1) for (sx in 0..1) {
                val x = (left + cellW * (c + 0.25f + sx * 0.5f)).toInt().coerceIn(0, imageWidth - 1)
                val y = (top + cellH * (r + 0.25f + sy * 0.5f)).toInt().coerceIn(0, imageHeight - 1)
                val p = pixels[y * imageWidth + x]
                sum += 0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)
            }
            grid[r * cols + c] = sum / 4f
        }
    }
    return grid
}

private fun meanDifference(a: FloatArray?, b: FloatArray?): Float? {
    if (a == null || b == null || a.size != b.size) return null
    var total = 0f
    for (i in a.indices) total += abs(a[i] - b[i])
    return total / a.size
}

/**
 * Decide si te estás cepillando frente a la cámara frontal.
 *
 * Busca tu cara y mide cuánto cambia la zona de la boca de un cuadro al siguiente, siguiendo
 * a la cara. Cepillarse mueve sin parar el cepillo, la mano y la mandíbula, mientras la frente
 * casi no cambia. Si la frente cambia igual, es el teléfono o la cabeza moviéndose, y no cuenta.
 * No hace falta que se vean los hombros ni la muñeca, solo la cara.
 */
class BrushingDetector(
    /** Cambio medio mínimo en la boca (brillo 0..255) para contar un cuadro como cepillado. */
    private val minMouthMotion: Float = 5f,
    /** Cuánto más debe moverse la boca que la frente. */
    private val minExtraMotion: Float = 3f,
    private val windowMs: Long = 1_500L,
    private val startShare: Float = 0.45f,
    private val keepShare: Float = 0.25f,
) {
    private data class Verdict(val atMs: Long, val active: Boolean)

    private var lastMouth: FloatArray? = null
    private var lastForehead: FloatArray? = null
    private val verdicts = ArrayDeque<Verdict>()
    private var brushing = false
    private var level = 0f

    fun reset() {
        lastMouth = null
        lastForehead = null
        verdicts.clear()
        brushing = false
        level = 0f
    }

    /** Un cuadro. Sin cara, [mouthGrid] y [foreheadGrid] van nulos. */
    fun onFrame(faceVisible: Boolean, mouthGrid: FloatArray?, foreheadGrid: FloatArray?, nowMs: Long): BrushingSignal {
        var active = false
        if (faceVisible) {
            val mouth = meanDifference(lastMouth, mouthGrid)
            val forehead = meanDifference(lastForehead, foreheadGrid) ?: 0f
            if (mouth != null) {
                val extra = mouth - forehead
                active = mouth >= minMouthMotion && extra >= minExtraMotion
                level = level * 0.6f + (extra / 20f).coerceIn(0f, 1f) * 0.4f
            }
            lastMouth = mouthGrid
            lastForehead = foreheadGrid
        } else {
            lastMouth = null
            lastForehead = null
            level *= 0.6f
        }
        verdicts.addLast(Verdict(nowMs, active))
        while (verdicts.isNotEmpty() && nowMs - verdicts.first().atMs > windowMs) verdicts.removeFirst()
        val share = verdicts.count { it.active }.toFloat() / verdicts.size
        // Cuesta un poco más empezar que seguir, para que no parpadee entre cuadros.
        brushing = when {
            verdicts.size < MIN_FRAMES -> false
            brushing -> share >= keepShare
            else -> share >= startShare
        }
        return BrushingSignal(faceVisible = faceVisible, brushing = brushing, level = level)
    }

    private companion object {
        const val MIN_FRAMES = 4
    }
}
