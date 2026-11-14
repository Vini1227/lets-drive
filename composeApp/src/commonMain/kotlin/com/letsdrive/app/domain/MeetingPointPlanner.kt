package com.letsdrive.app.domain

import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.data.location.SnappedRoadPoint
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantMeetingEta
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.RouteSeparationAlert

/**
 * Planejador de Ponto de Reencontro baseado na polilinha da rota, ajuste à via (OSRM /nearest)
 * e cálculo conjunto de ETAs (OSRM /table).
 */
class MeetingPointPlanner(
    private val routeSearchService: RouteSearchService = RouteSearchService()
) {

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
        val movingParticipants = participants.filter { it.role != ParticipantRole.STATIONARY_HOST }
        val movingSources = movingParticipants.map { it.location }

        val snapped: SnappedRoadPoint = if (confirmedMeetingPointCoords != null) {
            SnappedRoadPoint(
                coordinates = confirmedMeetingPointCoords,
                roadName = confirmedMeetingPointName
            )
        } else {
            val rawCandidate = computeCandidateCoords(
                movingLocations = movingSources.ifEmpty { listOf(destinationCoords) },
                destination = destinationCoords,
                routeGeometry = routeGeometry
            )
            routeSearchService.snapToNearestRoad(rawCandidate)
        }

        val resolvedAddress = confirmedMeetingPointAddress?.takeIf { it.isNotBlank() }
            ?: routeSearchService.reverseGeocode(snapped.coordinates)

        val resolvedName = confirmedMeetingPointName?.takeIf { it.isNotBlank() }
            ?: snapped.roadName?.let { "Reencontro: $it" }
            ?: "Ponto de Convergência da Rota"

        val tableMetrics = routeSearchService.calculateTableEtasToTarget(
            sources = movingSources,
            target = snapped.coordinates
        )

        var movingIdx = 0
        val participantEtas = participants.map { p ->
            if (p.role == ParticipantRole.STATIONARY_HOST) {
                ParticipantMeetingEta(
                    participantId = p.id,
                    participantName = "${p.displayName} (No destino)",
                    distanceKm = 0.0,
                    etaMinutes = 0
                )
            } else {
                val metric = tableMetrics?.getOrNull(movingIdx)
                movingIdx++
                val distToMp = metric?.distanceKm
                    ?: GeoSpatialCalculator.distanceKm(p.location, snapped.coordinates)
                val etaToMp = metric?.durationMinutes
                    ?: GeoSpatialCalculator.estimateEtaMinutes(distToMp, p.speedKmh)
                ParticipantMeetingEta(
                    participantId = p.id,
                    participantName = "${p.displayName} (${p.vehicleLabel.substringBefore("•").trim()})",
                    distanceKm = distToMp,
                    etaMinutes = etaToMp
                )
            }
        }

        val advisoryNote = if (activeAlert != null) {
            "${activeAlert.separatedParticipantName} ultrapassou o limite de $maxDistanceKm km " +
                "(a ${activeAlert.currentDistanceKm} km via PostGIS ST_Distance). " +
                "Ponto calculado à frente na rota para ninguém voltar."
        } else {
            "Ponto de reencontro alinhado na rota viária rumo a $destinationName."
        }

        return MeetingPointSuggestion(
            id = confirmedMeetingPointId ?: "mp1",
            name = resolvedName,
            description = "Ponto de reencontro na rota antes de $destinationName",
            address = resolvedAddress,
            coordinates = snapped.coordinates,
            reason = "Posicionamento sobre a polilinha viária com ETAs OSRM",
            aiAdvisoryNote = advisoryNote,
            participantEtas = participantEtas,
            isConfirmedByUser = confirmedMeetingPointId != null
        )
    }
}

