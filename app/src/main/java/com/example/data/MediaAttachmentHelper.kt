package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.local.ChatAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

private const val MAX_IMAGE_DIMENSION = 1600
private const val MAX_INLINE_VIDEO_BYTES = 18L * 1024L * 1024L

object MediaAttachmentHelper {

    fun getAttachmentsDir(context: Context): File {
        return File(context.filesDir, "attachments").apply { mkdirs() }
    }

    fun createCameraOutputUri(context: Context): Pair<Uri, File> {
        val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    suspend fun importMediaFromUri(
        context: Context,
        uri: Uri,
        isVideoHint: Boolean? = null
    ): ChatAttachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val detectedMime = resolver.getType(uri).orEmpty()
        val isVideo = isVideoHint ?: detectedMime.startsWith("video/")
        val attachmentsDir = getAttachmentsDir(context)

        if (isVideo) {
            val size = queryFileSize(context, uri)
            if (size != null && size > MAX_INLINE_VIDEO_BYTES) {
                throw IllegalArgumentException(
                    "Video is too large for inline analysis (limit 18 MB). Please choose a shorter clip."
                )
            }

            val ext = when {
                detectedMime.contains("webm") -> "webm"
                detectedMime.contains("quicktime") || detectedMime.contains("mov") -> "mov"
                else -> "mp4"
            }
            val mimeType = if (detectedMime.startsWith("video/")) detectedMime else "video/mp4"
            val destFile = File(attachmentsDir, "vid_${UUID.randomUUID()}.$ext")

            var totalBytes = 0L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_INLINE_VIDEO_BYTES) {
                            destFile.delete()
                            throw IllegalArgumentException(
                                "Video is too large for inline analysis (limit 18 MB). Please choose a shorter clip."
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IllegalStateException("Unable to read selected video.")

            val durationMs = extractVideoDurationMs(destFile)
            ChatAttachment(
                localPath = destFile.absolutePath,
                mimeType = mimeType,
                isVideo = true,
                durationMs = durationMs,
                sizeBytes = totalBytes
            )
        } else {
            val tempFile = File(context.cacheDir, "tmp_img_${UUID.randomUUID()}")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Unable to read selected image.")

            val destFile = File(attachmentsDir, "img_${UUID.randomUUID()}.jpg")
            try {
                val bitmap = decodeScaledBitmap(tempFile, MAX_IMAGE_DIMENSION)
                    ?: throw IllegalStateException("Unable to decode selected image.")
                FileOutputStream(destFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                bitmap.recycle()
            } finally {
                tempFile.delete()
            }

            ChatAttachment(
                localPath = destFile.absolutePath,
                mimeType = "image/jpeg",
                isVideo = false,
                durationMs = null,
                sizeBytes = destFile.length()
            )
        }
    }

    fun loadBitmapForModel(path: String): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        return decodeScaledBitmap(file, MAX_IMAGE_DIMENSION)
    }

    fun readBytesForModel(path: String): ByteArray? {
        val file = File(path)
        if (!file.exists()) return null
        return file.readBytes()
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%d:%02d".format(minutes, seconds)
    }

    private fun queryFileSize(context: Context, uri: Uri): Long? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    private fun extractVideoDurationMs(file: File): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeScaledBitmap(file: File, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null

        var inSampleSize = 1
        while (max(width, height) / inSampleSize > maxDimension * 2) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        val rotated = applyExifOrientation(raw, file)

        val currentMax = max(rotated.width, rotated.height)
        if (currentMax <= maxDimension) {
            return rotated
        }
        val scale = maxDimension.toFloat() / currentMax.toFloat()
        val targetW = (rotated.width * scale).toInt().coerceAtLeast(1)
        val targetH = (rotated.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
        if (scaled !== rotated) {
            rotated.recycle()
        }
        return scaled
    }

    private fun applyExifOrientation(bitmap: Bitmap, file: File): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }

        val transformed = Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true
        )
        if (transformed !== bitmap) {
            bitmap.recycle()
        }
        return transformed
    }
}
