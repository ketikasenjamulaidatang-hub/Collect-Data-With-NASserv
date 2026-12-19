package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.ExifInterface
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

data class WatermarkMetadata(
    val title: String,
    val subtitle: String,
    val technicianName: String,
    val workLocation: String,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double = 0.0,
    val speedKmh: Float = 0.0f,
    val bearingDegrees: Int = 0,
    val addressLines: List<String> = emptyList(),
    val indexNumber: Int = 1,
    val timestampText: String
)

object ImageWatermarkUtils {

    private val mapHttpClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    fun nowTimestampDisplay(): String =
        SimpleDateFormat("dd MMM yyyy HH.mm.ss", Locale("en", "US")).format(Date())

    fun nowFileStamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /**
     * Formats coordinates in DMS style matching Timestamp Camera: e.g. 6°59'43,188"S 111°25'48,972"E
     */
    fun formatDmsCoordinate(latitude: Double, longitude: Double): String {
        if (latitude == 0.0 && longitude == 0.0) {
            return "Mencari sinyal GPS..."
        }
        val latPart = formatSingleDms(latitude, posHemisphere = "N", negHemisphere = "S")
        val lonPart = formatSingleDms(longitude, posHemisphere = "E", negHemisphere = "W")
        return "$latPart $lonPart"
    }

    private fun formatSingleDms(value: Double, posHemisphere: String, negHemisphere: String): String {
        val hemi = if (value >= 0.0) posHemisphere else negHemisphere
        val absVal = abs(value)
        val deg = floor(absVal).toInt()
        val remMinutes = (absVal - deg) * 60.0
        val min = floor(remMinutes).toInt()
        val sec = (remMinutes - min) * 60.0
        val secStr = String.format(Locale.US, "%.3f", sec).replace('.', ',')
        return "$deg°$min'$secStr\"$hemi"
    }

    fun formatCompassHeading(degrees: Int): String {
        val norm = ((degrees % 360) + 360) % 360
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val cardinal = dirs[((norm + 22) / 45) % 8]
        return "$norm° $cardinal"
    }

    /**
     * Builds the right-aligned lines matching the Timestamp Camera screenshot layout.
     */
    fun buildTimestampOverlayLines(metadata: WatermarkMetadata): List<String> = buildList {
        add(metadata.timestampText)
        add(formatDmsCoordinate(metadata.latitude, metadata.longitude))
        add(formatCompassHeading(metadata.bearingDegrees))
        if (metadata.addressLines.isNotEmpty()) {
            metadata.addressLines.take(5).forEach { line ->
                if (line.isNotBlank()) add(line)
            }
        } else if (metadata.workLocation.isNotBlank()) {
            add(metadata.workLocation)
        }
        add(String.format(Locale.US, "Altitude:%.1fmsnm", metadata.altitudeMeters))
        add(String.format(Locale.US, "Speed:%.1fkm/h", metadata.speedKmh))
        add("Index number: ${metadata.indexNumber}")
    }

