package de.excero.verwaltung.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ExceroGruen = Color(0xFF00695C)
private val ExceroGruenHell = Color(0xFF439889)
private val ExceroGruenContainer = Color(0xFFB2DFDB)

private val LichtSchema = lightColorScheme(
    primary = ExceroGruen,
    onPrimary = Color.White,
    primaryContainer = ExceroGruenContainer,
    onPrimaryContainer = Color(0xFF00251F),
    secondary = Color(0xFF4A635E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCE8E1),
    onSecondaryContainer = Color(0xFF06201B),
    background = Color(0xFFF5F7F6),
    surface = Color(0xFFFBFDFB),
    error = Color(0xFFB3261E),
)

private val DunkelSchema = darkColorScheme(
    primary = ExceroGruenHell,
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF005044),
    onPrimaryContainer = ExceroGruenContainer,
    secondary = Color(0xFFB1CCC5),
    background = Color(0xFF101413),
    surface = Color(0xFF171B1A),
)

@Composable
fun ExceroTheme(inhalt: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DunkelSchema else LichtSchema,
        content = inhalt,
    )
}
