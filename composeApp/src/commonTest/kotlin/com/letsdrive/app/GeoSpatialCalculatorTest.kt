package com.letsdrive.app

import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.model.LatLng
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GeoSpatialCalculatorTest {

    private fun doubleToHex(value: Double, littleEndian: Boolean): String {
        val bits = value.toBits()
        return buildString(16) {
            val indices = if (littleEndian) (0 until 8) else (7 downTo 0)
            for (byteIdx in indices) {
                val b = ((bits ushr (byteIdx * 8)) and 0xFFL).toInt()
                append((b ushr 4).toString(16))
                append((b and 0x0F).toString(16))
            }
        }
    }

    @Test
    fun geodesicDistanceMaceioToRecifeMatchesKnownValue() {
        val maceio = LatLng(-9.6658, -35.7353)
        val recife = LatLng(-8.0476, -34.8770)

        val distKm = GeoSpatialCalculator.distanceKm(maceio, recife)
        assertTrue(distKm in 195.0..215.0, "Esperado ~203 km, obtido $distKm km")
        assertTrue(GeoSpatialCalculator.isSeparatedBeyondThreshold(maceio, recife, 100.0))
    }

    @Test
    fun postGisParsersHandleEwktGeoJsonAndEwkbHex() {
        val expected = LatLng(-9.6498, -35.7089)

        val ewkt = GeoSpatialCalculator.toPostGisEwkt(expected)
        assertEquals("SRID=4326;POINT(-35.7089 -9.6498)", ewkt)

        val parsedEwkt = GeoSpatialCalculator.parsePostGisEwkt(ewkt)
        assertNotNull(parsedEwkt)
        assertTrue(abs(parsedEwkt.latitude - expected.latitude) < 1e-6)
        assertTrue(abs(parsedEwkt.longitude - expected.longitude) < 1e-6)

        val geoJson = """{"type":"Point","coordinates":[-35.7089,-9.6498]}"""
        val parsedJson = GeoSpatialCalculator.parsePostGisEwkt(geoJson)
        assertNotNull(parsedJson)
        assertTrue(abs(parsedJson.latitude - expected.latitude) < 1e-6)
        assertTrue(abs(parsedJson.longitude - expected.longitude) < 1e-6)

        val ewkbLittleEndian = "0101000020E6100000" +
            doubleToHex(expected.longitude, littleEndian = true) +
            doubleToHex(expected.latitude, littleEndian = true)
        val parsedEwkbLe = GeoSpatialCalculator.parsePostGisEwkt(ewkbLittleEndian)
        assertNotNull(parsedEwkbLe)
        assertTrue(abs(parsedEwkbLe.latitude - expected.latitude) < 1e-6)
        assertTrue(abs(parsedEwkbLe.longitude - expected.longitude) < 1e-6)

        val ewkbBigEndian = "0020000001000010E6" +
            doubleToHex(expected.longitude, littleEndian = false) +
            doubleToHex(expected.latitude, littleEndian = false)
        val parsedEwkbBe = GeoSpatialCalculator.parsePostGisEwkt(ewkbBigEndian)
        assertNotNull(parsedEwkbBe)
        assertTrue(abs(parsedEwkbBe.latitude - expected.latitude) < 1e-6)
        assertTrue(abs(parsedEwkbBe.longitude - expected.longitude) < 1e-6)
    }

    @Test
    fun routeAwareMeetingPointAlwaysStaysAheadOfFurthestVehicle() {
        val route = listOf(
            LatLng(-9.6600, -35.7000),
            LatLng(-9.6300, -35.6900),
            LatLng(-9.6000, -35.6800),
            LatLng(-9.5700, -35.6700),
            LatLng(-9.5400, -35.6600),
            LatLng(-9.5100, -35.6500)
        )
        val trailingCar = LatLng(-9.6310, -35.6910) // próximo do vértice 1
        val leadingCar = LatLng(-9.5990, -35.6805)  // próximo do vértice 2

        val leaderIdx = GeoSpatialCalculator.findNearestVertexIndex(leadingCar, route)
        assertEquals(2, leaderIdx)

        val meetingPoint = GeoSpatialCalculator.computeRouteAwareMeetingPoint(
            movingLocations = listOf(trailingCar, leadingCar),
            destination = route.last(),
            routeGeometry = route
        )

        val distLeaderToDest = GeoSpatialCalculator.distanceKm(leadingCar, route.last())
        val distMeetingToDest = GeoSpatialCalculator.distanceKm(meetingPoint, route.last())
        assertTrue(
            distMeetingToDest < distLeaderToDest,
            "Ponto de reencontro ($distMeetingToDest km do destino) deve ficar à frente do líder ($distLeaderToDest km)"
        )
    }

    @Test
    fun registerKnownPlacePopulatesCacheAndShortNameForInstantResolution() {
        val service = RouteSearchService()
        val targetCoords = LatLng(-8.1234, -34.9123)
        service.registerKnownPlace("Shopping Recife, Recife", targetCoords)

        val resolvedFull = service.resolveCoordinates("Shopping Recife, Recife", LatLng(0.0, 0.0))
        val resolvedShort = service.resolveCoordinates("Shopping Recife", LatLng(0.0, 0.0))

        assertEquals(targetCoords, resolvedFull)
        assertEquals(targetCoords, resolvedShort)
        assertTrue(service.isAddressCachedOrPreset("Shopping Recife"))
    }
}

