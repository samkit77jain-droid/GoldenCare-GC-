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

private val LightColors = lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    primaryContainer = DeepTealContainer,
    onPrimaryContainer = OnDeepTealContainer,
    secondary = TerracottaCoral,
    onSecondary = Color.White,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = SageMint,
    onTertiary = Color.White,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = OnSageContainer,
    background = WarmAlabaster,
    onBackground = CharcoalInk,
    surface = PureIvory,
    onSurface = CharcoalInk,
    surfaceVariant = SoftLinen,
    onSurfaceVariant = MutedSlate,
    outline = SubtleOutline,
    error = Color(0xFFB3261E),
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = DarkTeal,
    onPrimary = Color(0xFF003734),
    primaryContainer = DarkTealContainer,
    onPrimaryContainer = Color(0xFFA2F2EC),
    secondary = DarkCoral,
    onSecondary = Color(0xFF4A1806),
    secondaryContainer = DarkCoralContainer,
    onSecondaryContainer = Color(0xFFFFDBD0),
    tertiary = DarkSage,
    onTertiary = Color(0xFF063825),
    tertiaryContainer = DarkSageContainer,
    onTertiaryContainer = Color(0xFFA8F1D1),
    background = DarkPineBackground,
    onBackground = DarkIvoryInk,
    surface = DarkPineSurface,
    onSurface = DarkIvoryInk,
    surfaceVariant = DarkPineElevated,
    onSurfaceVariant = DarkMutedSlate,
    outline = DarkOutline,
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410)
)

val CareDoseShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CareDoseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = CareDoseTypography,
        shapes = CareDoseShapes,
        content = content
    )
}
