package com.letsdrive.app

import com.letsdrive.app.data.location.InAppNavigationEngine
import com.letsdrive.app.data.location.ManeuverDirection
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.ui.components.MapBaseStyle
import com.letsdrive.app.ui.components.isNoDataPlaceholderTileBytes
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InAppNavigationAndTileTest {

    @Test
    fun tileStyleMaxZoomAndPlaceholderDetection() {
        assertEquals(16, MapBaseStyle.UBER_DARK.maxNativeTileZoom)
        assertEquals(16, MapBaseStyle.UBER_LIGHT.maxNativeTileZoom)
        assertEquals(19, MapBaseStyle.DETAILED_STREETS.maxNativeTileZoom)

        val esriPlaceholder = ByteArray(2521)
        esriPlaceholder[0] = 0xFF.toByte()
        esriPlaceholder[1] = 0xD8.toByte()
        esriPlaceholder[100] = 9.toByte()
        esriPlaceholder[1000] = 70.toByte()
        assertTrue(isNoDataPlaceholderTileBytes(esriPlaceholder, zoom = 17))

        val normalTile = ByteArray(4535)
        normalTile[0] = 0xFF.toByte()
        normalTile[1] = 0xD8.toByte()
        assertFalse(isNoDataPlaceholderTileBytes(normalTile, zoom = 16))
    }

    @Test
    fun parseOsrmStepsProducesPortugueseInstructions() {
        val legsJson = Json.parseToJsonElement(
            """
            [
              {
                "steps": [
                  {
                    "distance": 420.0,
                    "duration": 40.0,
                    "name": "Av. Paulista",
                    "ref": "",
                    "maneuver": {
                      "type": "depart",
                      "modifier": "straight",
                      "location": [-34.873, -7.940]
                    }
                  },
                  {
                    "distance": 650.0,
                    "duration": 55.0,
                    "name": "Rua Castro Alves",
                    "ref": "PE-015",
                    "maneuver": {
                      "type": "turn",
                      "modifier": "right",
                      "location": [-34.870, -7.937]
                    }
                  },
                  {
                    "distance": 0.0,
                    "duration": 0.0,
                    "name": "",
                    "ref": "",
                    "maneuver": {
                      "type": "arrive",
                      "location": [-34.865, -7.933]
                    }
                  }
                ]
              }
            ]
            """.trimIndent()
        ).jsonArray

        val steps = InAppNavigationEngine.parseOsrmSteps(legsJson, "Janga")
        assertEquals(3, steps.size)
        assertEquals(ManeuverDirection.DEPART, steps[0].direction)
        assertTrue(steps[0].instruction.contains("Av. Paulista"))
        assertEquals(ManeuverDirection.TURN_RIGHT, steps[1].direction)
        assertTrue(steps[1].instruction.contains("Vire à direita"))
        assertTrue(steps[1].instruction.contains("Rua Castro Alves"))
        assertEquals(ManeuverDirection.ARRIVE, steps[2].direction)
        assertEquals("Chegada em Janga", steps[2].instruction)
    }

    @Test
    fun formatDistanceAndEvaluateGuidanceTracksProgressAndReroute() {
        assertEquals("Agora", InAppNavigationEngine.formatManeuverDistance(10))
        assertEquals("250 m", InAppNavigationEngine.formatManeuverDistance(248))
        assertEquals("1,5 km", InAppNavigationEngine.formatManeuverDistance(1520))

        val p0 = LatLng(-7.9400, -34.8730)
        val p1 = LatLng(-7.9380, -34.8710)
        val p2 = LatLng(-7.9350, -34.8680)
        val geometry = listOf(p0, p1, p2)
        val steps = InAppNavigationEngine.buildFallbackSteps(geometry, "Praia do Janga")

        val onRouteGuidance = InAppNavigationEngine.evaluateGuidance(
            userLocation = p0,
            speedKmh = 50,
            targetLocation = p2,
            targetLabel = "Praia do Janga",
            routeGeometry = geometry,
            steps = steps
        )
        assertFalse(onRouteGuidance.hasArrived)
        assertFalse(onRouteGuidance.isOffRouteForReroute)
        assertTrue(onRouteGuidance.activePolyline.size >= 2)
        assertTrue(onRouteGuidance.remainingDistanceKm > 0.0)

        // Desvio > 95m da polilinha deve acionar sinalização de recálculo automático
        val offRouteLocation = LatLng(-7.9380, -34.8660)
        val offRouteGuidance = InAppNavigationEngine.evaluateGuidance(
            userLocation = offRouteLocation,
            speedKmh = 45,
            targetLocation = p2,
            targetLabel = "Praia do Janga",
            routeGeometry = geometry,
            steps = steps
        )
        assertTrue(offRouteGuidance.isOffRouteForReroute)

        // Chegada < 45m do destino
        val arrivedGuidance = InAppNavigationEngine.evaluateGuidance(
            userLocation = LatLng(-7.93505, -34.86805),
            speedKmh = 10,
            targetLocation = p2,
            targetLabel = "Praia do Janga",
            routeGeometry = geometry,
            steps = steps
        )
        assertTrue(arrivedGuidance.hasArrived)
        assertEquals("Chegou", arrivedGuidance.formattedDistanceToManeuver)
    }
}
