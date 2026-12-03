package com.letsdrive.app.domain

import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantMeetingEta
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
import com.letsdrive.app.model.RouteSeparationAlert
import com.letsdrive.app.model.Trip
import com.letsdrive.app.model.TripStatus
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Núcleo puro de regras de negócio para detecção de separação de grupo,
 * frescor de timestamps ISO-8601 e composição consistente do estado da viagem.
 */
object SeparationDetector {

    fun parseIsoEpochSeconds(isoTimestamp: String): Long? {
        val clean = isoTimestamp.trim()
        if (clean.length < 19) return null
        val tSep = clean.indexOf('T')
        val spaceSep = clean.indexOf(' ')
        val dateTimeSep = when {
            tSep > 0 -> tSep
            spaceSep > 0 -> spaceSep
            else -> return null
        }
        val datePart = clean.substring(0, dateTimeSep)
        val dateSegments = datePart.split('-')
        if (dateSegments.size != 3) return null
        val year = dateSegments[0].toIntOrNull() ?: return null
        val month = dateSegments[1].toIntOrNull() ?: return null
        val day = dateSegments[2].toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null

        val rest = clean.substring(dateTimeSep + 1)
        if (rest.length < 8) return null
        val hour = rest.substring(0, 2).toIntOrNull() ?: return null
        val minute = rest.substring(3, 5).toIntOrNull() ?: return null
        val second = rest.substring(6, 8).toIntOrNull() ?: return null

        val tzOffsetSeconds = run {
            val tail = rest.substring(8)
            val plusIdx = tail.indexOf('+')
            val minusIdx = tail.indexOf('-')
            val tzIdx = when {
                plusIdx >= 0 -> plusIdx
                minusIdx >= 0 -> minusIdx
                else -> -1
            }
            if (tzIdx < 0) {
                0L
            } else {
                val sign = if (tail[tzIdx] == '-') -1L else 1L
                val tzBody = tail.substring(tzIdx + 1).replace(":", "")
                val tzHour = tzBody.take(2).toIntOrNull() ?: 0
                val tzMin = if (tzBody.length >= 4) tzBody.substring(2, 4).toIntOrNull() ?: 0 else 0
                sign * (tzHour * 3600L + tzMin * 60L)
            }
        }

        // Algoritmo civil Hinnant para dias desde 1970-01-01 em UTC
        val y = year - (if (month <= 2) 1 else 0)
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        val daysSinceEpoch = era * 146097L + doe - 719468L
        val localEpochSec = daysSinceEpoch * 86400L + hour * 3600L + minute * 60L + second
        return localEpochSec - tzOffsetSeconds
    }

    @OptIn(ExperimentalTime::class)
    fun computeSecondsSinceIsoTimestamp(isoTimestamp: String?): Int? {
        val clean = isoTimestamp?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val updatedEpochSec = parseIsoEpochSeconds(clean) ?: return null
        val nowEpochSec = Clock.System.now().epochSeconds
        return (nowEpochSec - updatedEpochSec).toInt().coerceAtLeast(0)
    }

    private const val ORIGIN_STOP_DELIMITER = " || VIA: "

    fun encodeOriginWithOptionalStop(origin: String, extraStop: String?): String {
        val cleanOrigin = origin.trim()
        val cleanStop = extraStop?.trim()?.takeIf { it.isNotBlank() } ?: return cleanOrigin
        return "$cleanOrigin$ORIGIN_STOP_DELIMITER$cleanStop"
    }

    fun decodeOriginAndOptionalStop(rawOriginField: String): Pair<String, String?> {
        val idx = rawOriginField.indexOf(ORIGIN_STOP_DELIMITER)
        if (idx < 0) return rawOriginField.trim() to null
        val orig = rawOriginField.substring(0, idx).trim()
        val stop = rawOriginField.substring(idx + ORIGIN_STOP_DELIMITER.length).trim().takeIf { it.isNotBlank() }
        return orig to stop
    }

    fun computeSimulatedDeviationPoint(
        anchor: LatLng,
        maxDistKm: Double,
        simOffsetProgress: Double = 0.0
    ): LatLng {
        val minDeltaLat = ((maxDistKm + 1.5) / 111.0).coerceAtLeast(0.0295)
        return LatLng(
            latitude = anchor.latitude + minDeltaLat + (simOffsetProgress * 0.002),
            longitude = anchor.longitude - 0.0185
        )
    }

