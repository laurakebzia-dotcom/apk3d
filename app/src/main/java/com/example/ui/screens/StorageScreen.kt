package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.StorageBreakdown
import com.example.model.StoragePreferences
import com.example.model.formatBytes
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
fun StorageScreen(
    userEmail: String?,
    userDisplayName: String?,
    breakdown: StorageBreakdown,
    preferences: StoragePreferences,
    onClearCache: () -> Unit,
    onArchiveAll: () -> Unit,
    onUpdateBudgetMb: (Long) -> Unit,
    onToggleAutoClean: (Boolean) -> Unit,
    onToggleOfflineOnly: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val budgetBytes = (preferences.storageBudgetMb.coerceAtLeast(256L) * 1024L * 1024L)
    val usedRatio = (breakdown.totalAppBytes.toFloat() / budgetBytes.toFloat()).coerceIn(0.01f, 1f)

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Penyimpanan & Cloud", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        text = "Kelola kuota lokal, bersihkan cache frame, dan optimalkan arsip cloud secara otomatis.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            // Storage Gauge Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(164.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokeWidth = 14.dp.toPx()
                                drawArc(
                                    color = ObsidianElevated,
                                    startAngle = 140f,
                                    sweepAngle = 260f,
                                    useCenter = false,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = if (usedRatio > 0.85f) AmberCinema else CyanElectric,
                                    startAngle = 140f,
                                    sweepAngle = 260f * usedRatio,
                                    useCenter = false,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = formatBytes(breakdown.totalAppBytes),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "dari ${preferences.storageBudgetMb} MB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            LegendStat("MP4 Lokal", formatBytes(breakdown.rendersBytes), CyanElectric)
                            LegendStat("Cache Frame", formatBytes(breakdown.cacheBytes), AmberCinema)
                            LegendStat("Resep Cloud", formatBytes(breakdown.recipesBytes), VioletLaser)
                        }

                        Text(
                            text = "Ruang perangkat tersedia: ${formatBytes(breakdown.freeDeviceBytes)} • ${breakdown.localFileCount} lokal • ${breakdown.archivedCount} arsip cloud",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // One-tap Optimization Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onClearCache,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanElectric, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("clear_cache_button")
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Hapus Cache", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onArchiveAll,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AmberCinema.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("archive_all_button")
                    ) {
                        Icon(Icons.Rounded.Archive, contentDescription = null, tint = AmberCinema, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Arsipkan MP4", color = TextPrimary)
                    }
                }
            }

            // Storage Budget & Toggles
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Pengaturan Optimalisasi", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Batas Kuota Lokal", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                Text("${preferences.storageBudgetMb} MB", style = MaterialTheme.typography.labelMedium, color = AmberCinema)
                            }
                            Slider(
                                value = preferences.storageBudgetMb.toFloat(),
                                onValueChange = { onUpdateBudgetMb(it.roundToInt().toLong()) },
                                valueRange = 512f..8192f,
                                steps = 14,
                                colors = SliderDefaults.colors(
                                    thumbColor = AmberCinema,
                                    activeTrackColor = AmberCinema,
                                    inactiveTrackColor = ObsidianElevated
                                ),
                                modifier = Modifier.testTag("storage_budget_slider")
                            )
                        }

                        PreferenceToggleRow(
                            title = "Bersihkan cache otomatis",
                            subtitle = "Hapus file sementara segera setelah MP4 selesai",
                            checked = preferences.autoCleanCache,
                            onCheckedChange = onToggleAutoClean,
                            testTag = "toggle_auto_clean"
                        )

                        PreferenceToggleRow(
                            title = "Mode Render Offline Prioritas",
                            subtitle = "Simpan render secara lokal tanpa mengunggah otomatis",
                            checked = preferences.offlineOnlyMode,
                            onCheckedChange = onToggleOfflineOnly,
                            testTag = "toggle_offline_mode"
                        )
                    }
                }
            }

            // Account & Cloud Profile Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = EmeraldOk.copy(alpha = 0.16f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = EmeraldOk)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(userDisplayName?.takeIf { it.isNotBlank() } ?: "Kreator Cine3D", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(userEmail ?: "Google Account Terhubung", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Icon(Icons.Rounded.CloudDone, contentDescription = "Cloud Active", tint = EmeraldOk)
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Keluar dari Akun", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun LegendStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.labelLarge, color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}

@Composable
private fun PreferenceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianVoid,
                checkedTrackColor = CyanElectric
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
