package com.letsdrive.app.data.location

import com.letsdrive.app.model.LatLng
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

enum class ManeuverDirection {
    DEPART,
    STRAIGHT,
    SLIGHT_RIGHT,
    TURN_RIGHT,
    SHARP_RIGHT,
    SLIGHT_LEFT,
    TURN_LEFT,
    SHARP_LEFT,
    UTURN,
    ROUNDABOUT,
    ARRIVE
}

data class NavigationStep(
    val instruction: String,
    val streetName: String,
    val maneuverLocation: LatLng,
    val distanceMeters: Int,
    val durationSeconds: Int,
    val direction: ManeuverDirection
)

data class NavigationLaneGuidance(
    val directions: List<ManeuverDirection>,
    val isRecommended: Boolean,
    val activeDirection: ManeuverDirection? = null
)

data class LiveNavigationGuidance(
    val currentStep: NavigationStep,
    val nextStep: NavigationStep?,
    val distanceToManeuverMeters: Int,
    val formattedDistanceToManeuver: String,
    val remainingDistanceKm: Double,
    val remainingEtaMinutes: Int,
    val activePolyline: List<LatLng>,
    val hasArrived: Boolean,
    val isOffRouteForReroute: Boolean,
    val lanes: List<NavigationLaneGuidance> = emptyList(),
    val speedLimitKmh: Int? = null,
    val currentSpeedKmh: Int? = null,
    val isMapboxSdkDriven: Boolean = false
)

/**
 * Motor puro de navegação Turn-by-Turn nativo do Let's Drive (multiplataforma).
 */
object InAppNavigationEngine {

    private const val STEP_PASS_DISTANCE_METERS = 35.0
    private const val ARRIVAL_DISTANCE_METERS = 45.0
    private const val OFF_ROUTE_REROUTE_METERS = 95.0

