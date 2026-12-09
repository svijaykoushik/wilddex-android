package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val WildDexLightColorScheme = lightColorScheme(
    primary = WildDexCrimson,
    onPrimary = Color.White,
    primaryContainer = WildDexCrimsonSoft,
    onPrimaryContainer = WildDexCrimsonDark,
    secondary = ElectricGold,
    onSecondary = InkCharcoal,
    secondaryContainer = ElectricGoldSoft,
    onSecondaryContainer = ElectricGoldDark,
    tertiary = CobaltBlue,
    onTertiary = Color.White,
    tertiaryContainer = CobaltBlueSoft,
    onTertiaryContainer = CobaltBlue,
    background = PorcelainBackground,
    onBackground = InkCharcoal,
    surface = PureCardWhite,
    onSurface = InkCharcoal,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = InkMuted,
    outline = OutlineRose,
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerRedSoft,
    onErrorContainer = DangerRed
)

val WildDexShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AppTheme(
    content: @Composable () -> Unit
) {
    val colorScheme = WildDexLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = WildDexCrimson.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = WildDexShapes,
        content = content
    )
}
