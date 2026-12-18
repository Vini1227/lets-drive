package com.letsdrive.app.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.data.location.GpsSignalStatus
import com.letsdrive.app.data.location.InAppNavigationEngine
import com.letsdrive.app.data.location.LiveNavigationGuidance
import com.letsdrive.app.data.location.NavigationStep
import com.letsdrive.app.data.location.PlatformLocationTracker
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.data.model.ParticipantDto
import com.letsdrive.app.data.model.ParticipantLocationDto
import com.letsdrive.app.data.model.SeparationCheckResultDto
import com.letsdrive.app.data.model.TripDto
import com.letsdrive.app.data.model.UserProfileDto
import com.letsdrive.app.data.notification.PlatformNotifier
import com.letsdrive.app.data.voice.NavigationVoiceCoordinator
import com.letsdrive.app.data.voice.PlatformVoiceSpeaker
import com.letsdrive.app.data.remote.SupabaseConfig
import com.letsdrive.app.data.repository.AuthRepository
import com.letsdrive.app.data.repository.TripRemoteRepository
import com.letsdrive.app.data.share.DeepLinkBus
import com.letsdrive.app.data.share.PlatformShareAndQr
import com.letsdrive.app.data.share.QrCodeEncoder
import com.letsdrive.app.domain.MeetingPointPlanner
import com.letsdrive.app.domain.SeparationDetector
import com.letsdrive.app.model.ConvoyQuickStatus
import com.letsdrive.app.model.HistoricalTripItem
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
import com.letsdrive.app.model.RouteSeparationAlert
import com.letsdrive.app.ui.theme.AppThemeMode
import com.letsdrive.app.model.SeparationReason
import com.letsdrive.app.model.Trip
import com.letsdrive.app.model.TripStatus
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.TimeMark
import kotlin.time.TimeSource

enum class AppScreen {
    WELCOME,
    LOGIN,
    REGISTER,
    HOME,
    JOIN_CODE,
    CONFIRM_ROUTE,
    ROOM_CREATED,
    SHARED_MAP,
    HISTORY,
    SETTINGS,
    PROFILE
}

data class RouteDraft(
    val tripName: String = "",
    val origin: String = "",
    val destination: String = "",
    val extraStop: String? = null
)

private val DEFAULT_MAP_ANCHOR_ORIGIN = LatLng(-9.6498, -35.7089)
private val DEFAULT_MAP_ANCHOR_DEST = LatLng(-9.5120, -35.6810)

data class AppUiState(
    val currentScreen: AppScreen = AppScreen.WELCOME,
    val userName: String = "Viajante",
    val userHandle: String = "Viajante",
    val userVehicle: String = "Meu Veículo",
    val userEmail: String = "",
    val userRole: ParticipantRole = ParticipantRole.MOVING_VEHICLE,
    val maxSeparationDistanceKm: Double = 2.0,
    val isLocationPermissionGranted: Boolean = true,
    val isSharingLocation: Boolean = true,
    val areNotificationsEnabled: Boolean = true,
    val isVoiceGuidanceEnabled: Boolean = true,
    val isHardwareGpsActive: Boolean = false,
    val gpsStatus: GpsSignalStatus = GpsSignalStatus.SEARCHING_SATELLITES,
    val isSimulatingSeparation: Boolean = false,
    val isDemoModeEnabled: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val focusedParticipantId: String? = "u1",
    val focusRequestRevision: Int = 0,
    val confirmedMeetingPointName: String? = null,
    val isAuthLoading: Boolean = false,
    val authErrorMessage: String? = null,
    val authInfoMessage: String? = null,
    val isRoomOperationLoading: Boolean = false,
    val roomOperationError: String? = null,
    val isCurrentUserTripHost: Boolean = true,
    val isLoadingMeetingPoints: Boolean = false,
    val isPickingMeetingPointOnMap: Boolean = false,
    val isSupabaseConnected: Boolean = false,
    val supabaseProjectUrl: String = "",
    val isInAppNavigationActive: Boolean = false,
    val navigationTargetLabel: String = "",
    val navigationTargetCoordinates: LatLng? = null,
    val isRecalculatingNavigation: Boolean = false,
    val liveGuidance: LiveNavigationGuidance? = null,
    val routeDraft: RouteDraft? = null,
    val currentTrip: Trip = SeparationDetector.buildTripState(
        origin = "",
        destination = "",
        inviteCode = "",
        maxDistKm = 2.0,
        isSeparated = false,
        userDisplayName = "Você",
        userVehicleName = "Meu Veículo",
        userRole = ParticipantRole.MOVING_VEHICLE,
        userLocation = DEFAULT_MAP_ANCHOR_ORIGIN,
        userSpeedKmh = 0,
        originCoords = DEFAULT_MAP_ANCHOR_ORIGIN,
        destinationCoords = DEFAULT_MAP_ANCHOR_DEST
    ),
    val recentTrips: List<HistoricalTripItem> = emptyList()
)

