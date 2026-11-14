package com.letsdrive.app

import com.letsdrive.app.domain.SeparationDetector
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.ParticipantRole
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
}

