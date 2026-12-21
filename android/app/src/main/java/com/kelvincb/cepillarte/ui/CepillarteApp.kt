package com.kelvincb.cepillarte.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kelvincb.cepillarte.alarm.AlarmStore
import com.kelvincb.cepillarte.alarm.Alarms
import com.kelvincb.cepillarte.audio.Sounds
import com.kelvincb.cepillarte.brushing.BrushingSignal
import com.kelvincb.cepillarte.routine.Phase
import com.kelvincb.cepillarte.routine.Routine
import kotlin.random.Random
import kotlinx.coroutines.delay

/** La alarma de la app suena tras este tiempo sin verte la cara, o sin verte cepillarte en una tanda. */
private const val ALARM_GRACE_MS = 3_000L
private const val TICK_MS = 100L

@Composable
fun CepillarteApp() {
    var showSettings by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1E1B4B), Night, Color(0xFF020617)))),
    ) {
        if (showSettings) {
            AlarmSettingsScreen(onBack = { showSettings = false })
        } else {
            RoutineScreen(onOpenSettings = { showSettings = true })
        }
    }
}

@Composable
private fun RoutineScreen(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val store = remember { AlarmStore(context) }
    val sounds = remember { Sounds(context) }
    val routine = remember { Routine() }
    var state by remember { mutableStateOf(routine.state) }
    var running by remember { mutableStateOf(false) }
    var musicOn by remember { mutableStateOf(true) }
    var due by remember { mutableStateOf(store.isDue()) }
    var cameraWanted by remember { mutableStateOf(false) }
    var signal by remember { mutableStateOf(NO_SIGNAL) }
    var lastFaceAt by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var lastBrushingAt by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var turnedOffAlarm by remember { mutableStateOf(false) }

    // Con un turno pendiente, la cámara es obligatoria y la rutina no se puede saltar.
    val cameraOn = cameraWanted || due
    val cameraOnNow by rememberUpdatedState(cameraOn)

    DisposableEffect(Unit) { onDispose { sounds.releaseAll() } }

    // Al volver a la app se revisa si hay un turno pendiente. Al salir se pausa todo.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { due = store.isDue() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        running = false
        sounds.stopAlarm()
        sounds.stopMusic()
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            due = store.isDue()
        }
    }

    // El reloj de la rutina. Con la cámara, las tandas de cepillado solo avanzan si te ve cepillándote.
    LaunchedEffect(running) {
        var last = SystemClock.elapsedRealtime()
        while (running) {
            delay(TICK_MS)
            val now = SystemClock.elapsedRealtime()
            val before = state
            state = routine.advance(now - last, brushingSeen = !cameraOnNow || signal.brushing)
            last = now
            if (state.phase != before.phase) lastBrushingAt = now
            if (state.completed) {
                running = false
                sounds.stopMusic()
                sounds.stopAlarm()
                sounds.completion()
                if (due) {
                    Alarms.completed(context)
                    due = false
                    turnedOffAlarm = true
                }
            } else if (state.steps != before.steps) {
                sounds.beep()
            }
        }
    }

    // La alarma dentro de la app.
    LaunchedEffect(cameraOn, running, due, state.completed) {
        while (cameraOn && !state.completed) {
            val now = SystemClock.elapsedRealtime()
            if (!state.phase.brushing) lastBrushingAt = now
            val pendingNotStarted = due && !running
            val noFace = running && now - lastFaceAt > ALARM_GRACE_MS
            val stopped = running && state.phase.brushing && now - lastBrushingAt > ALARM_GRACE_MS
            if (pendingNotStarted || noFace || stopped) sounds.startAlarm() else sounds.stopAlarm()
            delay(300)
        }
        sounds.stopAlarm()
    }

    LaunchedEffect(running, musicOn, state.completed) {
        if (running && musicOn && !state.completed) sounds.startMusic() else sounds.stopMusic()
    }

    fun onSignal(next: BrushingSignal) {
        val now = SystemClock.elapsedRealtime()
        signal = next
        if (next.faceVisible) lastFaceAt = now
        if (next.brushing) lastBrushingAt = now
    }

    fun reset() {
        running = false
        routine.reset()
        state = routine.state
        turnedOffAlarm = false
    }

    if (state.completed) {
        CompletedScreen(turnedOffAlarm = turnedOffAlarm, onNewSession = ::reset)
        return
    }

    val accent = state.phase.accent()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Cepillarte", color = Purple.copy(alpha = 0.9f), fontWeight = FontWeight.Bold)
                Text("Tu rutina comienza aquí", fontSize = 26.sp, fontWeight = FontWeight.Black)
            }
            IconButton(onClick = { musicOn = !musicOn }) {
                Icon(if (musicOn) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff, contentDescription = if (musicOn) "Pausar música" else "Activar música")
            }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Alarm, contentDescription = "Alarma diaria") }
        }

        if (due) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Danger.copy(alpha = 0.18f))
                    .padding(14.dp),
            ) {
                Text("Cepillado pendiente", fontWeight = FontWeight.Black)
                Text("La alarma sigue hasta que completes la rutina frente a la cámara.", color = Color(0xFFFECACA))
            }
        }

        if (cameraOn) BrushingCamera(onSignal = ::onSignal)

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(NightCard.copy(alpha = 0.8f))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(state.phase.label(), color = accent, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            TimerRing(progress = state.progress, color = accent, seconds = state.remainingSeconds)
            Spacer(Modifier.height(12.dp))
            val paused = cameraOn && running && state.phase.brushing && !signal.brushing
            Text(
                if (paused) "Pausado: la cámara no te ve cepillándote." else state.phase.message(),
                color = if (paused) Color(0xFFFDBA74) else Muted,
                textAlign = TextAlign.Center,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusBox("Fase", state.phase.label(), Modifier.weight(1f))
            StatusBox("Progreso", if (state.rounds == 1) "Fase única" else "${state.round} / ${state.rounds}", Modifier.weight(1f))
        }
        LinearProgressIndicator(
            progress = { state.progress },
            color = accent,
            trackColor = Color.White.copy(alpha = 0.13f),
            strokeCap = StrokeCap.Round,
            modifier = Modifier.fillMaxWidth().height(10.dp),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { running = !running },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier.weight(1f).height(54.dp),
            ) {
                Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (running) "Pausar" else "Iniciar rutina", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = ::reset, modifier = Modifier.weight(1f).height(54.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Reiniciar")
            }
        }
        OutlinedButton(
            onClick = { cameraWanted = !cameraWanted },
            enabled = !due,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    due -> "Cámara obligatoria"
                    cameraOn -> "Apagar cámara"
                    else -> "Usar cámara"
                },
            )
        }
    }
}

