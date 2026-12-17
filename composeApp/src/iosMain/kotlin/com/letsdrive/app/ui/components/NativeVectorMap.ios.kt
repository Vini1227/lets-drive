package com.letsdrive.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.letsdrive.app.data.location.LiveNavigationGuidance
import com.letsdrive.app.data.location.SmoothedParticipantPose
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.Participant

actual fun isNativeVectorMapAvailable(): Boolean = false

@Composable
actual fun NativeVectorMapView(
    participants: List<Participant>,
    smoothedPoses: Map<String, SmoothedParticipantPose>,
    focusedParticipantId: String?,
    focusRequestRevision: Int,
    selectedMeetingPointName: String?,
    destinationName: String,
    originCoordinates: LatLng,
    destinationCoordinates: LatLng,
    intermediateStopName: String?,
    intermediateStopCoordinates: LatLng?,
    routeGeometry: List<LatLng>,
    meetingPointCoordinates: LatLng?,
    deviationRoutesByParticipant: Map<String, List<LatLng>>,
    alternativeMeetingPoints: List<MeetingPointSuggestion>,
    isPickingLocationOnMap: Boolean,
    onMapLocationPicked: ((LatLng) -> Unit)?,
    isNavigating: Boolean,
    navigationPolyline: List<LatLng>,
    nextManeuverPoint: LatLng?,
    interactiveGestures: Boolean,
    showMapControls: Boolean,
    isDarkTheme: Boolean,
    isVoiceGuidanceEnabled: Boolean,
    onSdkGuidanceUpdated: ((LiveNavigationGuidance) -> Unit)?,
    onSelectParticipant: (String) -> Unit,
    modifier: Modifier
) = Unit
