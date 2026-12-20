package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.core.content.FileProvider
import com.example.R
import com.example.features.GeneratedVideoClip
import com.example.features.VideoAspectRatio
import com.example.features.VideoGenerationRepository
import com.example.ui.JarvisViewModel
import com.example.ui.components.JarvisHeader
import com.example.ui.components.NeuralGlassCard
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald
import java.io.File

private data class VideoPromptPreset(
    val label: String,
    val prompt: String,
    val aspectRatio: VideoAspectRatio
)

private val VIDEO_PRESETS = listOf(
    VideoPromptPreset(
        label = "Cyberpunk Drone (16:9)",
        prompt = "Cinematic aerial tracking shot over a neon cyberpunk metropolis in heavy rain, reflections on wet asphalt, volumetric mist",
        aspectRatio = VideoAspectRatio.LANDSCAPE
    ),
    VideoPromptPreset(
        label = "Orbital Launch (9:16)",
        prompt = "Vertical cinematic shot of a sleek aerospace rocket igniting at twilight, golden exhaust plumes against twilight clouds",
        aspectRatio = VideoAspectRatio.PORTRAIT
    ),
    VideoPromptPreset(
        label = "Hologram Lab (16:9)",
        prompt = "Futuristic dark aerospace laboratory with floating cyan 3D holographic telemetry rings gently rotating in glass space",
        aspectRatio = VideoAspectRatio.LANDSCAPE
    ),
    VideoPromptPreset(
        label = "Alpine Waterfall (9:16)",
        prompt = "Vertical slow-motion drone descend beside a mist-wrapped Nordic waterfall surrounded by emerald pine cliffs at sunrise",
        aspectRatio = VideoAspectRatio.PORTRAIT
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoStudioScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val tokens = LocalJarvisTokens.current
    val telemetry by viewModel.telemetry.collectAsState()
    val prefs by viewModel.userPreferences.collectAsState()
    val clips by viewModel.generatedVideos.collectAsState()
    val isGenerating by viewModel.isVideoGenerating.collectAsState()
    val generationStatus by viewModel.videoGenerationStatus.collectAsState()
    val videoError by viewModel.videoError.collectAsState()

    var promptDraft by remember { mutableStateOf("") }
    var selectedAspectRatio by remember { mutableStateOf(VideoAspectRatio.LANDSCAPE) }
    var selectedDuration by remember { mutableStateOf("5s") }
    var selectedClipId by remember { mutableStateOf<String?>(null) }
    var followUpEditDraft by remember { mutableStateOf("") }
    var pendingSaveClip by remember { mutableStateOf<GeneratedVideoClip?>(null) }

    val activeClip = remember(clips, selectedClipId) {
        clips.firstOrNull { it.id == selectedClipId } ?: clips.firstOrNull()
    }

    var isPlaying by remember(activeClip?.id) { mutableStateOf(true) }
    var videoViewRef by remember(activeClip?.id) { mutableStateOf<VideoView?>(null) }

    BackHandler {
        viewModel.navigateBack()
    }

    DisposableEffect(activeClip?.id) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    val saveMp4Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { destUri: Uri? ->
        val clip = pendingSaveClip
        pendingSaveClip = null
        if (destUri != null && clip != null && clip.localFilePath.isNotBlank()) {
            runCatching {
                val srcFile = File(clip.localFilePath)
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    srcFile.inputStream().use { input -> input.copyTo(out) }
                }
            }.onSuccess {
                Toast.makeText(context, "Saved MP4 video.", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.localizedMessage ?: "Failed to save video.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun shareClip(clip: GeneratedVideoClip) {
        if (clip.localFilePath.isBlank()) return
        val file = File(clip.localFilePath)
        if (!file.exists()) return
        runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = clip.mimeType.ifBlank { "video/mp4" }
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share generated video"))
        }.onFailure { err ->
            Toast.makeText(context, err.localizedMessage ?: "Unable to share video.", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.screenBg)
    ) {
        JarvisHeader(
            title = stringResource(R.string.video_studio_title),
            subtitle = stringResource(R.string.video_studio_subtitle),
            telemetry = telemetry,
            currentLanguage = prefs.language,
            onLanguageSelected = { viewModel.selectLanguage(it) },
            showBackButton = true,
            onBack = { viewModel.navigateBack() }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Generator Composer Card
            NeuralGlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = tokens.accent.copy(alpha = 0.45f)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = stringResource(R.string.video_studio_title),
                                tint = tokens.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "TEXT TO VIDEO GENERATOR",
                                color = tokens.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = VideoGenerationRepository.OMNI_VIDEO_MODEL,
                            color = tokens.accentBright,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(tokens.accent.copy(alpha = 0.14f))
                                .border(1.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    // Strict Aspect Ratio Selector (16:9 Landscape or 9:16 Portrait)
                    Text(
                        text = "ASPECT RATIO (REQUIRED)",
                        color = tokens.textMuted,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AspectRatioOptionCard(
                            ratio = VideoAspectRatio.LANDSCAPE,
                            selected = selectedAspectRatio == VideoAspectRatio.LANDSCAPE,
                            onClick = { selectedAspectRatio = VideoAspectRatio.LANDSCAPE },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("video_aspect_16_9")
                        )
                        AspectRatioOptionCard(
                            ratio = VideoAspectRatio.PORTRAIT,
                            selected = selectedAspectRatio == VideoAspectRatio.PORTRAIT,
                            onClick = { selectedAspectRatio = VideoAspectRatio.PORTRAIT },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("video_aspect_9_16")
                        )
                    }

                    // Duration Chips
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "DURATION:",
                            color = tokens.textMuted,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        VideoGenerationRepository.ALLOWED_DURATIONS.forEach { dur ->
                            val selected = selectedDuration == dur
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) tokens.accent.copy(alpha = 0.2f) else tokens.glassBg)
                                    .border(
                                        1.dp,
                                        if (selected) tokens.accent else tokens.glassBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedDuration = dur }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                    .testTag("video_duration_$dur")
                            ) {
                                Text(
                                    text = dur,
                                    color = if (selected) tokens.accentBright else tokens.textMuted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Presets
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VIDEO_PRESETS.forEach { preset ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.glassBg)
                                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        promptDraft = preset.prompt
                                        selectedAspectRatio = preset.aspectRatio
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = preset.label,
                                    color = tokens.textPrimary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = promptDraft,
                        onValueChange = { promptDraft = it },
                        label = { Text(stringResource(R.string.video_studio_prompt_label), fontSize = 12.sp) },
                        placeholder = { Text(stringResource(R.string.video_studio_prompt_placeholder), fontSize = 12.sp) },
                        minLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = tokens.accent,
                            unfocusedBorderColor = tokens.glassBorder,
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_prompt_input")
                    )

                    Button(
                        onClick = {
                            viewModel.clearVideoError()
                            viewModel.generateVideo(
                                prompt = promptDraft,
                                aspectRatio = selectedAspectRatio,
                                duration = selectedDuration
                            )
                        },
                        enabled = promptDraft.isNotBlank() && !isGenerating,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent.copy(alpha = 0.24f),
                            contentColor = tokens.accentBright
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("video_generate_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = stringResource(R.string.video_studio_generate),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isGenerating) {
                                stringResource(R.string.video_studio_generating)
                            } else {
                                "${stringResource(R.string.video_studio_generate)} (${selectedAspectRatio.wireValue})"
                            },
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (isGenerating) {
                NeuralGlassCard(modifier = Modifier.fillMaxWidth(), borderColor = tokens.accent.copy(alpha = 0.35f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = tokens.accent
                        )
                        Text(
                            text = generationStatus ?: "Synthesizing video via Gemini Interactions API...",
                            color = tokens.accentBright,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            videoError?.let { err ->
                Text(
                    text = err,
                    color = QuantumGold,
                    fontSize = 11.5.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(QuantumGold.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                        .border(1.dp, QuantumGold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(12.dp)
                )
            }

            // Active Video Player + Multi-turn Conversational Edit Card
            if (activeClip != null) {
                NeuralGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_player_card"),
                    borderColor = SentinelEmerald.copy(alpha = 0.45f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = activeClip.title,
                                    color = tokens.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeClip.model} • ${activeClip.aspectRatio.label} • ${activeClip.durationLabel}",
                                    color = SentinelEmerald,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(
                                text = activeClip.aspectRatio.wireValue,
                                color = SentinelEmerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SentinelEmerald.copy(alpha = 0.16f))
                                    .border(1.dp, SentinelEmerald.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        if (activeClip.localFilePath.isNotBlank() && File(activeClip.localFilePath).exists()) {
                            val playerContainerModifier = if (activeClip.aspectRatio == VideoAspectRatio.PORTRAIT) {
                                Modifier
                                    .widthIn(max = 260.dp)
                                    .fillMaxWidth()
                                    .aspectRatio(9f / 16f)
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                            }

                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = playerContainerModifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.Black)
                                        .border(1.dp, tokens.glassBorder, RoundedCornerShape(12.dp))
                                ) {
                                    AndroidView(
                                        factory = { ctx ->
                                            VideoView(ctx).apply {
                                                tag = activeClip.localFilePath
                                                setVideoPath(activeClip.localFilePath)
                                                setOnPreparedListener { mp ->
                                                    mp.isLooping = true
                                                    start()
                                                    isPlaying = true
                                                }
                                                setOnCompletionListener {
                                                    isPlaying = false
                                                }
                                            }.also { videoViewRef = it }
                                        },
                                        update = { view ->
                                            videoViewRef = view
                                            if (view.tag != activeClip.localFilePath) {
                                                view.tag = activeClip.localFilePath
                                                view.setVideoPath(activeClip.localFilePath)
                                                view.start()
                                                isPlaying = true
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val vv = videoViewRef
                                        if (vv != null) {
                                            if (isPlaying) {
                                                vv.pause()
                                                isPlaying = false
                                            } else {
                                                vv.start()
                                                isPlaying = true
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SentinelEmerald.copy(alpha = 0.2f),
                                        contentColor = SentinelEmerald
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = stringResource(
                                            if (isPlaying) R.string.video_studio_pause else R.string.video_studio_play
                                        ),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(if (isPlaying) R.string.video_studio_pause else R.string.video_studio_play),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        videoViewRef?.let { vv ->
                                            vv.seekTo(0)
                                            vv.start()
                                            isPlaying = true
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Default.Replay, contentDescription = stringResource(R.string.video_studio_replay), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.video_studio_replay), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }

                                OutlinedButton(
                                    onClick = {
                                        pendingSaveClip = activeClip
                                        saveMp4Launcher.launch("jarvis_omni_${activeClip.aspectRatio.wireValue.replace(':', 'x')}.mp4")
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = stringResource(R.string.video_studio_save), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.video_studio_save), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }

                                OutlinedButton(
                                    onClick = { shareClip(activeClip) },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = stringResource(R.string.video_studio_share), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.video_studio_share), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }

                        if (activeClip.notes.isNotBlank()) {
                            Text(
                                text = activeClip.notes,
                                color = tokens.textMuted,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                        }

                        // Multi-turn Conversational Edit via previous_interaction_id
                        if (activeClip.interactionId.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.glassBg)
                                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = followUpEditDraft,
                                    onValueChange = { followUpEditDraft = it },
                                    label = { Text(stringResource(R.string.video_studio_edit_label), fontSize = 11.5.sp) },
                                    placeholder = { Text(stringResource(R.string.video_studio_edit_placeholder), fontSize = 11.5.sp) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = tokens.accent,
                                        unfocusedBorderColor = tokens.glassBorder,
                                        focusedTextColor = tokens.textPrimary,
                                        unfocusedTextColor = tokens.textPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("video_edit_input")
                                )
                                Button(
                                    onClick = {
                                        val editPrompt = followUpEditDraft.trim()
                                        if (editPrompt.isNotBlank()) {
                                            viewModel.editVideoFromInteraction(activeClip, editPrompt)
                                            followUpEditDraft = ""
                                        }
                                    },
                                    enabled = followUpEditDraft.isNotBlank() && !isGenerating,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent.copy(alpha = 0.2f),
                                        contentColor = tokens.accentBright
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("video_edit_btn")
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = stringResource(R.string.video_studio_edit_btn), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.video_studio_edit_btn), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }

            if (clips.isEmpty() && !isGenerating) {
                NeuralGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.video_studio_empty),
                        color = tokens.textMuted,
                        fontSize = 12.sp
                    )
                }
            } else if (clips.isNotEmpty()) {
                Text(
                    text = "SESSION VIDEOS (${clips.size})",
                    color = tokens.textMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                clips.forEach { clip ->
                    val isCurrent = clip.id == activeClip?.id
                    NeuralGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedClipId = clip.id },
                        borderColor = if (isCurrent) tokens.accent else tokens.glassBorder
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = clip.title,
                                    color = tokens.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${clip.aspectRatio.wireValue} • ${clip.durationLabel} • ${clip.model}",
                                    color = tokens.accentBright,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            IconButton(
                                onClick = {
                                    viewModel.deleteGeneratedVideo(clip)
                                    if (selectedClipId == clip.id) {
                                        selectedClipId = null
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("video_delete_${clip.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = stringResource(R.string.video_studio_delete),
                                    tint = AlertCrimson
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun AspectRatioOptionCard(
    ratio: VideoAspectRatio,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    val isLandscape = ratio == VideoAspectRatio.LANDSCAPE
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) tokens.accent.copy(alpha = 0.22f) else tokens.glassBg)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) tokens.accent else tokens.glassBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(
                    width = if (isLandscape) 26.dp else 15.dp,
                    height = if (isLandscape) 15.dp else 26.dp
                )
                .border(
                    width = 1.5.dp,
                    color = if (selected) tokens.accentBright else tokens.textMuted,
                    shape = RoundedCornerShape(3.dp)
                )
                .background(
                    color = if (selected) tokens.accent.copy(alpha = 0.25f) else Color.Transparent,
                    shape = RoundedCornerShape(3.dp)
                )
        )
        Column {
            Text(
                text = ratio.wireValue,
                color = if (selected) tokens.accentBright else tokens.textPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isLandscape) "Landscape" else "Portrait",
                color = tokens.textMuted,
                fontSize = 10.sp
            )
        }
    }
}
