package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CineAiRepository
import com.example.data.CineFirestoreRepository
import com.example.data.OfflineRenderEngine
import com.example.model.CameraRigMode
import com.example.model.CodecProfile
import com.example.model.EngineTelemetry
import com.example.model.RenderMode
import com.example.model.RenderProgressState
import com.example.model.RenderRecord
import com.example.model.RenderStatus
import com.example.model.ResolutionPreset
import com.example.model.Scene3DSpec
import com.example.model.ScenePreset
import com.example.model.StorageBreakdown
import com.example.model.StoragePreferences
import com.example.model.VideoProject
import com.example.model.estimateRenderSizeBytes
import com.example.model.formatBytes
import com.example.ui.components.WebGlViewportController
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface DataLoadState<out T> {
    data object Loading : DataLoadState<Nothing>
    data class Success<T>(val data: T) : DataLoadState<T>
    data class Error(val message: String) : DataLoadState<Nothing>
}

sealed interface AiGenState {
    data object Idle : AiGenState
    data class Generating(val streamedChars: Int) : AiGenState
    data class Success(val title: String) : AiGenState
    data class Error(val message: String) : AiGenState
}

data class StudioUiState(
    val activeProjectId: String? = null,
    val promptText: String = "Terbang drone sinematik melewati kota neon cyberpunk hujan dengan pantulan cyan dan emas",
    val sceneSpec: Scene3DSpec = Scene3DSpec.starterForPreset(ScenePreset.CRYSTAL_COSMOS),
    val resolution: ResolutionPreset = ResolutionPreset.UHD_4K,
    val codec: CodecProfile = CodecProfile.HEVC_OPT,
    val renderMode: RenderMode = RenderMode.OFFLINE_LOCAL,
    val isPlaying: Boolean = true,
    val letterboxEnabled: Boolean = true,
    val telemetry: EngineTelemetry = EngineTelemetry(),
    val aiState: AiGenState = AiGenState.Idle,
    val renderProgress: RenderProgressState = RenderProgressState(),
    val storageBreakdown: StorageBreakdown = StorageBreakdown(),
    val preferences: StoragePreferences = StoragePreferences(),
    val isSavingProject: Boolean = false
)

