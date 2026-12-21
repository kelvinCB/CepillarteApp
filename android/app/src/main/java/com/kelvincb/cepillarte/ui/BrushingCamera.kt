package com.kelvincb.cepillarte.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.kelvincb.cepillarte.brushing.BrushingDetector
import com.kelvincb.cepillarte.brushing.BrushingFrame
import com.kelvincb.cepillarte.brushing.BrushingSignal
import com.kelvincb.cepillarte.brushing.Landmark
import java.util.concurrent.Executors

val NO_SIGNAL = BrushingSignal(faceVisible = false, handAtMouth = false, moving = false, brushing = false)

/**
 * Cámara frontal en vivo. Cada cuadro se analiza en el teléfono con ML Kit y se descarta:
 * no se guarda ni se envía ninguna imagen.
 */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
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
    val poseDetector = remember {
        PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build())
    }

    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }

    DisposableEffect(Unit) {
        onDispose {
            poseDetector.close()
            executor.shutdown()
            currentOnSignal(NO_SIGNAL)
        }
    }

    fun onPose(pose: Pose?, width: Int, height: Int) {
        signal = detector.onFrame(pose?.let { toFrame(it) }, SystemClock.elapsedRealtime())
        currentOnSignal(signal)
    }

    val borderColor = when {
        signal.brushing -> Color(0xFF4ADE80)
        else -> Color(0xFFFB923C)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(320.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(2.dp, borderColor, RoundedCornerShape(22.dp))
            .background(Color.Black),
    ) {
        if (!granted) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Necesito la cámara para ver que te cepillas.", textAlign = TextAlign.Center)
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
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(executor) { proxy ->
                            val media = proxy.image
                            if (media == null) {
                                proxy.close()
                                return@setAnalyzer
                            }
                            val rotation = proxy.imageInfo.rotationDegrees
                            val sideways = rotation == 90 || rotation == 270
                            val width = if (sideways) proxy.height else proxy.width
                            val height = if (sideways) proxy.width else proxy.height
                            poseDetector.process(InputImage.fromMediaImage(media, rotation))
                                .addOnSuccessListener(mainExecutor) { onPose(it, width, height) }
                                .addOnFailureListener(mainExecutor) { onPose(null, width, height) }
                                .addOnCompleteListener { proxy.close() }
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
        Text(
            text = guidance(signal),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xAA000000))
                .padding(10.dp),
        )
    }
}

private fun guidance(signal: BrushingSignal): String = when {
    !signal.faceVisible -> "Muéstrame tu cara y tus hombros"
    !signal.handAtMouth -> "Lleva el cepillo a la boca"
    !signal.brushing -> "¡Muévelo! Sigue cepillando"
    else -> "Así, sigue cepillando"
}

/** Toma de la pose los puntos de la cara, los hombros y las manos. */
private fun toFrame(pose: Pose): BrushingFrame {
    fun point(type: Int): Landmark? = pose.getPoseLandmark(type)?.let {
        Landmark(it.position.x, it.position.y, it.inFrameLikelihood)
    }
    return BrushingFrame(
        nose = point(PoseLandmark.NOSE),
        mouthLeft = point(PoseLandmark.LEFT_MOUTH),
        mouthRight = point(PoseLandmark.RIGHT_MOUTH),
        leftShoulder = point(PoseLandmark.LEFT_SHOULDER),
        rightShoulder = point(PoseLandmark.RIGHT_SHOULDER),
        handPoints = listOf(
            PoseLandmark.LEFT_WRIST, PoseLandmark.RIGHT_WRIST,
            PoseLandmark.LEFT_INDEX, PoseLandmark.RIGHT_INDEX,
            PoseLandmark.LEFT_THUMB, PoseLandmark.RIGHT_THUMB,
        ).mapNotNull(::point),
    )
}
