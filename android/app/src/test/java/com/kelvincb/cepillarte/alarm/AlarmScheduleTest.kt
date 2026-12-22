package com.kelvincb.cepillarte.alarm

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmScheduleTest {
    private val zone = ZoneId.of("America/Santo_Domingo")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
    private val slots = AlarmConfig().slots

    @Test
    fun antesDeLaMananaTocaLaManana() {
        assertEquals(at("2026-12-21T08:00"), nextSlotEpochMs(at("2026-12-21T06:15"), zone, slots))
    }

    @Test
    fun despuesDeLaMananaTocaLaNoche() {
        assertEquals(at("2026-12-21T21:30"), nextSlotEpochMs(at("2026-12-21T08:00"), zone, slots))
    }

    @Test
    fun despuesDeLaNochePasaAManana() {
        assertEquals(at("2026-12-22T08:00"), nextSlotEpochMs(at("2026-12-21T22:00"), zone, slots))
    }

    @Test
    fun sinHorasNoHayAlarma() {
        assertNull(nextSlotEpochMs(at("2026-12-21T22:00"), zone, emptyList()))
    }

    @Test
    fun elPendienteVenceConElEscapeDeSeguridad() {
        val since = at("2026-12-21T08:00")
        assertTrue(isDue(since, since + 60_000))
        assertFalse(isDue(since, since + MAX_DUE_MS))
        assertFalse(isDue(0, since))
    }

    @Test
    fun puedesTenerLasAlarmasQueQuieras() {
        val three = AlarmConfig(enabled = true, times = listOf(21 * 60 + 30, 7 * 60)).withTime(13 * 60)
        assertEquals(listOf(7 * 60, 13 * 60, 21 * 60 + 30), three.slots)
        assertEquals(at("2026-12-21T13:00"), nextSlotEpochMs(at("2026-12-21T07:30"), zone, three.slots))
        assertEquals(listOf(7 * 60, 21 * 60 + 30), three.withoutTime(13 * 60).slots)
        assertEquals(listOf(6 * 60, 21 * 60 + 30), three.withoutTime(13 * 60).replaceTime(7 * 60, 6 * 60).slots)
    }

    @Test
    fun guardaYLeeLaLista() {
        assertEquals(listOf(480, 1290), AlarmConfig.decode(AlarmConfig.encode(listOf(480, 1290))))
        assertNull(AlarmConfig.decode(null))
    }

    @Test
    fun muestraLaHoraEnDoceHoras() {
        assertEquals("8:00 a. m.", formatMinute(8 * 60))
        assertEquals("9:30 p. m.", formatMinute(21 * 60 + 30))
        assertEquals("12:05 a. m.", formatMinute(5))
    }
}
