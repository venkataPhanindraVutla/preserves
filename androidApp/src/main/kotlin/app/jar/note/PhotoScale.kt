package app.jar.note

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File

const val PHOTO_LONGEST_EDGE = 2048
private const val PHOTO_QUALITY = 85

/** Fits (width, height) inside a [longest]-pixel square, keeping the shape; smaller photos stay as they are. */
fun scaledSize(width: Int, height: Int, longest: Int = PHOTO_LONGEST_EDGE): Pair<Int, Int> {
    val big = maxOf(width, height)
    if (big <= longest) return width to height
    val f = longest.toDouble() / big
    return Math.round(width * f).toInt().coerceAtLeast(1) to Math.round(height * f).toInt().coerceAtLeast(1)
}

/**
 * Reads [uri], upright and scaled to [PHOTO_LONGEST_EDGE], and writes JPEG quality 85 to [dest]. Re-encoding drops the
 * original's metadata, location included. Returns false if the image cannot be read.
 */
fun writeScaledJpeg(resolver: ContentResolver, uri: Uri, dest: File): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return false
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PHOTO_LONGEST_EDGE) sample *= 2
    val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return false
    val turn = resolver.openInputStream(uri)?.use {
        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    val (w, h) = scaledSize(decoded.width, decoded.height)
    var out = if (w != decoded.width) Bitmap.createScaledBitmap(decoded, w, h, true) else decoded
    if (turn != 0f) out = Bitmap.createBitmap(out, 0, 0, out.width, out.height, Matrix().apply { postRotate(turn) }, true)
    dest.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, PHOTO_QUALITY, it) }
    return true
}
