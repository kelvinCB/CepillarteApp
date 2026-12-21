package com.kelvincb.cepillarte.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kelvincb.cepillarte.alarm.AlarmConfig
import com.kelvincb.cepillarte.alarm.AlarmStore
import com.kelvincb.cepillarte.alarm.Alarms
import com.kelvincb.cepillarte.alarm.formatMinute

@Composable
fun AlarmSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { AlarmStore(context) }
    var config by remember { mutableStateOf(store.config()) }
    var due by remember { mutableStateOf(store.isDue()) }
    var refresh by remember { mutableIntStateOf(0) }
    val notificationsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    BackHandler(onBack = onBack)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        due = store.isDue()
        refresh++
    }

    // Se vuelven a leer al volver de Ajustes.
    val exact = remember(refresh) { Alarms.canScheduleExact(context) }
    val fullScreen = remember(refresh) { Alarms.canUseFullScreen(context) }
    val notifications = remember(refresh) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    fun apply(next: AlarmConfig) {
        config = next
        store.save(next)
        Alarms.scheduleNext(context)
        if (next.enabled && !notifications && Build.VERSION.SDK_INT >= 33) {
            notificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun pickTime(current: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(context, { _, hour, minute -> onPicked(hour * 60 + minute) }, current / 60, current % 60, false).show()
    }

    fun openSettings(action: String) {
        runCatching {
            context.startActivity(Intent(action, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver") }
            Text("Alarma diaria", fontSize = 24.sp, fontWeight = FontWeight.Black)
        }
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Obligarme a cepillarme", fontWeight = FontWeight.Bold)
                    Text(
                        "Dos alarmas al día que solo se apagan cuando la cámara te ve cepillándote toda la rutina.",
                        color = Muted,
                        fontSize = 14.sp,
                    )
                }
                // Con un cepillado pendiente no se puede apagar: primero cepíllate.
                Switch(checked = config.enabled, enabled = !due, onCheckedChange = { apply(config.copy(enabled = it)) })
            }
            if (due) Text("Tienes un cepillado pendiente. Termínalo para poder cambiar esto.", color = Danger, fontSize = 14.sp)
        }
        Card {
            TimeRow("Mañana", config.morningMinute, enabled = !due) { pickTime(config.morningMinute) { apply(config.copy(morningMinute = it)) } }
            TimeRow("Noche", config.nightMinute, enabled = !due) { pickTime(config.nightMinute) { apply(config.copy(nightMinute = it)) } }
        }
        if (config.enabled) {
            Card {
                Text("Para que funcione bien", fontWeight = FontWeight.Bold)
                PermissionRow("Notificaciones", notifications) {
                    if (Build.VERSION.SDK_INT >= 33) notificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                PermissionRow("Alarmas a la hora exacta", exact) { openSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) }
                if (Build.VERSION.SDK_INT >= 34) {
                    PermissionRow("Alarma a pantalla completa", fullScreen) { openSettings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT) }
                }
            }
            OutlinedButton(
                onClick = {
                    Alarms.scheduleTest(context)
                    Toast.makeText(context, "La alarma de prueba suena en 1 minuto", Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Probar la alarma en 1 minuto") }
            Text(
                "La prueba funciona como una alarma real: para apagarla tienes que completar la rutina frente a la cámara.",
                color = Muted,
                fontSize = 13.sp,
            )
        }
        Text(
            "La cámara solo se usa en el teléfono: las imágenes se analizan al momento y no se guardan ni se envían. " +
                "Si algo falla, un turno deja de insistir 3 horas después de sonar.",
            color = Muted,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(NightCard.copy(alpha = 0.85f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

@Composable
private fun TimeRow(label: String, minute: Int, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Text(formatMinute(minute), fontWeight = FontWeight.Bold, color = if (enabled) Color.White else Muted)
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onAllow: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp)
        if (granted) Text("Listo", color = Color(0xFF4ADE80), fontSize = 14.sp) else TextButton(onClick = onAllow) { Text("Permitir") }
    }
}
