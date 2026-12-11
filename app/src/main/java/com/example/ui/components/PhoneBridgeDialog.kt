package com.example.ui.components

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.ScreenShare
import androidx.compose.material.icons.automirrored.filled.StopScreenShare
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiFind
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.phone.BluetoothBridgeUiState
import com.example.phone.BluetoothDeviceItem
import com.example.phone.DiscoveredAmServer
import com.example.phone.PhoneBridgeConnectionStatus
import com.example.phone.PhoneBridgeUiState
import com.example.phone.PhonePermissionManager
import com.example.phone.WifiDiscoveryUiState

private val GoldAccent = Color(0xFFFFB020)
private val CyanAccent = Color(0xFF00E5FF)
private val SkyAccent = Color(0xFF38BDF8)
private val EmeraldOk = Color(0xFF34D399)
private val AlertCoral = Color(0xFFFB7185)

@Composable
fun PhoneBridgeDialog(
    bridgeState: PhoneBridgeUiState,
    defaultServerUrl: String,
    wifiState: WifiDiscoveryUiState = WifiDiscoveryUiState(),
    bluetoothState: BluetoothBridgeUiState = BluetoothBridgeUiState(),
    initialTab: Int = 0,
    isFindRingActive: Boolean = false,
    onStopFindRing: () -> Unit = {},
    onDismiss: () -> Unit,
    onPair: (codeOrQr: String, serverUrl: String) -> Unit,
    onDisconnect: () -> Unit,
    onRequestScreenMirror: () -> Unit,
    onStopScreenMirror: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onStartWifiScan: () -> Unit = {},
    onStopWifiScan: () -> Unit = {},
    onOpenWifiPanel: () -> Unit = {},
    onStartBluetoothScan: () -> Unit = {},
    onStopBluetoothScan: () -> Unit = {},
    onPairOrConnectBluetooth: (address: String) -> Unit = {},
    onDisconnectBluetooth: (address: String) -> Unit = {},
    onToggleBleDiscoverable: (Boolean) -> Unit = {},
    onOpenBluetoothSettings: () -> Unit = {},
    onPermissionsUpdated: () -> Unit = {}
) {
    Dialog(onDismissRequest = onDismiss) {
        PhoneBridgeDialogSurface(
            bridgeState = bridgeState,
            defaultServerUrl = defaultServerUrl,
            wifiState = wifiState,
            bluetoothState = bluetoothState,
            initialTab = initialTab,
            isFindRingActive = isFindRingActive,
            onStopFindRing = onStopFindRing,
            onDismiss = onDismiss,
            onPair = onPair,
            onDisconnect = onDisconnect,
            onRequestScreenMirror = onRequestScreenMirror,
            onStopScreenMirror = onStopScreenMirror,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onStartWifiScan = onStartWifiScan,
            onStopWifiScan = onStopWifiScan,
            onOpenWifiPanel = onOpenWifiPanel,
            onStartBluetoothScan = onStartBluetoothScan,
            onStopBluetoothScan = onStopBluetoothScan,
            onPairOrConnectBluetooth = onPairOrConnectBluetooth,
            onDisconnectBluetooth = onDisconnectBluetooth,
            onToggleBleDiscoverable = onToggleBleDiscoverable,
            onOpenBluetoothSettings = onOpenBluetoothSettings,
            onPermissionsUpdated = onPermissionsUpdated
        )
    }
}

