package com.letsdrive.app.data.voice

import com.letsdrive.app.data.location.LiveNavigationGuidance
import com.letsdrive.app.data.location.ManeuverDirection
import kotlin.math.roundToInt

/**
 * Controlador de locução para navegação Turn-by-Turn em português sem repetições.
 */
class NavigationVoiceCoordinator {

    private var announcedAdvanceKey: String? = null
    private var announcedImmediateKey: String? = null
    private var hasAnnouncedArrival: Boolean = false

    fun reset() {
        announcedAdvanceKey = null
        announcedImmediateKey = null
        hasAnnouncedArrival = false
    }

    fun onNavigationStarted(targetLabel: String, firstInstruction: String?): String {
        reset()
        val cleanTarget = targetLabel.trim().ifBlank { "destino" }
        val step = firstInstruction?.trim().orEmpty()
        return if (step.isNotBlank()) {
            "Iniciando navegação para $cleanTarget. $step."
        } else {
            "Iniciando navegação para $cleanTarget."
        }
    }

    fun evaluateGuidanceSpeech(guidance: LiveNavigationGuidance, targetLabel: String): String? {
        val cleanTarget = targetLabel.trim().ifBlank { "destino" }
        if (guidance.hasArrived) {
            if (hasAnnouncedArrival) return null
            hasAnnouncedArrival = true
            return "Você chegou ao destino: $cleanTarget."
        }

        val step = guidance.currentStep
        if (step.direction == ManeuverDirection.DEPART || step.direction == ManeuverDirection.ARRIVE) {
            return null
        }

        val latBucket = (step.maneuverLocation.latitude * 10_000).roundToInt()
        val key = "${step.direction.name}:${step.streetName}:$latBucket"
        val distMeters = guidance.distanceToManeuverMeters

        if (distMeters <= 65) {
            if (announcedImmediateKey == key) return null
            announcedImmediateKey = key
            announcedAdvanceKey = key
            return "${step.instruction}."
        }

        if (distMeters in 180..320) {
            if (announcedAdvanceKey == key) return null
            announcedAdvanceKey = key
            val roundedMeters = (((distMeters + 25) / 50) * 50).coerceAtLeast(200)
            return "Em $roundedMeters metros, ${step.instruction}."
        }

        return null
    }
}
