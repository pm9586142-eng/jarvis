package com.example.phone

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.example.voice.AppLaunchEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class BluetoothDeviceItem(
    val name: String,
    val address: String,
    val typeLabel: String,
    val bonded: Boolean,
    val connected: Boolean = false,
    val rssi: Int? = null
)

data class BluetoothBridgeUiState(
    val bluetoothSupported: Boolean = true,
    val bluetoothEnabled: Boolean = false,
    val permissionsGranted: Boolean = false,
    val isScanning: Boolean = false,
    val isBleAdvertising: Boolean = false,
    val connectedWebHostName: String? = null,
    val bondedDevices: List<BluetoothDeviceItem> = emptyList(),
    val nearbyDevices: List<BluetoothDeviceItem> = emptyList(),
    val statusMessage: String? = null,
    val error: String? = null
)

sealed class BleIncomingMessage {
    data class PairRequest(
        val pairingCode: String,
        val sessionId: String?,
        val baseUrl: String?
    ) : BleIncomingMessage()

    data class CommandRequest(
        val intent: String,
        val rawText: String,
        val entity: AppLaunchEntity?
    ) : BleIncomingMessage()
}

/**
 * Unified Android Bluetooth subsystem:
 * 1) Nearby BLE + Classic Bluetooth scanner & paired device manager
 * 2) Web Bluetooth GATT peripheral (BluetoothGattServer + BluetoothLeAdvertiser)
 *    allowing AM AI Web desktop browsers to pair and dispatch offline commands over BLE.
 */
class BluetoothBridgeManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onIncomingBlePairing: (pairingCode: String, sessionId: String?, baseUrl: String?) -> Unit,
    private val onIncomingBleCommand: (intent: String, rawText: String, entity: AppLaunchEntity?) -> PhoneExecutionResult
) {
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _state = MutableStateFlow(
        BluetoothBridgeUiState(
            bluetoothSupported = adapter != null,
            bluetoothEnabled = adapter?.isEnabled == true
        )
    )
    val state: StateFlow<BluetoothBridgeUiState> = _state.asStateFlow()

    private val lineBuffers = ConcurrentHashMap<String, StringBuilder>()
    private var scanJob: Job? = null
    private var bleScanner: BluetoothLeScanner? = null
    private var bleScanCallback: ScanCallback? = null
    private var bleAdvertiser: BluetoothLeAdvertiser? = null
    private var advertiseCallback: AdvertiseCallback? = null
    private var gattServer: BluetoothGattServer? = null
    private var infoCharacteristic: BluetoothGattCharacteristic? = null
    private var activeClientGatt: BluetoothGatt? = null
    private var subscribedWebDevice: BluetoothDevice? = null
    private var receiverRegistered = false

    private val btReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    refreshState()
                }
                BluetoothDevice.ACTION_FOUND -> {
                    if (!hasConnectPermission()) return
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    if (device != null) {
                        upsertNearbyDevice(device, rssi, fallbackType = "Classic BT")
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    if (_state.value.isScanning && bleScanCallback == null) {
                        _state.value = _state.value.copy(
                            isScanning = false,
                            statusMessage = "Bluetooth scan finished."
                        )
                    }
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    refreshState()
                }
            }
        }
    }

    init {
        registerReceiverIfNeeded()
        refreshState()
    }

    private fun registerReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(btReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(btReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    private fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun hasAdvertisePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshState() {
        val currentAdapter = adapter
        if (currentAdapter == null) {
            _state.value = _state.value.copy(
                bluetoothSupported = false,
                bluetoothEnabled = false,
                permissionsGranted = false,
                error = "Bluetooth hardware is not available on this device."
            )
            return
        }

        val permsOk = hasScanPermission() && hasConnectPermission()
        val enabled = runCatching { currentAdapter.isEnabled }.getOrDefault(false)
        val bonded = if (hasConnectPermission()) {
            runCatching {
                val connectedGattAddresses = bluetoothManager
                    ?.getConnectedDevices(BluetoothProfile.GATT)
                    ?.map { it.address }
                    ?.toSet()
                    .orEmpty()
                currentAdapter.bondedDevices.orEmpty().map { dev ->
                    BluetoothDeviceItem(
                        name = dev.name?.ifBlank { null } ?: "Unknown Device",
                        address = dev.address,
                        typeLabel = deviceTypeLabel(dev.type),
                        bonded = true,
                        connected = connectedGattAddresses.contains(dev.address)
                    )
                }.sortedBy { it.name.lowercase() }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        _state.value = _state.value.copy(
            bluetoothSupported = true,
            bluetoothEnabled = enabled,
            permissionsGranted = permsOk,
            bondedDevices = bonded,
            error = if (!enabled) null else _state.value.error
        )
    }

    @SuppressLint("MissingPermission")
    fun startNearbyScan() {
        val currentAdapter = adapter
        if (currentAdapter == null) {
            _state.value = _state.value.copy(error = "Bluetooth is unsupported on this hardware.")
            return
        }
        if (!hasScanPermission() || !hasConnectPermission()) {
            _state.value = _state.value.copy(
                permissionsGranted = false,
                error = "Grant Nearby Bluetooth permission to scan nearby devices."
            )
            return
        }
        if (!currentAdapter.isEnabled) {
            _state.value = _state.value.copy(
                bluetoothEnabled = false,
                error = "Turn on Bluetooth first to scan nearby devices."
            )
            return
        }

        stopNearbyScan(updateMsg = false)
        _state.value = _state.value.copy(
            isScanning = true,
            nearbyDevices = emptyList(),
            statusMessage = "Scanning nearby Bluetooth & BLE devices...",
            error = null
        )

        // Start Classic inquiry if available
        runCatching {
            if (currentAdapter.isDiscovering) currentAdapter.cancelDiscovery()
            currentAdapter.startDiscovery()
        }

        // Start BLE scanner
        val scanner = currentAdapter.bluetoothLeScanner
        bleScanner = scanner
        if (scanner != null) {
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    if (!hasConnectPermission()) return
                    upsertNearbyDevice(result.device, result.rssi, fallbackType = "BLE")
                }

                override fun onBatchScanResults(results: MutableList<ScanResult>) {
                    if (!hasConnectPermission()) return
                    results.forEach { upsertNearbyDevice(it.device, it.rssi, fallbackType = "BLE") }
                }

                override fun onScanFailed(errorCode: Int) {
                    _state.value = _state.value.copy(
                        error = "BLE scan error ($errorCode)."
                    )
                }
            }
            bleScanCallback = callback
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            runCatching {
                scanner.startScan(null, settings, callback)
            }
        }

        scanJob = scope.launch(Dispatchers.Main) {
            delay(12_000)
            stopNearbyScan(updateMsg = true)
        }
    }

    @SuppressLint("MissingPermission")
    fun stopNearbyScan(updateMsg: Boolean = true) {
        scanJob?.cancel()
        scanJob = null
        if (hasScanPermission()) {
            runCatching {
                if (adapter?.isDiscovering == true) adapter.cancelDiscovery()
            }
            bleScanCallback?.let { cb ->
                runCatching { bleScanner?.stopScan(cb) }
            }
        }
        bleScanCallback = null
        if (updateMsg && _state.value.isScanning) {
            _state.value = _state.value.copy(
                isScanning = false,
                statusMessage = "Found ${_state.value.nearbyDevices.size} nearby Bluetooth device(s)."
            )
        } else {
            _state.value = _state.value.copy(isScanning = false)
        }
    }

    @SuppressLint("MissingPermission")
    fun pairOrConnectDevice(address: String) {
        val currentAdapter = adapter ?: return
        if (!hasConnectPermission()) {
            _state.value = _state.value.copy(error = "Bluetooth Connect permission required.")
            return
        }
        stopNearbyScan(updateMsg = false)
        runCatching {
            val device = currentAdapter.getRemoteDevice(address)
            val label = device.name?.ifBlank { null } ?: address
            if (device.bondState == BluetoothDevice.BOND_NONE) {
                val initiated = device.createBond()
                _state.value = _state.value.copy(
                    statusMessage = if (initiated) {
                        "Pairing request sent to $label. Confirm on both devices if prompted."
                    } else {
                        "Unable to initiate bonding with $label. Try Android Bluetooth Settings."
                    }
                )
            } else {
                runCatching { activeClientGatt?.close() }
                val gattCallback = object : BluetoothGattCallback() {
                    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                        if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                            _state.value = _state.value.copy(
                                statusMessage = "Connected GATT link with $label.",
                                error = null
                            )
                            refreshState()
                        } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                            runCatching { gatt.close() }
                            if (activeClientGatt === gatt) {
                                activeClientGatt = null
                            }
                            _state.value = _state.value.copy(
                                statusMessage = if (status != BluetoothGatt.GATT_SUCCESS) {
                                    "Bluetooth connection ended with $label (status $status)."
                                } else {
                                    "Disconnected from $label."
                                }
                            )
                            refreshState()
                        }
                    }
                }
                activeClientGatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
                } else {
                    device.connectGatt(context, false, gattCallback)
                }
                _state.value = _state.value.copy(
                    statusMessage = "Connecting to $label..."
                )
            }
        }.onFailure { err ->
            _state.value = _state.value.copy(error = "Bluetooth connect failed: ${err.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectDevice(address: String) {
        if (!hasConnectPermission()) return
        val active = activeClientGatt
        if (active != null && active.device?.address == address) {
            runCatching {
                active.disconnect()
                active.close()
            }
            activeClientGatt = null
            _state.value = _state.value.copy(statusMessage = "Disconnected GATT device ($address).")
            refreshState()
        } else {
            // System-managed A2DP/HFP audio connections are controlled in Android Bluetooth settings
            PhonePermissionManager.openBluetoothSettings(context)
            _state.value = _state.value.copy(
                statusMessage = "Opened Android Bluetooth Settings to manage audio/profile connection."
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun setBleDiscoverable(enabled: Boolean) {
        if (!enabled) {
            stopBlePeripheral()
            _state.value = _state.value.copy(
                isBleAdvertising = false,
                connectedWebHostName = null,
                statusMessage = "BLE Desktop Link advertising stopped."
            )
            return
        }

        val currentAdapter = adapter
        if (currentAdapter == null || !currentAdapter.isEnabled) {
            _state.value = _state.value.copy(
                error = "Enable Bluetooth on this phone before starting BLE Desktop Link."
            )
            return
        }
        if (!hasAdvertisePermission() || !hasConnectPermission()) {
            _state.value = _state.value.copy(
                error = "Grant Bluetooth Advertise & Connect permissions to accept Web Bluetooth links."
            )
            return
        }

        startBlePeripheral()
    }

    @SuppressLint("MissingPermission")
    private fun startBlePeripheral() {
        stopBlePeripheral()
        val mgr = bluetoothManager ?: return
        val adv = adapter?.bluetoothLeAdvertiser
        if (adv == null) {
            _state.value = _state.value.copy(
                error = "BLE Peripheral Advertising is not supported by this phone's Bluetooth chipset."
            )
            return
        }

        val serverCallback = object : BluetoothGattServerCallback() {
            override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
                val hostLabel = runCatching { device.name }.getOrNull()?.ifBlank { null } ?: device.address
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    _state.value = _state.value.copy(
                        connectedWebHostName = hostLabel,
                        statusMessage = "Web Bluetooth connected: $hostLabel",
                        error = null
                    )
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    lineBuffers.remove(device.address)
                    if (subscribedWebDevice?.address == device.address) {
                        subscribedWebDevice = null
                    }
                    _state.value = _state.value.copy(
                        connectedWebHostName = null,
                        statusMessage = "Web Bluetooth disconnected."
                    )
                }
            }

            override fun onCharacteristicReadRequest(
                device: BluetoothDevice,
                requestId: Int,
                offset: Int,
                characteristic: BluetoothGattCharacteristic
            ) {
                if (characteristic.uuid == AM_AI_BLE_INFO_CHAR_UUID) {
                    val infoJson = JSONObject().apply {
                        put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                        put("deviceModel", Build.MODEL ?: "Android")
                        put("androidVersion", Build.VERSION.RELEASE ?: "")
                    }.toString().toByteArray(StandardCharsets.UTF_8)
                    val slice = if (offset < infoJson.size) {
                        infoJson.copyOfRange(offset, infoJson.size)
                    } else {
                        ByteArray(0)
                    }
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice)
                } else {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, null)
                }
            }

            override fun onDescriptorWriteRequest(
                device: BluetoothDevice,
                requestId: Int,
                descriptor: BluetoothGattDescriptor,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray?
            ) {
                if (descriptor.uuid == CCCD_UUID) {
                    subscribedWebDevice = if (
                        value != null &&
                        value.contentEquals(BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE)
                    ) {
                        null
                    } else {
                        device
                    }
                }
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
                }
            }

            override fun onCharacteristicWriteRequest(
                device: BluetoothDevice,
                requestId: Int,
                characteristic: BluetoothGattCharacteristic,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray?
            ) {
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
                }
                if (characteristic.uuid != AM_AI_BLE_PAIRING_CHAR_UUID || value == null) return

                val buffer = lineBuffers.getOrPut(device.address) { StringBuilder() }
                val lines = appendChunkAndDrainLines(buffer, value)
                for (line in lines) {
                    when (val msg = parseBleLineMessage(line)) {
                        is BleIncomingMessage.PairRequest -> {
                            _state.value = _state.value.copy(
                                statusMessage = "Received Web Bluetooth pairing code ${msg.pairingCode} — linking..."
                            )
                            notifyWebHost("Pairing with code ${msg.pairingCode}...")
                            scope.launch(Dispatchers.Main) {
                                onIncomingBlePairing(msg.pairingCode, msg.sessionId, msg.baseUrl)
                            }
                        }
                        is BleIncomingMessage.CommandRequest -> {
                            scope.launch(Dispatchers.Main) {
                                val res = onIncomingBleCommand(msg.intent, msg.rawText, msg.entity)
                                _state.value = _state.value.copy(statusMessage = "BLE Cmd: ${res.message}")
                                notifyWebHost(res.message)
                            }
                        }
                        null -> Unit
                    }
                }
            }
        }

        val server = mgr.openGattServer(context, serverCallback)
        if (server == null) {
            _state.value = _state.value.copy(error = "Unable to open BLE GATT Server.")
            return
        }

        val service = BluetoothGattService(
            AM_AI_BLE_SERVICE_UUID,
            BluetoothGattService.SERVICE_TYPE_PRIMARY
        )
        val writeChar = BluetoothGattCharacteristic(
            AM_AI_BLE_PAIRING_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        val infoChar = BluetoothGattCharacteristic(
            AM_AI_BLE_INFO_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ
        ).apply {
            addDescriptor(
                BluetoothGattDescriptor(
                    CCCD_UUID,
                    BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
                )
            )
        }
        service.addCharacteristic(writeChar)
        service.addCharacteristic(infoChar)
        server.addService(service)

        gattServer = server
        infoCharacteristic = infoChar
        bleAdvertiser = adv

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(true)
            .setTimeout(0)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(ParcelUuid(AM_AI_BLE_SERVICE_UUID))
            .build()

        val scanResp = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .build()

        val cb = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                _state.value = _state.value.copy(
                    isBleAdvertising = true,
                    statusMessage = "BLE Discoverable! Click 'CONNECT VIA BLUETOOTH' in AM AI Web.",
                    error = null
                )
            }

            override fun onStartFailure(errorCode: Int) {
                stopBlePeripheral()
                _state.value = _state.value.copy(
                    isBleAdvertising = false,
                    error = "BLE advertising failed (code $errorCode)."
                )
            }
        }
        advertiseCallback = cb
        runCatching {
            adv.startAdvertising(settings, data, scanResp, cb)
        }.onFailure { err ->
            _state.value = _state.value.copy(
                isBleAdvertising = false,
                error = "Unable to start BLE advertising: ${err.message}"
            )
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun notifyWebHost(message: String) {
        val device = subscribedWebDevice ?: return
        val server = gattServer ?: return
        val infoChar = infoCharacteristic ?: return
        if (!hasConnectPermission()) return
        val payload = message.take(180).toByteArray(StandardCharsets.UTF_8)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                server.notifyCharacteristicChanged(device, infoChar, false, payload)
            } else {
                infoChar.value = payload
                server.notifyCharacteristicChanged(device, infoChar, false)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopBlePeripheral() {
        advertiseCallback?.let { cb ->
            if (hasAdvertisePermission()) {
                runCatching { bleAdvertiser?.stopAdvertising(cb) }
            }
        }
        advertiseCallback = null
        if (hasConnectPermission()) {
            runCatching { gattServer?.close() }
        } else {
            runCatching { gattServer?.close() }
        }
        gattServer = null
        infoCharacteristic = null
        subscribedWebDevice = null
        lineBuffers.clear()
    }

    @SuppressLint("MissingPermission")
    private fun upsertNearbyDevice(device: BluetoothDevice, rssi: Int?, fallbackType: String) {
        val name = runCatching { device.name }.getOrNull()?.ifBlank { null } ?: "Unnamed ($fallbackType)"
        val addr = device.address ?: return
        val type = runCatching { deviceTypeLabel(device.type) }.getOrDefault(fallbackType)
        val bonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)

        _state.update { state ->
            val current = state.nearbyDevices.toMutableList()
            val idx = current.indexOfFirst { it.address == addr }
            val item = BluetoothDeviceItem(
                name = name,
                address = addr,
                typeLabel = type,
                bonded = bonded,
                rssi = rssi
            )
            if (idx >= 0) {
                current[idx] = item
            } else {
                current.add(item)
            }
            current.sortWith(compareByDescending<BluetoothDeviceItem> { it.bonded }.thenByDescending { it.rssi ?: -999 })
            state.copy(nearbyDevices = current)
        }
    }

    private fun deviceTypeLabel(type: Int): String {
        return when (type) {
            BluetoothDevice.DEVICE_TYPE_LE -> "BLE"
            BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Classic"
            BluetoothDevice.DEVICE_TYPE_DUAL -> "Dual BT/BLE"
            else -> "Bluetooth"
        }
    }

    fun release() {
        stopNearbyScan(updateMsg = false)
        stopBlePeripheral()
        runCatching { activeClientGatt?.close() }
        activeClientGatt = null
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(btReceiver) }
            receiverRegistered = false
        }
    }

    companion object {
        val AM_AI_BLE_SERVICE_UUID: UUID = UUID.fromString("9a7c0001-4e6f-4d28-a6b0-1c8e2b5a4e00")
        val AM_AI_BLE_PAIRING_CHAR_UUID: UUID = UUID.fromString("9a7c0002-4e6f-4d28-a6b0-1c8e2b5a4e00")
        val AM_AI_BLE_INFO_CHAR_UUID: UUID = UUID.fromString("9a7c0003-4e6f-4d28-a6b0-1c8e2b5a4e00")
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        fun appendChunkAndDrainLines(
            buffer: StringBuilder,
            chunkBytes: ByteArray,
            maxBufferBytes: Int = 4096
        ): List<String> {
            val chunkStr = String(chunkBytes, StandardCharsets.UTF_8)
            buffer.append(chunkStr)
            if (buffer.length > maxBufferBytes) {
                buffer.clear()
                return emptyList()
            }
            val lines = mutableListOf<String>()
            while (true) {
                val nl = buffer.indexOf("\n")
                if (nl < 0) break
                val line = buffer.substring(0, nl).trim()
                buffer.delete(0, nl + 1)
                if (line.isNotEmpty()) lines.add(line)
            }
            return lines
        }

        fun parseBleLineMessage(rawLine: String): BleIncomingMessage? {
            val clean = rawLine.trim()
            if (!clean.startsWith("{")) return null
            val json = runCatching { JSONObject(clean) }.getOrNull() ?: return null
            val t = json.optString("t", "").uppercase()
            return when {
                t == "PAIR" || json.optString("type") == "AM_AI_PHONE_PAIR" -> {
                    val code = json.optString("c", json.optString("pairingCode", "")).trim()
                    if (code.length != 6) return null
                    val sid = json.optString("s", json.optString("sessionId", "")).trim().ifBlank { null }
                    val url = json.optString("u", json.optString("baseUrl", "")).trim().ifBlank { null }
                    BleIncomingMessage.PairRequest(pairingCode = code, sessionId = sid, baseUrl = url)
                }
                t == "CMD" -> {
                    val intent = json.optString("intent", "").trim()
                    val rawText = json.optString("rawText", "").trim()
                    if (intent.isBlank() && rawText.isBlank()) return null
                    val entityObj = json.optJSONObject("entity")
                    val entity = if (entityObj != null) {
                        val pkgs = buildList {
                            val arr: JSONArray? = entityObj.optJSONArray("androidPackages")
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                                }
                            }
                        }
                        AppLaunchEntity(
                            appKey = entityObj.optString("appKey", ""),
                            displayName = entityObj.optString("displayName", ""),
                            androidPackages = pkgs,
                            intentAction = entityObj.optString("intentAction", "").ifBlank { null }
                        )
                    } else null
                    BleIncomingMessage.CommandRequest(intent = intent, rawText = rawText, entity = entity)
                }
                else -> null
            }
        }
    }
}
