package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject

enum class ResolutionPreset(
    val id: String,
    val label: String,
    val shortLabel: String,
    val width: Int,
    val height: Int,
    val mbPerMinuteBase: Double
) {
    HD_720P("HD_720P", "720p HD", "720P", 1280, 720, 48.0),
    FHD_1080P("FHD_1080P", "1080p Full HD", "1080P", 1920, 1080, 110.0),
    QHD_2K("QHD_2K", "2K QHD", "2K", 2560, 1440, 210.0),
    UHD_4K("UHD_4K", "4K Ultra HD", "4K", 3840, 2160, 440.0);

    companion object {
        fun fromId(raw: String?): ResolutionPreset =
            entries.firstOrNull { it.id == raw } ?: UHD_4K
    }
}

enum class CodecProfile(val id: String, val label: String, val sizeMultiplier: Double) {
    H264_HIGH("H264_HIGH", "H.264 High", 1.0),
    HEVC_OPT("HEVC_OPT", "HEVC Optimal", 0.62);

    companion object {
        fun fromId(raw: String?): CodecProfile =
            entries.firstOrNull { it.id == raw } ?: H264_HIGH
    }
}

enum class RenderMode(val id: String, val label: String) {
    OFFLINE_LOCAL("OFFLINE_LOCAL", "Offline Lokal"),
    CLOUD_SYNC("CLOUD_SYNC", "Cloud Sync");

    companion object {
        fun fromId(raw: String?): RenderMode =
            entries.firstOrNull { it.id == raw } ?: OFFLINE_LOCAL
    }
}

enum class RenderStatus(val id: String, val label: String) {
    QUEUED("QUEUED", "Antrean"),
    RENDERING("RENDERING", "Merender"),
    COMPLETED("COMPLETED", "Selesai"),
    ARCHIVED("ARCHIVED", "Arsip Cloud"),
    FAILED("FAILED", "Gagal");

    companion object {
        fun fromId(raw: String?): RenderStatus =
            entries.firstOrNull { it.id == raw } ?: COMPLETED
    }
}

enum class ScenePreset(val id: String, val label: String, val tagline: String) {
    CRYSTAL_COSMOS("crystal_cosmos", "Crystal Cosmos", "Kristal & cincin orbit"),
    NEON_CYBER_CITY("neon_cyber_city", "Neon Cyber City", "Metropolis hujan neon"),
    SOLAR_MONOLITH("solar_monolith", "Solar Monolith", "Monolit emas & krom"),
    OCEAN_PRISM("ocean_prism", "Ocean Prism", "Ombak prismatik 3D"),
    QUANTUM_HELIX("quantum_helix", "Quantum Helix", "DNA kuantum bercahaya"),
    VOLCANIC_FORGE("volcanic_forge", "Volcanic Forge", "Magma & puncak basalt");

    companion object {
        fun fromId(raw: String?): ScenePreset =
            entries.firstOrNull { it.id == raw } ?: CRYSTAL_COSMOS
    }
}

enum class CameraRigMode(val id: String, val label: String) {
    ORBIT("orbit", "Orbit"),
    DOLLY("dolly", "Dolly"),
    DRONE("drone", "Drone"),
    CRANE("crane", "Crane"),
    SPIRAL("spiral", "Spiral");

    companion object {
        fun fromId(raw: String?): CameraRigMode =
            entries.firstOrNull { it.id == raw } ?: ORBIT
    }
}

data class KeyframeSpec(
    val timeSec: Double = 0.0,
    val label: String = "Intro",
    val cameraAction: String = "Reveal",
    val intensity: Double = 1.0,
    val accentShiftHex: String = "#00E5FF"
)

