package com.gokhan.goflows.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceLevelTest {
    @Test
    fun `sessizlik sifir, en yuksek ses bir olur`() {
        assertEquals(0f, VoiceLevel.normalize(-2f), 0.0001f)
        assertEquals(1f, VoiceLevel.normalize(10f), 0.0001f)
    }

    @Test
    fun `ara deger dogrusal olcektenir`() {
        assertEquals(0.5f, VoiceLevel.normalize(4f), 0.0001f)
    }

    @Test
    fun `aralik disi ve gecersiz degerler sinirlanir`() {
        assertEquals(0f, VoiceLevel.normalize(-50f), 0.0001f)
        assertEquals(1f, VoiceLevel.normalize(40f), 0.0001f)
        assertEquals(0f, VoiceLevel.normalize(Float.NaN), 0.0001f)
    }
}
