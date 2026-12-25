package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val DarkColors =
    darkColorScheme(
        background = Color.Black,
        onBackground = Color.White,
        primary = Color.White,
        onPrimary = Color.Black
    )

private val LightColors =
    lightColorScheme(
        background = Color.White,
        onBackground = Color.Black,
        primary = Color.Black,
        onPrimary = Color.White
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BreuTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors
    ) {
        // The ripple is an animation; the interface is static by default.
        CompositionLocalProvider(LocalRippleConfiguration provides null, content = content)
    }
}
