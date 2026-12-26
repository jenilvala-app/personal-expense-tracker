package com.jenil.expensetracker.services

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/** Result of importing a bill photo from the camera or gallery. */
data class ImportedReceipt(
    val fileName: String,
    val latitude: Double?,
    val longitude: Double?,
    val locationName: String?,
)

/**
 * Handles saving compressed bill/receipt photos privately inside `filesDir/receipts/`,
 * reading EXIF GPS coordinates from the original unredacted image, reverse-geocoding
 * to a short place name (with coordinate fallback when offline), and opening Maps.
 */
object ReceiptPhotoService {
    private const val RECEIPTS_DIR = "receipts"
    private const val CAPTURE_DIR = "receipt_capture"
    private const val MAX_DIMENSION_PX = 1600
    private const val JPEG_QUALITY = 82

    fun receiptsDir(context: Context): File =
        File(context.filesDir, RECEIPTS_DIR).apply { mkdirs() }

    fun receiptFile(context: Context, fileName: String): File =
        File(receiptsDir(context), fileName)

    fun hasMediaLocationPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_MEDIA_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun createCameraCaptureTarget(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, CAPTURE_DIR).apply { mkdirs() }
        val tempFile = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile,
        )
        return tempFile to uri
    }

    /**
     * Imports a photo from [sourceUri], reading EXIF GPS + orientation BEFORE resizing/compressing.
     */
    suspend fun importFromUri(
        context: Context,
        sourceUri: Uri,
        tryOriginalForLocation: Boolean,
    ): ImportedReceipt? = withContext(Dispatchers.IO) {
        val effectiveUri = if (tryOriginalForLocation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { MediaStore.setRequireOriginal(sourceUri) }.getOrDefault(sourceUri)
        } else {
            sourceUri
        }

        val tempCopy = File(context.cacheDir, "$CAPTURE_DIR/import_${UUID.randomUUID()}.bin").apply {
            parentFile?.mkdirs()
        }
        try {
            val copied = runCatching {
                context.contentResolver.openInputStream(effectiveUri)?.use { input ->
                    FileOutputStream(tempCopy).use { output -> input.copyTo(output) }
                    true
                } ?: false
            }.getOrDefault(false)

            // Fallback to the non-original URI if `setRequireOriginal` wasn't supported by the provider.
            val gotFile = if (copied && tempCopy.length() > 0L) {
                true
            } else {
                runCatching {
                    context.contentResolver.openInputStream(sourceUri)?.use { input ->
                        FileOutputStream(tempCopy).use { output -> input.copyTo(output) }
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            if (!gotFile || tempCopy.length() <= 0L) return@withContext null

            val exif = runCatching { ExifInterface(tempCopy.absolutePath) }.getOrNull()
            val latLong = exif?.latLong
            val orientation = exif?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            ) ?: ExifInterface.ORIENTATION_NORMAL

            val bitmap = decodeScaledBitmap(tempCopy, MAX_DIMENSION_PX) ?: return@withContext null
            val rotated = rotateIfNeeded(bitmap, orientation)
            if (rotated !== bitmap) bitmap.recycle()

            val fileName = "bill_${UUID.randomUUID()}.jpg"
            val destFile = receiptFile(context, fileName)
            FileOutputStream(destFile).use { out ->
                rotated.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            rotated.recycle()

            val lat = latLong?.getOrNull(0)?.takeIf { it.isFinite() }
            val lng = latLong?.getOrNull(1)?.takeIf { it.isFinite() }
            val locationLabel = if (lat != null && lng != null) {
                resolvePlaceName(context, lat, lng) ?: formatCoordinates(lat, lng)
            } else {
                null
            }

            ImportedReceipt(
                fileName = fileName,
                latitude = lat,
                longitude = lng,
                locationName = locationLabel,
            )
        } finally {
            tempCopy.delete()
        }
    }

    fun deleteReceiptFile(context: Context, fileName: String?) {
        if (fileName.isNullOrBlank()) return
        runCatching { receiptFile(context, fileName).delete() }
    }

    fun clearAllReceipts(context: Context) {
        runCatching {
            val dir = File(context.filesDir, RECEIPTS_DIR)
            if (dir.exists()) dir.listFiles()?.forEach { it.delete() }
            val capDir = File(context.cacheDir, CAPTURE_DIR)
            if (capDir.exists()) capDir.listFiles()?.forEach { it.delete() }
        }
    }

    fun formatCoordinates(lat: Double, lng: Double): String =
        String.format(Locale.ENGLISH, "%.4f, %.4f", lat, lng)

    fun openInMaps(context: Context, lat: Double, lng: Double, label: String?) {
        val encodedLabel = Uri.encode(label?.takeIf { it.isNotBlank() } ?: "Bill location")
        val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng($encodedLabel)")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun loadPreviewBitmap(file: File, maxSizePx: Int = 1200): Bitmap? {
        if (!file.exists()) return null
        return decodeScaledBitmap(file, maxSizePx)
    }

    private fun decodeScaledBitmap(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null

        var sampleSize = 1
        while (max(width / sampleSize, height / sampleSize) > maxDim * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val largest = max(decoded.width, decoded.height)
        if (largest <= maxDim) return decoded

        val scale = maxDim.toFloat() / largest.toFloat()
        val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun rotateIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private suspend fun resolvePlaceName(context: Context, lat: Double, lng: Double): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.ENGLISH)
        return try {
            val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lng, 1) { list ->
                        if (cont.isActive) cont.resume(list.firstOrNull())
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
            } ?: return null

            val parts = listOfNotNull(
                address.featureName?.takeIf { !it.all { c -> c.isDigit() || c == '+' || c == ' ' } },
                address.subLocality,
                address.locality,
            ).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

            when {
                parts.isNotEmpty() -> parts.take(2).joinToString(", ")
                !address.getAddressLine(0).isNullOrBlank() -> address.getAddressLine(0).take(60)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }
}
