package com.gymstatistics.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GymDesignThemeTest {

    @Test
    fun lightColorSchemeDefinesCompleteNeutralSurfaceRamp() {
        val light = gymLightColorScheme()
        assertEquals(Color.White, light.surfaceContainerLowest)
        assertEquals(Color(0xFFF8F9F7), light.surfaceContainerLow)
        assertEquals(Color(0xFFF4F6F3), light.surfaceContainer)
        assertEquals(Color(0xFFF0F2EF), light.surfaceContainerHigh)
        assertEquals(Color(0xFFE7EAE6), light.surfaceContainerHighest)
        assertEquals(Color(0xFFEDF0EC), light.surfaceVariant)

        val ramp = listOf(
            light.surfaceContainerLowest,
            light.surfaceContainerLow,
            light.surfaceContainer,
            light.surfaceContainerHigh,
            light.surfaceContainerHighest,
        )
        assertEquals(ramp.size, ramp.distinct().size)
        // Neutral sage-gray ramp keeps blue channel close to red/green (no Material purple drift).
        ramp.forEach { color ->
            assertTrue(color.green >= color.blue)
        }
    }

    @Test
    fun darkColorSchemeDefinesCompleteNeutralSurfaceRampAndPrimaryContainerForeground() {
        val dark = gymDarkColorScheme()
        assertEquals(Color(0xFF111412), dark.surfaceContainerLowest)
        assertEquals(Color(0xFF202522), dark.surfaceContainerLow)
        assertEquals(Color(0xFF252A27), dark.surfaceContainer)
        assertEquals(Color(0xFF2A302C), dark.surfaceContainerHigh)
        assertEquals(Color(0xFF333A35), dark.surfaceContainerHighest)
        assertEquals(Color(0xFF2B312D), dark.surfaceVariant)
        assertEquals(Color(0xFFE9DDFF), dark.onPrimaryContainer)
        assertNotEquals(dark.primaryContainer, dark.onPrimaryContainer)

        val ramp = listOf(
            dark.surfaceContainerLowest,
            dark.surfaceContainerLow,
            dark.surfaceContainer,
            dark.surfaceContainerHigh,
            dark.surfaceContainerHighest,
        )
        assertEquals(ramp.size, ramp.distinct().size)
        ramp.forEach { color ->
            assertTrue(color.green >= color.blue)
        }
    }
}
