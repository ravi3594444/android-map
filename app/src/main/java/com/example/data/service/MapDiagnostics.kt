package com.example.data.service

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.BuildConfig
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

enum class DiagnosticStatus { OK, WARN, ERROR }

data class DiagnosticCheckItem(
    val title: String,
    val status: DiagnosticStatus,
    val detail: String
)

data class MapDiagnosticReport(
    val summaryHeadline: String,
    val summaryDetail: String,
    val overallStatus: DiagnosticStatus,
    val packageName: String,
    val appSha1: String,
    val maskedApiKey: String,
    val checks: List<DiagnosticCheckItem>
) {
    fun toShareableText(): String {
        val sb = StringBuilder()
        sb.appendLine("Quick Map Diagnostics")
        sb.appendLine("Status: $overallStatus — $summaryHeadline")
        sb.appendLine(summaryDetail)
        sb.appendLine("Package: $packageName")
        sb.appendLine("SHA-1: $appSha1")
        sb.appendLine("API Key: $maskedApiKey")
        sb.appendLine("--- Checks ---")
        checks.forEach { sb.appendLine("[${it.status}] ${it.title}: ${it.detail}") }
        return sb.toString().trim()
    }
}

object MapDiagnostics {

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    fun maskKey(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return "Empty / not set"
        if (trimmed.equals("YOUR_GOOGLE_MAPS_API_KEY", ignoreCase = true) || trimmed.startsWith("MY_")) {
            return "Placeholder ($trimmed)"
        }
        return if (trimmed.length <= 12) {
            "${trimmed.take(4)}… (${trimmed.length} chars)"
        } else {
            "${trimmed.take(8)}…${trimmed.takeLast(4)} (${trimmed.length} chars)"
        }
    }