data class Scene3DSpec(
    val title: String = "Crystal Cosmos",
    val directorNotes: String = "Pencahayaan sinematik rim cyan dan aksen emas di ruang nebula obsidian.",
    val scenePreset: String = ScenePreset.CRYSTAL_COSMOS.id,
    val durationSeconds: Int = 30,
    val fps: Int = 60,
    val primaryHex: String = "#00E5FF",
    val secondaryHex: String = "#A855F7",
    val accentHex: String = "#FFB547",
    val fogHex: String = "#080C17",
    val skyTopHex: String = "#05070E",
    val skyBottomHex: String = "#13203A",
    val cameraMode: String = CameraRigMode.ORBIT.id,
    val cameraSpeed: Double = 1.0,
    val cameraFov: Double = 50.0,
    val cameraHeight: Double = 2.8,
    val cameraDistance: Double = 11.2,
    val targetY: Double = 1.4,
    val keyIntensity: Double = 1.4,
    val rimIntensity: Double = 1.6,
    val bloomStrength: Double = 1.15,
    val fogDensity: Double = 0.032,
    val exposure: Double = 1.18,
    val metallic: Double = 0.88,
    val roughness: Double = 0.18,
    val particleCount: Int = 950,
    val particleSpeed: Double = 1.0,
    val particleSpread: Double = 24.0,
    val particleColorHex: String = "#00E5FF",
    val keyframes: List<KeyframeSpec> = defaultKeyframes(30, "#00E5FF", "#FFB547", "#A855F7")
) {
    fun toEngineJson(): String = JSONObject().apply {
        put("title", title)
        put("scenePreset", scenePreset)
        put("durationSeconds", durationSeconds.coerceIn(5, 60))
        put("fps", fps.coerceIn(24, 60))
        put("palette", JSONObject().apply {
            put("primaryHex", primaryHex)
            put("secondaryHex", secondaryHex)
            put("accentHex", accentHex)
            put("fogHex", fogHex)
            put("skyTopHex", skyTopHex)
            put("skyBottomHex", skyBottomHex)
        })
        put("camera", JSONObject().apply {
            put("mode", cameraMode)
            put("speed", cameraSpeed)
            put("fov", cameraFov)
            put("height", cameraHeight)
            put("distance", cameraDistance)
            put("targetY", targetY)
        })
        put("lighting", JSONObject().apply {
            put("keyIntensity", keyIntensity)
            put("rimIntensity", rimIntensity)
            put("bloomStrength", bloomStrength)
            put("fogDensity", fogDensity)
            put("exposure", exposure)
            put("metallic", metallic)
            put("roughness", roughness)
        })
        put("particles", JSONObject().apply {
            put("count", particleCount.coerceIn(100, 2000))
            put("speed", particleSpeed)
            put("spread", particleSpread)
            put("colorHex", particleColorHex)
        })
        put("keyframes", JSONArray().apply {
            keyframes.forEach { kf ->
                put(JSONObject().apply {
                    put("timeSec", kf.timeSec)
                    put("label", kf.label)
                    put("cameraAction", kf.cameraAction)
                    put("intensity", kf.intensity)
                    put("accentShiftHex", kf.accentShiftHex)
                })
            }
        })
    }.toString()

    companion object {
        fun defaultKeyframes(dur: Int, c1: String, c2: String, c3: String): List<KeyframeSpec> {
            val d = dur.coerceIn(5, 60).toDouble()
            return listOf(
                KeyframeSpec(0.0, "Establish", "Wide Reveal", 0.8, c1),
                KeyframeSpec(d * 0.35, "Build", "Dolly Push", 1.05, c2),
                KeyframeSpec(d * 0.7, "Climax", "Hero Orbit", 1.28, c3),
                KeyframeSpec(d, "Outro", "Crane Pull", 0.9, c1)
            )
        }

        fun fromJson(jsonStr: String): Scene3DSpec {
            return try {
                val root = JSONObject(jsonStr)
                val pal = root.optJSONObject("palette")
                val cam = root.optJSONObject("camera")
                val lt = root.optJSONObject("lighting")
                val pt = root.optJSONObject("particles")
                val kfsArr = root.optJSONArray("keyframes")
                val dur = root.optInt("durationSeconds", 30).coerceIn(5, 60)
                val kfs = mutableListOf<KeyframeSpec>()
                if (kfsArr != null) {
                    for (i in 0 until kfsArr.length()) {
                        val o = kfsArr.optJSONObject(i) ?: continue
                        kfs.add(
                            KeyframeSpec(
                                timeSec = o.optDouble("timeSec", 0.0).coerceIn(0.0, dur.toDouble()),
                                label = o.optString("label", "Key ${i + 1}").take(28),
                                cameraAction = o.optString("cameraAction", "Orbit").take(36),
                                intensity = o.optDouble("intensity", 1.0).coerceIn(0.5, 1.8),
                                accentShiftHex = o.optString("accentShiftHex", "#00E5FF")
                            )
                        )
                    }
                }
                val primary = pal?.optString("primaryHex", "#00E5FF") ?: "#00E5FF"
                val secondary = pal?.optString("secondaryHex", "#A855F7") ?: "#A855F7"
                val accent = pal?.optString("accentHex", "#FFB547") ?: "#FFB547"
                Scene3DSpec(
                    title = root.optString("title", "Untitled 3D").take(120),
                    directorNotes = root.optString("directorNotes", "Visual 3D sinematik.").take(1000),
                    scenePreset = ScenePreset.fromId(root.optString("scenePreset")).id,
                    durationSeconds = dur,
                    fps = root.optInt("fps", 60).coerceIn(24, 60),
                    primaryHex = primary,
                    secondaryHex = secondary,
                    accentHex = accent,
                    fogHex = pal?.optString("fogHex", "#080C17") ?: "#080C17",
                    skyTopHex = pal?.optString("skyTopHex", "#05070E") ?: "#05070E",
                    skyBottomHex = pal?.optString("skyBottomHex", "#13203A") ?: "#13203A",
                    cameraMode = CameraRigMode.fromId(cam?.optString("mode")).id,
                    cameraSpeed = cam?.optDouble("speed", 1.0)?.coerceIn(0.25, 2.5) ?: 1.0,
                    cameraFov = cam?.optDouble("fov", 50.0)?.coerceIn(30.0, 80.0) ?: 50.0,
                    cameraHeight = cam?.optDouble("height", 2.8)?.coerceIn(0.8, 10.0) ?: 2.8,
                    cameraDistance = cam?.optDouble("distance", 11.2)?.coerceIn(5.0, 20.0) ?: 11.2,
                    targetY = cam?.optDouble("targetY", 1.4)?.coerceIn(-1.0, 4.0) ?: 1.4,
                    keyIntensity = lt?.optDouble("keyIntensity", 1.4)?.coerceIn(0.5, 2.5) ?: 1.4,
                    rimIntensity = lt?.optDouble("rimIntensity", 1.6)?.coerceIn(0.5, 2.8) ?: 1.6,
                    bloomStrength = lt?.optDouble("bloomStrength", 1.15)?.coerceIn(0.2, 2.2) ?: 1.15,
                    fogDensity = lt?.optDouble("fogDensity", 0.032)?.coerceIn(0.008, 0.09) ?: 0.032,
                    exposure = lt?.optDouble("exposure", 1.18)?.coerceIn(0.6, 1.8) ?: 1.18,
                    metallic = lt?.optDouble("metallic", 0.88)?.coerceIn(0.0, 1.0) ?: 0.88,
                    roughness = lt?.optDouble("roughness", 0.18)?.coerceIn(0.05, 0.95) ?: 0.18,
                    particleCount = pt?.optInt("count", 950)?.coerceIn(100, 2000) ?: 950,
                    particleSpeed = pt?.optDouble("speed", 1.0)?.coerceIn(0.2, 3.0) ?: 1.0,
                    particleSpread = pt?.optDouble("spread", 24.0)?.coerceIn(10.0, 36.0) ?: 24.0,
                    particleColorHex = pt?.optString("colorHex", primary) ?: primary,
                    keyframes = if (kfs.isNotEmpty()) kfs else defaultKeyframes(dur, primary, accent, secondary)
                )
            } catch (_: Exception) {
                Scene3DSpec()
            }
        }

        fun starterForPreset(preset: ScenePreset): Scene3DSpec = when (preset) {
            ScenePreset.CRYSTAL_COSMOS -> Scene3DSpec(
                title = "Crystal Cosmos 4K",
                directorNotes = "Kristal oktahedron reflektif dikelilingi cincin orbit emas & cyan di nebula bintang.",
                scenePreset = preset.id,
                primaryHex = "#00E5FF", secondaryHex = "#A855F7", accentHex = "#FFB547",
                fogHex = "#080C17", skyTopHex = "#04060D", skyBottomHex = "#14223B",
                cameraMode = CameraRigMode.ORBIT.id, bloomStrength = 1.25
            )
            ScenePreset.NEON_CYBER_CITY -> Scene3DSpec(
                title = "Neon Cyber Metropolis",
                directorNotes = "Kamera drone menembus ngarai gedung pencakar langit neon saat hujan malam.",
                scenePreset = preset.id,
                primaryHex = "#00E5FF", secondaryHex = "#A855F7", accentHex = "#FF4DA6",
                fogHex = "#0A0918", skyTopHex = "#06040F", skyBottomHex = "#1F133A",
                cameraMode = CameraRigMode.DRONE.id, bloomStrength = 1.35, fogDensity = 0.042
            )
            ScenePreset.SOLAR_MONOLITH -> Scene3DSpec(
                title = "Solar Monolith",
                directorNotes = "Monolit obsidian raksasa melayang di atas ombak krom cair dengan sinar god-ray keemasan.",
                scenePreset = preset.id,
                primaryHex = "#FFB547", secondaryHex = "#00B8A9", accentHex = "#FFD580",
                fogHex = "#14100A", skyTopHex = "#091018", skyBottomHex = "#3A2811",
                cameraMode = CameraRigMode.CRANE.id, bloomStrength = 1.3, particleColorHex = "#FFD580"
            )
            ScenePreset.OCEAN_PRISM -> Scene3DSpec(
                title = "Ocean Prism Horizon",
                directorNotes = "Prisma melayang di atas gelombang laut digital dengan kilau spekular teal.",
                scenePreset = preset.id,
                primaryHex = "#00E5FF", secondaryHex = "#3B82F6", accentHex = "#38BDF8",
                fogHex = "#05131E", skyTopHex = "#040914", skyBottomHex = "#0F2F44",
                cameraMode = CameraRigMode.DOLLY.id, particleColorHex = "#67E8F9"
            )
            ScenePreset.QUANTUM_HELIX -> Scene3DSpec(
                title = "Quantum Helix",
                directorNotes = "Struktur heliks ganda bercahaya neon berputar sinkron dalam ruang kuantum.",
                scenePreset = preset.id,
                primaryHex = "#10B981", secondaryHex = "#A855F7", accentHex = "#00E5FF",
                fogHex = "#070C14", skyTopHex = "#04060B", skyBottomHex = "#112430",
                cameraMode = CameraRigMode.SPIRAL.id, particleColorHex = "#10B981"
            )
            ScenePreset.VOLCANIC_FORGE -> Scene3DSpec(
                title = "Volcanic Forge",
                directorNotes = "Inti energi magma membara di antara puncak basalt vulkanik dan percikan bara.",
                scenePreset = preset.id,
                primaryHex = "#FF6B35", secondaryHex = "#EF4444", accentHex = "#FFB547",
                fogHex = "#160807", skyTopHex = "#0A0405", skyBottomHex = "#3D120D",
                cameraMode = CameraRigMode.ORBIT.id, particleColorHex = "#FF8C42", bloomStrength = 1.4
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val directorNotes: String = "",
    val scenePreset: String = ScenePreset.CRYSTAL_COSMOS.id,
    val durationSeconds: Long = 30L,
    val resolution: String = ResolutionPreset.UHD_4K.id,
    val fps: Long = 60L,
    val cameraMode: String = CameraRigMode.ORBIT.id,
    val sceneSpecJson: String = "",
    val cloudSynced: Boolean = true,
    val storageBytesEstimate: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RenderRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val projectTitle: String = "",
    val resolution: String = ResolutionPreset.UHD_4K.id,
    val codec: String = CodecProfile.H264_HIGH.id,
    val fps: Long = 60L,
    val durationSeconds: Long = 30L,
    val fileSizeBytes: Long = 0L,
    val renderMode: String = RenderMode.OFFLINE_LOCAL.id,
    val status: String = RenderStatus.COMPLETED.id,
    val localAvailable: Boolean = true,
    val localFileName: String = "",
    val sceneSpecJson: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoragePreferences(
    val userId: String = "",
    val storageBudgetMb: Long = 2048L,
    val autoCleanCache: Boolean = true,
    val offlineOnlyMode: Boolean = false,
    val defaultResolution: String = ResolutionPreset.UHD_4K.id,
    val defaultFps: Long = 60L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class EngineTelemetry(
    val fps: Int = 60,
    val timeSec: Double = 0.0,
    val durationSec: Double = 30.0,
    val frameIndex: Int = 0,
    val totalFrames: Int = 1800,
    val drawCalls: Int = 0,
    val webglVersion: String = "WebGL2",
    val resolutionLabel: String = "4K UHD"
)

data class RenderProgressState(
    val active: Boolean = false,
    val projectTitle: String = "",
    val progress: Float = 0f,
    val currentFrame: Int = 0,
    val totalFrames: Int = 0,
    val stageLabel: String = "",
    val resolutionLabel: String = "4K",
    val estimatedSizeMb: Double = 0.0
)

data class StorageBreakdown(
    val rendersBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val recipesBytes: Long = 0L,
    val freeDeviceBytes: Long = 0L,
    val localFileCount: Int = 0,
    val archivedCount: Int = 0
) {
    val totalAppBytes: Long get() = rendersBytes + cacheBytes + recipesBytes
}

fun estimateRenderSizeBytes(resolution: ResolutionPreset, codec: CodecProfile, fps: Int, durationSec: Int): Long {
    val fpsFactor = (fps / 60.0).coerceIn(0.4, 1.0)
    val durFactor = (durationSec / 60.0).coerceIn(0.08, 1.0)
    val mb = resolution.mbPerMinuteBase * codec.sizeMultiplier * (0.6 + 0.4 * fpsFactor) * durFactor
    return (mb * 1024.0 * 1024.0).toLong().coerceAtLeast(256_000L)
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(java.util.Locale.US, "%.2f GB", gb)
}

fun formatTimecode(seconds: Double): String {
    val clamped = seconds.coerceAtLeast(0.0)
    val mins = (clamped / 60.0).toInt()
    val secs = (clamped % 60.0).toInt()
    val tenths = ((clamped - clamped.toInt()) * 10).toInt()
    return String.format(java.util.Locale.US, "%02d:%02d.%d", mins, secs, tenths)
}
