package com.letsdrive.app.data.voice

import kotlin.time.TimeSource
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance

actual object PlatformVoiceSpeaker {
    private val synthesizer by lazy { AVSpeechSynthesizer() }
    private val startMark = TimeSource.Monotonic.markNow()
    private val speechFilter = VoiceSpeechFilter(
        duplicateCooldownMs = 8_000L,
        maxQueuedUtterances = 2
    )

    actual fun speak(text: String, flush: Boolean) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val nowMs = startMark.elapsedNow().inWholeMilliseconds
        if (!speechFilter.shouldAccept(clean, nowMs = nowMs, forceInterrupt = flush)) return

        runCatching {
            if (flush && synthesizer.speaking) {
                synthesizer.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
            }
            val utterance = AVSpeechUtterance.speechUtteranceWithString(clean).apply {
                voice = AVSpeechSynthesisVoice.voiceWithLanguage("pt-BR")
                rate = 0.50f
            }
            synthesizer.speakUtterance(utterance)
        }
    }

    actual fun stop() {
        speechFilter.reset()
        runCatching {
            if (synthesizer.speaking) {
                synthesizer.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
            }
        }
    }
}
