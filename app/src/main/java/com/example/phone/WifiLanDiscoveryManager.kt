package com.example.phone

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import com.example.security.NetworkPolicyGuard.withNetworkPolicyGuard
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class DiscoveredAmServer(
    val name: String,
    val host: String,
    val port: Int,
    val url: String,
    val source: String,
    val mdnsActive: Boolean = false
)

data class WifiDiscoveryUiState(
    val wifiConnected: Boolean = false,
    val localIpAddress: String? = null,
    val isScanning: Boolean = false,
    val servers: List<DiscoveredAmServer> = emptyList(),
    val statusMessage: String? = null,
    val error: String? = null
)

/**
 * Discovers AM AI Web / Desktop servers on the same Wi-Fi LAN using:
 * 1) Android NsdManager mDNS discovery (_amai._tcp.) with MulticastLock
 * 2) Bounded parallel /24 subnet /api/health probe fallback when multicast is blocked
 */
class WifiLanDiscoveryManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(WifiDiscoveryUiState())
    val state: StateFlow<WifiDiscoveryUiState> = _state.asStateFlow()

    private val probeClient = OkHttpClient.Builder()
        .withNetworkPolicyGuard()
        .connectTimeout(300, TimeUnit.MILLISECONDS)
        .readTimeout(500, TimeUnit.MILLISECONDS)
        .build()

    private val nsdManager: NsdManager? =
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val resolveMutex = Mutex()
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var scanJob: Job? = null

    fun refreshWifiStatus() {
        val (connected, localIp) = inspectWifiNetwork()
        _state.value = _state.value.copy(
            wifiConnected = connected,
            localIpAddress = localIp,
            error = if (!connected) null else _state.value.error
        )
    }

    fun startDiscovery(preferredPort: Int = 8787) {
        val (connected, localIp) = inspectWifiNetwork()
        _state.value = _state.value.copy(
            wifiConnected = connected,
            localIpAddress = localIp,
            error = null
        )

        if (!connected && localIp.isNullOrBlank()) {
            _state.value = _state.value.copy(
                isScanning = false,
                statusMessage = null,
                error = "Connect this phone to Wi-Fi first to auto-discover AM AI on your local network."
            )
            return
        }

        stopDiscovery(clearScanningMsg = false)

        _state.value = _state.value.copy(
            isScanning = true,
            statusMessage = "Scanning Wi-Fi LAN (${localIp ?: "active"}) for AM AI servers...",
            error = null
        )

        acquireMulticastLock()
        startNsdDiscovery()

        scanJob = scope.launch(Dispatchers.IO) {
            try {
                if (!localIp.isNullOrBlank()) {
                    val ports = listOf(preferredPort, 8787, 8080, 3001, 3000)
                        .filter { it in 1..65535 }
                        .distinct()
                    val candidateIps = buildSubnetCandidateIps(localIp)
                    val semaphore = Semaphore(24)
                    val jobs = candidateIps.map { ip ->
                        async {
                            semaphore.withPermit {
                                for (port in ports) {
                                    val found = probeHostHealth(ip, port, source = "Wi-Fi Subnet")
                                    if (found != null) {
                                        addOrUpdateServer(found)
                                        break
                                    }
                                }
                            }
                        }
                    }
                    jobs.awaitAll()
                } else {
                    delay(6000)
                }
            } finally {
                stopNsdDiscovery()
                releaseMulticastLock()
                val currentCount = _state.value.servers.size
                _state.value = _state.value.copy(
                    isScanning = false,
                    statusMessage = if (currentCount > 0) {
                        "Found $currentCount AM AI server(s) on your Wi-Fi network."
                    } else {
                        "No AM AI LAN servers found automatically. Ensure PC server is running on port 8787 or enter URL manually."
                    }
                )
            }
        }
    }

    fun stopDiscovery(clearScanningMsg: Boolean = true) {
        scanJob?.cancel()
        scanJob = null
        stopNsdDiscovery()
        releaseMulticastLock()
        if (clearScanningMsg && _state.value.isScanning) {
            _state.value = _state.value.copy(
                isScanning = false,
                statusMessage = "Wi-Fi discovery stopped."
            )
        }
    }

    fun release() {
        stopDiscovery(clearScanningMsg = false)
    }

    private fun startNsdDiscovery() {
        val nsd = nsdManager ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("_amai", ignoreCase = true)) return
                resolveNsdService(nsd, serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                if (discoveryListener === this) discoveryListener = null
                runCatching { nsd.stopServiceDiscovery(this) }
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                if (discoveryListener === this) discoveryListener = null
            }
        }
        discoveryListener = listener
        runCatching {
            nsd.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNsdService(nsd: NsdManager, serviceInfo: NsdServiceInfo) {
        scope.launch(Dispatchers.IO) {
            resolveMutex.withLock {
                val resolved = withTimeoutOrNull(3000L) {
                    suspendCancellableCoroutine<NsdServiceInfo?> { cont ->
                        runCatching {
                            nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                                    if (cont.isActive) cont.resume(null)
                                }

                                override fun onServiceResolved(info: NsdServiceInfo) {
                                    if (cont.isActive) cont.resume(info)
                                }
                            })
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                } ?: return@withLock

                val hostAddr = resolved.host?.hostAddress ?: return@withLock
                val port = resolved.port.takeIf { it > 0 } ?: 8787
                val verified = probeHostHealth(hostAddr, port, source = "mDNS (_amai._tcp)")
                    ?: DiscoveredAmServer(
                        name = resolved.serviceName.ifBlank { "AM AI Host" },
                        host = hostAddr,
                        port = port,
                        url = normalizeServerUrl(hostAddr, port),
                        source = "mDNS (_amai._tcp)",
                        mdnsActive = true
                    )
                addOrUpdateServer(verified)
            }
        }
    }

    private fun stopNsdDiscovery() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        runCatching {
            nsdManager?.stopServiceDiscovery(listener)
        }
    }

    private fun acquireMulticastLock() {
        runCatching {
            if (multicastLock == null) {
                val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                multicastLock = wifi?.createMulticastLock("amai_wifi_nsd_lock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
    }

    private fun probeHostHealth(ip: String, port: Int, source: String): DiscoveredAmServer? {
        val baseUrl = normalizeServerUrl(ip, port)
        return runCatching {
            val req = Request.Builder()
                .url("$baseUrl/api/health")
                .get()
                .build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (json.optString("service") != "jarvis-cosmic-backend" || !json.optBoolean("ok", true)) {
                    return@use null
                }
                val hostLabel = fetchHostNameOrNull(baseUrl) ?: "AM AI Server ($ip)"
                DiscoveredAmServer(
                    name = hostLabel,
                    host = ip,
                    port = port,
                    url = baseUrl,
                    source = source,
                    mdnsActive = source.contains("mDNS")
                )
            }
        }.getOrNull()
    }

    private fun fetchHostNameOrNull(baseUrl: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url("$baseUrl/api/phone/network-info")
                .get()
                .build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                val host = json.optString("hostname", "").trim()
                if (host.isNotBlank()) "AM AI ($host)" else null
            }
        }.getOrNull()
    }

    private fun addOrUpdateServer(server: DiscoveredAmServer) {
        _state.update { state ->
            val current = state.servers.toMutableList()
            val existingIdx = current.indexOfFirst { it.url == server.url }
            if (existingIdx >= 0) {
                current[existingIdx] = server
            } else {
                current.add(0, server)
            }
            state.copy(servers = current)
        }
    }

    private fun inspectWifiNetwork(): Pair<Boolean, String?> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm != null) {
            val activeNet = cm.activeNetwork
            val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
            val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            if (activeNet != null && isWifi) {
                val lp = cm.getLinkProperties(activeNet)
                val ip = lp?.linkAddresses
                    ?.mapNotNull { it.address as? Inet4Address }
                    ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    ?.hostAddress
                if (!ip.isNullOrBlank()) {
                    return Pair(true, ip)
                }
            }
            if (isWifi) {
                return Pair(true, findWlanIpv4Fallback())
            }
        }
        val fallbackIp = findWlanIpv4Fallback()
        return Pair(!fallbackIp.isNullOrBlank(), fallbackIp)
    }

    private fun findWlanIpv4Fallback(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val host = addr.hostAddress ?: continue
                        if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
                            return host
                        }
                    }
                }
            }
            null
        }.getOrNull()
    }

    companion object {
        const val NSD_SERVICE_TYPE = "_amai._tcp."

        fun normalizeServerUrl(host: String, port: Int): String {
            val cleanHost = host.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
            return "http://$cleanHost:$port"
        }

        fun buildSubnetCandidateIps(localIp: String): List<String> {
            val parts = localIp.trim().split(".")
            if (parts.size != 4) return emptyList()
            val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
            val selfLastOctet = parts[3].toIntOrNull()
            return (1..254)
                .filter { it != selfLastOctet }
                .map { "$prefix.$it" }
        }
    }
}
