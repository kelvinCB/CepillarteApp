package com.kelvincb.cepillarte.alarm

import java.time.Instant
import java.time.ZoneId

/** Horas de la alarma, en minutos desde la medianoche (hora local). */
data class AlarmConfig(
    val enabled: Boolean = false,
    val morningMinute: Int = DEFAULT_MORNING,
    val nightMinute: Int = DEFAULT_NIGHT,
) {
    val slots: List<Int> get() = listOf(morningMinute, nightMinute).distinct().sorted()

    companion object {
        const val DEFAULT_MORNING = 8 * 60
        const val DEFAULT_NIGHT = 21 * 60 + 30
    }
}

/** Escape de seguridad: un turno deja de estar pendiente 3 horas después de sonar. */
const val MAX_DUE_MS = 3 * 60 * 60_000L

/** Mientras hay un turno pendiente, la alarma vuelve a sonar cada 5 minutos. */
const val NAG_INTERVAL_MS = 5 * 60_000L

/** El próximo momento, estrictamente después de [nowMs], en que cae uno de [slotMinutes]. */
fun nextSlotEpochMs(nowMs: Long, zone: ZoneId, slotMinutes: List<Int>): Long? {
    if (slotMinutes.isEmpty()) return null
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    return (0L..1L).flatMap { dayOffset ->
        slotMinutes.map { minute ->
            today.plusDays(dayOffset).atStartOfDay(zone)
                .withHour(minute / 60).withMinute(minute % 60).withSecond(0).withNano(0)
                .toInstant().toEpochMilli()
        }
    }.filter { it > nowMs }.minOrNull()
}

/** Verdadero mientras una alarma sonó y no se ha completado la rutina (ni pasó el escape de seguridad). */
fun isDue(dueSinceMs: Long, nowMs: Long, maxDueMs: Long = MAX_DUE_MS): Boolean =
    dueSinceMs > 0 && nowMs >= dueSinceMs && nowMs - dueSinceMs < maxDueMs

fun formatMinute(minute: Int): String {
    val hour = minute / 60
    val suffix = if (hour < 12) "a. m." else "p. m."
    val h12 = when (val h = hour % 12) { 0 -> 12; else -> h }
    return "%d:%02d %s".format(h12, minute % 60, suffix)
}
