package com.letsdrive.app.data.location

import com.letsdrive.app.model.LatLng
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

data class SmoothedParticipantPose(
    val location: LatLng,
    val bearingDegrees: Float?
)

/**
 * Motor de movimento contínuo (60 FPS) estilo Waze: interpolação suave, map matching na rota
 * e extrapolação curta entre as amostras de GPS / Realtime.
 */
object SmoothVehicleMotion {

    private const val TELEPORT_METERS = 400.0

    fun lerpLatLng(from: LatLng, to: LatLng, t: Float): LatLng {
        val k = t.coerceIn(0f, 1f).toDouble()
        return LatLng(
            latitude = from.latitude + (to.latitude - from.latitude) * k,
            longitude = from.longitude + (to.longitude - from.longitude) * k
        )
    }

    fun normalizeDegrees(deg: Float): Float = ((deg % 360f) + 360f) % 360f

    fun lerpAngleDegrees(fromDeg: Float, toDeg: Float, t: Float): Float {
        var delta = normalizeDegrees(toDeg) - normalizeDegrees(fromDeg)
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return normalizeDegrees(fromDeg + delta * t.coerceIn(0f, 1f))
    }

    fun bearingBetween(a: LatLng, b: LatLng): Float {
        val lat1 = a.latitude * PI / 180.0
        val lat2 = b.latitude * PI / 180.0
        val dLon = (b.longitude - a.longitude) * PI / 180.0
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return normalizeDegrees((atan2(y, x) * 180.0 / PI).toFloat())
    }

    /**
     * Projeta `point` na polilinha. Se estiver a até `maxSnapMeters`, retorna o ponto "grudado" na rua
     * e o rumo do segmento; caso contrário devolve o ponto original e `null`.
     */
    fun projectOntoPolyline(
        point: LatLng,
        polyline: List<LatLng>,
        maxSnapMeters: Double = 24.0
    ): Pair<LatLng, Float?> {
        if (polyline.size < 2) return point to null
        val cosLat = cos(point.latitude * PI / 180.0).coerceAtLeast(0.01)
        var bestPoint = point
        var bestDist = Double.MAX_VALUE
        var bestBearing: Float? = null
        for (i in 0 until polyline.lastIndex) {
            val a = polyline[i]
            val b = polyline[i + 1]
            val dx = (b.longitude - a.longitude) * cosLat
            val dy = b.latitude - a.latitude
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq <= 1e-14) 0.0 else {
                val px = (point.longitude - a.longitude) * cosLat
                val py = point.latitude - a.latitude
                ((px * dx + py * dy) / lenSq).coerceIn(0.0, 1.0)
            }
            val proj = LatLng(
                latitude = a.latitude + t * (b.latitude - a.latitude),
                longitude = a.longitude + t * (b.longitude - a.longitude)
            )
            val d = GeoSpatialCalculator.exactDistanceMeters(point, proj)
            if (d < bestDist) {
                bestDist = d
                bestPoint = proj
                bestBearing = if (lenSq > 1e-14) bearingBetween(a, b) else null
            }
        }
        return if (bestDist <= maxSnapMeters) bestPoint to bestBearing else point to null
    }

    fun predictForward(
        origin: LatLng,
        speedKmh: Int,
        bearingDegrees: Float?,
        dtSeconds: Double,
        maxLeadMeters: Double = 16.0
    ): LatLng {
        if (bearingDegrees == null || speedKmh < 8 || dtSeconds <= 0.0) return origin
        val meters = ((speedKmh / 3.6) * dtSeconds).coerceAtMost(maxLeadMeters)
        val rad = bearingDegrees * PI / 180.0
        val dLat = (meters * cos(rad)) / 111_320.0
        val dLon = (meters * sin(rad)) / (111_320.0 * cos(origin.latitude * PI / 180.0).coerceAtLeast(0.01))
        return LatLng(origin.latitude + dLat, origin.longitude + dLon)
    }

    fun stepTowardTarget(
        current: SmoothedParticipantPose?,
        target: SmoothedParticipantPose,
        dtSeconds: Float,
        smoothingRate: Float = 7.5f
    ): SmoothedParticipantPose {
        if (current == null) return target
        if (GeoSpatialCalculator.exactDistanceMeters(current.location, target.location) > TELEPORT_METERS) {
            return target
        }
        val alpha = (1f - exp(-smoothingRate * dtSeconds.coerceIn(0f, 0.25f))).coerceIn(0f, 1f)
        val loc = lerpLatLng(current.location, target.location, alpha)
        val bearing = when {
            target.bearingDegrees == null -> current.bearingDegrees
            current.bearingDegrees == null -> target.bearingDegrees
            else -> lerpAngleDegrees(current.bearingDegrees, target.bearingDegrees, alpha)
        }
        return SmoothedParticipantPose(loc, bearing)
    }
}
