package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.CodecProfile
import com.example.model.RenderMode
import com.example.model.RenderRecord
import com.example.model.RenderStatus
import com.example.model.ResolutionPreset
import com.example.model.Scene3DSpec
import com.example.model.StoragePreferences
import com.example.model.VideoProject
import com.example.model.estimateRenderSizeBytes
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CineFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Silakan masuk dengan Google untuk sinkronisasi cloud.")

    fun observeProjects(uid: String): Flow<List<VideoProject>> = flow {
        require(uid.isNotBlank()) { "User ID cannot be blank" }
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        VideoProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRenders(uid: String): Flow<List<RenderRecord>> = flow {
        require(uid.isNotBlank()) { "User ID cannot be blank" }
        val path = "users/$uid/renders"
        emitAll(
            db.collection("users").document(uid).collection("renders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        RenderRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePreferences(uid: String): Flow<StoragePreferences> = flow {
        require(uid.isNotBlank()) { "User ID cannot be blank" }
        val path = "users/$uid/settings/preferences"
        emitAll(
            db.collection("users").document(uid).collection("settings").document("preferences")
                .snapshots()
                .map { snap ->
                    snap.toObject(
                        StoragePreferences::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: StoragePreferences(userId = uid)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProject(
        existingProjectId: String?,
        prompt: String,
        spec: Scene3DSpec,
        resolution: ResolutionPreset,
        codec: CodecProfile
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val safeTitle = spec.title.trim().ifBlank { "Untitled 3D" }.take(120)
            val safePrompt = prompt.trim().ifBlank { safeTitle }.take(1200)
            val safeNotes = spec.directorNotes.trim().take(1000)
            val safeJson = spec.toEngineJson().take(24000)
            val safeDuration = spec.durationSeconds.coerceIn(5, 60)
            val safeFps = spec.fps.coerceIn(24, 60)
            val estBytes = estimateRenderSizeBytes(resolution, codec, safeFps, safeDuration)

            val col = db.collection("users").document(uid).collection("projects")
            val docRef = if (!existingProjectId.isNullOrBlank()) col.document(existingProjectId) else col.document()
            docPath = docRef.path

            if (!existingProjectId.isNullOrBlank()) {
                val updates = mapOf(
                    "title" to safeTitle,
                    "prompt" to safePrompt,
                    "directorNotes" to safeNotes,
                    "scenePreset" to spec.scenePreset,
                    "durationSeconds" to safeDuration,
                    "resolution" to resolution.id,
                    "fps" to safeFps,
                    "cameraMode" to spec.cameraMode,
                    "sceneSpecJson" to safeJson,
                    "cloudSynced" to true,
                    "storageBytesEstimate" to estBytes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "prompt" to safePrompt,
                    "directorNotes" to safeNotes,
                    "scenePreset" to spec.scenePreset,
                    "durationSeconds" to safeDuration,
                    "resolution" to resolution.id,
                    "fps" to safeFps,
                    "cameraMode" to spec.cameraMode,
                    "sceneSpecJson" to safeJson,
                    "cloudSynced" to true,
                    "storageBytesEstimate" to estBytes,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createRenderRecord(
        projectId: String,
        projectTitle: String,
        resolution: ResolutionPreset,
        codec: CodecProfile,
        fps: Int,
        durationSec: Int,
        fileSizeBytes: Long,
        renderMode: RenderMode,
        localFileName: String,
        sceneSpecJson: String
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/renders"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("renders").document()
            docPath = docRef.path
            val safeProjectId = projectId.ifBlank { "proj_studio" }.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val payload = mapOf(
                "userId" to uid,
                "projectId" to safeProjectId.take(128),
                "projectTitle" to projectTitle.trim().ifBlank { "Untitled Render" }.take(120),
                "resolution" to resolution.id,
                "codec" to codec.id,
                "fps" to fps.coerceIn(24, 60),
                "durationSeconds" to durationSec.coerceIn(5, 60),
                "fileSizeBytes" to fileSizeBytes.coerceAtLeast(0L),
                "renderMode" to renderMode.id,
                "status" to RenderStatus.COMPLETED.id,
                "localAvailable" to localFileName.isNotBlank(),
                "localFileName" to localFileName.take(180),
                "sceneSpecJson" to sceneSpecJson.take(24000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markRenderArchived(renderId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/renders/$renderId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("renders").document(renderId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to RenderStatus.ARCHIVED.id,
                    "localAvailable" to false,
                    "localFileName" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRenderRecord(renderId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/renders/$renderId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("renders").document(renderId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun savePreferences(prefs: StoragePreferences): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/preferences"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("settings").document("preferences")
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "storageBudgetMb" to prefs.storageBudgetMb.coerceIn(256L, 20480L),
                "autoCleanCache" to prefs.autoCleanCache,
                "offlineOnlyMode" to prefs.offlineOnlyMode,
                "defaultResolution" to ResolutionPreset.fromId(prefs.defaultResolution).id,
                "defaultFps" to prefs.defaultFps.coerceIn(24L, 60L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
