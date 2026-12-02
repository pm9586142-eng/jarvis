package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.phone.PhoneBridgeConnectionStatus
import com.example.phone.PhoneBridgeUiState
import kotlinx.coroutines.delay

const val STARTUP_DASHBOARD_GREETING =
    "Hello Sir, welcome back. Shall I open your AM AI Dashboard?"

private enum class StartupPhase {
    BOOT,
    SPEAKING_GREETING,
    AWAITING_SINGLE_REPLY,
    IDLE
}

private val EmberGold = Color(0xFFFFB020)
private val EmeraldOk = Color(0xFF34D399)

@Composable
fun CinematicOpeningScreen(
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    audioLevel: Float,
    transcript: String?,
    lastCommandFeedback: String?,
    bridgeState: PhoneBridgeUiState,
    userDisplayName: String? = null,
    personalizedGreeting: String = STARTUP_DASHBOARD_GREETING,
    onSpeakStartupGreeting: (text: String, onDone: () -> Unit) -> Unit,
    onStartSingleReplyListen: (onSilenceTimeout: () -> Unit) -> Unit,
    onActivateVoiceCommand: () -> Unit,
    onStopVoiceCommand: () -> Unit,
    onOpenPhoneBridgeDialog: () -> Unit,
    onOpenAuthScreen: (() -> Unit)? = null,
    onOpenProfileScreen: (() -> Unit)? = null,
    onInitializeJarvis: () -> Unit,
    onStayIdle: () -> Unit
) {
    var phase by remember { mutableStateOf(StartupPhase.BOOT) }
    var showPromptCard by remember { mutableStateOf(true) }
    var hasRunStartup by remember { mutableStateOf(false) }

    // Speak greeting ONCE on boot, then listen for a single YES/NO reply; on silence remain calmly on reactor
    LaunchedEffect(Unit) {
        if (hasRunStartup) return@LaunchedEffect
        hasRunStartup = true
        delay(650L)
        phase = StartupPhase.SPEAKING_GREETING
        val greetingToSpeak = personalizedGreeting.ifBlank { STARTUP_DASHBOARD_GREETING }
        onSpeakStartupGreeting(greetingToSpeak) {
            phase = StartupPhase.AWAITING_SINGLE_REPLY
            onStartSingleReplyListen {
                // Silence / timeout: DO NOT open dashboard, DO NOT repeat, remain in calm idle
                phase = StartupPhase.IDLE
                onStayIdle()
            }
        }
    }

    val reactorState = when {
        phase == StartupPhase.BOOT -> OrangeReactorState.BOOT
        isSpeaking -> OrangeReactorState.SPEAKING
        isListening -> OrangeReactorState.LISTENING
        isThinking -> OrangeReactorState.THINKING
        else -> OrangeReactorState.IDLE
    }

    val statusLabel = when {
        phase == StartupPhase.BOOT -> "IGNITING AM AI CORE"
        isSpeaking -> "AM AI SPEAKING"
        isListening && phase == StartupPhase.AWAITING_SINGLE_REPLY -> "LISTENING FOR YES / NO"
        isListening -> "LISTENING — SPEAK COMMAND"
        isThinking -> "PROCESSING COMMAND"
        else -> "CALM IDLE • READY"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("jarvis_startup_screen")
    ) {
        // Minimal Top Bar — Zero Clutter
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            if (bridgeState.status == PhoneBridgeConnectionStatus.CONNECTED) EmeraldOk else EmberGold,
                            CircleShape
                        )
                )
                Text(
                    text = "AM AI • JARVIS",
                    color = EmberGold.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            if (bridgeState.status == PhoneBridgeConnectionStatus.CONNECTED) {
                                EmeraldOk.copy(alpha = 0.14f)
                            } else {
                                EmberGold.copy(alpha = 0.10f)
                            },
                            RoundedCornerShape(50)
                        )
                        .border(
                            1.dp,
                            if (bridgeState.status == PhoneBridgeConnectionStatus.CONNECTED) {
                                EmeraldOk.copy(alpha = 0.55f)
                            } else {
                                EmberGold.copy(alpha = 0.40f)
                            },
                            RoundedCornerShape(50)
                        )
                        .clickable(onClick = onOpenPhoneBridgeDialog)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("startup_connect_phone_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Smartphone,
                        contentDescription = "Phone Pairing & Mirror",
                        tint = if (bridgeState.status == PhoneBridgeConnectionStatus.CONNECTED) EmeraldOk else EmberGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = when {
                            bridgeState.mirroringActive -> "Mirror Live"
                            bridgeState.status == PhoneBridgeConnectionStatus.CONNECTED -> "Phone Linked"
                            else -> "Connect Phone"
                        },
                        color = if (bridgeState.status == PhoneBridgeConnectionStatus.CONNECTED) EmeraldOk else EmberGold,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (onOpenAuthScreen != null || onOpenProfileScreen != null) {
                    val isSignedIn = !userDisplayName.isNullOrBlank()
                    Row(
                        modifier = Modifier
                            .background(EmberGold.copy(alpha = 0.12f), RoundedCornerShape(50))
                            .border(1.dp, EmberGold.copy(alpha = 0.40f), RoundedCornerShape(50))
                            .clickable {
                                if (isSignedIn) {
                                    onOpenProfileScreen?.invoke() ?: onOpenAuthScreen?.invoke()
                                } else {
                                    onOpenAuthScreen?.invoke() ?: onOpenProfileScreen?.invoke()
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("startup_auth_profile_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = if (isSignedIn) "User Info" else "Sign In",
                            tint = EmberGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isSignedIn) userDisplayName!!.substringBefore(' ').take(10) else "Sign In",
                            color = EmberGold,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                IconButton(
                    onClick = onInitializeJarvis,
                    modifier = Modifier
                        .size(40.dp)
                        .border(1.dp, EmberGold.copy(alpha = 0.35f), CircleShape)
                        .testTag("bypass_scan_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Dashboard,
                        contentDescription = "Open Dashboard",
                        tint = EmberGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Center Orange-Golden Holographic Reactor + Spoken Permission Buttons + Voice Trigger
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 68.dp),
            contentAlignment = Alignment.Center
        ) {
            val reactorDp = if (maxWidth > 600.dp) 340.dp else 270.dp

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                OrangeGoldenReactorCanvas(
                    state = reactorState,
                    audioLevel = audioLevel,
                    statusLabel = statusLabel,
                    reactorSize = reactorDp,
                    onClick = {
                        if (isListening || isSpeaking) onStopVoiceCommand() else onActivateVoiceCommand()
                    }
                )

                if (showPromptCard) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_permission_prompt")
                    ) {
                        Text(
                            text = "\"${personalizedGreeting.ifBlank { STARTUP_DASHBOARD_GREETING }}\"",
                            color = Color(0xFFFEF3C7),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    phase = StartupPhase.IDLE
                                    onInitializeJarvis()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmberGold,
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("authenticate_system_btn")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "YES — OPEN",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.8.sp
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    showPromptCard = false
                                    phase = StartupPhase.IDLE
                                    onStayIdle()
                                },
                                border = BorderStroke(1.dp, EmberGold.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = EmberGold),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("stay_here_btn")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "NO — STAY",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp
                                )
                            }
                        }
                    }
                }

                // Persistent Voice Activation Control
                OutlinedButton(
                    onClick = {
                        if (isListening || isSpeaking) onStopVoiceCommand() else onActivateVoiceCommand()
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isListening) Color(0xFFFDE68A) else EmberGold.copy(alpha = 0.5f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isListening) EmberGold.copy(alpha = 0.16f) else Color.Black,
                        contentColor = Color(0xFFFEF3C7)
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("enter_voice_mode_btn")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Speak or say Hey AM AI",
                        tint = EmberGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isListening) "LISTENING — TAP TO STOP" else "SPEAK OR SAY \"HEY AM AI\"",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )
                }

                val bannerText = transcript?.takeIf { it.isNotBlank() }?.let { "“$it”" } ?: lastCommandFeedback
                if (!bannerText.isNullOrBlank()) {
                    Text(
                        text = bannerText,
                        color = EmberGold.copy(alpha = 0.9f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .background(EmberGold.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                            .border(1.dp, EmberGold.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("startup_voice_feedback")
                    )
                }
            }
        }

        // Bottom subtle language/wake hint
        Text(
            text = "ENGLISH • HINDI • HINGLISH • SAY \"HEY AM AI\" OR TAP MIC",
            color = EmberGold.copy(alpha = 0.50f),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.4.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        )
    }
}
