package com.kelvincb.cepillarte.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kelvincb.cepillarte.alarm.AlarmStore
import com.kelvincb.cepillarte.alarm.Alarms
import com.kelvincb.cepillarte.alarm.formatMinute
import com.kelvincb.cepillarte.alarm.nextSlotEpochMs
import com.kelvincb.cepillarte.audio.Sounds
import com.kelvincb.cepillarte.brushing.NO_SIGNAL
import com.kelvincb.cepillarte.routine.Phase
import com.kelvincb.cepillarte.routine.Routine
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.delay

/** Con un cepillado pendiente, una pausa larga vuelve a hacer sonar la alarma. */
private const val PAUSE_GRACE_MS = 3 * 60_000L
private const val TICK_MS = 100L

private enum class Screen { HOME, ROUTINE, DONE, SETTINGS }

@Composable
fun CepillarteApp() {
    val context = LocalContext.current
    val store = remember { AlarmStore(context) }
    val sounds = remember { Sounds(context) }
    var screen by remember { mutableStateOf(Screen.HOME) }
    var due by remember { mutableStateOf(store.isDue()) }
    var useCamera by remember { mutableStateOf(true) }
    var musicOn by remember { mutableStateOf(true) }
    var turnedOffAlarm by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { sounds.releaseAll() } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { due = store.isDue() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { sounds.stopAlarm() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            due = store.isDue()
        }
    }

    // La alarma fuerte suena en la pantalla de inicio mientras haya un cepillado pendiente.
    LaunchedEffect(due, screen) {
        if (due && screen == Screen.HOME) sounds.startAlarm() else sounds.stopAlarm()
    }

    when (screen) {
        Screen.HOME -> HomeScreen(
            due = due,
            useCamera = useCamera || due,
            onUseCamera = { useCamera = it },
            onStart = { screen = Screen.ROUTINE },
            onSettings = { screen = Screen.SETTINGS },
        )
        Screen.ROUTINE -> RoutineScreen(
            sounds = sounds,
            due = due,
            cameraOn = useCamera || due,
            musicOn = musicOn,
            onMusic = { musicOn = it },
            onFinished = {
                if (due) {
                    Alarms.completed(context)
                    due = false
                    turnedOffAlarm = true
                } else {
                    turnedOffAlarm = false
                }
                screen = Screen.DONE
            },
            onLeave = { screen = Screen.HOME },
        )
        Screen.DONE -> DoneScreen(turnedOffAlarm = turnedOffAlarm, onBack = { screen = Screen.HOME })
        Screen.SETTINGS -> AlarmSettingsScreen(onBack = {
            due = store.isDue()
            screen = Screen.HOME
        })
    }
}

@Composable
private fun HomeScreen(
    due: Boolean,
    useCamera: Boolean,
    onUseCamera: (Boolean) -> Unit,
    onStart: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val config = remember(due) { AlarmStore(context).config() }
    val next = remember(due, config) {
        if (!config.enabled) null else nextSlotEpochMs(System.currentTimeMillis(), ZoneId.systemDefault(), config.slots)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Cepillarte", fontSize = 34.sp, fontWeight = FontWeight.Black)
                Text("Tu rutina de cepillado guiada", color = TextSoft, fontSize = 16.sp)
            }
            IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Alarmas", tint = TextMain) }
        }

        if (due) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Bad.copy(alpha = 0.22f))
                    .padding(20.dp),
            ) {
                Text("⏰ Te toca cepillarte", fontSize = 22.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(6.dp))
                Text("La alarma se apaga cuando terminas la rutina frente a la cámara.", color = TextMain, fontSize = 16.sp)
            }
        } else {
            InfoCard(
                icon = Icons.Rounded.Alarm,
                title = if (next == null) "Alarmas apagadas" else "Próxima alarma",
                value = next?.let { formatEpoch(it) } ?: "Actívalas en Ajustes",
                onClick = onSettings,
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Card)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Cómo funciona", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Step("1", "Apoya el teléfono frente a ti, con tu cara en la cámara.")
            Step("2", "Cepíllate. La música suena solo mientras te veo cepillándote.")
            Step("3", "Si paras, la música para y el tiempo espera.")
            Step("4", "Al terminar, la alarma se apaga hasta la próxima.")
        }

        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Card)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Usar la cámara", fontWeight = FontWeight.Bold)
                Text(if (due) "Obligatoria con una alarma pendiente" else "Para que solo avance si te cepillas", color = TextSoft, fontSize = 14.sp)
            }
            Switch(checked = useCamera, enabled = !due, onCheckedChange = onUseCamera)
        }

        Button(
            onClick = onStart,
            colors = ButtonDefaults.buttonColors(containerColor = if (due) Bad else Brand, contentColor = Color.White),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (due) "Empezar ahora" else "Empezar rutina", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Step(number: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Brand), contentAlignment = Alignment.Center) {
            Text(number, color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Text(text, color = TextMain, fontSize = 16.sp)
    }
}