    /**
     * Fetches a live OpenStreetMap tile for the given GPS coordinate (zoom 17),
     * returning null cleanly if offline or if coordinates are unavailable.
     */
    fun fetchStaticMapTile(latitude: Double, longitude: Double): Bitmap? {
        if (latitude == 0.0 && longitude == 0.0) return null
        return try {
            val zoom = 17
            val n = 1 shl zoom
            val latRad = latitude * PI / 180.0
            val xTile = floor((longitude + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
            val yTile = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt()
                .coerceIn(0, n - 1)

            val url = "https://tile.openstreetmap.org/$zoom/$xTile/$yTile.png"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "CollectDataFotoFTTH/1.0")
                .get()
                .build()

            mapHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun processAndSaveWatermarkedPhoto(
        context: Context,
        rawImageFile: File,
        outputFileName: String,
        metadata: WatermarkMetadata,
        mirrorHorizontal: Boolean = false
    ): File {
        val original = decodeOrientedBitmap(rawImageFile, mirrorHorizontal)
            ?: throw IllegalStateException("Gagal membaca gambar kamera")

        val mapTile = fetchStaticMapTile(metadata.latitude, metadata.longitude)

        val mutable = original.copy(Bitmap.Config.ARGB_8888, true)
        if (mutable !== original) original.recycle()

        val canvas = Canvas(mutable)
        val w = mutable.width.toFloat()
        val h = mutable.height.toFloat()
        val scale = (w / 1080f).coerceIn(0.6f, 2.2f)

        // --- BOTTOM-LEFT: CLEAN MINI MAP WITH RED TEARDROP PIN (like Timestamp Camera) ---
        val mapWidth = (w * 0.29f).coerceIn(220f * scale, 340f * scale)
        val mapHeight = mapWidth * 0.92f
        val mapRect = RectF(
            0f,
            (h - mapHeight).coerceAtLeast(0f),
            mapWidth,
            h
        )
        drawLightMiniMap(canvas, mapRect, mapTile, scale)
        mapTile?.recycle()

        // --- BOTTOM-RIGHT: RIGHT-ALIGNED WHITE TEXT WITH DROP SHADOW (NO DARK BOX) ---
        val textSizePx = 30f * scale
        val lineGap = 8f * scale
        val rightMargin = 20f * scale
        val bottomMargin = 18f * scale

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = textSizePx
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            setShadowLayer(5.5f * scale, 1.8f * scale, 1.8f * scale, Color.argb(235, 0, 0, 0))
        }

        val maxTextWidth = (w - mapRect.right - rightMargin * 2f).coerceAtLeast(w * 0.55f)
        val lines = buildTimestampOverlayLines(metadata)

        val totalBlockHeight = lines.size * (textSizePx + lineGap)
        var currentY = (h - bottomMargin - totalBlockHeight + textSizePx).coerceAtLeast(textSizePx + 16f * scale)
        val textX = w - rightMargin

        lines.forEach { rawLine ->
            val fitted = ellipsizeToWidth(rawLine, textPaint, maxTextWidth)
            canvas.drawText(fitted, textX, currentY, textPaint)
            currentY += textSizePx + lineGap
        }

        val photosDir = File(context.filesDir, "ftth_photos").apply { mkdirs() }
        val outFile = File(photosDir, outputFileName)
        FileOutputStream(outFile).use { fos ->
            mutable.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
        mutable.recycle()
        rawImageFile.delete()
        return outFile
    }

    private fun drawLightMiniMap(
        canvas: Canvas,
        rect: RectF,
        mapTile: Bitmap?,
        scale: Float
    ) {
        canvas.save()
        canvas.clipRect(rect)

        if (mapTile != null) {
            canvas.drawBitmap(mapTile, null, rect, null)
        } else {
            // Light Google-Maps-style vector map fallback when offline
            val mintBg = Paint().apply { color = Color.parseColor("#E3F5EC") }
            canvas.drawRect(rect, mintBg)

            val parkPaint = Paint().apply { color = Color.parseColor("#CBEAD9") }
            canvas.drawRect(
                rect.left + rect.width() * 0.52f,
                rect.top,
                rect.right,
                rect.top + rect.height() * 0.45f,
                parkPaint
            )

            val minorRoad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                strokeWidth = 6f * scale
            }
            val majorRoad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FDE68A")
                strokeWidth = 10f * scale
            }
            val roadOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 12f * scale
            }

            // Grid of secondary streets
            canvas.drawLine(rect.left + rect.width() * 0.2f, rect.top, rect.left + rect.width() * 0.35f, rect.bottom, minorRoad)
            canvas.drawLine(rect.left, rect.top + rect.height() * 0.45f, rect.right, rect.top + rect.height() * 0.62f, minorRoad)
            canvas.drawLine(rect.left, rect.top + rect.height() * 0.78f, rect.right, rect.top + rect.height() * 0.32f, minorRoad)

            // Main highway curve
            val sx = rect.left + rect.width() * 0.65f
            val sy = rect.top
            val ex = rect.left + rect.width() * 0.78f
            val ey = rect.bottom
            canvas.drawLine(sx, sy, ex, ey, roadOutline)
            canvas.drawLine(sx, sy, ex, ey, majorRoad)
        }

        // Red Teardrop Map Pin in center (matching Timestamp Camera / Google Maps style)
        val cx = rect.centerX()
        val cy = rect.centerY()
        val pinRadius = 15f * scale

        val pinShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(80, 0, 0, 0)
        }
        canvas.drawOval(
            RectF(cx - pinRadius * 0.6f, cy + 4f * scale, cx + pinRadius * 0.6f, cy + 12f * scale),
            pinShadow
        )

        val pinPath = Path().apply {
            val circleCenterY = cy - pinRadius * 1.15f
            moveTo(cx, cy + 4f * scale)
            cubicTo(
                cx - pinRadius * 0.4f, cy - pinRadius * 0.2f,
                cx - pinRadius, circleCenterY + pinRadius * 0.5f,
                cx - pinRadius, circleCenterY
            )
            arcTo(
                RectF(cx - pinRadius, circleCenterY - pinRadius, cx + pinRadius, circleCenterY + pinRadius),
                180f,
                180f,
                false
            )
            cubicTo(
                cx + pinRadius, circleCenterY + pinRadius * 0.5f,
                cx + pinRadius * 0.4f, cy - pinRadius * 0.2f,
                cx, cy + 4f * scale
            )
            close()
        }

        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EA4335")
        }
        canvas.drawPath(pinPath, pinPaint)

        val pinHole = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8C1D18")
        }
        canvas.drawCircle(cx, cy - pinRadius * 1.15f, pinRadius * 0.36f, pinHole)

        canvas.restore()
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 3 && paint.measureText(text.substring(0, end) + "...") > maxWidth) {
            end--
        }
        return text.substring(0, end.coerceAtLeast(1)) + "..."
    }

    private fun decodeOrientedBitmap(file: File, mirrorHorizontal: Boolean): Bitmap? {
        val opts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var inSampleSize = 1
        val maxDim = 1600
        while (opts.outWidth / inSampleSize > maxDim || opts.outHeight / inSampleSize > maxDim) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null

        val exif = try {
            ExifInterface(file.absolutePath)
        } catch (_: Exception) {
            null
        }
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        ) ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        }
        if (mirrorHorizontal) {
            matrix.postScale(-1f, 1f)
        }

        return if (!matrix.isIdentity) {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        } else {
            bitmap
        }
    }
}
