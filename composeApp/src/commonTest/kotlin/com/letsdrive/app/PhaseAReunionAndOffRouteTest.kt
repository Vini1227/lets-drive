package com.letsdrive.app

import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.data.location.SafeRoadsidePoi
import com.letsdrive.app.domain.MeetingPointPlanner
import com.letsdrive.app.domain.SeparationDetector
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
import com.letsdrive.app.model.SeparationReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PhaseAReunionAndOffRouteTest {

    @Test
    fun offPlannedRouteDetectsExitBeforeExceedingGroupRadius() {
        val route = listOf(
            LatLng(-9.6600, -35.7000),
            LatLng(-9.6200, -35.7000),
            LatLng(-9.5800, -35.7000),
            LatLng(-9.5400, -35.7000)
        )
        val onRoutePoint = LatLng(-9.6000, -35.7001)
        val offRoutePoint = LatLng(-9.6000, -35.7060) // ~650m a oeste, mas < 1km do líder

        val onRouteMeters = GeoSpatialCalculator.distanceToPolylineMeters(onRoutePoint, route)
        val offRouteMeters = GeoSpatialCalculator.distanceToPolylineMeters(offRoutePoint, route)

        assertTrue(onRouteMeters < 30.0, "Esperado <30m na rota, obtido $onRouteMeters")
        assertFalse(GeoSpatialCalculator.isOffPlannedRoute(onRoutePoint, route))

        assertTrue(offRouteMeters > 450.0, "Esperado >450m fora da rota, obtido $offRouteMeters")
        assertTrue(GeoSpatialCalculator.isOffPlannedRoute(offRoutePoint, route))
    }

    @Test
    fun buildTripStateDetectsOffRouteAndSupportsMultipleSeparatedVehicles() {
        val route = listOf(
            LatLng(-9.6600, -35.7000),
            LatLng(-9.6200, -35.7000),
            LatLng(-9.5800, -35.7000),
            LatLng(-9.5400, -35.7000),
            LatLng(-9.5000, -35.7000)
        )
        val leaderLoc = LatLng(-9.6000, -35.7000)
        val offRoutePeer = Participant(
            id = "p-offroute",
            displayName = "Caio",
            vehicleLabel = "Onix • Em movimento",
            role = ParticipantRole.MOVING_VEHICLE,
            colorHex = 0xFF38F0FC,
            location = LatLng(-9.6000, -35.7060), // ~0.65 km do líder, porém fora da via
            speedKmh = 60,
            distanceToDestinationKm = 11.0,
            distanceFromLeaderKm = 0.7,
            etaMinutes = 11,
            lastUpdatedSecondsAgo = 2,
            status = ParticipantStatus.ON_ROUTE
        )
        val farPeer = Participant(
            id = "p-far",
            displayName = "Marina",
            vehicleLabel = "HB20 • Em movimento",
            role = ParticipantRole.MOVING_VEHICLE,
            colorHex = 0xFF38F0FC,
            location = LatLng(-9.6400, -35.7000), // na rota, porém a 4.4 km (> 2.0 km)
            speedKmh = 70,
            distanceToDestinationKm = 15.5,
            distanceFromLeaderKm = 4.4,
            etaMinutes = 14,
            lastUpdatedSecondsAgo = 2,
            status = ParticipantStatus.SEPARATED
        )

        val trip = SeparationDetector.buildTripState(
            tripId = "trip-multi-sep",
            origin = "Maceió",
            destination = "Litoral Norte",
            inviteCode = "#ABCD1234",
            maxDistKm = 2.0,
            isSeparated = false,
            userLocation = leaderLoc,
            userSpeedKmh = 65,
            remoteParticipants = listOf(offRoutePeer, farPeer),
            originCoords = route.first(),
            destinationCoords = route.last(),
            routeGeometry = route,
            isRealRouteGeometry = true
        )

        assertTrue(trip.isRealRouteGeometry)
        assertEquals(2, trip.separationAlerts.size)
        val offAlert = trip.separationAlerts.first { it.separatedParticipantId == "p-offroute" }
        assertEquals(SeparationReason.OFF_PLANNED_ROUTE, offAlert.reasonType)
        assertTrue(offAlert.offRouteMeters > 350)

        assertNotNull(trip.activeSeparationAlert)
        assertEquals(1, trip.activeSeparationAlert?.additionalSeparatedNames?.size)
    }

    @Test
    fun routeAwareCandidatesGenerateMultipleForwardCheckpoints() {
        val route = listOf(
            LatLng(-9.6600, -35.7000),
            LatLng(-9.6300, -35.7000),
            LatLng(-9.6000, -35.7000),
            LatLng(-9.5700, -35.7000),
            LatLng(-9.5400, -35.7000),
            LatLng(-9.5100, -35.7000),
            LatLng(-9.4800, -35.7000)
        )
        val trailing = LatLng(-9.6300, -35.7000)
        val leader = LatLng(-9.6000, -35.7000)

        val candidates = GeoSpatialCalculator.computeRouteAwareMeetingPointCandidates(
            movingLocations = listOf(trailing, leader),
            destination = route.last(),
            routeGeometry = route,
            maxCandidates = 3
        )

        assertTrue(candidates.size in 2..3, "Esperado 2-3 candidatos à frente, obtido ${candidates.size}")
        candidates.forEach { pt ->
            assertTrue(
                pt.latitude > leader.latitude,
                "Candidato ($pt) deve estar à frente do líder ($leader)"
            )
        }
        assertTrue(candidates.last().latitude > candidates.first().latitude)
    }

    @Test
    fun safePoiSelectorFiltersBehindAndOffCorridorAndPrioritizesFuelStations() {
        val planner = MeetingPointPlanner()
        val route = listOf(
            LatLng(-9.6600, -35.7000),
            LatLng(-9.6300, -35.7000),
            LatLng(-9.6000, -35.7000),
            LatLng(-9.5700, -35.7000),
            LatLng(-9.5400, -35.7000)
        )
        val leader = LatLng(-9.6000, -35.7000)

        val behindPoi = SafeRoadsidePoi(
            id = "behind",
            name = "Posto Atrás",
            categoryLabel = "Posto de Combustível",
            addressHint = "",
            coordinates = LatLng(-9.6500, -35.7002),
            priorityRank = 0
        )
        val tooFarPoi = SafeRoadsidePoi(
            id = "far-off",
            name = "Posto Longe da Via",
            categoryLabel = "Posto de Combustível",
            addressHint = "",
            coordinates = LatLng(-9.5700, -35.7200), // > 2 km fora do corredor
            priorityRank = 0
        )
        val cafePoi = SafeRoadsidePoi(
            id = "cafe-1",
            name = "Café da Rodovia",
            categoryLabel = "Parada / Alimentação",
            addressHint = "",
            coordinates = LatLng(-9.5750, -35.7005),
            priorityRank = 1
        )
        val fuelPoi = SafeRoadsidePoi(
            id = "fuel-1",
            name = "Posto Shell Km 14",
            categoryLabel = "Posto de Combustível",
            addressHint = "AL-101",
            coordinates = LatLng(-9.5700, -35.7004),
            priorityRank = 0
        )
        val duplicateCloseFuelPoi = SafeRoadsidePoi(
            id = "fuel-dup",
            name = "Posto Genérico",
            categoryLabel = "Posto de Combustível",
            addressHint = "",
            coordinates = LatLng(-9.5690, -35.7004), // < 200m do fuelPoi
            priorityRank = 2
        )

        val selected = planner.selectBestSafePoisForRoute(
            candidates = listOf(behindPoi, tooFarPoi, cafePoi, duplicateCloseFuelPoi, fuelPoi),
            movingLocations = listOf(leader),
            destinationCoords = route.last(),
            routeGeometry = route,
            maxResults = 3
        )

        assertEquals(2, selected.size)
        assertEquals("fuel-1", selected[0].id)
        assertEquals("cafe-1", selected[1].id)
    }

    @Test
    fun manualMeetingPointRequestExposesSuggestionEvenWithoutSeparation() {
        val origin = LatLng(-9.6500, -35.7000)
        val dest = LatLng(-9.5100, -35.7000)
        val route = listOf(origin, LatLng(-9.5800, -35.7000), dest)

        val trip = SeparationDetector.buildTripState(
            tripId = "trip-manual-mp",
            origin = "Maceió",
            destination = "Praia da Palma",
            inviteCode = "#MANUAL12",
            maxDistKm = 2.0,
            isSeparated = false,
            userLocation = origin,
            userSpeedKmh = 50,
            originCoords = origin,
            destinationCoords = dest,
            routeGeometry = route,
            forceSuggestMeetingPoints = true
        )

        assertTrue(trip.separationAlerts.isEmpty())
        assertTrue(trip.suggestedMeetingPoints.isNotEmpty())
    }
}