@Composable
private fun InfoCard(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Card)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Brand.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Brand)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextSoft, fontSize = 14.sp)
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(onClick = onClick) { Text("Cambiar", color = TextMain) }
    }
}

private fun formatEpoch(epochMs: Long): String {
    val time = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    val today = java.time.LocalDate.now(ZoneId.systemDefault())
    val day = if (time.toLocalDate() == today) "Hoy" else "Mañana"
    return "$day, ${formatMinute(time.hour * 60 + time.minute)}"
}

@Composable
private fun RoutineScreen(
    sounds: Sounds,
    due: Boolean,
    cameraOn: Boolean,
    musicOn: Boolean,
    onMusic: (Boolean) -> Unit,
    onFinished: () -> Unit,
    onLeave: () -> Unit,
) {
    val routine = remember { Routine() }
    var state by remember { mutableStateOf(routine.state) }
    var running by remember { mutableStateOf(true) }
    var signal by remember { mutableStateOf(NO_SIGNAL) }
    var brushedMs by remember { mutableLongStateOf(0L) }
    var pausedAt by remember { mutableLongStateOf(0L) }
    val signalNow by rememberUpdatedState(signal)

    fun leave() {
        sounds.stopMusic()
        sounds.stopAlarm()
        onLeave()
    }

    // Atrás pausa. Con un cepillado pendiente no se puede salir sin terminar.
    BackHandler {
        if (due) running = false else leave()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        running = false
        sounds.stopMusic()
        sounds.stopAlarm()
    }
    DisposableEffect(Unit) {
        onDispose {
            sounds.stopMusic()
            sounds.stopAlarm()
        }
    }

    // El reloj. Con la cámara, solo corre en las tandas de cepillado si te ve cepillándote.
    LaunchedEffect(running) {
        if (!running) pausedAt = SystemClock.elapsedRealtime()
        var last = SystemClock.elapsedRealtime()
        while (running) {
            delay(TICK_MS)
            val now = SystemClock.elapsedRealtime()
            val seen = !cameraOn || signalNow.brushing
            val before = state
            state = routine.advance(now - last, brushingSeen = seen)
            if (before.phase.brushing && seen) brushedMs += now - last
            last = now
            if (state.completed) {
                running = false
                sounds.stopMusic()
                sounds.stopAlarm()
                sounds.completion()
                onFinished()
            } else if (state.steps != before.steps) {
                sounds.beep()
            }
        }
    }

    // La música es la señal de que te está viendo: suena solo mientras te ve cepillándote.
    val musicShouldPlay = running && musicOn && !state.completed && (!cameraOn || signal.brushing)
    LaunchedEffect(musicShouldPlay) { if (musicShouldPlay) sounds.startMusic() else sounds.stopMusic() }

    // Con un cepillado pendiente, una pausa de más de 3 minutos vuelve a hacer sonar la alarma.
    LaunchedEffect(running, due) {
        if (running || !due) {
            sounds.stopAlarm()
            return@LaunchedEffect
        }
        delay(PAUSE_GRACE_MS)
        sounds.startAlarm()
    }

    val accent = state.phase.accent()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (due) "Cepillado pendiente" else "Rutina",
                color = if (due) Bad else TextSoft,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onMusic(!musicOn) }) {
                Icon(if (musicOn) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff, contentDescription = if (musicOn) "Quitar música" else "Poner música", tint = TextMain)
            }
            if (!due) {
                IconButton(onClick = ::leave) { Icon(Icons.Rounded.Close, contentDescription = "Salir", tint = TextMain) }
            }
        }

        if (cameraOn) {
            BrushingCamera(onSignal = { signal = it }, modifier = Modifier.weight(1f))
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Card)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(state.phase.title(), color = accent, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text(
                        if (state.rounds > 1) "Tanda ${state.round} de ${state.rounds}" else " ",
                        color = TextSoft,
                        fontSize = 16.sp,
                    )
                }
                Text(
                    "%d:%02d".format(state.remainingSeconds / 60, state.remainingSeconds % 60),
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Black,
                    color = TextMain,
                )
            }
            Spacer(Modifier.height(8.dp))
            val waiting = running && cameraOn && state.phase.brushing && !signal.brushing
            Text(
                when {
                    !running -> "En pausa. Toca Seguir cuando estés listo."
                    waiting -> "Esperando a verte cepillar…"
                    else -> state.phase.hint()
                },
                color = if (waiting || !running) Warn else TextSoft,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            OverallProgress(brushedMs = brushedMs, requiredMs = routine.requiredBrushingMs, color = accent)
        }

        Button(
            onClick = { running = !running },
            colors = ButtonDefaults.buttonColors(containerColor = if (running) CardHigh else Brand, contentColor = Color.White),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().height(60.dp),
        ) {
            Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (running) "Pausar" else "Seguir", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Cuánto llevas de cepillado de verdad, de todo lo que pide la rutina. */
@Composable
private fun OverallProgress(brushedMs: Long, requiredMs: Long, color: Color) {
    val fraction = (brushedMs.toFloat() / requiredMs).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth()) {
        Row {
            Text("Cepillado", color = TextSoft, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(
                "${formatSeconds(brushedMs / 1000)} de ${formatSeconds(requiredMs / 1000)}",
                color = TextSoft,
                fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.12f)),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .clip(RoundedCornerShape(50))
                    .background(color),
            )
        }
    }
}

