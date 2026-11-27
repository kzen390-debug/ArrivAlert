package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode

private val CommuterNightColorScheme = darkColorScheme(
    primary = AmberBeacon,
    onPrimary = Color(0xFF1A1100),
    primaryContainer = AmberBeaconContainer,
    onPrimaryContainer = AmberBeaconSoft,
    secondary = ElectricTeal,
    onSecondary = Color(0xFF00201C),
    secondaryContainer = ElectricTealContainer,
    onSecondaryContainer = ElectricTeal,
    tertiary = SignalCoral,
    onTertiary = Color.White,
    tertiaryContainer = SignalCoralContainer,
    onTertiaryContainer = Color(0xFFFFB4AB),
    background = SlateNightBg,
    onBackground = NightTextPrimary,
    surface = MidnightSurface,
    onSurface = NightTextPrimary,
    surfaceVariant = MidnightElevated,
    onSurfaceVariant = NightTextSecondary,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightElevated,
    surfaceContainerHigh = MidnightHighest,
    outline = SlateBorder,
    outlineVariant = Color(0xFF1E293B),
    error = SignalCoral,
    onError = Color.White,
    errorContainer = SignalCoralContainer,
    onErrorContainer = Color(0xFFFFB4AB)
)

private val TransitDaylightColorScheme = lightColorScheme(
    primary = AmberBeaconDay,
    onPrimary = Color.White,
    primaryContainer = AmberBeaconDayContainer,
    onPrimaryContainer = Color(0xFF451A03),
    secondary = TealDay,
    onSecondary = Color.White,
    secondaryContainer = TealDayContainer,
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = CoralDay,
    onTertiary = Color.White,
    tertiaryContainer = CoralDayContainer,
    onTertiaryContainer = Color(0xFF450A0A),
    background = DaylightBg,
    onBackground = DayTextPrimary,
    surface = DaylightSurface,
    onSurface = DayTextPrimary,
    surfaceVariant = DaylightElevated,
    onSurfaceVariant = DayTextSecondary,
    surfaceContainerLow = DaylightSurface,
    surfaceContainer = DaylightElevated,
    surfaceContainerHigh = DaylightHighest,
    outline = DaylightBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = CoralDay,
    onError = Color.White,
    errorContainer = CoralDayContainer,
    onErrorContainer = Color(0xFF450A0A)
)

val ArrivAlarmShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ArrivAlarmTheme(
    themeMode: AppThemeMode = AppThemeMode.NIGHT_COMMUTE,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.NIGHT_COMMUTE -> true
        AppThemeMode.DAYLIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) CommuterNightColorScheme else TransitDaylightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ArrivAlarmTypography,
        shapes = ArrivAlarmShapes,
        content = content
    )
}
