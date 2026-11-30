package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

// --- FIRESTORE DATA MODELS (Strict 1:1 parity with firestore.rules) ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val inviteCode: String = "",
    val photoUrl: String? = null,
    val latitude: Double = 28.6139,
    val longitude: Double = 77.2090,
    val accuracyMeters: Double = 15.0,
    val speedKmh: Double = 0.0,
    val heading: Double = 0.0,
    val gpsActive: Boolean = false,
    val internetActive: Boolean = true,
    val aiEnhanced: Boolean = false,
    val aiSummary: String? = null,
    val cityLabel: String? = null,
    val wsRelayUrl: String? = null,
    val shareLocationWithCircle: Boolean = true,
    val bleRelayEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InviteCodeRecord(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val code: String = "",
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendLink(
    @DocumentId val id: String = "",
    val friendUid: String = "",
    val displayName: String = "",
    val inviteCode: String = "",
    val nickname: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveBeacon(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val displayName: String = "",
    val inviteCode: String = "",
    val photoUrl: String? = null,
    val latitude: Double = 28.6139,
    val longitude: Double = 77.2090,
    val accuracyMeters: Double = 20.0,
    val speedKmh: Double = 0.0,
    val heading: Double = 0.0,
    val gpsActive: Boolean = false,
    val internetActive: Boolean = false,
    val aiEnhanced: Boolean = false,
    val cityLabel: String? = null,
    val statusNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    /**
     * Green live signal indicator is strictly ON only when BOTH GPS and Internet are active
     * and the beacon heartbeat was updated within the last 5 minutes.
     */
    fun isLiveGreen(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!gpsActive || !internetActive) return false
        val updatedMs = updatedAt?.toDate()?.time ?: return false
        return (nowMs - updatedMs) <= 5 * 60 * 1000L
    }
}

@Keep
@IgnoreExtraProperties
data class SquadGroup(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val description: String? = null,
    val joinCode: String = "",
    val memberUids: List<String> = emptyList(),
    val meetupName: String? = null,
    val meetupLat: Double? = null,
    val meetupLng: Double? = null,
    val meetupSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupInviteRecord(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val ownerId: String = "",
    val joinCode: String = "",
    val groupName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class GroupMessageType {
    TEXT,
    LOCATION_PIN,
    MEETUP_CARD;

    companion object {
        fun fromRaw(raw: String?): GroupMessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

@Keep
@IgnoreExtraProperties
data class GroupMessage(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val messageType: String = GroupMessageType.TEXT.name,
    val pinLat: Double? = null,
    val pinLng: Double? = null,
    val pinLabel: String? = null,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedType(): GroupMessageType = GroupMessageType.fromRaw(messageType)
}

enum class TripStatus {
    PLANNED,
    ACTIVE,
    COMPLETED;

    companion object {
        fun fromRaw(raw: String?): TripStatus =
            entries.firstOrNull { it.name == raw } ?: PLANNED
    }
}

@Keep
@IgnoreExtraProperties
data class TripPlan(
    @DocumentId val id: String = "",
    val title: String = "",
    val originSummaries: List<String> = emptyList(),
    val meetupPlaceName: String = "",
    val meetupLat: Double = 21.1458,
    val meetupLng: Double = 79.0882,
    val avgDistanceKm: Double = 0.0,
    val aiRationale: String = "",
    val status: String = TripStatus.PLANNED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): TripStatus = TripStatus.fromRaw(status)
}

// --- DOMAIN & UI STATE MODELS ---

data class ConnectedFriend(
    val link: FriendLink,
    val beacon: LiveBeacon?,
    val wsOverrideLat: Double? = null,
    val wsOverrideLng: Double? = null,
    val wsSpeedKmh: Double? = null,
    val wsGpsActive: Boolean? = null,
    val wsInternetActive: Boolean? = null,
    val wsUpdatedAtMs: Long? = null
) {
    val displayName: String
        get() = link.nickname?.takeIf { it.isNotBlank() } ?: beacon?.displayName ?: link.displayName

    val latitude: Double
        get() = wsOverrideLat ?: beacon?.latitude ?: 28.6139

    val longitude: Double
        get() = wsOverrideLng ?: beacon?.longitude ?: 77.2090

    val speedKmh: Double
        get() = wsSpeedKmh ?: beacon?.speedKmh ?: 0.0

    val gpsActive: Boolean
        get() = wsGpsActive ?: beacon?.gpsActive ?: false

    val internetActive: Boolean
        get() = wsInternetActive ?: beacon?.internetActive ?: false

    val isLiveGreen: Boolean
        get() {
            if (wsUpdatedAtMs != null && (System.currentTimeMillis() - wsUpdatedAtMs) <= 60_000L) {
                return (wsGpsActive == true) && (wsInternetActive == true)
            }
            return beacon?.isLiveGreen() ?: false
        }

    val lastUpdatedMs: Long?
        get() = maxOf(wsUpdatedAtMs ?: 0L, beacon?.updatedAt?.toDate()?.time ?: 0L).takeIf { it > 0L }
}

enum class MapDimensionMode {
    MODE_2D,
    MODE_3D
}

enum class MapDetailMode(val label: String, val defaultTilt: Float, val buildingsEnabled: Boolean) {
    OPTIMIZED("Optimized", 0f, false),
    MEDIUM("Medium", 48f, true),
    FULL_DETAILED("Full Detailed", 66f, true)
}

enum class MapSurfaceType(val label: String) {
    DEFAULT("Default"),
    SATELLITE("Satellite"),
    TERRAIN("Terrain"),
    CLEAN("Clean")
}

enum class WebSocketStatus(val label: String) {
    FIRESTORE_SYNC("Firestore Live"),
    CONNECTING("Connecting WS…"),
    CONNECTED("Node.js WS Live"),
    RECONNECTING("Reconnecting WS…")
}

enum class LocationSourceMode(val label: String) {
    GPS_SATELLITE("GPS Satellite"),
    WIFI_CELL_NETWORK("Wi-Fi & Cell"),
    STATIONARY_POWER_SAVER("Power Saver"),
    BLE_CROWD_RELAY("BLE Crowd-Relay"),
    LAST_DISCONNECTED("Last Disconnected"),
    LAST_KNOWN_CACHE("Last Known");

    companion object {
        fun fromRaw(raw: String?): LocationSourceMode =
            entries.firstOrNull { it.name == raw } ?: LAST_KNOWN_CACHE
    }
}

data class MotionTelemetry(
    val latitude: Double = 28.6139,
    val longitude: Double = 77.2090,
    val accuracyMeters: Double = 25.0,
    val gpsSpeedKmh: Double = 0.0,
    val accelLinearMs2: Double = 0.0,
    val accelGForce: Double = 0.0,
    val fusedSpeedKmh: Double = 0.0,
    val headingDegrees: Double = 0.0,
    val gpsActive: Boolean = false,
    val internetActive: Boolean = true,
    val hasLocationPermission: Boolean = false,
    val hasLiveGpsFix: Boolean = false,
    val locationSource: LocationSourceMode = LocationSourceMode.LAST_KNOWN_CACHE,
    val wifiConnected: Boolean = false,
    val isStationary: Boolean = false,
    val batteryPercent: Int = -1,
    val sampleTimestampMs: Long = System.currentTimeMillis()
)

data class JourneyStopEvent(
    val id: String,
    val index: Int,
    val latitude: Double,
    val longitude: Double,
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val durationMs: Long = 0L
)

data class StopwatchEtaState(
    val running: Boolean = false,
    val elapsedMs: Long = 0L,
    val targetLabel: String = "",
    val targetLat: Double? = null,
    val targetLng: Double? = null,
    val distanceKm: Double = 0.0,
    val traveledDistanceKm: Double = 0.0,
    val estimatedMinutesRemaining: Double? = null,
    val currentFusedSpeedKmh: Double = 0.0,
    val peakSpeedKmh: Double = 0.0,
    val minMovingSpeedKmh: Double? = null,
    val averageSpeedKmh: Double = 0.0,
    val movingTimeMs: Long = 0L,
    val stoppedTimeMs: Long = 0L,
    val isCurrentlyStopped: Boolean = false,
    val currentStopDurationMs: Long = 0L,
    val stops: List<JourneyStopEvent> = emptyList()
)

data class AiAccuracyResult(
    val smoothedLat: Double,
    val smoothedLng: Double,
    val estimatedErrorMeters: Double,
    val confidencePercent: Int,
    val motionState: String,
    val insightSummary: String
)

data class MeetupOriginPoint(
    val id: String,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val fromFriendUid: String? = null
)

data class OriginRouteEstimate(
    val originLabel: String,
    val distanceKm: Double,
    val estTravelTime: String,
    val recommendedMode: String
)

data class MeetupCalculationResult(
    val placeName: String,
    val latitude: Double,
    val longitude: Double,
    val avgDistanceKm: Double,
    val maxDistanceKm: Double,
    val rationale: String,
    val perOriginRoutes: List<OriginRouteEstimate>,
    val suggestedVenues: List<String>
)

// --- TRIP ROUTING & MINI CO-ASSISTANT MODELS ---

data class RouteWaypoint(
    val latitude: Double,
    val longitude: Double,
    val label: String = ""
)

data class RouteLegStep(
    val instruction: String,
    val mode: String,
    val durationLabel: String,
    val detail: String = ""
)

data class TransportModeOption(
    val mode: String, // "Car", "Train", "Transit", "Bike", "Walk"
    val durationLabel: String,
    val distanceKm: Double,
    val costEstimate: String,
    val timingHint: String,
    val recommended: Boolean = false
)

data class RoadRouteOverlay(
    val id: String,
    val title: String,
    val originLabel: String,
    val destinationLabel: String,
    val destinationLat: Double,
    val destinationLng: Double,
    val transportMode: String,
    val distanceKm: Double,
    val durationLabel: String,
    val estimatedCost: String,
    val departureAdvice: String,
    val waypoints: List<RouteWaypoint>,
    val steps: List<RouteLegStep>,
    val transportOptions: List<TransportModeOption>
)

data class WebSourceCitation(
    val title: String,
    val url: String
)

data class StayOption(
    val name: String,
    val area: String,
    val pricePerNight: String,
    val ratingOrVibe: String,
    val highlight: String,
    val latitude: Double? = null,
    val longitude: Double? = null
)

data class CoPilotMapPin(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String = "",
    val latitude: Double,
    val longitude: Double,
    val kind: String = "stay" // "stay" | "place"
)

data class CoAssistantMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val webSources: List<WebSourceCitation> = emptyList(),
    val searchQueries: List<String> = emptyList(),
    val routeOverlay: RoadRouteOverlay? = null,
    val stayOptions: List<StayOption> = emptyList(),
    val itineraryStops: List<String> = emptyList(),
    val memoryUpdatedNotes: List<String> = emptyList(),
    val trace: com.example.data.agent.AgentRunTrace? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

data class TripChecklistItem(
    val id: String,
    val title: String,
    val timeHint: String = "",
    val completed: Boolean = false
)

// --- MY DEVICES, OFFLINE BLE CROWD-RELAY & PROXIMITY FINDER MODELS ---

enum class DeviceCategory(val label: String) {
    PHONE("Phone"),
    EARBUDS("Earbuds"),
    TABLET("Tablet"),
    TAG("Tracker Tag"),
    WATCH("Watch"),
    LAPTOP("Laptop");

    companion object {
        fun fromRaw(raw: String?): DeviceCategory =
            entries.firstOrNull { it.name == raw } ?: PHONE
    }
}

@Keep
@IgnoreExtraProperties
data class TrackedDevice(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val deviceId: String = "",
    val name: String = "",
    val category: String = DeviceCategory.PHONE.name,
    val deviceToken: String = "",
    val bleAddress: String? = null,
    val latitude: Double = 28.6139,
    val longitude: Double = 77.2090,
    val accuracyMeters: Double = 25.0,
    val batteryPercent: Int = -1,
    val locationSource: String = LocationSourceMode.LAST_KNOWN_CACHE.name,
    val lostModeEnabled: Boolean = false,
    val lostModeMessage: String? = null,
    val ringRequestedAt: Long = 0L,
    val lastDisconnectedAt: Long = 0L,
    val lastSeenAt: Long = System.currentTimeMillis(),
    @get:PropertyName("isOfflineRelayed")
    @PropertyName("isOfflineRelayed")
    val isOfflineRelayed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedCategory(): DeviceCategory = DeviceCategory.fromRaw(category)
    fun resolvedSource(): LocationSourceMode = LocationSourceMode.fromRaw(locationSource)
}

@Keep
@IgnoreExtraProperties
data class BleSightingReport(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val deviceToken: String = "",
    val latitude: Double = 28.6139,
    val longitude: Double = 77.2090,
    val accuracyMeters: Double = 30.0,
    val rssiDbm: Int = -75,
    @ServerTimestamp val reportedAt: Timestamp? = null
)

data class ScannedBleDevice(
    val address: String,
    val name: String,
    val rssiDbm: Int,
    val estimatedMeters: Double,
    val deviceToken: String? = null,
    val isQuickMapBeacon: Boolean = false,
    val seenAtMs: Long = System.currentTimeMillis()
)

data class BleRelayStatus(
    val relayEnabled: Boolean = false,
    val advertisingActive: Boolean = false,
    val scanningActive: Boolean = false,
    val bluetoothSupported: Boolean = true,
    val bluetoothEnabled: Boolean = false,
    val hasBluetoothPermissions: Boolean = false,
    val throttledUntilMs: Long = 0L,
    val relayedSightingsCount: Int = 0,
    val statusMessage: String = "Offline BLE relay paused"
)

data class LowBatteryCheckpointEvent(
    val thresholdPercent: Int,
    val batteryPercent: Int,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val locationSource: LocationSourceMode,
    val timestampMs: Long = System.currentTimeMillis()
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiTaskState<out T> {
    data object Idle : AiTaskState<Nothing>
    data object Loading : AiTaskState<Nothing>
    data class Success<T>(val data: T) : AiTaskState<T>
    data class Error(val message: String) : AiTaskState<Nothing>
}