private fun formatSeconds(seconds: Long) = "%d:%02d".format(seconds / 60, seconds % 60)

private val CONFETTI_COLORS = listOf(Color(0xFFFF6B6B), Color(0xFF4ECDC4), Color(0xFF60A5FA), Color(0xFFF59E0B), Color(0xFFA78BFA))

private class ConfettiPiece(val x: Float, val delayMs: Long, val durationMs: Long, val color: Color, val drift: Float)

@Composable
private fun DoneScreen(turnedOffAlarm: Boolean, onBack: () -> Unit) {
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
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            pieces.forEach { piece ->
                val t = ((elapsed - piece.delayMs).toFloat() / piece.durationMs).coerceIn(0f, 1f)
                if (t <= 0f || t >= 1f) return@forEach
                val x = (piece.x + piece.drift * t) * size.width
                val y = -20f + t * (size.height + 40f)
                drawRect(piece.color, topLeft = Offset(x, y), size = Size(18f, 18f))
            }
        }
        Column(
            modifier = Modifier.fillMaxSize().systemBarsPadding().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("🏆", fontSize = 72.sp)
            Spacer(Modifier.height(8.dp))
            Text("¡Lo lograste!", fontSize = 40.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(8.dp))
            Text(
                if (turnedOffAlarm) "Alarma apagada hasta la próxima." else "Rutina completa.",
                color = TextSoft,
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = Good, contentColor = Ink),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().height(60.dp),
            ) { Text("Volver al inicio", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
