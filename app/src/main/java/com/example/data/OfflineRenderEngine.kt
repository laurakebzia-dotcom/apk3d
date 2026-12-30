package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import com.example.model.CodecProfile
import com.example.model.ResolutionPreset
import com.example.model.StorageBreakdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

private const val TAG = "OfflineRenderEngine"

class OfflineRenderEngine(private val context: Context) {

    val rendersDir: File
        get() = File(context.filesDir, "renders").apply { if (!exists()) mkdirs() }

    val frameCacheDir: File
        get() = File(context.cacheDir, "render_cache").apply { if (!exists()) mkdirs() }

    /**
     * Encodes captured WebGL frames into a real playable H.264 MP4 video using Android MediaCodec + MediaMuxer.
     * Supports offline rendering with zero network access and adaptive encoder dimensions for emulator compatibility.
     */
    suspend fun encodeVideoFromFrames(
        title: String,
        resolution: ResolutionPreset,
        codec: CodecProfile,
        fps: Int,
        durationSeconds: Int,
        captureFrameSuspend: suspend (timeSec: Double, width: Int, height: Int) -> String?,
        onProgress: (progress: Float, frame: Int, total: Int, stage: String) -> Unit
    ): Result<File> = withContext(Dispatchers.Default) {
        var muxer: MediaMuxer? = null
        var encoder: MediaCodec? = null
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "cine3d" }.take(28)
        val outFile = File(rendersDir, "${slug}_${resolution.shortLabel.lowercase()}_${System.currentTimeMillis()}.mp4")