    private fun createSimulatedDeviationParticipant(
        referenceLeaderLoc: LatLng,
        destinationCoords: LatLng,
        maxDistKm: Double,
        simOffsetProgress: Double
    ): Participant {
        val simLocation = computeSimulatedDeviationPoint(referenceLeaderLoc, maxDistKm, simOffsetProgress)
        val simDistFromLeaderKm = GeoSpatialCalculator.distanceKm(referenceLeaderLoc, simLocation)
        val simDistToDestKm = GeoSpatialCalculator.distanceKm(simLocation, destinationCoords)
        val simSpeed = 82
        val simEta = GeoSpatialCalculator.estimateEtaMinutes(simDistToDestKm, simSpeed)
        val isSimAlert = GeoSpatialCalculator.isSeparatedBeyondThreshold(
            a = referenceLeaderLoc,
            b = simLocation,
            thresholdKm = maxDistKm
        )
        return Participant(
            id = "sim-test",
            displayName = "Veículo Teste",
            vehicleLabel = "Simulação de Desvio • Em movimento",
            role = ParticipantRole.MOVING_VEHICLE,
            colorHex = if (isSimAlert) 0xFFFF7E10 else 0xFF38F0FC,
            isCurrentUser = false,
            isHost = false,
            location = simLocation,
            speedKmh = simSpeed,
            distanceToDestinationKm = simDistToDestKm,
            distanceFromLeaderKm = simDistFromLeaderKm,
            etaMinutes = simEta,
            lastUpdatedSecondsAgo = 1,
            status = if (isSimAlert) ParticipantStatus.SEPARATED else ParticipantStatus.ON_ROUTE,
            routeNote = if (isSimAlert) {
                "Afastou-se $simDistFromLeaderKm km (Limite: $maxDistKm km)"
            } else {
                "A $simDistFromLeaderKm km na rota • $simSpeed km/h"
            }
        )
    }

