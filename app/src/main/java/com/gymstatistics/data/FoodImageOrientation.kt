package com.gymstatistics.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri

internal const val EXIF_ORIENTATION_NORMAL = 1
internal const val EXIF_ORIENTATION_FLIP_HORIZONTAL = 2
internal const val EXIF_ORIENTATION_ROTATE_180 = 3
internal const val EXIF_ORIENTATION_FLIP_VERTICAL = 4
internal const val EXIF_ORIENTATION_TRANSPOSE = 5
internal const val EXIF_ORIENTATION_ROTATE_90 = 6
internal const val EXIF_ORIENTATION_TRANSVERSE = 7
internal const val EXIF_ORIENTATION_ROTATE_270 = 8

internal data class ExifTransform(
    val rotationDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
) {
    val isIdentity: Boolean
        get() = rotationDegrees == 0f && !flipHorizontal && !flipVertical
}

internal fun exifTransformFor(orientation: Int): ExifTransform = when (orientation) {
    EXIF_ORIENTATION_FLIP_HORIZONTAL -> ExifTransform(flipHorizontal = true)
    EXIF_ORIENTATION_ROTATE_180 -> ExifTransform(rotationDegrees = 180f)
    EXIF_ORIENTATION_FLIP_VERTICAL -> ExifTransform(flipVertical = true)
    EXIF_ORIENTATION_TRANSPOSE -> ExifTransform(rotationDegrees = 90f, flipHorizontal = true)
    EXIF_ORIENTATION_ROTATE_90 -> ExifTransform(rotationDegrees = 90f)
    EXIF_ORIENTATION_TRANSVERSE -> ExifTransform(rotationDegrees = 270f, flipHorizontal = true)
    EXIF_ORIENTATION_ROTATE_270 -> ExifTransform(rotationDegrees = 270f)
    else -> ExifTransform()
}

internal fun readExifOrientation(context: Context, uri: Uri): Int = runCatching {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        ExifInterface(stream).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    } ?: EXIF_ORIENTATION_NORMAL
}.getOrDefault(EXIF_ORIENTATION_NORMAL)

/**
 * Returns an upright bitmap according to the EXIF orientation tag.
 * When a new bitmap is allocated, the caller owns it and the original is recycled.
 */
internal fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val transform = exifTransformFor(orientation)
    if (transform.isIdentity) return bitmap
    val matrix = Matrix().apply {
        if (transform.rotationDegrees != 0f) postRotate(transform.rotationDegrees)
        if (transform.flipHorizontal || transform.flipVertical) {
            postScale(
                if (transform.flipHorizontal) -1f else 1f,
                if (transform.flipVertical) -1f else 1f,
            )
        }
    }
    val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (transformed !== bitmap) bitmap.recycle()
    return transformed
}
