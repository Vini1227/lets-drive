package com.letsdrive.app

import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.domain.SeparationDetector
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SeparationDetectorTest {

    @Test
    fun parseIsoEpochSecondsHandlesUtcAndTimezoneOffsetsEqually() {
        val utcEpoch = SeparationDetector.parseIsoEpochSeconds("2026-11-14T12:00:00Z")
        val brtEpoch = SeparationDetector.parseIsoEpochSeconds("2026-11-14T09:00:00-03:00")
        val laterUtc = SeparationDetector.parseIsoEpochSeconds("2026-11-14T12:01:30Z")

        assertNotNull(utcEpoch)
        assertEquals(utcEpoch, brtEpoch)
        assertEquals(utcEpoch + 90L, laterUtc)
    }

    @Test
    fun buildTripStateGeneratesCustomDeepLinkAndRouteAwareMeetingPointOnSeparation() {
        val origin = LatLng(-9.6600, -35.7100)
        val dest = LatLng(-9.5000, -35.6600)
        val route = listOf(
            origin,
            LatLng(-9.6200, -35.6980),
            LatLng(-9.5800, -35.6850),
            LatLng(-9.5400, -35.6720),
            dest
        )

        val trip = SeparationDetector.buildTripState(
            tripId = "trip-test-1",
            origin = "Maceió, AL",
            destination = "Praia da Palma, AL",
            inviteCode = "#K7P4M9Q2",
            maxDistKm = 2.0,
            isSeparated = true,
            userDisplayName = "Você (Piloto)",
            userVehicleName = "Sedan",
            userRole = ParticipantRole.MOVING_VEHICLE,
            userLocation = LatLng(-9.6200, -35.6980),
            userSpeedKmh = 60,
            originCoords = origin,
            destinationCoords = dest,
            routeGeometry = route
        )

        assertEquals("letsdrive://join/K7P4M9Q2", trip.inviteLink)
        assertNotNull(trip.activeSeparationAlert)
        assertEquals(1, trip.suggestedMeetingPoints.size)

        val mp = trip.suggestedMeetingPoints.first()
        assertTrue(mp.participantEtas.size >= 2)
        assertTrue(mp.coordinates.latitude > -9.6200)
    }

    @Test
    fun simulatedDeviationAlwaysExceedsThresholdAndWorksWithRemotePeers() {
        val anchor = LatLng(-9.6600, -35.7100)
        val dest = LatLng(-9.5000, -35.6600)
        val deviated = SeparationDetector.computeSimulatedDeviationPoint(anchor, maxDistKm = 2.0)

        assertTrue(GeoSpatialCalculator.isSeparatedBeyondThreshold(anchor, deviated, thresholdKm = 2.0))

        val stationaryRemote = Participant(
            id = "p-host",
            displayName = "Anfitrião",
            vehicleLabel = "Em casa",
            role = ParticipantRole.STATIONARY_HOST,
            colorHex = 0xFF8B5CF6,
            isCurrentUser = false,
            isHost = false,
            location = dest,
            speedKmh = 0,
            distanceToDestinationKm = 0.0,
            distanceFromLeaderKm = 18.0,
            etaMinutes = 0,
            lastUpdatedSecondsAgo = 0,
            status = ParticipantStatus.WAITING_AT_DESTINATION
        )

        val trip = SeparationDetector.buildTripState(
            tripId = "trip-remote-1",
            origin = "Maceió, AL",
            destination = "Praia da Palma, AL",
            inviteCode = "#ABCD1234",
            maxDistKm = 2.0,
            isSeparated = true,
            userDisplayName = "Você",
            userVehicleName = "Sedan",
            userRole = ParticipantRole.MOVING_VEHICLE,
            userLocation = anchor,
            userSpeedKmh = 50,
            remoteParticipants = listOf(stationaryRemote),
            originCoords = anchor,
            destinationCoords = dest
        )

        assertTrue(trip.participants.any { it.id == "p-host" })
        assertTrue(trip.participants.any { it.id == "sim-test" && it.status == ParticipantStatus.SEPARATED })
        assertNotNull(trip.activeSeparationAlert)
    }

    @Test
    fun encodeDecodeOriginStopAndCustomTripNameWorkCleanly() {
        val encoded = SeparationDetector.encodeOriginWithOptionalStop("Maceió Centro", "Posto Tabuleiro")
        val (decodedOrigin, decodedStop) = SeparationDetector.decodeOriginAndOptionalStop(encoded)

        assertEquals("Maceió Centro", decodedOrigin)
        assertEquals("Posto Tabuleiro", decodedStop)

        val (plainOrigin, plainStop) = SeparationDetector.decodeOriginAndOptionalStop("Ponta Verde")
        assertEquals("Ponta Verde", plainOrigin)
        assertEquals(null, plainStop)

        val trip = SeparationDetector.buildTripState(
            tripId = "trip-custom-1",
            tripName = "Comboio Família",
            origin = decodedOrigin,
            destination = "Maragogi, AL",
            inviteCode = "#FAM12345",
            maxDistKm = 3.0,
            isSeparated = false,
            userLocation = LatLng(-9.6600, -35.7100),
            originCoords = LatLng(-9.6600, -35.7100),
            destinationCoords = LatLng(-9.0122, -35.2225),
            intermediateStopAddress = decodedStop
        )

        assertEquals("Comboio Família", trip.name)
        assertEquals("Posto Tabuleiro", trip.intermediateStopAddress)
    }
}

