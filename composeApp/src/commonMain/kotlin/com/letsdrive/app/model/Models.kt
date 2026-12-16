package com.letsdrive.app.model

import kotlinx.serialization.Serializable

enum class TripStatus {
    ACTIVE,
    COMPLETED,
    CANCELLED
}

enum class ParticipantRole(val label: String) {
    MOVING_VEHICLE("Em movimento"),
    STATIONARY_HOST("Aguardando no local"),
    WALKING_TRANSIT("A pé / Transporte")
}

enum class ParticipantStatus {
    ON_ROUTE,
    SEPARATED,
    WAITING_AT_DESTINATION
}

enum class ConvoyQuickStatus(
    val badgeText: String,
    val shortActionLabel: String,
    val notificationPhrase: String,
    val isArrival: Boolean = false
) {
    ON_THE_WAY("Na rota", "Tudo OK", "retomou o deslocamento normal na rota."),
    FUEL_STOP("Abastecendo", "Abastecer", "avisou: Parei para abastecer."),
    TRAFFIC_SLOW("Trânsito lento", "Trânsito", "avisou: Trânsito lento neste trecho."),
    NEED_STOP("Parada rápida", "Parada", "avisou: Preciso fazer uma parada rápida."),
    WAITING_AT_POINT("No reencontro", "No Ponto", "está aguardando no Ponto de Reencontro.", isArrival = true),
    ARRIVED_MEETING_POINT("Chegou ao ponto", "Cheguei no Ponto", "chegou ao Ponto de Reencontro!", isArrival = true),
    ARRIVED_DESTINATION("No destino", "Cheguei", "chegou ao destino final!", isArrival = true)
}

data class ConvoySignalEvent(
    val key: String,
    val participantId: String,
    val participantName: String,
    val status: ConvoyQuickStatus,
    val timestampEpochSec: Long,
    val isFromCurrentUser: Boolean = false
)

enum class SeparationReason {
    DISTANCE_THRESHOLD,
    OFF_PLANNED_ROUTE
}

data class LatLng(
    val latitude: Double,
    val longitude: Double
)

data class Participant(
    val id: String,
    val displayName: String,
    val vehicleLabel: String,
    val role: ParticipantRole = ParticipantRole.MOVING_VEHICLE,
    val colorHex: Long,
    val isCurrentUser: Boolean = false,
    val isHost: Boolean = false,
    val location: LatLng,
    val speedKmh: Int,
    val distanceToDestinationKm: Double,
    val distanceFromLeaderKm: Double = 0.0,
    val etaMinutes: Int,
    val lastUpdatedSecondsAgo: Int,
    val status: ParticipantStatus = ParticipantStatus.ON_ROUTE,
    val routeNote: String? = null,
    val isOffRoute: Boolean = false,
    val offRouteDistanceMeters: Int = 0,
    val bearingDegrees: Float? = null,
    val quickStatus: ConvoyQuickStatus? = null,
    val quickStatusUpdatedEpochSec: Long? = null,
    val hasArrivedAtMeetingPoint: Boolean = false,
    val hasArrivedAtDestination: Boolean = false
)

data class MeetingPointSuggestion(
    val id: String,
    val name: String,
    val description: String,
    val address: String,
    val coordinates: LatLng,
    val reason: String,
    val aiAdvisoryNote: String,
    val participantEtas: List<ParticipantMeetingEta>,
    val isConfirmedByUser: Boolean = false,
    val categoryLabel: String = "Ponto na Rota",
    val distanceFromOriginKm: Double = 0.0
)

data class ParticipantMeetingEta(
    val participantId: String,
    val participantName: String,
    val distanceKm: Double,
    val etaMinutes: Int
)

@Serializable
data class HistoricalTripItem(
    val id: String,
    val dateLabel: String,
    val originAddress: String,
    val destinationAddress: String,
    val isCompleted: Boolean,
    val inviteCode: String = "",
    val status: String = if (isCompleted) "COMPLETED" else "CANCELLED",
    val tripName: String = ""
)

data class Trip(
    val id: String,
    val name: String,
    val inviteCode: String,
    val inviteLink: String,
    val originAddress: String,
    val destinationName: String,
    val destinationAddress: String,
    val originCoordinates: LatLng = LatLng(-9.6498, -35.7089),
    val destinationCoordinates: LatLng,
    val intermediateStopAddress: String? = null,
    val intermediateStopCoordinates: LatLng? = null,
    val routeGeometry: List<LatLng> = emptyList(),
    val maxSeparationDistanceKm: Double = 2.0,
    val status: TripStatus,
    val participants: List<Participant>,
    val activeSeparationAlert: RouteSeparationAlert? = null,
    val suggestedMeetingPoints: List<MeetingPointSuggestion> = emptyList(),
    val selectedMeetingPointId: String? = null,
    val separationAlerts: List<RouteSeparationAlert> = emptyList(),
    val deviationRoutesByParticipant: Map<String, List<LatLng>> = emptyMap(),
    val isRealRouteGeometry: Boolean = false,
    val plannedRouteDistanceKm: Double = 0.0,
    val plannedRouteDurationMinutes: Int = 0,
    val activeConvoySignals: List<ConvoySignalEvent> = emptyList(),
    val arrivedAtDestinationCount: Int = 0,
    val movingParticipantsCount: Int = 0
)

data class RouteSeparationAlert(
    val separatedParticipantId: String,
    val separatedParticipantName: String,
    val currentDistanceKm: Double,
    val configuredThresholdKm: Double,
    val detectedReason: String,
    val timestampLabel: String,
    val reasonType: SeparationReason = SeparationReason.DISTANCE_THRESHOLD,
    val offRouteMeters: Int = 0,
    val additionalSeparatedNames: List<String> = emptyList()
)
