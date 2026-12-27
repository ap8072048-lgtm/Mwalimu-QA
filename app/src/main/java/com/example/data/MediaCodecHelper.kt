package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.CancellationException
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

data class EncodedFile(
    val inlineBase64: String?,
    val chunksBase64: List<String>,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
) {
    val isChunked: Boolean get() = chunksBase64.isNotEmpty()
}

data class RecordedVoice(
    val base64: String,
    val durationSec: Int,
    val waveform: List<Long>
)

object MediaCodecHelper {
    private const val TAG = "MediaCodecHelper"
    const val MAX_BASE64_LENGTH = 420_000
    const val MAX_INLINE_FILE_BYTES = 300_000
    const val FILE_CHUNK_RAW_BYTES = 260_000
    const val MAX_FILE_BYTES = 5_242_880 // 5 MB
    private const val MAX_IMAGE_DIM = 1024

    // Cache decoded bitmaps by message ID so LazyColumn scrolling stays silky smooth
    private val bitmapCache = object : LruCache<String, Bitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private const val MAX_SOURCE_IMAGE_BYTES = 25 * 1024 * 1024L // 25 MB temp copy cap

    suspend fun encodeImageFromUri(context: Context, uri: Uri): Result<EncodedImage> =
        withContext(Dispatchers.IO) {
            val tempFile = File(
                context.cacheDir,
                "img_tmp_${System.currentTimeMillis()}_${uri.hashCode()}.bin"
            )
            try {
                val resolver = context.contentResolver
                val inputStream = resolver.openInputStream(uri)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Could not open selected image.")
                    )

                var totalCopied = 0L
                inputStream.use { input ->
                    tempFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalCopied += read
                            if (totalCopied > MAX_SOURCE_IMAGE_BYTES) {
                                return@withContext Result.failure(
                                    IllegalStateException("Selected image file is too large.")
                                )
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }

                if (totalCopied <= 0L || !tempFile.exists() || tempFile.length() <= 0L) {
                    return@withContext Result.failure(
                        IllegalStateException("Selected image file is empty.")
                    )
                }

                val decoded: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    try {
                        val source = ImageDecoder.createSource(tempFile)
                        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            val w = info.size.width
                            val h = info.size.height
                            if (w > 0 && h > 0) {
                                val largest = max(w, h)
                                if (largest > MAX_IMAGE_DIM) {
                                    val ratio = MAX_IMAGE_DIM.toFloat() / largest.toFloat()
                                    decoder.setTargetSize(
                                        (w * ratio).roundToInt().coerceAtLeast(1),
                                        (h * ratio).roundToInt().coerceAtLeast(1)
                                    )
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        if (t is OutOfMemoryError) throw t
                        Log.w(TAG, "ImageDecoder failed, falling back to BitmapFactory: ${t.message}")
                        decodeBitmapViaFile(tempFile)
                            ?: return@withContext Result.failure(
                                IllegalStateException("Unsupported or corrupted image format.")
                            )
                    }
                } else {
                    decodeBitmapViaFile(tempFile)
                        ?: return@withContext Result.failure(
                            IllegalStateException("Unsupported or corrupted image format.")
                        )
                }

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
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to encode image", e)
                Result.failure(e)
            } finally {
                runCatching { tempFile.delete() }
            }
        }

    private fun decodeBitmapViaFile(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIM)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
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

    private val EXTENSION_MIME_FALLBACKS = mapOf(
        "pdf" to "application/pdf",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "odt" to "application/vnd.oasis.opendocument.text",
        "ods" to "application/vnd.oasis.opendocument.spreadsheet",
        "odp" to "application/vnd.oasis.opendocument.presentation",
        "csv" to "text/csv",
        "txt" to "text/plain",
        "md" to "text/markdown",
        "rtf" to "application/rtf",
        "json" to "application/json",
        "xml" to "application/xml",
        "html" to "text/html",
        "htm" to "text/html",
        "epub" to "application/epub+zip",
        "zip" to "application/zip",
        "rar" to "application/vnd.rar",
        "7z" to "application/x-7z-compressed",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "mp4" to "video/mp4",
        "webm" to "video/webm"
    )

    fun resolveMimeType(fileName: String, rawMimeType: String?): String {
        val cleanedRaw = rawMimeType?.trim()?.lowercase()?.takeIf {
            it.isNotBlank() && it != "*/*" && it != "application/octet-stream"
        }
        if (cleanedRaw != null) return cleanedRaw
        val ext = fileName.substringAfterLast('.', "").trim().lowercase()
        if (ext.isNotEmpty()) {
            EXTENSION_MIME_FALLBACKS[ext]?.let { return it }
            android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let {
                if (it.isNotBlank()) return it
            }
        }
        return "application/octet-stream"
    }

    suspend fun encodeFileFromUri(context: Context, uri: Uri): Result<EncodedFile> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                var displayName = "document"
                var reportedSize = -1L
                resolver.query(
                    uri,
                    arrayOf(
                        android.provider.OpenableColumns.DISPLAY_NAME,
                        android.provider.OpenableColumns.SIZE
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                        val sizeIdx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }
                if (reportedSize > MAX_FILE_BYTES) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "File is too large (${formatFileSize(reportedSize)}). Max supported size is 5 MB."
                        )
                    )
                }

                val mimeType = resolveMimeType(displayName, resolver.getType(uri)).take(120)
                val out = ByteArrayOutputStream()
                resolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_FILE_BYTES) {
                            return@withContext Result.failure(
                                IllegalStateException(
                                    "File is too large. Max supported size is 5 MB."
                                )
                            )
                        }
                        out.write(buffer, 0, read)
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Could not open selected file."))

                val bytes = out.toByteArray()
                if (bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("Selected file is empty."))
                }

                val safeName = displayName.trim().take(140).ifBlank { "document" }
                if (bytes.size <= MAX_INLINE_FILE_BYTES) {
                    val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    if (base64.length <= MAX_BASE64_LENGTH) {
                        return@withContext Result.success(
                            EncodedFile(
                                inlineBase64 = base64,
                                chunksBase64 = emptyList(),
                                fileName = safeName,
                                mimeType = mimeType,
                                sizeBytes = bytes.size.toLong()
                            )
                        )
                    }
                }

                // Chunk larger files (up to 5 MB) so every document fits safely under Firestore's 1 MB doc limit
                val chunks = mutableListOf<String>()
                var offset = 0
                while (offset < bytes.size) {
                    val end = min(offset + FILE_CHUNK_RAW_BYTES, bytes.size)
                    val slice = bytes.copyOfRange(offset, end)
                    chunks.add(Base64.encodeToString(slice, Base64.NO_WRAP))
                    offset = end
                }
                if (chunks.size > 25) {
                    return@withContext Result.failure(
                        IllegalStateException("File exceeds maximum chunk count. Keep files under 5 MB.")
                    )
                }

                Result.success(
                    EncodedFile(
                        inlineBase64 = null,
                        chunksBase64 = chunks,
                        fileName = safeName,
                        mimeType = mimeType,
                        sizeBytes = bytes.size.toLong()
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to encode file", e)
                Result.failure(e)
            }
        }

    fun sharedDocCacheFile(context: Context, messageId: String, fileName: String): File {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "document.bin" }
        val dir = File(context.filesDir, "shared_docs").apply { mkdirs() }
        val safeId = messageId.replace(Regex("[^a-zA-Z0-9_]"), "_")
        return File(dir, "${safeId}_$safeName")
    }

    private fun legacySharedDocCacheFile(context: Context, messageId: String, fileName: String): File {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "document.bin" }
        val dir = File(context.cacheDir, "shared_docs")
        val safeId = messageId.replace(Regex("[^a-zA-Z0-9_]"), "_")
        return File(dir, "${safeId}_$safeName")
    }

    fun isDocCachedOffline(context: Context, messageId: String, fileName: String): Boolean {
        val persistent = sharedDocCacheFile(context, messageId, fileName)
        if (persistent.exists() && persistent.length() > 0L) return true
        val legacy = legacySharedDocCacheFile(context, messageId, fileName)
        return legacy.exists() && legacy.length() > 0L
    }

    suspend fun persistEncodedFile(
        context: Context,
        messageId: String,
        encodedFile: EncodedFile
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val file = sharedDocCacheFile(context, messageId, encodedFile.fileName)
            if (file.exists() && file.length() > 0L) return@runCatching file
            val inline = encodedFile.inlineBase64
            if (!inline.isNullOrBlank()) {
                file.writeBytes(Base64.decode(inline, Base64.DEFAULT))
            } else if (encodedFile.chunksBase64.isNotEmpty()) {
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.outputStream().use { out ->
                    encodedFile.chunksBase64.forEach { chunk ->
                        out.write(Base64.decode(chunk, Base64.DEFAULT))
                    }
                }
                if (file.exists()) file.delete()
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
            }
            file
        }
    }

    suspend fun writeChunksToCache(
        context: Context,
        messageId: String,
        fileName: String,
        inlineBase64: String?,
        chunkLoader: suspend () -> Result<List<String>>
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val file = sharedDocCacheFile(context, messageId, fileName)
            if (file.exists() && file.length() > 0L) {
                return@withContext Result.success(file)
            }
            val legacy = legacySharedDocCacheFile(context, messageId, fileName)
            if (legacy.exists() && legacy.length() > 0L) {
                runCatching { legacy.copyTo(file, overwrite = true) }
                if (file.exists() && file.length() > 0L) {
                    return@withContext Result.success(file)
                }
            }
            if (!inlineBase64.isNullOrBlank()) {
                file.writeBytes(Base64.decode(inlineBase64, Base64.DEFAULT))
                return@withContext Result.success(file)
            }
            val chunksRes = chunkLoader()
            val chunks = chunksRes.getOrElse { return@withContext Result.failure(it) }
            if (chunks.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Document data is unavailable offline."))
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.outputStream().use { output ->
                chunks.forEach { chunk ->
                    output.write(Base64.decode(chunk, Base64.DEFAULT))
                }
            }
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
            Result.success(file)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to materialize shared file", e)
            Result.failure(IllegalStateException("Could not load this document."))
        }
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        nameHint: String = "Mwalimu_Work"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanHint = nameHint.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "Mwalimu_Work" }
            val fileName = "${cleanHint}_${System.currentTimeMillis()}.jpg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Mwalimu QA Zanzibar")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create photo file."))
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
                        error("Failed to compress photo.")
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Could not write photo."))
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success(Unit)
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: File(context.filesDir, "saved_photos").apply { mkdirs() }
                val outFile = File(dir, fileName)
                outFile.outputStream().use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
                        error("Failed to compress photo.")
                    }
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save photo to device", e)
            Result.failure(IllegalStateException("Could not save photo to device."))
        }
    }

    fun openCachedFile(context: Context, file: File, fileName: String, rawMimeType: String?): Result<Unit> = try {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = resolveMimeType(fileName, rawMimeType)
        val viewIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = android.content.Intent.createChooser(viewIntent, fileName).apply {
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        Result.success(Unit)
    } catch (_: android.content.ActivityNotFoundException) {
        Result.failure(IllegalStateException("No app installed to open this format. Try Save or Share instead."))
    } catch (e: Exception) {
        Log.e(TAG, "Failed to open shared file", e)
        Result.failure(IllegalStateException("Could not open file."))
    }

    fun shareCachedFile(context: Context, file: File, fileName: String, rawMimeType: String?): Result<Unit> = try {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = resolveMimeType(fileName, rawMimeType)
        val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = mime
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            putExtra(android.content.Intent.EXTRA_SUBJECT, fileName)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = android.content.Intent.createChooser(sendIntent, fileName).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        Result.success(Unit)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to share file", e)
        Result.failure(IllegalStateException("Could not share file."))
    }

    suspend fun copyFileToUri(context: Context, source: File, destUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    source.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext Result.failure(IllegalStateException("Could not open destination."))
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save file to URI", e)
                Result.failure(IllegalStateException("Could not save document."))
            }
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
    private var segmentStartMs: Long = 0L
    private var accumulatedMs: Long = 0L
    private var _paused: Boolean = false
    private val rawSamples = mutableListOf<Int>()

    val isRecording: Boolean get() = recorder != null
    val isPaused: Boolean get() = _paused

    fun start(): Result<Unit> = try {
        stopAndDiscard()
        val file = File(context.cacheDir, "mwalimu_voice_rec_${System.currentTimeMillis()}.m4a")
        outputFile = file
        rawSamples.clear()
        accumulatedMs = 0L
        _paused = false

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
        segmentStartMs = System.currentTimeMillis()
        Result.success(Unit)
    } catch (e: Exception) {
        Log.e("VoiceRecorder", "Failed to start recording", e)
        stopAndDiscard()
        Result.failure(e)
    }

    fun pause(): Boolean {
        val mr = recorder ?: return false
        if (_paused) return true
        return try {
            mr.pause()
            accumulatedMs += (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
            _paused = true
            true
        } catch (e: Exception) {
            Log.w("VoiceRecorder", "Pause failed: ${e.message}")
            false
        }
    }

    fun resume(): Boolean {
        val mr = recorder ?: return false
        if (!_paused) return true
        return try {
            mr.resume()
            segmentStartMs = System.currentTimeMillis()
            _paused = false
            true
        } catch (e: Exception) {
            Log.w("VoiceRecorder", "Resume failed: ${e.message}")
            false
        }
    }

    fun sampleAmplitude(): Int {
        if (_paused) return 10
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
        val activeMs = if (_paused) accumulatedMs else accumulatedMs + (System.currentTimeMillis() - segmentStartMs)
        return (activeMs / 1000L).toInt().coerceAtLeast(0)
    }

    fun stopAndEncode(): Result<RecordedVoice> {
        val mr = recorder ?: return Result.failure(IllegalStateException("Not currently recording."))
        val file = outputFile
        val elapsedSec = elapsedSeconds().coerceIn(1, 60)
        recorder = null
        _paused = false
        accumulatedMs = 0L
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
            val voiceDir = File(context.filesDir, "voice_cache").apply { mkdirs() }
            val safeFileName = "mwalimu_play_${messageId.replace(Regex("[^a-zA-Z0-9_]"), "_")}.m4a"
            val file = File(voiceDir, safeFileName)
            if (!file.exists() || file.length() == 0L) {
                val legacy = File(context.cacheDir, safeFileName)
                if (legacy.exists() && legacy.length() > 0L) {
                    runCatching { legacy.copyTo(file, overwrite = true) }
                }
            }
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

fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576f)
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024f)
    else -> "$bytes B"
}
