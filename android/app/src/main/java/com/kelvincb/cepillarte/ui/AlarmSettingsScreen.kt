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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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

    // Se vuelven a leer al volver de Ajustes del teléfono.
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
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = TextMain) }
            Text("Alarmas", fontSize = 28.sp, fontWeight = FontWeight.Black)
        }

        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Obligarme a cepillarme", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Cada alarma suena hasta que terminas la rutina frente a la cámara.", color = TextSoft, fontSize = 14.sp)
                }
                Spacer(Modifier.width(12.dp))
                // Con un cepillado pendiente no se puede apagar: primero cepíllate.
                Switch(checked = config.enabled, enabled = !due, onCheckedChange = { apply(config.copy(enabled = it)) })
            }
            if (due) Text("Tienes un cepillado pendiente. Termínalo para poder cambiar las alarmas.", color = Bad, fontSize = 14.sp)
        }

        Text("Tus alarmas", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (config.slots.isEmpty()) {
            Text("No tienes alarmas. Agrega una abajo.", color = TextSoft)
        }
        config.slots.forEach { minute ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Card)
                    .clickable(enabled = !due) { pickTime(minute) { apply(config.replaceTime(minute, it)) } }
                    .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(formatMinute(minute), fontSize = 30.sp, fontWeight = FontWeight.Black, color = if (config.enabled) TextMain else TextSoft)
                    Text("Toca para cambiar la hora", color = TextSoft, fontSize = 13.sp)
                }
                IconButton(onClick = { apply(config.withoutTime(minute)) }, enabled = !due) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Borrar la alarma de las ${formatMinute(minute)}", tint = if (due) TextSoft else Bad)
                }
            }
        }
        if (config.slots.size < AlarmConfig.MAX_ALARMS) {
            OutlinedButton(
                onClick = { pickTime(12 * 60) { apply(config.withTime(it)) } },
                enabled = !due,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = TextMain)
                Spacer(Modifier.width(8.dp))
                Text("Agregar alarma", color = TextMain, fontSize = 16.sp)
            }
        }

        if (config.enabled) {
            SettingsCard {
                Text("Permisos", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                PermissionRow("Notificaciones", notifications) {
                    if (Build.VERSION.SDK_INT >= 33) notificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                PermissionRow("Sonar a la hora exacta", exact) { openSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) }
                if (Build.VERSION.SDK_INT >= 34) {
                    PermissionRow("Abrirse a pantalla completa", fullScreen) { openSettings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT) }
                }
            }
            Button(
                onClick = {
                    Alarms.scheduleTest(context)
                    Toast.makeText(context, "La alarma de prueba suena en 1 minuto", Toast.LENGTH_LONG).show()
                },
                enabled = !due,
                colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("Probar una alarma en 1 minuto", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            Text("La prueba es como una alarma real: se apaga al terminar la rutina.", color = TextSoft, fontSize = 14.sp)
        }

        Text(
            "La cámara solo se usa en el teléfono: no se guardan ni se envían imágenes. " +
                "Si algo falla, una alarma deja de insistir 3 horas después de sonar.",
            color = TextSoft,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Card)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onAllow: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 16.sp, color = TextMain)
        if (granted) {
            Text("✓ Listo", color = Good, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        } else {
            TextButton(onClick = onAllow) { Text("Permitir", color = Warn, fontWeight = FontWeight.Bold) }
        }
    }
}
