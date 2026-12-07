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

private val VaultDarkColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = DeepBronze,
    primaryContainer = SoftGoldContainer,
    onPrimaryContainer = OnSoftGoldContainer,
    secondary = SlateBlueAccent,
    onSecondary = Color(0xFF0E1B30),
    secondaryContainer = DeepSlateContainer,
    onSecondaryContainer = Color(0xFFD6E2F9),
    tertiary = EmeraldVault,
    onTertiary = Color(0xFF062521),
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = Color(0xFFB5F7ED),
    background = ObsidianBg,
    onBackground = IvoryText,
    surface = ObsidianSurface,
    onSurface = IvoryText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = MutedSlateText,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF202A3E),
    error = VaultCrimson,
    onError = Color.White,
    errorContainer = VaultCrimsonContainer,
    onErrorContainer = Color(0xFFFFB4AB),
)

private val VaultLightColorScheme = lightColorScheme(
    primary = DeepNavyInk,
    onPrimary = Color.White,
    primaryContainer = WarmAmberContainer,
    onPrimaryContainer = OnWarmAmberContainer,
    secondary = BurnishedAmber,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E6CF),
    onSecondaryContainer = Color(0xFF392304),
    tertiary = LightSageAccent,
    onTertiary = Color.White,
    tertiaryContainer = LightSageContainer,
    onTertiaryContainer = Color(0xFF0A332B),
    background = ParchmentBg,
    onBackground = CharcoalText,
    surface = ParchmentSurface,
    onSurface = CharcoalText,
    surfaceVariant = ParchmentSurfaceVariant,
    onSurfaceVariant = WarmGrayText,
    outline = ParchmentOutline,
    outlineVariant = Color(0xFFE5DFD3),
    error = LightVaultCrimson,
    onError = Color.White,
    errorContainer = LightVaultCrimsonContainer,
    onErrorContainer = Color(0xFF410002),
)

val VaultShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun VaultNoteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) VaultDarkColorScheme else VaultLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VaultTypography,
        shapes = VaultShapes,
        content = content,
    )
}
