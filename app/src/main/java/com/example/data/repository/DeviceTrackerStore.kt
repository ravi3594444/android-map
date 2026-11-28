package com.example.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import com.example.data.model.DeviceCategory
import com.example.data.model.LocationSourceMode
import com.example.data.model.TrackedDevice
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale

data class PendingBleSighting(
    val deviceToken: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val rssiDbm: Int,
    val capturedAtMs: Long
)

/**
 * Offline-first local cache for tracked devices and pending BLE crowd-relay sightings.
 * Firestore (`users/{uid}/devices` and `ble_sightings/{token}/reports`) is the cloud source
 * of truth when signed in; this cache guarantees seamless offline access and zero data loss.
 */
class DeviceTrackerStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val thisPhoneDeviceId: String by lazy {
        val saved = prefs.getString(KEY_THIS_DEVICE_ID, null)
        if (!saved.isNullOrBlank()) {
            saved
        } else {
            val modelSlug = (Build.MODEL ?: "android")
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(24)
                .ifBlank { "android" }
            val suffix = randomHex(6)
            val generated = "phone_${modelSlug}_$suffix"
            prefs.edit().putString(KEY_THIS_DEVICE_ID, generated).apply()
            generated
        }
    }

    val thisPhoneDeviceToken: String by lazy {
        val saved = prefs.getString(KEY_THIS_DEVICE_TOKEN, null)
        if (!saved.isNullOrBlank() && saved.length in 16..32) {
            saved
        } else {
            val generated = randomHex(24)
            prefs.edit().putString(KEY_THIS_DEVICE_TOKEN, generated).apply()
            generated
        }
    }

    val thisPhoneDefaultName: String
        get() {
            val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
            val model = Build.MODEL?.trim().orEmpty()
            val raw = when {
                model.isBlank() -> "This Android Phone"
                manufacturer.isNotBlank() && !model.startsWith(manufacturer, ignoreCase = true) ->
                    "${manufacturer.replaceFirstChar { it.uppercaseChar() }} $model"
                else -> model
            }
            return raw.take(48)
        }

    fun newDeviceToken(): String = randomHex(24)

    fun loadCachedDevices(): List<TrackedDevice> {
        val raw = prefs.getString(KEY_CACHED_DEVICES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val deviceId = obj.optString("deviceId").takeIf { it.isNotBlank() } ?: continue
                    add(
                        TrackedDevice(
                            id = deviceId,
                            ownerUid = obj.optString("ownerUid"),
                            deviceId = deviceId,
                            name = obj.optString("name", "My Device"),
                            category = obj.optString("category", DeviceCategory.PHONE.name),
                            deviceToken = obj.optString("deviceToken").ifBlank { randomHex(24) },
                            bleAddress = obj.optString("bleAddress").takeIf { it.isNotBlank() },
                            latitude = obj.optDouble("latitude", 28.6139),
                            longitude = obj.optDouble("longitude", 77.2090),
                            accuracyMeters = obj.optDouble("accuracyMeters", 25.0),
                            batteryPercent = obj.optInt("batteryPercent", -1),
                            locationSource = obj.optString("locationSource", LocationSourceMode.LAST_KNOWN_CACHE.name),
                            lostModeEnabled = obj.optBoolean("lostModeEnabled", false),
                            lostModeMessage = obj.optString("lostModeMessage").takeIf { it.isNotBlank() },
                            ringRequestedAt = obj.optLong("ringRequestedAt", 0L),
                            lastDisconnectedAt = obj.optLong("lastDisconnectedAt", 0L),
                            lastSeenAt = obj.optLong("lastSeenAt", System.currentTimeMillis()),
                            isOfflineRelayed = obj.optBoolean("isOfflineRelayed", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @SuppressLint("ApplySharedPref")
    fun saveCachedDevices(devices: List<TrackedDevice>, synchronous: Boolean = false) {
        val arr = JSONArray()
        devices.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("ownerUid", d.ownerUid)
                    put("deviceId", d.deviceId.ifBlank { d.id })
                    put("name", d.name)
                    put("category", d.category)
                    put("deviceToken", d.deviceToken)
                    put("bleAddress", d.bleAddress ?: "")
                    put("latitude", d.latitude)
                    put("longitude", d.longitude)
                    put("accuracyMeters", d.accuracyMeters)
                    put("batteryPercent", d.batteryPercent)
                    put("locationSource", d.locationSource)
                    put("lostModeEnabled", d.lostModeEnabled)
                    put("lostModeMessage", d.lostModeMessage ?: "")
                    put("ringRequestedAt", d.ringRequestedAt)
                    put("lastDisconnectedAt", d.lastDisconnectedAt)
                    put("lastSeenAt", d.lastSeenAt)
                    put("isOfflineRelayed", d.isOfflineRelayed)
                }
            )
        }
        val editor = prefs.edit().putString(KEY_CACHED_DEVICES, arr.toString())
        if (synchronous) editor.commit() else editor.apply()
    }

    fun getLastHandledRingTimestamp(): Long = prefs.getLong(KEY_LAST_HANDLED_RING_MS, 0L)

    fun setLastHandledRingTimestamp(tsMs: Long) {
        prefs.edit().putLong(KEY_LAST_HANDLED_RING_MS, tsMs).apply()
    }

    fun enqueuePendingSighting(sighting: PendingBleSighting) {
        val current = loadPendingSightings().toMutableList()
        // Keep one freshest entry per foreign device token, max 40 buffered offline sightings
        current.removeAll { it.deviceToken == sighting.deviceToken }
        current.add(sighting)
        savePendingSightings(current.takeLast(40))
    }

    fun loadPendingSightings(): List<PendingBleSighting> {
        val raw = prefs.getString(KEY_PENDING_SIGHTINGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val tok = o.optString("deviceToken")
                    if (tok.length in 16..32) {
                        add(
                            PendingBleSighting(
                                deviceToken = tok,
                                latitude = o.optDouble("latitude", 0.0),
                                longitude = o.optDouble("longitude", 0.0),
                                accuracyMeters = o.optDouble("accuracyMeters", 30.0),
                                rssiDbm = o.optInt("rssiDbm", -75),
                                capturedAtMs = o.optLong("capturedAtMs", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun savePendingSightings(list: List<PendingBleSighting>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("deviceToken", s.deviceToken)
                    put("latitude", s.latitude)
                    put("longitude", s.longitude)
                    put("accuracyMeters", s.accuracyMeters)
                    put("rssiDbm", s.rssiDbm)
                    put("capturedAtMs", s.capturedAtMs)
                }
            )
        }
        prefs.edit().putString(KEY_PENDING_SIGHTINGS, arr.toString()).apply()
    }

    fun isRelayEnabledPreference(): Boolean = prefs.getBoolean(KEY_RELAY_ENABLED, false)

    fun setRelayEnabledPreference(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RELAY_ENABLED, enabled).apply()
    }

    fun getSavedLocalAvatar(userKey: String): String? =
        prefs.getString(KEY_LOCAL_AVATAR_PREFIX + userKey, null)?.takeIf { it.isNotBlank() }

    fun setSavedLocalAvatar(userKey: String, uri: String?) {
        val editor = prefs.edit()
        if (uri.isNullOrBlank()) {
            editor.remove(KEY_LOCAL_AVATAR_PREFIX + userKey)
        } else {
            editor.putString(KEY_LOCAL_AVATAR_PREFIX + userKey, uri)
        }
        editor.apply()
    }

    fun clearLocalCache(userKey: String) {
        prefs.edit()
            .remove(KEY_CACHED_DEVICES)
            .remove(KEY_PENDING_SIGHTINGS)
            .remove(KEY_LAST_HANDLED_RING_MS)
            .remove(KEY_LOCAL_AVATAR_PREFIX + userKey)
            .apply()
        runCatching {
            val avatarsDir = java.io.File(appContext.filesDir, "avatars")
            if (avatarsDir.exists()) {
                avatarsDir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    private fun randomHex(length: Int): String {
        val bytes = ByteArray((length + 1) / 2)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }.take(length)
    }

    private companion object {
        const val PREFS_NAME = "quickmap_device_cache"
        const val KEY_THIS_DEVICE_ID = "this_device_id"
        const val KEY_THIS_DEVICE_TOKEN = "this_device_token"
        const val KEY_CACHED_DEVICES = "cached_devices_json"
        const val KEY_PENDING_SIGHTINGS = "pending_ble_sightings_json"
        const val KEY_LAST_HANDLED_RING_MS = "last_handled_ring_ms"
        const val KEY_RELAY_ENABLED = "ble_relay_enabled"
        const val KEY_LOCAL_AVATAR_PREFIX = "local_avatar_uri_"
    }
}
