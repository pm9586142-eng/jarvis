package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.preferences.HudThemePreset
import com.example.data.preferences.JarvisAccentTheme

@Immutable
data class JarvisThemeTokens(
    val preset: HudThemePreset = HudThemePreset.COSMIC_DEFAULT,
    val isLight: Boolean = false,
    val screenBg: Color = HudThemePreset.COSMIC_DEFAULT.bgColor,
    val surfaceBg: Color = HudThemePreset.COSMIC_DEFAULT.surfaceColor,
    val glassBg: Color = HudThemePreset.COSMIC_DEFAULT.glassColor,
    val glassBorder: Color = HudThemePreset.COSMIC_DEFAULT.borderColor,
    val accent: Color = HudThemePreset.COSMIC_DEFAULT.primaryColor,
    val accentBright: Color = HudThemePreset.COSMIC_DEFAULT.brightColor,
    val accentGlow: Color = HudThemePreset.COSMIC_DEFAULT.glowColor,
    val electricBlue: Color = CosmicElectricBlue,
    val violetAccent: Color = CosmicVioletAccent,
    val onlineGreen: Color = CosmicOnlineGreen,
    val textPrimary: Color = HudThemePreset.COSMIC_DEFAULT.textPrimary,
    val textMuted: Color = HudThemePreset.COSMIC_DEFAULT.textMuted
)

val LocalJarvisAccent = staticCompositionLocalOf { JarvisAccentTheme.CYAN }
val LocalJarvisTokens = compositionLocalOf { JarvisThemeTokens() }

@Composable
fun JarvisTheme(
    accentTheme: JarvisAccentTheme = JarvisAccentTheme.CYAN,
    hudPreset: HudThemePreset = HudThemePreset.COSMIC_DEFAULT,
    content: @Composable () -> Unit
) {
    // Use preset primary/bright/glow unless user customized accent on cosmic default
    val usePresetColors = hudPreset != HudThemePreset.COSMIC_DEFAULT || accentTheme == JarvisAccentTheme.CYAN
    val targetPrimary = if (usePresetColors) hudPreset.primaryColor else accentTheme.primary
    val targetBright = if (usePresetColors) hudPreset.brightColor else accentTheme.bright
    val targetGlow = if (usePresetColors) hudPreset.glowColor else accentTheme.glow

    // Physics-based spring animations for seamless HUD theme transitions across all views
    val themeColorSpring = spring<Color>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    val animatedScreenBg by animateColorAsState(targetValue = hudPreset.bgColor, animationSpec = themeColorSpring, label = "screenBg")
    val animatedSurfaceBg by animateColorAsState(targetValue = hudPreset.surfaceColor, animationSpec = themeColorSpring, label = "surfaceBg")
    val animatedGlassBg by animateColorAsState(targetValue = hudPreset.glassColor, animationSpec = themeColorSpring, label = "glassBg")
    val animatedGlassBorder by animateColorAsState(targetValue = hudPreset.borderColor, animationSpec = themeColorSpring, label = "glassBorder")
    val animatedAccent by animateColorAsState(targetValue = targetPrimary, animationSpec = themeColorSpring, label = "accent")
    val animatedAccentBright by animateColorAsState(targetValue = targetBright, animationSpec = themeColorSpring, label = "accentBright")
    val animatedAccentGlow by animateColorAsState(targetValue = targetGlow, animationSpec = themeColorSpring, label = "accentGlow")
    val animatedElectricBlue by animateColorAsState(targetValue = if (hudPreset.isLight) Color(0xFF1D4ED8) else targetGlow, animationSpec = themeColorSpring, label = "electricBlue")
    val animatedVioletAccent by animateColorAsState(targetValue = if (hudPreset.isLight) Color(0xFF6D28D9) else CosmicVioletAccent, animationSpec = themeColorSpring, label = "violetAccent")
    val animatedOnlineGreen by animateColorAsState(targetValue = if (hudPreset.isLight) Color(0xFF059669) else CosmicOnlineGreen, animationSpec = themeColorSpring, label = "onlineGreen")
    val animatedTextPrimary by animateColorAsState(targetValue = hudPreset.textPrimary, animationSpec = themeColorSpring, label = "textPrimary")
    val animatedTextMuted by animateColorAsState(targetValue = hudPreset.textMuted, animationSpec = themeColorSpring, label = "textMuted")

    val tokens = JarvisThemeTokens(
        preset = hudPreset,
        isLight = hudPreset.isLight,
        screenBg = animatedScreenBg,
        surfaceBg = animatedSurfaceBg,
        glassBg = animatedGlassBg,
        glassBorder = animatedGlassBorder,
        accent = animatedAccent,
        accentBright = animatedAccentBright,
        accentGlow = animatedAccentGlow,
        electricBlue = animatedElectricBlue,
        violetAccent = animatedVioletAccent,
        onlineGreen = animatedOnlineGreen,
        textPrimary = animatedTextPrimary,
        textMuted = animatedTextMuted
    )

    val colorScheme = if (hudPreset.isLight) {
        lightColorScheme(
            primary = animatedAccent,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD6E6FA),
            onPrimaryContainer = Color(0xFF003878),
            secondary = animatedAccentGlow,
            onSecondary = Color.White,
            secondaryContainer = animatedGlassBg,
            onSecondaryContainer = animatedTextPrimary,
            tertiary = Color(0xFF6D28D9),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFEDE9FE),
            onTertiaryContainer = Color(0xFF4C1D95),
            background = animatedScreenBg,
            onBackground = animatedTextPrimary,
            surface = animatedSurfaceBg,
            onSurface = animatedTextPrimary,
            surfaceVariant = animatedGlassBg,
            onSurfaceVariant = animatedTextMuted,
            outline = animatedGlassBorder,
            outlineVariant = animatedAccent.copy(alpha = 0.45f),
            error = AlertCrimson,
            onError = Color.White
        )
    } else {
        darkColorScheme(
            primary = animatedAccent,
            onPrimary = Color(0xFF002438),
            primaryContainer = animatedAccent.copy(alpha = 0.22f),
            onPrimaryContainer = animatedAccentBright,
            secondary = animatedAccentGlow,
            onSecondary = Color(0xFF002438),
            secondaryContainer = animatedGlassBg,
            onSecondaryContainer = animatedTextPrimary,
            tertiary = AtmosphericVioletGlow,
            onTertiary = Color(0xFF280056),
            tertiaryContainer = AtmosphericViolet,
            onTertiaryContainer = SynapticSpark,
            background = animatedScreenBg,
            onBackground = animatedTextPrimary,
            surface = animatedSurfaceBg,
            onSurface = animatedTextPrimary,
            surfaceVariant = animatedGlassBg,
            onSurfaceVariant = animatedTextMuted,
            outline = animatedGlassBorder,
            outlineVariant = animatedAccent.copy(alpha = 0.55f),
            error = AlertCrimson,
            onError = Color.White
        )
    }

    CompositionLocalProvider(
        LocalJarvisAccent provides accentTheme,
        LocalJarvisTokens provides tokens
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(
    accentTheme: JarvisAccentTheme = JarvisAccentTheme.CYAN,
    hudPreset: HudThemePreset = HudThemePreset.COSMIC_DEFAULT,
    content: @Composable () -> Unit
) = JarvisTheme(accentTheme = accentTheme, hudPreset = hudPreset, content = content)
