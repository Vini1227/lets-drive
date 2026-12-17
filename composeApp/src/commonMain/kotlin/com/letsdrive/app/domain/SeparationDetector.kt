package com.letsdrive.app.domain

import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.model.ConvoyQuickStatus
import com.letsdrive.app.model.ConvoySignalEvent
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantMeetingEta
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
import com.letsdrive.app.model.RouteSeparationAlert
import com.letsdrive.app.model.SeparationReason
import com.letsdrive.app.model.Trip
import com.letsdrive.app.model.TripStatus
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Núcleo puro de regras de negócio para detecção de separação de grupo,
 * frescor de timestamps ISO-8601 e composição consistente do estado da viagem.
 */
object SeparationDetector {

    fun formatDistanceBadge(meters: Int): String {
        val safeMeters = meters.coerceAtLeast(0)
        return if (safeMeters >= 1000) {
            val kmRounded = ((safeMeters / 100.0).roundToInt()) / 10.0
            "$kmRounded km"
        } else {
            "$safeMeters m"
        }
    }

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
    private const val QUICK_STATUS_DELIMITER = " || QS:"
    private const val SOFT_LEFT_SUFFIX = " || LEFT"
    const val QUICK_STATUS_TTL_SECONDS = 900L

    fun isParticipantSoftLeft(rawVehicleField: String): Boolean {
        return rawVehicleField.contains(SOFT_LEFT_SUFFIX)
    }

    fun encodeVehicleAsSoftLeft(vehicleLabel: String): String {
        val cleanBase = decodeVehicleAndQuickStatus(vehicleLabel).first.ifBlank { "Veículo" }
        return "$cleanBase$SOFT_LEFT_SUFFIX"
    }

    fun encodeVehicleWithQuickStatus(
        vehicleLabel: String,
        status: ConvoyQuickStatus?,
        timestampEpochSec: Long
    ): String {
        val cleanBase = decodeVehicleAndQuickStatus(vehicleLabel).first.ifBlank { "Meu Veículo" }
        if (status == null || status == ConvoyQuickStatus.ON_THE_WAY) return cleanBase
        return "$cleanBase$QUICK_STATUS_DELIMITER${status.name}:$timestampEpochSec"
    }

