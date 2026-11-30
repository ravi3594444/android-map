package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.agent.AgentLongTermMemory
import com.example.data.agent.AgentMemoryStore
import com.example.data.agent.AgentShortTermMemory
import com.example.data.model.AiAccuracyResult
import com.example.data.model.AiTaskState
import com.example.data.model.BleRelayStatus
import com.example.data.model.CoAssistantMessage
import com.example.data.model.CoPilotMapPin
import com.example.data.model.ConnectedFriend
import com.example.data.model.DeviceCategory
import com.example.data.model.FriendLink
import com.example.data.model.GroupMessage
import com.example.data.model.GroupMessageType
import com.example.data.model.JourneyStopEvent
import com.example.data.model.LiveBeacon
import com.example.data.model.LocationSourceMode
import com.example.data.model.MapDetailMode
import com.example.data.model.MapDimensionMode
import com.example.data.model.MapSurfaceType
import com.example.data.model.MeetupCalculationResult
import com.example.data.model.MeetupOriginPoint
import com.example.data.model.MotionTelemetry
import com.example.data.model.RoadRouteOverlay
import com.example.data.model.ScannedBleDevice
import com.example.data.model.SquadGroup
import com.example.data.model.StayOption
import com.example.data.model.StopwatchEtaState
import com.example.data.model.TrackedDevice
import com.example.data.model.TripChecklistItem
import com.example.data.model.TripPlan
import com.example.data.model.TripStatus
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WebSocketStatus
import com.example.data.repository.DeviceTrackerStore
import com.example.data.repository.PendingBleSighting
import com.example.data.repository.WaylineRepository
import com.example.data.service.BleOfflineBeaconService
import com.example.data.service.DeviceSoundFinder
import com.example.data.service.GeoMath
import com.example.data.service.IncomingWsFriendFrame
import com.example.data.service.LiveLocationWebSocketClient
import com.example.data.service.SensorLocationService
import com.example.data.service.WaylineAiService
import com.example.ui.components.WaylineToast
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

enum class WaylineTab {
    CIRCLE,
    DEVICES,
    MEETUP,
    TRIP
}

enum class SheetDetent {
    PEEK,
    HALF,
    EXPANDED
}

sealed interface WaylineOverlay {
    data object None : WaylineOverlay
    data class Chat(
        val threadId: String,
        val title: String,
        val subtitle: String,
        val isDirect: Boolean,
        val friendUid: String? = null
    ) : WaylineOverlay
    data object EditProfile : WaylineOverlay
    data object PrivacyPolicy : WaylineOverlay
}

data class CustomDestinationPin(
    val label: String,
    val latitude: Double,
    val longitude: Double
)

data class TripLogEntry(
    val id: String,
    val destinationLabel: String,
    val elapsedMs: Long,
    val distanceKm: Double,
    val traveledDistanceKm: Double = 0.0,
    val peakSpeedKmh: Double,
    val averageSpeedKmh: Double = 0.0,
    val minMovingSpeedKmh: Double? = null,
    val stopCount: Int = 0,
    val recordedAtMs: Long,
    val targetLat: Double?,
    val targetLng: Double?
)

data class MapControlState(
    val dimensionMode: MapDimensionMode = MapDimensionMode.MODE_3D,
    val detailMode: MapDetailMode = MapDetailMode.MEDIUM,
    val surfaceType: MapSurfaceType = MapSurfaceType.DEFAULT,
    val trafficEnabled: Boolean = false,
    val buildingsEnabled: Boolean = true,
    val tiltDegrees: Float = 48f,
    val satelliteMode: Boolean = false,
    val modeTriggerId: Int = 0,
    val darkMapStyle: Boolean = false,
    val focusLat: Double? = null,
    val focusLng: Double? = null,
    val focusTriggerId: Int = 0,
    val selectedFriendUid: String? = null,
    val customDestination: CustomDestinationPin? = null,
    val activeRoadRoute: RoadRouteOverlay? = null,
    val coPilotPins: List<CoPilotMapPin> = emptyList()
)

