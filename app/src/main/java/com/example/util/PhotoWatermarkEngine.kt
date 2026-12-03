package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.media.ExifInterface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class WatermarkStyle(val label: String) {
    MINIMAL_FROST("Frosted Pill"),
    FILM_DATE("Film Stamp"),
    EDITORIAL_SERIF("Editorial Serif"),
    CLEAN_WHITE("Minimal White")
}

enum class WatermarkPlacement(val label: String) {
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_CENTER("Bottom Center"),
    TOP_RIGHT("Top Right"),
    TOP_LEFT("Top Left")
}

enum class WatermarkSize(val label: String, val scaleFactor: Float) {
    SMALL("Small", 0.8f),
    MEDIUM("Medium", 1.0f),
    LARGE("Large", 1.25f)
}

data class WatermarkConfig(
    val enabled: Boolean = true,
    val style: WatermarkStyle = WatermarkStyle.MINIMAL_FROST,
    val placement: WatermarkPlacement = WatermarkPlacement.BOTTOM_RIGHT,
    val size: WatermarkSize = WatermarkSize.MEDIUM,
    val includeLocation: Boolean = true
)

object PhotoWatermarkEngine {

    /**
     * Loads the untouched original JPEG (respecting EXIF orientation), optionally stamps a styled
     * date/time (+ location) watermark at the selected placement, and writes the full-quality JPEG
     * to [outputFile].
     */
    suspend fun renderWatermarkedPhoto(
        originalFile: File,
        outputFile: File,
        timestampMillis: Long,
        locationLabel: String?,
        config: WatermarkConfig
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (!originalFile.exists()) return@runCatching false

            val decoded = BitmapFactory.decodeFile(originalFile.absolutePath) ?: return@runCatching false
            val oriented = applyExifOrientation(originalFile, decoded)
            val mutableBitmap = if (oriented.isMutable) oriented else oriented.copy(Bitmap.Config.ARGB_8888, true)
            if (oriented !== decoded && oriented !== mutableBitmap) oriented.recycle()
            if (decoded !== mutableBitmap) decoded.recycle()

            if (config.enabled) {
                drawWatermark(
                    bitmap = mutableBitmap,
                    dateTimeText = Formatters.formatDateTime(timestampMillis),
                    locationText = if (config.includeLocation) locationLabel?.takeIf { it.isNotBlank() } else null,
                    config = config
                )
            }

            FileOutputStream(outputFile).use { out ->
                mutableBitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
            }
            mutableBitmap.recycle()
            true
        }.getOrDefault(false)
    }

    private fun drawWatermark(
        bitmap: Bitmap,
        dateTimeText: String,
        locationText: String?,
        config: WatermarkConfig
    ) {
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val minDim = minOf(w, h)
        val baseTextSize = (minDim * 0.032f * config.size.scaleFactor).coerceIn(22f, 110f)
        val margin = (minDim * 0.038f).coerceAtLeast(24f)

        val primaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseTextSize
            isSubpixelText = true
            when (config.style) {
                WatermarkStyle.MINIMAL_FROST -> {
                    color = Color.WHITE
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                WatermarkStyle.FILM_DATE -> {
                    color = Color.parseColor("#FFB84D")
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    letterSpacing = 0.08f
                    setShadowLayer(baseTextSize * 0.14f, 0f, 2f, Color.argb(210, 0, 0, 0))
                }
                WatermarkStyle.EDITORIAL_SERIF -> {
                    color = Color.parseColor("#FBF9F5")
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    setShadowLayer(baseTextSize * 0.16f, 0f, 3f, Color.argb(190, 0, 0, 0))
                }
                WatermarkStyle.CLEAN_WHITE -> {
                    color = Color.WHITE
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                    setShadowLayer(baseTextSize * 0.15f, 0f, 2f, Color.argb(200, 0, 0, 0))
                }
            }
        }

        val secondaryPaint = Paint(primaryPaint).apply {
            textSize = baseTextSize * 0.76f
            alpha = 225
        }

        val line1 = if (config.style == WatermarkStyle.FILM_DATE) dateTimeText.uppercase() else dateTimeText
        val line2 = locationText

        val line1Width = primaryPaint.measureText(line1)
        val line2Width = line2?.let { secondaryPaint.measureText(it) } ?: 0f
        val contentWidth = maxOf(line1Width, line2Width)

        val fm1 = primaryPaint.fontMetrics
        val line1Height = fm1.descent - fm1.ascent
        val fm2 = secondaryPaint.fontMetrics
        val line2Height = if (line2 != null) (fm2.descent - fm2.ascent) + baseTextSize * 0.22f else 0f
        val totalTextHeight = line1Height + line2Height

        val padH = if (config.style == WatermarkStyle.MINIMAL_FROST) baseTextSize * 0.65f else 0f
        val padV = if (config.style == WatermarkStyle.MINIMAL_FROST) baseTextSize * 0.42f else 0f
        val boxW = contentWidth + padH * 2f
        val boxH = totalTextHeight + padV * 2f

        val boxLeft = when (config.placement) {
            WatermarkPlacement.BOTTOM_LEFT, WatermarkPlacement.TOP_LEFT -> margin
            WatermarkPlacement.BOTTOM_RIGHT, WatermarkPlacement.TOP_RIGHT -> (w - margin - boxW).coerceAtLeast(margin)
            WatermarkPlacement.BOTTOM_CENTER -> ((w - boxW) / 2f).coerceAtLeast(margin)
        }
        val boxTop = when (config.placement) {
            WatermarkPlacement.TOP_LEFT, WatermarkPlacement.TOP_RIGHT -> margin
            WatermarkPlacement.BOTTOM_LEFT, WatermarkPlacement.BOTTOM_RIGHT, WatermarkPlacement.BOTTOM_CENTER ->
                (h - margin - boxH).coerceAtLeast(margin)
        }

        if (config.style == WatermarkStyle.MINIMAL_FROST) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(145, 22, 21, 19)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(70, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = (minDim * 0.002f).coerceAtLeast(1.5f)
            }
            val rect = RectF(boxLeft, boxTop, boxLeft + boxW, boxTop + boxH)
            val corner = baseTextSize * 0.5f
            canvas.drawRoundRect(rect, corner, corner, bgPaint)
            canvas.drawRoundRect(rect, corner, corner, borderPaint)
        }

        val textAlignCenter = config.placement == WatermarkPlacement.BOTTOM_CENTER
        val textAlignRight = config.placement == WatermarkPlacement.BOTTOM_RIGHT || config.placement == WatermarkPlacement.TOP_RIGHT

        fun xForWidth(tw: Float): Float = when {
            textAlignCenter -> boxLeft + (boxW - tw) / 2f
            textAlignRight -> boxLeft + boxW - padH - tw
            else -> boxLeft + padH
        }

        val line1Baseline = boxTop + padV - fm1.ascent
        canvas.drawText(line1, xForWidth(line1Width), line1Baseline, primaryPaint)

        if (line2 != null) {
            val line2Baseline = boxTop + padV + line1Height + baseTextSize * 0.22f - fm2.ascent
            canvas.drawText(line2, xForWidth(line2Width), line2Baseline, secondaryPaint)
        }
    }

    private fun applyExifOrientation(file: File, bitmap: Bitmap): Bitmap {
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
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    /**
     * Shares a private Balya photograph via Android's FileProvider and system share sheet.
     */
    fun sharePhoto(context: Context, file: File, caption: String = ""): Boolean {
        if (!file.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                if (caption.isNotBlank()) {
                    putExtra(Intent.EXTRA_TEXT, caption)
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share photo").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    /**
     * Exports a copy of the watermarked photo to the phone's system Gallery (Pictures/Kusu)
     * using MediaStore (zero storage permissions required on Android 10+).
     */
    suspend fun savePhotoToDeviceGallery(
        context: Context,
        file: File,
        displayName: String = "Kusu_${System.currentTimeMillis()}.jpg"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists()) { "Photo file not found." }
            val resolver = context.contentResolver
            val safeName = if (displayName.endsWith(".jpg", ignoreCase = true)) displayName else "$displayName.jpg"

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Kusu")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create gallery entry.")

            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("Could not write photo to gallery.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
            }
            "Pictures/Kusu/$safeName"
        }
    }
}
