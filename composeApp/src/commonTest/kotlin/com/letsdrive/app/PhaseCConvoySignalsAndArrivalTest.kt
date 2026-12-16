package com.letsdrive.app

import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.domain.SeparationDetector
import com.letsdrive.app.model.ConvoyQuickStatus
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhaseCConvoySignalsAndArrivalTest {

    @Test
    fun encodeAndDecodeQuickStatusHandlesCleanBaseTtlAndArrivalPersistence() {
        val now = 1_700_000_000L

        val encodedFuel = SeparationDetector.encodeVehicleWithQuickStatus(
            vehicleLabel = "Onix Preto || QS:TRAFFIC_SLOW:1699999000",
            status = ConvoyQuickStatus.FUEL_STOP,
            timestampEpochSec = now
        )
        assertTrue(encodedFuel.startsWith("Onix Preto"))
        assertFalse(encodedFuel.contains("TRAFFIC_SLOW"))

        val (cleanFuel, decodedFuel, epochFuel) = SeparationDetector.decodeVehicleAndQuickStatus(
            rawVehicleField = encodedFuel,
            nowEpochSec = now + 60L
        )
        assertEquals("Onix Preto", cleanFuel)
        assertEquals(ConvoyQuickStatus.FUEL_STOP, decodedFuel)
        assertEquals(now, epochFuel)

        // Expiração após TTL (900s) para avisos transitórios
        val (cleanExpired, decodedExpired, _) = SeparationDetector.decodeVehicleAndQuickStatus(
            rawVehicleField = encodedFuel,
            nowEpochSec = now + SeparationDetector.QUICK_STATUS_TTL_SECONDS + 10L
        )
        assertEquals("Onix Preto", cleanExpired)
        assertNull(decodedExpired)

        // Limpeza ao enviar ON_THE_WAY
        val cleared = SeparationDetector.encodeVehicleWithQuickStatus(
            vehicleLabel = encodedFuel,
            status = ConvoyQuickStatus.ON_THE_WAY,
            timestampEpochSec = now + 120L
        )
        assertEquals("Onix Preto", cleared)

        // Chegada não expira por TTL
        val encodedArrival = SeparationDetector.encodeVehicleWithQuickStatus(
            vehicleLabel = "Onix Preto",
            status = ConvoyQuickStatus.ARRIVED_DESTINATION,
            timestampEpochSec = now
        )
        val (_, decodedArrival, _) = SeparationDetector.decodeVehicleAndQuickStatus(
            rawVehicleField = encodedArrival,
            nowEpochSec = now + 5000L
        )
        assertEquals(ConvoyQuickStatus.ARRIVED_DESTINATION, decodedArrival)
    }

    @Test
    fun geofenceDetectsArrivalAtMeetingPointAndDestination() {
        val origin = LatLng(-9.6600, -35.7100)
        val mpCoords = LatLng(-9.5800, -35.6900)
        val destCoords = LatLng(-9.5120, -35.6810)

        // Usuário a ~45m do Ponto de Reencontro confirmado
        val nearMp = LatLng(-9.5803, -35.6902)
        assertTrue(GeoSpatialCalculator.isWithinGeofence(nearMp, mpCoords))

        val tripAtMp = SeparationDetector.buildTripState(
            tripId = "trip-mp-geo",
            origin = "Maceió",
            destination = "Praia da Palma",
            inviteCode = "#MPGEO123",
            maxDistKm = 2.0,
            isSeparated = false,
            userLocation = nearMp,
            userSpeedKmh = 5,
            confirmedMeetingPointId = "mp1",
            confirmedMeetingPointName = "Posto Shell",
            confirmedMeetingPointCoords = mpCoords,
            originCoords = origin,
            destinationCoords = destCoords,
            enableUserGeofenceArrival = true
        )
        val userAtMp = tripAtMp.participants.first()
        assertTrue(userAtMp.hasArrivedAtMeetingPoint)
        assertFalse(userAtMp.hasArrivedAtDestination)
        assertEquals(ConvoyQuickStatus.ARRIVED_MEETING_POINT, userAtMp.quickStatus)

        // Usuário a ~35m do Destino final
        val nearDest = LatLng(-9.5122, -35.6812)
        val tripAtDest = SeparationDetector.buildTripState(
            tripId = "trip-dest-geo",
            origin = "Maceió",
            destination = "Praia da Palma",
            inviteCode = "#DESTGEO1",
            maxDistKm = 2.0,
            isSeparated = false,
            userLocation = nearDest,
            userSpeedKmh = 4,
            originCoords = origin,
            destinationCoords = destCoords,
            enableUserGeofenceArrival = true
        )
        val userAtDest = tripAtDest.participants.first()
        assertTrue(userAtDest.hasArrivedAtDestination)
        assertEquals(0.0, userAtDest.distanceToDestinationKm)
        assertEquals(0, userAtDest.etaMinutes)
        assertEquals(1, tripAtDest.arrivedAtDestinationCount)
        assertEquals(1, tripAtDest.movingParticipantsCount)
    }

    @Test
    fun peerAtDestinationDoesNotTriggerFalseSeparationAlertAgainstTrailingLeader() {
        val leaderLoc = LatLng(-9.5500, -35.6900) // ~4.3 km antes do destino
        val destCoords = LatLng(-9.5120, -35.6810)
        val arrivedPeerLoc = LatLng(-9.5121, -35.6811) // já no destino (< 150m)

        val arrivedPeer = Participant(
            id = "p-arrived",
            displayName = "Caio",
            vehicleLabel = "HB20 • Em movimento",
            role = ParticipantRole.MOVING_VEHICLE,
            colorHex = 0xFFFF7E10,
            location = arrivedPeerLoc,
            speedKmh = 0,
            distanceToDestinationKm = 4.3,
            distanceFromLeaderKm = 4.3,
            etaMinutes = 5,
            lastUpdatedSecondsAgo = 2,
            status = ParticipantStatus.SEPARATED // simula um estado anterior que precisa ser suprimido ao chegar
        )

        val trip = SeparationDetector.buildTripState(
            tripId = "trip-no-false-sep",
            origin = "Maceió",
            destination = "Praia da Palma",
            inviteCode = "#NOFALSE1",
            maxDistKm = 2.0,
            isSeparated = false,
            userLocation = leaderLoc,
            userSpeedKmh = 60,
            remoteParticipants = listOf(arrivedPeer),
            originCoords = LatLng(-9.6500, -35.7100),
            destinationCoords = destCoords
        )

        val evaluatedPeer = trip.participants.first { it.id == "p-arrived" }
        assertTrue(evaluatedPeer.hasArrivedAtDestination)
        assertEquals(ParticipantStatus.ON_ROUTE, evaluatedPeer.status)
        assertEquals(0.0, evaluatedPeer.distanceToDestinationKm)
        assertTrue(trip.separationAlerts.isEmpty(), "Quem já chegou ao destino não deve gerar alerta de separação")
    }

    @Test
    fun activeConvoySignalsAggregateAndSortNewestFirst() {
        val origin = LatLng(-9.6500, -35.7100)
        val dest = LatLng(-9.5120, -35.6810)
        val peerOlder = Participant(
            id = "p1",
            displayName = "Marina",
            vehicleLabel = "Pulse • Em movimento",
            role = ParticipantRole.MOVING_VEHICLE,
            colorHex = 0xFF38F0FC,
            location = LatLng(-9.6300, -35.7050),
            speedKmh = 45,
            distanceToDestinationKm = 13.0,
            etaMinutes = 15,
            lastUpdatedSecondsAgo = 4,
            quickStatus = ConvoyQuickStatus.TRAFFIC_SLOW,
            quickStatusUpdatedEpochSec = 1000L
        )
        val peerNewer = Participant(
            id = "p2",
            displayName = "Lucas",
            vehicleLabel = "Tracker • Em movimento",
            role = ParticipantRole.MOVING_VEHICLE,
            colorHex = 0xFF38F0FC,
            location = LatLng(-9.6100, -35.7000),
            speedKmh = 0,
            distanceToDestinationKm = 11.0,
            etaMinutes = 12,
            lastUpdatedSecondsAgo = 1,
            quickStatus = ConvoyQuickStatus.FUEL_STOP,
            quickStatusUpdatedEpochSec = 1080L
        )

        val trip = SeparationDetector.buildTripState(
            tripId = "trip-signals",
            origin = "Maceió",
            destination = "Maragogi",
            inviteCode = "#SIGNALS1",
            maxDistKm = 2.0,
            isSeparated = false,
            userDisplayName = "Você (Piloto)",
            userLocation = origin,
            userSpeedKmh = 55,
            remoteParticipants = listOf(peerOlder, peerNewer),
            originCoords = origin,
            destinationCoords = dest,
            userQuickStatus = ConvoyQuickStatus.NEED_STOP,
            userQuickStatusEpochSec = 1040L
        )

        assertEquals(3, trip.activeConvoySignals.size)
        assertEquals("p2", trip.activeConvoySignals[0].participantId)
        assertEquals(ConvoyQuickStatus.FUEL_STOP, trip.activeConvoySignals[0].status)
        assertEquals("u1", trip.activeConvoySignals[1].participantId)
        assertTrue(trip.activeConvoySignals[1].isFromCurrentUser)
        assertEquals("p1", trip.activeConvoySignals[2].participantId)
    }
}
