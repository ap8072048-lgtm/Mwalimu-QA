package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class EncodedImage(
    val base64: String,
    val width: Int,
    val height: Int
)

data class RecordedVoice(
    val base64: String,
    val durationSec: Int,
    val waveform: List<Long>
)

object MediaCodecHelper {
    private const val TAG = "MediaCodecHelper"
    const val MAX_BASE64_LENGTH = 420_000
    private const val MAX_IMAGE_DIM = 1024

    // Cache decoded bitmaps by message ID so LazyColumn scrolling stays silky smooth
    private val bitmapCache = object : LruCache<String, Bitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun encodeImageFromUri(context: Context, uri: Uri): Result<EncodedImage> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                } ?: return@withContext Result.failure(IllegalStateException("Could not open selected image."))

                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    return@withContext Result.failure(IllegalStateException("Unsupported image format."))
                }

                val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIM)
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@withContext Result.failure(IllegalStateException("Could not decode selected image."))

                var working = scaleDownIfNeeded(decoded, MAX_IMAGE_DIM)
                if (working !== decoded) {
                    decoded.recycle()
                }

                var quality = 80
                var compressed: ByteArray
                while (true) {
                    val out = ByteArrayOutputStream()
                    working.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    compressed = out.toByteArray()
                    // Base64 expands by ~4/3
                    if (compressed.size * 4 / 3 <= MAX_BASE64_LENGTH) break
                    if (quality > 35) {
                        quality -= 15
                    } else if (max(working.width, working.height) > 480) {
                        val nextW = (working.width * 0.78f).roundToInt().coerceAtLeast(1)
                        val nextH = (working.height * 0.78f).roundToInt().coerceAtLeast(1)
                        val resized = Bitmap.createScaledBitmap(working, nextW, nextH, true)
                        if (resized !== working) working.recycle()
                        working = resized
                        quality = 68
                    } else {
                        break
                    }
                }

                val encoded = Base64.encodeToString(compressed, Base64.NO_WRAP)
                val result = EncodedImage(
                    base64 = encoded,
                    width = working.width,
                    height = working.height
                )
                working.recycle()

                if (encoded.length > MAX_BASE64_LENGTH) {
                    Result.failure(IllegalStateException("Image is too large to send. Please pick a smaller photo."))
                } else {
                    Result.success(result)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to encode image", e)
                Result.failure(e)
            }
        }

    suspend fun encodeBitmap(source: Bitmap): Result<EncodedImage> =
        withContext(Dispatchers.IO) {
            try {
                var working = scaleDownIfNeeded(source, MAX_IMAGE_DIM)
                val shouldRecycleWorking = working !== source
                var quality = 78
                var compressed: ByteArray
                while (true) {
                    val out = ByteArrayOutputStream()
                    working.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    compressed = out.toByteArray()
                    if (compressed.size * 4 / 3 <= MAX_BASE64_LENGTH) break
                    if (quality > 35) {
                        quality -= 15
                    } else if (max(working.width, working.height) > 480) {
                        val nextW = (working.width * 0.78f).roundToInt().coerceAtLeast(1)
                        val nextH = (working.height * 0.78f).roundToInt().coerceAtLeast(1)
                        val resized = Bitmap.createScaledBitmap(working, nextW, nextH, true)
                        if (working !== source && resized !== working) working.recycle()
                        working = resized
                        quality = 65
                    } else {
                        break
                    }
                }
                val encoded = Base64.encodeToString(compressed, Base64.NO_WRAP)
                val w = working.width
                val h = working.height
                if (shouldRecycleWorking && working !== source && !working.isRecycled) {
                    working.recycle()
                }
                if (encoded.length > MAX_BASE64_LENGTH) {
                    Result.failure(IllegalStateException("Annotated image is too large to send."))
                } else {
                    Result.success(EncodedImage(encoded, w, h))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to encode annotated bitmap", e)
                Result.failure(e)
            }
        }

    fun createCameraCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "work_${System.currentTimeMillis()}.jpg")
        return androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun decodeImage(cacheKey: String, base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        val cached = bitmapCache.get(cacheKey)
        if (cached != null && !cached.isRecycled) return cached
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            bitmapCache.put(cacheKey, bitmap)
            bitmap
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode image for $cacheKey: ${e.message}")
            null
        }
    }

    fun evictImage(cacheKey: String) {
        bitmapCache.remove(cacheKey)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        while (width / inSampleSize > maxDim * 2 || height / inSampleSize > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}

class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L
    private val rawSamples = mutableListOf<Int>()

    val isRecording: Boolean get() = recorder != null

    fun start(): Result<Unit> = try {
        stopAndDiscard()
        val file = File(context.cacheDir, "mwalimu_voice_rec_${System.currentTimeMillis()}.m4a")
        outputFile = file
        rawSamples.clear()

        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(16000)
            setAudioEncodingBitRate(24000)
            setAudioChannels(1)
            setMaxDuration(60_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        startTimeMs = System.currentTimeMillis()
        Result.success(Unit)
    } catch (e: Exception) {
        Log.e("VoiceRecorder", "Failed to start recording", e)
        stopAndDiscard()
        Result.failure(e)
    }

    fun sampleAmplitude(): Int {
        val amp = try {
            recorder?.maxAmplitude ?: 0
        } catch (_: Exception) {
            0
        }
        val normalized = ((amp / 32767f) * 100f).roundToInt().coerceIn(8, 100)
        rawSamples.add(normalized)
        return normalized
    }

    fun elapsedSeconds(): Int {
        if (!isRecording) return 0
        return ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(0)
    }

    fun stopAndEncode(): Result<RecordedVoice> {
        val mr = recorder ?: return Result.failure(IllegalStateException("Not currently recording."))
        val file = outputFile
        val elapsedSec = elapsedSeconds().coerceIn(1, 60)
        recorder = null
        return try {
            try {
                mr.stop()
            } catch (e: RuntimeException) {
                Log.w("VoiceRecorder", "Short recording stop failed: ${e.message}")
            } finally {
                mr.release()
            }
            if (file == null || !file.exists() || file.length() == 0L) {
                file?.delete()
                return Result.failure(IllegalStateException("Recording was too short. Hold or speak longer."))
            }
            val bytes = file.readBytes()
            file.delete()
            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (base64.length > MediaCodecHelper.MAX_BASE64_LENGTH) {
                return Result.failure(IllegalStateException("Voice message is too large. Keep notes under 60 seconds."))
            }
            val waveform = downsampleWaveform(rawSamples, 28)
            Result.success(
                RecordedVoice(
                    base64 = base64,
                    durationSec = elapsedSec,
                    waveform = waveform
                )
            )
        } catch (e: Exception) {
            file?.delete()
            Log.e("VoiceRecorder", "Failed to encode recording", e)
            Result.failure(e)
        } finally {
            outputFile = null
            rawSamples.clear()
        }
    }

    fun stopAndDiscard() {
        val mr = recorder
        recorder = null
        if (mr != null) {
            try {
                mr.stop()
            } catch (_: Exception) {
            }
            try {
                mr.release()
            } catch (_: Exception) {
            }
        }
        outputFile?.delete()
        outputFile = null
        rawSamples.clear()
    }

    private fun downsampleWaveform(samples: List<Int>, targetBars: Int): List<Long> {
        if (samples.isEmpty()) {
            return List(targetBars) { idx -> (24 + ((idx * 17) % 48)).toLong() }
        }
        if (samples.size <= targetBars) {
            return samples.map { it.coerceIn(10, 100).toLong() }
        }
        val bucketSize = samples.size.toFloat() / targetBars.toFloat()
        return List(targetBars) { i ->
            val start = (i * bucketSize).toInt().coerceIn(0, samples.lastIndex)
            val end = ((i + 1) * bucketSize).toInt().coerceIn(start + 1, samples.size)
            val avg = samples.subList(start, end).average().roundToInt()
            avg.coerceIn(10, 100).toLong()
        }
    }
}

class VoicePlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var currentMessageId: String? = null
    private var currentSpeed: Float = 1.0f

    val activeMessageId: String? get() = currentMessageId

    fun playOrToggle(
        messageId: String,
        base64Audio: String,
        speed: Float,
        onPrepared: (durationMs: Int) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        if (currentMessageId == messageId && mediaPlayer != null) {
            val mp = mediaPlayer!!
            return if (mp.isPlaying) {
                mp.pause()
                false
            } else {
                applySpeed(mp, speed)
                mp.start()
                true
            }
        }

        stop()
        return try {
            val file = File(context.cacheDir, "mwalimu_play_${messageId.replace(Regex("[^a-zA-Z0-9_]"), "_")}.m4a")
            if (!file.exists() || file.length() == 0L) {
                val bytes = Base64.decode(base64Audio, Base64.DEFAULT)
                file.writeBytes(bytes)
            }
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    currentMessageId = null
                    releaseSafe()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    currentMessageId = null
                    releaseSafe()
                    onError("Could not play this voice message.")
                    true
                }
                prepare()
            }
            currentMessageId = messageId
            currentSpeed = speed
            applySpeed(mp, speed)
            mediaPlayer = mp
            onPrepared(mp.duration.coerceAtLeast(1000))
            mp.start()
            true
        } catch (e: Exception) {
            Log.e("VoicePlayer", "Playback failed", e)
            stop()
            onError("Could not play voice message.")
            false
        }
    }

    fun setSpeed(speed: Float) {
        currentSpeed = speed
        mediaPlayer?.let { mp ->
            if (mp.isPlaying) applySpeed(mp, speed)
        }
    }

    fun seekToFraction(messageId: String, fraction: Float) {
        if (currentMessageId != messageId) return
        val mp = mediaPlayer ?: return
        val target = (mp.duration * fraction.coerceIn(0f, 1f)).toInt()
        mp.seekTo(target)
    }

    fun currentProgress(messageId: String): Float {
        if (currentMessageId != messageId) return 0f
        val mp = mediaPlayer ?: return 0f
        return try {
            if (mp.duration <= 0) 0f
            else (mp.currentPosition.toFloat() / mp.duration.toFloat()).coerceIn(0f, 1f)
        } catch (_: Exception) {
            0f
        }
    }

    fun currentPositionMs(messageId: String): Int {
        if (currentMessageId != messageId) return 0
        return try {
            mediaPlayer?.currentPosition ?: 0
        } catch (_: Exception) {
            0
        }
    }

    fun isPlaying(messageId: String): Boolean =
        currentMessageId == messageId && try {
            mediaPlayer?.isPlaying == true
        } catch (_: Exception) {
            false
        }

    fun stop() {
        currentMessageId = null
        mediaPlayer?.releaseSafe()
        mediaPlayer = null
    }

    private fun applySpeed(mp: MediaPlayer, speed: Float) {
        try {
            mp.playbackParams = PlaybackParams().setSpeed(min(max(speed, 0.75f), 2.0f))
        } catch (_: Exception) {
        }
    }

    private fun MediaPlayer.releaseSafe() {
        try {
            if (isPlaying) stop()
        } catch (_: Exception) {
        }
        try {
            release()
        } catch (_: Exception) {
        }
    }
}

fun formatDuration(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%d:%02d".format(mins, secs)
}
