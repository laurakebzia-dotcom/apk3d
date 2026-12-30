package com.example.ui.screens

import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.OfflineRenderEngine
import com.example.model.RenderProgressState
import com.example.model.RenderRecord
import com.example.model.RenderStatus
import com.example.model.ResolutionPreset
import com.example.model.formatBytes
import com.example.ui.DataLoadState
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

@Composable
fun RendersScreen(
    rendersState: DataLoadState<List<RenderRecord>>,
    renderProgress: RenderProgressState,
    renderEngine: OfflineRenderEngine,
    onSaveToGallery: (RenderRecord) -> Unit,
    onArchive: (RenderRecord) -> Unit,
    onDelete: (RenderRecord) -> Unit,
    onReloadRecipe: (RenderRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var playingRecord by remember { mutableStateOf<RenderRecord?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Antrean & Ekspor MP4", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        text = "Putar hasil render lokal, simpan ke Galeri tanpa izin penyimpanan luas, atau arsipkan ke cloud.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            if (renderProgress.active) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ObsidianCard,
                        border = BorderStroke(1.dp, AmberCinema.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Sedang Merender: ${renderProgress.projectTitle}", style = MaterialTheme.typography.titleMedium, color = AmberCinema, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${(renderProgress.progress * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = CyanElectric)
                            }
                            LinearProgressIndicator(
                                progress = { renderProgress.progress },
                                color = AmberCinema,
                                trackColor = ObsidianElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                            Text(
                                text = "${renderProgress.stageLabel} • Frame ${renderProgress.currentFrame}/${renderProgress.totalFrames} (${renderProgress.resolutionLabel})",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            when (rendersState) {
                is DataLoadState.Loading -> {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = CyanElectric)
                        }
                    }
                }
                is DataLoadState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(rendersState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(14.dp))
                        }
                    }
                }
                is DataLoadState.Success -> {
                    if (rendersState.data.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = ObsidianCard,
                                border = BorderStroke(1.dp, ObsidianHairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = AmberCinema, modifier = Modifier.size(38.dp))
                                    Text("Belum ada video yang diekspor", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text("Buka tab Studio lalu ketuk Ekspor 4K untuk merender animasi 3D MP4 secara offline.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                            }
                        }
                    } else {
                        items(rendersState.data, key = { it.id }) { record ->
                            val localFileExists = remember(record.localFileName, record.localAvailable) {
                                record.localAvailable && renderEngine.getRenderFile(record.localFileName) != null
                            }
                            RenderItemCard(
                                record = record,
                                localFileExists = localFileExists,
                                onPlay = { playingRecord = record },
                                onShare = {
                                    renderEngine.buildShareIntent(record.localFileName, record.projectTitle)?.let { intent ->
                                        context.startActivity(android.content.Intent.createChooser(intent, "Bagikan Video 3D"))
                                    }
                                },
                                onSaveGallery = { onSaveToGallery(record) },
                                onArchive = { onArchive(record) },
                                onDelete = { onDelete(record) },
                                onReloadRecipe = { onReloadRecipe(record) }
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    playingRecord?.let { rec ->
        val file = renderEngine.getRenderFile(rec.localFileName)
        if (file != null) {
            Dialog(
                onDismissRequest = { playingRecord = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianHairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(rec.projectTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            IconButton(onClick = { playingRecord = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Tutup pemutar", tint = TextPrimary)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianVoid)
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        setVideoPath(file.absolutePath)
                                        val controller = MediaController(ctx)
                                        controller.setAnchorView(this)
                                        setMediaController(controller)
                                        setOnPreparedListener { mp ->
                                            mp.isLooping = true
                                            start()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Text(
                            text = "${ResolutionPreset.fromId(rec.resolution).label} • ${rec.fps}fps • ${rec.durationSeconds}d • ${formatBytes(rec.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberCinema
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderItemCard(
    record: RenderRecord,
    localFileExists: Boolean,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onSaveGallery: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onReloadRecipe: () -> Unit
) {
    val res = ResolutionPreset.fromId(record.resolution)
    val isArchived = record.status == RenderStatus.ARCHIVED.id || !localFileExists
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianHairline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("render_card_${record.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(record.projectTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${res.shortLabel} • ${record.fps}fps • ${record.durationSeconds}d • ${formatBytes(record.fileSizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberCinema
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = (if (isArchived) VioletLaser else EmeraldOk).copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isArchived) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = VioletLaser, modifier = Modifier.size(13.dp))
                        }
                        Text(
                            text = if (isArchived) "ARSIP CLOUD" else "LOKAL MP4",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isArchived) VioletLaser else EmeraldOk
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (localFileExists) {
                    Button(
                        onClick = onPlay,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanElectric, contentColor = ObsidianVoid),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Putar", fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onSaveGallery, modifier = Modifier.testTag("save_gallery_${record.id}")) {
                        Icon(Icons.Rounded.Download, contentDescription = "Simpan ke Galeri", tint = TextPrimary)
                    }
                    IconButton(onClick = onShare, modifier = Modifier.testTag("share_render_${record.id}")) {
                        Icon(Icons.Rounded.Share, contentDescription = "Bagikan MP4", tint = TextPrimary)
                    }
                    IconButton(onClick = onArchive, modifier = Modifier.testTag("archive_render_${record.id}")) {
                        Icon(Icons.Rounded.Archive, contentDescription = "Arsipkan ke cloud & hapus file lokal", tint = AmberCinema)
                    }
                } else {
                    OutlinedButton(
                        onClick = onReloadRecipe,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, VioletLaser.copy(alpha = 0.5f)),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = null, tint = VioletLaser, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Muat Ulang di Studio", color = TextPrimary)
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_render_${record.id}")) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus riwayat render", tint = TextSecondary)
                }
            }
        }
    }
}
