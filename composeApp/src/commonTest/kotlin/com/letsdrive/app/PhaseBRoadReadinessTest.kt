package com.letsdrive.app

import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.domain.SeparationDetector
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.ParticipantRole
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhaseBRoadReadinessTest {

    @Test
    fun computeBearingDegreesHandlesCardinalsAndTinyMovements() {
        val origin = LatLng(-9.6000, -35.7000)

        assertNull(
            GeoSpatialCalculator.computeBearingDegrees(
                from = origin,
                to = LatLng(-9.60002, -35.70002) // ~3m < 8m
            )
        )

        val north = GeoSpatialCalculator.computeBearingDegrees(origin, LatLng(-9.5900, -35.7000))
        val east = GeoSpatialCalculator.computeBearingDegrees(origin, LatLng(-9.6000, -35.6900))
        val south = GeoSpatialCalculator.computeBearingDegrees(origin, LatLng(-9.6100, -35.7000))
        val west = GeoSpatialCalculator.computeBearingDegrees(origin, LatLng(-9.6000, -35.7100))

        assertTrue(north != null && (north < 5f || north > 355f), "Norte esperado ~0°, obtido $north")
        assertTrue(east != null && abs(east - 90f) < 5f, "Leste esperado ~90°, obtido $east")
        assertTrue(south != null && abs(south - 180f) < 5f, "Sul esperado ~180°, obtido $south")
        assertTrue(west != null && abs(west - 270f) < 5f, "Oeste esperado ~270°, obtido $west")
    }

    @Test
    fun remainingRouteDistanceFollowsLShapedPolylineAndDecreasesAlongRoute() {
        val route = listOf(
            LatLng(-9.6600, -35.7000),
            LatLng(-9.6000, -35.7000),
            LatLng(-9.6000, -35.6400)
        )
        val start = route.first()
        val halfwayFirstLeg = LatLng(-9.6300, -35.7000)
        val halfwaySecondLeg = LatLng(-9.6000, -35.6700)

        val straightLineKm = GeoSpatialCalculator.distanceKm(start, route.last())
        val distAtStartKm = GeoSpatialCalculator.computeRemainingRouteDistanceKm(
            point = start,
            destination = route.last(),
            routeGeometry = route,
            isRealRouteGeometry = true
        )
        val distMid1Km = GeoSpatialCalculator.computeRemainingRouteDistanceKm(
            point = halfwayFirstLeg,
            destination = route.last(),
            routeGeometry = route,
            isRealRouteGeometry = true
        )
        val distMid2Km = GeoSpatialCalculator.computeRemainingRouteDistanceKm(
            point = halfwaySecondLeg,
            destination = route.last(),
            routeGeometry = route,
            isRealRouteGeometry = true
        )

        assertTrue(
            distAtStartKm > straightLineKm + 2.0,
            "Rota em L ($distAtStartKm km) deve superar linha reta ($straightLineKm km)"
        )
        assertTrue(distMid1Km < distAtStartKm, "Distância deve diminuir no trecho 1")
        assertTrue(distMid2Km < distMid1Km, "Distância deve diminuir no trecho 2")
    }

    @Test
    fun estimateRoadEtaUsesBaselineSpeedAtStopsAndHandlesSlowTrafficWithout50KmhFloor() {
        // Semáforo (0 km/h) com rota de 30 km prevista em 30 min (60 km/h média) -> 15 km restantes ~= 15 min
        val stoppedEta = GeoSpatialCalculator.estimateRoadEtaMinutes(
            remainingDistanceKm = 15.0,
            currentSpeedKmh = 0,
            baselineRouteDistanceKm = 30.0,
            baselineRouteDurationMinutes = 30
        )
        assertEquals(15, stoppedEta)

        // Trânsito muito lento (20 km/h) em trecho que normalmente leva 40 km/h: média ponderada = 0.6*20 + 0.4*40 = 28 km/h
        val slowEta = GeoSpatialCalculator.estimateRoadEtaMinutes(
            remainingDistanceKm = 14.0,
            currentSpeedKmh = 20,
            baselineRouteDistanceKm = 20.0,
            baselineRouteDurationMinutes = 30
        )
        assertTrue(slowEta >= 25, "ETA em trânsito lento deve refletir velocidade baixa (~30 min), obtido $slowEta")

        assertEquals(0, GeoSpatialCalculator.estimateRoadEtaMinutes(0.10, 60))
    }

    @Test
    fun buildTripStatePropagatesUserBearingAndPolylineDistance() {
        val route = listOf(
            LatLng(-9.6600, -35.7000),
            LatLng(-9.6000, -35.7000),
            LatLng(-9.6000, -35.6400)
        )
        val trip = SeparationDetector.buildTripState(
            tripId = "trip-phase-b",
            origin = "Maceió",
            destination = "Litoral",
            inviteCode = "#PHASEB1",
            maxDistKm = 2.0,
            isSeparated = false,
            userLocation = route.first(),
            userSpeedKmh = 60,
            userRole = ParticipantRole.MOVING_VEHICLE,
            originCoords = route.first(),
            destinationCoords = route.last(),
            routeGeometry = route,
            isRealRouteGeometry = true,
            userBearingDegrees = 12.5f,
            plannedRouteDistanceKm = 13.3,
            plannedRouteDurationMinutes = 14
        )

        val self = trip.participants.first()
        assertEquals(12.5f, self.bearingDegrees)
        assertEquals(13.3, trip.plannedRouteDistanceKm)
        assertEquals(14, trip.plannedRouteDurationMinutes)
        assertTrue(self.distanceToDestinationKm > 11.0)
    }
}
