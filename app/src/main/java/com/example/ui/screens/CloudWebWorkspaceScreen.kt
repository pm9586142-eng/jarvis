package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.bridge.AMNativeBridge
import com.example.security.NetworkPolicyGuard
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.theme.IceBlue
import com.example.ui.theme.IceBlueBright
import com.example.ui.theme.MetallicSilverLight
import com.example.ui.theme.MetallicSilverMuted
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CloudWebWorkspaceScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val prefs by viewModel.userPreferences.collectAsState()
    val ecosystemConfig by viewModel.ecosystemConfig.collectAsState()
    val isOnline by viewModel.isNetworkOnline.collectAsState()
    val reloadNonce by viewModel.cloudReloadNonce.collectAsState()

    val targetUrl = remember(prefs.cloudAppUrl, prefs.customBackendUrl, ecosystemConfig.liveWebUrl) {
        viewModel.resolveEffectiveCloudAppUrl()
    }
    val hostLabel = remember(targetUrl) {
        runCatching { Uri.parse(targetUrl).host.orEmpty().removePrefix("www.") }
            .getOrDefault("cloud")
            .ifBlank { "cloud" }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isSyncBarExpanded by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isPageLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var loadErrorMessage by remember { mutableStateOf<String?>(null) }
    var lastLoadedUrl by remember { mutableStateOf("") }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    // File & media upload callback bridge (Play-Policy compliant Photo Picker / OpenMultipleDocuments)
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var allowMultipleFiles by remember { mutableStateOf(false) }

    val clearPendingFileCallback = {
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = null
    }

    val singlePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val cb = pendingFileCallback
        pendingFileCallback = null
        cb?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        val cb = pendingFileCallback
        pendingFileCallback = null
        cb?.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val cb = pendingFileCallback
        pendingFileCallback = null
        cb?.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
    }

    // Runtime permission bridge for WebView WebRTC + Native SpeechRecognizer
    var pendingWebPermissionRequest by remember { mutableStateOf<PermissionRequest?>(null) }
    var pendingBridgeMicCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val webReq = pendingWebPermissionRequest
        pendingWebPermissionRequest = null
        if (webReq != null) {
            val grantedResources = mutableListOf<String>()
            val requested = webReq.resources ?: emptyArray()
            if (requested.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE) &&
                (results[Manifest.permission.RECORD_AUDIO] == true ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED)
            ) {
                grantedResources.add(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
            }
            if (requested.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE) &&
                (results[Manifest.permission.CAMERA] == true ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED)
            ) {
                grantedResources.add(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
            }
            if (grantedResources.isNotEmpty()) {
                webReq.grant(grantedResources.toTypedArray())
            } else {
                webReq.deny()
            }
        }

        val micCb = pendingBridgeMicCallback
        pendingBridgeMicCallback = null
        if (micCb != null) {
            val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            micCb(micGranted)
        }
    }

    val triggerForceReload = {
        val (safeUrl, reason) = NetworkPolicyGuard.validateRawUrl(targetUrl)
        if (!safeUrl) {
            isPageLoading = false
            loadErrorMessage = reason
        } else {
            loadErrorMessage = null
            isPageLoading = true
            webViewRef?.let { wv ->
                wv.settings.cacheMode = if (isOnline) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
                wv.clearCache(false)
                wv.loadUrl(targetUrl)
            }
        }
    }

    val nativeBridge = remember(viewModel, context) {
        AMNativeBridge(
            context = context,
            viewModel = viewModel,
            webViewProvider = { webViewRef },
            onSyncReloadRequested = {
                viewModel.triggerCloudLiveReload()
                triggerForceReload()
            },
            onRequestMicPermission = { callback ->
                pendingBridgeMicCallback = callback
                permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            }
        )
    }

    LaunchedEffect(targetUrl, reloadNonce) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (targetUrl.isNotBlank() && (targetUrl != lastLoadedUrl || reloadNonce > 0L)) {
            val (safeUrl, reason) = NetworkPolicyGuard.validateRawUrl(targetUrl)
            if (!safeUrl) {
                isPageLoading = false
                loadErrorMessage = reason
                return@LaunchedEffect
            }
            loadErrorMessage = null
            isPageLoading = true
            wv.settings.cacheMode =
                if (isOnline) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
            if (reloadNonce > 0L) {
                wv.clearCache(false)
            }
            lastLoadedUrl = targetUrl
            wv.loadUrl(targetUrl)
        }
    }

    LaunchedEffect(isOnline) {
        webViewRef?.settings?.cacheMode =
            if (isOnline) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
    }

    BackHandler(enabled = customFullscreenView != null || canGoBack) {
        if (customFullscreenView != null) {
            customFullscreenCallback?.onCustomViewHidden()
            customFullscreenView = null
            customFullscreenCallback = null
        } else if (webViewRef?.canGoBack() == true) {
            webViewRef?.goBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            clearPendingFileCallback()
            pendingWebPermissionRequest?.deny()
            pendingWebPermissionRequest = null
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("AMNativeBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .imePadding()
            .testTag("cloud_live_workspace")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(visible = isSyncBarExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianSurface)
                        .border(0.5.dp, ObsidianGlassBorder)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("cloud_live_sync_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val statusColor = when {
                        !isOnline || loadErrorMessage != null -> QuantumGold
                        isPageLoading -> IceBlueBright
                        else -> SentinelEmerald
                    }
                    val statusText = when {
                        !isOnline || loadErrorMessage != null -> stringResource(R.string.cloud_live_status_offline)
                        isPageLoading -> stringResource(R.string.cloud_live_status_loading)
                        else -> stringResource(R.string.cloud_live_status_online)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Icon(
                            imageVector = Icons.Default.CloudSync,
                            contentDescription = stringResource(R.string.cloud_live_title),
                            tint = IceBlueBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = statusText,
                            color = statusColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "• $hostLabel",
                            color = MetallicSilverMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianGlass)
                            .border(1.dp, IceBlue.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .clickable { viewModel.switchToNativeWorkspace() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("cloud_live_native_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhoneAndroid,
                            contentDescription = stringResource(R.string.cloud_live_native_label),
                            tint = IceBlueBright,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.cloud_live_native_label),
                            color = MetallicSilverLight,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    IconButton(
                        onClick = {
                            viewModel.triggerCloudLiveReload()
                            triggerForceReload()
                        },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("cloud_live_refresh_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.cloud_live_refresh_desc),
                            tint = IceBlueBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = { viewModel.navigateTo(ScreenDestination.SETTINGS) },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("cloud_live_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.cloud_live_settings_desc),
                            tint = MetallicSilverLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = { isSyncBarExpanded = false },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("cloud_live_collapse_bar_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ExpandLess,
                            contentDescription = "Minimize sync bar",
                            tint = MetallicSilverMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (isPageLoading && loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = IceBlueBright,
                    trackColor = ObsidianSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (loadErrorMessage != null) {
                    CloudLiveFallbackCard(
                        targetUrl = targetUrl,
                        errorDetail = loadErrorMessage.orEmpty(),
                        onRetry = { triggerForceReload() },
                        onOpenNative = { viewModel.switchToNativeWorkspace() },
                        onOpenSettings = { viewModel.navigateTo(ScreenDestination.SETTINGS) }
                    )
                } else {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("cloud_live_webview"),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(android.graphics.Color.parseColor("#02050B"))

                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.setSupportMultipleWindows(false)
                                settings.cacheMode =
                                    if (isOnline) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

                                addJavascriptInterface(nativeBridge, "AMNativeBridge")

                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        isPageLoading = true
                                        loadErrorMessage = null
                                        canGoBack = view?.canGoBack() == true
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isPageLoading = false
                                        loadProgress = 100
                                        canGoBack = view?.canGoBack() == true
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            isPageLoading = false
                                            loadErrorMessage =
                                                error?.description?.toString()?.takeIf { it.isNotBlank() }
                                                    ?: "Network connection unavailable."
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val reqUri = request?.url ?: return false
                                        val scheme = reqUri.scheme?.lowercase().orEmpty()
                                        if (scheme !in listOf("http", "https")) {
                                            return true
                                        }
                                        val reqHost = reqUri.host?.lowercase().orEmpty()
                                        val allowedHost = runCatching {
                                            Uri.parse(targetUrl).host?.lowercase().orEmpty()
                                        }.getOrDefault("")
                                        val transportSafe = scheme == "https" ||
                                            NetworkPolicyGuard.isPrivateLanOrLocalHost(reqHost)
                                        val stayInApp = transportSafe &&
                                            allowedHost.isNotBlank() &&
                                            reqHost == allowedHost
                                        if (stayInApp) return false

                                        if (transportSafe) {
                                            runCatching {
                                                ctx.startActivity(
                                                    Intent(Intent.ACTION_VIEW, reqUri).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            }
                                        }
                                        return true
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                        if (newProgress >= 100) {
                                            isPageLoading = false
                                        }
                                    }

                                    override fun onPermissionRequest(request: PermissionRequest?) {
                                        if (request == null) return
                                        val needed = mutableListOf<String>()
                                        val alreadyGranted = mutableListOf<String>()
                                        val resources = request.resources ?: emptyArray()
                                        if (resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) {
                                            if (ContextCompat.checkSelfPermission(
                                                    ctx,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                            ) {
                                                alreadyGranted.add(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                                            } else {
                                                needed.add(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                        if (resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
                                            if (ContextCompat.checkSelfPermission(
                                                    ctx,
                                                    Manifest.permission.CAMERA
                                                ) == PackageManager.PERMISSION_GRANTED
                                            ) {
                                                alreadyGranted.add(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                                            } else {
                                                needed.add(Manifest.permission.CAMERA)
                                            }
                                        }
                                        if (needed.isEmpty()) {
                                            if (alreadyGranted.isNotEmpty()) {
                                                request.grant(alreadyGranted.toTypedArray())
                                            } else {
                                                request.deny()
                                            }
                                        } else {
                                            pendingWebPermissionRequest = request
                                            permissionLauncher.launch(needed.toTypedArray())
                                        }
                                    }

                                    override fun onShowFileChooser(
                                        webView: WebView?,
                                        filePathCallback: ValueCallback<Array<Uri>>?,
                                        fileChooserParams: FileChooserParams?
                                    ): Boolean {
                                        clearPendingFileCallback()
                                        pendingFileCallback = filePathCallback
                                        allowMultipleFiles =
                                            fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                                        val acceptTypes = fileChooserParams?.acceptTypes
                                            ?.filter { it.isNotBlank() }
                                            .orEmpty()
                                        val mediaOnly = acceptTypes.isNotEmpty() && acceptTypes.all {
                                            it.startsWith("image/", ignoreCase = true) ||
                                                it.startsWith("video/", ignoreCase = true)
                                        }
                                        if (mediaOnly) {
                                            val visualType = when {
                                                acceptTypes.all { it.startsWith("image/", ignoreCase = true) } ->
                                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                                acceptTypes.all { it.startsWith("video/", ignoreCase = true) } ->
                                                    ActivityResultContracts.PickVisualMedia.VideoOnly
                                                else -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                            }
                                            if (allowMultipleFiles) {
                                                multiPhotoPicker.launch(PickVisualMediaRequest(visualType))
                                            } else {
                                                singlePhotoPicker.launch(PickVisualMediaRequest(visualType))
                                            }
                                        } else {
                                            val mimeList = if (acceptTypes.isNotEmpty()) {
                                                acceptTypes.toTypedArray()
                                            } else {
                                                arrayOf("*/*")
                                            }
                                            documentPicker.launch(mimeList)
                                        }
                                        return true
                                    }

                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        customFullscreenView = view
                                        customFullscreenCallback = callback
                                    }

                                    override fun onHideCustomView() {
                                        customFullscreenView = null
                                        customFullscreenCallback = null
                                    }
                                }

                                webViewRef = this
                                lastLoadedUrl = targetUrl
                                if (targetUrl.isNotBlank()) {
                                    val (safeUrl, reason) = NetworkPolicyGuard.validateRawUrl(targetUrl)
                                    if (safeUrl) {
                                        loadUrl(targetUrl)
                                    } else {
                                        isPageLoading = false
                                        loadErrorMessage = reason
                                    }
                                }
                            }
                        }
                    )
                }

                // Collapsed floating restore pill so user still has instant access to refresh/native
                if (!isSyncBarExpanded) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(ObsidianSurface.copy(alpha = 0.88f))
                            .border(1.dp, IceBlue.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                            .clickable { isSyncBarExpanded = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("cloud_live_expand_bar_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(SentinelEmerald)
                        )
                        Text(
                            text = "LIVE",
                            color = IceBlueBright,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = "Expand sync bar",
                            tint = IceBlueBright,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // True fullscreen overlay for YouTube / embedded HTML5 video inside WebView
        customFullscreenView?.let { fsView ->
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(
                            fsView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun CloudLiveFallbackCard(
    targetUrl: String,
    errorDetail: String,
    onRetry: () -> Unit,
    onOpenNative: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF02050B), Color(0xFF060E20), Color(0xFF02050B))
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianGlassBorder, RoundedCornerShape(18.dp))
                .padding(22.dp)
                .testTag("cloud_live_error_card"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = stringResource(R.string.cloud_live_error_title),
                tint = QuantumGold,
                modifier = Modifier.size(38.dp)
            )
            Text(
                text = stringResource(R.string.cloud_live_error_title),
                color = IceBlueBright,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = stringResource(R.string.cloud_live_error_body),
                color = MetallicSilverMuted,
                fontSize = 12.5.sp,
                lineHeight = 18.sp
            )
            Text(
                text = "Endpoint: $targetUrl ($errorDetail)",
                color = MetallicSilverLight,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IceBlue,
                        contentColor = ObsidianBlack
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("cloud_live_retry_btn")
                ) {
                    Text(
                        text = stringResource(R.string.cloud_live_retry),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onOpenNative,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("cloud_live_offline_btn")
                ) {
                    Text(
                        text = stringResource(R.string.cloud_live_open_native),
                        color = IceBlueBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            OutlinedButton(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = "CHANGE AI STUDIO / WEB URL IN SETTINGS",
                    color = MetallicSilverMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