@Composable
fun PhoneBridgeDialogSurface(
    bridgeState: PhoneBridgeUiState,
    defaultServerUrl: String,
    wifiState: WifiDiscoveryUiState = WifiDiscoveryUiState(),
    bluetoothState: BluetoothBridgeUiState = BluetoothBridgeUiState(),
    initialTab: Int = 0,
    isFindRingActive: Boolean = false,
    onStopFindRing: () -> Unit = {},
    onDismiss: () -> Unit,
    onPair: (codeOrQr: String, serverUrl: String) -> Unit,
    onDisconnect: () -> Unit,
    onRequestScreenMirror: () -> Unit,
    onStopScreenMirror: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onStartWifiScan: () -> Unit = {},
    onStopWifiScan: () -> Unit = {},
    onOpenWifiPanel: () -> Unit = {},
    onStartBluetoothScan: () -> Unit = {},
    onStopBluetoothScan: () -> Unit = {},
    onPairOrConnectBluetooth: (address: String) -> Unit = {},
    onDisconnectBluetooth: (address: String) -> Unit = {},
    onToggleBleDiscoverable: (Boolean) -> Unit = {},
    onOpenBluetoothSettings: () -> Unit = {},
    onPermissionsUpdated: () -> Unit = {}
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var serverUrlInput by remember {
        mutableStateOf(bridgeState.serverUrl.ifBlank { defaultServerUrl })
    }
    LaunchedEffect(bridgeState.serverUrl, defaultServerUrl) {
        if (serverUrlInput.isBlank()) {
            val candidate = bridgeState.serverUrl.ifBlank { defaultServerUrl }
            if (candidate.isNotBlank()) serverUrlInput = candidate
        }
    }
    var pairingInput by remember { mutableStateOf("") }

    val connectivityPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        onPermissionsUpdated()
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        onPermissionsUpdated()
    }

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
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFCBD5E1))
                    }
                }

                // 3-Tab Mode Selector: PAIRING | WI-FI LAN | BLUETOOTH
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DialogTabChip(
                        label = "PAIRING",
                        selected = selectedTab == 0,
                        accent = GoldAccent,
                        testTag = "phone_bridge_tab_pairing",
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = 0 }
                    )
                    DialogTabChip(
                        label = "WI-FI LAN",
                        selected = selectedTab == 1,
                        accent = CyanAccent,
                        testTag = "phone_bridge_tab_wifi",
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = 1 }
                    )
                    DialogTabChip(
                        label = "BLUETOOTH",
                        selected = selectedTab == 2,
                        accent = SkyAccent,
                        testTag = "phone_bridge_tab_bluetooth",
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = 2 }
                    )
                }

                if (isFindRingActive) {
                    Button(
                        onClick = onStopFindRing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AlertCoral,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("phone_stop_find_ring_btn")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop phone ring", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "STOP FIND MY PHONE RING",
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                }

                when (selectedTab) {
                    0 -> PairingTabContent(
                        bridgeState = bridgeState,
                        serverUrlInput = serverUrlInput,
                        onServerUrlChange = { serverUrlInput = it },
                        pairingInput = pairingInput,
                        onPairingInputChange = { pairingInput = it },
                        onPair = onPair,
                        onDisconnect = onDisconnect,
                        onRequestScreenMirror = onRequestScreenMirror,
                        onStopScreenMirror = onStopScreenMirror,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings
                    )
                    1 -> WifiLanTabContent(
                        wifiState = wifiState,
                        activeServerUrl = serverUrlInput,
                        onStartScan = onStartWifiScan,
                        onStopScan = onStopWifiScan,
                        onOpenWifiPanel = onOpenWifiPanel,
                        onSelectServer = { server ->
                            serverUrlInput = server.url
                            selectedTab = 0
                        }
                    )
                    2 -> BluetoothTabContent(
                        bluetoothState = bluetoothState,
                        onRequestPermissions = {
                            connectivityPermissionLauncher.launch(
                                PhonePermissionManager.requiredBluetoothPermissions()
                            )
                        },
                        onRequestEnableBluetooth = {
                            runCatching {
                                enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                            }.onFailure {
                                onOpenBluetoothSettings()
                            }
                        },
                        onToggleBleDiscoverable = onToggleBleDiscoverable,
                        onStartScan = onStartBluetoothScan,
                        onStopScan = onStopBluetoothScan,
                        onPairOrConnect = onPairOrConnectBluetooth,
                        onDisconnectDevice = onDisconnectBluetooth,
                        onOpenBluetoothSettings = onOpenBluetoothSettings
                    )
            }
        }
    }
}

