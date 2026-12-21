package com.kelvincb.cepillarte.routine

/** Las fases de la rutina de Cepillarte: 40 s, 18 tandas de 8 s, 40 s de descanso y 3 tandas finales. */
enum class Phase(val brushing: Boolean) {
    PREPARATION(false),
    WORK(true),
    BREAK(false),
    FINAL_WORK(true),
    COMPLETED(false),
}

data class RoutineState(
    val phase: Phase,
    /** Tanda actual, desde 1. */
    val round: Int,
    val rounds: Int,
    val remainingMs: Long,
    val lengthMs: Long,
    /** Cuántas veces cambió de fase o de tanda; sirve para sonar el pitido. */
    val steps: Int = 0,
) {
    val completed: Boolean get() = phase == Phase.COMPLETED
    val progress: Float get() = if (lengthMs <= 0) 1f else (1f - remainingMs.toFloat() / lengthMs).coerceIn(0f, 1f)
    val remainingSeconds: Int get() = ((remainingMs + 999) / 1000).toInt()
}

class Routine(
    private val preparationMs: Long = 40_000,
    private val roundMs: Long = 8_000,
    private val workRounds: Int = 18,
    private val breakMs: Long = 40_000,
    private val finalRounds: Int = 3,
) {
    var state: RoutineState = initial()
        private set

    val requiredBrushingMs: Long get() = roundMs * (workRounds + finalRounds)

    fun reset() {
        state = initial()
    }

    /**
     * Avanza el reloj. En las tandas de cepillado solo avanza si [brushingSeen] es verdadero
     * (con la cámara apagada se pasa siempre verdadero, como en la versión web).
     */
    fun advance(elapsedMs: Long, brushingSeen: Boolean): RoutineState {
        var left = elapsedMs.coerceAtLeast(0)
        while (left > 0 && !state.completed) {
            if (state.phase.brushing && !brushingSeen) break
            val step = minOf(left, state.remainingMs)
            left -= step
            state = state.copy(remainingMs = state.remainingMs - step)
            if (state.remainingMs <= 0) state = next(state).copy(steps = state.steps + 1)
        }
        return state
    }

    private fun initial() = RoutineState(Phase.PREPARATION, 1, 1, preparationMs, preparationMs)

    private fun next(current: RoutineState): RoutineState = when (current.phase) {
        Phase.PREPARATION -> round(Phase.WORK, 1, workRounds)
        Phase.WORK ->
            if (current.round < workRounds) round(Phase.WORK, current.round + 1, workRounds)
            else RoutineState(Phase.BREAK, 1, 1, breakMs, breakMs)
        Phase.BREAK -> round(Phase.FINAL_WORK, 1, finalRounds)
        Phase.FINAL_WORK ->
            if (current.round < finalRounds) round(Phase.FINAL_WORK, current.round + 1, finalRounds)
            else RoutineState(Phase.COMPLETED, 1, 1, 0, 0)
        Phase.COMPLETED -> current
    }

    private fun round(phase: Phase, round: Int, rounds: Int) = RoutineState(phase, round, rounds, roundMs, roundMs)
}