class WaylineViewModel(
    private val repository: WaylineRepository,
    private val aiService: WaylineAiService,
    private val sensorService: SensorLocationService,
    private val wsClient: LiveLocationWebSocketClient,
    private val memoryStore: AgentMemoryStore,
    private val deviceStore: DeviceTrackerStore,
    private val bleService: BleOfflineBeaconService,
    private val soundFinder: DeviceSoundFinder,
    private val currentUserId: String?,
    private val firebaseUser: FirebaseUser?
) : ViewModel() {

    val activeSessionId: String = currentUserId ?: "local_you"
    private val isCloudSignedIn: Boolean = !currentUserId.isNullOrBlank() && firebaseUser != null

    val thisPhoneDeviceId: String = deviceStore.thisPhoneDeviceId
    val telemetry: StateFlow<MotionTelemetry> = sensorService.telemetry
    val wsStatus: StateFlow<WebSocketStatus> = wsClient.status
    val bleRelayStatus: StateFlow<BleRelayStatus> = bleService.status
    val scannedBleDevices: StateFlow<List<ScannedBleDevice>> = bleService.scannedDevices
    val ringingDeviceId: StateFlow<String?> = soundFinder.ringingDeviceId

    private val _selectedDeviceId = MutableStateFlow<String?>(null)
    val selectedDeviceId: StateFlow<String?> = _selectedDeviceId.asStateFlow()

    private val _activeTab = MutableStateFlow(WaylineTab.CIRCLE)
    val activeTab: StateFlow<WaylineTab> = _activeTab.asStateFlow()

    private val _activeOverlay = MutableStateFlow<WaylineOverlay>(WaylineOverlay.None)
    val activeOverlay: StateFlow<WaylineOverlay> = _activeOverlay.asStateFlow()

    private val _sheetDetent = MutableStateFlow(SheetDetent.PEEK)
    val sheetDetent: StateFlow<SheetDetent> = _sheetDetent.asStateFlow()

    private val _mapState = MutableStateFlow(MapControlState())
    val mapState: StateFlow<MapControlState> = _mapState.asStateFlow()

    // Dedicated member detail sheet state preserved across Chat navigation & Back presses
    private val _selectedMemberUid = MutableStateFlow<String?>(null)
    val selectedMemberUid: StateFlow<String?> = _selectedMemberUid.asStateFlow()

    // Draft text keyed by threadId so Back -> reopen restores draft seamlessly
    private val _chatDrafts = MutableStateFlow<Map<String, String>>(emptyMap())
    val chatDrafts: StateFlow<Map<String, String>> = _chatDrafts.asStateFlow()

    private val _shareLocationWithCircle = MutableStateFlow(true)
    val shareLocationWithCircle: StateFlow<Boolean> = _shareLocationWithCircle.asStateFlow()

    private val _streamRetryTrigger = MutableStateFlow(0)

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    // Stacked notification toasts (Rule 19: latest on top, Rule 5: optional Undo action)
    private val _toasts = MutableStateFlow<List<WaylineToast>>(emptyList())
    val toasts: StateFlow<List<WaylineToast>> = _toasts.asStateFlow()

    // Stepped system status progress for AI operations (Rule 18)
    private val _meetupProgress = MutableStateFlow<Pair<Float, String>?>(null)
    val meetupProgress: StateFlow<Pair<Float, String>?> = _meetupProgress.asStateFlow()

    private val _aiPrecisionProgress = MutableStateFlow<Pair<Float, String>?>(null)
    val aiPrecisionProgress: StateFlow<Pair<Float, String>?> = _aiPrecisionProgress.asStateFlow()

    // --- MINI CO-ASSISTANT & TRIP ROUTE PLANNER STATE ---
    private val _coAssistantOpen = MutableStateFlow(false)
    val coAssistantOpen: StateFlow<Boolean> = _coAssistantOpen.asStateFlow()

    private val _coAssistantMessages = MutableStateFlow<List<CoAssistantMessage>>(emptyList())
    val coAssistantMessages: StateFlow<List<CoAssistantMessage>> = _coAssistantMessages.asStateFlow()

    private val _coAssistantLoading = MutableStateFlow(false)
    val coAssistantLoading: StateFlow<Boolean> = _coAssistantLoading.asStateFlow()

    private val _coAssistantProgress = MutableStateFlow<Pair<Float, String>?>(null)
    val coAssistantProgress: StateFlow<Pair<Float, String>?> = _coAssistantProgress.asStateFlow()

    val longTermMemory: StateFlow<AgentLongTermMemory> = memoryStore.longTerm
    val shortTermMemory: StateFlow<AgentShortTermMemory> = memoryStore.shortTerm

    private val _tripChecklist = MutableStateFlow<List<TripChecklistItem>>(emptyList())
    val tripChecklist: StateFlow<List<TripChecklistItem>> = _tripChecklist.asStateFlow()

    private val _wsOverrides = MutableStateFlow<Map<String, IncomingWsFriendFrame>>(emptyMap())

    // --- LOCAL PREVIEW STATE (zero unauthenticated Firestore calls) ---
    private val _localProfile = MutableStateFlow(
        UserProfile(
            id = activeSessionId,
            userId = activeSessionId,
            displayName = firebaseUser?.displayName?.takeIf { it.isNotBlank() } ?: "You",
            inviteCode = "WL-84K9MX",
            photoUrl = firebaseUser?.photoUrl?.toString(),
            latitude = telemetry.value.latitude,
            longitude = telemetry.value.longitude,
            gpsActive = telemetry.value.gpsActive,
            internetActive = telemetry.value.internetActive
        )
    )
    private val _localPhotoOverride = MutableStateFlow<String?>(deviceStore.getSavedLocalAvatar(activeSessionId))
    val localPhotoOverride: StateFlow<String?> = _localPhotoOverride.asStateFlow()

    private val _localFriends = MutableStateFlow<List<ConnectedFriend>>(emptyList())
    private val _localGroups = MutableStateFlow<List<SquadGroup>>(
        listOf(
            SquadGroup(
                id = "local_downtown_crew",
                ownerId = activeSessionId,
                name = "Downtown Crew",
                description = "Live circle radar & meetup chat",
                joinCode = "GRP-WAY101",
                memberUids = listOf(activeSessionId),
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
        )
    )
    private val _localMessagesByThread = MutableStateFlow<Map<String, List<GroupMessage>>>(emptyMap())
    private val _localTrips = MutableStateFlow<List<TripPlan>>(emptyList())
    private val _tripHistory = MutableStateFlow<List<TripLogEntry>>(emptyList())
    val tripHistory: StateFlow<List<TripLogEntry>> = _tripHistory.asStateFlow()

    // Offline-first device cache hydrated from DeviceTrackerStore (always includes this phone)
    private val _localDevices = MutableStateFlow<List<TrackedDevice>>(buildInitialDevices())

    // --- STREAMS (strictly gated so Firestore is NEVER queried when unauthenticated) ---

    @OptIn(ExperimentalCoroutinesApi::class)
    val profileState: StateFlow<UiState<UserProfile?>> = if (isCloudSignedIn && currentUserId != null) {
        _streamRetryTrigger.flatMapLatest {
            repository.observeUserProfile(currentUserId)
                .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error((fsError ?: error).message ?: "Failed to load profile"))
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    } else {
        _localProfile
            .map<UserProfile, UiState<UserProfile?>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(_localProfile.value))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val friendsState: StateFlow<UiState<List<ConnectedFriend>>> = if (isCloudSignedIn && currentUserId != null) {
        _streamRetryTrigger.flatMapLatest {
            combine(
                repository.observeConnectedFriendsWithBeacons(currentUserId),
                _wsOverrides
            ) { firestoreFriends, wsFrames ->
                mergeWsOverrides(firestoreFriends, wsFrames)
            }
                .map<List<ConnectedFriend>, UiState<List<ConnectedFriend>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error((fsError ?: error).message ?: "Failed to observe people"))
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    } else {
        combine(_localFriends, _wsOverrides) { localList, wsFrames ->
            mergeWsOverrides(localList, wsFrames)
        }
            .map<List<ConnectedFriend>, UiState<List<ConnectedFriend>>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val groupsState: StateFlow<UiState<List<SquadGroup>>> = if (isCloudSignedIn && currentUserId != null) {
        _streamRetryTrigger.flatMapLatest {
            repository.observeGroups(currentUserId)
                .map<List<SquadGroup>, UiState<List<SquadGroup>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error((fsError ?: error).message ?: "Failed to load circles"))
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    } else {
        _localGroups
            .map<List<SquadGroup>, UiState<List<SquadGroup>>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(_localGroups.value))
    }

    private val _selectedGroupId = MutableStateFlow<String?>(if (isCloudSignedIn) null else "local_downtown_crew")
    val selectedGroupId: StateFlow<String?> = _selectedGroupId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeChatMessagesState: StateFlow<UiState<List<GroupMessage>>> = combine(
        _activeOverlay,
        _selectedGroupId
    ) { overlay, selectedGroup ->
        when (overlay) {
            is WaylineOverlay.Chat -> overlay.threadId
            else -> selectedGroup ?: ""
        }
    }.flatMapLatest { threadId ->
        if (threadId.isBlank()) {
            flowOf(UiState.Success(emptyList()))
        } else if (isCloudSignedIn && currentUserId != null) {
            repository.observeGroupMessages(threadId, currentUserId)
                .map<List<GroupMessage>, UiState<List<GroupMessage>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Success(_localMessagesByThread.value[threadId].orEmpty()))
                }
        } else {
            _localMessagesByThread.map { byThread ->
                UiState.Success(byThread[threadId].orEmpty())
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    @OptIn(ExperimentalCoroutinesApi::class)
    val tripsState: StateFlow<UiState<List<TripPlan>>> = if (isCloudSignedIn && currentUserId != null) {
        _streamRetryTrigger.flatMapLatest {
            repository.observeTrips(currentUserId)
                .map<List<TripPlan>, UiState<List<TripPlan>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error((fsError ?: error).message ?: "Failed to load trips"))
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    } else {
        _localTrips
            .map<List<TripPlan>, UiState<List<TripPlan>>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))
    }

    val devicesState: StateFlow<List<TrackedDevice>> = if (isCloudSignedIn && currentUserId != null) {
        combine(
            repository.observeTrackedDevices(currentUserId)
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    emit(_localDevices.value)
                },
            _localDevices,
            telemetry
        ) { cloudList, localFallback, liveTelemetry ->
            mergeTrackedDevices(
                sourceList = if (cloudList.isNotEmpty()) cloudList else localFallback,
                liveTelemetry = liveTelemetry
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), _localDevices.value)
    } else {
        combine(_localDevices, telemetry) { localList, liveTelemetry ->
            mergeTrackedDevices(sourceList = localList, liveTelemetry = liveTelemetry)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), _localDevices.value)
    }

    // --- STOPWATCH & ACCELEROMETER ETA STATE ---

    private val _stopwatchState = MutableStateFlow(StopwatchEtaState())
    val stopwatchState: StateFlow<StopwatchEtaState> = _stopwatchState.asStateFlow()
    private var stopwatchJob: Job? = null
    private var stopwatchAccumulatedMs = 0L
    private var stopwatchLastTickMs = 0L
    private var journeySpeedWeightedSum = 0.0
    private var journeyMovingMs = 0L
    private var journeyStoppedMs = 0L
    private var journeyTraveledKm = 0.0
    private var lastJourneyLat: Double? = null
    private var lastJourneyLng: Double? = null
    private var stillnessAccumMs = 0L
    private var motionResumeAccumMs = 0L
    private var activeStopId: String? = null
    private var activeStopStartedAtMs = 0L
    private var journeyStops = mutableListOf<JourneyStopEvent>()

    // --- AI PRECISION & MULTI-CITY MEETUP STATE ---

    private val _aiAccuracyState = MutableStateFlow<AiTaskState<AiAccuracyResult>>(AiTaskState.Idle)
    val aiAccuracyState: StateFlow<AiTaskState<AiAccuracyResult>> = _aiAccuracyState.asStateFlow()

    private val _meetupOrigins = MutableStateFlow<List<MeetupOriginPoint>>(
        listOf(
            GeoMath.PresetIndiaCities[0], // New Delhi
            GeoMath.PresetIndiaCities[1], // Patna, Bihar
            GeoMath.PresetIndiaCities[2]  // Panaji, Goa
        )
    )
    val meetupOrigins: StateFlow<List<MeetupOriginPoint>> = _meetupOrigins.asStateFlow()

    private val _meetupResultState = MutableStateFlow<AiTaskState<MeetupCalculationResult>>(AiTaskState.Idle)
    val meetupResultState: StateFlow<AiTaskState<MeetupCalculationResult>> = _meetupResultState.asStateFlow()

    private var lastSyncedLat = Double.NaN
    private var lastSyncedLng = Double.NaN
    private var lastSyncedGps = false
    private var lastSyncedNet = false
    private var lastFirestoreSyncMs = 0L
    private var lastDeviceCloudSyncMs = 0L
    private var profileBootstrapped = false

    init {
        sensorService.start()
        bleService.registerLifecycleReceivers()
        if (isCloudSignedIn) {
            bootstrapProfile()
        }
        observeWebSocketFrames()
        observeDevicesAndRemoteRing()
        observeLowBatteryCheckpoints()
        observeBluetoothAclDisconnects()
        observeForeignBleSightings()
        if (deviceStore.isRelayEnabledPreference() && bleService.hasAllBlePermissions()) {
            bleService.startOfflineRelay(deviceStore.thisPhoneDeviceToken)
        }
        startLocationBroadcastLoop()
        autoSelectFirstGroup()
    }

    private fun buildInitialDevices(): List<TrackedDevice> {
        val cached = deviceStore.loadCachedDevices()
        return mergeTrackedDevices(cached, telemetry.value)
    }

    private fun buildThisPhoneDevice(existing: TrackedDevice?, t: MotionTelemetry): TrackedDevice {
        val quantizedSeenAt = (t.sampleTimestampMs / 30_000L) * 30_000L
        return TrackedDevice(
            id = thisPhoneDeviceId,
            ownerUid = activeSessionId,
            deviceId = thisPhoneDeviceId,
            name = existing?.name?.takeIf { it.isNotBlank() } ?: deviceStore.thisPhoneDefaultName,
            category = DeviceCategory.PHONE.name,
            deviceToken = existing?.deviceToken?.takeIf { it.length in 16..32 } ?: deviceStore.thisPhoneDeviceToken,
            bleAddress = existing?.bleAddress,
            latitude = t.latitude,
            longitude = t.longitude,
            accuracyMeters = t.accuracyMeters,
            batteryPercent = t.batteryPercent,
            locationSource = t.locationSource.name,
            lostModeEnabled = existing?.lostModeEnabled ?: false,
            lostModeMessage = existing?.lostModeMessage,
            ringRequestedAt = existing?.ringRequestedAt ?: 0L,
            lastDisconnectedAt = existing?.lastDisconnectedAt ?: 0L,
            lastSeenAt = quantizedSeenAt.takeIf { it > 0L } ?: (existing?.lastSeenAt ?: System.currentTimeMillis()),
            isOfflineRelayed = false
        )
    }

    private fun mergeTrackedDevices(
        sourceList: List<TrackedDevice>,
        liveTelemetry: MotionTelemetry
    ): List<TrackedDevice> {
        val existingThisPhone = sourceList.firstOrNull { it.deviceId == thisPhoneDeviceId }
        val updatedThisPhone = buildThisPhoneDevice(existingThisPhone, liveTelemetry)
        val others = sourceList
            .filterNot { it.deviceId == thisPhoneDeviceId }
            .sortedByDescending { it.lastSeenAt }
        return listOf(updatedThisPhone) + others
    }

    private fun observeDevicesAndRemoteRing() {
        viewModelScope.launch {
            devicesState.collect { devices ->
                deviceStore.saveCachedDevices(devices)
                val thisPhone = devices.firstOrNull { it.deviceId == thisPhoneDeviceId } ?: return@collect
                val remoteRingTs = thisPhone.ringRequestedAt
                val lastHandled = deviceStore.getLastHandledRingTimestamp()
                val ageMs = System.currentTimeMillis() - remoteRingTs
                if (remoteRingTs > lastHandled && ageMs in 0L..120_000L) {
                    deviceStore.setLastHandledRingTimestamp(remoteRingTs)
                    soundFinder.playFinderChime(thisPhoneDeviceId)
                    pushToast("Remote Play Sound triggered on this phone")
                }
            }
        }
    }

    private fun observeLowBatteryCheckpoints() {
        viewModelScope.launch {
            sensorService.lowBatteryCheckpoints.collect { event ->
                val currentPhone = devicesState.value
                    .firstOrNull { it.deviceId == thisPhoneDeviceId }
                    ?.copy(
                        latitude = event.latitude,
                        longitude = event.longitude,
                        accuracyMeters = event.accuracyMeters,
                        batteryPercent = event.batteryPercent,
                        locationSource = event.locationSource.name,
                        lastSeenAt = event.timestampMs
                    ) ?: buildThisPhoneDevice(null, telemetry.value).copy(
                    batteryPercent = event.batteryPercent
                )
                val updatedList = listOf(currentPhone) + devicesState.value.filterNot { it.deviceId == thisPhoneDeviceId }
                _localDevices.value = updatedList
                deviceStore.saveCachedDevices(updatedList, synchronous = true)

                val uid = currentUserId
                if (isCloudSignedIn && uid != null) {
                    repository.upsertTrackedDevice(uid, currentPhone)
                }
                pushToast("Low-battery pin saved (${event.batteryPercent}%)")
            }
        }
    }

    private fun observeBluetoothAclDisconnects() {
        viewModelScope.launch {
            bleService.aclDisconnectEvents.collect { event ->
                val matched = devicesState.value.firstOrNull { dev ->
                    dev.deviceId != thisPhoneDeviceId && (
                        (!dev.bleAddress.isNullOrBlank() && dev.bleAddress.equals(event.bleAddress, ignoreCase = true)) ||
                            dev.name.equals(event.deviceName, ignoreCase = true)
                        )
                } ?: return@collect

                val t = telemetry.value
                val pinned = matched.copy(
                    latitude = t.latitude,
                    longitude = t.longitude,
                    accuracyMeters = t.accuracyMeters,
                    locationSource = LocationSourceMode.LAST_DISCONNECTED.name,
                    lastDisconnectedAt = event.disconnectedAtMs,
                    lastSeenAt = event.disconnectedAtMs,
                    isOfflineRelayed = false
                )
                _localDevices.update { list ->
                    list.map { if (it.deviceId == pinned.deviceId) pinned else it }
                }
                val uid = currentUserId
                if (isCloudSignedIn && uid != null) {
                    repository.upsertTrackedDevice(uid, pinned)
                }
                pushToast("Saved last-disconnected pin for ${pinned.name}")
            }
        }
    }

    private fun observeForeignBleSightings() {
        viewModelScope.launch {
            bleService.foreignSightings.collect { sighting ->
                val t = telemetry.value
                val pending = PendingBleSighting(
                    deviceToken = sighting.deviceToken,
                    latitude = t.latitude,
                    longitude = t.longitude,
                    accuracyMeters = t.accuracyMeters,
                    rssiDbm = sighting.rssiDbm,
                    capturedAtMs = sighting.seenAtMs
                )
                if (isCloudSignedIn && t.internetActive) {
                    repository.uploadBleSighting(
                        deviceToken = pending.deviceToken,
                        latitude = pending.latitude,
                        longitude = pending.longitude,
                        accuracyMeters = pending.accuracyMeters,
                        rssiDbm = pending.rssiDbm
                    ).onSuccess {
                        bleService.incrementRelayedCount()
                    }.onFailure {
                        deviceStore.enqueuePendingSighting(pending)
                    }
                } else {
                    deviceStore.enqueuePendingSighting(pending)
                }
            }
        }
    }

    private suspend fun flushPendingBleSightings() {
        if (!isCloudSignedIn || !telemetry.value.internetActive) return
        val queued = deviceStore.loadPendingSightings()
        if (queued.isEmpty()) return
        val remaining = mutableListOf<PendingBleSighting>()
        queued.forEach { s ->
            val res = repository.uploadBleSighting(
                deviceToken = s.deviceToken,
                latitude = s.latitude,
                longitude = s.longitude,
                accuracyMeters = s.accuracyMeters,
                rssiDbm = s.rssiDbm
            )
            if (res.isSuccess) {
                bleService.incrementRelayedCount()
            } else {
                remaining.add(s)
            }
        }
        deviceStore.savePendingSightings(remaining)
    }

    private fun mergeWsOverrides(
        baseList: List<ConnectedFriend>,
        wsFrames: Map<String, IncomingWsFriendFrame>
    ): List<ConnectedFriend> {
        return baseList.map { friend ->
            val wsFrame = wsFrames[friend.link.friendUid]
            val fsMs = friend.beacon?.updatedAt?.toDate()?.time ?: 0L
            if (wsFrame != null && wsFrame.timestampMs >= fsMs) {
                friend.copy(
                    wsOverrideLat = wsFrame.latitude,
                    wsOverrideLng = wsFrame.longitude,
                    wsSpeedKmh = wsFrame.speedKmh,
                    wsGpsActive = wsFrame.gpsActive,
                    wsInternetActive = wsFrame.internetActive,
                    wsUpdatedAtMs = wsFrame.timestampMs
                )
            } else {
                friend
            }
        }
    }

    private fun bootstrapProfile() {
        val user = firebaseUser ?: return
        viewModelScope.launch {
            val t = telemetry.value
            val result = repository.ensureUserProfileAndBeacon(
                user = user,
                initialLat = t.latitude,
                initialLng = t.longitude,
                gpsActive = t.gpsActive,
                internetActive = t.internetActive
            )
            result.onSuccess { profile ->
                profileBootstrapped = true
                _shareLocationWithCircle.value = profile.shareLocationWithCircle
                if (profile.bleRelayEnabled && bleService.hasAllBlePermissions() && !bleService.status.value.relayEnabled) {
                    deviceStore.setRelayEnabledPreference(true)
                    bleService.startOfflineRelay(deviceStore.thisPhoneDeviceToken)
                }
                if (!profile.wsRelayUrl.isNullOrBlank()) {
                    connectWebSocketRelay(profile.wsRelayUrl)
                }
            }.onFailure { err ->
                pushToast(com.example.ui.components.FriendlyErrorMapper.toFriendlyMessage(err.localizedMessage, "Couldn't sync your profile right now."))
            }
        }
    }

    private fun observeWebSocketFrames() {
        viewModelScope.launch {
            wsClient.incomingFrames.collect { frame ->
                _wsOverrides.update { current -> current + (frame.userId to frame) }
            }
        }
        viewModelScope.launch {
            friendsState.collect { state ->
                if (state is UiState.Success) {
                    wsClient.updateSubscribedFriends(state.data.map { it.link.friendUid })
                }
            }
        }
    }

    private fun autoSelectFirstGroup() {
        viewModelScope.launch {
            groupsState.collect { state ->
                if (state is UiState.Success && state.data.isNotEmpty() && _selectedGroupId.value == null) {
                    _selectedGroupId.value = state.data.first().id
                }
            }
        }
    }

    private fun startLocationBroadcastLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(3_000L)
                val t = telemetry.value
                val sharing = _shareLocationWithCircle.value
                val effectiveGps = t.gpsActive && sharing
                val profile = (profileState.value as? UiState.Success)?.data
                val displayName = profile?.displayName ?: "You"

                if (sharing) {
                    wsClient.sendLocationUpdate(
                        displayName = displayName,
                        latitude = t.latitude,
                        longitude = t.longitude,
                        accuracyMeters = t.accuracyMeters,
                        speedKmh = t.fusedSpeedKmh,
                        heading = t.headingDegrees,
                        accelMagnitude = t.accelLinearMs2,
                        gpsActive = effectiveGps,
                        internetActive = t.internetActive
                    )
                }

                val uid = currentUserId
                if (isCloudSignedIn && uid != null && profileBootstrapped) {
                    val now = System.currentTimeMillis()
                    val movedKm = if (lastSyncedLat.isNaN()) 1.0 else {
                        GeoMath.distanceKm(lastSyncedLat, lastSyncedLng, t.latitude, t.longitude)
                    }
                    val statusChanged = (effectiveGps != lastSyncedGps) || (t.internetActive != lastSyncedNet)
                    if (movedKm > 0.008 || statusChanged || (now - lastFirestoreSyncMs) >= 15_000L) {
                        val aiBoosted = _aiAccuracyState.value is AiTaskState.Success
                        val aiNote = (_aiAccuracyState.value as? AiTaskState.Success)?.data?.insightSummary
                        repository.updateLiveLocation(
                            userId = uid,
                            latitude = t.latitude,
                            longitude = t.longitude,
                            accuracyMeters = t.accuracyMeters,
                            speedKmh = t.fusedSpeedKmh,
                            heading = t.headingDegrees,
                            gpsActive = effectiveGps,
                            internetActive = t.internetActive,
                            aiEnhanced = aiBoosted,
                            aiSummary = aiNote
                        )
                        lastSyncedLat = t.latitude
                        lastSyncedLng = t.longitude
                        lastSyncedGps = effectiveGps
                        lastSyncedNet = t.internetActive
                        lastFirestoreSyncMs = now
                    }
                    if (lastDeviceCloudSyncMs == 0L || (now - lastDeviceCloudSyncMs) >= 30_000L || movedKm > 0.025) {
                        val thisPhone = devicesState.value.firstOrNull { it.deviceId == thisPhoneDeviceId }
                            ?: buildThisPhoneDevice(null, t)
                        repository.upsertTrackedDevice(uid, thisPhone)
                        lastDeviceCloudSyncMs = now
                    }
                    flushPendingBleSightings()
                } else {
                    _localProfile.update {
                        it.copy(
                            latitude = t.latitude,
                            longitude = t.longitude,
                            accuracyMeters = t.accuracyMeters,
                            speedKmh = t.fusedSpeedKmh,
                            heading = t.headingDegrees,
                            gpsActive = effectiveGps,
                            internetActive = t.internetActive
                        )
                    }
                }
            }
        }
    }

    fun onLocationPermissionResult() {
        sensorService.refreshLocationPermissionAndStartGps()
    }

    // --- NAVIGATION & OVERLAY FLOWS ---

    fun selectTab(tab: WaylineTab) {
        _activeOverlay.value = WaylineOverlay.None
        _activeTab.value = tab
    }

    fun openCircleChat() {
        val group = activeGroupOrNull()
        val threadId = group?.id ?: "local_downtown_crew"
        val title = group?.name ?: "Downtown Crew"
        val count = group?.memberUids?.size ?: 1
        _activeOverlay.value = WaylineOverlay.Chat(
            threadId = threadId,
            title = title,
            subtitle = "$count ${if (count == 1) "member" else "members"}",
            isDirect = false,
            friendUid = null
        )
    }

    fun openCircleChatById(groupId: String) {
        val group = (groupsState.value as? UiState.Success)?.data
            ?.firstOrNull { it.id == groupId } ?: return
        _selectedGroupId.value = group.id
        val count = group.memberUids.size
        _activeOverlay.value = WaylineOverlay.Chat(
            threadId = group.id,
            title = group.name,
            subtitle = "$count ${if (count == 1) "member" else "members"}",
            isDirect = false,
            friendUid = null
        )
    }

    fun openDirectChat(friend: ConnectedFriend) {
        val dist = GeoMath.distanceKm(telemetry.value.latitude, telemetry.value.longitude, friend.latitude, friend.longitude)
        val status = if (friend.isLiveGreen) "Live · ${GeoMath.formatDistance(dist)}" else "Last seen · ${GeoMath.formatDistance(dist)}"
        val uid = currentUserId
        val dmThreadId = if (isCloudSignedIn && uid != null) {
            val id = repository.directMessageGroupId(uid, friend.link.friendUid)
            val alreadyExists = (groupsState.value as? UiState.Success)?.data?.any { it.id == id } == true
            viewModelScope.launch {
                repository.ensureDirectMessageRoom(
                    userId = uid,
                    friendUid = friend.link.friendUid,
                    friendDisplayName = friend.displayName,
                    alreadyExistsLocally = alreadyExists
                )
            }
            id
        } else {
            "dm_${friend.link.friendUid}"
        }
        _activeOverlay.value = WaylineOverlay.Chat(
            threadId = dmThreadId,
            title = friend.displayName,
            subtitle = status,
            isDirect = true,
            friendUid = friend.link.friendUid
        )
    }

    fun openEditProfile() {
        _activeOverlay.value = WaylineOverlay.EditProfile
    }

    fun openPrivacyPolicy() {
        _activeOverlay.value = WaylineOverlay.PrivacyPolicy
    }

    fun closeOverlay() {
        _activeOverlay.value = WaylineOverlay.None
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        sensorService.setForegroundActive(inForeground)
    }

    fun retryCloudStreams() {
        _streamRetryTrigger.update { it + 1 }
        sensorService.refreshLocationPermissionAndStartGps()
        pushToast("Refreshing cloud sync…")
    }

    fun setShareLocationWithCircle(enabled: Boolean) {
        _shareLocationWithCircle.value = enabled
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.updatePrivacyPreferences(uid, shareLocationWithCircle = enabled)
            }
        }
        pushToast(if (enabled) "Live location sharing enabled" else "Live location sharing paused")
    }

    fun clearLocalAppData() {
        deviceStore.clearLocalCache(activeSessionId)
        sensorService.clearCachedLocation()
        memoryStore.clearAllLongTerm()
        memoryStore.clearShortTerm()
        _localPhotoOverride.value = null
        pushToast("Cleared on-device cache & AI memory")
    }

    fun deleteCloudAccountAndData(onComplete: () -> Unit) {
        val uid = currentUserId
        if (!isCloudSignedIn || uid == null) {
            clearLocalAppData()
            onComplete()
            return
        }
        if (_isDeletingAccount.value) return
        _isDeletingAccount.value = true
        viewModelScope.launch {
            val inviteCode = (profileState.value as? UiState.Success)?.data?.inviteCode
            bleService.stopOfflineRelay()
            wsClient.disconnect()
            val result = repository.deleteAllUserCloudData(uid, inviteCode)
            clearLocalAppData()
            _isDeletingAccount.value = false
            result.onSuccess {
                _activeOverlay.value = WaylineOverlay.None
                onComplete()
            }.onFailure { err ->
                pushToast(
                    com.example.ui.components.FriendlyErrorMapper.toFriendlyMessage(
                        err.localizedMessage,
                        "Couldn't delete cloud data right now. Check your connection and try again."
                    )
                )
            }
        }
    }

    fun openPlaceOnMapFromChat(label: String, lat: Double, lng: Double) {
        _activeOverlay.value = WaylineOverlay.None
        _activeTab.value = WaylineTab.CIRCLE
        _selectedMemberUid.value = null
        _sheetDetent.value = SheetDetent.PEEK
        setCustomDestination(label, lat, lng)
    }

    fun updateChatDraft(threadId: String, draft: String) {
        _chatDrafts.update { current -> current + (threadId to draft) }
    }

    fun setSheetDetent(detent: SheetDetent) {
        _sheetDetent.value = detent
    }

    fun cycleSheetDetent() {
        _sheetDetent.update {
            when (it) {
                SheetDetent.PEEK -> SheetDetent.HALF
                SheetDetent.HALF -> SheetDetent.EXPANDED
                SheetDetent.EXPANDED -> SheetDetent.PEEK
            }
        }
    }

    fun clearSelectedMember() {
        _selectedMemberUid.value = null
        _mapState.update { it.copy(selectedFriendUid = null) }
    }

    // --- PROFILE & LOCATION SHARING ---

    fun saveProfile(
        displayName: String,
        photoUrl: String?,
        shareWithCircle: Boolean,
        wsRelayUrl: String
    ) {
        val cleanName = displayName.trim().ifBlank { "You" }.take(40)
        val cleanPhoto = photoUrl?.trim()?.takeIf { it.isNotEmpty() }
        val isLocalGalleryFile = cleanPhoto?.startsWith("file://") == true

        // Persist local photo override on-device so gallery photos survive restarts cleanly
        if (isLocalGalleryFile) {
            deviceStore.setSavedLocalAvatar(activeSessionId, cleanPhoto)
            _localPhotoOverride.value = cleanPhoto
        } else {
            deviceStore.setSavedLocalAvatar(activeSessionId, null)
            _localPhotoOverride.value = null
        }

        _shareLocationWithCircle.value = shareWithCircle
        _localProfile.update {
            it.copy(
                displayName = cleanName,
                photoUrl = cleanPhoto,
                wsRelayUrl = wsRelayUrl.trim()
            )
        }
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                val existing = (profileState.value as? UiState.Success)?.data
                if (cleanName != existing?.displayName) {
                    repository.updateDisplayName(uid, cleanName, existing?.inviteCode)
                }
                // Sync cloud-accessible avatars (`avatar:...` presets or `https://...` Google URLs) to Firestore
                if (!isLocalGalleryFile && cleanPhoto != existing?.photoUrl) {
                    repository.updateProfilePhoto(uid, cleanPhoto)
                }
                if (wsRelayUrl.trim() != existing?.wsRelayUrl.orEmpty()) {
                    repository.updateWsRelayUrl(uid, wsRelayUrl)
                }
                if (shareWithCircle != existing?.shareLocationWithCircle) {
                    repository.updatePrivacyPreferences(uid, shareLocationWithCircle = shareWithCircle)
                }
            }
        }
        if (wsRelayUrl.isNotBlank()) {
            connectWebSocketRelay(wsRelayUrl)
        } else {
            wsClient.disconnect()
        }
        _activeOverlay.value = WaylineOverlay.None
        val circleName = activeGroupOrNull()?.name ?: "Downtown Crew"
        pushToast(
            if (shareWithCircle) {
                "Profile saved · Sharing live with $circleName"
            } else {
                "Profile saved · Location sharing paused"
            }
        )
    }

    // --- SPATIAL MAP CONTROLS (2D/3D, TILT, 3 DETAIL MODES, FOCUS) ---

    fun toggleDimensionMode() {
        _mapState.update { state ->
            val next = if (state.dimensionMode == MapDimensionMode.MODE_3D) {
                MapDimensionMode.MODE_2D
            } else {
                MapDimensionMode.MODE_3D
            }
            val nextTilt = if (next == MapDimensionMode.MODE_2D) 0f else state.detailMode.defaultTilt.coerceAtLeast(48f)
            state.copy(
                dimensionMode = next,
                tiltDegrees = nextTilt,
                modeTriggerId = state.modeTriggerId + 1
            )
        }
    }

    fun setDetailMode(mode: MapDetailMode) {
        _mapState.update { state ->
            state.copy(
                detailMode = mode,
                dimensionMode = if (mode == MapDetailMode.OPTIMIZED) MapDimensionMode.MODE_2D else MapDimensionMode.MODE_3D,
                buildingsEnabled = mode != MapDetailMode.OPTIMIZED,
                trafficEnabled = mode == MapDetailMode.FULL_DETAILED,
                surfaceType = if (mode == MapDetailMode.OPTIMIZED && state.surfaceType == MapSurfaceType.DEFAULT) {
                    MapSurfaceType.CLEAN
                } else if (mode != MapDetailMode.OPTIMIZED && state.surfaceType == MapSurfaceType.CLEAN) {
                    MapSurfaceType.DEFAULT
                } else {
                    state.surfaceType
                },
                tiltDegrees = if (mode == MapDetailMode.OPTIMIZED) 0f else mode.defaultTilt,
                modeTriggerId = state.modeTriggerId + 1
            )
        }
    }

    fun setSurfaceType(type: MapSurfaceType) {
        _mapState.update { state ->
            state.copy(
                surfaceType = type,
                satelliteMode = type == MapSurfaceType.SATELLITE,
                detailMode = if (type != MapSurfaceType.CLEAN && state.detailMode == MapDetailMode.OPTIMIZED) {
                    MapDetailMode.MEDIUM
                } else {
                    state.detailMode
                }
            )
        }
    }

    fun setSatelliteMode(enabled: Boolean) {
        setSurfaceType(if (enabled) MapSurfaceType.SATELLITE else MapSurfaceType.DEFAULT)
    }

    fun toggleTraffic() {
        _mapState.update { it.copy(trafficEnabled = !it.trafficEnabled) }
    }

    fun toggleBuildings() {
        _mapState.update { state ->
            val nextBuildings = !state.buildingsEnabled
            state.copy(
                buildingsEnabled = nextBuildings,
                dimensionMode = if (nextBuildings) MapDimensionMode.MODE_3D else state.dimensionMode,
                tiltDegrees = if (nextBuildings && state.tiltDegrees < 35f) 52f else state.tiltDegrees,
                modeTriggerId = if (nextBuildings) state.modeTriggerId + 1 else state.modeTriggerId
            )
        }
    }

    fun setTiltDegrees(degrees: Float) {
        val clamped = degrees.coerceIn(0f, 67.5f)
        _mapState.update { state ->
            state.copy(
                tiltDegrees = clamped,
                dimensionMode = if (clamped < 5f) MapDimensionMode.MODE_2D else MapDimensionMode.MODE_3D
            )
        }
    }

    fun focusOnMyLocation() {
        val t = telemetry.value
        _mapState.update {
            it.copy(
                focusLat = t.latitude,
                focusLng = t.longitude,
                focusTriggerId = it.focusTriggerId + 1
            )
        }
    }

    fun focusOnCoordinate(lat: Double, lng: Double) {
        _mapState.update {
            it.copy(
                focusLat = lat,
                focusLng = lng,
                focusTriggerId = it.focusTriggerId + 1
            )
        }
    }

    fun selectFriendOnMap(friend: ConnectedFriend, launchEta: Boolean = false) {
        _selectedMemberUid.value = friend.link.friendUid
        _mapState.update {
            it.copy(
                selectedFriendUid = friend.link.friendUid,
                focusLat = friend.latitude,
                focusLng = friend.longitude,
                focusTriggerId = it.focusTriggerId + 1
            )
        }
        setStopwatchTarget(friend.displayName, friend.latitude, friend.longitude)
        if (launchEta) {
            startStopwatch()
            _activeOverlay.value = WaylineOverlay.None
            _activeTab.value = WaylineTab.TRIP
        } else {
            if (_sheetDetent.value == SheetDetent.PEEK) {
                _sheetDetent.value = SheetDetent.HALF
            }
        }
    }

    fun setCustomDestination(label: String, lat: Double, lng: Double) {
        val t = telemetry.value
        val distKm = GeoMath.distanceKm(t.latitude, t.longitude, lat, lng)
        _mapState.update {
            it.copy(
                activeRoadRoute = null,
                customDestination = CustomDestinationPin(label, lat, lng),
                selectedFriendUid = null,
                focusLat = lat,
                focusLng = lng,
                focusTriggerId = it.focusTriggerId + 1
            )
        }
        setStopwatchTarget(label, lat, lng)
        pushToast("$label · ${GeoMath.formatDistance(distKm)} away")
    }

    fun clearCustomDestination() {
        val prev = _mapState.value.customDestination
        _mapState.update { it.copy(customDestination = null, activeRoadRoute = null) }
        if (prev != null) {
            pushToast(
                message = "Removed pin (${prev.label})",
                actionLabel = "Undo",
                onAction = {
                    _mapState.update { it.copy(customDestination = prev) }
                }
            )
        }
    }

    fun routeToCustomDestination() {
        val pin = _mapState.value.customDestination ?: return
        selectQuickTripDestination(pin.label, pin.latitude, pin.longitude)
        _mapState.value.activeRoadRoute?.let { showRouteOnMap(it) }
    }

    // --- FRIEND REFERRAL CODE CONNECTION ---

    fun connectFriendByCode(code: String) {
        val cleanCode = code.trim().uppercase(Locale.US)
        if (cleanCode.replace("-", "").length < 6) {
            pushToast("Enter a valid code (e.g. WL-7K9P2M).")
            return
        }
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                val result = repository.connectFriendByInviteCode(uid, cleanCode)
                result.onSuccess { friend ->
                    pushToast("Added ${friend.displayName} to your circle.")
                }.onFailure { err ->
                    pushToast(err.localizedMessage ?: "Could not connect with code.")
                }
            }
        } else {
            val friendUid = "peer_${cleanCode.replace("-", "").lowercase(Locale.US)}"
            val t = telemetry.value
            val indexOffset = (_localFriends.value.size + 1)
            val offsetLat = t.latitude + (0.0042 * indexOffset)
            val offsetLng = t.longitude + (0.0036 * if (indexOffset % 2 == 0) -1 else 1)
            val link = FriendLink(
                id = friendUid,
                friendUid = friendUid,
                displayName = "Peer $cleanCode",
                inviteCode = cleanCode,
                createdAt = Timestamp.now()
            )
            val beacon = LiveBeacon(
                id = friendUid,
                ownerUid = friendUid,
                displayName = "Peer $cleanCode",
                inviteCode = cleanCode,
                latitude = offsetLat,
                longitude = offsetLng,
                cityLabel = "Connected via code",
                gpsActive = false,
                internetActive = false,
                updatedAt = Timestamp.now()
            )
            _localFriends.update { list ->
                if (list.any { it.link.inviteCode == cleanCode }) list
                else list + ConnectedFriend(link = link, beacon = beacon)
            }
            pushToast("Added $cleanCode · live pin ready.")
        }
    }

    fun removeFriend(friendUid: String) {
        val removedFriend = (friendsState.value as? UiState.Success)?.data
            ?.firstOrNull { it.link.friendUid == friendUid }
        if (_selectedMemberUid.value == friendUid) {
            _selectedMemberUid.value = null
        }
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.removeFriend(uid, friendUid)
                    .onSuccess {
                        pushToast(
                            message = "Removed ${removedFriend?.displayName ?: "person"}",
                            actionLabel = if (removedFriend != null) "Undo" else null,
                            onAction = removedFriend?.let { f ->
                                { connectFriendByCode(f.link.inviteCode) }
                            }
                        )
                    }
                    .onFailure { pushToast(it.localizedMessage ?: "Failed to remove person.") }
            }
        } else {
            _localFriends.update { list -> list.filterNot { it.link.friendUid == friendUid } }
            pushToast(
                message = "Removed ${removedFriend?.displayName ?: "person"}",
                actionLabel = if (removedFriend != null) "Undo" else null,
                onAction = removedFriend?.let { restored ->
                    {
                        _localFriends.update { list ->
                            if (list.any { it.link.friendUid == restored.link.friendUid }) list
                            else list + restored
                        }
                        pushToast("Restored ${restored.displayName}")
                    }
                }
            )
        }
    }

    // --- NODE.JS WEBSOCKET RELAY ---

    fun saveAndConnectWsRelay(url: String) {
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.updateWsRelayUrl(uid, url)
                    .onSuccess {
                        connectWebSocketRelay(url)
                        pushToast(if (url.isBlank()) "Using Firestore sync." else "Connecting WebSocket relay…")
                    }
                    .onFailure {
                        pushToast(it.localizedMessage ?: "Failed to save WebSocket URL.")
                    }
            }
        } else {
            _localProfile.update { it.copy(wsRelayUrl = url.trim()) }
            connectWebSocketRelay(url)
            pushToast(if (url.isBlank()) "WebSocket relay disconnected." else "Connecting WebSocket relay…")
        }
    }

    private fun connectWebSocketRelay(url: String) {
        val friendIds = (friendsState.value as? UiState.Success)?.data?.map { it.link.friendUid }.orEmpty()
        wsClient.configureAndConnect(url, activeSessionId, friendIds)
    }

    // --- ACCELEROMETER STOPWATCH & REAL-TIME TRIP ETA ---

    fun setStopwatchTarget(label: String, lat: Double, lng: Double) {
        val t = telemetry.value
        val dist = GeoMath.distanceKm(t.latitude, t.longitude, lat, lng)
        val effSpeed = t.fusedSpeedKmh.coerceAtLeast(4.5)
        _stopwatchState.update {
            it.copy(
                targetLabel = label,
                targetLat = lat,
                targetLng = lng,
                distanceKm = dist,
                estimatedMinutesRemaining = (dist / effSpeed) * 60.0,
                currentFusedSpeedKmh = t.fusedSpeedKmh
            )
        }
    }

    fun toggleStopwatch() {
        if (_stopwatchState.value.running) pauseStopwatch() else startStopwatch()
    }

    fun startStopwatch() {
        if (_stopwatchState.value.running) return
        if (_stopwatchState.value.targetLat == null) {
            val meetup = (_meetupResultState.value as? AiTaskState.Success)?.data
            val firstFriend = (friendsState.value as? UiState.Success)?.data?.firstOrNull()
            when {
                _mapState.value.customDestination != null -> {
                    val d = _mapState.value.customDestination!!
                    setStopwatchTarget(d.label, d.latitude, d.longitude)
                }
                firstFriend != null -> setStopwatchTarget(firstFriend.displayName, firstFriend.latitude, firstFriend.longitude)
                meetup != null -> setStopwatchTarget(meetup.placeName, meetup.latitude, meetup.longitude)
                else -> setStopwatchTarget("Pinned destination", telemetry.value.latitude + 0.015, telemetry.value.longitude + 0.015)
            }
        }

        stopwatchLastTickMs = System.currentTimeMillis()
        if (lastJourneyLat == null && (telemetry.value.latitude != 0.0 || telemetry.value.longitude != 0.0)) {
            lastJourneyLat = telemetry.value.latitude
            lastJourneyLng = telemetry.value.longitude
        }
        _stopwatchState.update { it.copy(running = true) }
        stopwatchJob?.cancel()
        stopwatchJob = viewModelScope.launch {
            while (isActive) {
                delay(100L)
                val now = System.currentTimeMillis()
                val delta = (now - stopwatchLastTickMs).coerceAtLeast(0L)
                stopwatchLastTickMs = now
                stopwatchAccumulatedMs += delta

                val t = telemetry.value
                val trackedFriendUid = _mapState.value.selectedFriendUid
                val movingFriend = (friendsState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.link.friendUid == trackedFriendUid }

                // Accumulate actual distance traveled while filtering GPS stationary jitter
                val prevLat = lastJourneyLat
                val prevLng = lastJourneyLng
                if (prevLat != null && prevLng != null && (t.latitude != 0.0 || t.longitude != 0.0)) {
                    val stepKm = GeoMath.distanceKm(prevLat, prevLng, t.latitude, t.longitude)
                    val minNoiseKm = (t.accuracyMeters.coerceIn(5.0, 25.0) * 0.6) / 1000.0
                    if (stepKm >= minNoiseKm && stepKm <= 0.5) {
                        journeyTraveledKm += stepKm
                        lastJourneyLat = t.latitude
                        lastJourneyLng = t.longitude
                    }
                } else if (t.latitude != 0.0 || t.longitude != 0.0) {
                    lastJourneyLat = t.latitude
                    lastJourneyLng = t.longitude
                }

                // Fuse GPS speed with phone accelerometer stillness/motion sensing
                val accelStill = t.isStationary || t.accelLinearMs2 < 0.35
                val gpsStill = t.fusedSpeedKmh < 1.2
                val rawStillNow = gpsStill && accelStill

                if (rawStillNow) {
                    stillnessAccumMs += delta
                    motionResumeAccumMs = 0L
                    // Confirm a real stop after 4 seconds of accelerometer + GPS stillness
                    if (stillnessAccumMs >= 4_000L && activeStopId == null) {
                        val stopId = UUID.randomUUID().toString()
                        activeStopId = stopId
                        activeStopStartedAtMs = now - stillnessAccumMs
                        val newStop = JourneyStopEvent(
                            id = stopId,
                            index = journeyStops.size + 1,
                            latitude = t.latitude,
                            longitude = t.longitude,
                            startedAtMs = activeStopStartedAtMs,
                            endedAtMs = null,
                            durationMs = stillnessAccumMs
                        )
                        journeyStops.add(newStop)
                        journeyStoppedMs += stillnessAccumMs
                    } else if (activeStopId != null) {
                        journeyStoppedMs += delta
                        val idx = journeyStops.indexOfLast { it.id == activeStopId }
                        if (idx >= 0) {
                            val existing = journeyStops[idx]
                            journeyStops[idx] = existing.copy(
                                durationMs = (now - existing.startedAtMs).coerceAtLeast(0L)
                            )
                        }
                    }
                } else {
                    if (activeStopId != null) {
                        motionResumeAccumMs += delta
                        if (motionResumeAccumMs >= 1_000L) {
                            val idx = journeyStops.indexOfLast { it.id == activeStopId }
                            if (idx >= 0) {
                                val existing = journeyStops[idx]
                                journeyStops[idx] = existing.copy(
                                    endedAtMs = now,
                                    durationMs = (now - existing.startedAtMs).coerceAtLeast(0L)
                                )
                            }
                            activeStopId = null
                            stillnessAccumMs = 0L
                            motionResumeAccumMs = 0L
                        }
                    } else {
                        stillnessAccumMs = 0L
                    }
                }

                val isCurrentlyStopped = activeStopId != null
                val liveMeasuredSpeedKmh = when {
                    isCurrentlyStopped -> 0.0
                    t.fusedSpeedKmh >= 0.8 -> t.fusedSpeedKmh
                    !accelStill && t.accelLinearMs2 >= 0.45 -> (t.accelLinearMs2 * 5.2).coerceIn(1.5, 30.0)
                    else -> t.fusedSpeedKmh
                }

                if (!isCurrentlyStopped && liveMeasuredSpeedKmh >= 1.0) {
                    journeyMovingMs += delta
                    journeySpeedWeightedSum += liveMeasuredSpeedKmh * delta.toDouble()
                }

                val avgSpeedKmh = if (journeyMovingMs > 0L) {
                    journeySpeedWeightedSum / journeyMovingMs.toDouble()
                } else 0.0

                val activeStopDuration = activeStopId?.let { (now - activeStopStartedAtMs).coerceAtLeast(0L) } ?: 0L
                val stopsSnapshot = journeyStops.toList()

                _stopwatchState.update { current ->
                    val tgtLat = movingFriend?.latitude ?: current.targetLat
                    val tgtLng = movingFriend?.longitude ?: current.targetLng
                    val distKm = if (tgtLat != null && tgtLng != null) {
                        GeoMath.distanceKm(t.latitude, t.longitude, tgtLat, tgtLng)
                    } else current.distanceKm

                    val effectiveEtaSpeedKmh = when {
                        liveMeasuredSpeedKmh >= 1.5 -> liveMeasuredSpeedKmh
                        avgSpeedKmh >= 1.5 -> avgSpeedKmh
                        else -> 5.0
                    }
                    val etaMin = (distKm / effectiveEtaSpeedKmh) * 60.0
                    val updatedMinSpeed = if (!isCurrentlyStopped && liveMeasuredSpeedKmh >= 1.0) {
                        current.minMovingSpeedKmh?.let { minOf(it, liveMeasuredSpeedKmh) } ?: liveMeasuredSpeedKmh
                    } else {
                        current.minMovingSpeedKmh
                    }

                    current.copy(
                        running = true,
                        elapsedMs = stopwatchAccumulatedMs,
                        targetLat = tgtLat,
                        targetLng = tgtLng,
                        distanceKm = distKm,
                        traveledDistanceKm = journeyTraveledKm,
                        estimatedMinutesRemaining = etaMin,
                        currentFusedSpeedKmh = liveMeasuredSpeedKmh,
                        peakSpeedKmh = maxOf(current.peakSpeedKmh, liveMeasuredSpeedKmh),
                        minMovingSpeedKmh = updatedMinSpeed,
                        averageSpeedKmh = avgSpeedKmh,
                        movingTimeMs = journeyMovingMs,
                        stoppedTimeMs = journeyStoppedMs,
                        isCurrentlyStopped = isCurrentlyStopped,
                        currentStopDurationMs = activeStopDuration,
                        stops = stopsSnapshot
                    )
                }
            }
        }
    }

    fun pauseStopwatch() {
        stopwatchJob?.cancel()
        stopwatchJob = null
        _stopwatchState.update { it.copy(running = false) }
    }

    fun resetStopwatch() {
        val current = _stopwatchState.value
        val previousMs = stopwatchAccumulatedMs
        val previousState = current
        val prevSpeedSum = journeySpeedWeightedSum
        val prevMovingMs = journeyMovingMs
        val prevStoppedMs = journeyStoppedMs
        val prevTraveledKm = journeyTraveledKm
        val prevStops = journeyStops.toList()

        val savedEntry = if (current.elapsedMs >= 1000L) {
            TripLogEntry(
                id = UUID.randomUUID().toString(),
                destinationLabel = current.targetLabel.ifBlank { "Live trip" },
                elapsedMs = current.elapsedMs,
                distanceKm = current.distanceKm,
                traveledDistanceKm = current.traveledDistanceKm,
                peakSpeedKmh = current.peakSpeedKmh,
                averageSpeedKmh = current.averageSpeedKmh,
                minMovingSpeedKmh = current.minMovingSpeedKmh,
                stopCount = current.stops.size,
                recordedAtMs = System.currentTimeMillis(),
                targetLat = current.targetLat,
                targetLng = current.targetLng
            )
        } else null
        if (savedEntry != null) {
            _tripHistory.update { listOf(savedEntry) + it.take(19) }
        }
        pauseStopwatch()
        stopwatchAccumulatedMs = 0L
        journeySpeedWeightedSum = 0.0
        journeyMovingMs = 0L
        journeyStoppedMs = 0L
        journeyTraveledKm = 0.0
        lastJourneyLat = null
        lastJourneyLng = null
        stillnessAccumMs = 0L
        motionResumeAccumMs = 0L
        activeStopId = null
        activeStopStartedAtMs = 0L
        journeyStops.clear()

        _stopwatchState.update {
            it.copy(
                elapsedMs = 0L,
                traveledDistanceKm = 0.0,
                peakSpeedKmh = 0.0,
                minMovingSpeedKmh = null,
                averageSpeedKmh = 0.0,
                movingTimeMs = 0L,
                stoppedTimeMs = 0L,
                isCurrentlyStopped = false,
                currentStopDurationMs = 0L,
                stops = emptyList()
            )
        }
        if (previousMs >= 1000L) {
            pushToast(
                message = "Trip reset & logged",
                actionLabel = "Undo",
                onAction = {
                    stopwatchAccumulatedMs = previousMs
                    journeySpeedWeightedSum = prevSpeedSum
                    journeyMovingMs = prevMovingMs
                    journeyStoppedMs = prevStoppedMs
                    journeyTraveledKm = prevTraveledKm
                    journeyStops = prevStops.toMutableList()
                    _stopwatchState.value = previousState.copy(running = false)
                    if (savedEntry != null) {
                        _tripHistory.update { list -> list.filterNot { it.id == savedEntry.id } }
                    }
                }
            )
        }
    }

    // --- MINI CO-ASSISTANT (WEB SEARCH + MAP ROUTE + VEHICLE/TRAIN PLANNER) ---

    fun openCoAssistant(prefillPrompt: String? = null) {
        _coAssistantOpen.value = true
        if (!prefillPrompt.isNullOrBlank()) {
            sendCoAssistantMessage(prefillPrompt)
        }
    }

    fun closeCoAssistant() {
        _coAssistantOpen.value = false
    }

    fun searchAndPlanTrip(destinationQuery: String) {
        val clean = destinationQuery.trim()
        if (clean.isBlank()) return
        val prompt = "Plan the best route from my current location to $clean. Compare Car, Train/Metro, Transit, and Bike timings & fares, give departure timing tips, and include road waypoints so I can view it on the map."
        sendCoAssistantMessage(prompt, autoApplyRouteToTrip = true)
    }

    fun askCoPilotFromMapWidget(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        sendCoAssistantMessage(
            query = clean,
            autoApplyRouteToTrip = true,
            showResultsOnMap = true
        )
    }

    fun sendCoAssistantMessage(
        query: String,
        autoApplyRouteToTrip: Boolean = false,
        showResultsOnMap: Boolean = false
    ) {
        val clean = query.trim()
        if (clean.isBlank() || _coAssistantLoading.value) return

        val userMsg = CoAssistantMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = clean
        )
        val priorHistory = _coAssistantMessages.value
        _coAssistantMessages.update { it + userMsg }

        viewModelScope.launch {
            _coAssistantLoading.value = true
            _coAssistantProgress.value = 0.14f to "Starting Trip Co-pilot…"

            val friends = (friendsState.value as? UiState.Success)?.data.orEmpty()
            val result = aiService.askTripCoAssistant(
                userQuery = clean,
                telemetry = telemetry.value,
                currentDestinationLabel = _stopwatchState.value.targetLabel,
                friends = friends,
                activeRoute = _mapState.value.activeRoadRoute,
                history = priorHistory,
                memoryStore = memoryStore,
                onStatusUpdate = { progress, status ->
                    _coAssistantProgress.value = progress to status
                }
            )
            _coAssistantLoading.value = false
            _coAssistantProgress.value = null

            result.onSuccess { reply ->
                _coAssistantMessages.update { it + reply }

                val stayPins = reply.stayOptions.mapIndexedNotNull { idx, stay ->
                    val lat = stay.latitude
                    val lng = stay.longitude
                    if (lat != null && lng != null) {
                        CoPilotMapPin(
                            id = "stay_${idx}_${stay.name.hashCode()}",
                            title = stay.name,
                            subtitle = "${stay.area} · ${stay.ratingOrVibe}".trim(' ', '·'),
                            badge = stay.pricePerNight,
                            latitude = lat,
                            longitude = lng,
                            kind = "stay"
                        )
                    } else null
                }

                if (stayPins.isNotEmpty()) {
                    _mapState.update { state ->
                        if (showResultsOnMap) {
                            state.copy(
                                coPilotPins = stayPins,
                                focusLat = stayPins.first().latitude,
                                focusLng = stayPins.first().longitude,
                                focusTriggerId = state.focusTriggerId + 1
                            )
                        } else {
                            state.copy(coPilotPins = stayPins)
                        }
                    }
                    if (showResultsOnMap) {
                        pushToast("Co-pilot pinned ${stayPins.size} stays on map")
                    }
                }

                if (autoApplyRouteToTrip && reply.routeOverlay != null) {
                    applyRouteToTrip(reply.routeOverlay, reply.itineraryStops, announce = false)
                    if (showResultsOnMap) {
                        val t = telemetry.value
                        _mapState.update { state ->
                            state.copy(
                                focusLat = (t.latitude + reply.routeOverlay.destinationLat) / 2.0,
                                focusLng = (t.longitude + reply.routeOverlay.destinationLng) / 2.0,
                                focusTriggerId = state.focusTriggerId + 1
                            )
                        }
                    }
                    pushToast("Route ready · ${reply.routeOverlay.destinationLabel} (${reply.routeOverlay.durationLabel})")
                } else if (showResultsOnMap && stayPins.isEmpty() && reply.routeOverlay == null) {
                    // Casual/conversational reply triggered from map widget -> open chat drawer to show answer
                    _coAssistantOpen.value = true
                }
            }.onFailure { err ->
                val errorMsg = CoAssistantMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = err.localizedMessage ?: "Couldn't reach live web search right now. Check connection and try again."
                )
                _coAssistantMessages.update { it + errorMsg }
                if (showResultsOnMap) {
                    pushToast(err.localizedMessage ?: "Co-pilot couldn't reach live search.")
                }
            }
        }
    }

    fun showAllStaysOnMap(stays: List<StayOption>) {
        val pins = stays.mapIndexedNotNull { idx, stay ->
            val lat = stay.latitude
            val lng = stay.longitude
            if (lat != null && lng != null) {
                CoPilotMapPin(
                    id = "stay_${idx}_${stay.name.hashCode()}",
                    title = stay.name,
                    subtitle = "${stay.area} · ${stay.ratingOrVibe}".trim(' ', '·'),
                    badge = stay.pricePerNight,
                    latitude = lat,
                    longitude = lng,
                    kind = "stay"
                )
            } else null
        }
        if (pins.isEmpty()) return
        _coAssistantOpen.value = false
        _activeOverlay.value = WaylineOverlay.None
        _activeTab.value = WaylineTab.CIRCLE
        _selectedMemberUid.value = null
        _sheetDetent.value = SheetDetent.PEEK
        _mapState.update { state ->
            state.copy(
                coPilotPins = pins,
                focusLat = pins.first().latitude,
                focusLng = pins.first().longitude,
                focusTriggerId = state.focusTriggerId + 1
            )
        }
        pushToast("Showing ${pins.size} stays on map")
    }

    fun focusCoPilotPin(pin: CoPilotMapPin) {
        _mapState.update { state ->
            state.copy(
                customDestination = CustomDestinationPin(
                    label = if (pin.badge.isNotBlank()) "${pin.title} (${pin.badge})" else pin.title,
                    latitude = pin.latitude,
                    longitude = pin.longitude
                ),
                selectedFriendUid = null,
                focusLat = pin.latitude,
                focusLng = pin.longitude,
                focusTriggerId = state.focusTriggerId + 1
            )
        }
        setStopwatchTarget(pin.title, pin.latitude, pin.longitude)
    }

    fun saveCoPilotPinToTrip(pin: CoPilotMapPin) {
        val label = if (pin.badge.isNotBlank()) "${pin.title} (${pin.badge})" else pin.title
        addChecklistStop(title = label, timeHint = if (pin.kind == "stay") "Stay" else "Place")
        pushToast("Saved ${pin.title} to trip plan")
    }

    fun clearCoPilotMapPins() {
        val prev = _mapState.value.coPilotPins
        _mapState.update { it.copy(coPilotPins = emptyList()) }
        if (prev.isNotEmpty()) {
            pushToast(
                message = "Cleared Co-pilot map pins",
                actionLabel = "Undo",
                onAction = { _mapState.update { it.copy(coPilotPins = prev) } }
            )
        }
    }

    fun removeLongTermFact(fact: String) {
        memoryStore.removeLongTermFact(fact)
        pushToast("Removed memory note")
    }

    fun startNewCoAssistantSession() {
        _coAssistantMessages.value = emptyList()
        memoryStore.clearShortTerm()
        pushToast("Started fresh trip session (long-term memory kept)")
    }

    fun clearLongTermMemory() {
        memoryStore.clearAllLongTerm()
        pushToast("Cleared long-term companion memory")
    }

    fun pinStayOnMap(stay: StayOption) {
        val lat = stay.latitude ?: return
        val lng = stay.longitude ?: return
        _coAssistantOpen.value = false
        _activeOverlay.value = WaylineOverlay.None
        _activeTab.value = WaylineTab.CIRCLE
        _selectedMemberUid.value = null
        _sheetDetent.value = SheetDetent.PEEK
        setCustomDestination("${stay.name} (${stay.pricePerNight})", lat, lng)
        pushToast("Pinned ${stay.name} on map")
    }

    fun addStayToTripStops(stay: StayOption) {
        val label = "${stay.name} · ${stay.area} (${stay.pricePerNight})"
        addChecklistStop(title = label, timeHint = "Stay")
        pushToast("Saved ${stay.name} to trip plan")
    }

    fun selectQuickTripDestination(label: String, lat: Double, lng: Double) {
        val t = telemetry.value
        val roadKm = GeoMath.estimatedRoadDistanceKm(t.latitude, t.longitude, lat, lng)
        val options = GeoMath.buildMultiModalOptions(roadKm)
        val recommended = options.firstOrNull { it.recommended } ?: options.first()
        val waypoints = GeoMath.buildRoadCorridorWaypoints(
            startLat = t.latitude,
            startLng = t.longitude,
            endLat = lat,
            endLng = lng,
            originLabel = "Current location",
            destinationLabel = label
        )
        val steps = GeoMath.buildDefaultSteps("Current location", label, recommended.mode, roadKm)
        val route = RoadRouteOverlay(
            id = UUID.randomUUID().toString(),
            title = "Route to $label",
            originLabel = "Current location",
            destinationLabel = label,
            destinationLat = lat,
            destinationLng = lng,
            transportMode = recommended.mode,
            distanceKm = roadKm,
            durationLabel = recommended.durationLabel,
            estimatedCost = recommended.costEstimate,
            departureAdvice = recommended.timingHint,
            waypoints = waypoints,
            steps = steps,
            transportOptions = options
        )
        applyRouteToTrip(route, emptyList(), announce = true)
    }

    fun selectTransportMode(mode: String) {
        val current = _mapState.value.activeRoadRoute ?: return
        val chosen = current.transportOptions.firstOrNull { it.mode == mode } ?: return
        val updatedSteps = GeoMath.buildDefaultSteps(
            originLabel = current.originLabel,
            destinationLabel = current.destinationLabel,
            mode = mode,
            roadDistKm = chosen.distanceKm
        )
        val updatedRoute = current.copy(
            transportMode = mode,
            distanceKm = chosen.distanceKm,
            durationLabel = chosen.durationLabel,
            estimatedCost = chosen.costEstimate,
            departureAdvice = chosen.timingHint,
            steps = updatedSteps
        )
        _mapState.update { it.copy(activeRoadRoute = updatedRoute) }
        val modeSpeed = when (mode) {
            "Walk" -> 4.8
            "Bike" -> 17.5
            "Transit" -> 30.0
            "Train" -> 68.0
            else -> 44.0
        }
        _stopwatchState.update { s ->
            s.copy(
                distanceKm = chosen.distanceKm,
                estimatedMinutesRemaining = (chosen.distanceKm / modeSpeed) * 60.0
            )
        }
    }

    fun applyRouteToTrip(
        route: RoadRouteOverlay,
        itineraryStops: List<String> = emptyList(),
        announce: Boolean = true
    ) {
        _mapState.update {
            it.copy(
                activeRoadRoute = route,
                customDestination = CustomDestinationPin(route.destinationLabel, route.destinationLat, route.destinationLng),
                selectedFriendUid = null
            )
        }
        setStopwatchTarget(route.destinationLabel, route.destinationLat, route.destinationLng)
        val modeSpeed = when (route.transportMode) {
            "Walk" -> 4.8
            "Bike" -> 17.5
            "Transit" -> 30.0
            "Train" -> 68.0
            else -> 44.0
        }
        _stopwatchState.update {
            it.copy(
                distanceKm = route.distanceKm,
                estimatedMinutesRemaining = (route.distanceKm / modeSpeed) * 60.0
            )
        }
        if (itineraryStops.isNotEmpty()) {
            val existingTitles = _tripChecklist.value.map { it.title.lowercase(Locale.US) }.toSet()
            val added = itineraryStops
                .filter { it.lowercase(Locale.US) !in existingTitles }
                .map { stop ->
                    TripChecklistItem(
                        id = UUID.randomUUID().toString(),
                        title = stop,
                        timeHint = route.transportMode
                    )
                }
            if (added.isNotEmpty()) {
                _tripChecklist.update { it + added }
            }
        }
        if (announce) {
            pushToast("Applied ${route.destinationLabel} (${route.transportMode} · ${route.durationLabel})")
        }
    }

    fun showRouteOnMap(route: RoadRouteOverlay) {
        val t = telemetry.value
        val midLat = (t.latitude + route.destinationLat) / 2.0
        val midLng = (t.longitude + route.destinationLng) / 2.0
        _coAssistantOpen.value = false
        _activeOverlay.value = WaylineOverlay.None
        _activeTab.value = WaylineTab.CIRCLE
        _selectedMemberUid.value = null
        _sheetDetent.value = SheetDetent.PEEK
        _mapState.update {
            it.copy(
                activeRoadRoute = route,
                customDestination = CustomDestinationPin(route.destinationLabel, route.destinationLat, route.destinationLng),
                selectedFriendUid = null,
                focusLat = midLat,
                focusLng = midLng,
                focusTriggerId = it.focusTriggerId + 1
            )
        }
        setStopwatchTarget(route.destinationLabel, route.destinationLat, route.destinationLng)
    }

    fun clearActiveRoadRoute() {
        val prev = _mapState.value.activeRoadRoute
        val prevPin = _mapState.value.customDestination
        _mapState.update { it.copy(activeRoadRoute = null, customDestination = null) }
        if (prev != null) {
            pushToast(
                message = "Cleared route to ${prev.destinationLabel}",
                actionLabel = "Undo",
                onAction = {
                    _mapState.update { it.copy(activeRoadRoute = prev, customDestination = prevPin) }
                }
            )
        }
    }

    fun addChecklistStop(title: String, timeHint: String = "") {
        val clean = title.trim().take(120)
        if (clean.isBlank()) return
        val item = TripChecklistItem(
            id = UUID.randomUUID().toString(),
            title = clean,
            timeHint = timeHint.trim().take(24)
        )
        _tripChecklist.update { it + item }
    }

    fun toggleChecklistStop(id: String) {
        _tripChecklist.update { list ->
            list.map { if (it.id == id) it.copy(completed = !it.completed) else it }
        }
    }

    fun removeChecklistStop(id: String) {
        val removed = _tripChecklist.value.firstOrNull { it.id == id } ?: return
        _tripChecklist.update { list -> list.filterNot { it.id == id } }
        pushToast(
            message = "Removed stop",
            actionLabel = "Undo",
            onAction = {
                _tripChecklist.update { list -> list + removed }
            }
        )
    }

    // --- AI LIVE LOCATION ACCURACY ENHANCEMENT (Firebase AI Logic + Stepped Progress) ---

    fun runAiLocationPrecisionBoost() {
        viewModelScope.launch {
            _aiAccuracyState.value = AiTaskState.Loading
            _aiPrecisionProgress.value = 0.28f to "Reading GPS & accelerometer telemetry…"
            val progressTicker = launch {
                delay(450L)
                _aiPrecisionProgress.value = 0.64f to "Filtering signal jitter with AI…"
                delay(700L)
                _aiPrecisionProgress.value = 0.88f to "Applying calibrated coordinates…"
            }
            val t = telemetry.value
            val crumbs = sensorService.recentBreadcrumbs.value
            val result = aiService.enhanceLocationAccuracy(t, crumbs)
            progressTicker.cancel()
            _aiPrecisionProgress.value = null
            result.onSuccess { aiResult ->
                _aiAccuracyState.value = AiTaskState.Success(aiResult)
                sensorService.applyAiSmoothedCoordinate(
                    aiResult.smoothedLat,
                    aiResult.smoothedLng,
                    aiResult.estimatedErrorMeters
                )
                val uid = currentUserId
                if (isCloudSignedIn && uid != null) {
                    repository.updateLiveLocation(
                        userId = uid,
                        latitude = aiResult.smoothedLat,
                        longitude = aiResult.smoothedLng,
                        accuracyMeters = aiResult.estimatedErrorMeters,
                        speedKmh = t.fusedSpeedKmh,
                        heading = t.headingDegrees,
                        gpsActive = t.gpsActive && _shareLocationWithCircle.value,
                        internetActive = t.internetActive,
                        aiEnhanced = true,
                        aiSummary = aiResult.insightSummary
                    )
                }
                focusOnCoordinate(aiResult.smoothedLat, aiResult.smoothedLng)
                pushToast("Location calibrated · ±${aiResult.estimatedErrorMeters.toInt()} m")
            }.onFailure { err ->
                _aiAccuracyState.value = AiTaskState.Error(err.localizedMessage ?: "AI boost failed.")
            }
        }
    }

    // --- MULTI-CITY SHORTEST MEETUP PLANNER ---

    fun addMeetupOrigin(point: MeetupOriginPoint) {
        _meetupOrigins.update { current ->
            if (current.any { it.id == point.id } || current.size >= 12) current else current + point
        }
    }

    fun removeMeetupOrigin(id: String) {
        _meetupOrigins.update { current -> current.filterNot { it.id == id } }
    }

    fun addLiveFriendsToMeetup() {
        val t = telemetry.value
        val myOrigin = MeetupOriginPoint("me_$activeSessionId", "My location", t.latitude, t.longitude, activeSessionId)
        val friendOrigins = (friendsState.value as? UiState.Success)?.data.orEmpty().map { f ->
            MeetupOriginPoint("friend_${f.link.friendUid}", f.displayName, f.latitude, f.longitude, f.link.friendUid)
        }
        val combined = (listOf(myOrigin) + friendOrigins).take(12)
        if (combined.size < 2) {
            pushToast("Add at least one person or pick cities below.")
        } else {
            _meetupOrigins.value = combined
            pushToast("Loaded ${combined.size} live positions.")
        }
    }

    fun computeShortestMeetup() {
        val origins = _meetupOrigins.value
        if (origins.size < 2) {
            _meetupResultState.value = AiTaskState.Error("Add at least 2 cities or people.")
            return
        }
        viewModelScope.launch {
            _meetupResultState.value = AiTaskState.Loading
            _meetupProgress.value = 0.25f to "Calculating geographic midpoint…"
            val progressTicker = launch {
                delay(500L)
                _meetupProgress.value = 0.62f to "Balancing travel times for ${origins.size} cities…"
                delay(750L)
                _meetupProgress.value = 0.90f to "Picking central hubs & venues…"
            }
            val result = aiService.computeOptimalMeetup(origins)
            progressTicker.cancel()
            _meetupProgress.value = null
            result.onSuccess { calc ->
                _meetupResultState.value = AiTaskState.Success(calc)
                setCustomDestination(calc.placeName, calc.latitude, calc.longitude)
                pushToast("Shortest hub found · ${calc.placeName}")
            }.onFailure { err ->
                _meetupResultState.value = AiTaskState.Error(err.localizedMessage ?: "Meetup calculation failed.")
            }
        }
    }

    fun saveCurrentMeetupTrip(customTitle: String) {
        val calc = (_meetupResultState.value as? AiTaskState.Success)?.data ?: return
        val origins = _meetupOrigins.value.map { it.label }
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.saveTripPlan(
                    userId = uid,
                    title = customTitle.ifBlank { calc.placeName },
                    originSummaries = origins,
                    meetupPlaceName = calc.placeName,
                    meetupLat = calc.latitude,
                    meetupLng = calc.longitude,
                    avgDistanceKm = calc.avgDistanceKm,
                    aiRationale = calc.rationale
                ).onSuccess {
                    pushToast("Saved ${calc.placeName} to history.")
                }.onFailure { err ->
                    pushToast(err.localizedMessage ?: "Failed to save meetup.")
                }
            }
        } else {
            val newTrip = TripPlan(
                id = UUID.randomUUID().toString(),
                title = customTitle.ifBlank { calc.placeName },
                originSummaries = origins,
                meetupPlaceName = calc.placeName,
                meetupLat = calc.latitude,
                meetupLng = calc.longitude,
                avgDistanceKm = calc.avgDistanceKm,
                aiRationale = calc.rationale,
                status = TripStatus.PLANNED.name,
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            _localTrips.update { listOf(newTrip) + it }
            pushToast("Saved ${calc.placeName} to history.")
        }
    }

    fun completeTrip(tripId: String) {
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.completeTripPlan(uid, tripId)
                    .onSuccess { pushToast("Meetup marked complete.") }
                    .onFailure { pushToast(it.localizedMessage ?: "Could not update meetup.") }
            }
        } else {
            _localTrips.update { list ->
                list.map { if (it.id == tripId) it.copy(status = TripStatus.COMPLETED.name) else it }
            }
            pushToast("Meetup marked complete.")
        }
    }

    fun deleteTrip(tripId: String) {
        val deletedTrip = (tripsState.value as? UiState.Success)?.data?.firstOrNull { it.id == tripId }
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.deleteTripPlan(uid, tripId)
                    .onSuccess {
                        pushToast(
                            message = "Deleted ${deletedTrip?.meetupPlaceName ?: "meetup"}",
                            actionLabel = if (deletedTrip != null) "Undo" else null,
                            onAction = deletedTrip?.let { t ->
                                {
                                    viewModelScope.launch {
                                        repository.saveTripPlan(
                                            userId = uid,
                                            title = t.title,
                                            originSummaries = t.originSummaries,
                                            meetupPlaceName = t.meetupPlaceName,
                                            meetupLat = t.meetupLat,
                                            meetupLng = t.meetupLng,
                                            avgDistanceKm = t.avgDistanceKm,
                                            aiRationale = t.aiRationale
                                        )
                                    }
                                }
                            }
                        )
                    }
                    .onFailure { pushToast(it.localizedMessage ?: "Could not delete meetup.") }
            }
        } else {
            _localTrips.update { list -> list.filterNot { it.id == tripId } }
            pushToast(
                message = "Deleted ${deletedTrip?.meetupPlaceName ?: "meetup"}",
                actionLabel = if (deletedTrip != null) "Undo" else null,
                onAction = deletedTrip?.let { restored ->
                    {
                        _localTrips.update { list -> listOf(restored) + list }
                        pushToast("Restored ${restored.meetupPlaceName}")
                    }
                }
            )
        }
    }

    // --- CIRCLES & GROUP / DIRECT CHAT ---

    fun selectGroup(groupId: String) {
        _selectedGroupId.value = groupId
    }

    fun createSquadGroup(name: String, description: String, invitedFriendUids: List<String>) {
        val cleanName = name.trim().take(60)
        if (cleanName.isBlank()) return
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.createSquadGroup(uid, cleanName, description, invitedFriendUids)
                    .onSuccess { group ->
                        _selectedGroupId.value = group.id
                        pushToast("Created ${group.name} · ${group.joinCode}")
                    }
                    .onFailure { err ->
                        pushToast(err.localizedMessage ?: "Failed to create circle.")
                    }
            }
        } else {
            val id = "local_${UUID.randomUUID().toString().take(8)}"
            val joinCode = "GRP-${id.takeLast(6).uppercase(Locale.US)}"
            val group = SquadGroup(
                id = id,
                ownerId = activeSessionId,
                name = cleanName,
                description = description.trim().takeIf { it.isNotBlank() },
                joinCode = joinCode,
                memberUids = (listOf(activeSessionId) + invitedFriendUids).distinct(),
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            _localGroups.update { listOf(group) + it }
            _selectedGroupId.value = group.id
            pushToast("Created ${group.name} · ${group.joinCode}")
        }
    }

    fun joinSquadGroup(code: String) {
        val cleanCode = code.trim().uppercase(Locale.US)
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.joinSquadGroupByCode(uid, cleanCode)
                    .onSuccess { groupId ->
                        _selectedGroupId.value = groupId
                        pushToast("Joined circle.")
                    }
                    .onFailure { err ->
                        pushToast(err.localizedMessage ?: "Failed to join circle.")
                    }
            }
        } else {
            val id = "joined_${cleanCode.replace("-", "").lowercase(Locale.US)}"
            val group = SquadGroup(
                id = id,
                ownerId = activeSessionId,
                name = cleanCode,
                joinCode = cleanCode,
                memberUids = listOf(activeSessionId),
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            _localGroups.update { list -> if (list.any { it.joinCode == cleanCode }) list else listOf(group) + list }
            _selectedGroupId.value = id
            pushToast("Joined $cleanCode")
        }
    }

    fun sendChatMessage(text: String) {
        val cleanText = text.trim().take(1000)
        if (cleanText.isBlank()) return
        val overlay = _activeOverlay.value as? WaylineOverlay.Chat
        val threadId = overlay?.threadId ?: activeGroupOrNull()?.id ?: return
        val isDirect = overlay?.isDirect ?: false
        val friendUid = overlay?.friendUid
        val senderName = (profileState.value as? UiState.Success)?.data?.displayName ?: "You"

        _chatDrafts.update { it - threadId }

        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            val memberUids = if (isDirect && !friendUid.isNullOrBlank()) {
                listOf(uid, friendUid).distinct()
            } else {
                val group = (groupsState.value as? UiState.Success)?.data?.firstOrNull { it.id == threadId }
                    ?: activeGroupOrNull()
                    ?: return
                group.memberUids
            }
            viewModelScope.launch {
                if (isDirect && !friendUid.isNullOrBlank()) {
                    val alreadyExists = (groupsState.value as? UiState.Success)?.data?.any { it.id == threadId } == true
                    repository.ensureDirectMessageRoom(uid, friendUid, overlay?.title ?: "Direct Chat", alreadyExists)
                }
                repository.sendGroupMessage(
                    groupId = threadId,
                    userId = uid,
                    senderName = senderName,
                    text = cleanText,
                    memberUids = memberUids,
                    messageType = GroupMessageType.TEXT
                ).onFailure { err ->
                    pushToast(err.localizedMessage ?: "Failed to send message.")
                }
            }
        } else {
            appendLocalMessage(
                threadId = threadId,
                msg = GroupMessage(
                    id = UUID.randomUUID().toString(),
                    groupId = threadId,
                    senderId = activeSessionId,
                    senderName = senderName,
                    text = cleanText,
                    messageType = GroupMessageType.TEXT.name,
                    memberUids = listOf(activeSessionId),
                    createdAt = Timestamp.now()
                )
            )
        }
    }

    fun sharePlaceToActiveChat(
        placeLabel: String,
        lat: Double,
        lng: Double,
        note: String,
        messageType: GroupMessageType = GroupMessageType.LOCATION_PIN
    ) {
        val overlay = _activeOverlay.value as? WaylineOverlay.Chat
        val threadId = overlay?.threadId ?: activeGroupOrNull()?.id ?: return
        val isDirect = overlay?.isDirect ?: false
        val friendUid = overlay?.friendUid
        val senderName = (profileState.value as? UiState.Success)?.data?.displayName ?: "You"

        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            val memberUids = if (isDirect && !friendUid.isNullOrBlank()) {
                listOf(uid, friendUid).distinct()
            } else {
                val group = (groupsState.value as? UiState.Success)?.data?.firstOrNull { it.id == threadId }
                    ?: activeGroupOrNull()
                    ?: return
                group.memberUids
            }
            viewModelScope.launch {
                if (isDirect && !friendUid.isNullOrBlank()) {
                    val alreadyExists = (groupsState.value as? UiState.Success)?.data?.any { it.id == threadId } == true
                    repository.ensureDirectMessageRoom(uid, friendUid, overlay?.title ?: "Direct Chat", alreadyExists)
                }
                repository.sendGroupMessage(
                    groupId = threadId,
                    userId = uid,
                    senderName = senderName,
                    text = note.take(1000),
                    memberUids = memberUids,
                    messageType = messageType,
                    pinLat = lat,
                    pinLng = lng,
                    pinLabel = placeLabel.take(100)
                ).onFailure { err ->
                    pushToast(err.localizedMessage ?: "Failed to share place.")
                }
            }
        } else {
            appendLocalMessage(
                threadId = threadId,
                msg = GroupMessage(
                    id = UUID.randomUUID().toString(),
                    groupId = threadId,
                    senderId = activeSessionId,
                    senderName = senderName,
                    text = note.take(1000),
                    messageType = messageType.name,
                    pinLat = lat,
                    pinLng = lng,
                    pinLabel = placeLabel.take(100),
                    memberUids = listOf(activeSessionId),
                    createdAt = Timestamp.now()
                )
            )
        }
    }

    fun shareTripPlanToActiveChat(trip: TripPlan) {
        val originsSummary = trip.originSummaries.take(3).joinToString(" · ")
        val note = buildString {
            append("Trip Plan: ${trip.title}")
            if (trip.avgDistanceKm > 0.0) {
                append(" · Avg ${GeoMath.formatDistance(trip.avgDistanceKm)}")
            }
            if (originsSummary.isNotBlank()) {
                append("\nFrom: $originsSummary")
            }
            if (trip.aiRationale.isNotBlank()) {
                append("\n${trip.aiRationale.take(180)}")
            }
        }
        sharePlaceToActiveChat(
            placeLabel = trip.meetupPlaceName,
            lat = trip.meetupLat,
            lng = trip.meetupLng,
            note = note,
            messageType = GroupMessageType.MEETUP_CARD
        )
        pushToast("Shared trip plan in chat")
    }

    fun shareActiveRouteToActiveChat() {
        val route = _mapState.value.activeRoadRoute ?: return
        val dest = route.waypoints.lastOrNull() ?: return
        val note = "Route Plan (${route.transportMode}) · ${route.durationLabel} · ${GeoMath.formatDistance(route.distanceKm)} — Tap to open on map"
        sharePlaceToActiveChat(
            placeLabel = route.destinationLabel,
            lat = dest.latitude,
            lng = dest.longitude,
            note = note,
            messageType = GroupMessageType.MEETUP_CARD
        )
        pushToast("Shared route plan in chat")
    }

    fun shareMyLiveLocationToChat() {
        val t = telemetry.value
        val label = if (t.gpsActive && t.internetActive) "Current location" else "Last known spot"
        val note = if (t.gpsActive && t.internetActive) {
            "Live · ${t.fusedSpeedKmh.toInt()} km/h"
        } else {
            "Offline · last pinned location"
        }
        sharePlaceToActiveChat(label, t.latitude, t.longitude, note)
    }

    fun shareMeetupToCircleChat() {
        val group = activeGroupOrNull()
        val calc = (_meetupResultState.value as? AiTaskState.Success)?.data ?: return
        val threadId = group?.id ?: "local_downtown_crew"
        val senderName = (profileState.value as? UiState.Success)?.data?.displayName ?: "You"
        val uid = currentUserId
        if (isCloudSignedIn && uid != null && group != null) {
            viewModelScope.launch {
                repository.updateGroupMeetup(group.id, calc.placeName, calc.latitude, calc.longitude, calc.rationale)
                repository.sendGroupMessage(
                    groupId = group.id,
                    userId = uid,
                    senderName = senderName,
                    text = "Avg ${GeoMath.formatDistance(calc.avgDistanceKm)} · ${calc.rationale}",
                    memberUids = group.memberUids,
                    messageType = GroupMessageType.MEETUP_CARD,
                    pinLat = calc.latitude,
                    pinLng = calc.longitude,
                    pinLabel = calc.placeName
                ).onSuccess {
                    openCircleChat()
                }
            }
        } else {
            appendLocalMessage(
                threadId = threadId,
                msg = GroupMessage(
                    id = UUID.randomUUID().toString(),
                    groupId = threadId,
                    senderId = activeSessionId,
                    senderName = senderName,
                    text = "Avg ${GeoMath.formatDistance(calc.avgDistanceKm)} · ${calc.rationale}",
                    messageType = GroupMessageType.MEETUP_CARD.name,
                    pinLat = calc.latitude,
                    pinLng = calc.longitude,
                    pinLabel = calc.placeName,
                    memberUids = group?.memberUids ?: listOf(activeSessionId),
                    createdAt = Timestamp.now()
                )
            )
            openCircleChat()
        }
    }

    private fun appendLocalMessage(threadId: String, msg: GroupMessage) {
        _localMessagesByThread.update { map ->
            val current = map[threadId].orEmpty()
            map + (threadId to (current + msg))
        }
    }

    fun activeGroupOrNull(): SquadGroup? {
        val publicGroups = (groupsState.value as? UiState.Success)?.data
            ?.filterNot { it.id.startsWith("dm_") }
            .orEmpty()
        val id = _selectedGroupId.value ?: return publicGroups.firstOrNull()
        return publicGroups.firstOrNull { it.id == id } ?: publicGroups.firstOrNull()
    }

    fun pushToast(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        val toastId = UUID.randomUUID().toString()
        val toast = WaylineToast(
            id = toastId,
            message = message,
            actionLabel = actionLabel,
            onAction = onAction
        )
        _toasts.update { current -> (current + toast).takeLast(4) }
        viewModelScope.launch {
            delay(if (actionLabel != null) 4500L else 3200L)
            dismissToast(toastId)
        }
    }

    fun dismissToast(id: String) {
        _toasts.update { current -> current.filterNot { it.id == id } }
    }

    fun showBannerMessage(message: String) {
        pushToast(message)
    }

    // --- TRACKED DEVICES, REMOTE SOUND, LOST MODE & OFFLINE BLE RELAY ACTIONS ---

    fun requiredBlePermissions(): Array<String> = bleService.requiredRuntimePermissions()

    fun hasAllBlePermissions(): Boolean = bleService.hasAllBlePermissions()

    fun getBondedBluetoothAccessories(): List<Pair<String, String>> = bleService.getBondedBluetoothAccessories()

    fun selectDevice(device: TrackedDevice) {
        _selectedDeviceId.value = device.deviceId
        focusOnCoordinate(device.latitude, device.longitude)
        if (_sheetDetent.value == SheetDetent.PEEK) {
            _sheetDetent.value = SheetDetent.HALF
        }
    }

    fun clearSelectedDevice() {
        _selectedDeviceId.value = null
    }

    fun playOrStopDeviceSound(device: TrackedDevice) {
        if (soundFinder.ringingDeviceId.value == device.deviceId) {
            soundFinder.stop()
            pushToast("Sound stopped")
            return
        }
        if (device.deviceId == thisPhoneDeviceId) {
            soundFinder.playFinderChime(device.deviceId)
            pushToast("Playing loud finder chime (85% alarm volume)")
            return
        }
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.requestRemoteRing(uid, device.deviceId)
                    .onSuccess {
                        pushToast("Sent remote Play Sound to ${device.name}")
                    }
                    .onFailure {
                        soundFinder.playFinderChime(device.deviceId)
                        pushToast("Playing local chime · ${device.name} offline")
                    }
            }
        } else {
            soundFinder.playFinderChime(device.deviceId)
            pushToast("Playing finder chime for ${device.name}")
        }
    }

    fun updateDeviceLostMode(device: TrackedDevice, enabled: Boolean, message: String?) {
        val cleanMsg = message?.trim()?.take(240)?.takeIf { it.isNotEmpty() }
        val updated = device.copy(
            lostModeEnabled = enabled,
            lostModeMessage = cleanMsg,
            lastSeenAt = System.currentTimeMillis()
        )
        _localDevices.update { list ->
            val exists = list.any { it.deviceId == updated.deviceId }
            if (exists) list.map { if (it.deviceId == updated.deviceId) updated else it } else list + updated
        }
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                val res = repository.updateDeviceLostMode(uid, updated.deviceId, enabled, cleanMsg)
                if (res.isFailure) {
                    repository.upsertTrackedDevice(uid, updated)
                }
            }
        }
        pushToast(if (enabled) "Lost Mode enabled for ${device.name}" else "Lost Mode turned off")
    }

    fun addTrackedDevice(
        name: String,
        category: DeviceCategory,
        bleAddress: String?,
        deviceToken: String?
    ) {
        val cleanName = name.trim().ifBlank { category.label }.take(60)
        val t = telemetry.value
        val newId = "dev_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val cleanToken = deviceToken
            ?.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
            ?.lowercase(Locale.US)
            ?.takeIf { it.length in 16..32 }
            ?: deviceStore.newDeviceToken()

        val newDevice = TrackedDevice(
            id = newId,
            ownerUid = activeSessionId,
            deviceId = newId,
            name = cleanName,
            category = category.name,
            deviceToken = cleanToken,
            bleAddress = bleAddress?.trim()?.take(32)?.takeIf { it.isNotEmpty() },
            latitude = t.latitude,
            longitude = t.longitude,
            accuracyMeters = t.accuracyMeters,
            batteryPercent = -1,
            locationSource = t.locationSource.name,
            lostModeEnabled = false,
            lostModeMessage = null,
            ringRequestedAt = 0L,
            lastDisconnectedAt = 0L,
            lastSeenAt = System.currentTimeMillis(),
            isOfflineRelayed = false
        )
        _localDevices.update { it + newDevice }
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.upsertTrackedDevice(uid, newDevice)
            }
        }
        selectDevice(newDevice)
        pushToast("Added $cleanName to Devices")
    }

    fun removeTrackedDevice(device: TrackedDevice) {
        if (device.deviceId == thisPhoneDeviceId) {
            pushToast("This phone is always tracked automatically.")
            return
        }
        if (_selectedDeviceId.value == device.deviceId) {
            _selectedDeviceId.value = null
        }
        _localDevices.update { list -> list.filterNot { it.deviceId == device.deviceId } }
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.deleteTrackedDevice(uid, device.deviceId)
            }
        }
        pushToast(
            message = "Removed ${device.name}",
            actionLabel = "Undo",
            onAction = {
                _localDevices.update { list ->
                    if (list.any { it.deviceId == device.deviceId }) list else list + device
                }
                if (isCloudSignedIn && uid != null) {
                    viewModelScope.launch {
                        repository.upsertTrackedDevice(uid, device)
                    }
                }
                pushToast("Restored ${device.name}")
            }
        )
    }

    fun toggleOfflineBleRelay(enabled: Boolean) {
        deviceStore.setRelayEnabledPreference(enabled)
        val uid = currentUserId
        if (isCloudSignedIn && uid != null) {
            viewModelScope.launch {
                repository.updatePrivacyPreferences(uid, bleRelayEnabled = enabled)
            }
        }
        if (enabled) {
            bleService.startOfflineRelay(deviceStore.thisPhoneDeviceToken)
            pushToast(bleService.status.value.statusMessage)
        } else {
            bleService.stopOfflineRelay()
            pushToast("Offline BLE crowd-relay paused")
        }
    }

    fun onBluetoothPermissionResult(enableRelayAfter: Boolean) {
        bleService.refreshCapabilities()
        if (enableRelayAfter && bleService.hasAllBlePermissions()) {
            toggleOfflineBleRelay(true)
        } else if (enableRelayAfter) {
            pushToast("Bluetooth permissions are needed for offline BLE relay.")
        }
    }

    fun startNearbyBleScan(device: TrackedDevice?) {
        bleService.startNearbyPrecisionScan(
            targetToken = device?.deviceToken,
            targetAddress = device?.bleAddress
        )
    }

    fun stopNearbyBleScan() {
        if (bleService.status.value.relayEnabled) {
            bleService.startOfflineRelay(deviceStore.thisPhoneDeviceToken)
        } else {
            bleService.stopScanning()
        }
    }

    fun checkCrowdRelayedSightings() {
        val uid = currentUserId
        if (!isCloudSignedIn || uid == null) {
            pushToast("Sign in with Google to check offline BLE sightings.")
            return
        }
        viewModelScope.launch {
            var updatedCount = 0
            devicesState.value.forEach { device ->
                val reports = repository.fetchAndConsumeBleSightings(device.deviceToken).getOrDefault(emptyList())
                val freshest = reports.firstOrNull() ?: return@forEach
                val reportedMs = freshest.reportedAt?.toDate()?.time ?: System.currentTimeMillis()
                if (reportedMs >= device.lastSeenAt || device.deviceId != thisPhoneDeviceId) {
                    val updated = device.copy(
                        latitude = freshest.latitude,
                        longitude = freshest.longitude,
                        accuracyMeters = freshest.accuracyMeters,
                        locationSource = LocationSourceMode.BLE_CROWD_RELAY.name,
                        lastSeenAt = reportedMs,
                        isOfflineRelayed = true
                    )
                    _localDevices.update { list ->
                        list.map { if (it.deviceId == updated.deviceId) updated else it }
                    }
                    repository.upsertTrackedDevice(uid, updated)
                    updatedCount++
                }
            }
            if (updatedCount > 0) {
                pushToast("Updated $updatedCount device(s) from offline BLE relay")
            } else {
                pushToast("No new offline BLE sightings yet")
            }
        }
    }

    fun routeToDevice(device: TrackedDevice) {
        setCustomDestination(device.name, device.latitude, device.longitude)
        _activeOverlay.value = WaylineOverlay.None
        _activeTab.value = WaylineTab.TRIP
        startStopwatch()
        pushToast("Routing to ${device.name}")
    }

    override fun onCleared() {
        super.onCleared()
        pauseStopwatch()
        soundFinder.stop()
        bleService.shutdown()
        wsClient.disconnect()
        sensorService.stop()
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
        return generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }
}
