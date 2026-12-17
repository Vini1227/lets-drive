package com.letsdrive.app.data.voice

import android.speech.tts.TextToSpeech
import com.letsdrive.app.data.location.AndroidLocationHolder
import java.util.Locale

actual object PlatformVoiceSpeaker {
    private var tts: TextToSpeech? = null
    private var isReady: Boolean = false
    private var pendingText: String? = null
    private var pendingFlush: Boolean = true

    private fun ensureInitialized() {
        if (tts != null) return
        val ctx = AndroidLocationHolder.appContext ?: return
        runCatching {
            lateinit var engine: TextToSpeech
            engine = TextToSpeech(ctx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val ptBr = Locale("pt", "BR")
                    val res = engine.setLanguage(ptBr)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.getDefault())
                    }
                    isReady = true
                    val deferred = pendingText
                    val deferredFlush = pendingFlush
                    pendingText = null
                    if (!deferred.isNullOrBlank()) {
                        speakInternal(engine, deferred, deferredFlush)
                    }
                } else {
                    isReady = false
                }
            }
            tts = engine
        }
    }

    private fun speakInternal(engine: TextToSpeech, text: String, flush: Boolean) {
        val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        runCatching {
            engine.speak(text, queueMode, null, "lets_drive_${System.currentTimeMillis()}")
        }
    }

    actual fun speak(text: String, flush: Boolean) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        ensureInitialized()
        val engine = tts ?: return
        if (!isReady) {
            pendingText = clean
            pendingFlush = flush
            return
        }
        speakInternal(engine, clean, flush)
    }

    actual fun stop() {
        pendingText = null
        runCatching { tts?.stop() }
    }
}
