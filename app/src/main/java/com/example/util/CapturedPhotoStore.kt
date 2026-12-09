package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class PersistedPhoto(
    val localUri: String?,
    val photoDataBase64: String?
)

object CapturedPhotoStore {
    private const val TAG = "CapturedPhotoStore"
    private const val PHOTOS_DIR_NAME = "captured_photos"

    const val MAX_LOCAL_SIDE_PX = 640
    const val MAX_CLOUD_SIDE_PX = 480
    const val MAX_CLOUD_JPEG_BYTES = 120_000
    const val MAX_CLOUD_BASE64_CHARS = 200_000

    private const val LOCAL_JPEG_QUALITY = 82

    suspend fun persistCapturedPhoto(
        context: Context,
        bitmap: Bitmap
    ): PersistedPhoto = withContext(Dispatchers.IO) {
        val localUri = runCatching { saveLocalCappedFile(context, bitmap) }
            .onFailure { Log.w(TAG, "Failed to save local photo copy", it) }
            .getOrNull()

        val base64 = runCatching { encodeCloudCappedBase64(bitmap) }
            .onFailure { Log.w(TAG, "Failed to encode capped cloud photo", it) }
            .getOrNull()

        PersistedPhoto(localUri = localUri, photoDataBase64 = base64)
    }

    suspend fun persistLocalPhotoOnly(
        context: Context,
        bitmap: Bitmap
    ): String? = withContext(Dispatchers.IO) {
        runCatching { saveLocalCappedFile(context, bitmap) }
            .onFailure { Log.w(TAG, "Failed to save local photo copy", it) }
            .getOrNull()
    }

    suspend fun encodeCloudBase64FromLocalUri(photoUri: String?): String? = withContext(Dispatchers.IO) {
        val file = resolveLocalPhotoFile(photoUri) ?: return@withContext null
        runCatching {
            val bitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching null
            try {
                encodeCloudCappedBase64(bitmap)
            } finally {
                bitmap.recycle()
            }
        }.onFailure { Log.w(TAG, "Failed to encode local photo for cloud sync", it) }.getOrNull()
    }

    suspend fun materializeCloudPhotoToLocalFile(
        context: Context,
        photoData: String?
    ): String? = withContext(Dispatchers.IO) {
        val bytes = decodePhotoData(photoData) ?: return@withContext null
        runCatching {
            val dir = File(context.filesDir, PHOTOS_DIR_NAME).apply { mkdirs() }
            val targetFile = File(dir, "cloud_${UUID.randomUUID()}.jpg")
            FileOutputStream(targetFile).use { out ->
                out.write(bytes)
            }
            Uri.fromFile(targetFile).toString()
        }.onFailure { Log.w(TAG, "Failed to materialize cloud photo locally", it) }.getOrNull()
    }

    fun resolveLocalPhotoFile(photoUri: String?): File? {
        if (photoUri.isNullOrBlank()) return null
        val parsed = runCatching { Uri.parse(photoUri) }.getOrNull() ?: return null
        if (parsed.scheme != "file") return null
        val path = parsed.path ?: return null
        val file = File(path)
        return file.takeIf { it.exists() && it.isFile && it.length() > 0L }
    }

    fun decodePhotoData(photoData: String?): ByteArray? {
        if (photoData.isNullOrBlank()) return null
        val payload = photoData.substringAfter("base64,", photoData).trim()
        if (payload.isEmpty()) return null
        return runCatching {
            Base64.decode(payload, Base64.DEFAULT).takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    internal fun saveLocalCappedFile(context: Context, sourceBitmap: Bitmap): String {
        val dir = File(context.filesDir, PHOTOS_DIR_NAME).apply { mkdirs() }
        val targetFile = File(dir, "scan_${UUID.randomUUID()}.jpg")
        val scaled = scaleDownIfNeeded(sourceBitmap, MAX_LOCAL_SIDE_PX)
        try {
            FileOutputStream(targetFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, LOCAL_JPEG_QUALITY, out)
            }
        } finally {
            if (scaled !== sourceBitmap) {
                scaled.recycle()
            }
        }
        return Uri.fromFile(targetFile).toString()
    }

    internal fun encodeCloudCappedBase64(sourceBitmap: Bitmap): String? {
        val bytes = compressToBudget(sourceBitmap) ?: return null
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return encoded.takeIf { it.length <= MAX_CLOUD_BASE64_CHARS }
    }

    internal fun compressToBudget(sourceBitmap: Bitmap): ByteArray? {
        val sideCaps = intArrayOf(MAX_CLOUD_SIDE_PX, 360, 280)
        val qualities = intArrayOf(80, 70, 60, 50)

        for (sideCap in sideCaps) {
            val scaled = scaleDownIfNeeded(sourceBitmap, sideCap)
            try {
                for (quality in qualities) {
                    val out = ByteArrayOutputStream()
                    if (scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                        val bytes = out.toByteArray()
                        if (bytes.size <= MAX_CLOUD_JPEG_BYTES) {
                            return bytes
                        }
                    }
                }
            } finally {
                if (scaled !== sourceBitmap) {
                    scaled.recycle()
                }
            }
        }
        return null
    }

    internal fun scaleDownIfNeeded(source: Bitmap, maxSidePx: Int): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxSidePx || longest <= 0) return source
        val scale = maxSidePx.toFloat() / longest.toFloat()
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }
}