    fun parseOsrmSteps(
        legsJson: JsonArray?,
        destinationLabel: String = "Destino"
    ): List<NavigationStep> {
        if (legsJson == null || legsJson.isEmpty()) return emptyList()
        val parsed = mutableListOf<NavigationStep>()
        val cleanDest = destinationLabel.trim().ifBlank { "Destino" }

        legsJson.forEachIndexed { legIdx, legElem ->
            val stepsArr = legElem.jsonObject["steps"]?.jsonArray ?: return@forEachIndexed
            stepsArr.forEach { stepElem ->
                val stepObj = stepElem.jsonObject
                val maneuver = stepObj["maneuver"]?.jsonObject ?: return@forEach
                val locArr = maneuver["location"]?.jsonArray
                val lon = locArr?.getOrNull(0)?.jsonPrimitive?.doubleOrNull
                val lat = locArr?.getOrNull(1)?.jsonPrimitive?.doubleOrNull
                if (lat == null || lon == null) return@forEach

                val type = maneuver["type"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                val modifier = maneuver["modifier"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                val exitNum = maneuver["exit"]?.jsonPrimitive?.intOrNull
                val name = stepObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val ref = stepObj["ref"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val distanceMeters = stepObj["distance"]?.jsonPrimitive?.doubleOrNull?.roundToInt()?.coerceAtLeast(0) ?: 0
                val durationSeconds = stepObj["duration"]?.jsonPrimitive?.doubleOrNull?.roundToInt()?.coerceAtLeast(0) ?: 0

                val streetName = when {
                    name.isNotBlank() && ref.isNotBlank() && !name.contains(ref, ignoreCase = true) -> "$name ($ref)"
                    name.isNotBlank() -> name
                    ref.isNotBlank() -> ref
                    type == "arrive" -> cleanDest
                    else -> "Via da rota"
                }

                // Se houver múltiplas pernas (ex.: parada intermediária), só o último arrive é chegada final
                val isFinalArrive = type == "arrive" && legIdx == legsJson.lastIndex
                val direction = mapManeuverDirection(type, modifier, isFinalArrive)
                val instruction = buildInstructionPtBr(
                    type = type,
                    modifier = modifier,
                    exitNum = exitNum,
                    streetName = streetName,
                    isFinalArrive = isFinalArrive,
                    destinationLabel = cleanDest
                )

                parsed += NavigationStep(
                    instruction = instruction,
                    streetName = streetName,
                    maneuverLocation = LatLng(lat, lon),
                    distanceMeters = distanceMeters,
                    durationSeconds = durationSeconds,
                    direction = direction
                )
            }
        }
        return parsed
    }

    fun buildFallbackSteps(
        geometry: List<LatLng>,
        destinationLabel: String
    ): List<NavigationStep> {
        if (geometry.isEmpty()) return emptyList()
        val cleanDest = destinationLabel.trim().ifBlank { "Destino" }
        val start = geometry.first()
        val end = geometry.last()
        val totalMeters = GeoSpatialCalculator.remainingPolylineDistanceKm(geometry, 0) * 1000.0
        val departStep = NavigationStep(
            instruction = "Siga pela rota até $cleanDest",
            streetName = cleanDest,
            maneuverLocation = start,
            distanceMeters = totalMeters.roundToInt().coerceAtLeast(0),
            durationSeconds = (GeoSpatialCalculator.estimateEtaMinutes(totalMeters / 1000.0, 60) * 60),
            direction = ManeuverDirection.STRAIGHT
        )
        val arriveStep = NavigationStep(
            instruction = "Chegada em $cleanDest",
            streetName = cleanDest,
            maneuverLocation = end,
            distanceMeters = 0,
            durationSeconds = 0,
            direction = ManeuverDirection.ARRIVE
        )
        return listOf(departStep, arriveStep)
    }

    fun formatManeuverDistance(meters: Int): String {
        val safe = meters.coerceAtLeast(0)
        if (safe < 25) return "Agora"
        if (safe < 1000) {
            val rounded = ((safe + 5) / 10) * 10
            return "${rounded.coerceAtLeast(30)} m"
        }
        val tenths = ((safe / 100.0).roundToInt()).coerceAtLeast(10)
        val whole = tenths / 10
        val frac = tenths % 10
        return if (frac == 0) "$whole km" else "$whole,$frac km"
    }

    fun evaluateGuidance(
        userLocation: LatLng,
        speedKmh: Int,
        targetLocation: LatLng,
        targetLabel: String,
        routeGeometry: List<LatLng>,
        steps: List<NavigationStep>
    ): LiveNavigationGuidance {
        val effectiveGeom = if (routeGeometry.size >= 2) routeGeometry else listOf(userLocation, targetLocation)
        val nearestIdx = GeoSpatialCalculator.findNearestVertexIndex(userLocation, effectiveGeom)

        val activePolyline = buildList {
            add(userLocation)
            for (i in (nearestIdx + 1) until effectiveGeom.size) {
                add(effectiveGeom[i])
            }
            if (lastOrNull() != targetLocation &&
                GeoSpatialCalculator.exactDistanceMeters(last(), targetLocation) > 25.0
            ) {
                add(targetLocation)
            }
        }

        val remainingFromVertexKm = GeoSpatialCalculator.remainingPolylineDistanceKm(effectiveGeom, nearestIdx)
        val distToNextVertexKm = GeoSpatialCalculator.exactDistanceMeters(
            userLocation,
            effectiveGeom[(nearestIdx + 1).coerceAtMost(effectiveGeom.lastIndex)]
        ) / 1000.0
        val rawRemainingKm = if (nearestIdx < effectiveGeom.lastIndex) {
            (remainingFromVertexKm + distToNextVertexKm * 0.4).coerceAtLeast(0.0)
        } else {
            GeoSpatialCalculator.exactDistanceMeters(userLocation, targetLocation) / 1000.0
        }
        val remainingKm = ((rawRemainingKm * 10.0).roundToInt() / 10.0).coerceAtLeast(0.0)

        val effectiveSpeed = speedKmh.takeIf { it >= 12 } ?: 45
        val remainingEtaMin = if (remainingKm <= 0.05) {
            0
        } else {
            GeoSpatialCalculator.estimateEtaMinutes(remainingKm, effectiveSpeed)
        }

        val directTargetMeters = GeoSpatialCalculator.exactDistanceMeters(userLocation, targetLocation)
        val hasArrived = directTargetMeters <= ARRIVAL_DISTANCE_METERS
        val isOffRoute = routeGeometry.size >= 2 &&
            GeoSpatialCalculator.distanceToPolylineMeters(userLocation, routeGeometry) > OFF_ROUTE_REROUTE_METERS

        val effectiveSteps = if (steps.isNotEmpty()) {
            steps
        } else {
            buildFallbackSteps(effectiveGeom, targetLabel)
        }

        val stepIdx = selectCurrentStepIndex(
            userLocation = userLocation,
            nearestRouteIdx = nearestIdx,
            routeGeometry = effectiveGeom,
            steps = effectiveSteps,
            hasArrived = hasArrived
        )

        val currentStep = effectiveSteps[stepIdx]
        val nextStep = effectiveSteps.getOrNull(stepIdx + 1)

        val maneuverDistanceMeters = if (hasArrived) {
            0
        } else {
            val stepRouteIdx = GeoSpatialCalculator.findNearestVertexIndex(currentStep.maneuverLocation, effectiveGeom)
            val alongRouteMeters = if (stepRouteIdx > nearestIdx && effectiveGeom.size >= 2) {
                var sum = GeoSpatialCalculator.exactDistanceMeters(userLocation, effectiveGeom[(nearestIdx + 1).coerceAtMost(effectiveGeom.lastIndex)])
                for (i in (nearestIdx + 1) until stepRouteIdx) {
                    sum += GeoSpatialCalculator.exactDistanceMeters(effectiveGeom[i], effectiveGeom[i + 1])
                }
                sum
            } else {
                GeoSpatialCalculator.exactDistanceMeters(userLocation, currentStep.maneuverLocation)
            }
            alongRouteMeters.roundToInt().coerceAtLeast(0)
        }

        return LiveNavigationGuidance(
            currentStep = currentStep,
            nextStep = nextStep,
            distanceToManeuverMeters = maneuverDistanceMeters,
            formattedDistanceToManeuver = if (hasArrived) "Chegou" else formatManeuverDistance(maneuverDistanceMeters),
            remainingDistanceKm = remainingKm,
            remainingEtaMinutes = remainingEtaMin,
            activePolyline = activePolyline,
            hasArrived = hasArrived,
            isOffRouteForReroute = isOffRoute && !hasArrived
        )
    }

    private fun selectCurrentStepIndex(
        userLocation: LatLng,
        nearestRouteIdx: Int,
        routeGeometry: List<LatLng>,
        steps: List<NavigationStep>,
        hasArrived: Boolean
    ): Int {
        if (steps.size <= 1) return 0
        if (hasArrived) return steps.lastIndex

        for (idx in steps.indices) {
            val step = steps[idx]
            if (idx == steps.lastIndex) return idx
            val stepRouteIdx = GeoSpatialCalculator.findNearestVertexIndex(step.maneuverLocation, routeGeometry)
            val distToManeuver = GeoSpatialCalculator.exactDistanceMeters(userLocation, step.maneuverLocation)
            // O passo de partida (index 0) ou passos cujo ponto de manobra já ficou para trás
            if (step.direction == ManeuverDirection.DEPART && idx + 1 < steps.size && distToManeuver <= 60.0) {
                continue
            }
            if (stepRouteIdx > nearestRouteIdx && distToManeuver > STEP_PASS_DISTANCE_METERS) {
                return idx
            }
            if (stepRouteIdx == nearestRouteIdx && distToManeuver > STEP_PASS_DISTANCE_METERS) {
                return idx
            }
        }
        return steps.lastIndex
    }

    fun formatDistancePtBr(meters: Double): String =
        formatManeuverDistance(meters.roundToInt())

    fun mapMapboxManeuverToDirection(
        type: String?,
        modifier: String?,
        isFinalArrive: Boolean = false
    ): ManeuverDirection = mapManeuverDirection(
        type = type.orEmpty().lowercase(),
        modifier = modifier.orEmpty().lowercase(),
        isFinalArrive = isFinalArrive
    )

    fun parseMapboxLaneComponent(
        indications: List<String>,
        isActive: Boolean,
        activeDirection: String? = null
    ): NavigationLaneGuidance {
        val mapped = indications
            .map { mapLaneIndicationToDirection(it) }
            .distinct()
            .ifEmpty { listOf(ManeuverDirection.STRAIGHT) }
        val activeDir = activeDirection?.let { mapLaneIndicationToDirection(it) }
            ?: mapped.firstOrNull()
        return NavigationLaneGuidance(
            directions = mapped,
            isRecommended = isActive,
            activeDirection = activeDir
        )
    }

    private fun mapLaneIndicationToDirection(indication: String): ManeuverDirection {
        return when (indication.trim().lowercase()) {
            "uturn" -> ManeuverDirection.UTURN
            "sharp right" -> ManeuverDirection.SHARP_RIGHT
            "right" -> ManeuverDirection.TURN_RIGHT
            "slight right" -> ManeuverDirection.SLIGHT_RIGHT
            "sharp left" -> ManeuverDirection.SHARP_LEFT
            "left" -> ManeuverDirection.TURN_LEFT
            "slight left" -> ManeuverDirection.SLIGHT_LEFT
            else -> ManeuverDirection.STRAIGHT
        }
    }

    private fun mapManeuverDirection(
        type: String,
        modifier: String,
        isFinalArrive: Boolean
    ): ManeuverDirection {
        if (isFinalArrive || type == "arrive") return ManeuverDirection.ARRIVE
        return when (type) {
            "depart" -> ManeuverDirection.DEPART
            "roundabout", "rotary", "roundabout turn", "exit roundabout", "exit rotary" -> ManeuverDirection.ROUNDABOUT
            else -> when (modifier) {
                "uturn" -> ManeuverDirection.UTURN
                "sharp right" -> ManeuverDirection.SHARP_RIGHT
                "right" -> ManeuverDirection.TURN_RIGHT
                "slight right" -> ManeuverDirection.SLIGHT_RIGHT
                "sharp left" -> ManeuverDirection.SHARP_LEFT
                "left" -> ManeuverDirection.TURN_LEFT
                "slight left" -> ManeuverDirection.SLIGHT_LEFT
                else -> ManeuverDirection.STRAIGHT
            }
        }
    }

    private fun buildInstructionPtBr(
        type: String,
        modifier: String,
        exitNum: Int?,
        streetName: String,
        isFinalArrive: Boolean,
        destinationLabel: String
    ): String {
        if (isFinalArrive) return "Chegada em $destinationLabel"
        if (type == "arrive") return "Parada intermediária: $streetName"
        if (type == "depart") return "Siga por $streetName"
        if (type == "roundabout" || type == "rotary" || type == "roundabout turn") {
            return if (exitNum != null && exitNum > 0) {
                "Na rotatória, pegue a ${exitNum}ª saída"
            } else {
                "Na rotatória, siga para $streetName"
            }
        }

        val action = when (modifier) {
            "uturn" -> "Faça o retorno"
            "sharp right" -> "Vire acentuadamente à direita"
            "right" -> "Vire à direita"
            "slight right" -> "Mantenha-se à direita"
            "sharp left" -> "Vire acentuadamente à esquerda"
            "left" -> "Vire à esquerda"
            "slight left" -> "Mantenha-se à esquerda"
            else -> if (type == "fork") "Siga em frente" else "Continue em frente"
        }
        return if (streetName == "Via da rota") {
            action
        } else {
            "$action em $streetName"
        }
    }
}
