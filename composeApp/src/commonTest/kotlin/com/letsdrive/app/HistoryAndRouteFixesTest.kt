package com.letsdrive.app

import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.domain.SeparationDetector
import com.letsdrive.app.model.HistoricalTripItem
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.state.SessionStorageManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HistoryAndRouteFixesTest {

    @Test
    fun sanitizeStaleLocalActiveTripsMarksOldActiveTripsAsCompleted() {
        val manager = SessionStorageManager()
        val trips = listOf(
            HistoricalTripItem(
                id = "t1",
                dateLabel = "Hoje",
                originAddress = "Maceió",
                destinationAddress = "Maragogi",
                isCompleted = false,
                inviteCode = "#CUR12345",
                status = "ACTIVE"
            ),
            HistoricalTripItem(
                id = "t2",
                dateLabel = "Ontem",
                originAddress = "Recife",
                destinationAddress = "Porto de Galinhas",
                isCompleted = false,
                inviteCode = "#OLD99999",
                status = "ACTIVE"
            ),
            HistoricalTripItem(
                id = "t3",
                dateLabel = "Ontem",
                originAddress = "Pajuçara",
                destinationAddress = "Francês",
                isCompleted = false,
                inviteCode = "#CAN00001",
                status = "CANCELLED"
            )
        )

        val sanitized = manager.sanitizeStaleLocalActiveTrips(trips, activeInviteCode = "#cur12345")
        assertEquals("ACTIVE", sanitized[0].status)
        assertFalse(sanitized[0].isCompleted)
        assertEquals("COMPLETED", sanitized[1].status)
        assertTrue(sanitized[1].isCompleted)
        assertEquals("CANCELLED", sanitized[2].status)
        assertFalse(sanitized[2].isCompleted)

        val allClosed = manager.sanitizeStaleLocalActiveTrips(trips, activeInviteCode = null)
        assertEquals("COMPLETED", allClosed[0].status)
        assertTrue(allClosed[0].isCompleted)
    }

    @Test
    fun mergeHistoryEntriesPreservesLocallyFinishedStatusOverStaleRemoteActive() {
        val manager = SessionStorageManager()
        val remote = listOf(
            HistoricalTripItem(
                id = "trip-1",
                dateLabel = "Hoje",
                originAddress = "Centro",
                destinationAddress = "Praia do Francês",
                isCompleted = false,
                inviteCode = "#ABC12345",
                status = "ACTIVE"
            )
        )
        val local = listOf(
            HistoricalTripItem(
                id = "trip-1",
                dateLabel = "Hoje",
                originAddress = "Centro",
                destinationAddress = "Praia do Francês",
                isCompleted = true,
                inviteCode = "#ABC12345",
                status = "COMPLETED"
            )
        )

        val merged = manager.mergeHistoryEntries(remote = remote, current = local, activeTripId = null)
        assertEquals(1, merged.size)
        assertEquals("COMPLETED", merged.first().status)
        assertTrue(merged.first().isCompleted)

        val mergedWhileActive = manager.mergeHistoryEntries(remote = remote, current = local, activeTripId = "trip-1")
        assertEquals("ACTIVE", mergedWhileActive.first().status)
        assertFalse(mergedWhileActive.first().isCompleted)
    }

    @Test
    fun removeHistoryEntryRemovesMatchingIdOnly() {
        val manager = SessionStorageManager()
        val trips = listOf(
            HistoricalTripItem("a1", "Hoje", "A", "B", true, "#1111", "COMPLETED"),
            HistoricalTripItem("a2", "Hoje", "C", "D", false, "#2222", "CANCELLED")
        )

        val afterDelete = manager.removeHistoryEntry(trips, "a1")
        assertEquals(1, afterDelete.size)
        assertEquals("a2", afterDelete.first().id)
    }

    @Test
    fun isCurrentLocationPlaceholderDetectsOnlyGpsPlaceholders() {
        assertTrue(RouteSearchService.isCurrentLocationPlaceholder(""))
        assertTrue(RouteSearchService.isCurrentLocationPlaceholder("   "))
        assertTrue(RouteSearchService.isCurrentLocationPlaceholder("Minha localização atual"))
        assertTrue(RouteSearchService.isCurrentLocationPlaceholder("minha localizacao atual"))
        assertTrue(RouteSearchService.isCurrentLocationPlaceholder("Localização GPS (-9.65, -35.71)"))

        assertFalse(RouteSearchService.isCurrentLocationPlaceholder("Av. Paulista, São Paulo"))
        assertFalse(RouteSearchService.isCurrentLocationPlaceholder("Praia do Francês, AL"))
    }

    @Test
    fun idleTripStateHasEmptyInviteCodeAndNoRouteGeometry() {
        val idle = SeparationDetector.buildTripState(
            origin = "",
            destination = "",
            inviteCode = "",
            maxDistKm = 2.0,
            isSeparated = false,
            userLocation = LatLng(-9.6498, -35.7089),
            originCoords = LatLng(-9.6498, -35.7089),
            destinationCoords = LatLng(-9.5120, -35.6810)
        )
        assertEquals("", idle.inviteCode)
        assertEquals("", idle.originAddress)
        assertEquals("", idle.destinationAddress)
        assertTrue(idle.routeGeometry.isEmpty())
    }
}
