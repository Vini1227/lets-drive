package com.letsdrive.app.data.location

import com.letsdrive.app.BuildKonfig
import com.letsdrive.app.data.local.PlatformStorage
import com.letsdrive.app.data.remote.AppLogger
import com.letsdrive.app.model.LatLng
import io.ktor.client.*
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.TimeMark
import kotlin.time.TimeSource

data class PlaceSuggestion(
    val title: String,
    val subtitle: String,
    val fullAddress: String,
    val coordinates: LatLng,
    val mapboxId: String? = null,
    val mapboxSessionToken: String? = null
)

data class RouteMetrics(
    val distanceKm: Double,
    val durationMinutes: Int,
    val mainHighwayName: String,
    val destinationCoordinates: LatLng,
    val originCoordinates: LatLng = LatLng(-9.6498, -35.7089),
    val routeGeometry: List<LatLng> = emptyList(),
    val intermediateStopAddress: String? = null,
    val intermediateStopCoordinates: LatLng? = null,
    val isRealRoadGeometry: Boolean = false,
    val navigationSteps: List<NavigationStep> = emptyList()
)

data class SafeRoadsidePoi(
    val id: String,
    val name: String,
    val categoryLabel: String,
    val addressHint: String,
    val coordinates: LatLng,
    val priorityRank: Int
)

data class SnappedRoadPoint(
    val coordinates: LatLng,
    val roadName: String?
)

data class ParticipantRouteEtaMetric(
    val distanceKm: Double,
    val durationMinutes: Int
)

/**
 * Serviço de Geocodificação (OpenStreetMap Nominatim) e Roteamento Viário (OSRM API)
 * com catálogo rápido de destinos e fallback geodésico offline.
 */
class RouteSearchService {