    fun buildTripState(
        tripId: String = "trip-local",
        tripName: String? = null,
        origin: String,
        destination: String,
        inviteCode: String,
        maxDistKm: Double,
        isSeparated: Boolean,
        userDisplayName: String = "Você",
        userVehicleName: String = "Veículo",
        userRole: ParticipantRole = ParticipantRole.MOVING_VEHICLE,
        userLocation: LatLng,
        userSpeedKmh: Int = 0,
        simOffsetProgress: Double = 0.0,
        confirmedMeetingPointId: String? = null,
        confirmedMeetingPointName: String? = null,
        confirmedMeetingPointAddress: String? = null,
        confirmedMeetingPointCoords: LatLng? = null,
        enrichedMeetingPoint: MeetingPointSuggestion? = null,
        isUserSharingLocation: Boolean = true,
        userLastUpdatedSecondsAgo: Int = 0,
        remoteParticipants: List<Participant> = emptyList(),
        remoteAlert: RouteSeparationAlert? = null,
        originCoords: LatLng,
        destinationCoords: LatLng,
        routeGeometry: List<LatLng> = emptyList(),
        intermediateStopAddress: String? = null,
        intermediateStopCoords: LatLng? = null
    ): Trip {
        val effectiveUserLocation = if (userRole == ParticipantRole.STATIONARY_HOST) {
            destinationCoords
        } else {
            userLocation
        }
        val effectiveUserSpeed = if (userRole == ParticipantRole.STATIONARY_HOST) 0 else userSpeedKmh
        val userDistToDest = if (userRole == ParticipantRole.STATIONARY_HOST) {
            0.0
        } else {
            GeoSpatialCalculator.distanceKm(effectiveUserLocation, destinationCoords)
        }
        val userEta = if (userRole == ParticipantRole.STATIONARY_HOST) {
            0
        } else {
            GeoSpatialCalculator.estimateEtaMinutes(userDistToDest, effectiveUserSpeed)
        }

        val referenceLeaderLoc = if (userRole == ParticipantRole.STATIONARY_HOST) {
            remoteParticipants.firstOrNull { it.role != ParticipantRole.STATIONARY_HOST }?.location ?: originCoords
        } else {
            effectiveUserLocation
        }

        val userRoleLabel = when (userRole) {
            ParticipantRole.STATIONARY_HOST -> "No destino • Aguardando grupo"
            ParticipantRole.WALKING_TRANSIT -> "$userVehicleName • Em deslocamento"
            ParticipantRole.MOVING_VEHICLE -> "$userVehicleName • Em movimento"
        }

        val currentUserParticipant = Participant(
            id = "u1",
            displayName = userDisplayName,
            vehicleLabel = userRoleLabel,
            role = userRole,
            colorHex = if (userRole == ParticipantRole.STATIONARY_HOST) 0xFF10CEAB else 0xFF38F0FC,
            isCurrentUser = true,
            isHost = true,
            location = effectiveUserLocation,
            speedKmh = effectiveUserSpeed,
            distanceToDestinationKm = userDistToDest,
            distanceFromLeaderKm = 0.0,
            etaMinutes = userEta,
            lastUpdatedSecondsAgo = if (userRole == ParticipantRole.STATIONARY_HOST) 0 else userLastUpdatedSecondsAgo,
            status = if (userRole == ParticipantRole.STATIONARY_HOST) {
                ParticipantStatus.WAITING_AT_DESTINATION
            } else {
                ParticipantStatus.ON_ROUTE
            },
            routeNote = when {
                !isUserSharingLocation -> "Compartilhamento de localização pausado"
                userRole == ParticipantRole.STATIONARY_HOST -> "Parado no destino (acompanhando chegada)"
                confirmedMeetingPointId != null -> "Rumo ao Ponto de Reencontro"
                effectiveUserSpeed <= 0 -> "Aguardando deslocamento GPS"
                else -> "Em deslocamento • $effectiveUserSpeed km/h"
            }
        )

        val otherParticipants = if (remoteParticipants.isNotEmpty()) {
            val evaluatedRemotes = if (!isSeparated) {
                remoteParticipants
            } else {
                remoteParticipants.map { p ->
                    if (p.role == ParticipantRole.STATIONARY_HOST || p.status == ParticipantStatus.SEPARATED) {
                        p
                    } else {
                        val recalcDist = GeoSpatialCalculator.distanceKm(referenceLeaderLoc, p.location)
                        if (GeoSpatialCalculator.isSeparatedBeyondThreshold(referenceLeaderLoc, p.location, maxDistKm)) {
                            p.copy(
                                status = ParticipantStatus.SEPARATED,
                                colorHex = 0xFFFF7E10,
                                distanceFromLeaderKm = recalcDist,
                                routeNote = "Afastou-se $recalcDist km (Limite: $maxDistKm km)"
                            )
                        } else {
                            p
                        }
                    }
                }
            }
            val hasMovingRemote = evaluatedRemotes.any { it.role != ParticipantRole.STATIONARY_HOST }
            if (isSeparated && !hasMovingRemote) {
                evaluatedRemotes + createSimulatedDeviationParticipant(
                    referenceLeaderLoc = referenceLeaderLoc,
                    destinationCoords = destinationCoords,
                    maxDistKm = maxDistKm,
                    simOffsetProgress = simOffsetProgress
                )
            } else {
                evaluatedRemotes
            }
        } else if (isSeparated) {
            listOf(
                createSimulatedDeviationParticipant(
                    referenceLeaderLoc = referenceLeaderLoc,
                    destinationCoords = destinationCoords,
                    maxDistKm = maxDistKm,
                    simOffsetProgress = simOffsetProgress
                )
            )
        } else {
            emptyList()
        }

        val participants = listOf(currentUserParticipant) + otherParticipants
        val separatedPeer = otherParticipants.firstOrNull { it.status == ParticipantStatus.SEPARATED }

        val activeAlert = remoteAlert ?: separatedPeer?.let { sep ->
            RouteSeparationAlert(
                separatedParticipantId = sep.id,
                separatedParticipantName = sep.displayName,
                currentDistanceKm = sep.distanceFromLeaderKm,
                configuredThresholdKm = maxDistKm,
                detectedReason = "Distância geodésica (${sep.distanceFromLeaderKm} km) ultrapassou o limite de $maxDistKm km (PostGIS ST_DWithin)",
                timestampLabel = "Tempo real"
            )
        }

        val hasMeetingPointContext = separatedPeer != null ||
            activeAlert != null ||
            confirmedMeetingPointId != null ||
            confirmedMeetingPointCoords != null

        val meetingPoints = if (hasMeetingPointContext) {
            if (enrichedMeetingPoint != null) {
                val syncedMp = enrichedMeetingPoint.copy(
                    id = confirmedMeetingPointId ?: enrichedMeetingPoint.id,
                    name = confirmedMeetingPointName ?: enrichedMeetingPoint.name,
                    address = confirmedMeetingPointAddress?.takeIf { it.isNotBlank() } ?: enrichedMeetingPoint.address,
                    coordinates = confirmedMeetingPointCoords ?: enrichedMeetingPoint.coordinates,
                    isConfirmedByUser = confirmedMeetingPointId != null
                )
                listOf(syncedMp)
            } else {
                val movingLocations = participants
                    .filter { it.role != ParticipantRole.STATIONARY_HOST }
                    .map { it.location }
                val routePointCoords = confirmedMeetingPointCoords
                    ?: GeoSpatialCalculator.computeRouteAwareMeetingPoint(
                        movingLocations = movingLocations,
                        destination = destinationCoords,
                        routeGeometry = routeGeometry
                    )
                val participantEtas = participants.map { p ->
                    if (p.role == ParticipantRole.STATIONARY_HOST) {
                        ParticipantMeetingEta(
                            participantId = p.id,
                            participantName = "${p.displayName} (No destino)",
                            distanceKm = 0.0,
                            etaMinutes = 0
                        )
                    } else {
                        val distToMp = GeoSpatialCalculator.distanceKm(p.location, routePointCoords)
                        ParticipantMeetingEta(
                            participantId = p.id,
                            participantName = "${p.displayName} (${p.vehicleLabel.substringBefore("•").trim()})",
                            distanceKm = distToMp,
                            etaMinutes = GeoSpatialCalculator.estimateEtaMinutes(distToMp, p.speedKmh)
                        )
                    }
                }
                val resolvedMpId = confirmedMeetingPointId ?: "mp1"
                val destDisplay = destination.ifBlank { "destino" }
                listOf(
                    MeetingPointSuggestion(
                        id = resolvedMpId,
                        name = confirmedMeetingPointName ?: "Ponto de Convergência da Rota",
                        description = "Ponto de reencontro na rota antes de $destDisplay",
                        address = confirmedMeetingPointAddress?.takeIf { it.isNotBlank() }
                            ?: "Na via rumo a $destDisplay",
                        coordinates = routePointCoords,
                        reason = "Posicionamento à frente do comboio sobre a rota",
                        aiAdvisoryNote = if (activeAlert != null) {
                            "${activeAlert.separatedParticipantName} ultrapassou o limite configurado de $maxDistKm km (está a ${activeAlert.currentDistanceKm} km via PostGIS ST_Distance). Este ponto fica à frente na rota para ninguém voltar."
                        } else {
                            "Ponto de reencontro selecionado pelo grupo a caminho de $destDisplay."
                        },
                        participantEtas = participantEtas,
                        isConfirmedByUser = confirmedMeetingPointId != null
                    )
                )
            }
        } else {
            emptyList()
        }

        val cleanDestName = destination.ifBlank { "Definir destino" }
        val resolvedTripName = tripName?.trim()?.takeIf { it.isNotBlank() }
            ?: if (destination.isNotBlank()) "Rota até $destination" else "Nova viagem"
        return Trip(
            id = tripId,
            name = resolvedTripName,
            inviteCode = inviteCode,
            inviteLink = if (inviteCode.isNotBlank()) "letsdrive://join/${inviteCode.removePrefix("#")}" else "",
            originAddress = origin,
            destinationName = cleanDestName,
            destinationAddress = destination,
            originCoordinates = originCoords,
            destinationCoordinates = destinationCoords,
            intermediateStopAddress = intermediateStopAddress,
            intermediateStopCoordinates = intermediateStopCoords,
            routeGeometry = routeGeometry,
            maxSeparationDistanceKm = maxDistKm,
            status = TripStatus.ACTIVE,
            participants = participants,
            activeSeparationAlert = activeAlert,
            suggestedMeetingPoints = meetingPoints,
            selectedMeetingPointId = confirmedMeetingPointId ?: (if (activeAlert != null) "mp1" else null)
        )
    }
}

