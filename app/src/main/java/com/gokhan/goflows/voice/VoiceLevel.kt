package com.gokhan.goflows.voice

/**
 * SpeechRecognizer'ın onRmsChanged ile verdiği ses şiddetini (yaklaşık -2..10 dB) dalga efekti için
 * 0..1 aralığına çevirir. Android bağımlılığı yoktur; JVM testiyle denetlenir.
 */
object VoiceLevel {
    private const val MIN_DB = -2f
    private const val MAX_DB = 10f

    fun normalize(rmsDb: Float): Float {
        if (rmsDb.isNaN()) return 0f
        return ((rmsDb - MIN_DB) / (MAX_DB - MIN_DB)).coerceIn(0f, 1f)
    }
}
