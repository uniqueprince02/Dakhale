package com.example.service.resume

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.min

data class EncodedResumePhoto(
    val bytes: ByteArray,
    val extension: String, // "png" or "jpg"
    val widthPx: Int,
    val heightPx: Int
)

/**
 * Safely decodes, EXIF-orients, center-crops, and encodes a user-selected profile photo
 * from a zero-permission Photo Picker URI for embedding inside OOXML (.docx) resumes.
 */
object ResumePhotoLoader {

    suspend fun loadForStyle(
        context: Context,
        uriString: String?,
        style: ResumeStyle
    ): EncodedResumePhoto? = withContext(Dispatchers.IO) {
        val clean = uriString?.trim()?.takeIf { it.isNotEmpty() } ?: return@withContext null
        val uri = runCatching { Uri.parse(clean) }.getOrNull() ?: return@withContext null
        val raw = decodeBitmap(context, uri, maxDim = 640) ?: return@withContext null
        try {
            when (style) {
                ResumeStyle.PHOTO_BANNER_SIDEBAR -> {
                    val size = 440
                    val cropped = centerCrop(raw, size, size)
                    val circular = cropCircularWithRing(cropped, ringWidthPx = 12f)
                    if (cropped !== raw) cropped.recycle()
                    val bytes = compress(circular, Bitmap.CompressFormat.PNG, 100)
                    circular.recycle()
                    EncodedResumePhoto(bytes, "png", size, size)
                }
                ResumeStyle.PHOTO_MINIMAL_SIDEBAR -> {
                    val w = 360
                    val h = 440
                    val cropped = centerCrop(raw, w, h)
                    val bytes = compress(cropped, Bitmap.CompressFormat.JPEG, 90)
                    if (cropped !== raw) cropped.recycle()
                    EncodedResumePhoto(bytes, "jpg", w, h)
                }
                ResumeStyle.PHOTO_DUOTONE_SPLIT -> {
                    val w = 380
                    val h = 420
                    val cropped = centerCrop(raw, w, h)
                    val framed = addSubtleFrame(cropped, borderPx = 8f, Color.WHITE)
                    if (cropped !== raw) cropped.recycle()
                    val bytes = compress(framed, Bitmap.CompressFormat.JPEG, 90)
                    framed.recycle()
                    EncodedResumePhoto(bytes, "jpg", w, h)
                }
                else -> {
                    val size = 360
                    val cropped = centerCrop(raw, size, size)
                    val bytes = compress(cropped, Bitmap.CompressFormat.JPEG, 90)
                    if (cropped !== raw) cropped.recycle()
                    EncodedResumePhoto(bytes, "jpg", size, size)
                }
            }
        } finally {
            raw.recycle()
        }
    }

    private fun decodeBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = maxOf(w, h)
                    if (longest > maxDim) {
                        val scale = maxDim.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim * 2) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }
        }.getOrNull()
    }

    private fun centerCrop(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val targetRatio = targetW.toFloat() / targetH.toFloat()
        val srcRatio = src.width.toFloat() / src.height.toFloat()
        val srcRect = if (srcRatio > targetRatio) {
            val cropW = (src.height * targetRatio).toInt()
            val left = ((src.width - cropW) / 2).coerceAtLeast(0)
            Rect(left, 0, left + cropW, src.height)
        } else {
            val cropH = (src.width / targetRatio).toInt()
            // Bias slightly toward upper portion to preserve head & face framing
            val top = ((src.height - cropH) * 0.22f).toInt().coerceAtLeast(0)
            Rect(0, top, src.width, (top + cropH).coerceAtMost(src.height))
        }
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, srcRect, Rect(0, 0, targetW, targetH), paint)
        return out
    }

    private fun cropCircularWithRing(src: Bitmap, ringWidthPx: Float): Bitmap {
        val size = min(src.width, src.height)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val radius = size / 2f
        val innerRadius = radius - ringWidthPx

        val path = Path().apply {
            addCircle(radius, radius, innerRadius, Path.Direction.CW)
        }
        val save = canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(src, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restoreToCount(save)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = ringWidthPx
            color = Color.WHITE
        }
        canvas.drawCircle(radius, radius, radius - ringWidthPx / 2f, ringPaint)
        return out
    }

    private fun addSubtleFrame(src: Bitmap, borderPx: Float, color: Int): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(src, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderPx
            this.color = color
        }
        canvas.drawRect(RectF(borderPx / 2f, borderPx / 2f, src.width - borderPx / 2f, src.height - borderPx / 2f), paint)
        return out
    }

    private fun compress(bmp: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bmp.compress(format, quality, out)
        return out.toByteArray()
    }
}
