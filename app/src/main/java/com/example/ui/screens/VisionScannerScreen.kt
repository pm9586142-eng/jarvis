package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.agents.JarvisLanguage
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.components.JarvisHeader
import com.example.ui.components.NeuralGlassCard
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.SentinelEmerald
import com.example.vision.VisionEntityActionType
import com.example.vision.VisionImageOcrHelper
import com.example.vision.VisionOcrResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisionScannerScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = LocalJarvisTokens.current
    val telemetry by viewModel.telemetry.collectAsState()
    val language by viewModel.selectedLanguage.collectAsState()

    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isScanning by remember { mutableStateOf(false) }
    var ocrResult by remember { mutableStateOf<VisionOcrResult?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var translateTargetLanguage by remember(language) { mutableStateOf(language) }

    fun scanImage(uri: Uri) {
        selectedImageUri = uri
        errorMessage = null
        statusMessage = null
        isScanning = true
        scope.launch {
            val outcome = VisionImageOcrHelper.recognizeFromUri(context, uri)
            isScanning = false
            outcome.onSuccess { result ->
                ocrResult = result
                if (result.safeText.isBlank()) {
                    statusMessage = context.getString(R.string.vision_scanner_no_text)
                }
            }.onFailure { err ->
                ocrResult = null
                errorMessage = err.message?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.vision_scanner_no_text)
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scanImage(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        val captured = pendingCameraUri
        pendingCameraUri = null
        if (saved && captured != null) {
            scanImage(captured)
        }
    }

    fun launchCameraCapture() {
        runCatching {
            val uri = VisionImageOcrHelper.createTempCaptureUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingCameraUri = null
            errorMessage = context.getString(R.string.vision_scanner_camera_unavailable)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            errorMessage = null
            launchCameraCapture()
        } else {
            errorMessage = context.getString(R.string.vision_scanner_camera_denied)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "vision_scan_sweep")
    val sweepPos by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep_line"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.screenBg)
    ) {
        JarvisHeader(
            title = stringResource(R.string.vision_scanner_title),
            subtitle = stringResource(R.string.vision_scanner_subtitle),
            telemetry = telemetry,
            currentLanguage = language,
            onLanguageSelected = { viewModel.selectLanguage(it) },
            showBackButton = true,
            onBack = { viewModel.navigateBack() }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Privacy assurance strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.accent.copy(alpha = 0.08f))
                        .border(1.dp, tokens.accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = SentinelEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.vision_scanner_privacy_badge),
                        color = tokens.textMuted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }

                // Image Preview Viewport
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.glassBg)
                        .border(1.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val uri = selectedImageUri
                    if (uri != null) {
                        AsyncImage(
                            model = uri,
                            contentDescription = stringResource(R.string.vision_scanner_preview_desc),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DocumentScanner,
                                contentDescription = null,
                                tint = tokens.accentBright.copy(alpha = 0.8f),
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = stringResource(R.string.vision_scanner_empty_hint),
                                color = tokens.textMuted,
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )
                        }
                    }

                    if (isScanning) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val lineY = size.height * sweepPos
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        tokens.accentBright,
                                        Color.White,
                                        tokens.accentBright,
                                        Color.Transparent
                                    )
                                ),
                                start = Offset(16f, lineY),
                                end = Offset(size.width - 16f, lineY),
                                strokeWidth = 3.5f
                            )
                        }
                        Surface(
                            color = tokens.screenBg.copy(alpha = 0.86f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, tokens.accentBright.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = tokens.accentBright,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.vision_scanner_scanning),
                                    color = tokens.textPrimary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                // Input buttons: zero-permission Photo Picker + Camera Capture (runtime CAMERA)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.screenBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("vision_pick_photo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.vision_scanner_pick_photo),
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                launchCameraCapture()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        border = BorderStroke(1.dp, tokens.accentBright.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.accentBright),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("vision_take_photo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.vision_scanner_take_photo),
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Secondary controls when an image is loaded
                if (selectedImageUri != null && !isScanning) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        TextButton(
                            onClick = { selectedImageUri?.let { scanImage(it) } },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("vision_rescan_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = tokens.accentBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.vision_scanner_rescan),
                                color = tokens.accentBright,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(
                            onClick = {
                                selectedImageUri = null
                                ocrResult = null
                                statusMessage = null
                                errorMessage = null
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("vision_clear_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = tokens.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.vision_scanner_clear),
                                color = tokens.textMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Inline status / error message
                val feedback = errorMessage ?: statusMessage
                if (!feedback.isNullOrBlank()) {
                    val isError = errorMessage != null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isError) AlertCrimson.copy(alpha = 0.12f)
                                else tokens.accent.copy(alpha = 0.1f)
                            )
                            .border(
                                1.dp,
                                if (isError) AlertCrimson.copy(alpha = 0.45f)
                                else tokens.accent.copy(alpha = 0.35f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("vision_status_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isError) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = AlertCrimson,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = feedback,
                            color = if (isError) AlertCrimson else tokens.textPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                // Extracted text + Privacy block + Copy / Translate / Ask AI
                val result = ocrResult
                if (result != null && result.safeText.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.vision_scanner_extracted_header),
                            color = tokens.textMuted,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${result.lineCount} LINE${if (result.lineCount == 1) "" else "S"}",
                            color = tokens.accentBright,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (result.isSensitive) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AlertCrimson.copy(alpha = 0.14f))
                                .border(1.dp, AlertCrimson.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("vision_sensitive_warning_banner"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = AlertCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.vision_scanner_sensitive_blocked,
                                    result.privacyReason ?: "sensitive data"
                                ),
                                color = AlertCrimson,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    NeuralGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vision_extracted_text_card")
                    ) {
                        SelectionContainer {
                            Text(
                                text = result.safeText,
                                color = tokens.textPrimary,
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        }
                    }

                    // Target language selector for Translate
                    if (!result.isSensitive) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.vision_scanner_translate_to),
                                color = tokens.textMuted,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                JarvisLanguage.entries.forEach { lang ->
                                    val selected = lang == translateTargetLanguage
                                    Surface(
                                        onClick = { translateTargetLanguage = lang },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) tokens.accent.copy(alpha = 0.22f) else tokens.glassBg,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) tokens.accentBright else tokens.glassBorder
                                        ),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("vision_target_lang_${lang.name.lowercase()}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = lang.name.lowercase().replaceFirstChar { it.uppercase() },
                                                color = if (selected) tokens.accentBright else tokens.textMuted,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Post-OCR Actions: Copy, Translate, Ask AI (48dp touch height)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("AM AI OCR", result.safeText)
                                )
                                errorMessage = null
                                statusMessage = context.getString(R.string.vision_scanner_copied)
                            },
                            border = BorderStroke(1.dp, tokens.glassBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.textPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("vision_copy_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.vision_scanner_copy),
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                val targetLang = translateTargetLanguage.name.lowercase().replaceFirstChar { it.uppercase() }
                                val prompt = VisionImageOcrHelper.buildTranslatePrompt(result.safeText, targetLang)
                                viewModel.navigateTo(ScreenDestination.CHAT)
                                viewModel.sendMessage(prompt)
                            },
                            enabled = !result.isSensitive,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.screenBg
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("vision_translate_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.vision_scanner_translate),
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                val prompt = VisionImageOcrHelper.buildAskAiPrompt(result.safeText)
                                viewModel.navigateTo(ScreenDestination.CHAT)
                                viewModel.sendMessage(prompt)
                            },
                            enabled = !result.isSensitive,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SentinelEmerald,
                                contentColor = tokens.screenBg
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("vision_ask_ai_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.vision_scanner_ask_ai),
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    // Actionable detected entities (URLs, emails, phones, dates)
                    if (result.entities.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.vision_scanner_entities_header),
                            color = tokens.textMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            result.entities.forEach { entity ->
                                val resolved = VisionImageOcrHelper.resolveEntityAction(entity)
                                val icon = when (resolved.type) {
                                    VisionEntityActionType.OPEN_URL -> Icons.AutoMirrored.Filled.OpenInNew
                                    VisionEntityActionType.SEND_EMAIL -> Icons.Default.Email
                                    VisionEntityActionType.DIAL_PHONE -> Icons.Default.Call
                                    VisionEntityActionType.COPY_ONLY -> Icons.Default.ContentCopy
                                }
                                Surface(
                                    onClick = {
                                        val launched = resolved.uriString?.let { uriStr ->
                                            runCatching {
                                                val intentAction = when (resolved.type) {
                                                    VisionEntityActionType.OPEN_URL -> Intent.ACTION_VIEW
                                                    VisionEntityActionType.SEND_EMAIL -> Intent.ACTION_SENDTO
                                                    VisionEntityActionType.DIAL_PHONE -> Intent.ACTION_DIAL
                                                    VisionEntityActionType.COPY_ONLY -> null
                                                } ?: return@runCatching false
                                                val intent = Intent(intentAction, Uri.parse(uriStr)).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                context.startActivity(intent)
                                                true
                                            }.getOrDefault(false)
                                        } ?: false
                                        if (launched) {
                                            errorMessage = null
                                            statusMessage = context.getString(
                                                R.string.vision_scanner_entity_opened,
                                                entity.displayLabel
                                            )
                                        } else {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            clipboard?.setPrimaryClip(
                                                ClipData.newPlainText(entity.type.name, entity.value)
                                            )
                                            statusMessage = context.getString(R.string.vision_scanner_copied)
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = tokens.accent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.4f)),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = tokens.accentBright,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = entity.displayLabel,
                                            color = tokens.accentBright,
                                            fontSize = 11.5.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
