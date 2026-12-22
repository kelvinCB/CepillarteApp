package com.kelvincb.cepillarte

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.kelvincb.cepillarte.alarm.AlarmStore
import com.kelvincb.cepillarte.alarm.Alarms
import com.kelvincb.cepillarte.ui.CepillarteApp
import com.kelvincb.cepillarte.ui.CepillarteTheme

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_FROM_ALARM = "from_alarm"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Con un cepillado pendiente, la app se abre encima de la pantalla de bloqueo y enciende la pantalla.
        if (AlarmStore(this).isDue() || intent?.getBooleanExtra(EXTRA_FROM_ALARM, false) == true) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Mantiene programada la próxima alarma tras actualizar la app o borrar sus datos.
        runCatching { Alarms.scheduleNext(this) }
        setContent {
            CepillarteTheme {
                CepillarteApp()
            }
        }
    }
}
