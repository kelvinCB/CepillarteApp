package com.kelvincb.cepillarte.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.kelvincb.cepillarte.routine.Phase

val Night = Color(0xFF0B1024)
val NightCard = Color(0xFF151B36)
val Muted = Color(0xFFB9BEDA)
val Purple = Color(0xFF7C3AED)
val Danger = Color(0xFFF87171)

/** El mismo color de cada fase que en la versión web. */
fun Phase.accent(): Color = when (this) {
    Phase.PREPARATION -> Color(0xFF60A5FA)
    Phase.WORK -> Color(0xFF818CF8)
    Phase.BREAK -> Color(0xFF2DD4BF)
    Phase.FINAL_WORK -> Color(0xFFFB923C)
    Phase.COMPLETED -> Color(0xFF4ADE80)
}

fun Phase.label(): String = when (this) {
    Phase.PREPARATION -> "Preparación"
    Phase.WORK -> "Fase cepillado"
    Phase.BREAK -> "Descanso"
    Phase.FINAL_WORK -> "Fase final"
    Phase.COMPLETED -> "Sesión completada"
}

fun Phase.message(): String = when (this) {
    Phase.PREPARATION -> "Alístate. Respira y prepárate para arrancar fuerte."
    Phase.WORK -> "Dale con ritmo. Ocho segundos de enfoque total."
    Phase.BREAK -> "Baja revoluciones y vuelve con energía."
    Phase.FINAL_WORK -> "Último empuje. Ya casi lo logras."
    Phase.COMPLETED -> "¡Excelente trabajo! Tu rutina quedó completa."
}

@Composable
fun CepillarteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Purple,
            background = Night,
            surface = NightCard,
            onBackground = Color.White,
            onSurface = Color.White,
        ),
        content = content,
    )
}
