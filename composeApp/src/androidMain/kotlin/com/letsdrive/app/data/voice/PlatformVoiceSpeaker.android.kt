package com.letsdrive.app.data.voice

import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.letsdrive.app.data.location.AndroidLocationHolder
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

actual object PlatformVoiceSpeaker {
    private var tts: TextToSpeech? = null
    private var isReady: Boolean = false
    private val pendingQueue = ArrayDeque<String>()
    private val inFlightUtterances = AtomicInteger(0)
    private val speechFilter = VoiceSpeechFilter(
        duplicateCooldownMs = 8_000L,
        maxQueuedUtterances = 2
    )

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
                    runCatching {
                        engine.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                    }
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}

                        override fun onDone(utteranceId: String?) {
                            inFlightUtterances.updateAndGet { (it - 1).coerceAtLeast(0) }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            inFlightUtterances.updateAndGet { (it - 1).coerceAtLeast(0) }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            inFlightUtterances.updateAndGet { (it - 1).coerceAtLeast(0) }
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            inFlightUtterances.updateAndGet { (it - 1).coerceAtLeast(0) }
                        }
                    })
                    isReady = true
                    while (pendingQueue.isNotEmpty()) {
                        val next = pendingQueue.removeFirst()
                        speakInternal(engine, next, flush = false)
                    }
                } else {
                    isReady = false
                }
            }
            tts = engine
        }
    }

    private fun speakInternal(engine: TextToSpeech, text: String, flush: Boolean) {
        if (flush) {
            inFlightUtterances.set(0)
        }
        inFlightUtterances.incrementAndGet()
        val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val utteranceId = "lets_drive_${System.nanoTime()}"
        val res = runCatching {
            engine.speak(text, queueMode, null, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        if (res == TextToSpeech.ERROR) {
            inFlightUtterances.updateAndGet { (it - 1).coerceAtLeast(0) }
        }
    }

    actual fun speak(text: String, flush: Boolean) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        ensureInitialized()
        val engine = tts ?: return

        val queuedDepth = inFlightUtterances.get() + pendingQueue.size
        val accepted = speechFilter.shouldAccept(
            text = clean,
            nowMs = System.currentTimeMillis(),
            currentQueueDepth = queuedDepth,
            forceInterrupt = flush
        )
        if (!accepted) return

        if (!isReady) {
            if (flush) {
                pendingQueue.clear()
            }
            if (pendingQueue.size < 2) {
                pendingQueue.addLast(clean)
            }
            return
        }
        speakInternal(engine, clean, flush)
    }

    actual fun stop() {
        pendingQueue.clear()
        inFlightUtterances.set(0)
        speechFilter.reset()
        runCatching { tts?.stop() }
    }
}