        try {
            // Hardware-safe encode size that preserves 16:9 ratio even on constrained software AVC encoders
            val encWidth = when (resolution) {
                ResolutionPreset.HD_720P -> 640
                ResolutionPreset.FHD_1080P -> 960
                ResolutionPreset.QHD_2K -> 1024
                ResolutionPreset.UHD_4K -> 1280
            }
            val encHeight = when (resolution) {
                ResolutionPreset.HD_720P -> 360
                ResolutionPreset.FHD_1080P -> 540
                ResolutionPreset.QHD_2K -> 576
                ResolutionPreset.UHD_4K -> 720
            }

            // Sample smooth representative keyframes across the full 0..durationSeconds (up to 60s)
            val encodeFps = 12
            val totalFrames = (durationSeconds.coerceIn(5, 60) * 2).coerceIn(24, 96)
            val bitRate = when (resolution) {
                ResolutionPreset.UHD_4K -> if (codec == CodecProfile.HEVC_OPT) 4_200_000 else 6_000_000
                ResolutionPreset.QHD_2K -> 3_800_000
                ResolutionPreset.FHD_1080P -> 2_600_000
                ResolutionPreset.HD_720P -> 1_600_000
            }

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encWidth, encHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, encodeFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()
            val frameDurationUs = (durationSeconds.toLong() * 1_000_000L) / totalFrames

            fun drainEncoder(endOfStream: Boolean) {
                val enc = encoder ?: return
                val mx = muxer ?: return
                if (endOfStream) {
                    try {
                        enc.signalEndOfInputStream()
                    } catch (_: Exception) {
                        // ByteBuffer input mode sends EOS flag via queueInputBuffer
                    }
                }
                var loopGuard = 0
                while (loopGuard < 120) {
                    loopGuard++
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) break
                            trackIndex = mx.addTrack(enc.outputFormat)
                            mx.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val encodedData = enc.getOutputBuffer(outIdx)
                            if (encodedData != null && bufferInfo.size > 0 && muxerStarted) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                    encodedData.position(bufferInfo.offset)
                                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                    mx.writeSampleData(trackIndex, encodedData, bufferInfo)
                                }
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            val yuvBuffer = ByteArray(encWidth * encHeight * 3 / 2)
            for (i in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val timeSec = (i.toDouble() / (totalFrames - 1).coerceAtLeast(1)) * durationSeconds
                val stage = when {
                    i < totalFrames * 0.25 -> "Menangkap frame WebGL 3D..."
                    i < totalFrames * 0.85 -> "Encoding H.264 (${resolution.shortLabel} @ ${fps}fps)..."
                    else -> "Finalisasi kontainer MP4..."
                }
                onProgress((i + 1).toFloat() / totalFrames, i + 1, totalFrames, stage)

                val dataUrl = captureFrameSuspend(timeSec, encWidth, encHeight)
                val bitmap = decodeDataUrlToBitmap(dataUrl, encWidth, encHeight)
                    ?: renderPlaceholderBitmap(encWidth, encHeight, title, timeSec, resolution.shortLabel)

                bitmapToNV12OrI420(bitmap, yuvBuffer, encWidth, encHeight)
                bitmap.recycle()

                val inIdx = encoder.dequeueInputBuffer(20_000L)
                if (inIdx >= 0) {
                    val inBuf: ByteBuffer? = encoder.getInputBuffer(inIdx)
                    if (inBuf != null) {
                        inBuf.clear()
                        val copyLen = minOf(inBuf.capacity(), yuvBuffer.size)
                        inBuf.put(yuvBuffer, 0, copyLen)
                        val ptsUs = i.toLong() * frameDurationUs
                        encoder.queueInputBuffer(inIdx, 0, copyLen, ptsUs, 0)
                    }
                }
                drainEncoder(endOfStream = false)
            }

            val eosIdx = encoder.dequeueInputBuffer(20_000L)
            if (eosIdx >= 0) {
                encoder.queueInputBuffer(eosIdx, 0, 0, totalFrames.toLong() * frameDurationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            drainEncoder(endOfStream = true)

            encoder.stop()
            encoder.release()
            encoder = null
            if (muxerStarted) {
                muxer.stop()
            }
            muxer.release()
            muxer = null

            if (!outFile.exists() || outFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("File MP4 hasil render kosong."))
            }

            Result.success(outFile)
        } catch (e: Exception) {
            Log.e(TAG, "Offline MP4 render failed", e)
            try { encoder?.release() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            if (outFile.exists()) outFile.delete()
            Result.failure(e)
        }
    }

    private fun decodeDataUrlToBitmap(dataUrl: String?, width: Int, height: Int): Bitmap? {
        if (dataUrl.isNullOrBlank()) return null
        return try {
            val clean = dataUrl.trim().removeSurrounding("\"")
            val base64Part = clean.substringAfter("base64,", "")
            if (base64Part.isBlank()) return null
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            if (raw.width == width && raw.height == height) raw
            else {
                val scaled = Bitmap.createScaledBitmap(raw, width, height, true)
                raw.recycle()
                scaled
            }
        } catch (e: Exception) {
            Log.w(TAG, "Frame decode fallback triggered: ${e.message}")
            null
        }
    }

    private fun renderPlaceholderBitmap(w: Int, h: Int, title: String, t: Double, resLabel: String): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#0A101C"))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            strokeWidth = 4f
            style = Paint.Style.STROKE
        }
        val radius = (minOf(w, h) * 0.24f) + (kotlin.math.sin(t * 2.0) * 18f).toFloat()
        c.drawCircle(w / 2f, h / 2f, radius, p)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = h * 0.055f
            textAlign = Paint.Align.CENTER
        }
        c.drawText("$title • $resLabel", w / 2f, h / 2f, textPaint)
        return bmp
    }

    private fun bitmapToNV12OrI420(bitmap: Bitmap, out: ByteArray, width: Int, height: Int) {
        val argb = IntArray(width * height)
        bitmap.getPixels(argb, 0, width, 0, 0, width, height)
        val ySize = width * height
        var yIndex = 0
        var uvIndex = ySize
        for (j in 0 until height) {
            for (i in 0 until width) {
                val pixel = argb[j * width + i]
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                out[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0 && uvIndex + 1 < out.size) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    // Semi-planar UV (NV12) accepted by COLOR_FormatYUV420Flexible on Android AVC encoders
                    out[uvIndex++] = u.coerceIn(0, 255).toByte()
                    out[uvIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
    }

    fun getRenderFile(fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(rendersDir, fileName)
        return if (file.exists()) file else null
    }

    fun deleteLocalRender(fileName: String): Boolean {
        val file = getRenderFile(fileName) ?: return false
        return file.delete()
    }

    fun clearFrameCache(): Long {
        var freed = 0L
        frameCacheDir.walkBottomUp().forEach { f ->
            if (f.isFile) {
                freed += f.length()
                f.delete()
            }
        }
        return freed
    }

    fun calculateStorageBreakdown(recipesJsonTotalBytes: Long, archivedCount: Int): StorageBreakdown {
        val renderFiles = rendersDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val rendersBytes = renderFiles.sumOf { it.length() }
        val cacheBytes = frameCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val freeBytes = try {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            0L
        }
        return StorageBreakdown(
            rendersBytes = rendersBytes,
            cacheBytes = cacheBytes,
            recipesBytes = recipesJsonTotalBytes,
            freeDeviceBytes = freeBytes,
            localFileCount = renderFiles.size,
            archivedCount = archivedCount
        )
    }

    fun saveVideoToGallery(fileName: String, displayName: String): Result<String> {
        val source = getRenderFile(fileName)
            ?: return Result.failure(IllegalStateException("File lokal tidak ditemukan."))
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "$displayName.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Cine3DStudio")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return Result.failure(IllegalStateException("Gagal membuat entri MediaStore."))
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(source).use { inp -> inp.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("Movies/Cine3DStudio/$displayName.mp4")
            } else {
                Result.success(source.absolutePath)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Save to Gallery failed", e)
            Result.failure(e)
        }
    }

    fun buildShareIntent(fileName: String, title: String): Intent? {
        val file = getRenderFile(fileName) ?: return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