    companion object {
        const val NOMINATIM_MIN_INTERVAL_MS = 1050L
        const val APP_USER_AGENT = "LetsDrive/1.0 (https://github.com/Vini1227/lets-drive)"

        private val geocodedCache = mutableMapOf<String, LatLng>()
        private val mapboxRetrieveCache = mutableMapOf<String, LatLng>()
        private val reverseCache = mutableMapOf<String, String>()
        private val searchCache = mutableMapOf<String, List<PlaceSuggestion>>()
        private val routeCache = mutableMapOf<String, RouteMetrics>()
        private val nearestCache = mutableMapOf<String, SnappedRoadPoint>()
        private val tableCache = mutableMapOf<String, List<ParticipantRouteEtaMetric>>()
        private val overpassPoiCache = mutableMapOf<String, List<SafeRoadsidePoi>>()
        private val nominatimMutex = Mutex()
        private var lastNominatimRequestMark: TimeMark? = null

        private val sharedHttpClient = HttpClient {
            install(HttpTimeout) {
                requestTimeoutMillis = 10_000L
                connectTimeoutMillis = 8_000L
                socketTimeoutMillis = 10_000L
            }
            if (!PlatformStorage.isWebBrowser()) {
                defaultRequest {
                    header(HttpHeaders.UserAgent, APP_USER_AGENT)
                    header(HttpHeaders.AcceptLanguage, "pt-BR,pt;q=0.9")
                }
            }
        }

        private val sharedTileHttpClient = HttpClient {
            install(HttpTimeout) {
                requestTimeoutMillis = 8_000L
                connectTimeoutMillis = 6_000L
                socketTimeoutMillis = 8_000L
            }
            if (!PlatformStorage.isWebBrowser()) {
                defaultRequest {
                    header(HttpHeaders.UserAgent, APP_USER_AGENT)
                }
            }
        }

        internal val httpClientInstance: HttpClient
            get() = sharedHttpClient

        internal val tileHttpClient: HttpClient
            get() = sharedTileHttpClient

        private val RAW_COORDS_REGEX = Regex("""\(?-?\d{1,3}\.\d{2,}\s*,\s*-?\d{1,3}\.\d{2,}\)?""")
        private val GPS_PREFIX_REGEX = Regex("""(?i)localiza[cç][aã]o\s+gps\b""")
        private val TRAILING_COUNTRY_REGEX = Regex(""",\s*(Brasil|Brazil)\s*$""", RegexOption.IGNORE_CASE)

        internal fun clearGeocodedCachesForTesting() {
            geocodedCache.clear()
            mapboxRetrieveCache.clear()
            searchCache.clear()
        }

        internal fun cleanTrailingCountry(raw: String): String {
            return raw.trim().replace(TRAILING_COUNTRY_REGEX, "").trim()
        }

        internal fun parseMapboxSuggestJson(
            responseText: String,
            sessionToken: String,
            fallbackProximity: LatLng = LatLng(-9.6498, -35.7089)
        ): List<PlaceSuggestion> {
            val root = runCatching { Json.parseToJsonElement(responseText).jsonObject }.getOrNull()
                ?: return emptyList()
            val suggestions = root["suggestions"]?.jsonArray ?: return emptyList()
            return suggestions.mapNotNull { elem ->
                val obj = elem.jsonObject
                val mapboxId = obj["mapbox_id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val address = obj["address"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val rawFull = obj["full_address"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val rawPlace = obj["place_formatted"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val featureType = obj["feature_type"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase()

                val cleanPlace = rawPlace?.let(::cleanTrailingCountry)
                val cleanFull = rawFull?.let(::cleanTrailingCountry)
                val title = name ?: address ?: cleanFull ?: return@mapNotNull null

                val subtitle = when {
                    featureType == "poi" && !address.isNullOrBlank() && !cleanPlace.isNullOrBlank() -> {
                        val shortCity = cleanPlace.substringBefore(",").trim()
                        if (shortCity.isNotBlank() && !address.contains(shortCity, ignoreCase = true)) {
                            "$address • $shortCity"
                        } else {
                            address
                        }
                    }
                    !cleanPlace.isNullOrBlank() -> cleanPlace.replace(", ", " • ")
                    !address.isNullOrBlank() -> address
                    else -> "Brasil"
                }

                val fullAddress = when {
                    featureType == "poi" && !address.isNullOrBlank() && !title.contains(address, ignoreCase = true) -> {
                        val cityHint = cleanPlace?.substringBefore(",")?.trim()
                        if (!cityHint.isNullOrBlank() && !address.contains(cityHint, ignoreCase = true)) {
                            "$title - $address, $cityHint"
                        } else {
                            "$title - $address"
                        }
                    }
                    !cleanFull.isNullOrBlank() -> cleanFull
                    !address.isNullOrBlank() && !title.contains(address, ignoreCase = true) -> "$title, $address"
                    !cleanPlace.isNullOrBlank() -> "$title, ${cleanPlace.substringBefore(",").trim()}"
                    else -> title
                }

                PlaceSuggestion(
                    title = title,
                    subtitle = subtitle,
                    fullAddress = fullAddress,
                    coordinates = fallbackProximity,
                    mapboxId = mapboxId,
                    mapboxSessionToken = sessionToken
                )
            }
        }

        internal fun parseMapboxRetrieveCoordinates(responseText: String): LatLng? {
            val root = runCatching { Json.parseToJsonElement(responseText).jsonObject }.getOrNull()
                ?: return null
            val firstFeature = root["features"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null

            val geomCoords = firstFeature["geometry"]?.jsonObject?.get("coordinates")?.jsonArray
            val gLon = geomCoords?.getOrNull(0)?.jsonPrimitive?.doubleOrNull
            val gLat = geomCoords?.getOrNull(1)?.jsonPrimitive?.doubleOrNull
            if (gLat != null && gLon != null) {
                return LatLng(gLat, gLon)
            }

            val propCoords = firstFeature["properties"]?.jsonObject?.get("coordinates")?.jsonObject
            val pLat = propCoords?.get("latitude")?.jsonPrimitive?.doubleOrNull
            val pLon = propCoords?.get("longitude")?.jsonPrimitive?.doubleOrNull
            if (pLat != null && pLon != null) {
                return LatLng(pLat, pLon)
            }
            return null
        }

        fun isCurrentLocationPlaceholder(text: String): Boolean {
            val norm = text.trim().lowercase()
            return norm.isEmpty() ||
                norm == "minha localização atual" ||
                norm == "minha localizacao atual" ||
                norm == "minha localização" ||
                norm == "minha localizacao" ||
                norm == "localização atual" ||
                norm == "localizacao atual" ||
                norm == "local no mapa" ||
                norm.startsWith("localização gps") ||
                norm.startsWith("localizacao gps")
        }

        fun sanitizeUserFacingAddress(
            raw: String,
            fallback: String = "Trecho da rota"
        ): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return fallback
            val stripped = trimmed
                .replace(GPS_PREFIX_REGEX, "")
                .replace(RAW_COORDS_REGEX, "")
                .replace(Regex("""\s*[•|-]\s*$"""), "")
                .replace(Regex("""^\s*[•|-]\s*"""), "")
                .replace(Regex("""\(\s*\)"""), "")
                .replace(Regex("""\s{2,}"""), " ")
                .trim(' ', ',', '-', '•')
            return stripped.ifBlank { fallback }
        }

        fun sanitizeMeetingPointTitle(
            raw: String,
            fallback: String = "Ponto de Reencontro"
        ): String {
            val cleaned = raw.trim()
                .replace("Ponto de Convergência Confirmado", "Ponto de Reencontro", ignoreCase = true)
                .replace("Ponto de Convergência da Rota", "Parada sugerida na rota", ignoreCase = true)
                .replace("Ponto de Convergência", "Ponto de Reencontro", ignoreCase = true)
                .replace(RAW_COORDS_REGEX, "")
                .replace(Regex("""\s{2,}"""), " ")
                .trim(' ', '-', '•')
            return cleaned.ifBlank { fallback }
        }
    }

    private val httpClient get() = sharedHttpClient
    private val json = Json { ignoreUnknownKeys = true }
    private var activeMapboxSessionToken: String = generateSessionToken()

    private fun mapboxToken(): String = BuildKonfig.MAPBOX_ACCESS_TOKEN.trim()

    private fun generateSessionToken(): String {
        val hex = "0123456789abcdef"
        fun randHex(count: Int): String = buildString(count) {
            repeat(count) { append(hex[Random.nextInt(16)]) }
        }
        val variant = hex[8 + Random.nextInt(4)]
        return "${randHex(8)}-${randHex(4)}-4${randHex(3)}-$variant${randHex(3)}-${randHex(12)}"
    }

    private suspend fun searchViaMapboxSearchBox(
        query: String,
        limit: Int,
        proximity: LatLng? = null
    ): List<PlaceSuggestion> {
        val token = mapboxToken()
        if (token.isBlank()) return emptyList()
        val sessionToken = activeMapboxSessionToken
        return runCatching {
            val responseText = httpClient.get("https://api.mapbox.com/search/searchbox/v1/suggest") {
                parameter("q", query)
                parameter("access_token", token)
                parameter("session_token", sessionToken)
                parameter("language", "pt")
                parameter("country", "BR")
                parameter("limit", limit.toString())
                parameter("types", "poi,address,street,neighborhood,place")
                if (proximity != null) {
                    parameter("proximity", "${proximity.longitude},${proximity.latitude}")
                }
            }.bodyAsText()
            parseMapboxSuggestJson(
                responseText = responseText,
                sessionToken = sessionToken,
                fallbackProximity = proximity ?: LatLng(-9.6498, -35.7089)
            )
        }.onFailure {
            AppLogger.warn("RouteSearchService", "Mapbox SearchBox suggest falhou para '$query'", it)
        }.getOrDefault(emptyList())
    }

    /**
     * Recupera a coordenada exata de uma sugestão do Mapbox Search Box via `/retrieve`
     * e rotaciona o session_token para encerrar a sessão corretamente.
     */
    suspend fun resolveSuggestionCoordinates(
        suggestion: PlaceSuggestion,
        proximity: LatLng? = null
    ): LatLng {
        val mapboxId = suggestion.mapboxId
        if (mapboxId.isNullOrBlank()) {
            registerKnownPlace(suggestion.fullAddress, suggestion.coordinates)
            return suggestion.coordinates
        }
        mapboxRetrieveCache[mapboxId]?.let { cached ->
            cachePlace(suggestion.fullAddress, cached)
            return cached
        }

        val token = mapboxToken()
        val sessionToken = suggestion.mapboxSessionToken ?: activeMapboxSessionToken
        val retrieved = if (token.isNotBlank()) {
            runCatching {
                val responseText = httpClient.get("https://api.mapbox.com/search/searchbox/v1/retrieve/$mapboxId") {
                    parameter("access_token", token)
                    parameter("session_token", sessionToken)
                }.bodyAsText()
                parseMapboxRetrieveCoordinates(responseText)
            }.onFailure {
                AppLogger.warn("RouteSearchService", "Mapbox SearchBox retrieve falhou para '$mapboxId'", it)
            }.getOrNull()
        } else {
            null
        }
        activeMapboxSessionToken = generateSessionToken()

        if (retrieved != null) {
            mapboxRetrieveCache[mapboxId] = retrieved
            cachePlace(suggestion.fullAddress, retrieved)
            return retrieved
        }

        val fallbackResolved = tryResolveCoordinatesAsync(suggestion.fullAddress, proximity = proximity)
        if (fallbackResolved != null) {
            cachePlace(suggestion.fullAddress, fallbackResolved)
            return fallbackResolved
        }
        return suggestion.coordinates
    }

    private suspend fun forwardGeocodeViaMapbox(
        query: String,
        proximity: LatLng? = null
    ): LatLng? {
        val token = mapboxToken()
        if (token.isBlank()) return null
        return runCatching {
            val responseText = httpClient.get("https://api.mapbox.com/search/searchbox/v1/forward") {
                parameter("q", query)
                parameter("access_token", token)
                parameter("language", "pt")
                parameter("country", "BR")
                parameter("limit", "1")
                if (proximity != null) {
                    parameter("proximity", "${proximity.longitude},${proximity.latitude}")
                }
            }.bodyAsText()
            parseMapboxRetrieveCoordinates(responseText)
        }.onFailure {
            AppLogger.warn("RouteSearchService", "Mapbox SearchBox forward falhou para '$query'", it)
        }.getOrNull()
    }

    private suspend fun reverseGeocodeViaMapbox(coords: LatLng): String? {
        val token = mapboxToken()
        if (token.isBlank()) return null
        return runCatching {
            val responseText = httpClient.get("https://api.mapbox.com/search/geocode/v6/reverse") {
                parameter("longitude", coords.longitude.toString())
                parameter("latitude", coords.latitude.toString())
                parameter("language", "pt")
                parameter("limit", "1")
                parameter("access_token", token)
            }.bodyAsText()
            val firstProps = json.parseToJsonElement(responseText).jsonObject["features"]
                ?.jsonArray?.firstOrNull()?.jsonObject?.get("properties")?.jsonObject
                ?: return@runCatching null
            val name = firstProps["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            val placeName = firstProps["context"]?.jsonObject?.get("place")?.jsonObject
                ?.get("name")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            val full = firstProps["full_address"]?.jsonPrimitive?.contentOrNull
                ?.let(::cleanTrailingCountry)?.takeIf { it.isNotBlank() }
            when {
                name != null && placeName != null && !name.contains(placeName, ignoreCase = true) -> "$name, $placeName"
                name != null -> name
                else -> full
            }
        }.onFailure {
            AppLogger.warn("RouteSearchService", "Mapbox reverseGeocode falhou", it)
        }.getOrNull()
    }

    fun isCurrentLocationPlaceholder(text: String): Boolean =
        Companion.isCurrentLocationPlaceholder(text)

    private suspend fun throttledNominatimGet(
        url: String,
        block: HttpRequestBuilder.() -> Unit
    ): String = nominatimMutex.withLock {
        val elapsedMs = lastNominatimRequestMark?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
        if (elapsedMs < NOMINATIM_MIN_INTERVAL_MS) {
            delay(NOMINATIM_MIN_INTERVAL_MS - elapsedMs)
        }
        lastNominatimRequestMark = TimeSource.Monotonic.markNow()
        httpClient.get(url, block).bodyAsText()
    }

    private val presetPlaces = listOf(
        PlaceSuggestion(
            title = "Praia da Palma, Alagoas",
            subtitle = "Litoral Norte • AL-101 Norte",
            fullAddress = "Praia da Palma, Alagoas",
            coordinates = LatLng(-9.5120, -35.6810)
        ),
        PlaceSuggestion(
            title = "Praia do Francês, AL",
            subtitle = "Marechal Deodoro • AL-101 Sul",
            fullAddress = "Praia do Francês, AL",
            coordinates = LatLng(-9.7708, -35.8406)
        ),
        PlaceSuggestion(
            title = "Barra de São Miguel, AL",
            subtitle = "Litoral Sul • AL-101 Sul",
            fullAddress = "Barra de São Miguel, AL",
            coordinates = LatLng(-9.8402, -35.9080)
        ),
        PlaceSuggestion(
            title = "Maragogi, Alagoas",
            subtitle = "Costa dos Corais • AL-101 Norte",
            fullAddress = "Maragogi, Alagoas",
            coordinates = LatLng(-9.0122, -35.2225)
        ),
        PlaceSuggestion(
            title = "Pajuçara, Maceió",
            subtitle = "Orla Marítima • Maceió - AL",
            fullAddress = "Pajuçara, Maceió",
            coordinates = LatLng(-9.6691, -35.7145)
        ),
        PlaceSuggestion(
            title = "Aeroporto Zumbi dos Palmares",
            subtitle = "Rio Largo • BR-104",
            fullAddress = "Aeroporto Zumbi dos Palmares",
            coordinates = LatLng(-9.5108, -35.7917)
        )
    )

    /**
     * Registra um endereço escolhido pelo usuário com sua coordenada exata para cálculo instantâneo da rota.
     */
    fun registerKnownPlace(address: String, coords: LatLng) {
        val clean = address.trim()
        if (clean.isBlank()) return
        cachePlace(clean, coords)
        val shortName = clean.substringBefore(",").trim()
        if (shortName.length >= 6) {
            cachePlace(shortName, coords)
        }
    }

    private suspend fun searchViaPhoton(
        query: String,
        limit: Int,
        proximity: LatLng? = null
    ): List<PlaceSuggestion> {
        return runCatching {
            val responseText = httpClient.get("https://photon.komoot.io/api/") {
                parameter("q", query)
                parameter("limit", limit.toString())
                if (proximity != null) {
                    parameter("lat", proximity.latitude.toString())
                    parameter("lon", proximity.longitude.toString())
                }
            }.bodyAsText()

            val features = json.parseToJsonElement(responseText).jsonObject["features"]?.jsonArray
                ?: return@runCatching emptyList()

            val parsed = features.mapNotNull { feat ->
                val obj = feat.jsonObject
                val props = obj["properties"]?.jsonObject ?: return@mapNotNull null
                val coordsArr = obj["geometry"]?.jsonObject?.get("coordinates")?.jsonArray
                val lon = coordsArr?.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                val lat = coordsArr.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null

                val name = props["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val street = props["street"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val houseNumber = props["housenumber"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val district = props["district"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    ?: props["locality"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val city = props["city"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    ?: props["county"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val state = props["state"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val country = props["country"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val countryCode = props["countrycode"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase()

                val title = when {
                    name != null -> name
                    street != null && houseNumber != null -> "$street, $houseNumber"
                    street != null -> street
                    district != null -> district
                    city != null -> city
                    else -> return@mapNotNull null
                }

                val subtitleParts = buildList {
                    if (street != null && street != title && !title.contains(street, ignoreCase = true)) {
                        add(if (houseNumber != null) "$street, $houseNumber" else street)
                    }
                    if (district != null && district != title) add(district)
                    if (city != null && city != title) add(city)
                    if (state != null && state != title) add(state)
                }.distinct()

                val subtitle = subtitleParts.joinToString(" • ").ifBlank { country ?: "Brasil" }
                val fullAddress = if (city != null && !title.contains(city, ignoreCase = true)) {
                    "$title, $city"
                } else {
                    title
                }
                val coords = LatLng(lat, lon)
                cachePlace(title, coords)
                cachePlace(fullAddress, coords)
                Triple(
                    countryCode == "BR",
                    PlaceSuggestion(
                        title = title,
                        subtitle = subtitle,
                        fullAddress = fullAddress,
                        coordinates = coords
                    ),
                    coords
                )
            }

            val brazilOnly = parsed.filter { it.first }.map { it.second }
            if (brazilOnly.isNotEmpty()) brazilOnly else parsed.map { it.second }
        }.onFailure {
            AppLogger.warn("RouteSearchService", "Photon searchPlaces falhou para '$query'", it)
        }.getOrDefault(emptyList())
    }

    /**
     * Busca sugestões de lugares combinando catálogo instantâneo + Photon (rápido) + fallback Nominatim.
     */
    suspend fun searchPlaces(query: String, proximity: LatLng? = null): List<PlaceSuggestion> {
        val clean = query.trim()
        val localMatches = if (clean.isEmpty()) {
            presetPlaces.take(4)
        } else {
            presetPlaces.filter {
                it.title.contains(clean, ignoreCase = true) ||
                    it.subtitle.contains(clean, ignoreCase = true)
            }
        }

        if (clean.length < 2) {
            return if (clean.isEmpty()) presetPlaces.take(4) else localMatches
        }

        val cacheKey = "${clean.lowercase()}|${proximity?.let { "${(it.latitude * 100).roundToInt()},${(it.longitude * 100).roundToInt()}" } ?: "any"}"
        searchCache[cacheKey]?.let { cached ->
            return (localMatches + cached).distinctBy { it.fullAddress.lowercase() }.take(6)
        }

        val mapboxMatches = searchViaMapboxSearchBox(query = clean, limit = 6, proximity = proximity)
        val remoteMatches = if (mapboxMatches.isNotEmpty()) {
            mapboxMatches
        } else {
            val photonMatches = searchViaPhoton(query = clean, limit = 6, proximity = proximity)
            if (photonMatches.isNotEmpty() || clean.length < 3) {
                photonMatches
            } else {
                runCatching {
                    val responseText = throttledNominatimGet("https://nominatim.openstreetmap.org/search") {
                        parameter("q", clean)
                        parameter("countrycodes", "br")
                        parameter("addressdetails", "1")
                        parameter("format", "json")
                        parameter("limit", "5")
                    }

                    val array = json.parseToJsonElement(responseText).jsonArray
                    array.mapNotNull { elem ->
                        val obj = elem.jsonObject
                        val displayName = obj["display_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val lat = obj["lat"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                        val lon = obj["lon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                        val addr = obj["address"]?.jsonObject
                        val road = addr?.get("road")?.jsonPrimitive?.contentOrNull
                            ?: addr?.get("neighbourhood")?.jsonPrimitive?.contentOrNull
                            ?: addr?.get("suburb")?.jsonPrimitive?.contentOrNull
                        val suburb = addr?.get("suburb")?.jsonPrimitive?.contentOrNull
                            ?: addr?.get("neighbourhood")?.jsonPrimitive?.contentOrNull
                        val city = addr?.get("city")?.jsonPrimitive?.contentOrNull
                            ?: addr?.get("town")?.jsonPrimitive?.contentOrNull
                            ?: addr?.get("municipality")?.jsonPrimitive?.contentOrNull
                        val state = addr?.get("state")?.jsonPrimitive?.contentOrNull

                        val parts = displayName.split(",").map { it.trim() }
                        val title = parts.firstOrNull()?.takeIf { it.isNotBlank() } ?: road ?: return@mapNotNull null
                        val subtitle = listOfNotNull(
                            suburb?.takeIf { it != title },
                            city?.takeIf { it != title },
                            state
                        ).distinct().joinToString(" • ").ifBlank {
                            parts.drop(1).take(3).joinToString(" • ").ifBlank { "Brasil" }
                        }
                        val fullAddress = if (city != null && !title.contains(city, ignoreCase = true)) {
                            "$title, $city"
                        } else {
                            parts.take(2).joinToString(", ")
                        }
                        val coords = LatLng(lat, lon)
                        cachePlace(title, coords)
                        cachePlace(fullAddress, coords)
                        cachePlace(displayName, coords)
                        PlaceSuggestion(
                            title = title,
                            subtitle = subtitle,
                            fullAddress = fullAddress,
                            coordinates = coords
                        )
                    }
                }.onFailure {
                    AppLogger.warn("RouteSearchService", "Nominatim searchPlaces falhou para '$clean'", it)
                }.getOrDefault(emptyList())
            }
        }

        if (remoteMatches.isNotEmpty() && remoteMatches.all { it.mapboxId == null }) {
            searchCache[cacheKey] = remoteMatches
        }

        return (remoteMatches + localMatches).distinctBy { it.fullAddress.lowercase() }.take(6)
    }

    private fun cachePlace(address: String, coords: LatLng) {
        val normalized = address.trim().lowercase()
        if (normalized.length < 4) return
        geocodedCache[normalized] = coords
    }

    /**
     * Resolve coordenadas de forma assíncrona consultando o catálogo local, cache, Photon
     * e, como fallback, a API Nominatim OpenStreetMap; retorna null se nenhum endereço for encontrado.
     */
    suspend fun tryResolveCoordinatesAsync(address: String, proximity: LatLng? = null): LatLng? {
        val clean = address.trim()
        if (clean.isEmpty()) return null

        resolveFromLocalOrCache(clean)?.let { return it }

        if (clean.length >= 2) {
            forwardGeocodeViaMapbox(query = clean, proximity = proximity)?.let { mapboxCoords ->
                cachePlace(clean, mapboxCoords)
                return mapboxCoords
            }
            val photonMatch = searchViaPhoton(query = clean, limit = 1, proximity = proximity).firstOrNull()
            if (photonMatch != null) {
                cachePlace(clean, photonMatch.coordinates)
                return photonMatch.coordinates
            }
        }

        if (clean.length >= 3) {
            val remote = runCatching {
                val responseText = throttledNominatimGet("https://nominatim.openstreetmap.org/search") {
                    parameter("q", clean)
                    parameter("countrycodes", "br")
                    parameter("format", "json")
                    parameter("limit", "1")
                }
                val first = json.parseToJsonElement(responseText).jsonArray.firstOrNull()?.jsonObject
                val lat = first?.get("lat")?.jsonPrimitive?.doubleOrNull
                val lon = first?.get("lon")?.jsonPrimitive?.doubleOrNull
                if (lat != null && lon != null) {
                    val coords = LatLng(lat, lon)
                    cachePlace(clean, coords)
                    first["display_name"]?.jsonPrimitive?.contentOrNull?.let { full ->
                        cachePlace(full, coords)
                        val shortTitle = full.split(",").take(2).joinToString(",").trim()
                        cachePlace(shortTitle, coords)
                    }
                    coords
                } else null
            }.onFailure {
                AppLogger.warn("RouteSearchService", "Nominatim tryResolveCoordinatesAsync falhou para '$clean'", it)
            }.getOrNull()

            if (remote != null) return remote
        }

        return null
    }

    /**
     * Resolve coordenadas de forma assíncrona consultando o catálogo local, cache, Photon
     * e, como fallback, a API Nominatim OpenStreetMap.
     */
    suspend fun resolveCoordinatesAsync(address: String, default: LatLng): LatLng {
        return tryResolveCoordinatesAsync(address, proximity = default) ?: default
    }

    /**
     * Geocodificação reversa: converte coordenadas GPS (LatLng) em endereço legível via Nominatim.
     */
    suspend fun reverseGeocode(coords: LatLng): String {
        val cacheKey = "${(coords.latitude * 10000).roundToInt()},${(coords.longitude * 10000).roundToInt()}"
        reverseCache[cacheKey]?.let { cached ->
            cachePlace(cached, coords)
            return cached
        }

        val resolved = reverseGeocodeViaMapbox(coords) ?: runCatching {
            val body = throttledNominatimGet("https://nominatim.openstreetmap.org/reverse") {
                parameter("lat", coords.latitude.toString())
                parameter("lon", coords.longitude.toString())
                parameter("format", "json")
                parameter("zoom", "18")
                parameter("addressdetails", "1")
            }
            val obj = json.parseToJsonElement(body).jsonObject
            val addr = obj["address"]?.jsonObject
            val road = addr?.get("road")?.jsonPrimitive?.contentOrNull
                ?: addr?.get("pedestrian")?.jsonPrimitive?.contentOrNull
                ?: addr?.get("suburb")?.jsonPrimitive?.contentOrNull
                ?: addr?.get("neighbourhood")?.jsonPrimitive?.contentOrNull
            val houseNumber = addr?.get("house_number")?.jsonPrimitive?.contentOrNull
            val city = addr?.get("city")?.jsonPrimitive?.contentOrNull
                ?: addr?.get("town")?.jsonPrimitive?.contentOrNull
                ?: addr?.get("municipality")?.jsonPrimitive?.contentOrNull

            when {
                road != null && houseNumber != null -> "$road, $houseNumber"
                road != null && city != null -> "$road, $city"
                road != null -> road
                else -> obj["display_name"]?.jsonPrimitive?.contentOrNull
                    ?.split(",")?.take(2)?.joinToString(",")?.trim()
            }?.takeIf { it.isNotBlank() }
        }.onFailure {
            AppLogger.warn("RouteSearchService", "Nominatim reverseGeocode falhou", it)
        }.getOrNull()

        val finalAddress = resolved ?: run {
            val nearestPreset = presetPlaces.minByOrNull { GeoSpatialCalculator.distanceKm(coords, it.coordinates) }
            val nearestDist = nearestPreset?.let { GeoSpatialCalculator.distanceKm(coords, it.coordinates) } ?: Double.MAX_VALUE
            when {
                nearestPreset != null && nearestDist <= 2.5 -> nearestPreset.title
                nearestPreset != null && nearestDist <= 6.0 -> "Próximo a ${nearestPreset.title}"
                else -> "Minha localização atual"
            }
        }

        reverseCache[cacheKey] = finalAddress
        if (finalAddress != "Minha localização atual") {
            cachePlace(finalAddress, coords)
        }
        return finalAddress
    }

    /**
     * Resolve coordenadas de um endereço digitado (inclui parada opcional) e calcula a rota real via OSRM.
     */
    suspend fun calculateRoute(
        originText: String,
        destinationText: String,
        extraStopText: String? = null,
        fallbackOriginCoords: LatLng = LatLng(-9.6498, -35.7089)
    ): RouteMetrics {
        val originCoords = if (isCurrentLocationPlaceholder(originText)) {
            fallbackOriginCoords
        } else {
            resolveCoordinatesAsync(originText, default = fallbackOriginCoords)
        }
        val destCoords = resolveCoordinatesAsync(destinationText, default = originCoords)
        val cleanStop = extraStopText?.trim()?.takeIf { it.isNotBlank() }
        val stopCoords = cleanStop?.let { stopQuery ->
            val midFallback = LatLng(
                latitude = (originCoords.latitude + destCoords.latitude) / 2.0,
                longitude = (originCoords.longitude + destCoords.longitude) / 2.0
            )
            resolveCoordinatesAsync(stopQuery, default = midFallback)
        }
        return calculateRouteByCoordinates(
            originCoords = originCoords,
            destCoords = destCoords,
            stopCoords = stopCoords,
            stopAddress = cleanStop
        )
    }

    /**
     * Calcula rota real de condução entre duas (ou três, com parada) coordenadas via API OSRM.
     */
    suspend fun calculateRouteByCoordinates(
        originCoords: LatLng,
        destCoords: LatLng,
        stopCoords: LatLng? = null,
        stopAddress: String? = null
    ): RouteMetrics {
        val routeCacheKey = buildString {
            append("${(originCoords.latitude * 10000).roundToInt()}:${(originCoords.longitude * 10000).roundToInt()}")
            append("|")
            if (stopCoords != null) {
                append("${(stopCoords.latitude * 10000).roundToInt()}:${(stopCoords.longitude * 10000).roundToInt()}")
            }
            append("|")
            append("${(destCoords.latitude * 10000).roundToInt()}:${(destCoords.longitude * 10000).roundToInt()}")
        }
        routeCache[routeCacheKey]?.let { cached ->
            return cached.copy(intermediateStopAddress = stopAddress)
        }

        val waypoints = buildString {
            append("${originCoords.longitude},${originCoords.latitude}")
            if (stopCoords != null) {
                append(";${stopCoords.longitude},${stopCoords.latitude}")
            }
            append(";${destCoords.longitude},${destCoords.latitude}")
        }

        val osrmResult = runCatching {
            val url = "https://router.project-osrm.org/route/v1/driving/$waypoints?overview=full&geometries=geojson&steps=true"
            val body = httpClient.get(url).bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            val firstRoute = root["routes"]?.jsonArray?.firstOrNull()?.jsonObject
            val distMeters = firstRoute?.get("distance")?.jsonPrimitive?.doubleOrNull
            val durationSeconds = firstRoute?.get("duration")?.jsonPrimitive?.doubleOrNull

            val geometry = firstRoute?.get("geometry")
                ?.jsonObject
                ?.get("coordinates")
                ?.jsonArray
                ?.mapNotNull { elem ->
                    val arr = elem.jsonArray
                    val lon = arr.getOrNull(0)?.jsonPrimitive?.doubleOrNull
                    val lat = arr.getOrNull(1)?.jsonPrimitive?.doubleOrNull
                    if (lat != null && lon != null) LatLng(lat, lon) else null
                }
                .orEmpty()

            val legsArray = firstRoute?.get("legs")?.jsonArray
            val legSummary = legsArray
                ?.mapNotNull { leg ->
                    leg.jsonObject["summary"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                }
                ?.joinToString(" -> ")
                ?.takeIf { it.isNotBlank() }

            val resolvedGeometry = geometry.ifEmpty { buildFallbackRouteGeometry(originCoords, destCoords, stopCoords) }
            val parsedSteps = InAppNavigationEngine.parseOsrmSteps(legsArray, "Destino")
                .ifEmpty { InAppNavigationEngine.buildFallbackSteps(resolvedGeometry, "Destino") }

            if (distMeters != null && durationSeconds != null) {
                val distKm = ((distMeters / 1000.0) * 10.0).roundToInt() / 10.0
                val durMin = (durationSeconds / 60.0).roundToInt().coerceAtLeast(1)
                RouteMetrics(
                    distanceKm = distKm,
                    durationMinutes = durMin,
                    mainHighwayName = legSummary ?: "Rota sugerida",
                    destinationCoordinates = destCoords,
                    originCoordinates = originCoords,
                    routeGeometry = resolvedGeometry,
                    intermediateStopAddress = stopAddress,
                    intermediateStopCoordinates = stopCoords,
                    isRealRoadGeometry = geometry.isNotEmpty(),
                    navigationSteps = parsedSteps
                )
            } else null
        }.onFailure {
            AppLogger.warn("RouteSearchService", "OSRM calculateRouteByCoordinates falhou", it)
        }.getOrNull()

        if (osrmResult != null) {
            routeCache[routeCacheKey] = osrmResult
            return osrmResult
        }

        // Fallback geodésico (Haversine * fator viário 1.22x + curva suavizada)
        val directKm = if (stopCoords != null) {
            GeoSpatialCalculator.distanceKm(originCoords, stopCoords) +
                GeoSpatialCalculator.distanceKm(stopCoords, destCoords)
        } else {
            GeoSpatialCalculator.distanceKm(originCoords, destCoords)
        }
        val roadKm = ((directKm * 1.22) * 10.0).roundToInt() / 10.0
        val etaMin = GeoSpatialCalculator.estimateEtaMinutes(roadKm, speedKmh = 75)
        val fallbackGeom = buildFallbackRouteGeometry(originCoords, destCoords, stopCoords)
        return RouteMetrics(
            distanceKm = roadKm.coerceAtLeast(1.5),
            durationMinutes = etaMin.coerceAtLeast(3),
            mainHighwayName = if (stopCoords != null) "Rota com parada intermediária" else "Trajeto principal",
            destinationCoordinates = destCoords,
            originCoordinates = originCoords,
            routeGeometry = fallbackGeom,
            intermediateStopAddress = stopAddress,
            intermediateStopCoordinates = stopCoords,
            navigationSteps = InAppNavigationEngine.buildFallbackSteps(fallbackGeom, "Destino")
        )
    }

    /**
     * Gera uma polilinha suavizada entre origem, parada opcional e destino como fallback offline.
     */
    fun buildFallbackRouteGeometry(
        origin: LatLng,
        dest: LatLng,
        stop: LatLng? = null,
        segments: Int = 16
    ): List<LatLng> {
        if (stop == null) return interpolateLeg(origin, dest, segments)
        val half = (segments / 2).coerceAtLeast(4)
        val firstLeg = interpolateLeg(origin, stop, half)
        val secondLeg = interpolateLeg(stop, dest, half).drop(1)
        return firstLeg + secondLeg
    }

    private fun interpolateLeg(start: LatLng, end: LatLng, segments: Int): List<LatLng> {
        val dLat = end.latitude - start.latitude
        val dLon = end.longitude - start.longitude
        return (0..segments).map { step ->
            val t = step.toDouble() / segments.toDouble()
            val bend = sin(t * PI) * 0.08
            LatLng(
                latitude = start.latitude + dLat * t - dLon * bend * 0.35,
                longitude = start.longitude + dLon * t + dLat * bend * 0.35
            )
        }
    }

    private fun resolveFromLocalOrCache(address: String): LatLng? {
        val clean = address.trim()
        if (clean.isEmpty()) return null
        val normalized = clean.lowercase()
        geocodedCache[normalized]?.let { return it }
        return presetPlaces.firstOrNull {
            it.fullAddress.equals(clean, ignoreCase = true) ||
                it.title.equals(clean, ignoreCase = true)
        }?.coordinates
    }

    /**
     * Ajusta uma coordenada candidata à via navegável mais próxima via OSRM `/nearest/v1/driving`.
     */
    suspend fun snapToNearestRoad(point: LatLng): SnappedRoadPoint {
        val cacheKey = "${(point.latitude * 10000).roundToInt()},${(point.longitude * 10000).roundToInt()}"
        nearestCache[cacheKey]?.let { return it }

        val snapped = runCatching {
            val url = "https://router.project-osrm.org/nearest/v1/driving/${point.longitude},${point.latitude}?number=1"
            val body = httpClient.get(url).bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            val waypoint = root["waypoints"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@runCatching null
            val location = waypoint["location"]?.jsonArray
            val lon = location?.getOrNull(0)?.jsonPrimitive?.doubleOrNull
            val lat = location?.getOrNull(1)?.jsonPrimitive?.doubleOrNull
            val roadName = waypoint["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            if (lat != null && lon != null) {
                SnappedRoadPoint(
                    coordinates = LatLng(lat, lon),
                    roadName = roadName
                )
            } else {
                null
            }
        }.onFailure {
            AppLogger.warn("RouteSearchService", "OSRM snapToNearestRoad falhou", it)
        }.getOrNull() ?: SnappedRoadPoint(coordinates = point, roadName = null)

        if (snapped.roadName != null || snapped.coordinates != point) {
            nearestCache[cacheKey] = snapped
        }
        return snapped
    }

    /**
     * Calcula distância (km) e tempo estimado (min) reais para múltiplos participantes até o ponto de encontro
     * em uma única chamada OSRM `/table/v1/driving`.
     */
    suspend fun calculateTableEtasToTarget(
        sources: List<LatLng>,
        target: LatLng
    ): List<ParticipantRouteEtaMetric>? {
        if (sources.isEmpty()) return emptyList()

        val cacheKey = buildString {
            sources.forEach { s ->
                append("${(s.latitude * 1000).roundToInt()},${(s.longitude * 1000).roundToInt()};")
            }
            append("->${(target.latitude * 1000).roundToInt()},${(target.longitude * 1000).roundToInt()}")
        }
        tableCache[cacheKey]?.let { return it }

        val result = runCatching {
            val coordList = (sources + target).joinToString(";") { "${it.longitude},${it.latitude}" }
            val sourceIndices = sources.indices.joinToString(";")
            val destIndex = sources.size
            val url = "https://router.project-osrm.org/table/v1/driving/$coordList" +
                "?sources=$sourceIndices&destinations=$destIndex&annotations=duration,distance"
            val body = httpClient.get(url).bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            val durations = root["durations"]?.jsonArray ?: return@runCatching null
            val distances = root["distances"]?.jsonArray ?: return@runCatching null

            sources.indices.map { idx ->
                val rawSec = durations.getOrNull(idx)?.jsonArray?.firstOrNull()?.jsonPrimitive?.doubleOrNull
                val rawMeters = distances.getOrNull(idx)?.jsonArray?.firstOrNull()?.jsonPrimitive?.doubleOrNull
                val srcPt = sources[idx]
                val distKm = if (rawMeters != null) {
                    ((rawMeters / 1000.0) * 10.0).roundToInt() / 10.0
                } else {
                    GeoSpatialCalculator.distanceKm(srcPt, target)
                }
                val durationMin = if (rawSec != null) {
                    if (distKm <= 0.15) 0 else (rawSec / 60.0).roundToInt().coerceAtLeast(1)
                } else {
                    GeoSpatialCalculator.estimateEtaMinutes(distKm, speedKmh = 60)
                }
                ParticipantRouteEtaMetric(
                    distanceKm = distKm,
                    durationMinutes = durationMin
                )
            }
        }.onFailure {
            AppLogger.warn("RouteSearchService", "OSRM calculateTableEtasToTarget falhou", it)
        }.getOrNull()

        if (result != null) {
            tableCache[cacheKey] = result
        }
        return result
    }

    /**
     * Consulta locais seguros reais à beira da rota (postos, áreas de descanso, eletropostos e restaurantes)
     * usando a Overpass API do OpenStreetMap ao redor dos pontos âncora informados.
     */
    suspend fun searchSafeMeetingPoisAlongRoute(
        anchorPoints: List<LatLng>,
        radiusMeters: Int = 1800
    ): List<SafeRoadsidePoi> {
        val anchors = anchorPoints.take(3)
        if (anchors.isEmpty()) return emptyList()

        val cacheKey = anchors.joinToString("|") { pt ->
            "${(pt.latitude * 1000).roundToInt()},${(pt.longitude * 1000).roundToInt()}"
        } + "|r=$radiusMeters"
        overpassPoiCache[cacheKey]?.let { return it }

        val queryBody = buildString {
            append("[out:json][timeout:6];(")
            anchors.forEach { pt ->
                append("nwr[\"amenity\"=\"fuel\"](around:$radiusMeters,${pt.latitude},${pt.longitude});")
                append("nwr[\"highway\"~\"^(services|rest_area)$\"](around:$radiusMeters,${pt.latitude},${pt.longitude});")
                append("nwr[\"amenity\"~\"^(charging_station|restaurant|fast_food|cafe)$\"][\"name\"](around:800,${pt.latitude},${pt.longitude});")
            }
            append(");out center 25;")
        }

        val endpoints = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter"
        )

        var parsedPois: List<SafeRoadsidePoi>? = null
        for (endpoint in endpoints) {
            val attempt = runCatching {
                val body = httpClient.get(endpoint) {
                    parameter("data", queryBody)
                }.bodyAsText()
                val elements = json.parseToJsonElement(body).jsonObject["elements"]?.jsonArray
                    ?: return@runCatching emptyList()

                elements.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val tags = obj["tags"]?.jsonObject ?: return@mapNotNull null
                    val centerObj = obj["center"]?.jsonObject
                    val lat = obj["lat"]?.jsonPrimitive?.doubleOrNull
                        ?: centerObj?.get("lat")?.jsonPrimitive?.doubleOrNull
                        ?: return@mapNotNull null
                    val lon = obj["lon"]?.jsonPrimitive?.doubleOrNull
                        ?: centerObj?.get("lon")?.jsonPrimitive?.doubleOrNull
                        ?: return@mapNotNull null

                    val amenity = tags["amenity"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val highway = tags["highway"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val rawName = tags["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    val brand = tags["brand"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }

                    val categoryLabel = when {
                        highway == "services" || highway == "rest_area" -> "Área de Serviço"
                        amenity == "fuel" -> "Posto de Combustível"
                        amenity == "charging_station" -> "Eletroposto"
                        else -> "Parada / Alimentação"
                    }

                    val priorityRank = when {
                        highway == "services" || highway == "rest_area" -> 0
                        amenity == "fuel" && (rawName != null || brand != null) -> 0
                        amenity == "charging_station" || amenity in listOf("restaurant", "fast_food", "cafe") -> 1
                        amenity == "fuel" -> 2
                        else -> 2
                    }

                    val displayName = when {
                        amenity == "fuel" -> {
                            val base = rawName ?: brand
                            when {
                                base == null -> "Posto de Combustível"
                                base.startsWith("Posto", ignoreCase = true) -> base
                                else -> "Posto $base"
                            }
                        }
                        highway == "services" || highway == "rest_area" -> rawName ?: "Área de Descanso na Rodovia"
                        rawName != null -> rawName
                        brand != null -> brand
                        else -> return@mapNotNull null
                    }

                    val street = tags["addr:street"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    val suburb = tags["addr:suburb"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    val city = tags["addr:city"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    val refRoad = tags["ref"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    val addressHint = listOfNotNull(street ?: refRoad, suburb, city).distinct().joinToString(" • ")

                    val elemType = obj["type"]?.jsonPrimitive?.contentOrNull ?: "n"
                    val elemId = obj["id"]?.jsonPrimitive?.contentOrNull ?: "${lat}_${lon}"
                    SafeRoadsidePoi(
                        id = "osm-$elemType-$elemId",
                        name = displayName,
                        categoryLabel = categoryLabel,
                        addressHint = addressHint,
                        coordinates = LatLng(lat, lon),
                        priorityRank = priorityRank
                    )
                }
            }.onFailure {
                AppLogger.warn("RouteSearchService", "Overpass POIs falhou em $endpoint", it)
            }.getOrNull()

            if (attempt != null) {
                parsedPois = attempt
                break
            }
        }

        val finalPois = parsedPois.orEmpty()
        if (finalPois.isNotEmpty()) {
            overpassPoiCache[cacheKey] = finalPois
        }
        return finalPois
    }

    /**
     * Calcula a polilinha viária OSRM do veículo separado até o ponto de convergência ou destino.
     */
    suspend fun calculateDeviationPolyline(from: LatLng, to: LatLng): List<LatLng> {
        return calculateRouteByCoordinates(
            originCoords = from,
            destCoords = to
        ).routeGeometry
    }

    fun isAddressCachedOrPreset(address: String): Boolean {
        return address.trim().isNotBlank() && resolveFromLocalOrCache(address) != null
    }

    fun resolveCoordinates(address: String, default: LatLng): LatLng {
        return resolveFromLocalOrCache(address) ?: default
    }

    internal fun resolveCachedCoordinatesForTesting(address: String): LatLng? =
        resolveFromLocalOrCache(address)
}

