package com.letsdrive.app.data.location

import com.letsdrive.app.model.LatLng
import kotlin.math.*

/**
 * Motor de cálculo geoespacial multiplataforma (equivalente cliente ao PostGIS geography(Point, 4326)).
 * Calcula distâncias geodésicas reais em metros/quilômetros na superfície terrestre (WGS-84),
 * converte coordenadas para o formato EWKT do PostGIS e estima tempos de chegada (ETA).
 */
object GeoSpatialCalculator {

    private const val EARTH_RADIUS_KM = 6371.0088
    const val DEFAULT_OFF_ROUTE_THRESHOLD_METERS = 350.0
    const val DEFAULT_ARRIVAL_GEOFENCE_METERS = 150.0
    const val ARRIVAL_EXIT_HYSTERESIS_METERS = 280.0

    private fun rawDistanceKm(a: LatLng, b: LatLng): Double {
        val dLat = toRadians(b.latitude - a.latitude)
        val dLon = toRadians(b.longitude - a.longitude)
        val lat1 = toRadians(a.latitude)
        val lat2 = toRadians(b.latitude)

        val sinDLat = sin(dLat / 2.0)
        val sinDLon = sin(dLon / 2.0)
        val h = sinDLat * sinDLat + cos(lat1) * cos(lat2) * sinDLon * sinDLon
        val c = 2.0 * atan2(sqrt(h.coerceIn(0.0, 1.0)), sqrt((1.0 - h).coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_KM * c
    }

    /**
     * Equivalente ao `ST_Distance(a::geography, b::geography) / 1000.0` do PostGIS.
     */
    fun distanceKm(a: LatLng, b: LatLng): Double {
        val rawKm = rawDistanceKm(a, b)
        return (rawKm * 10.0).roundToInt() / 10.0
    }

    /**
     * Equivalente ao `ST_Distance(a::geography, b::geography)` em metros no PostGIS.
     */
    fun distanceMeters(a: LatLng, b: LatLng): Double {
        return distanceKm(a, b) * 1000.0
    }

    /**
     * Distância geodésica exata em metros sem arredondamento de 0.1 km.
     */
    fun exactDistanceMeters(a: LatLng, b: LatLng): Double {
        return rawDistanceKm(a, b) * 1000.0
    }

    /**
     * Calcula a menor distância perpendicular (em metros) de `point` até o segmento `[segStart, segEnd]`.
     */
    fun distanceToSegmentMeters(point: LatLng, segStart: LatLng, segEnd: LatLng): Double {
        val cosLat = cos(toRadians(point.latitude)).coerceAtLeast(0.01)
        val dx = (segEnd.longitude - segStart.longitude) * cosLat
        val dy = segEnd.latitude - segStart.latitude
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-12) return exactDistanceMeters(point, segStart)

        val px = (point.longitude - segStart.longitude) * cosLat
        val py = point.latitude - segStart.latitude
        val t = ((px * dx + py * dy) / lenSq).coerceIn(0.0, 1.0)
        val proj = LatLng(
            latitude = segStart.latitude + t * (segEnd.latitude - segStart.latitude),
            longitude = segStart.longitude + t * (segEnd.longitude - segStart.longitude)
        )
        return exactDistanceMeters(point, proj)
    }

    /**
     * Calcula a menor distância (em metros) de `point` até qualquer segmento da polilinha da rota.
     */
    fun distanceToPolylineMeters(point: LatLng, polyline: List<LatLng>): Double {
        if (polyline.isEmpty()) return 0.0
        if (polyline.size == 1) return exactDistanceMeters(point, polyline.first())
        var best = Double.MAX_VALUE
        for (i in 0 until polyline.lastIndex) {
            val d = distanceToSegmentMeters(point, polyline[i], polyline[i + 1])
            if (d < best) best = d
        }
        return best
    }

    /**
     * Retorna true se o participante se afastou da polilinha planejada além de `thresholdMeters`.
     */
    fun isOffPlannedRoute(
        point: LatLng,
        routeGeometry: List<LatLng>,
        thresholdMeters: Double = DEFAULT_OFF_ROUTE_THRESHOLD_METERS
    ): Boolean {
        return routeGeometry.size >= 2 && distanceToPolylineMeters(point, routeGeometry) > thresholdMeters
    }

    /**
     * Retorna true quando `point` entrou na cerca geográfica de chegada (padrão 150 m).
     */
    fun isWithinGeofence(
        point: LatLng,
        target: LatLng,
        radiusMeters: Double = DEFAULT_ARRIVAL_GEOFENCE_METERS
    ): Boolean {
        return exactDistanceMeters(point, target) <= radiusMeters
    }

    /**
     * Equivalente ao `NOT ST_DWithin(a::geography, b::geography, threshold_meters)` do PostGIS.
     * Retorna true se a distância entre os dois veículos em movimento ultrapassou o limite configurado.
     */
    fun isSeparatedBeyondThreshold(a: LatLng, b: LatLng, thresholdKm: Double): Boolean {
        return distanceKm(a, b) > thresholdKm
    }

    /**
     * Formata uma coordenada para o padrão PostGIS EWKT: `SRID=4326;POINT(longitude latitude)`.
     */
    fun toPostGisEwkt(point: LatLng): String {
        return "SRID=4326;POINT(${point.longitude} ${point.latitude})"
    }

    /**
     * Faz o parse de uma coordenada retornada pelo PostGIS em qualquer formato comum do Supabase/PostgREST:
     * 1. WKT / EWKT: `SRID=4326;POINT(-35.7089 -9.6498)` ou `POINT(-35.7089 -9.6498)`
     * 2. GeoJSON: `{"type":"Point","coordinates":[-35.7089,-9.6498]}`
     * 3. EWKB Hex: string hexadecimal binária retornada por padrão em colunas geography/geometry
     */
    fun parsePostGisEwkt(wkt: String): LatLng? {
        val trimmed = wkt.trim()
        if (trimmed.isEmpty()) return null

        // 1. Formato EWKT / WKT
        if (trimmed.contains("POINT(", ignoreCase = true)) {
            val clean = trimmed.substringAfter("(", "").substringBefore(")", "").trim()
            val parts = clean.split(Regex("\\s+"))
            if (parts.size >= 2) {
                val lon = parts[0].toDoubleOrNull()
                val lat = parts[1].toDoubleOrNull()
                if (lat != null && lon != null && isValidCoordinate(lat, lon)) {
                    return LatLng(latitude = lat, longitude = lon)
                }
            }
        }

        // 2. Formato GeoJSON
        if (trimmed.startsWith("{") && trimmed.contains("coordinates", ignoreCase = true)) {
            val coordsRaw = trimmed
                .substringAfter("coordinates", "")
                .substringAfter("[", "")
                .substringBefore("]", "")
            val parts = coordsRaw.split(",")
            if (parts.size >= 2) {
                val lon = parts[0].trim().toDoubleOrNull()
                val lat = parts[1].trim().toDoubleOrNull()
                if (lat != null && lon != null && isValidCoordinate(lat, lon)) {
                    return LatLng(latitude = lat, longitude = lon)
                }
            }
        }

        // 3. Formato EWKB / WKB Hex (últimos 16 bytes = 32 hex chars para X=lon e Y=lat IEEE-754 float64)
        if (trimmed.length >= 42 && trimmed.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            val isLittleEndian = when {
                trimmed.startsWith("01") -> true
                trimmed.startsWith("00") -> false
                else -> return null
            }
            val xHex = trimmed.substring(trimmed.length - 32, trimmed.length - 16)
            val yHex = trimmed.substring(trimmed.length - 16)
            val lon = parseHexDouble(xHex, isLittleEndian) ?: return null
            val lat = parseHexDouble(yHex, isLittleEndian) ?: return null
            if (isValidCoordinate(lat, lon)) {
                return LatLng(latitude = lat, longitude = lon)
            }
        }

        return null
    }

    private fun isValidCoordinate(lat: Double, lon: Double): Boolean {
        return !lat.isNaN() && !lon.isNaN() && lat in -90.0..90.0 && lon in -180.0..180.0
    }

    private fun parseHexDouble(hex16: String, littleEndian: Boolean): Double? {
        if (hex16.length != 16) return null
        var bits = 0L
        for (byteIdx in 0 until 8) {
            val byteVal = hex16.substring(byteIdx * 2, byteIdx * 2 + 2).toIntOrNull(16) ?: return null
            bits = if (littleEndian) {
                bits or ((byteVal.toLong() and 0xFFL) shl (byteIdx * 8))
            } else {
                (bits shl 8) or (byteVal.toLong() and 0xFFL)
            }
        }
        return Double.fromBits(bits)
    }

    /**
     * Encontra o índice do vértice da polilinha mais próximo da coordenada informada.
     */
    fun findNearestVertexIndex(point: LatLng, polyline: List<LatLng>): Int {
        if (polyline.isEmpty()) return 0
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (idx in polyline.indices) {
            val d = rawDistanceKm(point, polyline[idx])
            if (d < bestDist) {
                bestDist = d
                bestIdx = idx
            }
        }
        return bestIdx
    }

    /**
     * Soma a distância restante ao longo dos segmentos da polilinha a partir de `fromIndex`.
     */
    fun remainingPolylineDistanceKm(polyline: List<LatLng>, fromIndex: Int): Double {
        if (polyline.size < 2) return 0.0
        val safeStart = fromIndex.coerceIn(0, polyline.lastIndex - 1)
        var totalKm = 0.0
        for (i in safeStart until polyline.lastIndex) {
            totalKm += rawDistanceKm(polyline[i], polyline[i + 1])
        }
        return totalKm
    }

    /**
     * Avança `advanceKm` ao longo da polilinha a partir de `startIndex`, interpolando no segmento final.
     */
    fun advanceAlongPolylineByKm(polyline: List<LatLng>, startIndex: Int, advanceKm: Double): LatLng {
        if (polyline.isEmpty()) return LatLng(0.0, 0.0)
        if (polyline.size == 1) return polyline.first()
        val safeStart = startIndex.coerceIn(0, polyline.lastIndex)
        if (advanceKm <= 0.0 || safeStart >= polyline.lastIndex) return polyline[safeStart]

        var accumulated = 0.0
        for (i in safeStart until polyline.lastIndex) {
            val segStart = polyline[i]
            val segEnd = polyline[i + 1]
            val segLen = rawDistanceKm(segStart, segEnd)
            if (accumulated + segLen >= advanceKm && segLen > 0.0001) {
                val fraction = ((advanceKm - accumulated) / segLen).coerceIn(0.0, 1.0)
                return LatLng(
                    latitude = segStart.latitude + (segEnd.latitude - segStart.latitude) * fraction,
                    longitude = segStart.longitude + (segEnd.longitude - segStart.longitude) * fraction
                )
            }
            accumulated += segLen
        }
        return polyline.last()
    }

    /**
     * Calcula um ponto de reencontro ao longo da polilinha da rota real (`routeGeometry`),
     * sempre à frente do participante mais adiantado para que ninguém precise dar ré ou retornar.
     */
    fun computeRouteAwareMeetingPoint(
        movingLocations: List<LatLng>,
        destination: LatLng,
        routeGeometry: List<LatLng>
    ): LatLng {
        if (routeGeometry.size >= 2 && movingLocations.isNotEmpty()) {
            val indices = movingLocations.map { findNearestVertexIndex(it, routeGeometry) }
            val furthestAheadIdx = indices.maxOrNull() ?: 0
            val remainingKm = remainingPolylineDistanceKm(routeGeometry, furthestAheadIdx)
            val advanceKm = (remainingKm * 0.35)
                .coerceIn(1.5, 4.5)
                .coerceAtMost((remainingKm - 0.3).coerceAtLeast(0.0))
            return advanceAlongPolylineByKm(routeGeometry, furthestAheadIdx, advanceKm)
        }
        val leader = movingLocations.firstOrNull() ?: destination
        val separated = movingLocations.lastOrNull() ?: leader
        return computeConvergenceMeetingPoint(leader, separated, destination)
    }

    /**
     * Gera múltiplos candidatos escalonados à frente do participante mais adiantado sobre a polilinha,
     * permitindo consultar POIs seguros e oferecer alternativas reais de parada ao grupo.
     */
    fun computeRouteAwareMeetingPointCandidates(
        movingLocations: List<LatLng>,
        destination: LatLng,
        routeGeometry: List<LatLng>,
        maxCandidates: Int = 3
    ): List<LatLng> {
        if (routeGeometry.size >= 2 && movingLocations.isNotEmpty()) {
            val furthestAheadIdx = movingLocations.maxOf { findNearestVertexIndex(it, routeGeometry) }
            val remainingKm = remainingPolylineDistanceKm(routeGeometry, furthestAheadIdx)
            if (remainingKm <= 1.2) {
                return listOf(computeRouteAwareMeetingPoint(movingLocations, destination, routeGeometry))
            }
            val safeMax = (remainingKm - 0.3).coerceAtLeast(0.9)
            val specs = listOf(
                0.22 to 2.0,
                0.45 to 4.5,
                0.70 to 8.0
            )
            val candidates = mutableListOf<LatLng>()
            for ((fraction, capKm) in specs) {
                if (candidates.size >= maxCandidates) break
                val rawAdvance = (remainingKm * fraction).coerceIn(0.9, minOf(capKm, safeMax))
                val pt = advanceAlongPolylineByKm(routeGeometry, furthestAheadIdx, rawAdvance)
                if (candidates.none { exactDistanceMeters(it, pt) < 600.0 }) {
                    candidates += pt
                }
            }
            if (candidates.isNotEmpty()) return candidates
        }
        return listOf(computeRouteAwareMeetingPoint(movingLocations, destination, routeGeometry))
    }

    /**
     * Calcula um ponto de convergência (Ponto de Reencontro) na direção do destino final
     * entre o líder do comboio e o veículo que se afastou.
     */
    fun computeConvergenceMeetingPoint(
        leader: LatLng,
        separated: LatLng,
        destination: LatLng
    ): LatLng {
        val midLat = (leader.latitude + separated.latitude) / 2.0
        val midLon = (leader.longitude + separated.longitude) / 2.0
        // Avança 45% em direção ao destino a partir do ponto médio entre os dois veículos
        val convLat = midLat + (destination.latitude - midLat) * 0.45
        val convLon = midLon + (destination.longitude - midLon) * 0.45
        return LatLng(convLat, convLon)
    }

    /**
     * Estima o tempo de chegada (ETA em minutos) com base na distância geodésica e velocidade atual.
     */
    fun estimateEtaMinutes(distanceKm: Double, speedKmh: Int): Int {
        if (distanceKm <= 0.15) return 0
        val effectiveSpeed = speedKmh.coerceAtLeast(50)
        return ((distanceKm / effectiveSpeed.toDouble()) * 60.0).roundToInt().coerceAtLeast(1)
    }

    /**
     * Calcula o azimute geográfico (0..360°) entre `from` e `to`, retornando null se o deslocamento for menor que `minMoveMeters`.
     */
    fun computeBearingDegrees(from: LatLng, to: LatLng, minMoveMeters: Double = 8.0): Float? {
        if (exactDistanceMeters(from, to) < minMoveMeters) return null
        val lat1 = toRadians(from.latitude)
        val lat2 = toRadians(to.latitude)
        val dLon = toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = ((atan2(y, x) * (180.0 / PI)) + 360.0) % 360.0
        return if (deg.isNaN()) null else deg.toFloat()
    }

    /**
     * Projeta `point` sobre o segmento mais próximo de `polyline` e soma toda a extensão restante até o destino final.
     */
    fun projectOntoPolylineRemainingKm(point: LatLng, polyline: List<LatLng>): Double {
        if (polyline.size < 2) return 0.0
        val cosLat = cos(toRadians(point.latitude)).coerceAtLeast(0.01)
        var bestIdx = 0
        var bestProj = polyline.first()
        var bestDistMeters = Double.MAX_VALUE

        for (i in 0 until polyline.lastIndex) {
            val segStart = polyline[i]
            val segEnd = polyline[i + 1]
            val dx = (segEnd.longitude - segStart.longitude) * cosLat
            val dy = segEnd.latitude - segStart.latitude
            val lenSq = dx * dx + dy * dy
            val proj = if (lenSq <= 1e-12) {
                segStart
            } else {
                val px = (point.longitude - segStart.longitude) * cosLat
                val py = point.latitude - segStart.latitude
                val t = ((px * dx + py * dy) / lenSq).coerceIn(0.0, 1.0)
                LatLng(
                    latitude = segStart.latitude + t * (segEnd.latitude - segStart.latitude),
                    longitude = segStart.longitude + t * (segEnd.longitude - segStart.longitude)
                )
            }
            val dMeters = exactDistanceMeters(point, proj)
            if (dMeters < bestDistMeters) {
                bestDistMeters = dMeters
                bestIdx = i
                bestProj = proj
            }
        }

        var remainingKm = (bestDistMeters / 1000.0) + rawDistanceKm(bestProj, polyline[bestIdx + 1])
        for (i in (bestIdx + 1) until polyline.lastIndex) {
            remainingKm += rawDistanceKm(polyline[i], polyline[i + 1])
        }
        return remainingKm
    }

    /**
     * Calcula a distância restante (em km) acompanhando a polilinha real quando o participante está no corredor da rota,
     * ou estimando o traçado viário (1.22x) quando fora da rota / sem polilinha.
     */
    fun computeRemainingRouteDistanceKm(
        point: LatLng,
        destination: LatLng,
        routeGeometry: List<LatLng>,
        isRealRouteGeometry: Boolean = false
    ): Double {
        if (routeGeometry.size >= 2) {
            val offMeters = distanceToPolylineMeters(point, routeGeometry)
            return if (!isRealRouteGeometry || offMeters <= 1200.0) {
                val remKm = projectOntoPolylineRemainingKm(point, routeGeometry)
                ((remKm * 10.0).roundToInt() / 10.0).coerceAtLeast(0.0)
            } else {
                (((rawDistanceKm(point, destination) * 1.22) * 10.0).roundToInt() / 10.0).coerceAtLeast(0.0)
            }
        }
        return distanceKm(point, destination)
    }

    /**
     * Estima o ETA viário restante combinando velocidade instantânea com a velocidade média base da rota OSRM
     * (evitando saltos em semáforos quando a velocidade momentânea zera ou distorções em trânsito lento).
     */
    fun estimateRoadEtaMinutes(
        remainingDistanceKm: Double,
        currentSpeedKmh: Int,
        baselineRouteDistanceKm: Double = 0.0,
        baselineRouteDurationMinutes: Int = 0
    ): Int {
        if (remainingDistanceKm <= 0.15) return 0
        val baselineSpeedKmh = if (baselineRouteDistanceKm >= 0.5 && baselineRouteDurationMinutes >= 1) {
            (baselineRouteDistanceKm / (baselineRouteDurationMinutes / 60.0)).coerceIn(20.0, 110.0)
        } else {
            60.0
        }
        val effectiveSpeed = if (currentSpeedKmh < 12) {
            baselineSpeedKmh
        } else {
            (currentSpeedKmh.coerceIn(15, 130) * 0.60) + (baselineSpeedKmh * 0.40)
        }
        return ((remainingDistanceKm / effectiveSpeed) * 60.0).roundToInt().coerceAtLeast(1)
    }

    private fun toRadians(deg: Double): Double = deg * (PI / 180.0)
}

