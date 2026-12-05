package com.manuelcoso.potenciaantenas.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manuelcoso.potenciaantenas.design.BrandPalette
import com.manuelcoso.potenciaantenas.domain.SignalPalette
import com.manuelcoso.potenciaantenas.domain.model.SignalQuality

private val LightColors = lightColorScheme(
    primary = Color(AndroidColor.parseColor(BrandPalette.ACCENT)),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFA6F2D4),
    onPrimaryContainer = Color(0xFF002019),
    secondary = Color(0xFF4B6359),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDE8DA),
    onSecondaryContainer = Color(0xFF082019),
    background = Color(AndroidColor.parseColor(BrandPalette.PAPER)),
    onBackground = Color(AndroidColor.parseColor(BrandPalette.INK)),
    surface = Color(AndroidColor.parseColor(BrandPalette.PAPER)),
    onSurface = Color(AndroidColor.parseColor(BrandPalette.INK)),
    surfaceVariant = Color(AndroidColor.parseColor(BrandPalette.TINT)),
    onSurfaceVariant = Color(AndroidColor.parseColor(BrandPalette.MUTED)),
    surfaceContainerLow = Color(AndroidColor.parseColor(BrandPalette.SURFACE)),
    surfaceContainer = Color(0xFFEDF3EE),
    surfaceContainerHigh = Color(AndroidColor.parseColor(BrandPalette.TINT)),
    outlineVariant = Color(AndroidColor.parseColor(BrandPalette.BORDER)),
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
    surfaceContainerLow = Color(0xFF171E19),
    surfaceContainer = Color(0xFF1E2621),
    surfaceContainerHigh = Color(0xFF28342C),
    outlineVariant = Color(0xFF425348),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
)

private val DefaultType = Typography()
private val AppTypography = DefaultType.copy(
    displaySmall = DefaultType.displaySmall.copy(
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        letterSpacing = (-0.75).sp,
    ),
    titleLarge = DefaultType.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = DefaultType.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun PotenciaAntenasTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

fun qualityColor(quality: SignalQuality): Color =
    Color(AndroidColor.parseColor(SignalPalette.hexFor(quality)))

fun rsrpColor(rsrp: Int?): Color =
    Color(AndroidColor.parseColor(SignalPalette.hexForRsrp(rsrp)))