class TripStateHolder(
    private val authRepo: AuthRepository = AuthRepository(),
    private val tripRepo: TripRemoteRepository = TripRemoteRepository(),
    private val locationTracker: PlatformLocationTracker = PlatformLocationTracker(),
    private val routeSearchService: RouteSearchService = RouteSearchService(),
    private val storageManager: SessionStorageManager = SessionStorageManager(),
    private val meetingPointPlanner: MeetingPointPlanner = MeetingPointPlanner(routeSearchService)
) : ViewModel() {

    private data class UploadLocationPayload(
        val tripId: String,
        val participantId: String,
        val coords: LatLng,
        val speedKmh: Int,
        val immediate: Boolean = false
    )

    private var authSessionJob: Job? = null
    private var routeRefreshJob: Job? = null
    private var realtimeSyncJob: Job? = null
    private var meetingPointEnrichJob: Job? = null
    private var deviationRoutesJob: Job? = null
    private var navRerouteJob: Job? = null
    private var activeNavGeometry: List<LatLng> = emptyList()
    private var activeNavSteps: List<NavigationStep> = emptyList()
    private var lastNavRerouteMark: TimeMark? = null
    private var navStartedMark: TimeMark? = null
    private val snapshotSyncMutex = Mutex()
    private val voiceCoordinator = NavigationVoiceCoordinator()
    private val pendingUploadLocation = MutableStateFlow<UploadLocationPayload?>(null)

    private var activeRemoteTripId: String? = null
    private var activeRemoteParticipantId: String? = null
    private var cachedRemoteParticipants: List<Participant> = emptyList()
    private var cachedRemoteAlert: RouteSeparationAlert? = null
    private var cachedRemoteAlerts: List<RouteSeparationAlert> = emptyList()
    private var cachedSeparationChecks: Map<String, SeparationCheckResultDto> = emptyMap()
    private var lastLocationSignature: String? = null
    private var lastSeparationCheckMark: TimeMark? = null
    private var lastHardwareFixMark: TimeMark? = null
    private var cachedConfirmedMeetingPointId: String? = null
    private var cachedConfirmedMeetingPointName: String? = null
    private var cachedConfirmedMeetingPointAddress: String? = null
    private var cachedConfirmedMeetingPointCoords: LatLng? = null
    private var cachedEnrichedMeetingPoints: List<MeetingPointSuggestion> = emptyList()
    private var lastMeetingPointEnrichKey: String? = null
    private var lastNotifiedMeetingPointKey: String? = null
    private var isManualMeetingPointRequested: Boolean = false
    private var customMapMeetingPointCoords: LatLng? = null
    private var customMapMeetingPointLabel: String? = null
    private var cachedDeviationRoutes: Map<String, List<LatLng>> = emptyMap()
    private var lastDeviationRoutesKey: String? = null
    private var lastKnownUserLocation: LatLng = DEFAULT_MAP_ANCHOR_ORIGIN
    private var lastBearingAnchorLocation: LatLng? = null
    private var lastKnownBearingDegrees: Float? = null
    private var lastKnownSpeedKmh: Int = 0
    private var cachedOriginCoords: LatLng = DEFAULT_MAP_ANCHOR_ORIGIN
    private var cachedDestCoords: LatLng = DEFAULT_MAP_ANCHOR_DEST
    private var cachedStopAddress: String? = null
    private var cachedStopCoords: LatLng? = null
    private var cachedCustomTripName: String? = null
    private var lastReverseGeocodedAddress: String = ""
    private var hasReverseGeocodedInitialGps: Boolean = false
    private var hasHardwareGpsFix: Boolean = false
    private var cachedRouteGeometry: List<LatLng> = emptyList()
    private var cachedIsRealRouteGeometry: Boolean = false
    private var cachedRouteDistanceKm: Double = 0.0
    private var cachedRouteDurationMinutes: Int = 0
    private val peerLastCoordsAndBearing = mutableMapOf<String, Pair<LatLng, Float?>>()
    private var telemetryTick: Int = 0
    private var lastNotifiedAlertKey: String? = null
    private val notifiedAlertKeys = mutableSetOf<String>()
    private var currentUserQuickStatus: ConvoyQuickStatus? = null
    private var currentUserQuickStatusEpochSec: Long? = null
    private var autoNotifiedOwnMeetingArrivalId: String? = null
    private var autoNotifiedOwnDestinationArrivalTripId: String? = null
    private val notifiedConvoySignalKeys = mutableSetOf<String>()

    private val _uiState = MutableStateFlow(
        AppUiState(
            isSupabaseConnected = SupabaseConfig.isConfigured,
            supabaseProjectUrl = SupabaseConfig.supabaseUrl
        )
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        restorePersistedSession()
        if (_uiState.value.areNotificationsEnabled) {
            PlatformNotifier.requestPermissionIfNeeded()
        }
        observeAuthSessionStatus()
        startRealtimeLocationAndGeospatialLoop()
        syncUserProfileFromRemote()
        syncTripHistoryFromRemote()
        val launchCode = PlatformShareAndQr.consumeInitialInviteCodeFromLaunch()
        if (launchCode != null) {
            joinTripWithCode(launchCode, _uiState.value.userRole)
        } else {
            val savedActive = if (SupabaseConfig.isConfigured) {
                storageManager.loadActiveTripSession()
            } else {
                storageManager.clearActiveTripSession()
                null
            }
            if (savedActive != null && SupabaseConfig.isConfigured) {
                joinTripWithCode(savedActive.first, savedActive.second, isSilentRestore = true)
            }
        }
        viewModelScope.launch {
            var lastTrackingConfig: Pair<Boolean, String>? = null
            _uiState.collect { st ->
                val hasActiveTrip = st.currentTrip.inviteCode.isNotBlank()
                val shouldRunBg = hasActiveTrip &&
                    st.isSharingLocation &&
                    st.userRole != ParticipantRole.STATIONARY_HOST &&
                    st.isLocationPermissionGranted
                val tripTitle = st.currentTrip.destinationName.ifBlank { st.currentTrip.name }
                val nextConfig = shouldRunBg to (if (shouldRunBg) tripTitle else "")
                if (nextConfig != lastTrackingConfig) {
                    lastTrackingConfig = nextConfig
                    locationTracker.setBackgroundTrackingEnabled(
                        enabled = nextConfig.first,
                        tripTitle = nextConfig.second
                    )
                }
            }
        }
        viewModelScope.launch {
            var skipInitialReplay = launchCode
            DeepLinkBus.incomingInviteCodes.collect { code ->
                if (skipInitialReplay != null && code.equals(skipInitialReplay, ignoreCase = true)) {
                    skipInitialReplay = null
                    return@collect
                }
                skipInitialReplay = null
                DeepLinkBus.consumePendingCode()
                if (!_uiState.value.currentTrip.inviteCode.equals(code, ignoreCase = true)) {
                    joinTripWithCode(code, _uiState.value.userRole)
                }
            }
        }
    }

    fun releaseResources() {
        locationTracker.setBackgroundTrackingEnabled(false, "")
        stopRoomRealtimeSubscription()
        authSessionJob?.cancel()
        routeRefreshJob?.cancel()
        meetingPointEnrichJob?.cancel()
        deviationRoutesJob?.cancel()
        viewModelScope.coroutineContext.cancelChildren()
    }

    override fun onCleared() {
        releaseResources()
        super.onCleared()
    }

    private fun refreshRouteGeometry(
        originText: String,
        destinationText: String,
        extraStopText: String? = cachedStopAddress,
        explicitDestCoords: LatLng? = null
    ) {
        if (destinationText.isBlank()) return
        routeRefreshJob?.cancel()
        routeRefreshJob = viewModelScope.launch {
            val resolvedOrigin = if (routeSearchService.isCurrentLocationPlaceholder(originText)) {
                lastKnownUserLocation
            } else {
                routeSearchService.resolveCoordinatesAsync(originText, default = lastKnownUserLocation)
            }
            val resolvedDest = explicitDestCoords
                ?: routeSearchService.resolveCoordinatesAsync(destinationText, default = cachedDestCoords)
            val cleanStop = extraStopText?.trim()?.takeIf { it.isNotBlank() }
            val resolvedStop = cleanStop?.let {
                val midFallback = LatLng(
                    (resolvedOrigin.latitude + resolvedDest.latitude) / 2.0,
                    (resolvedOrigin.longitude + resolvedDest.longitude) / 2.0
                )
                routeSearchService.resolveCoordinatesAsync(it, default = midFallback)
            }
            val metrics = routeSearchService.calculateRouteByCoordinates(
                originCoords = resolvedOrigin,
                destCoords = resolvedDest,
                stopCoords = resolvedStop,
                stopAddress = cleanStop
            )
            cachedOriginCoords = metrics.originCoordinates
            cachedDestCoords = metrics.destinationCoordinates
            cachedStopAddress = metrics.intermediateStopAddress
            cachedStopCoords = metrics.intermediateStopCoordinates
            cachedRouteGeometry = metrics.routeGeometry
            cachedIsRealRouteGeometry = metrics.isRealRoadGeometry
            cachedRouteDistanceKm = metrics.distanceKm
            cachedRouteDurationMinutes = metrics.durationMinutes
            _uiState.update { state ->
                state.copy(
                    currentTrip = rebuildTripForState(
                        state = state,
                        origin = originText,
                        destination = destinationText,
                        userLocation = lastKnownUserLocation
                    )
                )
            }
            val latestTrip = _uiState.value.currentTrip
            scheduleMeetingPointEnrichmentIfNeeded(latestTrip)
            scheduleDeviationRoutesRefreshIfNeeded(latestTrip)
        }
    }

    private fun currentEffectiveUserLocation(state: AppUiState = _uiState.value): LatLng {
        val baseAnchor = when {
            hasHardwareGpsFix -> lastKnownUserLocation
            state.currentTrip.inviteCode.isNotBlank() -> cachedOriginCoords
            else -> lastKnownUserLocation
        }
        return if (state.isSimulatingSeparation && state.userRole != ParticipantRole.STATIONARY_HOST) {
            SeparationDetector.computeSimulatedDeviationPoint(
                anchor = baseAnchor,
                maxDistKm = state.maxSeparationDistanceKm
            )
        } else {
            baseAnchor
        }
    }

    private fun currentEffectiveSpeedKmh(state: AppUiState = _uiState.value): Int {
        return if (state.isSimulatingSeparation && state.userRole != ParticipantRole.STATIONARY_HOST) {
            78
        } else if (hasHardwareGpsFix) {
            lastKnownSpeedKmh
        } else {
            0
        }
    }

    private fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        val atIdx = trimmed.indexOf('@')
        if (atIdx <= 0) return false
        val domain = trimmed.substring(atIdx + 1)
        return domain.contains('.') && !domain.startsWith('.') && !domain.endsWith('.')
    }

    private fun metadataValue(user: UserInfo?, key: String): String? {
        return user?.userMetadata?.get(key)?.toString()?.trim('"')
            ?.takeIf { it.isNotBlank() && it != "null" }
    }

    private fun getOrCreateUserId(): String {
        authRepo.currentUser?.id?.takeIf { it.isNotBlank() }?.let { return it }
        return storageManager.getOrCreateDeviceUserId()
    }

    private fun computeCurrentUserAgeSeconds(role: ParticipantRole): Int {
        if (role == ParticipantRole.STATIONARY_HOST) return 0
        val mark = lastHardwareFixMark ?: return 0
        return mark.elapsedNow().inWholeSeconds.toInt().coerceAtLeast(0)
    }

    private fun clearRoomSyncCaches() {
        cachedRemoteParticipants = emptyList()
        cachedRemoteAlert = null
        cachedRemoteAlerts = emptyList()
        cachedSeparationChecks = emptyMap()
        lastLocationSignature = null
        lastSeparationCheckMark = null
        cachedCustomTripName = null
        cachedConfirmedMeetingPointId = null
        cachedConfirmedMeetingPointName = null
        cachedConfirmedMeetingPointAddress = null
        cachedConfirmedMeetingPointCoords = null
        cachedEnrichedMeetingPoints = emptyList()
        lastMeetingPointEnrichKey = null
        meetingPointEnrichJob?.cancel()
        meetingPointEnrichJob = null
        isManualMeetingPointRequested = false
        customMapMeetingPointCoords = null
        customMapMeetingPointLabel = null
        cachedDeviationRoutes = emptyMap()
        lastDeviationRoutesKey = null
        deviationRoutesJob?.cancel()
        deviationRoutesJob = null
        lastNotifiedMeetingPointKey = null
        lastNotifiedAlertKey = null
        notifiedAlertKeys.clear()
        peerLastCoordsAndBearing.clear()
        currentUserQuickStatus = null
        currentUserQuickStatusEpochSec = null
        autoNotifiedOwnMeetingArrivalId = null
        autoNotifiedOwnDestinationArrivalTripId = null
        notifiedConvoySignalKeys.clear()
        pendingUploadLocation.value = null
    }

    private fun stopRoomRealtimeSubscription() {
        realtimeSyncJob?.cancel()
        realtimeSyncJob = null
    }

    private fun startRoomRealtimeSubscription(tripId: String, participantId: String) {
        stopRoomRealtimeSubscription()
        if (!SupabaseConfig.isConfigured || tripId.isBlank() || tripId.startsWith("trip-")) return

        realtimeSyncJob = viewModelScope.launch {
            launch {
                while (activeRemoteTripId == tripId) {
                    runCatching {
                        var lastEventProcessedAt: TimeMark? = null
                        tripRepo.observeTripRealtimeChanges(tripId).collect {
                            val elapsed = lastEventProcessedAt?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
                            if (elapsed < 180L) {
                                delay(180L - elapsed)
                            }
                            lastEventProcessedAt = TimeSource.Monotonic.markNow()
                            if (activeRemoteTripId == tripId) {
                                syncRemoteTripSnapshot(
                                    tripId = tripId,
                                    leaderParticipantId = participantId,
                                    currentUserLoc = currentEffectiveUserLocation(),
                                    forceSeparationCheck = false
                                )
                            }
                        }
                    }
                    if (activeRemoteTripId == tripId) {
                        delay(3000L)
                    }
                }
            }

            launch {
                while (activeRemoteTripId == tripId) {
                    delay(10_000L)
                    if (activeRemoteTripId == tripId) {
                        syncRemoteTripSnapshot(
                            tripId = tripId,
                            leaderParticipantId = participantId,
                            currentUserLoc = currentEffectiveUserLocation(),
                            forceSeparationCheck = true
                        )
                    }
                }
            }
        }
    }

    private fun scheduleMeetingPointEnrichmentIfNeeded(trip: Trip, forceRefresh: Boolean = false) {
        val shouldPlan = trip.suggestedMeetingPoints.isNotEmpty() || isManualMeetingPointRequested || forceRefresh
        if (!shouldPlan) {
            cachedEnrichedMeetingPoints = emptyList()
            lastMeetingPointEnrichKey = null
            meetingPointEnrichJob?.cancel()
            if (_uiState.value.isLoadingMeetingPoints) {
                _uiState.update { it.copy(isLoadingMeetingPoints = false) }
            }
            return
        }

        val participantsSignature = trip.participants.joinToString("|") { p ->
            val rLat = (p.location.latitude * 1000).roundToInt()
            val rLon = (p.location.longitude * 1000).roundToInt()
            "${p.id}:${p.role.name}:$rLat,$rLon"
        }
        val customSig = customMapMeetingPointCoords?.let {
            "${(it.latitude * 10000).roundToInt()},${(it.longitude * 10000).roundToInt()}"
        }.orEmpty()
        val alertsSig = trip.separationAlerts.joinToString(",") { "${it.separatedParticipantId}:${it.reasonType}" }
        val enrichKey = "${trip.id}|$participantsSignature|${trip.routeGeometry.size}|" +
            "${cachedConfirmedMeetingPointId.orEmpty()}|${cachedConfirmedMeetingPointName.orEmpty()}|" +
            "$alertsSig|$isManualMeetingPointRequested|$customSig"

        if (!forceRefresh && enrichKey == lastMeetingPointEnrichKey) return
        lastMeetingPointEnrichKey = enrichKey

        val snapshotState = _uiState.value
        val capturedTripId = trip.id
        val capturedConfirmedId = cachedConfirmedMeetingPointId
        val capturedConfirmedName = cachedConfirmedMeetingPointName ?: snapshotState.confirmedMeetingPointName
        val capturedConfirmedAddr = cachedConfirmedMeetingPointAddress
        val capturedConfirmedCoords = cachedConfirmedMeetingPointCoords
        val capturedCustomCoords = customMapMeetingPointCoords
        val capturedCustomLabel = customMapMeetingPointLabel

        _uiState.update { it.copy(isLoadingMeetingPoints = true) }
        meetingPointEnrichJob?.cancel()
        meetingPointEnrichJob = viewModelScope.launch {
            val enrichedList = runCatching {
                meetingPointPlanner.planMeetingPointsOnRoute(
                    participants = trip.participants,
                    destinationName = trip.destinationName,
                    destinationCoords = trip.destinationCoordinates,
                    routeGeometry = trip.routeGeometry,
                    maxDistanceKm = trip.maxSeparationDistanceKm,
                    separationAlerts = trip.separationAlerts,
                    confirmedMeetingPointId = capturedConfirmedId,
                    confirmedMeetingPointName = capturedConfirmedName,
                    confirmedMeetingPointAddress = capturedConfirmedAddr,
                    confirmedMeetingPointCoords = capturedConfirmedCoords,
                    customCandidateCoords = capturedCustomCoords,
                    customCandidateLabel = capturedCustomLabel
                )
            }.getOrNull()

            if (_uiState.value.currentTrip.id != capturedTripId) {
                _uiState.update { it.copy(isLoadingMeetingPoints = false) }
                return@launch
            }
            if (enrichedList != null) {
                cachedEnrichedMeetingPoints = enrichedList
            }
            _uiState.update { state ->
                state.copy(
                    isLoadingMeetingPoints = false,
                    currentTrip = rebuildTripForState(
                        state = state,
                        userLocation = lastKnownUserLocation
                    )
                )
            }
            scheduleDeviationRoutesRefreshIfNeeded(_uiState.value.currentTrip)
        }
    }

    private fun scheduleDeviationRoutesRefreshIfNeeded(trip: Trip) {
        val separated = trip.participants
            .filter { it.status == ParticipantStatus.SEPARATED }
            .take(4)

        if (separated.isEmpty()) {
            deviationRoutesJob?.cancel()
            deviationRoutesJob = null
            lastDeviationRoutesKey = null
            if (cachedDeviationRoutes.isNotEmpty()) {
                cachedDeviationRoutes = emptyMap()
                _uiState.update { state ->
                    state.copy(
                        currentTrip = rebuildTripForState(
                            state = state,
                            userLocation = lastKnownUserLocation
                        )
                    )
                }
            }
            return
        }

        val target = cachedConfirmedMeetingPointCoords
            ?: trip.destinationCoordinates
        val targetSig = "${(target.latitude * 1000).roundToInt()},${(target.longitude * 1000).roundToInt()}"
        val key = separated.joinToString("|") { p ->
            "${p.id}:${(p.location.latitude * 1000).roundToInt()},${(p.location.longitude * 1000).roundToInt()}"
        } + "->$targetSig"

        if (key == lastDeviationRoutesKey) return
        lastDeviationRoutesKey = key
        val capturedTripId = trip.id

        deviationRoutesJob?.cancel()
        deviationRoutesJob = viewModelScope.launch {
            val resolvedMap = coroutineScope {
                separated.map { p ->
                    p.id to async {
                        runCatching {
                            routeSearchService.calculateDeviationPolyline(p.location, target)
                        }.getOrDefault(emptyList())
                    }
                }.associate { (id, def) -> id to def.await() }
                    .filterValues { it.size >= 2 }
            }
            if (_uiState.value.currentTrip.id != capturedTripId) return@launch
            cachedDeviationRoutes = resolvedMap
            _uiState.update { state ->
                state.copy(
                    currentTrip = rebuildTripForState(
                        state = state,
                        userLocation = lastKnownUserLocation
                    )
                )
            }
        }
    }

    private fun buildIdleTrip(state: AppUiState): Trip {
        val anchor = if (hasHardwareGpsFix) lastKnownUserLocation else DEFAULT_MAP_ANCHOR_ORIGIN
        return SeparationDetector.buildTripState(
            tripId = "trip-local",
            origin = "",
            destination = "",
            inviteCode = "",
            maxDistKm = state.maxSeparationDistanceKm,
            isSeparated = false,
            userDisplayName = "Você (${state.userName})",
            userVehicleName = state.userVehicle,
            userRole = state.userRole,
            userLocation = anchor,
            userSpeedKmh = if (hasHardwareGpsFix) lastKnownSpeedKmh else 0,
            isUserSharingLocation = state.isSharingLocation,
            userLastUpdatedSecondsAgo = computeCurrentUserAgeSeconds(state.userRole),
            originCoords = anchor,
            destinationCoords = DEFAULT_MAP_ANCHOR_DEST,
            confirmedMeetingPointId = null
        )
    }

    private fun rebuildTripForState(
        state: AppUiState,
        tripName: String? = cachedCustomTripName,
        origin: String = state.currentTrip.originAddress,
        destination: String = state.currentTrip.destinationAddress.ifBlank {
            if (state.currentTrip.inviteCode.isNotBlank()) state.currentTrip.destinationName else ""
        },
        inviteCode: String = state.currentTrip.inviteCode,
        maxDistKm: Double = state.maxSeparationDistanceKm,
        isSeparated: Boolean = state.isSimulatingSeparation,
        userDisplayName: String = "Você (${state.userName})",
        userVehicleName: String = state.userVehicle,
        userRole: ParticipantRole = state.userRole,
        userLocation: LatLng = currentEffectiveUserLocation(state),
        userSpeedKmh: Int = currentEffectiveSpeedKmh(state),
        confirmedMeetingPointId: String? = cachedConfirmedMeetingPointId ?: state.confirmedMeetingPointName?.let { "mp1" },
        simOffsetProgress: Double = 0.0
    ): Trip {
        if (inviteCode.isBlank() && activeRemoteTripId == null && origin.isBlank() && destination.isBlank()) {
            return buildIdleTrip(
                state.copy(
                    maxSeparationDistanceKm = maxDistKm,
                    userVehicle = userVehicleName,
                    userRole = userRole
                )
            )
        }
        val resolvedMpName = cachedConfirmedMeetingPointName ?: state.confirmedMeetingPointName
        return SeparationDetector.buildTripState(
            tripId = activeRemoteTripId ?: "trip-local",
            tripName = tripName,
            origin = origin,
            destination = destination,
            inviteCode = inviteCode,
            maxDistKm = maxDistKm,
            isSeparated = isSeparated,
            userDisplayName = userDisplayName,
            userVehicleName = userVehicleName,
            userRole = userRole,
            userLocation = userLocation,
            userSpeedKmh = userSpeedKmh,
            simOffsetProgress = simOffsetProgress,
            confirmedMeetingPointId = confirmedMeetingPointId,
            confirmedMeetingPointName = resolvedMpName,
            confirmedMeetingPointAddress = cachedConfirmedMeetingPointAddress,
            confirmedMeetingPointCoords = cachedConfirmedMeetingPointCoords,
            enrichedMeetingPoint = cachedEnrichedMeetingPoints.firstOrNull(),
            isUserSharingLocation = state.isSharingLocation,
            userLastUpdatedSecondsAgo = computeCurrentUserAgeSeconds(userRole),
            remoteParticipants = cachedRemoteParticipants,
            remoteAlert = cachedRemoteAlert,
            originCoords = cachedOriginCoords,
            destinationCoords = cachedDestCoords,
            routeGeometry = cachedRouteGeometry,
            intermediateStopAddress = cachedStopAddress,
            intermediateStopCoords = cachedStopCoords,
            enrichedMeetingPoints = cachedEnrichedMeetingPoints,
            remoteAlerts = cachedRemoteAlerts,
            deviationRoutesByParticipant = cachedDeviationRoutes,
            isRealRouteGeometry = cachedIsRealRouteGeometry,
            forceSuggestMeetingPoints = isManualMeetingPointRequested,
            userBearingDegrees = lastKnownBearingDegrees,
            plannedRouteDistanceKm = cachedRouteDistanceKm,
            plannedRouteDurationMinutes = cachedRouteDurationMinutes,
            userQuickStatus = currentUserQuickStatus,
            userQuickStatusEpochSec = currentUserQuickStatusEpochSec,
            enableUserGeofenceArrival = hasHardwareGpsFix
        )
    }

    private suspend fun softLeaveRemoteParticipantIfNeeded(
        participantId: String?,
        vehicleLabel: String = _uiState.value.userVehicle
    ) {
        if (SupabaseConfig.isConfigured && !participantId.isNullOrBlank()) {
            val softLeftLabel = SeparationDetector.encodeVehicleAsSoftLeft(vehicleLabel)
            tripRepo.softLeaveTrip(participantId, softLeftLabel)
        }
    }

    private suspend fun syncRemoteTripSnapshot(
        tripId: String,
        leaderParticipantId: String,
        currentUserLoc: LatLng,
        forceSeparationCheck: Boolean = false
    ) = snapshotSyncMutex.withLock {
        if (activeRemoteTripId != tripId) return@withLock

        val (participantsRes, locationsRes, remoteTripDto) = coroutineScope {
            val partsDeferred = async { tripRepo.getTripParticipants(tripId).getOrNull() }
            val locsDeferred = async { tripRepo.getTripLocations(tripId).getOrNull().orEmpty() }
            val tripDeferred = async { tripRepo.getTripById(tripId).getOrNull() }
            Triple(partsDeferred.await(), locsDeferred.await(), tripDeferred.await())
        }

        if (activeRemoteTripId != tripId) return@withLock

        if (remoteTripDto != null && (remoteTripDto.status == "COMPLETED" || remoteTripDto.status == "CANCELLED")) {
            val isCompletedRemotely = remoteTripDto.status == "COMPLETED"
            storageManager.clearActiveTripSession()
            stopRoomRealtimeSubscription()
            activeRemoteTripId = null
            activeRemoteParticipantId = null
            clearRoomSyncCaches()
            cachedStopAddress = null
            cachedStopCoords = null
            cachedRouteGeometry = emptyList()
            cachedIsRealRouteGeometry = false
            cachedRouteDistanceKm = 0.0
            cachedRouteDurationMinutes = 0
            cachedOriginCoords = if (hasHardwareGpsFix) lastKnownUserLocation else DEFAULT_MAP_ANCHOR_ORIGIN
            cachedDestCoords = DEFAULT_MAP_ANCHOR_DEST
            val (decodedOrigin, _) = SeparationDetector.decodeOriginAndOptionalStop(remoteTripDto.originAddress)
            _uiState.update { state ->
                val finishedTrip = state.currentTrip
                val updatedEntry = state.recentTrips.firstOrNull {
                    it.id == tripId || (finishedTrip.inviteCode.isNotBlank() && it.inviteCode == finishedTrip.inviteCode)
                }?.copy(
                    isCompleted = isCompletedRemotely,
                    status = remoteTripDto.status,
                    tripName = remoteTripDto.name
                ) ?: HistoricalTripItem(
                    id = tripId,
                    dateLabel = storageManager.formatIsoDateToLabel(remoteTripDto.createdAt),
                    originAddress = decodedOrigin,
                    destinationAddress = remoteTripDto.destinationName,
                    isCompleted = isCompletedRemotely,
                    inviteCode = remoteTripDto.inviteCode,
                    status = remoteTripDto.status,
                    tripName = remoteTripDto.name
                )
                val updatedHistory = storageManager.upsertHistoryEntry(state.recentTrips, updatedEntry, moveToTop = false)
                storageManager.persistRecentTrips(updatedHistory)
                val clearedState = state.copy(
                    isSimulatingSeparation = false,
                    confirmedMeetingPointName = null,
                    isCurrentUserTripHost = true,
                    routeDraft = null,
                    recentTrips = updatedHistory
                )
                clearedState.copy(
                    currentTrip = buildIdleTrip(clearedState),
                    currentScreen = if (isCompletedRemotely) AppScreen.HISTORY else AppScreen.HOME
                )
            }
            return@withLock
        }

        if (participantsRes == null) return@withLock

        if (remoteTripDto != null) {
            cachedCustomTripName = remoteTripDto.name
        }

        val remoteMpId = remoteTripDto?.selectedMeetingPointId
        if (!remoteMpId.isNullOrBlank() && remoteMpId != cachedConfirmedMeetingPointId) {
            val mpDto = tripRepo.getMeetingPointById(remoteMpId).getOrNull()
                ?: tripRepo.getLatestMeetingPointForTrip(tripId).getOrNull()
            if (mpDto != null) {
                val parsedMpCoords = GeoSpatialCalculator.parsePostGisEwkt(mpDto.point)
                cachedConfirmedMeetingPointId = mpDto.id ?: remoteMpId
                cachedConfirmedMeetingPointName = mpDto.name
                cachedConfirmedMeetingPointAddress = mpDto.address
                cachedConfirmedMeetingPointCoords = parsedMpCoords
                lastMeetingPointEnrichKey = null

                val notifyKey = "$tripId:${cachedConfirmedMeetingPointId}"
                val isSelfProposed = mpDto.proposedBy == getOrCreateUserId()
                if (!isSelfProposed && notifyKey != lastNotifiedMeetingPointKey && _uiState.value.areNotificationsEnabled) {
                    lastNotifiedMeetingPointKey = notifyKey
                    PlatformNotifier.notifyMeetingPointConfirmed(
                        meetingPointName = mpDto.name,
                        destinationName = remoteTripDto?.destinationName ?: _uiState.value.currentTrip.destinationName
                    )
                }
            }
        } else if (remoteMpId == null && remoteTripDto != null && cachedConfirmedMeetingPointId != null) {
            cachedConfirmedMeetingPointId = null
            cachedConfirmedMeetingPointName = null
            cachedConfirmedMeetingPointAddress = null
            cachedConfirmedMeetingPointCoords = null
            lastMeetingPointEnrichKey = null
        }

        val newLocSignature = locationsRes
            .sortedBy { it.participantId }
            .joinToString("|") { "${it.participantId}:${it.coords}:${it.updatedAt.orEmpty()}" }
        val sepElapsedMs = lastSeparationCheckMark?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
        val shouldCheckSeparation = forceSeparationCheck ||
            newLocSignature != lastLocationSignature ||
            sepElapsedMs >= 10_000L

        val separationByParticipant = if (shouldCheckSeparation) {
            lastLocationSignature = newLocSignature
            lastSeparationCheckMark = TimeSource.Monotonic.markNow()
            tripRepo.checkTripSeparation(tripId, leaderParticipantId)
                .getOrNull()
                ?.associateBy { it.participantId }
                ?.also { cachedSeparationChecks = it }
                ?: cachedSeparationChecks
        } else {
            cachedSeparationChecks
        }

        val currentState = _uiState.value
        val remoteMaxKm = remoteTripDto
            ?.maxSeparationMeters
            ?.let { (it / 1000.0).coerceAtLeast(0.5) }
            ?: currentState.maxSeparationDistanceKm

        val locationsByParticipant = locationsRes.associateBy { it.participantId }
        val myUserId = getOrCreateUserId()
        val destCoords = currentState.currentTrip.destinationCoordinates
        @OptIn(ExperimentalTime::class)
        val nowEpochSec = Clock.System.now().epochSeconds
        val confirmedMpCoordsSnap = cachedConfirmedMeetingPointCoords

        val mappedPeers = participantsRes
            .filter { dto ->
                val pid = dto.id
                (pid == null || pid != leaderParticipantId) &&
                    dto.userId != myUserId &&
                    !SeparationDetector.isParticipantSoftLeft(dto.vehicleOrStatusLabel)
            }
            .mapIndexed { idx, dto ->
                val pid = dto.id ?: "peer-${dto.userId}-$idx"
                val role = ParticipantRole.entries.firstOrNull { it.name == dto.role }
                    ?: ParticipantRole.MOVING_VEHICLE
                val (cleanPeerVehicle, decodedQuickStatus, decodedQuickStatusEpoch) =
                    SeparationDetector.decodeVehicleAndQuickStatus(dto.vehicleOrStatusLabel, nowEpochSec)
                val locDto = locationsByParticipant[pid]
                val parsedCoords = if (dto.isSharingLocation) {
                    locDto?.coords?.let { GeoSpatialCalculator.parsePostGisEwkt(it) }
                } else {
                    null
                }
                val effectiveCoords = when {
                    role == ParticipantRole.STATIONARY_HOST -> destCoords
                    parsedCoords != null -> parsedCoords
                    else -> currentUserLoc
                }
                val ageSeconds = when {
                    role == ParticipantRole.STATIONARY_HOST -> 0
                    !dto.isSharingLocation -> SeparationDetector.computeSecondsSinceIsoTimestamp(locDto?.updatedAt) ?: 0
                    else -> SeparationDetector.computeSecondsSinceIsoTimestamp(locDto?.updatedAt)
                        ?: if (parsedCoords != null) 0 else 999
                }
                val isStaleSignal = dto.isSharingLocation &&
                    role != ParticipantRole.STATIONARY_HOST &&
                    parsedCoords != null &&
                    ageSeconds > 60
                val speed = if (role == ParticipantRole.STATIONARY_HOST || !dto.isSharingLocation) {
                    0
                } else {
                    locDto?.speedKmh ?: 0
                }
                val peerArrivedDest = role != ParticipantRole.STATIONARY_HOST &&
                    dto.isSharingLocation &&
                    parsedCoords != null &&
                    (
                        decodedQuickStatus == ConvoyQuickStatus.ARRIVED_DESTINATION ||
                            GeoSpatialCalculator.isWithinGeofence(parsedCoords, destCoords)
                        )
                val peerArrivedMp = role != ParticipantRole.STATIONARY_HOST &&
                    dto.isSharingLocation &&
                    parsedCoords != null &&
                    !peerArrivedDest &&
                    confirmedMpCoordsSnap != null &&
                    (
                        decodedQuickStatus == ConvoyQuickStatus.ARRIVED_MEETING_POINT ||
                            decodedQuickStatus == ConvoyQuickStatus.WAITING_AT_POINT ||
                            GeoSpatialCalculator.isWithinGeofence(parsedCoords, confirmedMpCoordsSnap)
                        )
                val resolvedQuickStatus = when {
                    peerArrivedDest -> ConvoyQuickStatus.ARRIVED_DESTINATION
                    peerArrivedMp -> decodedQuickStatus?.takeIf {
                        it == ConvoyQuickStatus.WAITING_AT_POINT || it == ConvoyQuickStatus.ARRIVED_MEETING_POINT
                    } ?: ConvoyQuickStatus.ARRIVED_MEETING_POINT
                    else -> decodedQuickStatus
                }
                val sepCheck = separationByParticipant[pid]
                val distFromLeaderKm = when {
                    !dto.isSharingLocation -> 0.0
                    role == ParticipantRole.STATIONARY_HOST -> {
                        GeoSpatialCalculator.distanceKm(currentUserLoc, destCoords)
                    }
                    sepCheck != null -> {
                        ((sepCheck.distanceMeters / 1000.0) * 10.0).roundToInt() / 10.0
                    }
                    parsedCoords != null -> {
                        GeoSpatialCalculator.distanceKm(currentUserLoc, parsedCoords)
                    }
                    else -> 0.0
                }
                val distToDestKm = if (role == ParticipantRole.STATIONARY_HOST || !dto.isSharingLocation || peerArrivedDest) {
                    0.0
                } else {
                    GeoSpatialCalculator.computeRemainingRouteDistanceKm(
                        point = effectiveCoords,
                        destination = destCoords,
                        routeGeometry = cachedRouteGeometry,
                        isRealRouteGeometry = cachedIsRealRouteGeometry
                    )
                }
                val eta = if (role == ParticipantRole.STATIONARY_HOST || !dto.isSharingLocation || parsedCoords == null || peerArrivedDest) {
                    0
                } else {
                    GeoSpatialCalculator.estimateRoadEtaMinutes(
                        remainingDistanceKm = distToDestKm,
                        currentSpeedKmh = speed,
                        baselineRouteDistanceKm = cachedRouteDistanceKm,
                        baselineRouteDurationMinutes = cachedRouteDurationMinutes
                    )
                }
                val peerBearing = if (role != ParticipantRole.STATIONARY_HOST && dto.isSharingLocation && parsedCoords != null) {
                    val prev = peerLastCoordsAndBearing[pid]
                    val computed = if (prev != null) {
                        GeoSpatialCalculator.computeBearingDegrees(prev.first, parsedCoords)
                    } else {
                        null
                    }
                    val resolvedBearing = computed ?: prev?.second
                    if (prev == null || computed != null) {
                        peerLastCoordsAndBearing[pid] = parsedCoords to resolvedBearing
                    }
                    resolvedBearing
                } else {
                    null
                }
                val isExceeded = if (role == ParticipantRole.STATIONARY_HOST || !dto.isSharingLocation || peerArrivedDest) {
                    false
                } else {
                    sepCheck?.exceededThreshold
                        ?: (parsedCoords != null && GeoSpatialCalculator.isSeparatedBeyondThreshold(currentUserLoc, parsedCoords, remoteMaxKm))
                }
                val offMeters = if (
                    role != ParticipantRole.STATIONARY_HOST &&
                    dto.isSharingLocation &&
                    parsedCoords != null &&
                    !peerArrivedDest &&
                    !peerArrivedMp &&
                    cachedIsRealRouteGeometry &&
                    cachedRouteGeometry.size >= 2
                ) {
                    GeoSpatialCalculator.distanceToPolylineMeters(parsedCoords, cachedRouteGeometry).roundToInt()
                } else {
                    0
                }
                val isOffRoute = !peerArrivedDest && !peerArrivedMp &&
                    (offMeters > GeoSpatialCalculator.DEFAULT_OFF_ROUTE_THRESHOLD_METERS)
                val isSeparatedAny = !peerArrivedDest && (isExceeded || isOffRoute)
                val status = when {
                    role == ParticipantRole.STATIONARY_HOST -> ParticipantStatus.WAITING_AT_DESTINATION
                    isSeparatedAny -> ParticipantStatus.SEPARATED
                    else -> ParticipantStatus.ON_ROUTE
                }
                val colorHex = when {
                    !dto.isSharingLocation -> 0xFF8A94A6
                    peerArrivedDest -> 0xFF10CEAB
                    isSeparatedAny -> 0xFFFF7E10
                    isStaleSignal -> 0xFFFFA726
                    role == ParticipantRole.STATIONARY_HOST -> 0xFF8B5CF6
                    else -> 0xFF38F0FC
                }
                val note = when {
                    role == ParticipantRole.STATIONARY_HOST -> "Parado no destino (acompanhando chegada)"
                    !dto.isSharingLocation -> "Pausou o compartilhamento de localização"
                    parsedCoords == null -> "Conectado na sala • Aguardando sinal GPS"
                    peerArrivedDest -> "Chegou ao destino!"
                    peerArrivedMp -> "No Ponto de Reencontro • Aguardando grupo"
                    isStaleSignal -> {
                        val mins = (ageSeconds / 60).coerceAtLeast(1)
                        "⚠ Sem sinal há $mins min (${ageSeconds}s)"
                    }
                    isOffRoute && isExceeded -> "Fora da rota (${SeparationDetector.formatDistanceBadge(offMeters)}) • Afastado $distFromLeaderKm km"
                    isOffRoute -> "Fora da rota (${SeparationDetector.formatDistanceBadge(offMeters)})"
                    isExceeded -> "Afastou-se $distFromLeaderKm km (Limite: $remoteMaxKm km)"
                    resolvedQuickStatus != null -> "${resolvedQuickStatus.badgeText} • A $distFromLeaderKm km • $speed km/h"
                    else -> "A $distFromLeaderKm km do grupo • $speed km/h"
                }

                Participant(
                    id = pid,
                    displayName = dto.displayName,
                    vehicleLabel = "$cleanPeerVehicle • ${role.label}",
                    role = role,
                    colorHex = colorHex,
                    isCurrentUser = false,
                    isHost = remoteTripDto?.creatorId == dto.userId,
                    location = effectiveCoords,
                    speedKmh = speed,
                    distanceToDestinationKm = distToDestKm,
                    distanceFromLeaderKm = distFromLeaderKm,
                    etaMinutes = eta,
                    lastUpdatedSecondsAgo = ageSeconds,
                    status = status,
                    routeNote = note,
                    isOffRoute = isOffRoute,
                    offRouteDistanceMeters = offMeters,
                    bearingDegrees = peerBearing,
                    quickStatus = resolvedQuickStatus,
                    quickStatusUpdatedEpochSec = decodedQuickStatusEpoch ?: if (peerArrivedDest || peerArrivedMp) nowEpochSec else null,
                    hasArrivedAtMeetingPoint = peerArrivedMp,
                    hasArrivedAtDestination = peerArrivedDest
                )
            }

        cachedRemoteParticipants = mappedPeers
        cachedRemoteAlerts = mappedPeers
            .filter { it.status == ParticipantStatus.SEPARATED }
            .map { sep ->
                val isOnlyOffRoute = sep.isOffRoute && sep.distanceFromLeaderKm <= remoteMaxKm
                val reasonType = if (isOnlyOffRoute) {
                    SeparationReason.OFF_PLANNED_ROUTE
                } else {
                    SeparationReason.DISTANCE_THRESHOLD
                }
                val detectedReason = when {
                    isOnlyOffRoute -> "Saiu ${SeparationDetector.formatDistanceBadge(sep.offRouteDistanceMeters)} da rota"
                    sep.isOffRoute -> "Fora da rota (${SeparationDetector.formatDistanceBadge(sep.offRouteDistanceMeters)}) e a ${sep.distanceFromLeaderKm} km do grupo"
                    else -> "Está a ${sep.distanceFromLeaderKm} km do grupo (limite de $remoteMaxKm km)"
                }
                RouteSeparationAlert(
                    separatedParticipantId = sep.id,
                    separatedParticipantName = sep.displayName,
                    currentDistanceKm = sep.distanceFromLeaderKm,
                    configuredThresholdKm = remoteMaxKm,
                    detectedReason = detectedReason,
                    timestampLabel = "Tempo real",
                    reasonType = reasonType,
                    offRouteMeters = sep.offRouteDistanceMeters
                )
            }
        cachedRemoteAlert = cachedRemoteAlerts.firstOrNull()

        _uiState.update { state ->
            val syncedMeetingName = cachedConfirmedMeetingPointName
                ?: if (remoteTripDto?.selectedMeetingPointId == null && cachedConfirmedMeetingPointId == null) {
                    null
                } else {
                    state.confirmedMeetingPointName
                }
            val updatedState = state.copy(
                maxSeparationDistanceKm = remoteMaxKm,
                confirmedMeetingPointName = syncedMeetingName
            )
            val cleanRemoteOrigin = remoteTripDto?.let {
                SeparationDetector.decodeOriginAndOptionalStop(it.originAddress).first
            } ?: updatedState.currentTrip.originAddress
            updatedState.copy(
                currentTrip = rebuildTripForState(
                    state = updatedState,
                    tripName = remoteTripDto?.name ?: cachedCustomTripName,
                    origin = cleanRemoteOrigin,
                    maxDistKm = remoteMaxKm,
                    userLocation = currentUserLoc
                )
            )
        }
        val latestTrip = _uiState.value.currentTrip
        scheduleMeetingPointEnrichmentIfNeeded(latestTrip)
        scheduleDeviationRoutesRefreshIfNeeded(latestTrip)
        checkAndDispatchSeparationNotification(latestTrip)
        checkAndDispatchConvoySignalNotifications(latestTrip)
    }

    private fun restorePersistedSession() {
        val restored = storageManager.loadRestoredSessionData()
        val activeCodeToKeep = if (SupabaseConfig.isConfigured) {
            storageManager.loadActiveTripSession()?.first
        } else {
            null
        }
        val sanitizedTrips = storageManager.sanitizeStaleLocalActiveTrips(restored.recentTrips, activeCodeToKeep)
        if (sanitizedTrips != restored.recentTrips) {
            storageManager.persistRecentTrips(sanitizedTrips)
        }
        _uiState.update { state ->
            val currentUserLoc = state.currentTrip.participants.firstOrNull()?.location ?: lastKnownUserLocation
            val updatedTrip = rebuildTripForState(
                state = state,
                maxDistKm = restored.maxSeparationKm,
                userDisplayName = "Você (${restored.name})",
                userVehicleName = restored.vehicle,
                userRole = restored.role,
                userLocation = currentUserLoc
            )
            state.copy(
                currentScreen = if (restored.isLoggedIn) AppScreen.HOME else state.currentScreen,
                userName = restored.name,
                userHandle = restored.handle,
                userVehicle = restored.vehicle,
                userEmail = restored.email,
                userRole = restored.role,
                areNotificationsEnabled = restored.notificationsEnabled,
                isDemoModeEnabled = restored.isDemoModeEnabled,
                themeMode = restored.themeMode,
                isVoiceGuidanceEnabled = restored.voiceGuidanceEnabled,
                maxSeparationDistanceKm = restored.maxSeparationKm,
                recentTrips = sanitizedTrips,
                currentTrip = updatedTrip
            )
        }
    }

    fun syncTripHistoryFromRemote() {
        if (!SupabaseConfig.isConfigured) return
        viewModelScope.launch {
            val remoteTrips = tripRepo.getUserTrips(getOrCreateUserId()).getOrNull() ?: return@launch
            val remoteItems = remoteTrips.map { dto ->
                val (cleanOrigin, _) = SeparationDetector.decodeOriginAndOptionalStop(dto.originAddress)
                HistoricalTripItem(
                    id = dto.id ?: dto.inviteCode,
                    dateLabel = storageManager.formatIsoDateToLabel(dto.createdAt),
                    originAddress = cleanOrigin,
                    destinationAddress = dto.destinationName,
                    isCompleted = dto.status == "COMPLETED",
                    inviteCode = dto.inviteCode,
                    status = dto.status,
                    tripName = dto.name
                )
            }
            _uiState.update { state ->
                val merged = storageManager.mergeHistoryEntries(
                    remote = remoteItems,
                    current = state.recentTrips,
                    activeTripId = activeRemoteTripId
                )
                storageManager.persistRecentTrips(merged)
                state.copy(recentTrips = merged)
            }
        }
    }

    private fun syncUserProfileFromRemote() {
        if (!SupabaseConfig.isConfigured) return
        viewModelScope.launch {
            val profile = tripRepo.getUserProfile(getOrCreateUserId()).getOrNull() ?: return@launch
            val cleanName = profile.displayName.trim().ifBlank { return@launch }
            val cleanVehicle = profile.vehicleLabel.trim().ifBlank { _uiState.value.userVehicle }
            val cleanRole = ParticipantRole.entries.firstOrNull { it.name == profile.defaultRole }
                ?: _uiState.value.userRole

            storageManager.persistProfileFields(cleanName, cleanName, cleanVehicle, cleanRole)
            _uiState.update { state ->
                state.copy(
                    userName = cleanName,
                    userHandle = cleanName,
                    userVehicle = cleanVehicle,
                    userRole = cleanRole,
                    currentTrip = rebuildTripForState(
                        state = state,
                        userDisplayName = "Você ($cleanName)",
                        userVehicleName = cleanVehicle,
                        userRole = cleanRole,
                        userLocation = state.currentTrip.participants.firstOrNull()?.location ?: lastKnownUserLocation
                    )
                )
            }
        }
    }

    private fun observeAuthSessionStatus() {
        authSessionJob?.cancel()
        if (!SupabaseConfig.isConfigured) return

        authSessionJob = viewModelScope.launch {
            authRepo.sessionStatus.collect { status ->
                if (!SupabaseConfig.isConfigured) return@collect
                if (status is SessionStatus.Authenticated) {
                    val user = status.session.user
                    val current = _uiState.value
                    val email = user?.email.orEmpty().ifBlank { current.userEmail }
                    val fallbackName = email.substringBefore("@").ifBlank { current.userName }
                    val name = metadataValue(user, "display_name")
                        ?: metadataValue(user, "full_name")
                        ?: metadataValue(user, "name")
                        ?: fallbackName
                    val vehicle = metadataValue(user, "vehicle_label") ?: current.userVehicle
                    val role = metadataValue(user, "user_role")
                        ?.let { raw -> ParticipantRole.entries.firstOrNull { it.name == raw } }
                        ?: current.userRole

                    storageManager.persistSession(name, name, vehicle, email, role)
                    _uiState.update { state ->
                        val nextScreen = if (
                            state.currentScreen == AppScreen.WELCOME ||
                            state.currentScreen == AppScreen.LOGIN ||
                            state.currentScreen == AppScreen.REGISTER
                        ) {
                            AppScreen.HOME
                        } else {
                            state.currentScreen
                        }
                        val currentUserLoc = state.currentTrip.participants.firstOrNull()?.location
                            ?: lastKnownUserLocation
                        val updatedTrip = rebuildTripForState(
                            state = state,
                            userDisplayName = "Você ($name)",
                            userVehicleName = vehicle,
                            userRole = role,
                            userLocation = currentUserLoc
                        )
                        state.copy(
                            isAuthLoading = false,
                            authErrorMessage = null,
                            authInfoMessage = null,
                            userName = name,
                            userHandle = name,
                            userVehicle = vehicle,
                            userEmail = email,
                            userRole = role,
                            currentScreen = nextScreen,
                            currentTrip = updatedTrip
                        )
                    }
                }
            }
        }
    }

    private suspend fun uploadLocationPayload(payload: UploadLocationPayload) {
        if (!SupabaseConfig.isConfigured) return
        tripRepo.updateLocation(
            ParticipantLocationDto(
                participantId = payload.participantId,
                tripId = payload.tripId,
                coords = GeoSpatialCalculator.toPostGisEwkt(payload.coords),
                speedKmh = payload.speedKmh,
                isSeparated = false
            )
        )
    }

    private fun startRealtimeLocationAndGeospatialLoop() {
        viewModelScope.launch {
            var lastUploadMark: TimeMark? = null
            pendingUploadLocation
                .filterNotNull()
                .collect { payload ->
                    if (payload.tripId != activeRemoteTripId || payload.participantId != activeRemoteParticipantId) {
                        return@collect
                    }
                    if (!_uiState.value.isSharingLocation) return@collect

                    val elapsedMs = lastUploadMark?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
                    if (!payload.immediate && elapsedMs < 1500L) {
                        delay((1500L - elapsedMs).coerceAtLeast(50L))
                        val latest = pendingUploadLocation.value
                        if (
                            latest != null &&
                            latest.tripId == activeRemoteTripId &&
                            latest.participantId == activeRemoteParticipantId &&
                            _uiState.value.isSharingLocation
                        ) {
                            uploadLocationPayload(latest)
                            lastUploadMark = TimeSource.Monotonic.markNow()
                        }
                        return@collect
                    }

                    uploadLocationPayload(payload)
                    lastUploadMark = TimeSource.Monotonic.markNow()
                }
        }

        viewModelScope.launch {
            locationTracker.observeLocationUpdates(intervalMs = 750L).collect { sample ->
                telemetryTick++
                val currentState = _uiState.value
                val sampleCoords = sample.coordinates
                val hasRealHardwareFix = sample.isHardwareGps && sampleCoords != null
                if (sample.isHardwareGps && sampleCoords != null) {
                    hasHardwareGpsFix = true
                    lastHardwareFixMark = TimeSource.Monotonic.markNow()
                    val anchorForBearing = lastBearingAnchorLocation ?: lastKnownUserLocation
                    val computedBearing = if (sample.bearingDegrees != null && sample.speedKmh >= 3) {
                        sample.bearingDegrees
                    } else {
                        GeoSpatialCalculator.computeBearingDegrees(anchorForBearing, sampleCoords)
                    }
                    if (computedBearing != null) {
                        lastKnownBearingDegrees = computedBearing
                        lastBearingAnchorLocation = sampleCoords
                    } else if (lastBearingAnchorLocation == null) {
                        lastBearingAnchorLocation = sampleCoords
                    }
                    lastKnownUserLocation = sampleCoords
                    lastKnownSpeedKmh = sample.speedKmh
                }

                val effectiveCoords = if (currentState.isSimulatingSeparation && currentState.userRole != ParticipantRole.STATIONARY_HOST) {
                    val anchor = if (hasRealHardwareFix || hasHardwareGpsFix) {
                        lastKnownUserLocation
                    } else if (currentState.currentTrip.inviteCode.isNotBlank()) {
                        cachedOriginCoords
                    } else {
                        lastKnownUserLocation
                    }
                    SeparationDetector.computeSimulatedDeviationPoint(
                        anchor = anchor,
                        maxDistKm = currentState.maxSeparationDistanceKm
                    )
                } else if (hasRealHardwareFix && sampleCoords != null) {
                    sampleCoords
                } else if (currentState.currentTrip.inviteCode.isNotBlank() && !hasHardwareGpsFix) {
                    cachedOriginCoords
                } else {
                    sampleCoords ?: lastKnownUserLocation
                }
                val effectiveSpeed = if (currentState.isSimulatingSeparation && currentState.userRole != ParticipantRole.STATIONARY_HOST) {
                    78
                } else if (hasRealHardwareFix) {
                    sample.speedKmh
                } else {
                    0
                }

                if (currentState.currentTrip.inviteCode.isBlank() && activeRemoteTripId == null) {
                    _uiState.update { state ->
                        val updatedIdle = state.copy(
                            isLocationPermissionGranted = sample.status != GpsSignalStatus.PERMISSION_DENIED,
                            isHardwareGpsActive = sample.isHardwareGps,
                            gpsStatus = sample.status
                        )
                        updatedIdle.copy(currentTrip = buildIdleTrip(updatedIdle))
                    }
                } else if (currentState.isSharingLocation) {
                    val simWave = ((telemetryTick % 10) - 5) * 0.15
                    val updatedTrip = rebuildTripForState(
                        state = currentState,
                        userLocation = effectiveCoords,
                        userSpeedKmh = effectiveSpeed,
                        simOffsetProgress = simWave
                    )

                    _uiState.update { state ->
                        state.copy(
                            isLocationPermissionGranted = sample.status != GpsSignalStatus.PERMISSION_DENIED,
                            isHardwareGpsActive = sample.isHardwareGps,
                            gpsStatus = sample.status,
                            currentTrip = updatedTrip
                        )
                    }
                    scheduleMeetingPointEnrichmentIfNeeded(updatedTrip)
                    scheduleDeviationRoutesRefreshIfNeeded(updatedTrip)
                    checkAndDispatchSeparationNotification(updatedTrip)
                    checkAndDispatchConvoySignalNotifications(updatedTrip)
                    refreshLiveNavigationIfActive(effectiveCoords, effectiveSpeed)
                } else {
                    _uiState.update { state ->
                        state.copy(
                            isLocationPermissionGranted = sample.status != GpsSignalStatus.PERMISSION_DENIED,
                            isHardwareGpsActive = sample.isHardwareGps,
                            gpsStatus = sample.status
                        )
                    }
                    refreshLiveNavigationIfActive(effectiveCoords, effectiveSpeed)
                }

                if (sample.isHardwareGps && sampleCoords != null && !hasReverseGeocodedInitialGps) {
                    hasReverseGeocodedInitialGps = true
                    viewModelScope.launch {
                        val gpsOriginAddress = routeSearchService.reverseGeocode(sampleCoords)
                        lastReverseGeocodedAddress = gpsOriginAddress
                        if (_uiState.value.currentTrip.inviteCode.isBlank() && activeRemoteTripId == null) {
                            cachedOriginCoords = sampleCoords
                        }
                        _uiState.update { st ->
                            val draftWithOrigin = st.routeDraft?.let { draft ->
                                if (draft.origin.isBlank()) draft.copy(origin = gpsOriginAddress) else draft
                            }
                            if (st.currentTrip.inviteCode.isNotBlank() && st.currentTrip.originAddress.isBlank()) {
                                st.copy(
                                    routeDraft = draftWithOrigin,
                                    currentTrip = rebuildTripForState(
                                        state = st,
                                        origin = gpsOriginAddress,
                                        userLocation = sampleCoords,
                                        userSpeedKmh = sample.speedKmh
                                    )
                                )
                            } else {
                                st.copy(routeDraft = draftWithOrigin)
                            }
                        }
                        val currentTripSnap = _uiState.value.currentTrip
                        if (currentTripSnap.inviteCode.isNotBlank() &&
                            currentTripSnap.originAddress == gpsOriginAddress &&
                            currentTripSnap.destinationAddress.isNotBlank()
                        ) {
                            refreshRouteGeometry(
                                originText = gpsOriginAddress,
                                destinationText = currentTripSnap.destinationAddress,
                                extraStopText = cachedStopAddress
                            )
                        }
                    }
                }

                val remoteTripId = activeRemoteTripId
                val remotePartId = activeRemoteParticipantId
                if (hasRealHardwareFix && sampleCoords != null && sample.accuracyMeters <= 250f &&
                    currentState.currentTrip.inviteCode.isNotBlank() &&
                    currentState.userRole != ParticipantRole.STATIONARY_HOST &&
                    currentState.isSharingLocation
                ) {
                    val activeTripId = currentState.currentTrip.id
                    if (GeoSpatialCalculator.isWithinGeofence(sampleCoords, cachedDestCoords)) {
                        if (autoNotifiedOwnDestinationArrivalTripId != activeTripId) {
                            autoNotifiedOwnDestinationArrivalTripId = activeTripId
                            sendQuickConvoyStatus(
                                status = ConvoyQuickStatus.ARRIVED_DESTINATION,
                                isAutomaticGeofence = true
                            )
                        }
                    } else {
                        val mpCoords = cachedConfirmedMeetingPointCoords
                        val mpId = cachedConfirmedMeetingPointId
                        if (mpCoords != null && mpId != null) {
                            if (GeoSpatialCalculator.isWithinGeofence(sampleCoords, mpCoords)) {
                                if (autoNotifiedOwnMeetingArrivalId != mpId) {
                                    autoNotifiedOwnMeetingArrivalId = mpId
                                    sendQuickConvoyStatus(
                                        status = ConvoyQuickStatus.ARRIVED_MEETING_POINT,
                                        isAutomaticGeofence = true
                                    )
                                }
                            } else if (
                                autoNotifiedOwnMeetingArrivalId == mpId &&
                                GeoSpatialCalculator.exactDistanceMeters(sampleCoords, mpCoords) >
                                    GeoSpatialCalculator.ARRIVAL_EXIT_HYSTERESIS_METERS &&
                                currentUserQuickStatus == ConvoyQuickStatus.ARRIVED_MEETING_POINT
                            ) {
                                sendQuickConvoyStatus(
                                    status = ConvoyQuickStatus.ON_THE_WAY,
                                    isAutomaticGeofence = true
                                )
                            }
                        }
                    }
                }
                if (SupabaseConfig.isConfigured && remoteTripId != null && remotePartId != null && currentState.isSharingLocation) {
                    val uploadCoords = when {
                        currentState.userRole == ParticipantRole.STATIONARY_HOST -> cachedDestCoords
                        currentState.isSimulatingSeparation -> effectiveCoords
                        hasRealHardwareFix && (sample.accuracyMeters <= 0f || sample.accuracyMeters <= 5000f) -> sampleCoords
                        else -> null
                    }
                    if (uploadCoords != null) {
                        val uploadSpeed = if (currentState.userRole == ParticipantRole.STATIONARY_HOST) 0 else effectiveSpeed
                        pendingUploadLocation.value = UploadLocationPayload(
                            tripId = remoteTripId,
                            participantId = remotePartId,
                            coords = uploadCoords,
                            speedKmh = uploadSpeed,
                            immediate = false
                        )
                    }
                }
            }
        }

        // Keep-alive honesto: só renova no servidor quando há GPS recente (<= 45s) ou em modo simulado/anfitrião parado
        viewModelScope.launch {
            while (true) {
                delay(20_000L)
                val remoteTripId = activeRemoteTripId
                val remotePartId = activeRemoteParticipantId
                val currentState = _uiState.value
                if (currentState.currentTrip.inviteCode.isNotBlank()) {
                    _uiState.update { st ->
                        st.copy(
                            currentTrip = rebuildTripForState(
                                state = st,
                                userLocation = currentEffectiveUserLocation(st)
                            )
                        )
                    }
                }
                val latestFixAgeSeconds = lastHardwareFixMark?.elapsedNow()?.inWholeSeconds ?: Long.MAX_VALUE
                val hasFreshHardwareFix = hasHardwareGpsFix && latestFixAgeSeconds <= 45L
                if (SupabaseConfig.isConfigured && remoteTripId != null && remotePartId != null && currentState.isSharingLocation) {
                    val heartbeatCoords = when {
                        currentState.userRole == ParticipantRole.STATIONARY_HOST -> cachedDestCoords
                        currentState.isSimulatingSeparation -> currentEffectiveUserLocation(currentState)
                        hasFreshHardwareFix -> lastKnownUserLocation
                        else -> null
                    }
                    if (heartbeatCoords != null) {
                        val heartbeatSpeed = if (currentState.userRole == ParticipantRole.STATIONARY_HOST) {
                            0
                        } else {
                            currentEffectiveSpeedKmh(currentState)
                        }
                        pendingUploadLocation.value = UploadLocationPayload(
                            tripId = remoteTripId,
                            participantId = remotePartId,
                            coords = heartbeatCoords,
                            speedKmh = heartbeatSpeed,
                            immediate = true
                        )
                    }
                }
            }
        }
    }

    fun navigateTo(screen: AppScreen) {
        val targetScreen = if (screen == AppScreen.SHARED_MAP && _uiState.value.currentTrip.inviteCode.isBlank()) {
            AppScreen.CONFIRM_ROUTE
        } else {
            screen
        }
        _uiState.update {
            it.copy(
                currentScreen = targetScreen,
                authErrorMessage = null,
                authInfoMessage = null,
                roomOperationError = null
            )
        }
    }

    fun handleBackPress(): Boolean {
        return when (_uiState.value.currentScreen) {
            AppScreen.LOGIN, AppScreen.REGISTER -> {
                navigateTo(AppScreen.WELCOME)
                true
            }
            AppScreen.CONFIRM_ROUTE,
            AppScreen.JOIN_CODE,
            AppScreen.ROOM_CREATED,
            AppScreen.SHARED_MAP,
            AppScreen.HISTORY,
            AppScreen.SETTINGS,
            AppScreen.PROFILE -> {
                navigateTo(AppScreen.HOME)
                true
            }
            AppScreen.WELCOME, AppScreen.HOME -> false
        }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authErrorMessage = null, authInfoMessage = null) }
    }

    fun clearRoomError() {
        _uiState.update { it.copy(roomOperationError = null) }
    }

    fun requestLocationPermission() {
        locationTracker.requestPermission()
    }

    fun loginWithEmail(emailInput: String, passwordInput: String) {
        val cleanEmail = emailInput.trim()
        if (!isValidEmail(cleanEmail)) {
            _uiState.update {
                it.copy(
                    authErrorMessage = "Digite um e-mail válido (ex: nome@dominio.com).",
                    authInfoMessage = null
                )
            }
            return
        }
        if (passwordInput.length < 6) {
            _uiState.update {
                it.copy(
                    authErrorMessage = "A senha deve ter pelo menos 6 caracteres.",
                    authInfoMessage = null
                )
            }
            return
        }

        val cleanUser = cleanEmail.substringBefore("@").ifBlank { "Viajante" }

        if (!SupabaseConfig.isConfigured) {
            val current = _uiState.value
            storageManager.persistSession(cleanUser, cleanUser, current.userVehicle, cleanEmail, current.userRole)
            _uiState.update {
                it.copy(
                    authErrorMessage = null,
                    authInfoMessage = null,
                    userName = cleanUser,
                    userHandle = cleanUser,
                    userEmail = cleanEmail,
                    currentScreen = AppScreen.HOME
                )
            }
            return
        }

        _uiState.update { it.copy(isAuthLoading = true, authErrorMessage = null, authInfoMessage = null) }
        viewModelScope.launch {
            val result = authRepo.signInWithEmail(cleanEmail, passwordInput)
            result.onSuccess { user ->
                val current = _uiState.value
                val metaName = metadataValue(user, "display_name") ?: cleanUser
                val metaVehicle = metadataValue(user, "vehicle_label") ?: current.userVehicle
                val metaRole = metadataValue(user, "user_role")
                    ?.let { raw -> ParticipantRole.entries.firstOrNull { it.name == raw } }
                    ?: current.userRole
                storageManager.persistSession(metaName, metaName, metaVehicle, cleanEmail, metaRole)
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authErrorMessage = null,
                        authInfoMessage = null,
                        userName = metaName,
                        userHandle = metaName,
                        userVehicle = metaVehicle,
                        userEmail = cleanEmail,
                        userRole = metaRole,
                        currentScreen = AppScreen.HOME
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authErrorMessage = err.message ?: "Erro ao entrar na conta"
                    )
                }
            }
        }
    }

    fun registerWithEmail(nameInput: String, emailInput: String, vehicleInput: String, passwordInput: String) {
        val cleanName = nameInput.trim()
        val cleanEmail = emailInput.trim()
        val cleanVehicle = vehicleInput.trim().ifBlank { "Meu Veículo" }

        if (cleanName.isBlank()) {
            _uiState.update {
                it.copy(
                    authErrorMessage = "Informe seu nome para continuar o cadastro.",
                    authInfoMessage = null
                )
            }
            return
        }
        if (!isValidEmail(cleanEmail)) {
            _uiState.update {
                it.copy(
                    authErrorMessage = "Digite um e-mail válido (ex: nome@dominio.com).",
                    authInfoMessage = null
                )
            }
            return
        }
        if (passwordInput.length < 6) {
            _uiState.update {
                it.copy(
                    authErrorMessage = "A senha deve ter pelo menos 6 caracteres.",
                    authInfoMessage = null
                )
            }
            return
        }

        if (!SupabaseConfig.isConfigured) {
            storageManager.persistSession(cleanName, cleanName, cleanVehicle, cleanEmail, _uiState.value.userRole)
            _uiState.update { it.copy(userEmail = cleanEmail, authErrorMessage = null, authInfoMessage = null) }
            updateProfile(cleanName, cleanVehicle, _uiState.value.userRole)
            navigateTo(AppScreen.HOME)
            return
        }

        _uiState.update { it.copy(isAuthLoading = true, authErrorMessage = null, authInfoMessage = null) }
        viewModelScope.launch {
            val result = authRepo.signUpWithEmail(cleanEmail, passwordInput, cleanName, cleanVehicle)
            result.onSuccess {
                val role = _uiState.value.userRole
                storageManager.persistSession(cleanName, cleanName, cleanVehicle, cleanEmail, role)
                authRepo.currentUser?.id?.let { uid ->
                    tripRepo.upsertUserProfile(
                        UserProfileDto(
                            userId = uid,
                            displayName = cleanName,
                            vehicleLabel = cleanVehicle,
                            defaultRole = role.name
                        )
                    )
                }
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authErrorMessage = null,
                        authInfoMessage = null,
                        userName = cleanName,
                        userHandle = cleanName,
                        userVehicle = cleanVehicle,
                        userEmail = cleanEmail,
                        currentScreen = AppScreen.HOME
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authErrorMessage = err.message ?: "Erro ao criar conta no Supabase"
                    )
                }
            }
        }
    }

    fun loginWithGoogle() {
        if (!SupabaseConfig.isConfigured) {
            _uiState.update {
                it.copy(
                    authErrorMessage = "Conecte o Supabase nas Configurações (após entrar com e-mail local) para autenticar com Google OAuth.",
                    authInfoMessage = null
                )
            }
            return
        }

        _uiState.update { it.copy(isAuthLoading = true, authErrorMessage = null, authInfoMessage = null) }
        viewModelScope.launch {
            val result = authRepo.signInWithGoogle()
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authInfoMessage = "Conclua o login com Google na janela aberta para entrar."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authErrorMessage = err.message ?: "Erro ao iniciar login com o Google"
                    )
                }
            }
        }
    }

    fun resetPassword(emailInput: String) {
        val cleanEmail = emailInput.trim()
        if (!isValidEmail(cleanEmail)) {
            _uiState.update {
                it.copy(
                    authErrorMessage = "Digite um e-mail válido para recuperar a senha.",
                    authInfoMessage = null
                )
            }
            return
        }

        if (!SupabaseConfig.isConfigured) {
            _uiState.update {
                it.copy(
                    authErrorMessage = "Conecte o Supabase nas Configurações para enviar o e-mail de redefinição.",
                    authInfoMessage = null
                )
            }
            return
        }

        _uiState.update { it.copy(isAuthLoading = true, authErrorMessage = null, authInfoMessage = null) }
        viewModelScope.launch {
            val result = authRepo.sendPasswordResetEmail(cleanEmail)
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authInfoMessage = "Enviamos um link de redefinição de senha para $cleanEmail."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authErrorMessage = err.message ?: "Erro ao enviar e-mail de recuperação"
                    )
                }
            }
        }
    }

    fun logoutUser() {
        storageManager.clearPersistedSession()
        stopRoomRealtimeSubscription()
        val previousPartId = activeRemoteParticipantId
        activeRemoteTripId = null
        activeRemoteParticipantId = null
        clearRoomSyncCaches()
        cachedStopAddress = null
        cachedStopCoords = null
        cachedRouteGeometry = emptyList()
        cachedIsRealRouteGeometry = false
        cachedRouteDistanceKm = 0.0
        cachedRouteDurationMinutes = 0
        cachedOriginCoords = if (hasHardwareGpsFix) lastKnownUserLocation else DEFAULT_MAP_ANCHOR_ORIGIN
        cachedDestCoords = DEFAULT_MAP_ANCHOR_DEST

        if (SupabaseConfig.isConfigured) {
            viewModelScope.launch {
                if (!previousPartId.isNullOrBlank()) {
                    tripRepo.deleteParticipantLocation(previousPartId)
                }
                softLeaveRemoteParticipantIfNeeded(previousPartId)
                authRepo.signOut()
            }
        }

        _uiState.update { state ->
            val resetTrip = SeparationDetector.buildTripState(
                origin = "",
                destination = "",
                inviteCode = "",
                maxDistKm = state.maxSeparationDistanceKm,
                isSeparated = false,
                userDisplayName = "Você",
                userVehicleName = "Meu Veículo",
                userRole = ParticipantRole.MOVING_VEHICLE,
                userLocation = lastKnownUserLocation,
                userSpeedKmh = 0,
                originCoords = lastKnownUserLocation,
                destinationCoords = DEFAULT_MAP_ANCHOR_DEST,
                confirmedMeetingPointId = null
            )
            state.copy(
                currentScreen = AppScreen.WELCOME,
                userName = "Viajante",
                userHandle = "Viajante",
                userVehicle = "Meu Veículo",
                userEmail = "",
                userRole = ParticipantRole.MOVING_VEHICLE,
                isAuthLoading = false,
                authErrorMessage = null,
                authInfoMessage = null,
                isSimulatingSeparation = false,
                confirmedMeetingPointName = null,
                routeDraft = null,
                recentTrips = emptyList(),
                currentTrip = resetTrip
            )
        }
    }

    fun updateSupabaseCredentials(url: String, key: String) {
        SupabaseConfig.updateCredentials(url, key)
        _uiState.update {
            it.copy(
                isSupabaseConnected = SupabaseConfig.isConfigured,
                supabaseProjectUrl = SupabaseConfig.supabaseUrl
            )
        }
        observeAuthSessionStatus()
    }

    fun loginUser(usernameInput: String) {
        val clean = usernameInput.trim().ifBlank { "Viajante" }
        val current = _uiState.value
        storageManager.persistSession(clean, clean, current.userVehicle, current.userEmail, current.userRole)
        _uiState.update {
            it.copy(
                userName = clean,
                userHandle = clean,
                authErrorMessage = null,
                authInfoMessage = null,
                currentScreen = AppScreen.HOME
            )
        }
    }

    fun quickGuestLogin(nameInput: String, vehicleInput: String) {
        val cleanName = nameInput.trim().ifBlank { "Viajante" }
        val cleanVehicle = vehicleInput.trim().ifBlank { "Meu Veículo" }
        val role = _uiState.value.userRole

        if (!SupabaseConfig.isConfigured) {
            storageManager.persistSession(cleanName, cleanName, cleanVehicle, "", role)
            _uiState.update {
                it.copy(
                    isAuthLoading = false,
                    authErrorMessage = null,
                    authInfoMessage = null,
                    userName = cleanName,
                    userHandle = cleanName,
                    userVehicle = cleanVehicle,
                    userEmail = "",
                    currentScreen = AppScreen.HOME
                )
            }
            return
        }

        _uiState.update { it.copy(isAuthLoading = true, authErrorMessage = null, authInfoMessage = null) }
        viewModelScope.launch {
            val authUser = authRepo.ensureAuthenticatedUser().getOrElse { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authErrorMessage = err.message ?: "Erro ao conectar no Supabase para entrada rápida."
                    )
                }
                return@launch
            }

            storageManager.persistSession(cleanName, cleanName, cleanVehicle, "", role)
            tripRepo.upsertUserProfile(
                UserProfileDto(
                    userId = authUser.id,
                    displayName = cleanName,
                    vehicleLabel = cleanVehicle,
                    defaultRole = role.name
                )
            )
            authRepo.updateUserMetadata(cleanName, cleanVehicle, role.name)

            _uiState.update {
                it.copy(
                    isAuthLoading = false,
                    authErrorMessage = null,
                    authInfoMessage = null,
                    userName = cleanName,
                    userHandle = cleanName,
                    userVehicle = cleanVehicle,
                    userEmail = "",
                    currentScreen = AppScreen.HOME
                )
            }
        }
    }

    fun confirmDestinationAndGenerateRoom(
        origin: String,
        destination: String,
        maxDistanceKm: Double,
        role: ParticipantRole,
        extraStop: String? = null,
        customTripName: String? = null,
        explicitOriginCoords: LatLng? = null,
        explicitDestCoords: LatLng? = null,
        explicitStopCoords: LatLng? = null
    ) {
        val cleanDest = destination.trim()
        if (cleanDest.isBlank()) {
            _uiState.update {
                it.copy(
                    isRoomOperationLoading = false,
                    roomOperationError = "Informe um destino para criar a viagem."
                )
            }
            return
        }

        val resolvedTripName = customTripName?.trim()?.takeIf { it.isNotBlank() } ?: "Rota até $cleanDest"
        val cleanStop = extraStop?.trim()?.takeIf { it.isNotBlank() }
        val previousPartId = activeRemoteParticipantId
        val code = TripRemoteRepository.generateInviteCode()

        _uiState.update {
            it.copy(
                isRoomOperationLoading = true,
                roomOperationError = null
            )
        }

        viewModelScope.launch {
            val searchProximity = if (hasHardwareGpsFix) lastKnownUserLocation else null
            val resolvedDest = explicitDestCoords
                ?: routeSearchService.tryResolveCoordinatesAsync(cleanDest, proximity = searchProximity)
            if (resolvedDest == null) {
                _uiState.update {
                    it.copy(
                        isRoomOperationLoading = false,
                        roomOperationError = "Não encontramos o endereço de destino \"$cleanDest\". Selecione uma sugestão da lista ou inclua a cidade."
                    )
                }
                return@launch
            }

            val isOriginPlaceholder = routeSearchService.isCurrentLocationPlaceholder(origin)
            var resolvedOriginLabel = origin.trim()
            val resolvedOrigin = when {
                explicitOriginCoords != null -> {
                    if (isOriginPlaceholder) {
                        resolvedOriginLabel = lastReverseGeocodedAddress.ifBlank { "Minha localização atual" }
                    }
                    explicitOriginCoords
                }
                !isOriginPlaceholder -> {
                    routeSearchService.tryResolveCoordinatesAsync(resolvedOriginLabel, proximity = resolvedDest)
                        ?: run {
                            _uiState.update {
                                it.copy(
                                    isRoomOperationLoading = false,
                                    roomOperationError = "Não encontramos o endereço de origem \"$resolvedOriginLabel\". Escolha uma sugestão ou limpe o campo para usar o GPS."
                                )
                            }
                            return@launch
                        }
                }
                hasHardwareGpsFix -> {
                    resolvedOriginLabel = lastReverseGeocodedAddress.ifBlank { "Minha localização atual" }
                    lastKnownUserLocation
                }
                GeoSpatialCalculator.distanceKm(DEFAULT_MAP_ANCHOR_ORIGIN, resolvedDest) <= 150.0 -> {
                    resolvedOriginLabel = "Maceió, AL"
                    DEFAULT_MAP_ANCHOR_ORIGIN
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            isRoomOperationLoading = false,
                            roomOperationError = "Sem sinal de GPS ativo: informe também o endereço de Origem."
                        )
                    }
                    return@launch
                }
            }
            val cleanOrigin = resolvedOriginLabel.ifBlank { "Minha localização atual" }

            val resolvedStop = if (cleanStop != null) {
                explicitStopCoords ?: routeSearchService.tryResolveCoordinatesAsync(cleanStop, proximity = resolvedDest)
                    ?: run {
                        _uiState.update {
                            it.copy(
                                isRoomOperationLoading = false,
                                roomOperationError = "Não encontramos a parada intermediária \"$cleanStop\". Selecione uma sugestão da lista."
                            )
                        }
                        return@launch
                    }
            } else {
                null
            }

            routeSearchService.registerKnownPlace(cleanOrigin, resolvedOrigin)
            routeSearchService.registerKnownPlace(cleanDest, resolvedDest)
            if (cleanStop != null && resolvedStop != null) {
                routeSearchService.registerKnownPlace(cleanStop, resolvedStop)
            }

            val metrics = routeSearchService.calculateRouteByCoordinates(
                originCoords = resolvedOrigin,
                destCoords = resolvedDest,
                stopCoords = resolvedStop,
                stopAddress = cleanStop
            )

            if (SupabaseConfig.isConfigured) {
                val authUser = authRepo.ensureAuthenticatedUser().getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            isRoomOperationLoading = false,
                            roomOperationError = err.message ?: "Erro de autenticação no Supabase."
                        )
                    }
                    return@launch
                }

                val stateSnapshot = _uiState.value
                val createdTrip = tripRepo.createTripWithRetry(
                    TripDto(
                        inviteCode = code,
                        name = resolvedTripName,
                        originAddress = SeparationDetector.encodeOriginWithOptionalStop(cleanOrigin, cleanStop),
                        destinationName = cleanDest,
                        destinationPoint = GeoSpatialCalculator.toPostGisEwkt(metrics.destinationCoordinates),
                        maxSeparationMeters = maxDistanceKm * 1000.0,
                        creatorId = authUser.id
                    )
                ).getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            isRoomOperationLoading = false,
                            roomOperationError = err.message ?: "Não foi possível criar a sala no Supabase."
                        )
                    }
                    return@launch
                }

                val createdTripId = createdTrip.id
                if (createdTripId == null) {
                    _uiState.update {
                        it.copy(
                            isRoomOperationLoading = false,
                            roomOperationError = "O servidor não retornou o ID da sala criada."
                        )
                    }
                    return@launch
                }

                val joinedPart = tripRepo.joinTrip(
                    ParticipantDto(
                        tripId = createdTripId,
                        userId = authUser.id,
                        displayName = stateSnapshot.userName,
                        vehicleOrStatusLabel = stateSnapshot.userVehicle,
                        role = role.name
                    )
                ).getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            isRoomOperationLoading = false,
                            roomOperationError = err.message ?: "Sala criada, mas não foi possível registrar sua participação."
                        )
                    }
                    return@launch
                }

                softLeaveRemoteParticipantIfNeeded(previousPartId)
                stopRoomRealtimeSubscription()
                clearRoomSyncCaches()
                activeRemoteTripId = createdTripId
                activeRemoteParticipantId = joinedPart.id
                cachedCustomTripName = resolvedTripName
                cachedOriginCoords = metrics.originCoordinates
                cachedDestCoords = metrics.destinationCoordinates
                cachedStopAddress = metrics.intermediateStopAddress ?: cleanStop
                cachedStopCoords = metrics.intermediateStopCoordinates ?: resolvedStop
                cachedRouteGeometry = metrics.routeGeometry
                cachedIsRealRouteGeometry = metrics.isRealRoadGeometry
                cachedRouteDistanceKm = metrics.distanceKm
                cachedRouteDurationMinutes = metrics.durationMinutes

                val effectiveUserLoc = if (hasHardwareGpsFix) lastKnownUserLocation else cachedOriginCoords

                _uiState.update { st ->
                    val confirmedCode = createdTrip.inviteCode
                    storageManager.unDismissHistoryEntry(tripId = createdTripId, inviteCode = confirmedCode)
                    storageManager.saveActiveTripSession(confirmedCode, role)
                    val historyItem = HistoricalTripItem(
                        id = createdTripId,
                        dateLabel = storageManager.formatIsoDateToLabel(createdTrip.createdAt),
                        originAddress = cleanOrigin,
                        destinationAddress = cleanDest,
                        isCompleted = false,
                        inviteCode = confirmedCode,
                        status = "ACTIVE",
                        tripName = resolvedTripName
                    )
                    val sanitizedHistory = storageManager.sanitizeStaleLocalActiveTrips(st.recentTrips, confirmedCode)
                    val updatedHistory = storageManager.upsertHistoryEntry(sanitizedHistory, historyItem, moveToTop = true)
                    storageManager.persistRecentTrips(updatedHistory)
                    st.copy(
                        userRole = role,
                        maxSeparationDistanceKm = maxDistanceKm,
                        confirmedMeetingPointName = null,
                        isSimulatingSeparation = false,
                        isRoomOperationLoading = false,
                        roomOperationError = null,
                        isCurrentUserTripHost = true,
                        routeDraft = null,
                        recentTrips = updatedHistory,
                        currentTrip = SeparationDetector.buildTripState(
                            tripId = createdTripId,
                            tripName = resolvedTripName,
                            origin = cleanOrigin,
                            destination = cleanDest,
                            inviteCode = confirmedCode,
                            maxDistKm = maxDistanceKm,
                            isSeparated = false,
                            userDisplayName = "Você (${st.userName})",
                            userVehicleName = st.userVehicle,
                            userRole = role,
                            userLocation = effectiveUserLoc,
                            userSpeedKmh = if (hasHardwareGpsFix) lastKnownSpeedKmh else 0,
                            originCoords = cachedOriginCoords,
                            destinationCoords = cachedDestCoords,
                            intermediateStopAddress = cachedStopAddress,
                            intermediateStopCoords = cachedStopCoords,
                            routeGeometry = cachedRouteGeometry,
                            isRealRouteGeometry = cachedIsRealRouteGeometry,
                            userBearingDegrees = lastKnownBearingDegrees,
                            plannedRouteDistanceKm = cachedRouteDistanceKm,
                            plannedRouteDurationMinutes = cachedRouteDurationMinutes
                        ),
                        currentScreen = AppScreen.ROOM_CREATED
                    )
                }

                val joinedId = joinedPart.id
                if (joinedId != null) {
                    val initialCoords = when {
                        !_uiState.value.isSharingLocation -> null
                        role == ParticipantRole.STATIONARY_HOST -> cachedDestCoords
                        hasHardwareGpsFix -> lastKnownUserLocation
                        else -> cachedOriginCoords
                    }
                    if (!_uiState.value.isSharingLocation) {
                        tripRepo.setParticipantSharingLocation(joinedId, false)
                    } else if (initialCoords != null) {
                        uploadLocationPayload(
                            UploadLocationPayload(
                                tripId = createdTripId,
                                participantId = joinedId,
                                coords = initialCoords,
                                speedKmh = if (role == ParticipantRole.STATIONARY_HOST || !hasHardwareGpsFix) 0 else lastKnownSpeedKmh,
                                immediate = true
                            )
                        )
                    }
                    startRoomRealtimeSubscription(createdTripId, joinedId)
                    syncRemoteTripSnapshot(createdTripId, joinedId, currentEffectiveUserLocation(), forceSeparationCheck = true)
                }
                return@launch
            }

            // Modo local (sem Supabase)
            stopRoomRealtimeSubscription()
            activeRemoteTripId = null
            activeRemoteParticipantId = null
            clearRoomSyncCaches()
            cachedCustomTripName = resolvedTripName
            cachedOriginCoords = metrics.originCoordinates
            cachedDestCoords = metrics.destinationCoordinates
            cachedStopAddress = metrics.intermediateStopAddress ?: cleanStop
            cachedStopCoords = metrics.intermediateStopCoordinates ?: resolvedStop
            cachedRouteGeometry = metrics.routeGeometry
            cachedIsRealRouteGeometry = metrics.isRealRoadGeometry
            cachedRouteDistanceKm = metrics.distanceKm
            cachedRouteDurationMinutes = metrics.durationMinutes

            val effectiveUserLoc = if (hasHardwareGpsFix) lastKnownUserLocation else cachedOriginCoords

            _uiState.update { state ->
                val newHistoryEntry = HistoricalTripItem(
                    id = "h-${code.removePrefix("#")}",
                    dateLabel = "Hoje",
                    originAddress = cleanOrigin,
                    destinationAddress = cleanDest,
                    isCompleted = false,
                    inviteCode = code,
                    status = "ACTIVE",
                    tripName = resolvedTripName
                )
                val sanitizedHistory = storageManager.sanitizeStaleLocalActiveTrips(state.recentTrips, code)
                val updatedHistory = storageManager.upsertHistoryEntry(sanitizedHistory, newHistoryEntry, moveToTop = true)
                storageManager.persistRecentTrips(updatedHistory)
                state.copy(
                    userRole = role,
                    maxSeparationDistanceKm = maxDistanceKm,
                    confirmedMeetingPointName = null,
                    isRoomOperationLoading = false,
                    roomOperationError = null,
                    isCurrentUserTripHost = true,
                    routeDraft = null,
                    recentTrips = updatedHistory,
                    currentTrip = SeparationDetector.buildTripState(
                        tripName = resolvedTripName,
                        origin = cleanOrigin,
                        destination = cleanDest,
                        inviteCode = code,
                        maxDistKm = maxDistanceKm,
                        isSeparated = false,
                        userDisplayName = "Você (${state.userName})",
                        userVehicleName = state.userVehicle,
                        userRole = role,
                        userLocation = effectiveUserLoc,
                        userSpeedKmh = if (hasHardwareGpsFix) lastKnownSpeedKmh else 0,
                        originCoords = cachedOriginCoords,
                        destinationCoords = cachedDestCoords,
                        intermediateStopAddress = cachedStopAddress,
                        intermediateStopCoords = cachedStopCoords,
                        routeGeometry = cachedRouteGeometry,
                        isRealRouteGeometry = cachedIsRealRouteGeometry,
                        userBearingDegrees = lastKnownBearingDegrees,
                        plannedRouteDistanceKm = cachedRouteDistanceKm,
                        plannedRouteDurationMinutes = cachedRouteDurationMinutes
                    ),
                    isSimulatingSeparation = false,
                    currentScreen = AppScreen.ROOM_CREATED
                )
            }
            scheduleMeetingPointEnrichmentIfNeeded(_uiState.value.currentTrip)
            scheduleDeviationRoutesRefreshIfNeeded(_uiState.value.currentTrip)
        }
    }

    fun shareCurrentTripInvite() {
        val trip = _uiState.value.currentTrip
        PlatformShareAndQr.shareTripInvite(
            inviteCode = trip.inviteCode,
            destinationName = trip.destinationName,
            inviteLink = trip.inviteLink
        )
    }

    fun joinTripWithCode(
        codeInput: String,
        role: ParticipantRole,
        isSilentRestore: Boolean = false
    ) {
        val extracted = QrCodeEncoder.extractInviteCode(codeInput)
        val rawUpper = (extracted ?: codeInput.trim().uppercase()).removePrefix("#")
        if (rawUpper.isBlank()) {
            if (isSilentRestore) {
                storageManager.clearActiveTripSession()
            } else {
                _uiState.update {
                    it.copy(
                        isRoomOperationLoading = false,
                        roomOperationError = "Digite ou cole o código da viagem para entrar."
                    )
                }
            }
            return
        }
        val formattedCode = "#$rawUpper"
        val previousPartId = activeRemoteParticipantId

        if (SupabaseConfig.isConfigured) {
            if (!isSilentRestore) {
                _uiState.update {
                    it.copy(
                        isRoomOperationLoading = true,
                        roomOperationError = null
                    )
                }
            }
            viewModelScope.launch {
                val authUser = authRepo.ensureAuthenticatedUser().getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            isRoomOperationLoading = false,
                            roomOperationError = if (isSilentRestore) null else (err.message ?: "Erro ao autenticar sessão no Supabase.")
                        )
                    }
                    return@launch
                }

                val stateSnapshot = _uiState.value
                val joinResult = tripRepo.joinTripByCode(
                    inviteCode = formattedCode,
                    userId = authUser.id,
                    displayName = stateSnapshot.userName,
                    vehicleLabel = stateSnapshot.userVehicle,
                    role = role.name
                )

                val (foundTrip, joined) = joinResult.getOrElse { err ->
                    if (isSilentRestore) {
                        storageManager.clearActiveTripSession()
                    }
                    _uiState.update {
                        it.copy(
                            isRoomOperationLoading = false,
                            roomOperationError = if (isSilentRestore) null else (err.message ?: "Sala $formattedCode não encontrada ou viagem já encerrada.")
                        )
                    }
                    return@launch
                }

                val foundTripId = foundTrip.id
                if (foundTripId == null) {
                    if (isSilentRestore) {
                        storageManager.clearActiveTripSession()
                    }
                    _uiState.update {
                        it.copy(
                            isRoomOperationLoading = false,
                            roomOperationError = if (isSilentRestore) null else "Dados inválidos retornados para a sala $formattedCode."
                        )
                    }
                    return@launch
                }

                if (previousPartId != null && previousPartId != joined.id) {
                    tripRepo.deleteParticipantLocation(previousPartId)
                    softLeaveRemoteParticipantIfNeeded(previousPartId)
                }

                stopRoomRealtimeSubscription()
                clearRoomSyncCaches()
                activeRemoteTripId = foundTripId
                activeRemoteParticipantId = joined.id
                val (decodedOrigin, decodedStop) = SeparationDetector.decodeOriginAndOptionalStop(foundTrip.originAddress)
                cachedCustomTripName = foundTrip.name
                cachedStopAddress = decodedStop
                cachedStopCoords = null

                val maxKm = (foundTrip.maxSeparationMeters / 1000.0).coerceAtLeast(0.5)
                val parsedDestCoords = foundTrip.destinationPoint?.let { GeoSpatialCalculator.parsePostGisEwkt(it) }
                if (parsedDestCoords != null) {
                    cachedDestCoords = parsedDestCoords
                    cachedRouteGeometry = routeSearchService.buildFallbackRouteGeometry(
                        cachedOriginCoords,
                        cachedDestCoords
                    )
                    cachedIsRealRouteGeometry = false
                    cachedRouteDistanceKm = 0.0
                    cachedRouteDurationMinutes = 0
                }

                _uiState.update { st ->
                    storageManager.unDismissHistoryEntry(tripId = foundTripId, inviteCode = foundTrip.inviteCode)
                    storageManager.saveActiveTripSession(foundTrip.inviteCode, role)
                    val joinedHistoryItem = HistoricalTripItem(
                        id = foundTripId,
                        dateLabel = storageManager.formatIsoDateToLabel(foundTrip.createdAt),
                        originAddress = decodedOrigin,
                        destinationAddress = foundTrip.destinationName,
                        isCompleted = false,
                        inviteCode = foundTrip.inviteCode,
                        status = foundTrip.status,
                        tripName = foundTrip.name
                    )
                    val sanitizedHistory = storageManager.sanitizeStaleLocalActiveTrips(st.recentTrips, foundTrip.inviteCode)
                    val updatedHistory = storageManager.upsertHistoryEntry(sanitizedHistory, joinedHistoryItem, moveToTop = true)
                    storageManager.persistRecentTrips(updatedHistory)
                    st.copy(
                        userRole = role,
                        confirmedMeetingPointName = null,
                        isSimulatingSeparation = false,
                        isRoomOperationLoading = false,
                        roomOperationError = null,
                        isCurrentUserTripHost = (foundTrip.creatorId == authUser.id),
                        maxSeparationDistanceKm = maxKm,
                        routeDraft = null,
                        recentTrips = updatedHistory,
                        currentTrip = SeparationDetector.buildTripState(
                            tripId = foundTripId,
                            tripName = foundTrip.name,
                            origin = decodedOrigin,
                            destination = foundTrip.destinationName,
                            inviteCode = foundTrip.inviteCode,
                            maxDistKm = maxKm,
                            isSeparated = false,
                            userDisplayName = "Você (${st.userName})",
                            userVehicleName = st.userVehicle,
                            userRole = role,
                            userLocation = lastKnownUserLocation,
                            userSpeedKmh = if (hasHardwareGpsFix) lastKnownSpeedKmh else 0,
                            originCoords = cachedOriginCoords,
                            destinationCoords = cachedDestCoords,
                            intermediateStopAddress = decodedStop,
                            intermediateStopCoords = cachedStopCoords,
                            routeGeometry = cachedRouteGeometry,
                            userBearingDegrees = lastKnownBearingDegrees
                        ),
                        currentScreen = AppScreen.SHARED_MAP
                    )
                }

                refreshRouteGeometry(
                    originText = decodedOrigin,
                    destinationText = foundTrip.destinationName,
                    extraStopText = decodedStop,
                    explicitDestCoords = parsedDestCoords
                )

                val joinedId = joined.id
                if (joinedId != null) {
                    val initialCoords = when {
                        !_uiState.value.isSharingLocation -> null
                        role == ParticipantRole.STATIONARY_HOST -> cachedDestCoords
                        hasHardwareGpsFix -> lastKnownUserLocation
                        else -> cachedOriginCoords
                    }
                    if (!_uiState.value.isSharingLocation) {
                        tripRepo.setParticipantSharingLocation(joinedId, false)
                    } else if (initialCoords != null) {
                        uploadLocationPayload(
                            UploadLocationPayload(
                                tripId = foundTripId,
                                participantId = joinedId,
                                coords = initialCoords,
                                speedKmh = if (role == ParticipantRole.STATIONARY_HOST || !hasHardwareGpsFix) 0 else lastKnownSpeedKmh,
                                immediate = true
                            )
                        )
                    }
                    startRoomRealtimeSubscription(foundTripId, joinedId)
                    syncRemoteTripSnapshot(foundTripId, joinedId, currentEffectiveUserLocation(), forceSeparationCheck = true)
                }
            }
            return
        }

        // Modo local: só permite reabrir a própria viagem ativa neste dispositivo; salas remotas exigem Supabase
        val currentActiveCode = _uiState.value.currentTrip.inviteCode
        if (currentActiveCode.isNotBlank() && currentActiveCode.equals(formattedCode, ignoreCase = true)) {
            _uiState.update { state ->
                val nextBase = state.copy(
                    userRole = role,
                    isRoomOperationLoading = false,
                    roomOperationError = null,
                    routeDraft = null
                )
                nextBase.copy(
                    currentTrip = rebuildTripForState(state = nextBase, userRole = role),
                    currentScreen = AppScreen.SHARED_MAP
                )
            }
        } else if (!isSilentRestore) {
            _uiState.update {
                it.copy(
                    isRoomOperationLoading = false,
                    roomOperationError = "Para entrar em uma sala criada em outro aparelho ($formattedCode), ative a Sincronização em Grupo nos Ajustes (o Modo Local funciona apenas neste aparelho)."
                )
            }
        }
    }

    fun updateMaxSeparationThreshold(newMaxKm: Double) {
        storageManager.saveMaxSeparationKm(newMaxKm)
        _uiState.update { state ->
            state.copy(
                maxSeparationDistanceKm = newMaxKm,
                currentTrip = rebuildTripForState(
                    state = state,
                    maxDistKm = newMaxKm,
                    userLocation = state.currentTrip.participants.firstOrNull()?.location ?: lastKnownUserLocation
                )
            )
        }
        val latestTrip = _uiState.value.currentTrip
        scheduleMeetingPointEnrichmentIfNeeded(latestTrip)
        scheduleDeviationRoutesRefreshIfNeeded(latestTrip)
        checkAndDispatchSeparationNotification(latestTrip)

        val remoteTripId = activeRemoteTripId
        if (SupabaseConfig.isConfigured && remoteTripId != null) {
            viewModelScope.launch {
                tripRepo.updateMaxSeparationMeters(remoteTripId, newMaxKm * 1000.0)
            }
        }
    }

    fun toggleRouteSeparationSimulation() {
        _uiState.update { state ->
            val nextSeparated = !state.isSimulatingSeparation
            val nextMeetingPointName = if (!nextSeparated) null else state.confirmedMeetingPointName
            if (!nextSeparated) {
                cachedRemoteAlert = null
                cachedRemoteAlerts = emptyList()
                cachedSeparationChecks = emptyMap()
                cachedDeviationRoutes = emptyMap()
                lastDeviationRoutesKey = null
                if (activeRemoteTripId == null) {
                    cachedConfirmedMeetingPointId = null
                    cachedConfirmedMeetingPointName = null
                    cachedConfirmedMeetingPointAddress = null
                    cachedConfirmedMeetingPointCoords = null
                    cachedEnrichedMeetingPoints = emptyList()
                    lastMeetingPointEnrichKey = null
                }
            }
            val nextBaseState = state.copy(
                isSimulatingSeparation = nextSeparated,
                confirmedMeetingPointName = nextMeetingPointName
            )
            val updatedTrip = rebuildTripForState(
                state = nextBaseState,
                isSeparated = nextSeparated,
                userLocation = currentEffectiveUserLocation(nextBaseState),
                userSpeedKmh = currentEffectiveSpeedKmh(nextBaseState),
                confirmedMeetingPointId = if (nextSeparated) nextMeetingPointName?.let { cachedConfirmedMeetingPointId ?: "mp1" } else null
            )
            nextBaseState.copy(currentTrip = updatedTrip)
        }
        val latestTrip = _uiState.value.currentTrip
        scheduleMeetingPointEnrichmentIfNeeded(latestTrip)
        scheduleDeviationRoutesRefreshIfNeeded(latestTrip)
        checkAndDispatchSeparationNotification(latestTrip)

        val remoteTripId = activeRemoteTripId
        val remotePartId = activeRemoteParticipantId
        if (SupabaseConfig.isConfigured && remoteTripId != null && remotePartId != null && _uiState.value.isSharingLocation) {
            viewModelScope.launch {
                val snapshot = _uiState.value
                val targetCoords = if (snapshot.userRole == ParticipantRole.STATIONARY_HOST) {
                    cachedDestCoords
                } else {
                    currentEffectiveUserLocation(snapshot)
                }
                val targetSpeed = if (snapshot.userRole == ParticipantRole.STATIONARY_HOST) {
                    0
                } else {
                    currentEffectiveSpeedKmh(snapshot)
                }
                uploadLocationPayload(
                    UploadLocationPayload(
                        tripId = remoteTripId,
                        participantId = remotePartId,
                        coords = targetCoords,
                        speedKmh = targetSpeed,
                        immediate = true
                    )
                )
                syncRemoteTripSnapshot(
                    tripId = remoteTripId,
                    leaderParticipantId = remotePartId,
                    currentUserLoc = targetCoords,
                    forceSeparationCheck = true
                )
            }
        }
    }

    fun requestMeetingPointSuggestions() {
        isManualMeetingPointRequested = true
        lastMeetingPointEnrichKey = null
        _uiState.update { state ->
            state.copy(
                currentTrip = rebuildTripForState(
                    state = state,
                    userLocation = state.currentTrip.participants.firstOrNull()?.location ?: lastKnownUserLocation
                )
            )
        }
        scheduleMeetingPointEnrichmentIfNeeded(_uiState.value.currentTrip, forceRefresh = true)
    }

    fun startPickingMeetingPointOnMap() {
        _uiState.update { it.copy(isPickingMeetingPointOnMap = true) }
    }

    fun cancelPickingMeetingPointOnMap() {
        _uiState.update { it.copy(isPickingMeetingPointOnMap = false) }
    }

    fun selectCustomMeetingPointOnMap(tappedCoords: LatLng) {
        isManualMeetingPointRequested = true
        customMapMeetingPointCoords = tappedCoords
        customMapMeetingPointLabel = "Ponto escolhido no mapa"
        lastMeetingPointEnrichKey = null
        _uiState.update { state ->
            val updated = state.copy(isPickingMeetingPointOnMap = false)
            updated.copy(
                currentTrip = rebuildTripForState(
                    state = updated,
                    userLocation = updated.currentTrip.participants.firstOrNull()?.location ?: lastKnownUserLocation
                )
            )
        }
        scheduleMeetingPointEnrichmentIfNeeded(_uiState.value.currentTrip, forceRefresh = true)
    }

    fun confirmMeetingPoint(
        meetingPointName: String,
        meetingPointAddress: String? = null,
        meetingPointCoords: LatLng? = null
    ) {
        val currentSnapshot = _uiState.value
        val matchedSuggestion = currentSnapshot.currentTrip.suggestedMeetingPoints.firstOrNull { mp ->
            (meetingPointCoords != null && GeoSpatialCalculator.exactDistanceMeters(mp.coordinates, meetingPointCoords) < 20.0) ||
                mp.name.equals(meetingPointName, ignoreCase = true)
        } ?: currentSnapshot.currentTrip.suggestedMeetingPoints.firstOrNull()

        val mpCoords = meetingPointCoords
            ?: matchedSuggestion?.coordinates
            ?: cachedEnrichedMeetingPoints.firstOrNull()?.coordinates
            ?: GeoSpatialCalculator.computeRouteAwareMeetingPoint(
                movingLocations = currentSnapshot.currentTrip.participants
                    .filter { it.role != ParticipantRole.STATIONARY_HOST }
                    .map { it.location }
                    .ifEmpty { listOf(lastKnownUserLocation) },
                destination = cachedDestCoords,
                routeGeometry = cachedRouteGeometry
            )
        val mpAddress = meetingPointAddress?.takeIf { it.isNotBlank() }
            ?: matchedSuggestion?.address
            ?: "Na via rumo a ${currentSnapshot.currentTrip.destinationName}"

        isManualMeetingPointRequested = true
        cachedConfirmedMeetingPointId = matchedSuggestion?.id ?: cachedConfirmedMeetingPointId ?: "mp1"
        cachedConfirmedMeetingPointName = meetingPointName
        cachedConfirmedMeetingPointAddress = mpAddress
        cachedConfirmedMeetingPointCoords = mpCoords
        lastMeetingPointEnrichKey = null
        lastDeviationRoutesKey = null
        autoNotifiedOwnMeetingArrivalId = null
        if (currentUserQuickStatus == ConvoyQuickStatus.ARRIVED_MEETING_POINT ||
            currentUserQuickStatus == ConvoyQuickStatus.WAITING_AT_POINT
        ) {
            currentUserQuickStatus = null
            currentUserQuickStatusEpochSec = null
        }

        _uiState.update { state ->
            val next = state.copy(
                confirmedMeetingPointName = meetingPointName,
                isPickingMeetingPointOnMap = false
            )
            next.copy(
                currentTrip = rebuildTripForState(
                    state = next,
                    userLocation = next.currentTrip.participants.firstOrNull()?.location ?: lastKnownUserLocation,
                    confirmedMeetingPointId = cachedConfirmedMeetingPointId ?: "mp1"
                )
            )
        }
        val latestAfterConfirm = _uiState.value.currentTrip
        scheduleMeetingPointEnrichmentIfNeeded(latestAfterConfirm, forceRefresh = true)
        scheduleDeviationRoutesRefreshIfNeeded(latestAfterConfirm)

        if (_uiState.value.areNotificationsEnabled) {
            PlatformNotifier.notifyMeetingPointConfirmed(
                meetingPointName = meetingPointName,
                destinationName = _uiState.value.currentTrip.destinationName
            )
        }

        val remoteTripId = activeRemoteTripId
        if (SupabaseConfig.isConfigured && remoteTripId != null) {
            viewModelScope.launch {
                val persisted = tripRepo.confirmMeetingPoint(
                    tripId = remoteTripId,
                    name = meetingPointName,
                    address = mpAddress,
                    pointEwkt = GeoSpatialCalculator.toPostGisEwkt(mpCoords)
                ).getOrNull()
                if (persisted?.id != null && activeRemoteTripId == remoteTripId) {
                    cachedConfirmedMeetingPointId = persisted.id
                    cachedConfirmedMeetingPointName = persisted.name
                    cachedConfirmedMeetingPointAddress = persisted.address
                    GeoSpatialCalculator.parsePostGisEwkt(persisted.point)?.let {
                        cachedConfirmedMeetingPointCoords = it
                    }
                    lastMeetingPointEnrichKey = null
                    lastNotifiedMeetingPointKey = "$remoteTripId:${persisted.id}"
                    _uiState.update { st ->
                        st.copy(
                            confirmedMeetingPointName = persisted.name,
                            currentTrip = rebuildTripForState(
                                state = st.copy(confirmedMeetingPointName = persisted.name),
                                confirmedMeetingPointId = persisted.id
                            )
                        )
                    }
                    scheduleMeetingPointEnrichmentIfNeeded(_uiState.value.currentTrip)
                }
            }
        }
    }

    fun clearConfirmedMeetingPoint() {
        val prevCoords = cachedConfirmedMeetingPointCoords
        val prevName = cachedConfirmedMeetingPointName
        cachedConfirmedMeetingPointId = null
        cachedConfirmedMeetingPointName = null
        cachedConfirmedMeetingPointAddress = null
        cachedConfirmedMeetingPointCoords = null
        customMapMeetingPointCoords = null
        customMapMeetingPointLabel = null
        isManualMeetingPointRequested = false
        lastMeetingPointEnrichKey = null
        lastDeviationRoutesKey = null
        autoNotifiedOwnMeetingArrivalId = null
        meetingPointEnrichJob?.cancel()
        deviationRoutesJob?.cancel()
        cachedEnrichedMeetingPoints = emptyList()
        cachedDeviationRoutes = emptyMap()
        if (currentUserQuickStatus == ConvoyQuickStatus.ARRIVED_MEETING_POINT ||
            currentUserQuickStatus == ConvoyQuickStatus.WAITING_AT_POINT
        ) {
            currentUserQuickStatus = null
            currentUserQuickStatusEpochSec = null
        }

        _uiState.update { state ->
            val cleared = state.copy(
                confirmedMeetingPointName = null,
                isLoadingMeetingPoints = false
            )
            cleared.copy(
                currentTrip = rebuildTripForState(
                    state = cleared,
                    userLocation = cleared.currentTrip.participants.firstOrNull()?.location ?: lastKnownUserLocation,
                    confirmedMeetingPointId = null
                )
            )
        }
        val stateAfterClear = _uiState.value
        val wasNavigatingRemovedPoint = stateAfterClear.isInAppNavigationActive && (
            (prevName != null && stateAfterClear.navigationTargetLabel == prevName) ||
                (prevCoords != null && stateAfterClear.navigationTargetCoordinates == prevCoords)
            )
        if (wasNavigatingRemovedPoint) {
            startInAppNavigation(
                targetCoords = stateAfterClear.currentTrip.destinationCoordinates,
                targetLabel = stateAfterClear.currentTrip.destinationName
            )
        } else {
            scheduleDeviationRoutesRefreshIfNeeded(stateAfterClear.currentTrip)
        }

        val remoteTripId = activeRemoteTripId
        if (SupabaseConfig.isConfigured && remoteTripId != null) {
            viewModelScope.launch {
                tripRepo.clearSelectedMeetingPoint(remoteTripId)
            }
        }
    }

    fun startInAppNavigation(targetCoords: LatLng? = null, targetLabel: String? = null) {
        val state = _uiState.value
        val activeTrip = state.currentTrip
        val confirmedMp = if (state.confirmedMeetingPointName != null) {
            activeTrip.suggestedMeetingPoints.firstOrNull()
        } else {
            null
        }
        val resolvedCoords = targetCoords
            ?: confirmedMp?.coordinates
            ?: activeTrip.destinationCoordinates
        val resolvedLabel = (targetLabel ?: confirmedMp?.name ?: activeTrip.destinationName)
            .ifBlank { "Destino" }

        val userLoc = currentEffectiveUserLocation(state)
        val userSpeed = currentEffectiveSpeedKmh(state)
        val usingDestinationRoute = targetCoords == null && confirmedMp == null && activeTrip.routeGeometry.size >= 2
        val initialGeom = if (usingDestinationRoute) {
            activeTrip.routeGeometry
        } else {
            routeSearchService.buildFallbackRouteGeometry(userLoc, resolvedCoords)
        }
        val initialSteps = InAppNavigationEngine.buildFallbackSteps(initialGeom, resolvedLabel)
        activeNavGeometry = initialGeom
        activeNavSteps = initialSteps
        lastNavRerouteMark = null
        navStartedMark = TimeSource.Monotonic.markNow()

        val initialGuidance = InAppNavigationEngine.evaluateGuidance(
            userLocation = userLoc,
            speedKmh = userSpeed,
            targetLocation = resolvedCoords,
            targetLabel = resolvedLabel,
            routeGeometry = initialGeom,
            steps = initialSteps
        )

        if (state.isVoiceGuidanceEnabled) {
            voiceCoordinator.onNavigationStarted(
                targetLabel = resolvedLabel,
                firstInstruction = initialGuidance.currentStep.instruction
            )
            PlatformVoiceSpeaker.speak("Iniciando navegação para $resolvedLabel.", flush = false)
        } else {
            voiceCoordinator.reset()
        }

        _uiState.update {
            it.copy(
                isInAppNavigationActive = true,
                navigationTargetLabel = resolvedLabel,
                navigationTargetCoordinates = resolvedCoords,
                isRecalculatingNavigation = true,
                liveGuidance = initialGuidance,
                focusedParticipantId = "u1",
                focusRequestRevision = it.focusRequestRevision + 1
            )
        }
        recalculateInAppNavigationRoute(force = true)
    }

    fun stopInAppNavigation() {
        navRerouteJob?.cancel()
        navRerouteJob = null
        activeNavGeometry = emptyList()
        activeNavSteps = emptyList()
        lastNavRerouteMark = null
        navStartedMark = null
        voiceCoordinator.reset()
        PlatformVoiceSpeaker.stop()
        _uiState.update {
            it.copy(
                isInAppNavigationActive = false,
                navigationTargetLabel = "",
                navigationTargetCoordinates = null,
                isRecalculatingNavigation = false,
                liveGuidance = null
            )
        }
    }

    fun onNativeSdkGuidanceUpdated(guidance: LiveNavigationGuidance) {
        _uiState.update { current ->
            if (!current.isInAppNavigationActive) current
            else current.copy(
                isRecalculatingNavigation = false,
                liveGuidance = guidance
            )
        }
    }

    private fun refreshLiveNavigationIfActive(userLocation: LatLng, speedKmh: Int) {
        val state = _uiState.value
        if (!state.isInAppNavigationActive) return
        if (state.liveGuidance?.isMapboxSdkDriven == true) return
        val targetCoords = state.navigationTargetCoordinates ?: return
        val targetLabel = state.navigationTargetLabel.ifBlank { "Destino" }
        val geom = activeNavGeometry.ifEmpty { state.currentTrip.routeGeometry }

        val guidance = InAppNavigationEngine.evaluateGuidance(
            userLocation = userLocation,
            speedKmh = speedKmh,
            targetLocation = targetCoords,
            targetLabel = targetLabel,
            routeGeometry = geom,
            steps = activeNavSteps
        )

        val navElapsedMs = navStartedMark?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
        if (state.isVoiceGuidanceEnabled && !state.isSimulatingSeparation && navElapsedMs >= 4_000L) {
            voiceCoordinator.evaluateGuidanceSpeech(guidance, targetLabel)?.let { speech ->
                PlatformVoiceSpeaker.speak(speech, flush = false)
            }
        }

        _uiState.update { current ->
            if (!current.isInAppNavigationActive) current
            else current.copy(liveGuidance = guidance)
        }

        if (guidance.isOffRouteForReroute) {
            val elapsedMs = lastNavRerouteMark?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
            if (elapsedMs >= 12_000L && navRerouteJob?.isActive != true) {
                recalculateInAppNavigationRoute(force = false)
            }
        }
    }

    private fun recalculateInAppNavigationRoute(force: Boolean) {
        val state = _uiState.value
        if (!state.isInAppNavigationActive && !force) return
        if (state.liveGuidance?.isMapboxSdkDriven == true && !force) return
        val targetCoords = state.navigationTargetCoordinates ?: return
        val targetLabel = state.navigationTargetLabel.ifBlank { "Destino" }
        val startLoc = currentEffectiveUserLocation(state)
        val startSpeed = currentEffectiveSpeedKmh(state)

        navRerouteJob?.cancel()
        lastNavRerouteMark = TimeSource.Monotonic.markNow()
        _uiState.update { it.copy(isRecalculatingNavigation = true) }

        navRerouteJob = viewModelScope.launch {
            val metrics = routeSearchService.calculateRouteByCoordinates(
                originCoords = startLoc,
                destCoords = targetCoords
            )
            val resolvedGeom = metrics.routeGeometry.ifEmpty {
                routeSearchService.buildFallbackRouteGeometry(startLoc, targetCoords)
            }
            val resolvedSteps = metrics.navigationSteps.map { step ->
                if (step.direction == com.letsdrive.app.data.location.ManeuverDirection.ARRIVE) {
                    step.copy(
                        instruction = "Chegada em $targetLabel",
                        streetName = targetLabel
                    )
                } else {
                    step
                }
            }.ifEmpty {
                InAppNavigationEngine.buildFallbackSteps(resolvedGeom, targetLabel)
            }

            activeNavGeometry = resolvedGeom
            activeNavSteps = resolvedSteps

            val latestState = _uiState.value
            if (!latestState.isInAppNavigationActive) return@launch
            val currentLoc = currentEffectiveUserLocation(latestState)
            val currentSpeed = currentEffectiveSpeedKmh(latestState)
            val updatedGuidance = InAppNavigationEngine.evaluateGuidance(
                userLocation = currentLoc,
                speedKmh = currentSpeed,
                targetLocation = targetCoords,
                targetLabel = targetLabel,
                routeGeometry = resolvedGeom,
                steps = resolvedSteps
            )
            _uiState.update {
                if (!it.isInAppNavigationActive || it.liveGuidance?.isMapboxSdkDriven == true) it
                else it.copy(
                    isRecalculatingNavigation = false,
                    liveGuidance = updatedGuidance
                )
            }
        }
    }

    @OptIn(ExperimentalTime::class)
    fun sendQuickConvoyStatus(
        status: ConvoyQuickStatus,
        isAutomaticGeofence: Boolean = false
    ) {
        val nowEpoch = Clock.System.now().epochSeconds
        if (status == ConvoyQuickStatus.ON_THE_WAY) {
            currentUserQuickStatus = null
            currentUserQuickStatusEpochSec = null
        } else {
            currentUserQuickStatus = status
            currentUserQuickStatusEpochSec = nowEpoch
        }

        _uiState.update { state ->
            state.copy(
                currentTrip = rebuildTripForState(
                    state = state,
                    userLocation = currentEffectiveUserLocation(state)
                )
            )
        }

        if (isAutomaticGeofence && _uiState.value.areNotificationsEnabled && status != ConvoyQuickStatus.ON_THE_WAY) {
            PlatformNotifier.notifyConvoySignal(
                participantName = "Você",
                statusBadge = status.badgeText,
                notificationPhrase = status.notificationPhrase
            )
        }

        val remoteTripId = activeRemoteTripId
        val remotePartId = activeRemoteParticipantId
        if (SupabaseConfig.isConfigured && remoteTripId != null && remotePartId != null) {
            val cleanBaseVehicle = _uiState.value.userVehicle
            val encodedVehicleLabel = SeparationDetector.encodeVehicleWithQuickStatus(
                vehicleLabel = cleanBaseVehicle,
                status = currentUserQuickStatus,
                timestampEpochSec = nowEpoch
            )
            val senderName = _uiState.value.userName
            val signalType = if (status == ConvoyQuickStatus.ON_THE_WAY) null else status.name
            viewModelScope.launch {
                tripRepo.publishParticipantQuickStatus(
                    tripId = remoteTripId,
                    participantId = remotePartId,
                    senderName = senderName,
                    encodedVehicleLabel = encodedVehicleLabel,
                    signalType = signalType
                )
            }
        }
    }

    private fun checkAndDispatchConvoySignalNotifications(trip: Trip) {
        if (!_uiState.value.areNotificationsEnabled) return
        trip.activeConvoySignals
            .filter { !it.isFromCurrentUser }
            .forEach { signal ->
                val dedupKey = if (signal.status.isArrival) {
                    "${trip.id}:${signal.participantId}:${signal.status.name}"
                } else {
                    "${trip.id}:${signal.key}"
                }
                if (notifiedConvoySignalKeys.add(dedupKey)) {
                    PlatformNotifier.notifyConvoySignal(
                        participantName = signal.participantName,
                        statusBadge = signal.status.badgeText,
                        notificationPhrase = signal.status.notificationPhrase
                    )
                    if (_uiState.value.isVoiceGuidanceEnabled) {
                        PlatformVoiceSpeaker.speak(
                            "${signal.participantName} ${signal.status.notificationPhrase}",
                            flush = false
                        )
                    }
                }
            }
    }

    private fun checkAndDispatchSeparationNotification(trip: Trip) {
        val currentAlerts = trip.separationAlerts
        if (currentAlerts.isEmpty()) {
            lastNotifiedAlertKey = null
            notifiedAlertKeys.clear()
            return
        }
        val activeKeys = currentAlerts.map { "${trip.id}:${it.separatedParticipantId}:${it.reasonType}" }.toSet()
        notifiedAlertKeys.retainAll(activeKeys)

        if (!_uiState.value.areNotificationsEnabled) return

        currentAlerts.forEach { alert ->
            val key = "${trip.id}:${alert.separatedParticipantId}:${alert.reasonType}"
            if (notifiedAlertKeys.add(key)) {
                lastNotifiedAlertKey = key
                PlatformNotifier.notifySeparationAlert(
                    participantName = alert.separatedParticipantName,
                    distanceKm = alert.currentDistanceKm,
                    thresholdKm = alert.configuredThresholdKm,
                    meetingPointName = if (_uiState.value.confirmedMeetingPointName != null) {
                        trip.suggestedMeetingPoints.firstOrNull()?.name
                    } else null
                )
                if (_uiState.value.isVoiceGuidanceEnabled) {
                    val voiceAlert = if (alert.reasonType == SeparationReason.OFF_PLANNED_ROUTE) {
                        "Atenção: ${alert.separatedParticipantName} saiu da rota."
                    } else {
                        "Atenção: ${alert.separatedParticipantName} está a ${alert.currentDistanceKm} quilômetros do grupo."
                    }
                    PlatformVoiceSpeaker.speak(voiceAlert, flush = false)
                }
            }
        }
    }

    fun toggleNotifications(enabled: Boolean) {
        storageManager.saveNotificationsEnabled(enabled)
        _uiState.update { it.copy(areNotificationsEnabled = enabled) }
        if (enabled) {
            PlatformNotifier.requestPermissionIfNeeded()
        }
    }

    fun toggleVoiceGuidance(enabled: Boolean) {
        storageManager.persistVoiceGuidanceEnabled(enabled)
        _uiState.update { it.copy(isVoiceGuidanceEnabled = enabled) }
        if (!enabled) {
            PlatformVoiceSpeaker.stop()
        } else {
            PlatformVoiceSpeaker.speak("Voz do Let's Drive ativada.", flush = true)
        }
    }

    fun sendTestSeparationNotification() {
        PlatformNotifier.requestPermissionIfNeeded()
        val state = _uiState.value
        val activeAlert = state.currentTrip.activeSeparationAlert
        val thresholdKm = state.maxSeparationDistanceKm
        val participantName = activeAlert?.separatedParticipantName ?: "Motorista Demo"
        val distanceKm = activeAlert?.currentDistanceKm ?: (((thresholdKm + 1.4) * 10.0).roundToInt() / 10.0)
        PlatformNotifier.notifySeparationAlert(
            participantName = participantName,
            distanceKm = distanceKm,
            thresholdKm = thresholdKm,
            meetingPointName = state.currentTrip.suggestedMeetingPoints.firstOrNull()?.name
                ?: "Parada sugerida na rota"
        )
    }

    fun completeCurrentTrip() {
        finishCurrentTrip(
            tripStatus = TripStatus.COMPLETED,
            remoteStatus = "COMPLETED",
            isCompleted = true,
            targetScreen = AppScreen.HISTORY
        )
    }

    fun cancelCurrentTrip() {
        cachedStopAddress = null
        cachedStopCoords = null
        finishCurrentTrip(
            tripStatus = TripStatus.CANCELLED,
            remoteStatus = "CANCELLED",
            isCompleted = false,
            targetScreen = AppScreen.HOME
        )
    }

    private fun finishCurrentTrip(
        tripStatus: TripStatus,
        remoteStatus: String,
        isCompleted: Boolean,
        targetScreen: AppScreen
    ) {
        val remoteTripId = activeRemoteTripId
        val previousPartId = activeRemoteParticipantId
        val currentSnapshot = _uiState.value
        val finishedTrip = currentSnapshot.currentTrip
        val wasHost = currentSnapshot.isCurrentUserTripHost

        stopInAppNavigation()
        stopRoomRealtimeSubscription()
        storageManager.clearActiveTripSession()
        activeRemoteTripId = null
        activeRemoteParticipantId = null
        clearRoomSyncCaches()
        cachedStopAddress = null
        cachedStopCoords = null
        cachedRouteGeometry = emptyList()
        cachedIsRealRouteGeometry = false
        cachedRouteDistanceKm = 0.0
        cachedRouteDurationMinutes = 0
        cachedOriginCoords = if (hasHardwareGpsFix) lastKnownUserLocation else DEFAULT_MAP_ANCHOR_ORIGIN
        cachedDestCoords = DEFAULT_MAP_ANCHOR_DEST

        _uiState.update { state ->
            val targetId = remoteTripId ?: finishedTrip.id
            val existingEntry = state.recentTrips.firstOrNull {
                it.id == targetId ||
                    (finishedTrip.inviteCode.isNotBlank() && it.inviteCode == finishedTrip.inviteCode)
            }
            val hasRealRouteData = finishedTrip.destinationAddress.isNotBlank() || finishedTrip.inviteCode.isNotBlank()
            val updatedHistory = if (hasRealRouteData) {
                val updatedEntry = existingEntry?.copy(
                    isCompleted = isCompleted,
                    status = remoteStatus,
                    tripName = finishedTrip.name
                )
                    ?: HistoricalTripItem(
                        id = targetId,
                        dateLabel = "Hoje",
                        originAddress = RouteSearchService.sanitizeUserFacingAddress(
                            finishedTrip.originAddress,
                            fallback = "Minha localização"
                        ),
                        destinationAddress = RouteSearchService.sanitizeUserFacingAddress(
                            finishedTrip.destinationAddress.ifBlank { finishedTrip.destinationName },
                            fallback = "Destino"
                        ),
                        isCompleted = isCompleted,
                        inviteCode = finishedTrip.inviteCode,
                        status = remoteStatus,
                        tripName = finishedTrip.name
                    )
                storageManager.upsertHistoryEntry(
                    state.recentTrips,
                    updatedEntry,
                    moveToTop = existingEntry == null
                ).also { storageManager.persistRecentTrips(it) }
            } else {
                state.recentTrips
            }
            val clearedState = state.copy(
                isSimulatingSeparation = false,
                confirmedMeetingPointName = null,
                isCurrentUserTripHost = true,
                routeDraft = null,
                recentTrips = updatedHistory
            )
            clearedState.copy(
                currentTrip = buildIdleTrip(clearedState),
                currentScreen = targetScreen
            )
        }

        if (SupabaseConfig.isConfigured) {
            viewModelScope.launch {
                if (wasHost && remoteTripId != null) {
                    tripRepo.updateTripStatus(remoteTripId, remoteStatus)
                    tripRepo.deleteTripLocations(remoteTripId)
                } else {
                    if (!previousPartId.isNullOrBlank()) {
                        tripRepo.deleteParticipantLocation(previousPartId)
                    }
                    softLeaveRemoteParticipantIfNeeded(previousPartId, currentSnapshot.userVehicle)
                }
                syncTripHistoryFromRemote()
            }
        }
    }

    fun updateProfile(name: String, vehicle: String, role: ParticipantRole) {
        val current = _uiState.value
        val newName = name.trim().ifBlank { current.userName }
        val newVehicle = vehicle.trim().ifBlank { current.userVehicle }

        if (storageManager.isLoggedIn()) {
            storageManager.persistSession(newName, newName, newVehicle, current.userEmail, role)
        } else {
            storageManager.persistProfileFields(newName, newName, newVehicle, role)
        }

        _uiState.update { state ->
            state.copy(
                userName = newName,
                userHandle = newName,
                userVehicle = newVehicle,
                userRole = role,
                currentTrip = rebuildTripForState(
                    state = state,
                    userDisplayName = "Você ($newName)",
                    userVehicleName = newVehicle,
                    userRole = role,
                    userLocation = state.currentTrip.participants.firstOrNull()?.location ?: lastKnownUserLocation
                )
            )
        }

        if (SupabaseConfig.isConfigured) {
            val activePartId = activeRemoteParticipantId
            viewModelScope.launch {
                tripRepo.upsertUserProfile(
                    UserProfileDto(
                        userId = getOrCreateUserId(),
                        displayName = newName,
                        vehicleLabel = newVehicle,
                        defaultRole = role.name
                    )
                )
                if (activePartId != null) {
                    @OptIn(ExperimentalTime::class)
                    val encodedVehicle = SeparationDetector.encodeVehicleWithQuickStatus(
                        vehicleLabel = newVehicle,
                        status = currentUserQuickStatus,
                        timestampEpochSec = currentUserQuickStatusEpochSec ?: Clock.System.now().epochSeconds
                    )
                    tripRepo.updateParticipantProfile(
                        participantId = activePartId,
                        displayName = newName,
                        vehicleLabel = encodedVehicle,
                        role = role.name
                    )
                }
                if (authRepo.currentUser != null) {
                    authRepo.updateUserMetadata(newName, newVehicle, role.name)
                }
            }
        }
    }

    fun toggleLocationSharing(enabled: Boolean) {
        _uiState.update { state ->
            val next = state.copy(isSharingLocation = enabled)
            next.copy(currentTrip = rebuildTripForState(state = next))
        }
        val remoteTripId = activeRemoteTripId
        val remotePartId = activeRemoteParticipantId
        if (SupabaseConfig.isConfigured && remoteTripId != null && remotePartId != null) {
            viewModelScope.launch {
                tripRepo.setParticipantSharingLocation(remotePartId, enabled)
                if (enabled) {
                    val current = _uiState.value
                    val uploadCoords = when {
                        current.userRole == ParticipantRole.STATIONARY_HOST -> cachedDestCoords
                        hasHardwareGpsFix -> lastKnownUserLocation
                        else -> null
                    }
                    if (uploadCoords != null) {
                        pendingUploadLocation.value = UploadLocationPayload(
                            tripId = remoteTripId,
                            participantId = remotePartId,
                            coords = uploadCoords,
                            speedKmh = if (current.userRole == ParticipantRole.STATIONARY_HOST) 0 else lastKnownSpeedKmh,
                            immediate = true
                        )
                    }
                } else {
                    pendingUploadLocation.value = null
                }
            }
        } else if (!enabled) {
            pendingUploadLocation.value = null
        }
    }

    fun startNewRouteFlow() {
        _uiState.update { state ->
            state.copy(
                roomOperationError = null,
                routeDraft = RouteDraft(
                    origin = if (hasHardwareGpsFix) lastReverseGeocodedAddress else ""
                ),
                currentScreen = AppScreen.CONFIRM_ROUTE
            )
        }
    }

    fun repeatHistoryTrip(item: HistoricalTripItem) {
        val (cleanOrigin, cleanStop) = SeparationDetector.decodeOriginAndOptionalStop(item.originAddress)
        val draftName = item.tripName.takeIf {
            it.isNotBlank() && it != "Rota até ${item.destinationAddress}"
        }.orEmpty()
        val draftOrigin = if (routeSearchService.isCurrentLocationPlaceholder(cleanOrigin)) {
            if (hasHardwareGpsFix) lastReverseGeocodedAddress else ""
        } else {
            cleanOrigin
        }
        _uiState.update { state ->
            state.copy(
                roomOperationError = null,
                routeDraft = RouteDraft(
                    tripName = draftName,
                    origin = draftOrigin,
                    destination = item.destinationAddress,
                    extraStop = cleanStop
                ),
                currentScreen = AppScreen.CONFIRM_ROUTE
            )
        }
    }

    fun rejoinHistoryTrip(item: HistoricalTripItem) {
        if (item.inviteCode.isBlank()) return
        if (_uiState.value.currentTrip.inviteCode.equals(item.inviteCode, ignoreCase = true)) {
            navigateTo(AppScreen.SHARED_MAP)
            return
        }
        if (SupabaseConfig.isConfigured && item.status == "ACTIVE") {
            joinTripWithCode(item.inviteCode, _uiState.value.userRole)
        }
    }

    fun toggleDemoMode(enabled: Boolean) {
        storageManager.persistDemoModeEnabled(enabled)
        val wasSimulating = _uiState.value.isSimulatingSeparation
        _uiState.update { it.copy(isDemoModeEnabled = enabled) }
        if (!enabled && wasSimulating) {
            toggleRouteSeparationSimulation()
        }
    }

    fun updateThemeMode(mode: AppThemeMode) {
        storageManager.persistThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun deleteHistoryTrip(itemId: String) {
        val targetItem = _uiState.value.recentTrips.firstOrNull { it.id == itemId }
        _uiState.update { state ->
            state.copy(
                recentTrips = storageManager.removeHistoryEntry(state.recentTrips, itemId)
            )
        }
        if (
            SupabaseConfig.isConfigured &&
            !itemId.startsWith("trip-") &&
            !itemId.startsWith("local-") &&
            (targetItem == null || targetItem.status != "ACTIVE")
        ) {
            viewModelScope.launch {
                tripRepo.deleteFinishedTripFromRemoteHistory(
                    tripId = itemId,
                    userId = getOrCreateUserId()
                )
            }
        }
    }

    fun focusParticipant(participantId: String) {
        _uiState.update {
            it.copy(
                focusedParticipantId = participantId,
                focusRequestRevision = it.focusRequestRevision + 1
            )
        }
    }
}
