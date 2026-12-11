package com.example.ui.screens.messages

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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
    val inputBg: Color
)

private val LightEmeraldPalette = MessagesPalette(
    isDark = false,
    screenBg = Color(0xFFF7FAF8),
    surfaceBg = Color(0xFFFFFFFF),
    surfaceAltBg = Color(0xFFF0F5F2),
    chatCanvasBg = Color(0xFFECE5DD),
    chatPatternDot = Color(0x1400896B),
    emeraldPrimary = Color(0xFF00896B),
    emeraldBright = Color(0xFF00A884),
    emeraldSoftBg = Color(0xFFE7F8EE),
    outgoingBubbleBg = Color(0xFFD9FDD3),
    outgoingBubbleText = Color(0xFF111B21),
    outgoingBubbleMuted = Color(0xFF54656F),
    incomingBubbleBg = Color(0xFFFFFFFF),
    incomingBubbleText = Color(0xFF111B21),
    incomingBubbleMuted = Color(0xFF667781),
    bubbleBorder = Color(0x14000000),
    dividerColor = Color(0xFFE4ECE7),
    textPrimary = Color(0xFF111B21),
    textMuted = Color(0xFF667781),
    unreadBadgeBg = Color(0xFF00A884),
    unreadBadgeText = Color(0xFFFFFFFF),
    readTickColor = Color(0xFF0284C7),
    filterPillInactiveBg = Color(0xFFEBF1EE),
    privacyBannerBg = Color(0xFFE7F8EE),
    privacyBannerText = Color(0xFF065F46),
    alertCrimson = Color(0xFFDC2626),
    inputBg = Color(0xFFFFFFFF)
)

private val DarkEmeraldPalette = MessagesPalette(
    isDark = true,
    screenBg = Color(0xFF041013),
    surfaceBg = Color(0xFF091A1F),
    surfaceAltBg = Color(0xFF10242A),
    chatCanvasBg = Color(0xFF071518),
    chatPatternDot = Color(0x1A00A884),
    emeraldPrimary = Color(0xFF00A884),
    emeraldBright = Color(0xFF34D399),
    emeraldSoftBg = Color(0xFF0D2B24),
    outgoingBubbleBg = Color(0xFF05614C),
    outgoingBubbleText = Color(0xFFF8FAFC),
    outgoingBubbleMuted = Color(0xFFCFFAFE),
    incomingBubbleBg = Color(0xFF17252A),
    incomingBubbleText = Color(0xFFF1F5F9),
    incomingBubbleMuted = Color(0xFF94A3B8),
    bubbleBorder = Color(0x2634D399),
    dividerColor = Color(0xFF162C33),
    textPrimary = Color(0xFFF1F5F9),
    textMuted = Color(0xFF94A3B8),
    unreadBadgeBg = Color(0xFF00A884),
    unreadBadgeText = Color(0xFFFFFFFF),
    readTickColor = Color(0xFF38BDF8),
    filterPillInactiveBg = Color(0xFF122328),
    privacyBannerBg = Color(0xFF0D2822),
    privacyBannerText = Color(0xFF6EE7B7),
    alertCrimson = Color(0xFFF87171),
    inputBg = Color(0xFF112329)
)

val LocalMessagesPalette = staticCompositionLocalOf { LightEmeraldPalette }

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
    val palette = if (useDark) DarkEmeraldPalette else LightEmeraldPalette
    CompositionLocalProvider(LocalMessagesPalette provides palette) {
        content()
    }
}
