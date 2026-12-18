package com.letsdrive.app

import com.letsdrive.app.data.location.InAppNavigationEngine
import com.letsdrive.app.data.location.LiveNavigationGuidance
import com.letsdrive.app.data.location.ManeuverDirection
import com.letsdrive.app.data.location.NavigationStep
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.data.voice.NavigationVoiceCoordinator
import com.letsdrive.app.data.voice.VoiceSpeechFilter
import com.letsdrive.app.domain.SeparationDetector
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.TransportAvatarType
import com.letsdrive.app.model.VehicleCatalog
import com.letsdrive.app.model.VehicleSelection
import com.letsdrive.app.ui.components.compactMapMeetingPointLabel
import com.letsdrive.app.ui.components.compactMapParticipantLabel
import com.letsdrive.app.ui.screens.formatCleanParticipantTitle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoiceAvatarAndMeetingPointFixTest {

    @Test
    fun vehicleCatalogSupportsCarsMotorcyclesAndPersonModes() {
        val moto = VehicleCatalog.format(
            VehicleSelection(
                avatarType = TransportAvatarType.MOTORCYCLE,
                brand = "Honda",
                model = "CG 160 Titan",
                color = "Vermelho"
            )
        )
        assertEquals("Honda CG 160 Titan • Vermelho", moto)
        assertEquals(TransportAvatarType.MOTORCYCLE, VehicleCatalog.detectAvatarType(moto))
        val parsedMoto = VehicleCatalog.parse(moto)
        assertEquals(TransportAvatarType.MOTORCYCLE, parsedMoto.avatarType)
        assertEquals("Honda", parsedMoto.brand)
        assertEquals("CG 160 Titan", parsedMoto.model)
        assertEquals("Vermelho", parsedMoto.color)

        val person = VehicleCatalog.format(
            VehicleSelection(
                avatarType = TransportAvatarType.PERSON,
                isCustom = true,
                customText = "De carona"
            )
        )
        assertEquals("Pessoa • De carona", person)
        assertEquals(TransportAvatarType.PERSON, VehicleCatalog.detectAvatarType(person))
        val parsedPerson = VehicleCatalog.parse(person)
        assertEquals(TransportAvatarType.PERSON, parsedPerson.avatarType)
        assertEquals("De carona", parsedPerson.customText)

        assertEquals(TransportAvatarType.CAR, VehicleCatalog.detectAvatarType("Chevrolet Onix • Prata"))
    }

    @Test
    fun navigationVoiceCoordinatorSpeaksAdvanceImmediateAndArrivalWithoutDuplicates() {
        val coordinator = NavigationVoiceCoordinator()
        val started = coordinator.onNavigationStarted("Janga", "Siga pela Av. Paulista")
        assertTrue(started.contains("Janga"))
        assertTrue(started.contains("Av. Paulista"))

        val turnStep = NavigationStep(
            instruction = "Vire à direita em Rua Paraná",
            streetName = "Rua Paraná",
            maneuverLocation = LatLng(-7.9400, -34.8730),
            distanceMeters = 250,
            durationSeconds = 20,
            direction = ManeuverDirection.TURN_RIGHT
        )

        val advanceGuidance = LiveNavigationGuidance(
            currentStep = turnStep,
            nextStep = null,
            distanceToManeuverMeters = 250,
            formattedDistanceToManeuver = "250 m",
            remainingDistanceKm = 1.2,
            remainingEtaMinutes = 3,
            activePolyline = emptyList(),
            hasArrived = false,
            isOffRouteForReroute = false
        )
        val advSpeech = coordinator.evaluateGuidanceSpeech(advanceGuidance, "Janga")
        assertNotNull(advSpeech)
        assertTrue(advSpeech.contains("250 metros"))
        assertTrue(advSpeech.contains("Vire à direita"))
        // Repetição dentro da mesma janela deve ser ignorada
        assertNull(coordinator.evaluateGuidanceSpeech(advanceGuidance, "Janga"))

        val immediateGuidance = advanceGuidance.copy(
            distanceToManeuverMeters = 45,
            formattedDistanceToManeuver = "50 m"
        )
        val immSpeech = coordinator.evaluateGuidanceSpeech(immediateGuidance, "Janga")
        assertEquals("Vire à direita em Rua Paraná.", immSpeech)
        assertNull(coordinator.evaluateGuidanceSpeech(immediateGuidance, "Janga"))

        val arrivedGuidance = immediateGuidance.copy(hasArrived = true)
        val arrivedSpeech = coordinator.evaluateGuidanceSpeech(arrivedGuidance, "Janga")
        assertEquals("Você chegou ao destino: Janga.", arrivedSpeech)
        assertNull(coordinator.evaluateGuidanceSpeech(arrivedGuidance, "Janga"))
    }

    @Test
    fun userFacingStringsContainNoPostGisOrRawCoordinates() {
        assertEquals(
            "Ao longo da rota",
            RouteSearchService.sanitizeUserFacingAddress("Localização GPS (-7.808, -34.922)", "Ao longo da rota")
        )
        assertEquals(
            "Rua Castro Alves",
            RouteSearchService.sanitizeUserFacingAddress("Rua Castro Alves", "Ao longo da rota")
        )
        val cleanedTitle = RouteSearchService.sanitizeMeetingPointTitle("Ponto de Convergência da Rota (2)")
        assertFalse(cleanedTitle.contains("Convergência", ignoreCase = true))
        assertFalse(cleanedTitle.contains("(-"))

        val trip = SeparationDetector.buildTripState(
            origin = "Localização GPS (-7.808, -34.922)",
            destination = "Janga",
            inviteCode = "#ABC123",
            maxDistKm = 3.0,
            isSeparated = true,
            userDisplayName = "Anderson",
            userVehicleName = "Citroën C3 • Prata",
            userRole = ParticipantRole.MOVING_VEHICLE,
            userLocation = LatLng(-7.808, -34.922),
            originCoords = LatLng(-7.808, -34.922),
            destinationCoords = LatLng(-7.940, -34.828)
        )

        val forbiddenTokens = listOf(
            "PostGIS",
            "ST_Distance",
            "ST_DWithin",
            "OSRM",
            "Convergência",
            "Simulação de Desvio",
            "(-7.",
            "(-34.",
            "veículo(s)"
        )

        val textsToCheck = buildList {
            trip.activeSeparationAlert?.let { add(it.detectedReason) }
            trip.suggestedMeetingPoints.forEach { mp ->
                add(mp.name)
                add(mp.address)
                add(mp.reason)
                add(mp.aiAdvisoryNote)
                mp.participantEtas.forEach { add(it.participantName) }
            }
            trip.participants.forEach { p ->
                add(p.displayName)
                add(p.vehicleLabel)
                p.routeNote?.let { add(it) }
            }
        }

        textsToCheck.forEach { value ->
            forbiddenTokens.forEach { forbidden ->
                assertFalse(
                    value.contains(forbidden, ignoreCase = true),
                    "Texto de usuário não deve conter '$forbidden': '$value'"
                )
            }
        }
    }

    @Test
    fun compactMapAndListLabelsStayClean() {
        assertEquals("Você", compactMapParticipantLabel("Você (Anderson)", isSelf = true))
        assertEquals("Você • Parada", compactMapParticipantLabel("Você (Anderson)", isSelf = true, quickBadge = "Parada"))
        assertEquals("Lucas", compactMapParticipantLabel("Lucas", isSelf = false))
        assertEquals("Motorista Demo", compactMapParticipantLabel("Motorista Demo", isSelf = false))
        assertEquals("Anderson (Você)", formatCleanParticipantTitle("Você (Anderson)", isSelf = true))
        assertEquals("Você", formatCleanParticipantTitle("Você", isSelf = true))
        assertEquals("Motorista Demo", formatCleanParticipantTitle("Motorista Demo", isSelf = false))
        assertEquals("Posto Shell", compactMapMeetingPointLabel("Posto Shell"))
        assertEquals("Reencontro", compactMapMeetingPointLabel("Parada em Avenida Duque de Caxias"))
    }

    @Test
    fun mapboxNavigationMappersParseManeuversLanesAndDistances() {
        assertEquals(
            ManeuverDirection.TURN_RIGHT,
            InAppNavigationEngine.mapMapboxManeuverToDirection("turn", "right")
        )
        assertEquals(
            ManeuverDirection.ROUNDABOUT,
            InAppNavigationEngine.mapMapboxManeuverToDirection("roundabout", "right")
        )
        assertEquals(
            ManeuverDirection.ARRIVE,
            InAppNavigationEngine.mapMapboxManeuverToDirection("arrive", "straight")
        )

        val recommendedRightLane = InAppNavigationEngine.parseMapboxLaneComponent(
            indications = listOf("straight", "right"),
            isActive = true,
            activeDirection = "right"
        )
        assertTrue(recommendedRightLane.isRecommended)
        assertEquals(ManeuverDirection.TURN_RIGHT, recommendedRightLane.activeDirection)
        assertEquals(listOf(ManeuverDirection.STRAIGHT, ManeuverDirection.TURN_RIGHT), recommendedRightLane.directions)

        val inactiveLeftLane = InAppNavigationEngine.parseMapboxLaneComponent(
            indications = listOf("left"),
            isActive = false,
            activeDirection = null
        )
        assertFalse(inactiveLeftLane.isRecommended)
        assertEquals(ManeuverDirection.TURN_LEFT, inactiveLeftLane.activeDirection)

        assertEquals("Agora", InAppNavigationEngine.formatDistancePtBr(15.0))
        assertEquals("220 m", InAppNavigationEngine.formatDistancePtBr(218.0))
        assertEquals("1,4 km", InAppNavigationEngine.formatDistancePtBr(1420.0))
    }

    @Test
    fun voiceSpeechFilterSuppressesDuplicatesAndCapsQueueWithoutCuttingOff() {
        val filter = VoiceSpeechFilter(duplicateCooldownMs = 8_000L, maxQueuedUtterances = 2)

        assertTrue(filter.shouldAccept("Vire à direita em Rua Paraná.", nowMs = 1_000L, currentQueueDepth = 0))
        assertFalse(filter.shouldAccept("vire à direita em rua paraná", nowMs = 4_000L, currentQueueDepth = 1))
        assertTrue(filter.shouldAccept("Vire à direita em Rua Paraná.", nowMs = 9_500L, currentQueueDepth = 0))

        assertTrue(filter.shouldAccept("Em 200 metros, vire à esquerda.", nowMs = 10_000L, currentQueueDepth = 1))
        assertFalse(filter.shouldAccept("Siga em frente por 1 quilômetro.", nowMs = 10_500L, currentQueueDepth = 2))

        assertTrue(
            filter.shouldAccept(
                "Voz do Let's Drive ativada.",
                nowMs = 10_600L,
                currentQueueDepth = 2,
                forceInterrupt = true
            )
        )

        filter.reset()
        assertTrue(filter.shouldAccept("Voz do Let's Drive ativada.", nowMs = 10_700L, currentQueueDepth = 0))
    }

    @Test
    fun mapboxSearchBoxParsersExtractBrazilianPoisAndNumberedStreets() {
        val suggestJson = """
            {
              "suggestions": [
                {
                  "name": "Academia On Fitness",
                  "mapbox_id": "dXJuOm1ieHBvaTphY2FkZW1pYQ",
                  "feature_type": "poi",
                  "address": "Av. Agamenon Magalhães, 1200",
                  "full_address": "Av. Agamenon Magalhães, 1200, Paulista - PE, 53401-440, Brasil",
                  "place_formatted": "Paulista, Pernambuco, Brasil"
                },
                {
                  "name": "Rua Castro Alves, 450",
                  "mapbox_id": "dXJuOm1ieGFkcjpyZWNpZmU",
                  "feature_type": "address",
                  "address": "Rua Castro Alves, 450",
                  "full_address": "Rua Castro Alves, 450, Abreu e Lima - PE, Brasil",
                  "place_formatted": "Abreu e Lima, Pernambuco, Brasil"
                }
              ]
            }
        """.trimIndent()

        val suggestions = RouteSearchService.parseMapboxSuggestJson(
            responseText = suggestJson,
            sessionToken = "sess-1234",
            fallbackProximity = LatLng(-7.9, -34.9)
        )
        assertEquals(2, suggestions.size)

        val poi = suggestions[0]
        assertEquals("Academia On Fitness", poi.title)
        assertEquals("dXJuOm1ieHBvaTphY2FkZW1pYQ", poi.mapboxId)
        assertEquals("sess-1234", poi.mapboxSessionToken)
        assertTrue(poi.fullAddress.contains("Academia On Fitness"))
        assertTrue(poi.fullAddress.contains("1200"))
        assertFalse(poi.fullAddress.endsWith(", Brasil"))

        val street = suggestions[1]
        assertEquals("Rua Castro Alves, 450", street.title)
        assertTrue(street.fullAddress.contains("450"))
        assertFalse(street.subtitle.contains("Brasil"))

        val retrieveJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "geometry": {
                    "type": "Point",
                    "coordinates": [-34.881234, -7.912345]
                  }
                }
              ]
            }
        """.trimIndent()
        val coords = RouteSearchService.parseMapboxRetrieveCoordinates(retrieveJson)
        assertNotNull(coords)
        assertEquals(-7.912345, coords.latitude, 0.00001)
        assertEquals(-34.881234, coords.longitude, 0.00001)
    }

    @Test
    fun destinationCacheNeverPoisonsOtherCitiesOrShortPrefixes() {
        RouteSearchService.clearGeocodedCachesForTesting()
        try {
            val service = RouteSearchService()
            val pesqueiraCoords = LatLng(-8.358, -36.696)
            val tacarunaRecifeCoords = LatLng(-8.037459, -34.871642)

            // Short partial prefixes (< 4 chars) must never enter cache
            service.registerKnownPlace("ta", pesqueiraCoords)
            service.registerKnownPlace("av", pesqueiraCoords)
            assertFalse(service.isAddressCachedOrPreset("ta"))
            assertFalse(service.isAddressCachedOrPreset("Shopping Tacaruna - Av. Gov. Agamenon Magalhães, Recife"))

            // Caching a street or city in Pesqueira must not hijack Shopping Tacaruna in Recife
            service.registerKnownPlace("Av. Gov. Agamenon Magalhães, Pesqueira", pesqueiraCoords)
            service.registerKnownPlace("Av. Gov. Agamenon Magalhães", pesqueiraCoords)
            service.registerKnownPlace("Pesqueira", pesqueiraCoords)

            val hijackedTarget = "Shopping Tacaruna - Av. Gov. Agamenon Magalhães, Recife"
            assertNull(service.resolveCachedCoordinatesForTesting(hijackedTarget))
            assertFalse(service.isAddressCachedOrPreset(hijackedTarget))

            // Maceió presets must not match partial substrings like "al", "praia", or "da"
            assertNull(service.resolveCachedCoordinatesForTesting("al"))
            assertNull(service.resolveCachedCoordinatesForTesting("Praia"))
            assertNull(service.resolveCachedCoordinatesForTesting("Shopping Praia Mar, Recife"))

            // Exact normalized match still resolves accurately
            service.registerKnownPlace(hijackedTarget, tacarunaRecifeCoords)
            val resolved = service.resolveCachedCoordinatesForTesting("  $hijackedTarget  ")
            assertNotNull(resolved)
            assertEquals(tacarunaRecifeCoords.latitude, resolved.latitude, 0.00001)
            assertEquals(tacarunaRecifeCoords.longitude, resolved.longitude, 0.00001)
            assertNull(service.resolveCachedCoordinatesForTesting("Shopping Tacaruna, Olinda"))
        } finally {
            RouteSearchService.clearGeocodedCachesForTesting()
        }
    }
}