    fun decodeVehicleAndQuickStatus(
        rawVehicleField: String,
        nowEpochSec: Long? = null,
        ttlSeconds: Long = QUICK_STATUS_TTL_SECONDS
    ): Triple<String, ConvoyQuickStatus?, Long?> {
        val normalizedRaw = rawVehicleField.replace(SOFT_LEFT_SUFFIX, "").trim()
        val idx = normalizedRaw.indexOf(QUICK_STATUS_DELIMITER)
        if (idx < 0) return Triple(normalizedRaw, null, null)
        val cleanVehicle = normalizedRaw.substring(0, idx).trim().ifBlank { "Veículo" }
        val payload = normalizedRaw.substring(idx + QUICK_STATUS_DELIMITER.length).trim()
        val parts = payload.split(':')
        val statusName = parts.firstOrNull()?.trim().orEmpty()
        val status = ConvoyQuickStatus.entries.firstOrNull { it.name == statusName }
        val epoch = parts.getOrNull(1)?.trim()?.toLongOrNull()
        if (status == null || status == ConvoyQuickStatus.ON_THE_WAY) {
            return Triple(cleanVehicle, null, null)
        }
        if (!status.isArrival && nowEpochSec != null && epoch != null && (nowEpochSec - epoch) > ttlSeconds) {
            return Triple(cleanVehicle, null, null)
        }
        return Triple(cleanVehicle, status, epoch)
    }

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
        simOffsetProgress: Double,
        routeGeometry: List<LatLng> = emptyList(),
        isRealRouteGeometry: Boolean = false,
        plannedRouteDistanceKm: Double = 0.0,
        plannedRouteDurationMinutes: Int = 0
    ): Participant {
        val simLocation = computeSimulatedDeviationPoint(referenceLeaderLoc, maxDistKm, simOffsetProgress)
        val simDistFromLeaderKm = GeoSpatialCalculator.distanceKm(referenceLeaderLoc, simLocation)
        val simDistToDestKm = GeoSpatialCalculator.computeRemainingRouteDistanceKm(
            point = simLocation,
            destination = destinationCoords,
            routeGeometry = routeGeometry,
            isRealRouteGeometry = isRealRouteGeometry
        )
        val simSpeed = 82
        val simEta = GeoSpatialCalculator.estimateRoadEtaMinutes(
            remainingDistanceKm = simDistToDestKm,
            currentSpeedKmh = simSpeed,
            baselineRouteDistanceKm = plannedRouteDistanceKm,
            baselineRouteDurationMinutes = plannedRouteDurationMinutes
        )
        val simBearing = GeoSpatialCalculator.computeBearingDegrees(simLocation, destinationCoords)
        val isSimAlert = GeoSpatialCalculator.isSeparatedBeyondThreshold(
            a = referenceLeaderLoc,
            b = simLocation,
            thresholdKm = maxDistKm
        )
        return Participant(
            id = "sim-test",
            displayName = "Motorista Demo",
            vehicleLabel = "Volkswagen Gol • Prata",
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
            },
            bearingDegrees = simBearing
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
        intermediateStopCoords: LatLng? = null,
        enrichedMeetingPoints: List<MeetingPointSuggestion> = emptyList(),
        remoteAlerts: List<RouteSeparationAlert> = emptyList(),
        deviationRoutesByParticipant: Map<String, List<LatLng>> = emptyMap(),
        isRealRouteGeometry: Boolean = false,
        forceSuggestMeetingPoints: Boolean = false,
        offRouteThresholdMeters: Double = GeoSpatialCalculator.DEFAULT_OFF_ROUTE_THRESHOLD_METERS,
        userBearingDegrees: Float? = null,
        plannedRouteDistanceKm: Double = 0.0,
        plannedRouteDurationMinutes: Int = 0,
        userQuickStatus: ConvoyQuickStatus? = null,
        userQuickStatusEpochSec: Long? = null,
        enableUserGeofenceArrival: Boolean = false
    ): Trip {
        val effectiveUserLocation = if (userRole == ParticipantRole.STATIONARY_HOST) {
            destinationCoords
        } else {
            userLocation
        }
        val effectiveUserSpeed = if (userRole == ParticipantRole.STATIONARY_HOST) 0 else userSpeedKmh

        val hasActiveTripCode = inviteCode.isNotBlank()
        val userArrivedDest = hasActiveTripCode &&
            userRole != ParticipantRole.STATIONARY_HOST &&
            isUserSharingLocation &&
            (
                (enableUserGeofenceArrival && GeoSpatialCalculator.isWithinGeofence(effectiveUserLocation, destinationCoords)) ||
                    userQuickStatus == ConvoyQuickStatus.ARRIVED_DESTINATION
                )
        val userArrivedMp = hasActiveTripCode &&
            !userArrivedDest &&
            userRole != ParticipantRole.STATIONARY_HOST &&
            isUserSharingLocation &&
            confirmedMeetingPointCoords != null &&
            (
                (enableUserGeofenceArrival && GeoSpatialCalculator.isWithinGeofence(effectiveUserLocation, confirmedMeetingPointCoords)) ||
                    userQuickStatus == ConvoyQuickStatus.ARRIVED_MEETING_POINT ||
                    userQuickStatus == ConvoyQuickStatus.WAITING_AT_POINT
                )
        val effectiveUserQuickStatus = when {
            userRole == ParticipantRole.STATIONARY_HOST -> null
            userArrivedDest -> ConvoyQuickStatus.ARRIVED_DESTINATION
            userArrivedMp -> userQuickStatus?.takeIf { it == ConvoyQuickStatus.WAITING_AT_POINT }
                ?: ConvoyQuickStatus.ARRIVED_MEETING_POINT
            else -> userQuickStatus?.takeIf { it != ConvoyQuickStatus.ON_THE_WAY }
        }

        val userDistToDest = when {
            userRole == ParticipantRole.STATIONARY_HOST || userArrivedDest -> 0.0
            else -> GeoSpatialCalculator.computeRemainingRouteDistanceKm(
                point = effectiveUserLocation,
                destination = destinationCoords,
                routeGeometry = routeGeometry,
                isRealRouteGeometry = isRealRouteGeometry
            )
        }
        val userEta = when {
            userRole == ParticipantRole.STATIONARY_HOST || userArrivedDest -> 0
            else -> GeoSpatialCalculator.estimateRoadEtaMinutes(
                remainingDistanceKm = userDistToDest,
                currentSpeedKmh = effectiveUserSpeed,
                baselineRouteDistanceKm = plannedRouteDistanceKm,
                baselineRouteDurationMinutes = plannedRouteDurationMinutes
            )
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

        val hasMovingPeersForUserOffRoute = remoteParticipants.any { it.role != ParticipantRole.STATIONARY_HOST } ||
            hasActiveTripCode
        val userOffMeters = if (
            isRealRouteGeometry &&
            routeGeometry.size >= 2 &&
            userRole != ParticipantRole.STATIONARY_HOST &&
            isUserSharingLocation &&
            !userArrivedDest &&
            !userArrivedMp &&
            hasMovingPeersForUserOffRoute
        ) {
            GeoSpatialCalculator.distanceToPolylineMeters(effectiveUserLocation, routeGeometry).roundToInt()
        } else {
            0
        }
        val isUserOffRoute = userOffMeters > offRouteThresholdMeters

        val currentUserParticipant = Participant(
            id = "u1",
            displayName = userDisplayName,
            vehicleLabel = userRoleLabel,
            role = userRole,
            colorHex = when {
                userArrivedDest -> 0xFF10CEAB
                isUserOffRoute -> 0xFFFF7E10
                userRole == ParticipantRole.STATIONARY_HOST -> 0xFF10CEAB
                else -> 0xFF38F0FC
            },
            isCurrentUser = true,
            isHost = true,
            location = effectiveUserLocation,
            speedKmh = effectiveUserSpeed,
            distanceToDestinationKm = userDistToDest,
            distanceFromLeaderKm = 0.0,
            etaMinutes = userEta,
            lastUpdatedSecondsAgo = if (userRole == ParticipantRole.STATIONARY_HOST) 0 else userLastUpdatedSecondsAgo,
            status = when {
                userRole == ParticipantRole.STATIONARY_HOST -> ParticipantStatus.WAITING_AT_DESTINATION
                isUserOffRoute -> ParticipantStatus.SEPARATED
                else -> ParticipantStatus.ON_ROUTE
            },
            routeNote = when {
                !isUserSharingLocation -> "Compartilhamento de localização pausado"
                userRole == ParticipantRole.STATIONARY_HOST -> "Parado no destino (acompanhando chegada)"
                userArrivedDest -> "Chegou ao destino!"
                userArrivedMp -> "No Ponto de Reencontro • Aguardando grupo"
                isUserOffRoute -> "Fora da rota (${formatDistanceBadge(userOffMeters)})"
                effectiveUserQuickStatus != null -> "${effectiveUserQuickStatus.badgeText} • " +
                    if (effectiveUserSpeed <= 0) "Parado" else "$effectiveUserSpeed km/h"
                confirmedMeetingPointId != null -> "Rumo ao Ponto de Reencontro"
                effectiveUserSpeed <= 0 -> "Aguardando deslocamento GPS"
                else -> "Em deslocamento • $effectiveUserSpeed km/h"
            },
            isOffRoute = isUserOffRoute,
            offRouteDistanceMeters = userOffMeters,
            bearingDegrees = if (userRole == ParticipantRole.STATIONARY_HOST) null else userBearingDegrees,
            quickStatus = effectiveUserQuickStatus,
            quickStatusUpdatedEpochSec = if (effectiveUserQuickStatus != null) userQuickStatusEpochSec else null,
            hasArrivedAtMeetingPoint = userArrivedMp,
            hasArrivedAtDestination = userArrivedDest
        )

        val rawOtherParticipants = if (remoteParticipants.isNotEmpty()) {
            val evaluatedRemotes = remoteParticipants.map { p ->
                if (p.role == ParticipantRole.STATIONARY_HOST) {
                    p
                } else {
                    val noteLower = p.routeNote.orEmpty()
                    val isPausedOrWaiting = noteLower.contains("Pausou", ignoreCase = true) ||
                        noteLower.contains("Aguardando sinal", ignoreCase = true)
                    val peerArrivedDest = p.hasArrivedAtDestination ||
                        p.quickStatus == ConvoyQuickStatus.ARRIVED_DESTINATION ||
                        (hasActiveTripCode && !isPausedOrWaiting &&
                            GeoSpatialCalculator.isWithinGeofence(p.location, destinationCoords))
                    val peerArrivedMp = !peerArrivedDest && (
                        p.hasArrivedAtMeetingPoint ||
                            p.quickStatus == ConvoyQuickStatus.ARRIVED_MEETING_POINT ||
                            p.quickStatus == ConvoyQuickStatus.WAITING_AT_POINT ||
                            (hasActiveTripCode && !isPausedOrWaiting && confirmedMeetingPointCoords != null &&
                                GeoSpatialCalculator.isWithinGeofence(p.location, confirmedMeetingPointCoords))
                        )

                    if (peerArrivedDest) {
                        p.copy(
                            status = ParticipantStatus.ON_ROUTE,
                            colorHex = 0xFF10CEAB,
                            distanceToDestinationKm = 0.0,
                            etaMinutes = 0,
                            isOffRoute = false,
                            offRouteDistanceMeters = 0,
                            quickStatus = ConvoyQuickStatus.ARRIVED_DESTINATION,
                            hasArrivedAtDestination = true,
                            hasArrivedAtMeetingPoint = false,
                            routeNote = "Chegou ao destino!"
                        )
                    } else {
                        val computedOffMeters = if (
                            isRealRouteGeometry &&
                            routeGeometry.size >= 2 &&
                            !isPausedOrWaiting &&
                            !peerArrivedMp
                        ) {
                            GeoSpatialCalculator.distanceToPolylineMeters(p.location, routeGeometry).roundToInt()
                        } else {
                            0
                        }
                        val finalOffMeters = if (peerArrivedMp) 0 else maxOf(computedOffMeters, p.offRouteDistanceMeters)
                        val isPeerOffRoute = !peerArrivedMp && (p.isOffRoute || (computedOffMeters > offRouteThresholdMeters))
                        val recalcDist = GeoSpatialCalculator.distanceKm(referenceLeaderLoc, p.location)
                        val exceedsDistance = isSeparated &&
                            GeoSpatialCalculator.isSeparatedBeyondThreshold(referenceLeaderLoc, p.location, maxDistKm)
                        val alreadySep = p.status == ParticipantStatus.SEPARATED && (isPeerOffRoute || exceedsDistance || p.distanceFromLeaderKm > maxDistKm)

                        val resolvedQuickStatus = when {
                            peerArrivedMp -> p.quickStatus?.takeIf {
                                it == ConvoyQuickStatus.WAITING_AT_POINT || it == ConvoyQuickStatus.ARRIVED_MEETING_POINT
                            } ?: ConvoyQuickStatus.ARRIVED_MEETING_POINT
                            else -> p.quickStatus?.takeIf { it != ConvoyQuickStatus.ON_THE_WAY }
                        }

                        if (alreadySep || exceedsDistance || isPeerOffRoute) {
                            val effectiveDistKm = if (p.distanceFromLeaderKm > 0.0) p.distanceFromLeaderKm else recalcDist
                            val baseSepNote = when {
                                isPeerOffRoute && effectiveDistKm > maxDistKm ->
                                    "Fora da rota (${formatDistanceBadge(finalOffMeters)}) • Afastado $effectiveDistKm km"
                                isPeerOffRoute ->
                                    "Fora da rota (${formatDistanceBadge(finalOffMeters)})"
                                else ->
                                    "Afastou-se $effectiveDistKm km (Limite: $maxDistKm km)"
                            }
                            val finalNote = if (resolvedQuickStatus != null && !resolvedQuickStatus.isArrival) {
                                "${resolvedQuickStatus.badgeText} • $baseSepNote"
                            } else {
                                baseSepNote
                            }
                            p.copy(
                                status = ParticipantStatus.SEPARATED,
                                colorHex = 0xFFFF7E10,
                                distanceFromLeaderKm = effectiveDistKm,
                                routeNote = finalNote,
                                isOffRoute = isPeerOffRoute,
                                offRouteDistanceMeters = finalOffMeters,
                                quickStatus = resolvedQuickStatus,
                                hasArrivedAtMeetingPoint = peerArrivedMp
                            )
                        } else if (peerArrivedMp) {
                            p.copy(
                                status = ParticipantStatus.ON_ROUTE,
                                colorHex = 0xFF10CEAB,
                                isOffRoute = false,
                                offRouteDistanceMeters = 0,
                                quickStatus = resolvedQuickStatus,
                                hasArrivedAtMeetingPoint = true,
                                routeNote = "No Ponto de Reencontro • Aguardando grupo"
                            )
                        } else if (resolvedQuickStatus != null &&
                            !noteLower.startsWith(resolvedQuickStatus.badgeText) &&
                            !isPausedOrWaiting
                        ) {
                            p.copy(
                                routeNote = "${resolvedQuickStatus.badgeText} • ${p.routeNote.orEmpty()}"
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
                    simOffsetProgress = simOffsetProgress,
                    routeGeometry = routeGeometry,
                    isRealRouteGeometry = isRealRouteGeometry,
                    plannedRouteDistanceKm = plannedRouteDistanceKm,
                    plannedRouteDurationMinutes = plannedRouteDurationMinutes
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
                    simOffsetProgress = simOffsetProgress,
                    routeGeometry = routeGeometry,
                    isRealRouteGeometry = isRealRouteGeometry,
                    plannedRouteDistanceKm = plannedRouteDistanceKm,
                    plannedRouteDurationMinutes = plannedRouteDurationMinutes
                )
            )
        } else {
            emptyList()
        }

        val participants = listOf(currentUserParticipant) + rawOtherParticipants
        val separatedPeers = rawOtherParticipants.filter { it.status == ParticipantStatus.SEPARATED }

        val mergedAlertsByParticipant = linkedMapOf<String, RouteSeparationAlert>()
        (listOfNotNull(remoteAlert) + remoteAlerts).forEach { alert ->
            mergedAlertsByParticipant[alert.separatedParticipantId] = alert
        }
        separatedPeers.forEach { sep ->
            if (!mergedAlertsByParticipant.containsKey(sep.id)) {
                val isOnlyOffRoute = sep.isOffRoute && sep.distanceFromLeaderKm <= maxDistKm
                val reasonType = if (isOnlyOffRoute) {
                    SeparationReason.OFF_PLANNED_ROUTE
                } else {
                    SeparationReason.DISTANCE_THRESHOLD
                }
                val detectedReason = if (isOnlyOffRoute) {
                    "Saiu ${formatDistanceBadge(sep.offRouteDistanceMeters)} da rota"
                } else if (sep.isOffRoute) {
                    "Fora da rota (${formatDistanceBadge(sep.offRouteDistanceMeters)}) e a ${sep.distanceFromLeaderKm} km do grupo"
                } else {
                    "Está a ${sep.distanceFromLeaderKm} km do grupo (limite de $maxDistKm km)"
                }
                mergedAlertsByParticipant[sep.id] = RouteSeparationAlert(
                    separatedParticipantId = sep.id,
                    separatedParticipantName = sep.displayName,
                    currentDistanceKm = sep.distanceFromLeaderKm,
                    configuredThresholdKm = maxDistKm,
                    detectedReason = detectedReason,
                    timestampLabel = "Tempo real",
                    reasonType = reasonType,
                    offRouteMeters = sep.offRouteDistanceMeters
                )
            }
        }
        if (isUserOffRoute && !mergedAlertsByParticipant.containsKey(currentUserParticipant.id)) {
            mergedAlertsByParticipant[currentUserParticipant.id] = RouteSeparationAlert(
                separatedParticipantId = currentUserParticipant.id,
                separatedParticipantName = currentUserParticipant.displayName,
                currentDistanceKm = 0.0,
                configuredThresholdKm = maxDistKm,
                detectedReason = "Você saiu ${formatDistanceBadge(userOffMeters)} da rota",
                timestampLabel = "Tempo real",
                reasonType = SeparationReason.OFF_PLANNED_ROUTE,
                offRouteMeters = userOffMeters
            )
        }

        val allAlerts = mergedAlertsByParticipant.values.toList()
        val primaryAlert = allAlerts.firstOrNull()?.copy(
            additionalSeparatedNames = allAlerts.drop(1).map { it.separatedParticipantName }
        )

        val hasMeetingPointContext = allAlerts.isNotEmpty() ||
            confirmedMeetingPointId != null ||
            confirmedMeetingPointCoords != null ||
            forceSuggestMeetingPoints

        val sanitizedConfirmedName = confirmedMeetingPointName?.takeIf { it.isNotBlank() }
            ?.let { RouteSearchService.sanitizeMeetingPointTitle(it) }
        val sanitizedConfirmedAddress = confirmedMeetingPointAddress?.takeIf { it.isNotBlank() }
            ?.let { RouteSearchService.sanitizeUserFacingAddress(it, fallback = "Na via rumo ao destino") }

        val meetingPoints = if (hasMeetingPointContext) {
            if (enrichedMeetingPoints.isNotEmpty()) {
                val syncedList = enrichedMeetingPoints.map { mp ->
                    val isMatchedConfirmed = confirmedMeetingPointId != null && (
                        mp.id == confirmedMeetingPointId ||
                            (confirmedMeetingPointName != null && mp.name.equals(confirmedMeetingPointName, ignoreCase = true)) ||
                            (sanitizedConfirmedName != null && mp.name.equals(sanitizedConfirmedName, ignoreCase = true))
                        )
                    if (isMatchedConfirmed) {
                        mp.copy(
                            id = confirmedMeetingPointId ?: mp.id,
                            name = sanitizedConfirmedName ?: RouteSearchService.sanitizeMeetingPointTitle(mp.name),
                            address = sanitizedConfirmedAddress ?: RouteSearchService.sanitizeUserFacingAddress(mp.address),
                            coordinates = confirmedMeetingPointCoords ?: mp.coordinates,
                            isConfirmedByUser = true
                        )
                    } else {
                        mp.copy(isConfirmedByUser = false)
                    }
                }
                if (confirmedMeetingPointId != null && syncedList.none { it.isConfirmedByUser } && confirmedMeetingPointCoords != null) {
                    val movingLocations = participants
                        .filter { it.role != ParticipantRole.STATIONARY_HOST }
                        .map { it.location }
                    val originRef = movingLocations.firstOrNull() ?: originCoords
                    val confirmedItem = MeetingPointSuggestion(
                        id = confirmedMeetingPointId,
                        name = sanitizedConfirmedName ?: "Ponto de Reencontro",
                        description = "Ponto confirmado pelo grupo antes de ${destination.ifBlank { "destino" }}",
                        address = sanitizedConfirmedAddress ?: "Na via rumo ao destino",
                        coordinates = confirmedMeetingPointCoords,
                        reason = "Confirmado pelo grupo no mapa",
                        aiAdvisoryNote = "Ponto de reencontro ativo para o comboio.",
                        participantEtas = participants.map { p ->
                            if (p.role == ParticipantRole.STATIONARY_HOST) {
                                ParticipantMeetingEta(p.id, "${p.displayName} • No destino", 0.0, 0)
                            } else {
                                val distToMp = GeoSpatialCalculator.distanceKm(p.location, confirmedMeetingPointCoords)
                                val shortVehicle = p.vehicleLabel.substringBefore("•").trim()
                                ParticipantMeetingEta(
                                    participantId = p.id,
                                    participantName = if (shortVehicle.isNotBlank()) "${p.displayName} • $shortVehicle" else p.displayName,
                                    distanceKm = distToMp,
                                    etaMinutes = GeoSpatialCalculator.estimateEtaMinutes(distToMp, p.speedKmh)
                                )
                            }
                        },
                        isConfirmedByUser = true,
                        categoryLabel = "Confirmado p/ Grupo",
                        distanceFromOriginKm = GeoSpatialCalculator.distanceKm(originRef, confirmedMeetingPointCoords)
                    )
                    (listOf(confirmedItem) + syncedList).take(3)
                } else {
                    syncedList
                }
            } else if (enrichedMeetingPoint != null) {
                val syncedMp = enrichedMeetingPoint.copy(
                    id = confirmedMeetingPointId ?: enrichedMeetingPoint.id,
                    name = sanitizedConfirmedName ?: RouteSearchService.sanitizeMeetingPointTitle(enrichedMeetingPoint.name),
                    address = sanitizedConfirmedAddress ?: RouteSearchService.sanitizeUserFacingAddress(enrichedMeetingPoint.address),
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
                            participantName = "${p.displayName} • No destino",
                            distanceKm = 0.0,
                            etaMinutes = 0
                        )
                    } else {
                        val distToMp = GeoSpatialCalculator.distanceKm(p.location, routePointCoords)
                        val shortVehicle = p.vehicleLabel.substringBefore("•").trim()
                        ParticipantMeetingEta(
                            participantId = p.id,
                            participantName = if (shortVehicle.isNotBlank()) "${p.displayName} • $shortVehicle" else p.displayName,
                            distanceKm = distToMp,
                            etaMinutes = GeoSpatialCalculator.estimateEtaMinutes(distToMp, p.speedKmh)
                        )
                    }
                }
                val resolvedMpId = confirmedMeetingPointId ?: "mp1"
                val destDisplay = destination.ifBlank { "destino" }
                val originRef = movingLocations.firstOrNull() ?: originCoords
                listOf(
                    MeetingPointSuggestion(
                        id = resolvedMpId,
                        name = sanitizedConfirmedName ?: "Parada sugerida na rota",
                        description = "Ponto de reencontro na rota antes de $destDisplay",
                        address = sanitizedConfirmedAddress
                            ?: "Na via rumo a $destDisplay",
                        coordinates = routePointCoords,
                        reason = "Local seguro à frente na rota do grupo",
                        aiAdvisoryNote = when {
                            primaryAlert != null && primaryAlert.reasonType == SeparationReason.OFF_PLANNED_ROUTE ->
                                "${primaryAlert.separatedParticipantName} saiu ${formatDistanceBadge(primaryAlert.offRouteMeters)} do trajeto. Sugerimos esta parada à frente para reagrupar."
                            primaryAlert != null ->
                                "${primaryAlert.separatedParticipantName} está a ${primaryAlert.currentDistanceKm} km do grupo (limite de $maxDistKm km). Sugerimos esta parada à frente na rota para ninguém precisar voltar."
                            else ->
                                "Parada sugerida ao longo da rota rumo a $destDisplay."
                        },
                        participantEtas = participantEtas,
                        isConfirmedByUser = confirmedMeetingPointId != null,
                        categoryLabel = if (confirmedMeetingPointId != null) "Confirmado p/ Grupo" else "Ponto na Rota",
                        distanceFromOriginKm = GeoSpatialCalculator.distanceKm(originRef, routePointCoords)
                    )
                )
            }
        } else {
            emptyList()
        }

        val cleanDestName = destination.ifBlank { "Definir destino" }
        val resolvedTripName = tripName?.trim()?.takeIf { it.isNotBlank() }
            ?: if (destination.isNotBlank()) "Rota até $destination" else "Nova viagem"

        val activeConvoySignals = participants
            .mapNotNull { p ->
                val qs = p.quickStatus ?: return@mapNotNull null
                if (qs == ConvoyQuickStatus.ON_THE_WAY) return@mapNotNull null
                val epoch = p.quickStatusUpdatedEpochSec ?: 0L
                val cleanSender = p.displayName
                    .removePrefix("Você (")
                    .removeSuffix(")")
                    .ifBlank { p.displayName }
                ConvoySignalEvent(
                    key = "${p.id}:${qs.name}:$epoch",
                    participantId = p.id,
                    participantName = cleanSender,
                    status = qs,
                    timestampEpochSec = epoch,
                    isFromCurrentUser = p.isCurrentUser
                )
            }
            .sortedByDescending { it.timestampEpochSec }

        val movingParticipants = participants.filter { it.role != ParticipantRole.STATIONARY_HOST }
        val arrivedAtDestinationCount = movingParticipants.count { it.hasArrivedAtDestination }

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
            activeSeparationAlert = primaryAlert,
            suggestedMeetingPoints = meetingPoints,
            selectedMeetingPointId = confirmedMeetingPointId ?: (if (primaryAlert != null) meetingPoints.firstOrNull()?.id else null),
            separationAlerts = allAlerts,
            deviationRoutesByParticipant = deviationRoutesByParticipant,
            isRealRouteGeometry = isRealRouteGeometry,
            plannedRouteDistanceKm = plannedRouteDistanceKm,
            plannedRouteDurationMinutes = plannedRouteDurationMinutes,
            activeConvoySignals = activeConvoySignals,
            arrivedAtDestinationCount = arrivedAtDestinationCount,
            movingParticipantsCount = movingParticipants.size
        )
    }
}

