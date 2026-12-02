package com.manuelcoso.potenciaantenas.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.manuelcoso.potenciaantenas.domain.SignalPalette
import com.manuelcoso.potenciaantenas.domain.model.SignalQuality

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6B4F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFA6F2D4),
    onPrimaryContainer = Color(0xFF002019),
    secondary = Color(0xFF4B6359),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDE8DA),
    onSecondaryContainer = Color(0xFF082019),
    background = Color(0xFFF7FAF7),
    onBackground = Color(0xFF191C1A),
    surface = Color(0xFFF7FAF7),
    onSurface = Color(0xFF191C1A),
    surfaceVariant = Color(0xFFDCE5DF),
    onSurfaceVariant = Color(0xFF404944),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF89D6B8),
    onPrimary = Color(0xFF003828),
    primaryContainer = Color(0xFF00513B),
    onPrimaryContainer = Color(0xFFA6F2D4),
    secondary = Color(0xFFB1CCBF),
    onSecondary = Color(0xFF1D352C),
    secondaryContainer = Color(0xFF344C42),
    onSecondaryContainer = Color(0xFFCDE8DA),
    background = Color(0xFF101512),
    onBackground = Color(0xFFE0E3DF),
    surface = Color(0xFF101512),
    onSurface = Color(0xFFE0E3DF),
    surfaceVariant = Color(0xFF3F4944),
    onSurfaceVariant = Color(0xFFBFC9C2),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
)

@Composable
fun PotenciaAntenasTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}

fun qualityColor(quality: SignalQuality): Color =
    Color(AndroidColor.parseColor(SignalPalette.hexFor(quality)))

fun rsrpColor(rsrp: Int?): Color =
    Color(AndroidColor.parseColor(SignalPalette.hexForRsrp(rsrp)))
