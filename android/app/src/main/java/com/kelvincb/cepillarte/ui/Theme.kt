package com.kelvincb.cepillarte.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import com.kelvincb.cepillarte.routine.Phase

// Fondo oscuro y texto blanco con buen contraste en todo.
val Ink = Color(0xFF0B1220)
val Card = Color(0xFF17213A)
val CardHigh = Color(0xFF22304F)
val TextMain = Color(0xFFF8FAFC)
val TextSoft = Color(0xFFCBD5E1)
val Brand = Color(0xFF8B5CF6)
val Good = Color(0xFF34D399)
val Warn = Color(0xFFFBBF24)
val Bad = Color(0xFFF87171)

/** El color de cada fase, como en la versión web. */
fun Phase.accent(): Color = when (this) {
    Phase.PREPARATION -> Color(0xFF60A5FA)
    Phase.WORK -> Color(0xFFA78BFA)
    Phase.BREAK -> Color(0xFF2DD4BF)
    Phase.FINAL_WORK -> Color(0xFFFB923C)
    Phase.COMPLETED -> Good
}

fun Phase.title(): String = when (this) {
    Phase.PREPARATION -> "Prepárate"
    Phase.WORK -> "Cepíllate"
    Phase.BREAK -> "Descansa"
    Phase.FINAL_WORK -> "Último empujón"
    Phase.COMPLETED -> "¡Listo!"
}

fun Phase.hint(): String = when (this) {
    Phase.PREPARATION -> "Pon pasta en el cepillo y ponte frente a la cámara."
    Phase.WORK -> "Cepilla con ritmo. El tiempo solo corre mientras te veo cepillándote."
    Phase.BREAK -> "Respira un momento. Enseguida siguen las últimas tandas."
    Phase.FINAL_WORK -> "Tres tandas más y terminas."
    Phase.COMPLETED -> "Rutina completa."
}

@Composable
fun CepillarteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Brand,
            onPrimary = Color.White,
            background = Ink,
            onBackground = TextMain,
            surface = Card,
            onSurface = TextMain,
            surfaceVariant = CardHigh,
            onSurfaceVariant = TextSoft,
            outline = Color(0xFF475569),
        ),
    ) {
        // Surface fija el color del texto en blanco: antes salía negro sobre el fondo oscuro.
        Surface(modifier = Modifier.fillMaxSize(), color = Ink, contentColor = TextMain, content = content)
    }
}
