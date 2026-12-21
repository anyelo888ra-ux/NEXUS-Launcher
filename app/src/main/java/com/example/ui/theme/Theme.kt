package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.nexus.core.model.AccentPreset
import com.example.nexus.core.model.ThemeMode

private val NexusShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun accentPair(preset: AccentPreset, darkTheme: Boolean): Pair<Color, Color> = when (preset) {
    AccentPreset.CYAN -> if (darkTheme) NexusCyan to NexusTeal else NexusCyanDark to NexusTealDark
    AccentPreset.EMERALD -> if (darkTheme) NexusEmerald to NexusCyan else NexusEmeraldDark to NexusCyanDark
    AccentPreset.INDIGO -> if (darkTheme) NexusIndigo to NexusCyan else NexusIndigoDark to NexusCyanDark
    AccentPreset.AMBER -> if (darkTheme) NexusAmber to NexusCoral else NexusAmberDark to NexusCoralDark
    AccentPreset.CORAL -> if (darkTheme) NexusCoral to NexusAmber else NexusCoralDark to NexusAmberDark
    AccentPreset.VIOLET -> if (darkTheme) NexusViolet to NexusIndigo else NexusVioletDark to NexusIndigoDark
    AccentPreset.ICE_MINT -> if (darkTheme) NexusTeal to NexusEmerald else NexusTealDark to NexusEmeraldDark
    AccentPreset.SLATE_BLUE -> if (darkTheme) Color(0xFF60A5FA) to NexusIndigo else Color(0xFF2563EB) to NexusIndigoDark
}

@Composable
fun NexusLauncherTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.CYAN,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val (primary, secondary) = accentPair(accentPreset, darkTheme)

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme(
            primary = primary,
            onPrimary = NexusObsidian,
            primaryContainer = primary.copy(alpha = 0.18f),
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = NexusObsidian,
            secondaryContainer = secondary.copy(alpha = 0.16f),
            onSecondaryContainer = secondary,
            tertiary = NexusIndigo,
            background = NexusObsidian,
            onBackground = NexusTextPrimaryDark,
            surface = NexusSurfaceDark,
            onSurface = NexusTextPrimaryDark,
            surfaceVariant = NexusSurfaceContainerDark,
            onSurfaceVariant = NexusTextSecondaryDark,
            surfaceContainerLowest = NexusObsidian,
            surfaceContainerLow = NexusSurfaceDark,
            surfaceContainer = NexusSurfaceContainerDark,
            surfaceContainerHigh = NexusSurfaceHighDark,
            surfaceContainerHighest = Color(0xFF283754),
            outline = NexusOutlineDark,
            outlineVariant = NexusOutlineDark.copy(alpha = 0.5f)
        )
        else -> lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.14f),
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = secondary.copy(alpha = 0.14f),
            onSecondaryContainer = secondary,
            tertiary = NexusIndigoDark,
            background = NexusPearl,
            onBackground = NexusTextPrimaryLight,
            surface = NexusSurfaceLight,
            onSurface = NexusTextPrimaryLight,
            surfaceVariant = NexusSurfaceContainerLight,
            onSurfaceVariant = NexusTextSecondaryLight,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = NexusPearl,
            surfaceContainer = NexusSurfaceContainerLight,
            surfaceContainerHigh = NexusSurfaceHighLight,
            surfaceContainerHighest = Color(0xFFD0DCEB),
            outline = NexusOutlineLight,
            outlineVariant = NexusOutlineLight.copy(alpha = 0.6f)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = NexusShapes,
        content = content
    )
}
