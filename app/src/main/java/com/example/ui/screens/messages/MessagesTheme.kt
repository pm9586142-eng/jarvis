package com.example.ui.screens.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.messaging.MessagingThemePreference

@Immutable
data class MessagesPalette(
    val isDark: Boolean,
    val screenBg: Color,
    val surfaceBg: Color,
    val surfaceAltBg: Color,
    val chatCanvasBg: Color,
    val chatPatternDot: Color,
    val emeraldPrimary: Color,
    val emeraldBright: Color,
    val emeraldSoftBg: Color,
    val outgoingBubbleBg: Color,
    val outgoingBubbleText: Color,
    val outgoingBubbleMuted: Color,
    val incomingBubbleBg: Color,
    val incomingBubbleText: Color,
    val incomingBubbleMuted: Color,
    val bubbleBorder: Color,
    val dividerColor: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val unreadBadgeBg: Color,
    val unreadBadgeText: Color,
    val readTickColor: Color,
    val filterPillInactiveBg: Color,
    val privacyBannerBg: Color,
    val privacyBannerText: Color,
    val alertCrimson: Color,
    val inputBg: Color,
    val accentViolet: Color,
    val accentVioletBright: Color,
    val accentCyanGlow: Color,
    val outgoingGradientStart: Color,
    val outgoingGradientEnd: Color,
    val neonBorder: Color,
    val selectedRowStart: Color,
    val selectedRowEnd: Color,
    val voiceNoteBgStart: Color,
    val voiceNoteBgEnd: Color,
    val voiceNoteBorder: Color,
    val onlineGreen: Color
)

private val LightCosmicBluePalette = MessagesPalette(
    isDark = false,
    screenBg = Color(0xFFF3F7FF),
    surfaceBg = Color(0xFFFFFFFF),
    surfaceAltBg = Color(0xFFEAF1FF),
    chatCanvasBg = Color(0xFFEEF4FF),
    chatPatternDot = Color(0x181D7AFC),
    emeraldPrimary = Color(0xFF0066FF),
    emeraldBright = Color(0xFF0284C7),
    emeraldSoftBg = Color(0xFFE6F0FF),
    outgoingBubbleBg = Color(0xFF0075FF),
    outgoingBubbleText = Color(0xFFFFFFFF),
    outgoingBubbleMuted = Color(0xFFE0EEFF),
    incomingBubbleBg = Color(0xFFFFFFFF),
    incomingBubbleText = Color(0xFF0F172A),
    incomingBubbleMuted = Color(0xFF64748B),
    bubbleBorder = Color(0x333B82F6),
    dividerColor = Color(0xFFD9E6FF),
    textPrimary = Color(0xFF0F172A),
    textMuted = Color(0xFF64748B),
    unreadBadgeBg = Color(0xFF7C3AED),
    unreadBadgeText = Color(0xFFFFFFFF),
    readTickColor = Color(0xFFBAE6FD),
    filterPillInactiveBg = Color(0xFFE8F0FF),
    privacyBannerBg = Color(0xFFE8F1FF),
    privacyBannerText = Color(0xFF1D4ED8),
    alertCrimson = Color(0xFFDC2626),
    inputBg = Color(0xFFFFFFFF),
    accentViolet = Color(0xFF7C3AED),
    accentVioletBright = Color(0xFF8B5CF6),
    accentCyanGlow = Color(0xFF0EA5E9),
    outgoingGradientStart = Color(0xFF008CFF),
    outgoingGradientEnd = Color(0xFF0055D4),
    neonBorder = Color(0x663B82F6),
    selectedRowStart = Color(0xFFE0EEFF),
    selectedRowEnd = Color(0xFFCEE3FF),
    voiceNoteBgStart = Color(0xFFF3EEFF),
    voiceNoteBgEnd = Color(0xFFE7DFFF),
    voiceNoteBorder = Color(0x887C3AED),
    onlineGreen = Color(0xFF16A34A)
)

