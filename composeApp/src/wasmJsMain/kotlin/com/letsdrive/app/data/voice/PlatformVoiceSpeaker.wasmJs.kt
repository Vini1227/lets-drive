@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.letsdrive.app.data.voice

import kotlin.time.TimeSource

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
        jsSpeakPtBr(clean, flush)
    }

    actual fun stop() {
        speechFilter.reset()
        jsStopSpeech()
    }
}
