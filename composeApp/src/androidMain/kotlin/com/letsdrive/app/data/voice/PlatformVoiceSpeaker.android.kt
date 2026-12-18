package com.letsdrive.app.data.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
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
    private var activeFocusRequest: AudioFocusRequest? = null
    private val speechFilter = VoiceSpeechFilter(
        duplicateCooldownMs = 8_000L,
        maxQueuedUtterances = 2
    )

    private val navigationAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    private fun requestAudioDuckFocus() {
        val ctx = AndroidLocationHolder.appContext ?: return
        val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (activeFocusRequest == null) {
            activeFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(navigationAudioAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener {}
                .build()
        }
        activeFocusRequest?.let { req ->
            runCatching { audioManager.requestAudioFocus(req) }
        }
    }

    private fun abandonAudioFocusIfIdle() {
        if (inFlightUtterances.get() > 0) return
        val req = activeFocusRequest ?: return
        val ctx = AndroidLocationHolder.appContext ?: return
        val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching { audioManager.abandonAudioFocusRequest(req) }
    }

    private fun onUtteranceFinished() {
        val remaining = inFlightUtterances.updateAndGet { (it - 1).coerceAtLeast(0) }
        if (remaining == 0) {
            abandonAudioFocusIfIdle()
        }
    }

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
                        engine.setAudioAttributes(navigationAudioAttributes)
                    }
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}

                        override fun onDone(utteranceId: String?) {
                            onUtteranceFinished()
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            onUtteranceFinished()
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            onUtteranceFinished()
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            onUtteranceFinished()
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
        requestAudioDuckFocus()
        inFlightUtterances.incrementAndGet()
        val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val utteranceId = "lets_drive_${System.nanoTime()}"
        val res = runCatching {
            engine.speak(text, queueMode, null, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        if (res == TextToSpeech.ERROR) {
            onUtteranceFinished()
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
        abandonAudioFocusIfIdle()
    }
}
