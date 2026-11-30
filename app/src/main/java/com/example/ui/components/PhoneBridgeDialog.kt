package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.phone.PhoneBridgeConnectionStatus
import com.example.phone.PhoneBridgeUiState

private val GoldAccent = Color(0xFFFFB020)
private val EmeraldOk = Color(0xFF34D399)
private val AlertCoral = Color(0xFFFB7185)

@Composable
fun PhoneBridgeDialog(
    bridgeState: PhoneBridgeUiState,
    defaultServerUrl: String,
    onDismiss: () -> Unit,
    onPair: (codeOrQr: String, serverUrl: String) -> Unit,
    onDisconnect: () -> Unit,
    onRequestScreenMirror: () -> Unit,
    onStopScreenMirror: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
    var serverUrlInput by remember(bridgeState.serverUrl, defaultServerUrl) {
        mutableStateOf(bridgeState.serverUrl.ifBlank { defaultServerUrl })
    }
    var pairingInput by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0A0A0C),
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("android_phone_bridge_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Smartphone,
                            contentDescription = "Android Phone Link",
                            tint = GoldAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "AM AI PHONE LINK",
                            color = GoldAccent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFCBD5E1))
                    }
                }

                // Connection status pill
                val (statusText, statusColor) = when (bridgeState.status) {
                    PhoneBridgeConnectionStatus.CONNECTED -> "CONNECTED TO DESKTOP" to EmeraldOk
                    PhoneBridgeConnectionStatus.PAIRING -> "PAIRING..." to GoldAccent
                    PhoneBridgeConnectionStatus.RECONNECTING -> "RECONNECTING..." to GoldAccent
                    PhoneBridgeConnectionStatus.ERROR -> "ERROR" to AlertCoral
                    PhoneBridgeConnectionStatus.DISCONNECTED -> "DISCONNECTED" to Color(0xFF94A3B8)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF121216), RoundedCornerShape(12.dp))
                        .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    if (bridgeState.mirroringActive) {
                        Text(
                            text = "MIRROR LIVE",
                            color = EmeraldOk,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                bridgeState.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                    Text(
                        text = err,
                        color = AlertCoral,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                bridgeState.lastCommandFeedback?.takeIf { it.isNotBlank() }?.let { fb ->
                    Text(
                        text = fb,
                        color = Color(0xFFFDE68A),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (bridgeState.status != PhoneBridgeConnectionStatus.CONNECTED) {
                    OutlinedTextField(
                        value = serverUrlInput,
                        onValueChange = { serverUrlInput = it },
                        label = { Text("AM AI Desktop URL", fontSize = 11.sp) },
                        placeholder = { Text("https://... or http://192.168.1.10:8787", fontSize = 11.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldAccent,
                            unfocusedBorderColor = GoldAccent.copy(alpha = 0.35f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color(0xFFE2E8F0)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phone_bridge_url_input")
                    )

                    OutlinedTextField(
                        value = pairingInput,
                        onValueChange = { pairingInput = it },
                        label = { Text("6-Digit Pairing Code or QR Payload", fontSize = 11.sp) },
                        placeholder = { Text("Enter 6-digit code from AM AI Web", fontSize = 11.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldAccent,
                            unfocusedBorderColor = GoldAccent.copy(alpha = 0.35f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color(0xFFE2E8F0)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phone_bridge_code_input")
                    )

                    Button(
                        onClick = { onPair(pairingInput, serverUrlInput) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldAccent,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("phone_bridge_pair_btn")
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("CONNECT PHONE", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                } else {
                    // Screen Mirroring Toggle (explicit MediaProjection consent)
                    if (!bridgeState.mirroringActive) {
                        Button(
                            onClick = onRequestScreenMirror,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldAccent,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("phone_start_mirror_btn")
                        ) {
                            Icon(Icons.Default.ScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("SHARE PHONE SCREEN", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onStopScreenMirror,
                            border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCoral),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("phone_stop_mirror_btn")
                        ) {
                            Icon(Icons.Default.StopScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("STOP SCREEN SHARING", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                    }

                    // Disconnect Desktop Link
                    OutlinedButton(
                        onClick = onDisconnect,
                        border = BorderStroke(1.dp, Color(0xFF475569)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE2E8F0)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("phone_disconnect_btn")
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("DISCONNECT DESKTOP", fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    }
                }

                // Optional Accessibility Service toggle row (never silently enabled)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF121216), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.AccessibilityNew,
                                contentDescription = null,
                                tint = if (bridgeState.accessibilityEnabled) EmeraldOk else GoldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Accessibility Control (Optional)",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = if (bridgeState.accessibilityEnabled) "ENABLED" else "OFF",
                            color = if (bridgeState.accessibilityEnabled) EmeraldOk else Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Text(
                        text = "Required by Android only for global 'Go back' and 'Recent apps' commands. Launching apps, Home, Camera, and Settings work without it.",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                    OutlinedButton(
                        onClick = onOpenAccessibilitySettings,
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (bridgeState.accessibilityEnabled) "MANAGE ACCESSIBILITY SERVICE" else "ENABLE IN ANDROID SETTINGS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