    @Suppress("DEPRECATION")
    fun readAppSigningSha1(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo
                if (signingInfo == null) emptyArray()
                else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
                else signingInfo.signingCertificateHistory
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures ?: emptyArray()
            }
            val certBytes = signatures.firstOrNull()?.toByteArray() ?: return "Unavailable"
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { b -> "%02X".format(b) }
        }.getOrElse { "Error: ${it.message ?: it.javaClass.simpleName}" }
    }

    fun readManifestMapsApiKey(context: Context): String? {
        return runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    context.packageName,
                    PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
            }
            appInfo.metaData?.getString("com.google.android.geo.API_KEY")
        }.getOrNull()
    }

    private fun hasActiveInternet(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun probeTileUrl(name: String, url: String): DiagnosticCheckItem {
        val start = System.currentTimeMillis()
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "QuickMapAndroid/1.0 (com.aistudio.wayline.mrvkxq)")
                .header("Accept", "image/png,image/*;q=0.9")
                .build()
            probeClient.newCall(req).execute().use { resp ->
                val ms = System.currentTimeMillis() - start
                val len = resp.body?.bytes()?.size ?: 0
                when {
                    resp.isSuccessful && len > 256 -> DiagnosticCheckItem(
                        title = name,
                        status = DiagnosticStatus.OK,
                        detail = "HTTP ${resp.code} · ${len / 1024} KB in ${ms}ms"
                    )
                    resp.isSuccessful -> DiagnosticCheckItem(
                        title = name,
                        status = DiagnosticStatus.WARN,
                        detail = "HTTP ${resp.code} but empty tile ($len bytes) in ${ms}ms"
                    )
                    else -> DiagnosticCheckItem(
                        title = name,
                        status = DiagnosticStatus.ERROR,
                        detail = "HTTP ${resp.code} (${resp.message.ifBlank { "blocked" }}) in ${ms}ms"
                    )
                }
            }
        }.getOrElse { err ->
            val ms = System.currentTimeMillis() - start
            DiagnosticCheckItem(
                title = name,
                status = DiagnosticStatus.ERROR,
                detail = "${err.javaClass.simpleName}: ${err.message?.take(80) ?: "failed"} (${ms}ms)"
            )
        }
    }

    suspend fun runFullDiagnostics(
        context: Context,
        activeEngineName: String,
        googleMapLoaded: Boolean,
        googleMapTimedOut: Boolean,
        googleRendererStatus: String,
        freeTilesLoadedCount: Int,
        lastFreeTileError: String?
    ): MapDiagnosticReport = withContext(Dispatchers.IO) {
        val checks = mutableListOf<DiagnosticCheckItem>()

        val buildKey = BuildConfig.MAPS_API_KEY
        val manifestKey = readManifestMapsApiKey(context)
        val effectiveKey = manifestKey ?: buildKey
        val trimmedKey = effectiveKey.trim()
        val keyLooksValid = trimmedKey.length >= 20 &&
            !trimmedKey.equals("YOUR_GOOGLE_MAPS_API_KEY", ignoreCase = true) &&
            !trimmedKey.startsWith("MY_")
        val keyHasWhitespace = effectiveKey != trimmedKey

        checks += when {
            !keyLooksValid -> DiagnosticCheckItem(
                title = "Google Maps API key",
                status = DiagnosticStatus.ERROR,
                detail = "Missing or placeholder in APK (${maskKey(effectiveKey)}). Add MAPS_API_KEY secret and rebuild."
            )
            keyHasWhitespace -> DiagnosticCheckItem(
                title = "Google Maps API key",
                status = DiagnosticStatus.WARN,
                detail = "Key present (${maskKey(trimmedKey)}) but contains stray spaces/newlines."
            )
            !trimmedKey.startsWith("AIza") -> DiagnosticCheckItem(
                title = "Google Maps API key",
                status = DiagnosticStatus.WARN,
                detail = "Key present (${maskKey(trimmedKey)}), unusual prefix (Google keys usually start with AIza)."
            )
            else -> DiagnosticCheckItem(
                title = "Google Maps API key",
                status = DiagnosticStatus.OK,
                detail = "Baked into APK: ${maskKey(trimmedKey)}"
            )
        }

        // Play Services check
        val gmsCode = runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        }.getOrElse { ConnectionResult.SERVICE_MISSING }
        checks += if (gmsCode == ConnectionResult.SUCCESS) {
            DiagnosticCheckItem(
                title = "Google Play Services",
                status = DiagnosticStatus.OK,
                detail = "Available · Renderer: $googleRendererStatus"
            )
        } else {
            val errStr = GoogleApiAvailability.getInstance().getErrorString(gmsCode)
            DiagnosticCheckItem(
                title = "Google Play Services",
                status = DiagnosticStatus.ERROR,
                detail = "Unavailable ($errStr / code $gmsCode) — Google Maps SDK cannot load without Play Services."
            )
        }

        // Internet connectivity
        val hasNet = hasActiveInternet(context)
        checks += if (hasNet) {
            DiagnosticCheckItem(
                title = "Network connection",
                status = DiagnosticStatus.OK,
                detail = "Device reports active internet capability"
            )
        } else {
            DiagnosticCheckItem(
                title = "Network connection",
                status = DiagnosticStatus.ERROR,
                detail = "No active internet detected — map tiles require data or Wi-Fi."
            )
        }

        // Engine state
        checks += DiagnosticCheckItem(
            title = "Active map engine",
            status = when {
                activeEngineName.contains("Google") && googleMapTimedOut -> DiagnosticStatus.ERROR
                activeEngineName.contains("Google") && !googleMapLoaded -> DiagnosticStatus.WARN
                !activeEngineName.contains("Google") && freeTilesLoadedCount == 0 && !lastFreeTileError.isNullOrBlank() -> DiagnosticStatus.ERROR
                else -> DiagnosticStatus.OK
            },
            detail = buildString {
                append(activeEngineName)
                if (activeEngineName.contains("Google")) {
                    append(if (googleMapLoaded) " · SDK initialized" else if (googleMapTimedOut) " · Timed out" else " · Loading…")
                } else {
                    append(" · $freeTilesLoadedCount tiles loaded")
                    if (!lastFreeTileError.isNullOrBlank()) append(" · Last err: $lastFreeTileError")
                }
            }
        )

        // Live tile server probes (real HTTP requests to Esri Street & OSM)
        val esriProbe = probeTileUrl(
            name = "Esri Street tiles",
            url = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/14/6843/11709"
        )
        val osmProbe = probeTileUrl(
            name = "OpenStreetMap tiles",
            url = "https://tile.openstreetmap.org/14/11709/6843.png"
        )
        checks += esriProbe
        checks += osmProbe

        val sha1 = readAppSigningSha1(context)

        val (headline, detail, status) = when {
            !hasNet -> Triple(
                "No internet connection",
                "Turn on Wi-Fi or mobile data so map tiles can download.",
                DiagnosticStatus.ERROR
            )
            !keyLooksValid -> Triple(
                "Google Maps key is missing in this APK",
                "This APK was built without a valid MAPS_API_KEY. Use Free Street Map below right now, or set MAPS_API_KEY in GitHub Secrets and rebuild.",
                DiagnosticStatus.ERROR
            )
            gmsCode != ConnectionResult.SUCCESS -> Triple(
                "Google Play Services issue",
                "Google Maps SDK needs Google Play Services. Switch to Free Street Map below to get instant street maps.",
                DiagnosticStatus.ERROR
            )
            esriProbe.status == DiagnosticStatus.ERROR && osmProbe.status == DiagnosticStatus.ERROR -> Triple(
                "Network is blocking map tile servers",
                "Both Esri (${esriProbe.detail}) and OpenStreetMap (${osmProbe.detail}) failed. Check VPN, firewall, or mobile data.",
                DiagnosticStatus.ERROR
            )
            activeEngineName.contains("Google") -> Triple(
                "Google Maps blank? Check key restriction",
                "Android's Google Maps SDK stays blank (with no error popup) if Maps SDK for Android isn't enabled, billing is off, or the key's Android restriction doesn't match Package + SHA-1 below. You can switch to Free Street Map instantly below.",
                if (googleMapTimedOut) DiagnosticStatus.ERROR else DiagnosticStatus.WARN
            )
            freeTilesLoadedCount > 0 -> Triple(
                "Free Street Map is working ($freeTilesLoadedCount tiles)",
                "If you want Google Maps instead, copy the SHA-1 below into your Google Cloud API key's Android restriction and make sure Maps SDK for Android is enabled.",
                DiagnosticStatus.OK
            )
            else -> Triple(
                "Map tiles still loading",
                lastFreeTileError ?: "Waiting for tiles from ${esriProbe.title}. Tap Re-run checks if it stays empty.",
                DiagnosticStatus.WARN
            )
        }

        MapDiagnosticReport(
            summaryHeadline = headline,
            summaryDetail = detail,
            overallStatus = status,
            packageName = context.packageName,
            appSha1 = sha1,
            maskedApiKey = maskKey(effectiveKey),
            checks = checks
        )
    }
}
