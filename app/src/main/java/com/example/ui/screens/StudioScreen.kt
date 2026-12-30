package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Crop169
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CameraRigMode
import com.example.model.CodecProfile
import com.example.model.RenderMode
import com.example.model.ResolutionPreset
import com.example.model.ScenePreset
import com.example.model.estimateRenderSizeBytes
import com.example.model.formatBytes
import com.example.model.formatTimecode
import com.example.ui.AiGenState
import com.example.ui.StudioUiState
import com.example.ui.StudioViewModel
import com.example.ui.components.WebGlViewport
import com.example.ui.theme.AmberCinema
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletLaser
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onNavigateToRenders: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showExportSheet by remember { mutableStateOf(false) }
    var showInspectorSheet by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    val sceneJson = remember(state.sceneSpec) { state.sceneSpec.toEngineJson() }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(6.dp))

            // Top Studio Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.sceneSpec.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${state.telemetry.webglVersion} • ${state.resolution.label} • ${state.sceneSpec.fps}fps • Max 60s",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanElectric
                    )
                }

                IconButton(
                    onClick = { viewModel.saveCurrentProject() },
                    enabled = !state.isSavingProject,
                    modifier = Modifier.testTag("save_project_button")
                ) {
                    if (state.isSavingProject) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = CyanElectric)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = "Simpan proyek ke cloud",
                            tint = CyanElectric
                        )
                    }
                }
            }

            // Live 60fps WebGL 3D Viewport Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianHairline),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (isFullscreen) 1f else 16f / 9.5f)
                            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                            .background(ObsidianVoid)
                    ) {
                        WebGlViewport(
                            controller = viewModel.viewportController,
                            sceneJson = sceneJson,
                            isPlaying = state.isPlaying && !state.renderProgress.active,
                            letterbox = state.letterboxEnabled,
                            resolutionLabel = state.resolution.shortLabel,
                            onTelemetry = viewModel::onTelemetry,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Top-left live telemetry HUD
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HudBadge(
                                text = "${state.telemetry.fps} FPS",
                                accent = if (state.telemetry.fps >= 45) EmeraldOk else AmberCinema
                            )
                            HudBadge(
                                text = state.resolution.shortLabel,
                                accent = AmberCinema
                            )
                        }

                        // Top-right quick viewport controls
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
                        ) {
                            IconButton(
                                onClick = { viewModel.toggleLetterbox() },
                                modifier = Modifier.testTag("toggle_letterbox_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Crop169,
                                    contentDescription = "Toggle cinema letterbox",
                                    tint = if (state.letterboxEnabled) AmberCinema else TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.resetCameraOrbit() },
                                modifier = Modifier.testTag("reset_orbit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Reset sudut kamera",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { isFullscreen = !isFullscreen },
                                modifier = Modifier.testTag("fullscreen_viewport_button")
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = "Perbesar viewport 3D",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Active Render Encoding Overlay inside Viewport
                        androidx.compose.animation.AnimatedVisibility(
                            visible = state.renderProgress.active,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.matchParentSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ObsidianVoid.copy(alpha = 0.86f))
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Merender ${state.renderProgress.resolutionLabel} MP4",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = AmberCinema
                                    )
                                    LinearProgressIndicator(
                                        progress = { state.renderProgress.progress },
                                        color = CyanElectric,
                                        trackColor = ObsidianElevated,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(50))
                                    )
                                    Text(
                                        text = "${(state.renderProgress.progress * 100).roundToInt()}% • Frame ${state.renderProgress.currentFrame}/${state.renderProgress.totalFrames}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = state.renderProgress.stageLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    // Timeline Scrubber Bar (00:00 -> up to 01:00.0)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = { viewModel.togglePlay() },
                                modifier = Modifier.testTag("viewport_play_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlaying) "Jeda animasi" else "Putar animasi",
                                    tint = CyanElectric,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = "${formatTimecode(state.telemetry.timeSec)} / ${formatTimecode(state.sceneSpec.durationSeconds.toDouble())}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "Geser layar untuk orbit",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Slider(
                            value = state.telemetry.timeSec.toFloat().coerceIn(0f, state.sceneSpec.durationSeconds.toFloat()),
                            onValueChange = { viewModel.seekTimeline(it.toDouble()) },
                            valueRange = 0f..state.sceneSpec.durationSeconds.toFloat().coerceAtLeast(5f),
                            colors = SliderDefaults.colors(
                                thumbColor = CyanElectric,
                                activeTrackColor = CyanElectric,
                                inactiveTrackColor = ObsidianElevated
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("timeline_scrubber_slider")
                        )
                        // Keyframe markers row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.sceneSpec.keyframes.forEach { kf ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ObsidianElevated,
                                    border = BorderStroke(1.dp, ObsidianHairline),
                                    modifier = Modifier.clickable { viewModel.seekTimeline(kf.timeSec) }
                                ) {
                                    Text(
                                        text = "${formatTimecode(kf.timeSec)} ${kf.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberCinema,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Primary Action Row: Inspector & Export 4K
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showInspectorSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianHairline),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("open_inspector_button")
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp), tint = TextPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Kamera & Cahaya", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = { showExportSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberCinema,
                        contentColor = ObsidianVoid
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("open_export_sheet_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ekspor ${state.resolution.shortLabel}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
            }

            // AI Prompt-to-3D Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, VioletLaser.copy(alpha = 0.38f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = VioletLaser, modifier = Modifier.size(20.dp))
                        Text("AI Prompt-to-3D Video", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Spacer(Modifier.weight(1f))
                        Text("${state.sceneSpec.durationSeconds}d", style = MaterialTheme.typography.labelMedium, color = AmberCinema)
                    }

                    OutlinedTextField(
                        value = state.promptText,
                        onValueChange = viewModel::updatePrompt,
                        placeholder = { Text("Deskripsikan adegan 3D sinematik, pencahayaan, dan gerak kamera...", color = TextSecondary) },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VioletLaser,
                            unfocusedBorderColor = ObsidianHairline,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = ObsidianVoid,
                            unfocusedContainerColor = ObsidianVoid
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("prompt_input_field")
                    )

                    if (state.aiState is AiGenState.Error) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.aiState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // Duration quick selector (5..60s)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Durasi Video", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text("${state.sceneSpec.durationSeconds} detik (maks 60d)", style = MaterialTheme.typography.labelMedium, color = CyanElectric)
                        }
                        Slider(
                            value = state.sceneSpec.durationSeconds.toFloat(),
                            onValueChange = { viewModel.updateDuration(it.roundToInt()) },
                            valueRange = 5f..60f,
                            steps = 10,
                            colors = SliderDefaults.colors(
                                thumbColor = AmberCinema,
                                activeTrackColor = AmberCinema,
                                inactiveTrackColor = ObsidianElevated
                            ),
                            modifier = Modifier.testTag("duration_slider")
                        )
                    }

                    Button(
                        onClick = { viewModel.generateSceneFromPrompt() },
                        enabled = state.aiState !is AiGenState.Generating,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VioletLaser,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_ai_scene_button")
                    ) {
                        if (state.aiState is AiGenState.Generating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = TextPrimary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Merancang Adegan 3D...", style = MaterialTheme.typography.labelLarge)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Adegan 3D dengan AI", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (state.sceneSpec.directorNotes.isNotBlank()) {
                        Text(
                            text = "Arahan AI: ${state.sceneSpec.directorNotes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Camera Rig Selector Chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = CyanElectric, modifier = Modifier.size(16.dp))
                    Text("Rig Kamera Sinematik", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CameraRigMode.entries.forEach { rig ->
                        val selected = state.sceneSpec.cameraMode == rig.id
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.updateCameraMode(rig) },
                            label = { Text(rig.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanElectric.copy(alpha = 0.18f),
                                selectedLabelColor = CyanElectric,
                                containerColor = ObsidianCard,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                selectedBorderColor = CyanElectric,
                                borderColor = ObsidianHairline
                            ),
                            modifier = Modifier.testTag("camera_rig_${rig.id}")
                        )
                    }
                }
            }

            // Visual Style Presets Strip (with generated high-res thumbnails)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Preset Dunia 3D", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ScenePreset.entries.forEach { preset ->
                        val isSelected = state.sceneSpec.scenePreset == preset.id
                        PresetThumbnailCard(
                            preset = preset,
                            selected = isSelected,
                            onClick = { viewModel.selectPreset(preset) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    if (showInspectorSheet) {
        ModalBottomSheet(
            onDismissRequest = { showInspectorSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ObsidianCard,
            contentColor = TextPrimary
        ) {
            InspectorSheetContent(
                state = state,
                viewModel = viewModel,
                onClose = { showInspectorSheet = false }
            )
        }
    }

    if (showExportSheet) {
        ModalBottomSheet(
            onDismissRequest = { showExportSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ObsidianCard,
            contentColor = TextPrimary
        ) {
            ExportSheetContent(
                state = state,
                viewModel = viewModel,
                onStartExport = {
                    showExportSheet = false
                    viewModel.startRenderExport()
                    onNavigateToRenders()
                }
            )
        }
    }
}

@Composable
private fun HudBadge(text: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = ObsidianVoid.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun PresetThumbnailCard(
    preset: ScenePreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val thumbRes = when (preset) {
        ScenePreset.NEON_CYBER_CITY -> R.drawable.img_preset_cyber
        ScenePreset.CRYSTAL_COSMOS -> R.drawable.img_preset_cosmos
        ScenePreset.SOLAR_MONOLITH -> R.drawable.img_preset_monolith
        else -> null
    }
    val previewPainter = if (LocalInspectionMode.current && thumbRes != null) {
        painterResource(thumbRes)
    } else null

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianCard,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) CyanElectric else ObsidianHairline),
        modifier = Modifier
            .width(152.dp)
            .clickable(onClick = onClick)
            .testTag("preset_card_${preset.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .background(
                        when (preset) {
                            ScenePreset.OCEAN_PRISM -> Brush.linearGradient(listOf(Color(0xFF041C2C), Color(0xFF0284C7)))
                            ScenePreset.QUANTUM_HELIX -> Brush.linearGradient(listOf(Color(0xFF07211B), Color(0xFF7C3AED)))
                            ScenePreset.VOLCANIC_FORGE -> Brush.linearGradient(listOf(Color(0xFF2B0909), Color(0xFFEA580C)))
                            else -> Brush.linearGradient(listOf(ObsidianElevated, ObsidianVoid))
                        }
                    )
            ) {
                if (thumbRes != null) {
                    AsyncImage(
                        model = thumbRes,
                        contentDescription = preset.label,
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.65f))))
                )
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = preset.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) CyanElectric else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preset.tagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun InspectorSheetContent(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onClose: () -> Unit
) {
    val s = state.sceneSpec
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Inspektor Shader & Cahaya", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        LabeledSlider("Intensitas Bloom", s.bloomStrength.toFloat(), 0.2f..2.0f, "${String.format(java.util.Locale.US, "%.2f", s.bloomStrength)}") {
            viewModel.updateLighting(bloom = it.toDouble())
        }
        LabeledSlider("Exposure ACES", s.exposure.toFloat(), 0.6f..1.6f, "${String.format(java.util.Locale.US, "%.2f", s.exposure)}") {
            viewModel.updateLighting(exposure = it.toDouble())
        }
        LabeledSlider("Kepadatan Kabut", s.fogDensity.toFloat(), 0.01f..0.08f, "${String.format(java.util.Locale.US, "%.3f", s.fogDensity)}") {
            viewModel.updateLighting(fogDensity = it.toDouble())
        }
        LabeledSlider("Refleksi Metalik", s.metallic.toFloat(), 0.1f..1.0f, "${(s.metallic * 100).roundToInt()}%") {
            viewModel.updateLighting(metallic = it.toDouble())
        }
        LabeledSlider("Jumlah Partikel", s.particleCount.toFloat(), 150f..2000f, "${s.particleCount}") {
            viewModel.updateParticleCount(it.roundToInt())
        }
        Button(
            onClick = onClose,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanElectric, contentColor = ObsidianVoid),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Terapkan", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ExportSheetContent(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onStartExport: () -> Unit
) {
    val estBytes = estimateRenderSizeBytes(state.resolution, state.codec, state.sceneSpec.fps, state.sceneSpec.durationSeconds)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Ekspor Video 3D Sinematik", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)

        // Resolution Selector
        Text("Resolusi Output", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ResolutionPreset.entries.forEach { res ->
                val selected = state.resolution == res
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.updateResolution(res) },
                    label = { Text("${res.shortLabel}") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AmberCinema.copy(alpha = 0.2f),
                        selectedLabelColor = AmberCinema,
                        containerColor = ObsidianElevated,
                        labelColor = TextSecondary
                    ),
                    modifier = Modifier.testTag("res_chip_${res.id}")
                )
            }
        }

        // FPS & Codec
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(24, 30, 60).forEach { fps ->
                val selected = state.sceneSpec.fps == fps
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.updateFps(fps) },
                    label = { Text("${fps} fps") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanElectric.copy(alpha = 0.2f),
                        selectedLabelColor = CyanElectric,
                        containerColor = ObsidianElevated,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CodecProfile.entries.forEach { codec ->
                val selected = state.codec == codec
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.updateCodec(codec) },
                    label = { Text(codec.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = VioletLaser.copy(alpha = 0.22f),
                        selectedLabelColor = TextPrimary,
                        containerColor = ObsidianElevated,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        // Render Mode (Offline vs Cloud Sync)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RenderMode.entries.forEach { mode ->
                val selected = state.renderMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.updateRenderMode(mode) },
                    label = { Text(mode.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldOk.copy(alpha = 0.2f),
                        selectedLabelColor = EmeraldOk,
                        containerColor = ObsidianElevated,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianVoid,
            border = BorderStroke(1.dp, ObsidianHairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("${state.resolution.width} × ${state.resolution.height} • ${state.sceneSpec.durationSeconds}d", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Text("Estimasi ukuran optimal", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Text(formatBytes(estBytes), style = MaterialTheme.typography.titleMedium, color = AmberCinema)
            }
        }

        Button(
            onClick = onStartExport,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AmberCinema, contentColor = ObsidianVoid),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("start_export_button")
        ) {
            Icon(Icons.Rounded.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Mulai Render MP4 Sekarang", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = CyanElectric)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = CyanElectric,
                activeTrackColor = CyanElectric,
                inactiveTrackColor = ObsidianElevated
            )
        )
    }
}
