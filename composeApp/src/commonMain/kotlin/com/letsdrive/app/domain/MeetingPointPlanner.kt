package com.letsdrive.app.domain

import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.data.location.SafeRoadsidePoi
import com.letsdrive.app.data.location.SnappedRoadPoint
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantMeetingEta
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.RouteSeparationAlert
import com.letsdrive.app.model.SeparationReason
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Planejador multi-opção de Pontos de Reencontro baseado em POIs seguros reais (Overpass API),
 * ajuste à via (OSRM /nearest) e matriz de ETAs conjunta (OSRM /table).
 */
class MeetingPointPlanner(
    private val routeSearchService: RouteSearchService = RouteSearchService()
) {

    private data class CandidateTarget(
        val id: String,
        val name: String,
        val categoryLabel: String,
        val addressHint: String,
        val coordinates: LatLng,
        val reason: String,
        val isConfirmed: Boolean = false
    )

    fun computeCandidateCoords(
        movingLocations: List<LatLng>,
        destination: LatLng,
        routeGeometry: List<LatLng>
    ): LatLng {
        return GeoSpatialCalculator.computeRouteAwareMeetingPoint(
            movingLocations = movingLocations,
            destination = destination,
            routeGeometry = routeGeometry
        )
    }

    /**
     * Filtra POIs seguros garantindo que fiquem à frente do veículo mais adiantado (sem retorno/ré),
     * próximos ao corredor da rota e priorizando postos/áreas de serviço nomeados sem duplicatas coladas.
     */
    fun selectBestSafePoisForRoute(
        candidates: List<SafeRoadsidePoi>,
        movingLocations: List<LatLng>,
        destinationCoords: LatLng,
        routeGeometry: List<LatLng>,
        maxResults: Int = 3
    ): List<SafeRoadsidePoi> {
        if (candidates.isEmpty() || maxResults <= 0) return emptyList()

        val hasPolyline = routeGeometry.size >= 2
        val furthestAheadIdx = if (hasPolyline && movingLocations.isNotEmpty()) {
            movingLocations.maxOf { GeoSpatialCalculator.findNearestVertexIndex(it, routeGeometry) }
        } else {
            0
        }
        val furthestLoc = if (hasPolyline && movingLocations.isNotEmpty()) {
            routeGeometry[furthestAheadIdx]
        } else {
            movingLocations.minByOrNull { GeoSpatialCalculator.exactDistanceMeters(it, destinationCoords) }
                ?: destinationCoords
        }
        val minDistToDestMeters = movingLocations.minOfOrNull {
            GeoSpatialCalculator.exactDistanceMeters(it, destinationCoords)
        } ?: Double.MAX_VALUE

        val valid = candidates.filter { poi ->
            val distPoiToDest = GeoSpatialCalculator.exactDistanceMeters(poi.coordinates, destinationCoords)
            val isAhead = if (hasPolyline) {
                GeoSpatialCalculator.findNearestVertexIndex(poi.coordinates, routeGeometry) >= furthestAheadIdx &&
                    distPoiToDest >= 250.0
            } else {
                distPoiToDest < minDistToDestMeters - 250.0 && distPoiToDest >= 250.0
            }
            val withinCorridor = if (hasPolyline) {
                GeoSpatialCalculator.distanceToPolylineMeters(poi.coordinates, routeGeometry) <= 950.0
            } else {
                true
            }
            isAhead && withinCorridor
        }

        val sorted = valid.sortedWith(
            compareBy<SafeRoadsidePoi> { it.priorityRank }
                .thenBy { poi ->
                    val aheadDistKm = GeoSpatialCalculator.exactDistanceMeters(furthestLoc, poi.coordinates) / 1000.0
                    abs(aheadDistKm - 3.2)
                }
        )

        val selected = mutableListOf<SafeRoadsidePoi>()
        for (poi in sorted) {
            if (selected.size >= maxResults) break
            if (selected.none { GeoSpatialCalculator.exactDistanceMeters(it.coordinates, poi.coordinates) < 450.0 }) {
                selected += poi
            }
        }
        return selected
    }

    suspend fun planMeetingPointsOnRoute(
        participants: List<Participant>,
        destinationName: String,
        destinationCoords: LatLng,
        routeGeometry: List<LatLng>,
        maxDistanceKm: Double,
        separationAlerts: List<RouteSeparationAlert>,
        confirmedMeetingPointId: String?,
        confirmedMeetingPointName: String?,
        confirmedMeetingPointAddress: String?,
        confirmedMeetingPointCoords: LatLng?,
        customCandidateCoords: LatLng? = null,
        customCandidateLabel: String? = null
    ): List<MeetingPointSuggestion> {
        val movingParticipants = participants.filter { it.role != ParticipantRole.STATIONARY_HOST }
        val movingSources = movingParticipants.map { it.location }
        val effectiveSources = movingSources.ifEmpty { listOf(destinationCoords) }

        val anchorCandidates = GeoSpatialCalculator.computeRouteAwareMeetingPointCandidates(
            movingLocations = effectiveSources,
            destination = destinationCoords,
            routeGeometry = routeGeometry,
            maxCandidates = 3
        )

        val rawPois = routeSearchService.searchSafeMeetingPoisAlongRoute(anchorCandidates)
        val filteredPois = selectBestSafePoisForRoute(
            candidates = rawPois,
            movingLocations = effectiveSources,
            destinationCoords = destinationCoords,
            routeGeometry = routeGeometry,
            maxResults = 3
        )

        val candidateTargets = mutableListOf<CandidateTarget>()

        if (confirmedMeetingPointCoords != null) {
            candidateTargets += CandidateTarget(
                id = confirmedMeetingPointId ?: "mp1",
                name = confirmedMeetingPointName?.takeIf { it.isNotBlank() }
                    ?.let { RouteSearchService.sanitizeMeetingPointTitle(it) }
                    ?: "Ponto de Reencontro",
                categoryLabel = "Confirmado p/ Grupo",
                addressHint = confirmedMeetingPointAddress.orEmpty(),
                coordinates = confirmedMeetingPointCoords,
                reason = "Ponto confirmado pelo grupo ao longo da rota",
                isConfirmed = true
            )
        }

        if (customCandidateCoords != null) {
            val snappedCustom = routeSearchService.snapToNearestRoad(customCandidateCoords)
            val alreadyNearConfirmed = confirmedMeetingPointCoords != null &&
                GeoSpatialCalculator.exactDistanceMeters(confirmedMeetingPointCoords, snappedCustom.coordinates) < 120.0
            if (!alreadyNearConfirmed) {
                candidateTargets += CandidateTarget(
                    id = "mp-custom",
                    name = customCandidateLabel?.takeIf { it.isNotBlank() }
                        ?: snappedCustom.roadName?.let { "Ponto em $it" }
                        ?: "Ponto escolhido no mapa",
                    categoryLabel = "Escolhido no Mapa",
                    addressHint = snappedCustom.roadName.orEmpty(),
                    coordinates = snappedCustom.coordinates,
                    reason = "Selecionado manualmente no mapa pela equipe"
                )
            }
        }

        filteredPois.forEach { poi ->
            if (candidateTargets.size >= 3) return@forEach
            val tooClose = candidateTargets.any {
                GeoSpatialCalculator.exactDistanceMeters(it.coordinates, poi.coordinates) < 400.0
            }
            if (!tooClose) {
                candidateTargets += CandidateTarget(
                    id = poi.id,
                    name = poi.name,
                    categoryLabel = poi.categoryLabel,
                    addressHint = poi.addressHint,
                    coordinates = poi.coordinates,
                    reason = "${poi.categoryLabel} seguro à frente na rota"
                )
            }
        }

        val leaderIdx = if (routeGeometry.size >= 2 && effectiveSources.isNotEmpty()) {
            effectiveSources.maxOf { GeoSpatialCalculator.findNearestVertexIndex(it, routeGeometry) }
        } else {
            0
        }
        val remainingKm = if (routeGeometry.size >= 2) {
            GeoSpatialCalculator.remainingPolylineDistanceKm(routeGeometry, leaderIdx)
        } else {
            GeoSpatialCalculator.distanceKm(effectiveSources.first(), destinationCoords)
        }
        val desiredMinimumCount = if (remainingKm < 1.5) 1 else 2

        val leaderOriginRef = effectiveSources.firstOrNull() ?: destinationCoords
        if (candidateTargets.size < desiredMinimumCount || candidateTargets.isEmpty()) {
            for ((idx, anchor) in anchorCandidates.withIndex()) {
                if (candidateTargets.size >= 3) break
                val snapped: SnappedRoadPoint = routeSearchService.snapToNearestRoad(anchor)
                val tooClose = candidateTargets.any {
                    GeoSpatialCalculator.exactDistanceMeters(it.coordinates, snapped.coordinates) < 600.0
                }
                if (!tooClose || candidateTargets.isEmpty()) {
                    val aheadKm = ((GeoSpatialCalculator.distanceKm(leaderOriginRef, snapped.coordinates) * 10.0)
                        .roundToInt() / 10.0).coerceAtLeast(0.2)
                    val title = snapped.roadName?.takeIf { it.isNotBlank() }?.let { "Parada em $it" }
                        ?: "Parada sugerida (a $aheadKm km)"
                    candidateTargets += CandidateTarget(
                        id = if (candidateTargets.isEmpty()) "mp1" else "mp-route-${idx + 1}",
                        name = title,
                        categoryLabel = "Ponto na Rota",
                        addressHint = snapped.roadName.orEmpty(),
                        coordinates = snapped.coordinates,
                        reason = "Local seguro à frente na rota do grupo"
                    )
                }
            }
        }

        val originAnchor = effectiveSources.firstOrNull() ?: destinationCoords
        val primaryAlert = separationAlerts.firstOrNull()
        val usedTitles = mutableSetOf<String>()

        return candidateTargets.take(3).map { target ->
            val rawAddress = target.addressHint.takeIf { it.isNotBlank() }
                ?: routeSearchService.reverseGeocode(target.coordinates)
            val resolvedAddress = RouteSearchService.sanitizeUserFacingAddress(
                raw = rawAddress,
                fallback = "Ao longo da rota rumo a $destinationName"
            )
            val baseName = if (
                target.name.startsWith("Parada sugerida") &&
                !resolvedAddress.startsWith("Ao longo da rota") &&
                !RouteSearchService.isCurrentLocationPlaceholder(resolvedAddress)
            ) {
                "Parada em ${resolvedAddress.substringBefore(",").trim()}"
            } else {
                RouteSearchService.sanitizeMeetingPointTitle(target.name)
            }
            val finalName = if (usedTitles.add(baseName)) {
                baseName
            } else {
                val distLabel = ((GeoSpatialCalculator.distanceKm(originAnchor, target.coordinates) * 10.0)
                    .roundToInt() / 10.0).coerceAtLeast(0.2)
                "$baseName (a $distLabel km)".also { usedTitles.add(it) }
            }

            val tableMetrics = routeSearchService.calculateTableEtasToTarget(
                sources = movingSources,
                target = target.coordinates
            )

            var movingIdx = 0
            val participantEtas = participants.map { p ->
                if (p.role == ParticipantRole.STATIONARY_HOST) {
                    ParticipantMeetingEta(
                        participantId = p.id,
                        participantName = "${p.displayName} • No destino",
                        distanceKm = 0.0,
                        etaMinutes = 0
                    )
                } else {
                    val metric = tableMetrics?.getOrNull(movingIdx)
                    movingIdx++
                    val distToMp = metric?.distanceKm
                        ?: GeoSpatialCalculator.distanceKm(p.location, target.coordinates)
                    val etaToMp = metric?.durationMinutes
                        ?: GeoSpatialCalculator.estimateEtaMinutes(distToMp, p.speedKmh)
                    val shortVehicle = p.vehicleLabel.substringBefore("•").trim()
                    ParticipantMeetingEta(
                        participantId = p.id,
                        participantName = if (shortVehicle.isNotBlank()) "${p.displayName} • $shortVehicle" else p.displayName,
                        distanceKm = distToMp,
                        etaMinutes = etaToMp
                    )
                }
            }

            val movingEtas = participantEtas.filter { it.etaMinutes > 0 }
            val spreadNote = if (movingEtas.size >= 2) {
                val minEta = movingEtas.minOf { it.etaMinutes }
                val maxEta = movingEtas.maxOf { it.etaMinutes }
                val diff = maxEta - minEta
                if (diff > 0) " Chegada próxima para todos (~$diff min de diferença)." else ""
            } else {
                ""
            }

            val extraCount = (separationAlerts.size - 1).coerceAtLeast(0)
            val subjectText = when (extraCount) {
                0 -> primaryAlert?.separatedParticipantName.orEmpty()
                1 -> "${primaryAlert?.separatedParticipantName.orEmpty()} e mais 1 participante"
                else -> "${primaryAlert?.separatedParticipantName.orEmpty()} e mais $extraCount participantes"
            }

            val advisoryNote = when {
                primaryAlert != null && primaryAlert.reasonType == SeparationReason.OFF_PLANNED_ROUTE -> {
                    val verb = if (extraCount > 0) "saíram" else "saiu"
                    "$subjectText $verb do trajeto (${SeparationDetector.formatDistanceBadge(primaryAlert.offRouteMeters)} fora da rota). " +
                        "Sugerimos esta parada à frente para o grupo se reunir sem precisar voltar.$spreadNote"
                }
                primaryAlert != null -> {
                    val verb = if (extraCount > 0) "estão" else "está"
                    "$subjectText $verb a ${primaryAlert.currentDistanceKm} km do grupo (limite de $maxDistanceKm km). " +
                        "Sugerimos esta parada à frente na rota para ninguém precisar voltar.$spreadNote"
                }
                else -> {
                    "Parada sugerida ao longo da rota rumo a $destinationName.$spreadNote"
                }
            }

            MeetingPointSuggestion(
                id = target.id,
                name = finalName,
                description = "${target.categoryLabel} na rota antes de $destinationName",
                address = resolvedAddress,
                coordinates = target.coordinates,
                reason = target.reason,
                aiAdvisoryNote = advisoryNote,
                participantEtas = participantEtas,
                isConfirmedByUser = target.isConfirmed || (confirmedMeetingPointId != null && target.id == confirmedMeetingPointId),
                categoryLabel = target.categoryLabel,
                distanceFromOriginKm = GeoSpatialCalculator.distanceKm(originAnchor, target.coordinates)
            )
        }
    }

    suspend fun enrichMeetingPointOnRoute(
        participants: List<Participant>,
        destinationName: String,
        destinationCoords: LatLng,
        routeGeometry: List<LatLng>,
        maxDistanceKm: Double,
        activeAlert: RouteSeparationAlert?,
        confirmedMeetingPointId: String?,
        confirmedMeetingPointName: String?,
        confirmedMeetingPointAddress: String?,
        confirmedMeetingPointCoords: LatLng?
    ): MeetingPointSuggestion {
        return planMeetingPointsOnRoute(
            participants = participants,
            destinationName = destinationName,
            destinationCoords = destinationCoords,
            routeGeometry = routeGeometry,
            maxDistanceKm = maxDistanceKm,
            separationAlerts = listOfNotNull(activeAlert),
            confirmedMeetingPointId = confirmedMeetingPointId,
            confirmedMeetingPointName = confirmedMeetingPointName,
            confirmedMeetingPointAddress = confirmedMeetingPointAddress,
            confirmedMeetingPointCoords = confirmedMeetingPointCoords
        ).first()
    }
}
