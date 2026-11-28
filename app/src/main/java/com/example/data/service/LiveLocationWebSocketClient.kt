package com.example.data.service

import android.util.Log
import com.example.data.model.WebSocketStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

data class IncomingWsFriendFrame(
    val userId: String,
    val displayName: String,
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Double,
    val heading: Double,
    val gpsActive: Boolean,
    val internetActive: Boolean,
    val timestampMs: Long
)

class LiveLocationWebSocketClient {
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(WebSocketStatus.FIRESTORE_SYNC)
    val status: StateFlow<WebSocketStatus> = _status.asStateFlow()

    private val _incomingFrames = MutableSharedFlow<IncomingWsFriendFrame>(extraBufferCapacity = 32)
    val incomingFrames: SharedFlow<IncomingWsFriendFrame> = _incomingFrames.asSharedFlow()

    private var webSocket: WebSocket? = null
    private var activeUrl: String = ""
    private var currentUserId: String = ""
    private var subscribedFriends: List<String> = emptyList()
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private var closedManually = false

    fun configureAndConnect(url: String, userId: String, friendUids: List<String>) {
        val cleanUrl = url.trim()
        currentUserId = userId
        subscribedFriends = friendUids

        if (!isSafeRelayUrl(cleanUrl)) {
            disconnect()
            _status.value = WebSocketStatus.FIRESTORE_SYNC
            return
        }

        if (cleanUrl == activeUrl && webSocket != null && _status.value == WebSocketStatus.CONNECTED) {
            sendRegistration()
            return
        }

        disconnect()
        closedManually = false
        activeUrl = cleanUrl
        reconnectAttempt = 0
        openSocket()
    }

    fun updateSubscribedFriends(friendUids: List<String>) {
        subscribedFriends = friendUids
        if (_status.value == WebSocketStatus.CONNECTED) {
            sendRegistration()
        }
    }

    fun sendLocationUpdate(
        displayName: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        speedKmh: Double,
        heading: Double,
        accelMagnitude: Double,
        gpsActive: Boolean,
        internetActive: Boolean
    ) {
        val ws = webSocket ?: return
        if (_status.value != WebSocketStatus.CONNECTED) return
        val payload = JSONObject().apply {
            put("type", "LOCATION_UPDATE")
            put("userId", currentUserId)
            put("displayName", displayName)
            put("latitude", latitude)
            put("longitude", longitude)
            put("accuracyMeters", accuracyMeters)
            put("speedKmh", speedKmh)
            put("heading", heading)
            put("accelMagnitude", accelMagnitude)
            put("gpsActive", gpsActive)
            put("internetActive", internetActive)
        }
        ws.send(payload.toString())
    }

    private fun openSocket() {
        if (activeUrl.isBlank() || closedManually) return
        _status.value = if (reconnectAttempt == 0) WebSocketStatus.CONNECTING else WebSocketStatus.RECONNECTING

        val request = try {
            Request.Builder().url(activeUrl).build()
        } catch (e: Exception) {
            Log.w(TAG, "Invalid WebSocket URL: $activeUrl", e)
            _status.value = WebSocketStatus.FIRESTORE_SYNC
            return
        }

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                reconnectAttempt = 0
                _status.value = WebSocketStatus.CONNECTED
                sendRegistration()
            }

            override fun onMessage(ws: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    if (json.optString("type") == "FRIEND_LOCATION") {
                        val uid = json.optString("userId")
                        val lat = json.optDouble("latitude", Double.NaN)
                        val lng = json.optDouble("longitude", Double.NaN)
                        val speed = json.optDouble("speedKmh", 0.0).takeIf { it.isFinite() }?.coerceIn(0.0, 1500.0) ?: 0.0
                        val heading = json.optDouble("heading", 0.0).takeIf { it.isFinite() } ?: 0.0
                        if (
                            uid.isNotBlank() &&
                            uid in subscribedFriends &&
                            lat.isFinite() && lat in -90.0..90.0 &&
                            lng.isFinite() && lng in -180.0..180.0
                        ) {
                            _incomingFrames.tryEmit(
                                IncomingWsFriendFrame(
                                    userId = uid,
                                    displayName = json.optString("displayName").take(60),
                                    latitude = lat,
                                    longitude = lng,
                                    speedKmh = speed,
                                    heading = ((heading % 360.0) + 360.0) % 360.0,
                                    gpsActive = json.optBoolean("gpsActive", false),
                                    internetActive = json.optBoolean("internetActive", false),
                                    timestampMs = json.optLong("timestampMs", System.currentTimeMillis())
                                )
                            )
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed parsing WebSocket frame: ${e.message}")
                }
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                ws.close(1000, null)
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                webSocket = null
                if (!closedManually) scheduleReconnect()
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "WebSocket connection failed (${t.message}); using Firestore realtime sync.")
                webSocket = null
                if (!closedManually) scheduleReconnect()
            }
        })
    }

    private fun sendRegistration() {
        val ws = webSocket ?: return
        val payload = JSONObject().apply {
            put("type", "REGISTER")
            put("userId", currentUserId)
            put("friendUids", JSONArray(subscribedFriends))
        }
        ws.send(payload.toString())
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        reconnectAttempt++
        if (reconnectAttempt > 4) {
            _status.value = WebSocketStatus.FIRESTORE_SYNC
            return
        }
        _status.value = WebSocketStatus.RECONNECTING
        val backoffMs = (2_000L * (1 shl (reconnectAttempt - 1))).coerceAtMost(20_000L)
        reconnectJob = scope.launch {
            delay(backoffMs)
            openSocket()
        }
    }

    fun disconnect() {
        closedManually = true
        reconnectJob?.cancel()
        reconnectJob = null
        try {
            webSocket?.close(1000, "Client disconnecting")
        } catch (_: Exception) {
        }
        webSocket = null
        activeUrl = ""
        _status.value = WebSocketStatus.FIRESTORE_SYNC
    }

    companion object {
        private const val TAG = "WaylineWS"

        /**
         * Validates that a custom live-location relay URL uses encrypted TLS (`wss://`)
         * and targets a public host rather than loopback, link-local, metadata, or private-LAN addresses.
         */
        fun isSafeRelayUrl(rawUrl: String): Boolean {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty() || trimmed.length > 250) return false
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
            if (!uri.scheme.equals("wss", ignoreCase = true)) return false
            val host = uri.host?.lowercase(Locale.US)?.trim('[', ']') ?: return false
            if (host.isBlank() || host.contains(" ")) return false
            if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return false
            if (host == "::1" || host == "::" || host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd")) return false
            val ipv4Match = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$").matchEntire(host)
            if (ipv4Match != null) {
                val a = ipv4Match.groupValues[1].toIntOrNull() ?: return false
                val b = ipv4Match.groupValues[2].toIntOrNull() ?: return false
                val c = ipv4Match.groupValues[3].toIntOrNull() ?: return false
                val d = ipv4Match.groupValues[4].toIntOrNull() ?: return false
                if (a !in 0..255 || b !in 0..255 || c !in 0..255 || d !in 0..255) return false
                if (a == 0 || a == 10 || a == 127) return false
                if (a == 169 && b == 254) return false
                if (a == 192 && b == 168) return false
                if (a == 172 && b in 16..31) return false
                if (a == 100 && b in 64..127) return false
            }
            return true
        }
    }
}
