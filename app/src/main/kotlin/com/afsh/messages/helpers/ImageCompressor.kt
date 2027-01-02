package com.afsh.messages.helpers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.graphics.scale
import com.afsh.commons.extensions.getCompressionFormat
import com.afsh.commons.extensions.getMyFileUri
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.extensions.extension
import com.afsh.messages.extensions.getExtensionFromMimeType
import com.afsh.messages.extensions.fileSize
import com.afsh.messages.extensions.isImageMimeType
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Compress image to a given size based on
 * [Compressor](https://github.com/zetbaitsu/Compressor/)
 * */
class ImageCompressor(private val context: Context) {
    private val contentResolver = context.contentResolver
    private val outputDirectory = File(context.cacheDir, "compressed").apply {
        if (!exists()) {
            mkdirs()
        }
    }

    private companion object {
        const val MIN_QUALITY = 30
        const val MIN_RESOLUTION = 56
        const val MAX_DECODE_DIMENSION = 2048
        const val STALE_CACHE_MS = 60L * 60L * 1000L
        const val MIN_SCALE_FACTOR = 0.4
        const val MAX_SCALE_FACTOR = 0.85
        const val QUALITY_SCALE = 100
    }

    fun compressImage(uri: Uri, compressSize: Long, lossy: Boolean = compressSize < FILE_SIZE_1_MB, callback: (compressedFileUri: Uri?) -> Unit) {
        ensureBackgroundThread {
            var sourceFile: File? = null
            var imageFile: File? = null
            var workingBitmap: Bitmap? = null
            try {
                cleanOldCacheFiles()
                val fileSize = context.contentResolver.fileSize(uri)
                if (fileSize <= compressSize && fileSize != FILE_SIZE_NONE) {
                    callback.invoke(uri)
                    return@ensureBackgroundThread
                }
                val temp = copyToTemp(uri) ?: run {
                    callback.invoke(null)
                    return@ensureBackgroundThread
                }
                sourceFile = temp
                val tempLength = temp.length()
                if (tempLength <= compressSize) {
                    callback.invoke(context.getMyFileUri(temp))
                    sourceFile = null
                    return@ensureBackgroundThread
                }

                val orientation = readExifRotation(temp)
                val decoded = decodeSampledBitmapFromFile(temp, MAX_DECODE_DIMENSION, MAX_DECODE_DIMENSION)
                    ?: run {
                        callback.invoke(null)
                        return@ensureBackgroundThread
                    }
                workingBitmap = decoded
                val oriented = rotateIfNeeded(decoded, orientation)
                workingBitmap = oriented

                val format = if (lossy) Bitmap.CompressFormat.JPEG else temp.path.getCompressionFormat()
                val targetFile = prepareTargetFile(temp, format)
                if (targetFile !== temp) sourceFile = null
                imageFile = targetFile

                val effectiveSize = maxOf(fileSize, tempLength).coerceAtLeast(1L)
                val quality = ((compressSize / effectiveSize.toDouble()) * QUALITY_SCALE)
                    .roundToInt()
                    .coerceIn(MIN_QUALITY, QUALITY_SCALE)
                workingBitmap = compressDownToSize(oriented, targetFile, format, quality, compressSize)
                callback.invoke(context.getMyFileUri(targetFile))
                imageFile = null
            } catch (_: Exception) {
                sourceFile?.delete()
                imageFile?.delete()
                callback.invoke(null)
            } catch (_: OutOfMemoryError) {
                sourceFile?.delete()
                imageFile?.delete()
                callback.invoke(null)
            } finally {
                workingBitmap?.takeUnless { it.isRecycled }?.recycle()
            }
        }
    }

    private fun copyToTemp(uri: Uri): File? {
        val mimeType = contentResolver.getType(uri)?.takeIf { it.isImageMimeType() } ?: return null
        val input = contentResolver.openInputStream(uri) ?: return null
        val temp = File.createTempFile("img_", mimeType.getExtensionFromMimeType(), outputDirectory)
        return input.use { src -> FileOutputStream(temp).use { dst -> src.copyTo(dst) } }.let { temp }
    }

    private fun prepareTargetFile(temp: File, format: Bitmap.CompressFormat): File {
        if (format == temp.path.getCompressionFormat()) return temp
        return File("${temp.absolutePath.substringBeforeLast(".")}.${format.extension()}").also { temp.delete() }
    }

    private fun compressDownToSize(
        initial: Bitmap,
        targetFile: File,
        format: Bitmap.CompressFormat,
        quality: Int,
        compressSize: Long,
    ): Bitmap {
        var current = initial
        saveBitmap(current, targetFile, format = format, quality = quality)
        while (targetFile.length() > compressSize) {
            val scale = sqrt(compressSize.toDouble() / targetFile.length().toDouble())
                .coerceIn(MIN_SCALE_FACTOR, MAX_SCALE_FACTOR)
            val scaledWidth = (current.width * scale).roundToInt().coerceAtLeast(1)
            val scaledHeight = (current.height * scale).roundToInt().coerceAtLeast(1)
            val tooSmall = scaledHeight < MIN_RESOLUTION && scaledWidth < MIN_RESOLUTION
            val unchanged = scaledWidth == current.width && scaledHeight == current.height
            if (tooSmall || unchanged) break
            val scaled = current.scale(scaledWidth, scaledHeight)
            if (scaled !== current) {
                current.recycle()
                current = scaled
            }
            saveBitmap(current, targetFile, format = format, quality = quality)
        }
        return current
    }

    private fun cleanOldCacheFiles() {
        val cutoff = System.currentTimeMillis() - STALE_CACHE_MS
        outputDirectory.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) file.delete()
        }
    }

    private fun saveBitmap(
        bitmap: Bitmap,
        destination: File,
        format: Bitmap.CompressFormat = destination.path.getCompressionFormat(),
        quality: Int = 100,
    ) {
        destination.parentFile?.mkdirs()
        FileOutputStream(destination.absolutePath).use { out ->
            if (!bitmap.compress(format, quality, out)) {
                throw IOException("Bitmap compression failed for ${destination.name}")
            }
            out.flush()
        }
    }

    private fun readExifRotation(imageFile: File): Float = runCatching {
        val orientation = ExifInterface(imageFile.absolutePath)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)

    private fun rotateIfNeeded(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun decodeSampledBitmapFromFile(imageFile: File, reqWidth: Int, reqHeight: Int): Bitmap? {
        return BitmapFactory.Options().run {
            inJustDecodeBounds = true
            BitmapFactory.decodeFile(imageFile.absolutePath, this)
            if (outWidth <= 0 || outHeight <= 0) return null
            inSampleSize = calculateInSampleSize(this, reqWidth, reqHeight)
            inJustDecodeBounds = false
            BitmapFactory.decodeFile(imageFile.absolutePath, this)
        }
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        // Raw height and width of image
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1

        if (height > reqHeight || width > reqWidth) {
            val halfHeight: Int = height / 2
            val halfWidth: Int = width / 2

            // Calculate the largest inSampleSize value that is a power of 2 and keeps both
            // height and width larger than the requested height and width.
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }

        return inSampleSize
    }
}
