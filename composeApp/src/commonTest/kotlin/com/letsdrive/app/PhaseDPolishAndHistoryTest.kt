package com.letsdrive.app

import com.letsdrive.app.domain.SeparationDetector
import com.letsdrive.app.model.ConvoyQuickStatus
import com.letsdrive.app.model.HistoricalTripItem
import com.letsdrive.app.state.SessionStorageManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhaseDPolishAndHistoryTest {

    private val storageManager = SessionStorageManager()

    @AfterTest
    fun cleanupStorage() {
        storageManager.clearPersistedSession()
        storageManager.persistRecentTrips(emptyList())
        storageManager.persistDemoModeEnabled(false)
    }

    @Test
    fun softLeftEncodingMarksParticipantAndCleansOnStatusOrDecode() {
        val softLeft = SeparationDetector.encodeVehicleAsSoftLeft("Honda Civic || QS:NEED_FUEL:100")
        assertTrue(SeparationDetector.isParticipantSoftLeft(softLeft))
        assertEquals("Honda Civic || LEFT", softLeft)

        val (decodedVehicle, decodedStatus, decodedEpoch) = SeparationDetector.decodeVehicleAndQuickStatus(softLeft)
        assertEquals("Honda Civic", decodedVehicle)
        assertNull(decodedStatus)
        assertNull(decodedEpoch)
        assertFalse(SeparationDetector.isParticipantSoftLeft("Honda Civic"))

        val reJoinedWithStatus = SeparationDetector.encodeVehicleWithQuickStatus(
            vehicleLabel = softLeft,
            status = ConvoyQuickStatus.WAITING_AT_POINT,
            timestampEpochSec = 1750000000L
        )
        assertFalse(SeparationDetector.isParticipantSoftLeft(reJoinedWithStatus))
        assertEquals("Honda Civic || QS:WAITING_AT_POINT:1750000000", reJoinedWithStatus)
    }

    @Test
    fun removeHistoryEntryPersistsDismissalAcrossSyncAndCanBeUnDismissed() {
        storageManager.clearPersistedSession()

        val first = HistoricalTripItem(
            id = "phase-d-1",
            dateLabel = "15/12/26",
            originAddress = "Maceió",
            destinationAddress = "Maragogi",
            isCompleted = true,
            inviteCode = "#PD000001",
            status = "COMPLETED",
            tripName = "Litoral Norte"
        )
        val second = HistoricalTripItem(
            id = "phase-d-2",
            dateLabel = "15/12/26",
            originAddress = "Recife",
            destinationAddress = "Porto de Galinhas",
            isCompleted = true,
            inviteCode = "#PD000002",
            status = "COMPLETED",
            tripName = "Praia"
        )

        val afterRemove = storageManager.removeHistoryEntry(listOf(first, second), "phase-d-1")
        assertEquals(listOf("phase-d-2"), afterRemove.map { it.id })

        val dismissedKeys = storageManager.loadDismissedHistoryKeys()
        assertTrue("id:phase-d-1" in dismissedKeys)
        assertTrue("code:#PD000001" in dismissedKeys)

        val mergedAfterRemote = storageManager.mergeHistoryEntries(
            remote = listOf(first, second),
            current = afterRemove
        )
        assertEquals(listOf("phase-d-2"), mergedAfterRemote.map { it.id })

        val restoredFromDisk = storageManager.loadPersistedRecentTrips().orEmpty()
        assertEquals(listOf("phase-d-2"), restoredFromDisk.map { it.id })

        storageManager.unDismissHistoryEntry(tripId = "phase-d-1", inviteCode = "#PD000001")
        val mergedAfterRejoin = storageManager.mergeHistoryEntries(
            remote = listOf(first, second),
            current = afterRemove
        )
        assertEquals(listOf("phase-d-1", "phase-d-2"), mergedAfterRejoin.map { it.id })
    }

    @Test
    fun demoModeFlagPersistsAcrossSessionSnapshot() {
        storageManager.persistDemoModeEnabled(false)
        assertFalse(storageManager.isDemoModeEnabled())
        assertFalse(storageManager.loadRestoredSessionData().isDemoModeEnabled)

        storageManager.persistDemoModeEnabled(true)
        assertTrue(storageManager.isDemoModeEnabled())
        assertTrue(storageManager.loadRestoredSessionData().isDemoModeEnabled)

        storageManager.persistDemoModeEnabled(false)
        assertFalse(storageManager.loadRestoredSessionData().isDemoModeEnabled)
    }
}