@Composable
private fun DialogTabChip(
    label: String,
    selected: Boolean,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent else Color(0xFF334155)
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) accent.copy(alpha = 0.16f) else Color(0xFF121216),
            contentColor = if (selected) accent else Color(0xFF94A3B8)
        ),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PairingTabContent(
    bridgeState: PhoneBridgeUiState,
    serverUrlInput: String,
    onServerUrlChange: (String) -> Unit,
    pairingInput: String,
    onPairingInputChange: (String) -> Unit,
    onPair: (codeOrQr: String, serverUrl: String) -> Unit,
    onDisconnect: () -> Unit,
    onRequestScreenMirror: () -> Unit,
    onStopScreenMirror: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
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
            onValueChange = onServerUrlChange,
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
            onValueChange = onPairingInputChange,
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

        val isPairing = bridgeState.status == PhoneBridgeConnectionStatus.PAIRING
        Button(
            onClick = { onPair(pairingInput, serverUrlInput) },
            enabled = !isPairing,
            colors = ButtonDefaults.buttonColors(
                containerColor = GoldAccent,
                contentColor = Color.Black,
                disabledContainerColor = GoldAccent.copy(alpha = 0.45f),
                disabledContentColor = Color.Black.copy(alpha = 0.7f)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("phone_bridge_pair_btn")
        ) {
            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isPairing) "PAIRING..." else "CONNECT PHONE",
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
    } else {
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
                Icon(Icons.AutoMirrored.Filled.ScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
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
                Icon(Icons.AutoMirrored.Filled.StopScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("STOP SCREEN SHARING", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }

        OutlinedButton(
            onClick = onDisconnect,
            border = BorderStroke(1.dp, Color(0xFF475569)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE2E8F0)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("phone_disconnect_btn")
        ) {
            Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("DISCONNECT DESKTOP", fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        }
    }

    // Optional Accessibility Service toggle row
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
            text = "Required by Android for remote screen tap/swipe from desktop, global 'Go back', and 'Recent apps'. App launch, clipboard sync, Find My Phone ring, Home, Camera, Wi-Fi, and Bluetooth work without it.",
            color = Color(0xFF94A3B8),
            fontSize = 11.sp
        )
        OutlinedButton(
            onClick = onOpenAccessibilitySettings,
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAccent),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text(
                text = if (bridgeState.accessibilityEnabled) "MANAGE ACCESSIBILITY SERVICE" else "ENABLE IN ANDROID SETTINGS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun WifiLanTabContent(
    wifiState: WifiDiscoveryUiState,
    activeServerUrl: String,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onOpenWifiPanel: () -> Unit,
    onSelectServer: (DiscoveredAmServer) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF121216), RoundedCornerShape(12.dp))
            .border(1.dp, CyanAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                Icon(Icons.Default.Wifi, contentDescription = "Wi-Fi Status", tint = CyanAccent, modifier = Modifier.size(16.dp))
                Text(
                    text = if (wifiState.wifiConnected) "WI-FI CONNECTED" else "WI-FI OFFLINE",
                    color = if (wifiState.wifiConnected) EmeraldOk else AlertCoral,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            wifiState.localIpAddress?.let { ip ->
                Text(
                    text = ip,
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Text(
            text = "Auto-discover AM AI Desktop running on the same Wi-Fi network via mDNS (_amai._tcp) or local subnet probe.",
            color = Color(0xFF94A3B8),
            fontSize = 11.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = if (wifiState.isScanning) onStopScan else onStartScan,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (wifiState.isScanning) AlertCoral else CyanAccent,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("wifi_scan_btn")
            ) {
                Icon(Icons.Default.WifiFind, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (wifiState.isScanning) "STOP SCAN" else "SCAN SAME WI-FI",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = onOpenWifiPanel,
                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanAccent),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("wifi_open_panel_btn")
            ) {
                Text("WI-FI PANEL", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    wifiState.error?.takeIf { it.isNotBlank() }?.let { err ->
        Text(text = err, color = AlertCoral, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }

    wifiState.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
        Text(text = msg, color = CyanAccent, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }

    if (wifiState.servers.isNotEmpty()) {
        Text(
            text = "DISCOVERED AM AI SERVERS",
            color = GoldAccent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        wifiState.servers.forEach { server ->
            val isSelected = activeServerUrl == server.url
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF121216), RoundedCornerShape(12.dp))
                    .border(
                        1.dp,
                        if (isSelected) EmeraldOk else Color(0xFF334155),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(10.dp)
                    .testTag("wifi_discovered_server_item"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = server.name,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${server.url} • ${server.source}",
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onSelectServer(server) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) EmeraldOk else GoldAccent,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (isSelected) "SELECTED" else "USE URL",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BluetoothTabContent(
    bluetoothState: BluetoothBridgeUiState,
    onRequestPermissions: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onToggleBleDiscoverable: (Boolean) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onPairOrConnect: (String) -> Unit,
    onDisconnectDevice: (String) -> Unit,
    onOpenBluetoothSettings: () -> Unit
) {
    if (!bluetoothState.bluetoothSupported) {
        Text(
            text = "Bluetooth hardware is unavailable on this device.",
            color = AlertCoral,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
        return
    }

    if (!bluetoothState.permissionsGranted) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF121216), RoundedCornerShape(12.dp))
                .border(1.dp, GoldAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Nearby Bluetooth permission is needed to scan devices, list paired gear, or advertise for Web Bluetooth pairing.",
                color = Color(0xFFCBD5E1),
                fontSize = 11.sp
            )
            Button(
                onClick = onRequestPermissions,
                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("bt_grant_permissions_btn")
            ) {
                Text("GRANT BLUETOOTH PERMISSIONS", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    } else if (!bluetoothState.bluetoothEnabled) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF121216), RoundedCornerShape(12.dp))
                .border(1.dp, SkyAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Bluetooth adapter is currently turned off.",
                color = Color(0xFFCBD5E1),
                fontSize = 11.sp
            )
            Button(
                onClick = onRequestEnableBluetooth,
                colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = Color.Black),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("bt_enable_adapter_btn")
            ) {
                Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("TURN ON BLUETOOTH", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // Web Bluetooth Desktop Link Card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF121216), RoundedCornerShape(12.dp))
            .border(
                1.dp,
                if (bluetoothState.isBleAdvertising || bluetoothState.connectedWebHostName != null) {
                    EmeraldOk.copy(alpha = 0.55f)
                } else {
                    SkyAccent.copy(alpha = 0.4f)
                },
                RoundedCornerShape(12.dp)
            )
            .padding(12.dp)
            .testTag("ble_discoverable_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                Icon(Icons.Default.Bluetooth, contentDescription = null, tint = SkyAccent, modifier = Modifier.size(16.dp))
                Text(
                    text = "WEB BLUETOOTH DESKTOP LINK",
                    color = SkyAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = when {
                    bluetoothState.connectedWebHostName != null -> "LINKED"
                    bluetoothState.isBleAdvertising -> "DISCOVERABLE"
                    else -> "IDLE"
                },
                color = if (bluetoothState.connectedWebHostName != null || bluetoothState.isBleAdvertising) EmeraldOk else Color(0xFF94A3B8),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }

        Text(
            text = bluetoothState.connectedWebHostName?.let {
                "Connected to $it over BLE GATT. Pairing handshakes & offline commands active."
            } ?: "Make this phone discoverable via BLE GATT so Chrome/Edge AM AI Web can pair & control your phone without typing codes.",
            color = Color(0xFF94A3B8),
            fontSize = 11.sp
        )

        Button(
            onClick = { onToggleBleDiscoverable(!bluetoothState.isBleAdvertising) },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (bluetoothState.isBleAdvertising) AlertCoral else SkyAccent,
                contentColor = Color.Black
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("ble_discoverable_btn")
        ) {
            Text(
                text = if (bluetoothState.isBleAdvertising) "STOP BLE DISCOVERABLE" else "ENABLE BLE LINK FOR WEB",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    bluetoothState.error?.takeIf { it.isNotBlank() }?.let { err ->
        Text(text = err, color = AlertCoral, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }

    bluetoothState.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
        Text(text = msg, color = SkyAccent, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }

    // Scanner Controls
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = if (bluetoothState.isScanning) onStopScan else onStartScan,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (bluetoothState.isScanning) AlertCoral else GoldAccent,
                contentColor = Color.Black
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("bt_scan_nearby_btn")
        ) {
            Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (bluetoothState.isScanning) "STOP SCAN" else "SCAN NEARBY BT",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        OutlinedButton(
            onClick = onOpenBluetoothSettings,
            border = BorderStroke(1.dp, SkyAccent.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = SkyAccent),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("bt_open_settings_btn")
        ) {
            Text("BT SETTINGS", fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (bluetoothState.nearbyDevices.isNotEmpty()) {
        Text(
            text = "NEARBY BLUETOOTH DEVICES",
            color = SkyAccent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        bluetoothState.nearbyDevices.take(12).forEach { dev ->
            BluetoothDeviceRow(
                device = dev,
                actionLabel = if (dev.bonded) "CONNECT" else "PAIR",
                accent = SkyAccent,
                onAction = { onPairOrConnect(dev.address) }
            )
        }
    }

    if (bluetoothState.bondedDevices.isNotEmpty()) {
        Text(
            text = "PAIRED DEVICES",
            color = GoldAccent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        bluetoothState.bondedDevices.take(12).forEach { dev ->
            BluetoothDeviceRow(
                device = dev,
                actionLabel = if (dev.connected) "DISCONNECT" else "CONNECT",
                accent = if (dev.connected) AlertCoral else GoldAccent,
                onAction = {
                    if (dev.connected) onDisconnectDevice(dev.address) else onPairOrConnect(dev.address)
                }
            )
        }
    }
}

@Composable
private fun BluetoothDeviceRow(
    device: BluetoothDeviceItem,
    actionLabel: String,
    accent: Color,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF121216), RoundedCornerShape(12.dp))
            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = device.name,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildString {
                append(device.typeLabel)
                append(" • ")
                append(device.address)
                device.rssi?.let { append(" • ${it}dBm") }
                if (device.connected) append(" • Connected")
            }
            Text(
                text = meta,
                color = if (device.connected) EmeraldOk else Color(0xFF94A3B8),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
            onClick = onAction,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(actionLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