private val DarkCosmicBluePalette = MessagesPalette(
    isDark = true,
    screenBg = Color(0xFF020718),
    surfaceBg = Color(0xFF06112B),
    surfaceAltBg = Color(0xFF0B1A3D),
    chatCanvasBg = Color(0xFF030A1C),
    chatPatternDot = Color(0x261D7AFC),
    emeraldPrimary = Color(0xFF1D7AFC),
    emeraldBright = Color(0xFF38BDF8),
    emeraldSoftBg = Color(0xFF0C234D),
    outgoingBubbleBg = Color(0xFF007BFF),
    outgoingBubbleText = Color(0xFFFFFFFF),
    outgoingBubbleMuted = Color(0xFFD6EEFF),
    incomingBubbleBg = Color(0xFF101D38),
    incomingBubbleText = Color(0xFFF1F5F9),
    incomingBubbleMuted = Color(0xFF94A3B8),
    bubbleBorder = Color(0x553B82F6),
    dividerColor = Color(0xFF13264D),
    textPrimary = Color(0xFFF8FAFC),
    textMuted = Color(0xFF94A3B8),
    unreadBadgeBg = Color(0xFF7C3AED),
    unreadBadgeText = Color(0xFFFFFFFF),
    readTickColor = Color(0xFF7DD3FC),
    filterPillInactiveBg = Color(0xFF0A1736),
    privacyBannerBg = Color(0xCC07173B),
    privacyBannerText = Color(0xFF7DD3FC),
    alertCrimson = Color(0xFFF87171),
    inputBg = Color(0xFF071430),
    accentViolet = Color(0xFF7C3AED),
    accentVioletBright = Color(0xFF8B5CF6),
    accentCyanGlow = Color(0xFF00F0FF),
    outgoingGradientStart = Color(0xFF009EFF),
    outgoingGradientEnd = Color(0xFF005CE6),
    neonBorder = Color(0x881D7AFC),
    selectedRowStart = Color(0xFF0E3B8C),
    selectedRowEnd = Color(0xFF072152),
    voiceNoteBgStart = Color(0xFF13173D),
    voiceNoteBgEnd = Color(0xFF1D1546),
    voiceNoteBorder = Color(0xB88B5CF6),
    onlineGreen = Color(0xFF10E87C)
)

val LocalMessagesPalette = staticCompositionLocalOf { LightCosmicBluePalette }

fun brandRingBrush(palette: MessagesPalette): Brush = Brush.linearGradient(
    colors = listOf(palette.accentCyanGlow, palette.emeraldPrimary, palette.accentVioletBright)
)

fun ctaGradientBrush(palette: MessagesPalette): Brush = Brush.horizontalGradient(
    colors = listOf(palette.outgoingGradientStart, palette.emeraldPrimary, palette.accentViolet)
)

fun outgoingBubbleBrush(palette: MessagesPalette): Brush = Brush.linearGradient(
    colors = listOf(palette.outgoingGradientStart, palette.outgoingGradientEnd)
)

@Composable
fun AmNeonLogoBadge(
    sizeDp: Int = 36,
    modifier: Modifier = Modifier
) {
    val palette = LocalMessagesPalette.current
    val ringWidth = if (sizeDp >= 60) 3.dp else 2.dp
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        if (palette.isDark) Color(0xFF0C2357) else Color(0xFFE0F2FE),
                        if (palette.isDark) Color(0xFF040D24) else Color(0xFFDBEAFE)
                    )
                )
            )
            .border(ringWidth, brandRingBrush(palette), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "AM",
            style = TextStyle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        if (palette.isDark) Color(0xFF60EFFF) else Color(0xFF0284C7),
                        palette.emeraldPrimary,
                        palette.accentVioletBright
                    )
                ),
                fontWeight = FontWeight.ExtraBold,
                fontSize = (sizeDp * 0.36f).sp,
                letterSpacing = 0.5.sp
            )
        )
    }
}

@Composable
fun MessagesThemeProvider(
    preference: MessagingThemePreference,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (preference) {
        MessagingThemePreference.DARK -> true
        MessagingThemePreference.LIGHT -> false
        MessagingThemePreference.SYSTEM -> systemDark
    }
    val palette = if (useDark) DarkCosmicBluePalette else LightCosmicBluePalette
    CompositionLocalProvider(LocalMessagesPalette provides palette) {
        content()
    }
}
