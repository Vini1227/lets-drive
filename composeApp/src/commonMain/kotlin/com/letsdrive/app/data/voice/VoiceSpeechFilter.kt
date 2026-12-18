package com.letsdrive.app.data.voice

/**
 * Filtro de deduplicação e controle de fila para evitar repetições em loop
 * ou acúmulo de falas atrasadas sem cortar o anúncio atual no meio.
 */
class VoiceSpeechFilter(
    private val duplicateCooldownMs: Long = 8_000L,
    private val maxQueuedUtterances: Int = 2
) {
    private var lastAcceptedNormalized: String = ""
    private var lastAcceptedAtMs: Long = Long.MIN_VALUE

    fun normalize(text: String): String {
        return text
            .trim()
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trimEnd('.', ',', '!', '?', ';', ':')
    }

    fun shouldAccept(
        text: String,
        nowMs: Long,
        currentQueueDepth: Int = 0,
        forceInterrupt: Boolean = false
    ): Boolean {
        val normalized = normalize(text)
        if (normalized.isEmpty()) return false

        if (!forceInterrupt) {
            val withinCooldown = lastAcceptedAtMs != Long.MIN_VALUE &&
                normalized == lastAcceptedNormalized &&
                (nowMs - lastAcceptedAtMs) < duplicateCooldownMs
            if (withinCooldown) return false

            if (currentQueueDepth >= maxQueuedUtterances) return false
        }

        lastAcceptedNormalized = normalized
        lastAcceptedAtMs = nowMs
        return true
    }

    fun reset() {
        lastAcceptedNormalized = ""
        lastAcceptedAtMs = Long.MIN_VALUE
    }
}
