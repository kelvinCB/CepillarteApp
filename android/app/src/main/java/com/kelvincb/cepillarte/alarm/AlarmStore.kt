package com.kelvincb.cepillarte.alarm

import android.content.Context
import androidx.core.content.edit

/**
 * Se guarda solo en el teléfono: las horas elegidas y si hay un cepillado pendiente.
 * Nunca se guarda una foto ni un video: la cámara solo se analiza en memoria.
 */
class AlarmStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("alarma", Context.MODE_PRIVATE)

    fun config(): AlarmConfig {
        // La primera versión guardaba solo la mañana y la noche; se conservan si ya estaban.
        val legacy = listOf(
            prefs.getInt(KEY_MORNING, AlarmConfig.DEFAULT_TIMES[0]),
            prefs.getInt(KEY_NIGHT, AlarmConfig.DEFAULT_TIMES[1]),
        )
        return AlarmConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            times = AlarmConfig.decode(prefs.getString(KEY_TIMES, null)) ?: legacy,
        )
    }

    fun save(config: AlarmConfig) = prefs.edit {
        putBoolean(KEY_ENABLED, config.enabled)
        putString(KEY_TIMES, AlarmConfig.encode(config.slots))
    }

    val dueSinceMs: Long get() = prefs.getLong(KEY_DUE_SINCE, 0L)

    fun isDue(nowMs: Long = System.currentTimeMillis()): Boolean = isDue(dueSinceMs, nowMs)

    fun markDue(nowMs: Long = System.currentTimeMillis()) = prefs.edit {
        // Si ya estaba pendiente, se conserva la hora original para no alargar el escape de seguridad.
        if (!isDue(dueSinceMs, nowMs)) putLong(KEY_DUE_SINCE, nowMs)
    }

    fun markDone() = prefs.edit { putLong(KEY_DUE_SINCE, 0L) }

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_MORNING = "morning_minute"
        const val KEY_NIGHT = "night_minute"
        const val KEY_TIMES = "times"
        const val KEY_DUE_SINCE = "due_since_ms"
    }
}
