package com.kelvincb.cepillarte.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.kelvincb.cepillarte.brushing.Box as Region
import com.kelvincb.cepillarte.brushing.BrushingDetector
import com.kelvincb.cepillarte.brushing.BrushingSignal
import com.kelvincb.cepillarte.brushing.FaceSighting
import com.kelvincb.cepillarte.brushing.NO_SIGNAL
import com.kelvincb.cepillarte.brushing.foreheadRegion
import com.kelvincb.cepillarte.brushing.mouthRegion
import com.kelvincb.cepillarte.brushing.sampleGrid
import java.util.concurrent.Executors

/**
 * Cámara frontal en vivo. Cada cuadro se analiza en el teléfono con ML Kit y se descarta:
 * no se guarda ni se envía ninguna imagen.
 */
@Composable
fun BrushingCamera(onSignal: (BrushingSignal) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnSignal by rememberUpdatedState(onSignal)
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var signal by remember { mutableStateOf(NO_SIGNAL) }
    val detector = remember { BrushingDetector() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val faceDetector = remember {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.2f)
                .build(),
        )
    }

    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }

    DisposableEffect(Unit) {
        onDispose {
            faceDetector.close()
            executor.shutdown()
            currentOnSignal(NO_SIGNAL)
        }
    }

    fun report(next: BrushingSignal) {
        signal = next
        currentOnSignal(next)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Color.Black),
    ) {
        if (!granted) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Necesito la cámara para ver que te cepillas.", color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { permission.launch(Manifest.permission.CAMERA) }) { Text("Permitir cámara") }
            }
            return@Box
        }
        AndroidView(
            factory = { viewContext ->
                PreviewView(viewContext).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    val providerFuture = ProcessCameraProvider.getInstance(viewContext)
                    val mainExecutor = ContextCompat.getMainExecutor(viewContext)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also { it.surfaceProvider = surfaceProvider }
                        // RGBA ya girada a vertical: así la cara de ML Kit y los píxeles usan las mismas coordenadas.
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                            .setOutputImageRotationEnabled(true)
                            .build()
                        analysis.setAnalyzer(executor) { proxy ->
                            val bitmap = runCatching { proxy.toBitmap() }.getOrNull()
                            proxy.close()
                            if (bitmap == null) return@setAnalyzer
                            val width = bitmap.width
                            val height = bitmap.height
                            val pixels = IntArray(width * height)
                            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                            val task = faceDetector.process(InputImage.fromBitmap(bitmap, 0))
                            val faces = runCatching { com.google.android.gms.tasks.Tasks.await(task) }.getOrNull()
                            val now = SystemClock.elapsedRealtime()
                            val face = faces?.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                            val next = if (face == null) {
                                detector.onFrame(false, null, null, now)
                            } else {
                                val sighting = sightingOf(face)
                                detector.onFrame(
                                    true,
                                    sampleGrid(pixels, width, height, mouthRegion(sighting)),
                                    sampleGrid(pixels, width, height, foreheadRegion(sighting)),
                                    now,
                                )
                            }
                            mainExecutor.execute { report(next) }
                        }
                        val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        runCatching {
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                        }
                    }, mainExecutor)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        DetectionChip(signal, Modifier.align(Alignment.TopCenter).padding(14.dp))
        MotionMeter(signal, Modifier.align(Alignment.BottomCenter).padding(14.dp))
    }
}

private fun sightingOf(face: Face): FaceSighting {
    val box = face.boundingBox
    val mouth = listOf(FaceLandmark.MOUTH_BOTTOM, FaceLandmark.MOUTH_LEFT, FaceLandmark.MOUTH_RIGHT)
        .mapNotNull { face.getLandmark(it)?.position }
    return FaceSighting(
        face = Region(box.left.toFloat(), box.top.toFloat(), box.width().toFloat(), box.height().toFloat()),
        mouthX = mouth.takeIf { it.isNotEmpty() }?.map { it.x }?.average()?.toFloat(),
        mouthY = mouth.takeIf { it.isNotEmpty() }?.map { it.y }?.average()?.toFloat(),
    )
}

/** Lo que la app ve ahora mismo, en una frase y un color. */
@Composable
private fun DetectionChip(signal: BrushingSignal, modifier: Modifier) {
    val (color, text) = when {
        !signal.faceVisible -> Bad to "No veo tu cara"
        signal.brushing -> Good to "Te veo cepillándote"
        else -> Warn to "Cepíllate para que avance"
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xCC0B1220))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

/** Barra de movimiento: sube cuando la app nota el cepillado. */
@Composable
private fun MotionMeter(signal: BrushingSignal, modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0x66FFFFFF)),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(signal.level.coerceIn(0.03f, 1f))
                .clip(RoundedCornerShape(50))
                .background(if (signal.brushing) Good else Warn),
        )
    }
}