@Composable
private fun TimerRing(progress: Float, color: Color, seconds: Int) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(200.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(Color.White.copy(alpha = 0.13f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(color, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("%02d:%02d".format(seconds / 60, seconds % 60), fontSize = 44.sp, fontWeight = FontWeight.Black)
            Text("restante", color = Muted)
        }
    }
}

@Composable
private fun StatusBox(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(12.dp),
    ) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(value, fontWeight = FontWeight.Bold)
    }
}

private val CONFETTI_COLORS = listOf(Color(0xFFFF6B6B), Color(0xFF4ECDC4), Color(0xFF60A5FA), Color(0xFFF59E0B), Color(0xFFA78BFA))

private class ConfettiPiece(val x: Float, val delayMs: Long, val durationMs: Long, val color: Color, val drift: Float)

@Composable
private fun CompletedScreen(turnedOffAlarm: Boolean, onNewSession: () -> Unit) {
    val pieces = remember {
        List(80) {
            ConfettiPiece(
                x = Random.nextFloat(),
                delayMs = Random.nextLong(0, 500),
                durationMs = Random.nextLong(2_000, 4_500),
                color = CONFETTI_COLORS.random(),
                drift = Random.nextFloat() * 0.1f - 0.05f,
            )
        }
    }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (elapsed < 5_000) elapsed = withFrameMillis { it } - start
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            pieces.forEach { piece ->
                val t = ((elapsed - piece.delayMs).toFloat() / piece.durationMs).coerceIn(0f, 1f)
                if (t <= 0f || t >= 1f) return@forEach
                val x = (piece.x + piece.drift * t) * size.width
                val y = -20f + t * (size.height + 40f)
                drawRect(piece.color, topLeft = Offset(x, y), size = Size(16f, 16f))
            }
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("🏆", fontSize = 54.sp)
            Text("Rutina finalizada", color = Phase.COMPLETED.accent(), fontWeight = FontWeight.Bold)
            Text("¡Lo lograste!", fontSize = 40.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(8.dp))
            Text(Phase.COMPLETED.message(), color = Muted, textAlign = TextAlign.Center)
            if (turnedOffAlarm) {
                Spacer(Modifier.height(8.dp))
                Text("Alarma apagada hasta el próximo turno.", color = Color.White, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onNewSession,
                colors = ButtonDefaults.buttonColors(containerColor = Phase.COMPLETED.accent()),
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Night)
                Spacer(Modifier.width(6.dp))
                Text("Nueva sesión", color = Night, fontWeight = FontWeight.Bold)
            }
        }
    }
}
