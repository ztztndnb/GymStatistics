package com.gymstatistics.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodImageOrientationTest {

    @Test
    fun mapsAllStandardExifOrientations() {
        assertTrue(exifTransformFor(EXIF_ORIENTATION_NORMAL).isIdentity)
        assertTrue(exifTransformFor(0).isIdentity)

        assertEquals(ExifTransform(flipHorizontal = true), exifTransformFor(EXIF_ORIENTATION_FLIP_HORIZONTAL))
        assertEquals(ExifTransform(rotationDegrees = 180f), exifTransformFor(EXIF_ORIENTATION_ROTATE_180))
        assertEquals(ExifTransform(flipVertical = true), exifTransformFor(EXIF_ORIENTATION_FLIP_VERTICAL))
        assertEquals(ExifTransform(rotationDegrees = 90f, flipHorizontal = true), exifTransformFor(EXIF_ORIENTATION_TRANSPOSE))
        assertEquals(ExifTransform(rotationDegrees = 90f), exifTransformFor(EXIF_ORIENTATION_ROTATE_90))
        assertEquals(ExifTransform(rotationDegrees = 270f, flipHorizontal = true), exifTransformFor(EXIF_ORIENTATION_TRANSVERSE))
        assertEquals(ExifTransform(rotationDegrees = 270f), exifTransformFor(EXIF_ORIENTATION_ROTATE_270))
        assertFalse(exifTransformFor(EXIF_ORIENTATION_ROTATE_90).isIdentity)
    }
}
