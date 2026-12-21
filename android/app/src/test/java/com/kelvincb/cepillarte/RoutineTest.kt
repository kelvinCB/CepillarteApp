package com.kelvincb.cepillarte.routine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineTest {
    @Test
    fun sigueLasFasesDeCepillarte() {
        val routine = Routine()
        assertEquals(Phase.PREPARATION, routine.state.phase)
        routine.advance(40_000, brushingSeen = false)
        assertEquals(Phase.WORK, routine.state.phase)
        assertEquals(18, routine.state.rounds)
        routine.advance(18 * 8_000L, brushingSeen = true)
        assertEquals(Phase.BREAK, routine.state.phase)
        routine.advance(40_000, brushingSeen = false)
        assertEquals(Phase.FINAL_WORK, routine.state.phase)
        routine.advance(3 * 8_000L, brushingSeen = true)
        assertTrue(routine.state.completed)
    }

    @Test
    fun lasTandasEsperanSiNoSeVeCepillado() {
        val routine = Routine()
        routine.advance(40_000, brushingSeen = false)
        val before = routine.state
        routine.advance(60_000, brushingSeen = false)
        assertEquals(before, routine.state)
        assertFalse(routine.state.completed)
    }

    @Test
    fun cuentaLosCambiosParaElPitido() {
        val routine = Routine()
        routine.advance(40_000 + 8_000, brushingSeen = true)
        assertEquals(2, routine.state.steps)
        assertEquals(2, routine.state.round)
    }

    @Test
    fun reiniciarVuelveAlInicio() {
        val routine = Routine()
        routine.advance(50_000, brushingSeen = true)
        routine.reset()
        assertEquals(Phase.PREPARATION, routine.state.phase)
        assertEquals(40_000, routine.state.remainingMs)
    }
}
