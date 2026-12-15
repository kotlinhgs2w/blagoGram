package dev.blagogram

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Bounds-only decodes do not initialise inSampleSize consistently across Android versions.
internal fun photoSample(width: Int, height: Int, limit: Int): Int {
    require(width > 0 && height > 0 && limit > 0)
    var sample = 1
    while (maxOf(width, height) / sample > limit) sample *= 2
    return sample
}

private fun legacyBitmap(cr: ContentResolver, uri: Uri): Bitmap {
    fun stream() = requireNotNull(cr.openInputStream(uri))
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    stream().use { BitmapFactory.decodeStream(it, null, opts) }
    opts.inSampleSize = photoSample(opts.outWidth, opts.outHeight, 1536)
    opts.inJustDecodeBounds = false
    val original = stream().use { requireNotNull(BitmapFactory.decodeStream(it, null, opts)) }
    val exif = runCatching { stream().use { ExifInterface(it) } }.getOrNull() ?: return original
    val transform = Matrix().apply {
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
        }
    }
    return Bitmap.createBitmap(original, 0, 0, original.width, original.height, transform, true)
}

internal suspend fun preparePhoto(cr: ContentResolver, uri: Uri, square: Boolean): Bitmap =
    withContext(Dispatchers.IO) {
        val bitmap =
            if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetSampleSize(photoSample(info.size.width, info.size.height, if (square) 1536 else 2560))
                }
            } else legacyBitmap(cr, uri)
        if (!square) return@withContext bitmap
        val side = minOf(bitmap.width, bitmap.height, 768)
        ThumbnailUtils.extractThumbnail(bitmap, side, side)
    }

// Re-encode just the preview pixels. Do not send the original file, its name or GPS tags.
internal fun Bitmap.avatarBytes(): ByteArray =
    ByteArrayOutputStream().use {
        check(compress(Bitmap.CompressFormat.JPEG, 90, it))
        it.toByteArray()
    }


internal suspend fun prepareAvatar(cr: ContentResolver, uri: Uri) = preparePhoto(cr,uri,true)
