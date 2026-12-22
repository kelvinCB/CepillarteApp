package com.kelvincb.cepillarte.alarm

import java.time.Instant
import java.time.ZoneId

/** Las alarmas que elegiste, en minutos desde la medianoche (hora local). */
data class AlarmConfig(
    val enabled: Boolean = false,
    val times: List<Int> = DEFAULT_TIMES,
) {
    /** Horas sin repetir y en orden. */
    val slots: List<Int> get() = times.filter { it in 0 until 24 * 60 }.distinct().sorted()

    fun withTime(minute: Int): AlarmConfig = copy(times = (times + minute).distinct().sorted().take(MAX_ALARMS))
    fun withoutTime(minute: Int): AlarmConfig = copy(times = times - minute)
    fun replaceTime(old: Int, new: Int): AlarmConfig = copy(times = (times - old + new).distinct().sorted())

    companion object {
        val DEFAULT_TIMES = listOf(8 * 60, 21 * 60 + 30)
        const val MAX_ALARMS = 8

        fun encode(times: List<Int>): String = times.joinToString(",")
        fun decode(text: String?): List<Int>? = text?.split(",")?.mapNotNull { it.trim().toIntOrNull() }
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
