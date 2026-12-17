package com.letsdrive.app

import com.letsdrive.app.data.location.SmoothVehicleMotion
import com.letsdrive.app.data.location.SmoothedParticipantPose
import com.letsdrive.app.model.LatLng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmoothVehicleMotionTest {

    @Test
    fun lerpAngleDegreesUsesShortestArcAcrossZero() {
        val mid = SmoothVehicleMotion.lerpAngleDegrees(355f, 5f, 0.5f)
        assertTrue(mid < 1f || mid > 359f, "Expected ~0 deg across 355->5 shortest arc, got $mid")

        val reverseMid = SmoothVehicleMotion.lerpAngleDegrees(5f, 355f, 0.5f)
        assertTrue(reverseMid < 1f || reverseMid > 359f, "Expected ~0 deg across 5->355 shortest arc, got $reverseMid")
    }

    @Test
    fun projectOntoPolylineSnapsNearRoadAndIgnoresFarDeviation() {
        val p0 = LatLng(-8.0000, -34.9000)
        val p1 = LatLng(-7.9980, -34.9000)
        val route = listOf(p0, p1)

        // ~11 meters east of the vertical road (~0.0001 deg lon) -> should snap back onto lon=-34.9000
        val nearPoint = LatLng(-7.9990, -34.8999)
        val (snapped, segBearing) = SmoothVehicleMotion.projectOntoPolyline(nearPoint, route, maxSnapMeters = 24.0)
        assertNotNull(segBearing)
        assertTrue(kotlin.math.abs(snapped.longitude - (-34.9000)) < 1e-5)

        // ~110 meters east (~0.0010 deg lon) -> real deviation, should NOT snap
        val farPoint = LatLng(-7.9990, -34.8990)
        val (unsnapped, noBearing) = SmoothVehicleMotion.projectOntoPolyline(farPoint, route, maxSnapMeters = 24.0)
        assertNull(noBearing)
        assertEquals(farPoint, unsnapped)
    }

    @Test
    fun stepTowardTargetSmoothsShortStepsAndTeleportsLargeJumps() {
        val start = SmoothedParticipantPose(LatLng(-8.0000, -34.9000), 10f)
        val shortTarget = SmoothedParticipantPose(LatLng(-7.9995, -34.9000), 20f)
        val stepped = SmoothVehicleMotion.stepTowardTarget(start, shortTarget, dtSeconds = 0.016f, smoothingRate = 8.0f)

        assertTrue(stepped.location.latitude > start.location.latitude)
        assertTrue(stepped.location.latitude < shortTarget.location.latitude)
        assertNotNull(stepped.bearingDegrees)
        assertTrue(stepped.bearingDegrees in 10f..20f)

        // > 400m jump (~5.5km north) must teleport immediately
        val farTarget = SmoothedParticipantPose(LatLng(-7.9500, -34.9000), 45f)
        val teleported = SmoothVehicleMotion.stepTowardTarget(start, farTarget, dtSeconds = 0.016f)
        assertEquals(farTarget.location, teleported.location)
        assertEquals(farTarget.bearingDegrees, teleported.bearingDegrees)
    }
}
