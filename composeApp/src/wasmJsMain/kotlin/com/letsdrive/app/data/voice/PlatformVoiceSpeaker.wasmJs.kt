@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.letsdrive.app.data.voice

@JsFun(
    """
    (text, flush) => {
        try {
            if (typeof window === 'undefined' || !('speechSynthesis' in window)) return;
            if (flush) window.speechSynthesis.cancel();
            const u = new SpeechSynthesisUtterance(text);
            u.lang = 'pt-BR';
            window.speechSynthesis.speak(u);
        } catch (e) {}
    }
    """
)
private external fun jsSpeakPtBr(text: String, flush: Boolean)

@JsFun(
    """
    () => {
        try {
            if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
                window.speechSynthesis.cancel();
            }
        } catch (e) {}
    }
    """
)
private external fun jsStopSpeech()

actual object PlatformVoiceSpeaker {
    actual fun speak(text: String, flush: Boolean) {
        val clean = text.trim()
        if (clean.isNotEmpty()) {
            jsSpeakPtBr(clean, flush)
        }
    }

    actual fun stop() {
        jsStopSpeech()
    }
}
