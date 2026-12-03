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
import com.letsdrive.app.ui.components.MainNavigationShell
import com.letsdrive.app.ui.screens.*
import com.letsdrive.app.ui.theme.FigmaDarkBg
import com.letsdrive.app.ui.theme.LetsDriveTheme

@Composable
fun App() {
    val stateHolder = remember { TripStateHolder() }
    val uiState by stateHolder.uiState.collectAsState()

    DisposableEffect(stateHolder) {
        onDispose { stateHolder.releaseResources() }
    }

    LetsDriveTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = FigmaDarkBg
        ) {
            when (uiState.currentScreen) {
                // Fluxo inicial sem barra inferior (Boas-vindas / Login / Cadastro)
                AppScreen.WELCOME -> {
                    WelcomeScreen(
                        onLoginClick = { stateHolder.navigateTo(AppScreen.LOGIN) },
                        onRegisterClick = { stateHolder.navigateTo(AppScreen.REGISTER) },
                        isLoading = uiState.isAuthLoading,
                        errorMessage = uiState.authErrorMessage,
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
                        onRegisterWithEmail = { name, email, vehicle, pass ->
                            stateHolder.registerWithEmail(name, email, vehicle, pass)
                        },
                        onQuickGuestLogin = { name, vehicle ->
                            stateHolder.quickGuestLogin(name, vehicle)
                        }
                    )
                }

                // Todas as telas autenticadas compartilham um único menu Liquid Glass com Backdrop Blur
                else -> {
                    MainNavigationShell(
                        currentScreen = uiState.currentScreen,
                        onSelectScreen = { screen -> stateHolder.navigateTo(screen) },
                        onPlusButtonClick = {
                            when (uiState.currentScreen) {
                                AppScreen.JOIN_CODE -> stateHolder.navigateTo(AppScreen.CONFIRM_ROUTE)
                                AppScreen.CONFIRM_ROUTE -> stateHolder.navigateTo(AppScreen.JOIN_CODE)
                                AppScreen.ROOM_CREATED -> stateHolder.navigateTo(AppScreen.SHARED_MAP)
                                else -> stateHolder.navigateTo(AppScreen.JOIN_CODE)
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
                                    onSearchDestinationClick = { stateHolder.navigateTo(AppScreen.CONFIRM_ROUTE) },
                                    onEnterCodeClick = { stateHolder.navigateTo(AppScreen.JOIN_CODE) },
                                    onOpenActiveMapClick = { stateHolder.navigateTo(AppScreen.SHARED_MAP) },
                                    onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                                )
                            }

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
                                    onCreateNewRouteClick = { stateHolder.navigateTo(AppScreen.CONFIRM_ROUTE) },
                                    onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                                )
                            }

                            AppScreen.CONFIRM_ROUTE -> {
                                ConfirmRouteScreen(
                                    userHandle = uiState.userHandle,
                                    userVehicle = uiState.userVehicle,
                                    initialTripName = if (uiState.currentTrip.inviteCode.isNotBlank()) {
                                        uiState.currentTrip.name
                                    } else {
                                        ""
                                    },
                                    initialOrigin = uiState.currentTrip.originAddress,
                                    initialDestination = uiState.currentTrip.destinationAddress,
                                    initialMaxDistanceKm = uiState.maxSeparationDistanceKm,
                                    initialRole = uiState.userRole,
                                    initialExtraStop = uiState.currentTrip.intermediateStopAddress,
                                    currentUserLocation = uiState.currentTrip.participants.firstOrNull()?.location
                                        ?: uiState.currentTrip.originCoordinates,
                                    isLoading = uiState.isRoomOperationLoading,
                                    errorMessage = uiState.roomOperationError,
                                    onClearError = { stateHolder.clearRoomError() },
                                    onConfirmRoute = { tripName, origin, dest, extraStop, maxDist, role ->
                                        stateHolder.confirmDestinationAndGenerateRoom(
                                            origin = origin,
                                            destination = dest,
                                            maxDistanceKm = maxDist,
                                            role = role,
                                            extraStop = extraStop,
                                            customTripName = tripName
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
                                    focusedParticipantId = uiState.focusedParticipantId,
                                    focusRequestRevision = uiState.focusRequestRevision,
                                    confirmedMeetingPointName = uiState.confirmedMeetingPointName,
                                    isHardwareGpsActive = uiState.isHardwareGpsActive,
                                    gpsStatus = uiState.gpsStatus,
                                    isCurrentUserHost = uiState.isCurrentUserTripHost,
                                    onFocusParticipant = { id -> stateHolder.focusParticipant(id) },
                                    onToggleSimulateSeparation = { stateHolder.toggleRouteSeparationSimulation() },
                                    onToggleSharingLocation = { stateHolder.toggleLocationSharing(it) },
                                    onRequestLocationPermission = { stateHolder.requestLocationPermission() },
                                    onConfirmMeetingPoint = { mpName -> stateHolder.confirmMeetingPoint(mpName) },
                                    onCompleteTrip = { stateHolder.completeCurrentTrip() },
                                    onCancelTrip = { stateHolder.cancelCurrentTrip() },
                                    onShareInvite = { stateHolder.shareCurrentTripInvite() },
                                    onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                                )
                            }

                            AppScreen.HISTORY -> {
                                HistoryScreen(
                                    userHandle = uiState.userHandle,
                                    userVehicle = uiState.userVehicle,
                                    recentTrips = uiState.recentTrips,
                                    onRepeatTripClick = { item ->
                                        stateHolder.onHistoryTripClicked(item)
                                    },
                                    onRefreshHistory = { stateHolder.syncTripHistoryFromRemote() },
                                    onNavigateMenu = { target -> stateHolder.navigateTo(target) }
                                )
                            }

                            AppScreen.SETTINGS -> {
                                SettingsScreen(
                                    userHandle = uiState.userHandle,
                                    userVehicle = uiState.userVehicle,
                                    maxSeparationDistanceKm = uiState.maxSeparationDistanceKm,
                                    isSharingLocation = uiState.isSharingLocation,
                                    areNotificationsEnabled = uiState.areNotificationsEnabled,
                                    isSupabaseConnected = uiState.isSupabaseConnected,
                                    supabaseProjectUrl = uiState.supabaseProjectUrl,
                                    isCurrentUserHost = uiState.isCurrentUserTripHost,
                                    hasActiveRemoteTrip = uiState.currentTrip.inviteCode.isNotBlank() && uiState.isSupabaseConnected,
                                    onUpdateMaxDistance = { stateHolder.updateMaxSeparationThreshold(it) },
                                    onToggleSharingLocation = { stateHolder.toggleLocationSharing(it) },
                                    onToggleNotifications = { stateHolder.toggleNotifications(it) },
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