class StudioViewModel(
    private val userId: String,
    private val aiRepo: CineAiRepository,
    private val firestoreRepo: CineFirestoreRepository,
    val renderEngine: OfflineRenderEngine
) : ViewModel() {

    val viewportController = WebGlViewportController()

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val projectsState: StateFlow<DataLoadState<List<VideoProject>>> =
        firestoreRepo.observeProjects(userId)
            .map<List<VideoProject>, DataLoadState<List<VideoProject>>> { DataLoadState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                emit(DataLoadState.Error(root.message ?: "Gagal memuat proyek cloud."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataLoadState.Loading
            )

    val rendersState: StateFlow<DataLoadState<List<RenderRecord>>> =
        firestoreRepo.observeRenders(userId)
            .map<List<RenderRecord>, DataLoadState<List<RenderRecord>>> { DataLoadState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                emit(DataLoadState.Error(root.message ?: "Gagal memuat riwayat render."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataLoadState.Loading
            )

    init {
        viewModelScope.launch {
            firestoreRepo.observePreferences(userId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                }
                .collect { prefs ->
                    _uiState.update { state ->
                        state.copy(
                            preferences = prefs.copy(userId = userId),
                            renderMode = if (prefs.offlineOnlyMode) RenderMode.OFFLINE_LOCAL else state.renderMode
                        )
                    }
                }
        }
        refreshStorageMetrics()
    }

    fun updatePrompt(value: String) {
        _uiState.update { it.copy(promptText = value.take(1200)) }
    }

    fun selectPreset(preset: ScenePreset) {
        val cur = _uiState.value.sceneSpec
        val starter = Scene3DSpec.starterForPreset(preset).copy(
            durationSeconds = cur.durationSeconds,
            fps = cur.fps
        )
        _uiState.update {
            it.copy(
                activeProjectId = null,
                sceneSpec = starter,
                promptText = starter.directorNotes,
                aiState = AiGenState.Idle
            )
        }
        viewportController.resetOrbit()
        _events.tryEmit("Preset ${preset.label} dimuat di viewport 3D")
    }

    fun updateDuration(seconds: Int) {
        val clamped = seconds.coerceIn(5, 60)
        _uiState.update { state ->
            val ratio = clamped.toDouble() / state.sceneSpec.durationSeconds.coerceAtLeast(1)
            val scaledKfs = state.sceneSpec.keyframes.map { kf ->
                kf.copy(timeSec = (kf.timeSec * ratio).coerceIn(0.0, clamped.toDouble()))
            }
            state.copy(sceneSpec = state.sceneSpec.copy(durationSeconds = clamped, keyframes = scaledKfs))
        }
    }

    fun updateFps(fps: Int) {
        val safeFps = fps.coerceIn(24, 60)
        _uiState.update { it.copy(sceneSpec = it.sceneSpec.copy(fps = safeFps)) }
    }

    fun updateCameraMode(mode: CameraRigMode) {
        _uiState.update { it.copy(sceneSpec = it.sceneSpec.copy(cameraMode = mode.id)) }
        viewportController.setCameraMode(mode.id)
    }

    fun updateLighting(
        bloom: Double? = null,
        fogDensity: Double? = null,
        exposure: Double? = null,
        keyIntensity: Double? = null,
        metallic: Double? = null
    ) {
        _uiState.update { state ->
            val s = state.sceneSpec
            state.copy(
                sceneSpec = s.copy(
                    bloomStrength = bloom ?: s.bloomStrength,
                    fogDensity = fogDensity ?: s.fogDensity,
                    exposure = exposure ?: s.exposure,
                    keyIntensity = keyIntensity ?: s.keyIntensity,
                    metallic = metallic ?: s.metallic
                )
            )
        }
    }

    fun updateParticleCount(count: Int) {
        _uiState.update { state ->
            state.copy(sceneSpec = state.sceneSpec.copy(particleCount = count.coerceIn(150, 2000)))
        }
    }

    fun updateResolution(res: ResolutionPreset) {
        _uiState.update { it.copy(resolution = res) }
        viewportController.setResolutionLabel(res.label)
    }

    fun updateCodec(codec: CodecProfile) {
        _uiState.update { it.copy(codec = codec) }
    }

    fun updateRenderMode(mode: RenderMode) {
        _uiState.update { it.copy(renderMode = mode) }
    }

    fun togglePlay() {
        _uiState.update { it.copy(isPlaying = !it.isPlaying) }
    }

    fun toggleLetterbox() {
        _uiState.update { it.copy(letterboxEnabled = !it.letterboxEnabled) }
    }

    fun seekTimeline(seconds: Double) {
        val dur = _uiState.value.sceneSpec.durationSeconds.toDouble()
        val safeSec = seconds.coerceIn(0.0, dur)
        viewportController.seekTo(safeSec)
        _uiState.update { it.copy(telemetry = it.telemetry.copy(timeSec = safeSec)) }
    }

    fun onTelemetry(telemetry: EngineTelemetry) {
        _uiState.update { it.copy(telemetry = telemetry) }
    }

    fun resetCameraOrbit() {
        viewportController.resetOrbit()
    }

    fun clearAiError() {
        _uiState.update { it.copy(aiState = AiGenState.Idle) }
    }

    fun generateSceneFromPrompt() {
        val state = _uiState.value
        val prompt = state.promptText.trim()
        if (prompt.length < 4) {
            _events.tryEmit("Tulis prompt minimal 4 karakter.")
            return
        }
        if (state.aiState is AiGenState.Generating) return

        viewModelScope.launch {
            _uiState.update { it.copy(aiState = AiGenState.Generating(0)) }
            val result = aiRepo.generate3DScene(
                userPrompt = prompt,
                durationSeconds = state.sceneSpec.durationSeconds,
                fps = state.sceneSpec.fps,
                onStreamProgress = { partial ->
                    _uiState.update { it.copy(aiState = AiGenState.Generating(partial.length)) }
                }
            )
            result.onSuccess { generatedSpec ->
                _uiState.update {
                    it.copy(
                        sceneSpec = generatedSpec,
                        aiState = AiGenState.Success(generatedSpec.title),
                        isPlaying = true
                    )
                }
                viewportController.resetOrbit()
                _events.tryEmit("Adegan 3D \"${generatedSpec.title}\" berhasil dibuat AI")
                if (!state.preferences.offlineOnlyMode) {
                    saveCurrentProjectInternal(silent = true)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(aiState = AiGenState.Error(err.localizedMessage ?: "Gagal menghubungi Gemini AI."))
                }
            }
        }
    }

    fun saveCurrentProject() {
        viewModelScope.launch { saveCurrentProjectInternal(silent = false) }
    }

    private suspend fun saveCurrentProjectInternal(silent: Boolean) {
        val state = _uiState.value
        _uiState.update { it.copy(isSavingProject = true) }
        val res = firestoreRepo.saveProject(
            existingProjectId = state.activeProjectId,
            prompt = state.promptText,
            spec = state.sceneSpec,
            resolution = state.resolution,
            codec = state.codec
        )
        _uiState.update { it.copy(isSavingProject = false) }
        res.onSuccess { id ->
            _uiState.update { it.copy(activeProjectId = id) }
            refreshStorageMetrics()
            if (!silent) _events.tryEmit("Proyek tersimpan ke Cloud Firestore")
        }.onFailure { e ->
            if (!silent) _events.tryEmit(e.localizedMessage ?: "Gagal menyimpan proyek")
        }
    }

    fun openProject(project: VideoProject) {
        val parsed = Scene3DSpec.fromJson(project.sceneSpecJson).copy(
            title = project.title.ifBlank { "Untitled" },
            durationSeconds = project.durationSeconds.toInt().coerceIn(5, 60),
            fps = project.fps.toInt().coerceIn(24, 60)
        )
        _uiState.update {
            it.copy(
                activeProjectId = project.id,
                promptText = project.prompt,
                sceneSpec = parsed,
                resolution = ResolutionPreset.fromId(project.resolution),
                isPlaying = true,
                aiState = AiGenState.Idle
            )
        }
        viewportController.resetOrbit()
        _events.tryEmit("Membuka proyek: ${project.title}")
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteProject(projectId)
                .onSuccess {
                    if (_uiState.value.activeProjectId == projectId) {
                        _uiState.update { it.copy(activeProjectId = null) }
                    }
                    refreshStorageMetrics()
                    _events.tryEmit("Proyek dihapus dari cloud")
                }
                .onFailure { e -> _events.tryEmit(e.localizedMessage ?: "Gagal menghapus proyek") }
        }
    }

    fun startRenderExport() {
        val state = _uiState.value
        if (state.renderProgress.active) {
            _events.tryEmit("Render lain sedang berjalan...")
            return
        }
        val estMb = estimateRenderSizeBytes(
            state.resolution, state.codec, state.sceneSpec.fps, state.sceneSpec.durationSeconds
        ) / (1024.0 * 1024.0)

        viewModelScope.launch {
            val wasPlaying = state.isPlaying
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    renderProgress = RenderProgressState(
                        active = true,
                        projectTitle = state.sceneSpec.title,
                        progress = 0.02f,
                        currentFrame = 0,
                        totalFrames = (state.sceneSpec.durationSeconds * 2).coerceIn(24, 96),
                        stageLabel = "Menyiapkan WebGL2 & encoder H.264...",
                        resolutionLabel = state.resolution.shortLabel,
                        estimatedSizeMb = estMb
                    )
                )
            }

            val encodeResult = renderEngine.encodeVideoFromFrames(
                title = state.sceneSpec.title,
                resolution = state.resolution,
                codec = state.codec,
                fps = state.sceneSpec.fps,
                durationSeconds = state.sceneSpec.durationSeconds,
                captureFrameSuspend = { tSec, w, h ->
                    viewportController.captureFrame(tSec, w, h, quality = 0.84)
                },
                onProgress = { progress, frame, total, stage ->
                    _uiState.update {
                        it.copy(
                            renderProgress = it.renderProgress.copy(
                                progress = progress,
                                currentFrame = frame,
                                totalFrames = total,
                                stageLabel = stage
                            )
                        )
                    }
                }
            )

            encodeResult.onSuccess { outFile ->
                val projId = state.activeProjectId ?: "proj_studio_${System.currentTimeMillis()}"
                val fileSize = outFile.length()
                if (state.preferences.autoCleanCache) {
                    renderEngine.clearFrameCache()
                }
                firestoreRepo.createRenderRecord(
                    projectId = projId,
                    projectTitle = state.sceneSpec.title,
                    resolution = state.resolution,
                    codec = state.codec,
                    fps = state.sceneSpec.fps,
                    durationSec = state.sceneSpec.durationSeconds,
                    fileSizeBytes = fileSize,
                    renderMode = state.renderMode,
                    localFileName = outFile.name,
                    sceneSpecJson = state.sceneSpec.toEngineJson()
                ).onFailure { err ->
                    _events.tryEmit("MP4 lokal selesai, sinkronisasi cloud tertunda: ${err.localizedMessage}")
                }
                refreshStorageMetrics()
                _events.tryEmit("Render ${state.resolution.shortLabel} selesai (${formatBytes(fileSize)})")
            }.onFailure { err ->
                _events.tryEmit("Render gagal: ${err.localizedMessage ?: "Kesalahan encoder"}")
            }

            _uiState.update {
                it.copy(
                    isPlaying = wasPlaying,
                    renderProgress = RenderProgressState(active = false)
                )
            }
        }
    }

    fun saveRenderToGallery(record: RenderRecord) {
        viewModelScope.launch {
            val res = renderEngine.saveVideoToGallery(
                fileName = record.localFileName,
                displayName = record.projectTitle.replace(Regex("[^a-zA-Z0-9_\\-]"), "_") + "_${record.resolution}"
            )
            res.onSuccess { path -> _events.tryEmit("Tersimpan ke Galeri: $path") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Gagal menyimpan ke Galeri") }
        }
    }

    fun archiveRender(record: RenderRecord) {
        viewModelScope.launch {
            if (record.localFileName.isNotBlank()) {
                renderEngine.deleteLocalRender(record.localFileName)
            }
            firestoreRepo.markRenderArchived(record.id)
                .onSuccess {
                    refreshStorageMetrics()
                    _events.tryEmit("Video lokal dihapus; resep 3D tetap aman di cloud")
                }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Gagal mengarsipkan") }
        }
    }

    fun deleteRender(record: RenderRecord) {
        viewModelScope.launch {
            if (record.localFileName.isNotBlank()) {
                renderEngine.deleteLocalRender(record.localFileName)
            }
            firestoreRepo.deleteRenderRecord(record.id)
                .onSuccess {
                    refreshStorageMetrics()
                    _events.tryEmit("Riwayat render dihapus")
                }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Gagal menghapus render") }
        }
    }

    fun loadRenderRecipeInStudio(record: RenderRecord) {
        if (record.sceneSpecJson.isBlank()) return
        val spec = Scene3DSpec.fromJson(record.sceneSpecJson).copy(
            title = record.projectTitle,
            durationSeconds = record.durationSeconds.toInt().coerceIn(5, 60),
            fps = record.fps.toInt().coerceIn(24, 60)
        )
        _uiState.update {
            it.copy(
                activeProjectId = record.projectId,
                sceneSpec = spec,
                resolution = ResolutionPreset.fromId(record.resolution),
                codec = CodecProfile.fromId(record.codec),
                isPlaying = true
            )
        }
        _events.tryEmit("Resep \"${record.projectTitle}\" dimuat ulang ke Studio")
    }

    fun clearFrameCache() {
        val freed = renderEngine.clearFrameCache()
        refreshStorageMetrics()
        _events.tryEmit("Cache dibersihkan (${formatBytes(freed)} ruang bebas)")
    }

    fun archiveAllLocalRenders() {
        viewModelScope.launch {
            val current = (rendersState.value as? DataLoadState.Success)?.data ?: emptyList()
            var count = 0
            current.filter { it.localAvailable && it.status != RenderStatus.ARCHIVED.id }.forEach { rec ->
                if (rec.localFileName.isNotBlank()) renderEngine.deleteLocalRender(rec.localFileName)
                firestoreRepo.markRenderArchived(rec.id)
                count++
            }
            refreshStorageMetrics()
            _events.tryEmit(if (count > 0) "$count video diarsipkan ke cloud untuk hemat penyimpanan" else "Tidak ada video lokal untuk diarsipkan")
        }
    }

    fun updatePreferences(
        budgetMb: Long? = null,
        autoCleanCache: Boolean? = null,
        offlineOnlyMode: Boolean? = null,
        defaultRes: ResolutionPreset? = null
    ) {
        val cur = _uiState.value.preferences
        val updated = cur.copy(
            userId = userId,
            storageBudgetMb = budgetMb ?: cur.storageBudgetMb,
            autoCleanCache = autoCleanCache ?: cur.autoCleanCache,
            offlineOnlyMode = offlineOnlyMode ?: cur.offlineOnlyMode,
            defaultResolution = defaultRes?.id ?: cur.defaultResolution
        )
        _uiState.update {
            it.copy(
                preferences = updated,
                renderMode = if (updated.offlineOnlyMode) RenderMode.OFFLINE_LOCAL else it.renderMode
            )
        }
        viewModelScope.launch {
            firestoreRepo.savePreferences(updated)
                .onFailure { e -> _events.tryEmit(e.localizedMessage ?: "Gagal menyimpan preferensi") }
        }
    }

    fun refreshStorageMetrics() {
        val projects = (projectsState.value as? DataLoadState.Success)?.data ?: emptyList()
        val renders = (rendersState.value as? DataLoadState.Success)?.data ?: emptyList()
        val recipeBytes = projects.sumOf { it.sceneSpecJson.toByteArray().size.toLong() } +
            renders.sumOf { it.sceneSpecJson.toByteArray().size.toLong() }
        val archivedCount = renders.count { it.status == RenderStatus.ARCHIVED.id || !it.localAvailable }
        val breakdown = renderEngine.calculateStorageBreakdown(recipeBytes, archivedCount)
        _uiState.update { it.copy(storageBreakdown = breakdown) }
    }
}
