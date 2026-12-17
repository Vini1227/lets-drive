package com.letsdrive.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.letsdrive.app.state.AppScreen
import com.letsdrive.app.state.TripStateHolder
import com.letsdrive.app.ui.components.BindKeepScreenOn
import com.letsdrive.app.ui.components.BindPlatformBackHandler
import com.letsdrive.app.ui.components.BindSystemBarsTheme
import com.letsdrive.app.ui.components.MainNavigationShell
import com.letsdrive.app.ui.screens.*
import com.letsdrive.app.ui.theme.LetsDriveTheme
import com.letsdrive.app.ui.theme.LetsDriveThemeTokens

@Composable
fun App() {
    val stateHolder = remember { TripStateHolder() }
    val uiState by stateHolder.uiState.collectAsState()

    DisposableEffect(stateHolder) {
        onDispose { stateHolder.releaseResources() }
    }

    LetsDriveTheme(themeMode = uiState.themeMode) {
        val colors = LetsDriveThemeTokens.colors
        BindSystemBarsTheme(isDark = colors.isDark)

        BindPlatformBackHandler(
            enabled = uiState.currentScreen != AppScreen.WELCOME && uiState.currentScreen != AppScreen.HOME,
            onBack = { stateHolder.handleBackPress() }
        )

        BindKeepScreenOn(
            enabled = uiState.currentScreen == AppScreen.SHARED_MAP && uiState.currentTrip.inviteCode.isNotBlank()
        )

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.canvas
        ) {
            when (uiState.currentScreen) {
                // Fluxo inicial sem barra inferior (Boas-vindas / Login / Cadastro)
                AppScreen.WELCOME -> {
                    WelcomeScreen(
                        onLoginClick = { stateHolder.navigateTo(AppScreen.LOGIN) },
                        onRegisterClick = { stateHolder.navigateTo(AppScreen.REGISTER) },
                        isLoading = uiState.isAuthLoading,
                        errorMessage = uiState.authErrorMessage,
                        onClearError = { stateHolder.clearAuthError() },
                        onQuickGuestLogin = { name, vehicle ->
                            stateHolder.quickGuestLogin(name, vehicle)
                        }
                    )
                }

                AppScreen.LOGIN -> {
                    LoginScreen(
                        onLoginSuccess = { username -> stateHolder.loginUser(username) },
                        onNavigateToRegister = { stateHolder.navigateTo(AppScreen.REGISTER) },
                        onBack = { stateHolder.navigateTo(AppScreen.WELCOME) },
                        errorMessage = uiState.authErrorMessage,
                        infoMessage = uiState.authInfoMessage,
                        isLoading = uiState.isAuthLoading,
                        onClearError = { stateHolder.clearAuthError() },
                        onLoginWithEmail = { email, pass ->
                            stateHolder.loginWithEmail(email, pass)
                        },
                        onQuickGuestLogin = { name, vehicle ->
                            stateHolder.quickGuestLogin(name, vehicle)
                        },
                        onResetPassword = { email ->
                            stateHolder.resetPassword(email)
                        }
                    )
                }

                AppScreen.REGISTER -> {
                    RegisterScreen(
                        onRegisterSuccess = { name, vehicle ->
                            stateHolder.updateProfile(name, vehicle, uiState.userRole)
                            stateHolder.navigateTo(AppScreen.HOME)
                        },
                        onBackToLogin = { stateHolder.navigateTo(AppScreen.LOGIN) },
                        errorMessage = uiState.authErrorMessage,
                        isLoading = uiState.isAuthLoading,
                        onClearError = { stateHolder.clearAuthError() },
                        onRegisterWithEmail = { name, email, vehicle, pass ->
                            stateHolder.registerWithEmail(name, email, vehicle, pass)
                        },
                        onQuickGuestLogin = { name, vehicle ->
                            stateHolder.quickGuestLogin(name, vehicle)
                        }
                    )
                }

                // Fluxo focado em tela cheia (sem barra inferior competindo com o mapa ou teclado da busca)
                AppScreen.JOIN_CODE -> {
                    JoinCodeScreen(
                        userHandle = uiState.userHandle,
                        userVehicle = uiState.userVehicle,
                        defaultRole = uiState.userRole,
                        isLoading = uiState.isRoomOperationLoading,
                        errorMessage = uiState.roomOperationError,
                        onClearError = { stateHolder.clearRoomError() },
                        onJoinTrip = { code, role ->
                            stateHolder.joinTripWithCode(code, role)
                        },
                        onCreateNewRouteClick = { stateHolder.startNewRouteFlow() },
                        onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                    )
                }

                AppScreen.CONFIRM_ROUTE -> {
                    val draft = uiState.routeDraft
                    ConfirmRouteScreen(
                        userHandle = uiState.userHandle,
                        userVehicle = uiState.userVehicle,
                        initialTripName = draft?.tripName.orEmpty(),
                        initialOrigin = draft?.origin.orEmpty(),
                        initialDestination = draft?.destination.orEmpty(),
                        initialMaxDistanceKm = uiState.maxSeparationDistanceKm,
                        initialRole = uiState.userRole,
                        initialExtraStop = draft?.extraStop,
                        currentUserLocation = uiState.currentTrip.participants.firstOrNull()?.location
                            ?: uiState.currentTrip.originCoordinates,
                        isLoading = uiState.isRoomOperationLoading,
                        errorMessage = uiState.roomOperationError,
                        onClearError = { stateHolder.clearRoomError() },
                        onConfirmRoute = { tripName, origin, dest, extraStop, maxDist, role, oCoords, dCoords, sCoords ->
                            stateHolder.confirmDestinationAndGenerateRoom(
                                origin = origin,
                                destination = dest,
                                maxDistanceKm = maxDist,
                                role = role,
                                extraStop = extraStop,
                                customTripName = tripName,
                                explicitOriginCoords = oCoords,
                                explicitDestCoords = dCoords,
                                explicitStopCoords = sCoords
                            )
                        },
                        onBack = { stateHolder.navigateTo(AppScreen.HOME) },
                        onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                    )
                }

                AppScreen.ROOM_CREATED -> {
                    RoomCreatedScreen(
                        trip = uiState.currentTrip,
                        userHandle = uiState.userHandle,
                        userVehicle = uiState.userVehicle,
                        onOpenMapClick = { stateHolder.navigateTo(AppScreen.SHARED_MAP) },
                        onShareInviteClick = { stateHolder.shareCurrentTripInvite() },
                        onCancelTripClick = { stateHolder.cancelCurrentTrip() },
                        onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                    )
                }

                AppScreen.SHARED_MAP -> {
                    SharedMapScreen(
                        trip = uiState.currentTrip,
                        isSharingLocation = uiState.isSharingLocation,
                        isSimulatingSeparation = uiState.isSimulatingSeparation,
                        isDemoModeEnabled = uiState.isDemoModeEnabled,
                        focusedParticipantId = uiState.focusedParticipantId,
                        focusRequestRevision = uiState.focusRequestRevision,
                        confirmedMeetingPointName = uiState.confirmedMeetingPointName,
                        isHardwareGpsActive = uiState.isHardwareGpsActive,
                        gpsStatus = uiState.gpsStatus,
                        isCurrentUserHost = uiState.isCurrentUserTripHost,
                        isLoadingMeetingPoints = uiState.isLoadingMeetingPoints,
                        isPickingMeetingPointOnMap = uiState.isPickingMeetingPointOnMap,
                        onFocusParticipant = { id -> stateHolder.focusParticipant(id) },
                        onToggleSimulateSeparation = { stateHolder.toggleRouteSeparationSimulation() },
                        onToggleSharingLocation = { stateHolder.toggleLocationSharing(it) },
                        onRequestLocationPermission = { stateHolder.requestLocationPermission() },
                        onRequestMeetingPoints = { stateHolder.requestMeetingPointSuggestions() },
                        onStartPickingMeetingPointOnMap = { stateHolder.startPickingMeetingPointOnMap() },
                        onCancelPickingMeetingPointOnMap = { stateHolder.cancelPickingMeetingPointOnMap() },
                        onPickMeetingPointOnMap = { coords -> stateHolder.selectCustomMeetingPointOnMap(coords) },
                        onConfirmMeetingPointOption = { option ->
                            stateHolder.confirmMeetingPoint(
                                meetingPointName = option.name,
                                meetingPointAddress = option.address,
                                meetingPointCoords = option.coordinates
                            )
                        },
                        onClearMeetingPoint = { stateHolder.clearConfirmedMeetingPoint() },
                        isNavigating = uiState.isInAppNavigationActive,
                        isRecalculatingNavigation = uiState.isRecalculatingNavigation,
                        liveGuidance = uiState.liveGuidance,
                        isVoiceGuidanceEnabled = uiState.isVoiceGuidanceEnabled,
                        onToggleVoiceGuidance = { stateHolder.toggleVoiceGuidance(it) },
                        onSdkGuidanceUpdated = { stateHolder.onNativeSdkGuidanceUpdated(it) },
                        onStartNavigation = { coords, label ->
                            stateHolder.startInAppNavigation(coords, label)
                        },
                        onStopNavigation = { stateHolder.stopInAppNavigation() },
                        onSendQuickStatus = { status ->
                            stateHolder.sendQuickConvoyStatus(status)
                        },
                        onCompleteTrip = { stateHolder.completeCurrentTrip() },
                        onCancelTrip = { stateHolder.cancelCurrentTrip() },
                        onShareInvite = { stateHolder.shareCurrentTripInvite() },
                        onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                    )
                }

                // Abas principais compartilham o shell de navegação inferior
                else -> {
                    MainNavigationShell(
                        currentScreen = uiState.currentScreen,
                        onSelectScreen = { screen -> stateHolder.navigateTo(screen) },
                        onPlusButtonClick = {
                            if (uiState.currentTrip.inviteCode.isNotBlank()) {
                                stateHolder.navigateTo(AppScreen.SHARED_MAP)
                            } else {
                                stateHolder.startNewRouteFlow()
                            }
                        }
                    ) { screen ->
                        when (screen) {
                            AppScreen.HOME -> {
                                HomeScreen(
                                    userName = uiState.userName,
                                    userHandle = uiState.userHandle,
                                    userVehicle = uiState.userVehicle,
                                    hasActiveTrip = uiState.currentTrip.inviteCode.isNotBlank(),
                                    activeTripCode = uiState.currentTrip.inviteCode,
                                    activeTripDestination = uiState.currentTrip.destinationName,
                                    recentTrips = uiState.recentTrips,
                                    onSearchDestinationClick = { stateHolder.startNewRouteFlow() },
                                    onEnterCodeClick = { stateHolder.navigateTo(AppScreen.JOIN_CODE) },
                                    onOpenActiveMapClick = { stateHolder.navigateTo(AppScreen.SHARED_MAP) },
                                    onRepeatTripClick = { item -> stateHolder.repeatHistoryTrip(item) },
                                    onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                                )
                            }

                            AppScreen.HISTORY -> {
                                HistoryScreen(
                                    userHandle = uiState.userHandle,
                                    userVehicle = uiState.userVehicle,
                                    recentTrips = uiState.recentTrips,
                                    activeTripCode = uiState.currentTrip.inviteCode,
                                    isSupabaseConnected = uiState.isSupabaseConnected,
                                    onOpenActiveMapClick = { stateHolder.navigateTo(AppScreen.SHARED_MAP) },
                                    onRepeatTripClick = { item ->
                                        stateHolder.repeatHistoryTrip(item)
                                    },
                                    onRejoinTripClick = { item ->
                                        stateHolder.rejoinHistoryTrip(item)
                                    },
                                    onDeleteTripClick = { itemId ->
                                        stateHolder.deleteHistoryTrip(itemId)
                                    },
                                    onRefreshHistory = { stateHolder.syncTripHistoryFromRemote() },
                                    onNavigateMenu = { target ->
                                        if (target == AppScreen.CONFIRM_ROUTE) {
                                            stateHolder.startNewRouteFlow()
                                        } else {
                                            stateHolder.navigateTo(target)
                                        }
                                    }
                                )
                            }

                            AppScreen.SETTINGS -> {
                                SettingsScreen(
                                    userHandle = uiState.userHandle,
                                    userVehicle = uiState.userVehicle,
                                    maxSeparationDistanceKm = uiState.maxSeparationDistanceKm,
                                    isSharingLocation = uiState.isSharingLocation,
                                    areNotificationsEnabled = uiState.areNotificationsEnabled,
                                    isVoiceGuidanceEnabled = uiState.isVoiceGuidanceEnabled,
                                    isSupabaseConnected = uiState.isSupabaseConnected,
                                    supabaseProjectUrl = uiState.supabaseProjectUrl,
                                    isCurrentUserHost = uiState.isCurrentUserTripHost,
                                    hasActiveRemoteTrip = uiState.currentTrip.inviteCode.isNotBlank() && uiState.isSupabaseConnected,
                                    isDemoModeEnabled = uiState.isDemoModeEnabled,
                                    themeMode = uiState.themeMode,
                                    onUpdateMaxDistance = { stateHolder.updateMaxSeparationThreshold(it) },
                                    onToggleSharingLocation = { stateHolder.toggleLocationSharing(it) },
                                    onToggleNotifications = { stateHolder.toggleNotifications(it) },
                                    onToggleVoiceGuidance = { stateHolder.toggleVoiceGuidance(it) },
                                    onToggleDemoMode = { stateHolder.toggleDemoMode(it) },
                                    onUpdateThemeMode = { stateHolder.updateThemeMode(it) },
                                    onTestNotification = { stateHolder.sendTestSeparationNotification() },
                                    onUpdateSupabaseCredentials = { url, key -> stateHolder.updateSupabaseCredentials(url, key) },
                                    onLogoutClick = { stateHolder.logoutUser() },
                                    onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                                )
                            }

                            AppScreen.PROFILE -> {
                                ProfileScreen(
                                    userName = uiState.userName,
                                    userVehicle = uiState.userVehicle,
                                    userRole = uiState.userRole,
                                    onSaveProfile = { name, vehicle, role ->
                                        stateHolder.updateProfile(name, vehicle, role)
                                    },
                                    onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                                )
                            }

                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}
