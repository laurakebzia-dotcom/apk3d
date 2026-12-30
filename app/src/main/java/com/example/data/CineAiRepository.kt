package com.example.data

import android.util.Log
import com.example.model.CameraRigMode
import com.example.model.KeyframeSpec
import com.example.model.Scene3DSpec
import com.example.model.ScenePreset
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "CineAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class CineAiRepository {

    private val sceneSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short cinematic title (max 5 words)"),
            "directorNotes" to Schema.string(description = "Concise Indonesian cinematic direction notes (1-2 sentences)"),
            "scenePreset" to Schema.enumeration(
                values = ScenePreset.entries.map { it.id },
                description = "Closest matching procedural 3D WebGL world"
            ),
            "palette" to Schema.obj(
                properties = mapOf(
                    "primaryHex" to Schema.string(description = "#RRGGBB main key color"),
                    "secondaryHex" to Schema.string(description = "#RRGGBB secondary accent"),
                    "accentHex" to Schema.string(description = "#RRGGBB hero rim highlight"),
                    "fogHex" to Schema.string(description = "Dark #RRGGBB atmospheric fog"),
                    "skyTopHex" to Schema.string(description = "Dark #RRGGBB zenith sky"),
                    "skyBottomHex" to Schema.string(description = "#RRGGBB horizon sky")
                )
            ),
            "camera" to Schema.obj(
                properties = mapOf(
                    "mode" to Schema.enumeration(values = CameraRigMode.entries.map { it.id }),
                    "speed" to Schema.double(description = "0.4 to 2.0"),
                    "fov" to Schema.double(description = "35 to 72"),
                    "height" to Schema.double(description = "1.2 to 7.0"),
                    "distance" to Schema.double(description = "7.0 to 16.5"),
                    "targetY" to Schema.double(description = "0.5 to 3.0")
                )
            ),
            "lighting" to Schema.obj(
                properties = mapOf(
                    "keyIntensity" to Schema.double(description = "0.8 to 2.2"),
                    "rimIntensity" to Schema.double(description = "0.9 to 2.5"),
                    "bloomStrength" to Schema.double(description = "0.6 to 1.8"),
                    "fogDensity" to Schema.double(description = "0.015 to 0.065"),
                    "exposure" to Schema.double(description = "0.9 to 1.5"),
                    "metallic" to Schema.double(description = "0.3 to 1.0"),
                    "roughness" to Schema.double(description = "0.08 to 0.6")
                )
            ),
            "particles" to Schema.obj(
                properties = mapOf(
                    "count" to Schema.integer(description = "250 to 1800"),
                    "speed" to Schema.double(description = "0.4 to 2.2"),
                    "spread" to Schema.double(description = "16.0 to 32.0"),
                    "colorHex" to Schema.string(description = "#RRGGBB glowing particle tint")
                )
            ),
            "keyframes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "timeSec" to Schema.double(description = "Timestamp within 0..durationSeconds"),
                        "label" to Schema.string(description = "Short shot label (e.g. Intro, Climax)"),
                        "cameraAction" to Schema.string(description = "Short movement note"),
                        "intensity" to Schema.double(description = "0.7 to 1.5"),
                        "accentShiftHex" to Schema.string(description = "#RRGGBB mood accent tint")
                    )
                ),
                description = "4 to 5 cinematic keyframes spanning 0 to durationSeconds"
            )
        )
    )

    private val systemPrompt = content {
        text(
            "You are a senior 3D VFX Director and WebGL Shader Designer for Cine3D Studio. " +
                "Translate the user's text prompt into a striking, cohesive, high-contrast 3D cinematic scene JSON specification. " +
                "Always choose dark rich backgrounds (fogHex, skyTopHex) with luminous complementary rim/primary/accent hex colors. " +
                "Generate directorNotes in concise natural Indonesian. Keep keyframes distributed evenly from 0 to the requested durationSeconds (max 60)."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = sceneSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generate3DScene(
        userPrompt: String,
        durationSeconds: Int,
        fps: Int,
        onStreamProgress: (String) -> Unit = {}
    ): Result<Scene3DSpec> {
        val safeDur = durationSeconds.coerceIn(5, 60)
        val safeFps = fps.coerceIn(24, 60)
        val instruction = """
            User video prompt: "${userPrompt.trim()}"
            Target durationSeconds: $safeDur
            Target fps: $safeFps
            Create a stunning 3D WebGL scene specification with rich palette, cinematic camera rig, volumetric bloom/fog lighting, and 4-5 keyframes distributed from 0 to $safeDur seconds.
        """.trimIndent()

        return try {
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(instruction).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onStreamProgress(buffer.toString())
                    }
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI tidak mengembalikan spesifikasi 3D."))
            }

            val parsed = parseSceneJson(rawJson, safeDur, safeFps)
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI generation timed out", e)
            Result.failure(Exception("Waktu pembuatan AI habis. Silakan coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI 3D scene generation failed", e)
            Result.failure(e)
        }
    }

    private fun parseSceneJson(rawJson: String, durationSec: Int, fps: Int): Scene3DSpec {
        val obj = JSONObject(rawJson)
        val pal = obj.optJSONObject("palette")
        val cam = obj.optJSONObject("camera")
        val lt = obj.optJSONObject("lighting")
        val pt = obj.optJSONObject("particles")
        val kfsArr = obj.optJSONArray("keyframes")

        val primary = safeHex(pal?.optString("primaryHex"), "#00E5FF")
        val secondary = safeHex(pal?.optString("secondaryHex"), "#A855F7")
        val accent = safeHex(pal?.optString("accentHex"), "#FFB547")

        val keyframes = mutableListOf<KeyframeSpec>()
        if (kfsArr != null) {
            for (i in 0 until kfsArr.length()) {
                val kfObj = kfsArr.optJSONObject(i) ?: continue
                keyframes.add(
                    KeyframeSpec(
                        timeSec = kfObj.optDouble("timeSec", 0.0).coerceIn(0.0, durationSec.toDouble()),
                        label = kfObj.optString("label", "Shot ${i + 1}").take(28),
                        cameraAction = kfObj.optString("cameraAction", "Orbit").take(36),
                        intensity = kfObj.optDouble("intensity", 1.0).coerceIn(0.5, 1.8),
                        accentShiftHex = safeHex(kfObj.optString("accentShiftHex"), accent)
                    )
                )
            }
        }
        val sortedKfs = if (keyframes.isNotEmpty()) {
            keyframes.sortedBy { it.timeSec }
        } else {
            Scene3DSpec.defaultKeyframes(durationSec, primary, accent, secondary)
        }

        return Scene3DSpec(
            title = obj.optString("title", "AI 3D Scene").trim().ifBlank { "AI 3D Scene" }.take(120),
            directorNotes = obj.optString("directorNotes", "Komposisi 3D sinematik hasil AI.").take(1000),
            scenePreset = ScenePreset.fromId(obj.optString("scenePreset")).id,
            durationSeconds = durationSec,
            fps = fps,
            primaryHex = primary,
            secondaryHex = secondary,
            accentHex = accent,
            fogHex = safeHex(pal?.optString("fogHex"), "#080C17"),
            skyTopHex = safeHex(pal?.optString("skyTopHex"), "#05070E"),
            skyBottomHex = safeHex(pal?.optString("skyBottomHex"), "#142038"),
            cameraMode = CameraRigMode.fromId(cam?.optString("mode")).id,
            cameraSpeed = cam?.optDouble("speed", 1.0)?.coerceIn(0.3, 2.2) ?: 1.0,
            cameraFov = cam?.optDouble("fov", 50.0)?.coerceIn(32.0, 76.0) ?: 50.0,
            cameraHeight = cam?.optDouble("height", 2.8)?.coerceIn(1.0, 8.0) ?: 2.8,
            cameraDistance = cam?.optDouble("distance", 11.2)?.coerceIn(6.0, 18.0) ?: 11.2,
            targetY = cam?.optDouble("targetY", 1.4)?.coerceIn(-0.5, 3.5) ?: 1.4,
            keyIntensity = lt?.optDouble("keyIntensity", 1.4)?.coerceIn(0.6, 2.4) ?: 1.4,
            rimIntensity = lt?.optDouble("rimIntensity", 1.6)?.coerceIn(0.6, 2.6) ?: 1.6,
            bloomStrength = lt?.optDouble("bloomStrength", 1.15)?.coerceIn(0.3, 2.0) ?: 1.15,
            fogDensity = lt?.optDouble("fogDensity", 0.032)?.coerceIn(0.01, 0.08) ?: 0.032,
            exposure = lt?.optDouble("exposure", 1.18)?.coerceIn(0.7, 1.6) ?: 1.18,
            metallic = lt?.optDouble("metallic", 0.88)?.coerceIn(0.1, 1.0) ?: 0.88,
            roughness = lt?.optDouble("roughness", 0.18)?.coerceIn(0.05, 0.9) ?: 0.18,
            particleCount = pt?.optInt("count", 950)?.coerceIn(150, 2000) ?: 950,
            particleSpeed = pt?.optDouble("speed", 1.0)?.coerceIn(0.25, 2.8) ?: 1.0,
            particleSpread = pt?.optDouble("spread", 24.0)?.coerceIn(12.0, 34.0) ?: 24.0,
            particleColorHex = safeHex(pt?.optString("colorHex"), primary),
            keyframes = sortedKfs
        )
    }

    private fun safeHex(raw: String?, fallback: String): String {
        val candidate = raw?.trim().orEmpty()
        return if (Regex("^#[0-9A-Fa-f]{6}$").matches(candidate)) candidate else fallback
    }
}
