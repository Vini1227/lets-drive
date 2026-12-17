package com.letsdrive.app.data.voice

import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance

actual object PlatformVoiceSpeaker {
    private val synthesizer by lazy { AVSpeechSynthesizer() }

    actual fun speak(text: String, flush: Boolean) {
        val clean = text.trim()
        if (clean.isEmpty()) return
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
        runCatching {
            if (synthesizer.speaking) {
                synthesizer.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
            }
        }
    }
}
