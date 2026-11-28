package com.example.data.service

import com.example.data.model.MeetupOriginPoint
import com.example.data.model.RouteLegStep
import com.example.data.model.RouteWaypoint
import com.example.data.model.TransportModeOption
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object GeoMath {
    private const val EARTH_RADIUS_KM = 6371.0088

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = (sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2).pow(2)).coerceIn(0.0, 1.0)
        val c = 2 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_KM * c
    }

    /**
     * Estimates realistic road corridor distance by applying an urban/highway circuity factor
     * over straight-line Haversine distance.
     */
    fun estimatedRoadDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val straight = distanceKm(lat1, lon1, lat2, lon2)
        val factor = when {
            straight < 1.5 -> 1.28
            straight < 25.0 -> 1.24
            else -> 1.18
        }
        return straight * factor
    }

    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lon2 - lon1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /**
     * Computes true 3D spherical geographic centroid for any number of origins
     * (e.g., Delhi, Patna/Bihar, Goa -> central India shortest midpoint).
     */
    fun sphericalCentroid(points: List<MeetupOriginPoint>): Pair<Double, Double> {
        if (points.isEmpty()) return 21.1458 to 79.0882
        if (points.size == 1) return points.first().latitude to points.first().longitude

        var x = 0.0
        var y = 0.0
        var z = 0.0
        for (p in points) {
            val latRad = p.latitude * PI / 180.0
            val lonRad = p.longitude * PI / 180.0
            x += cos(latRad) * cos(lonRad)
            y += cos(latRad) * sin(lonRad)
            z += sin(latRad)
        }
        val n = points.size.toDouble()
        x /= n
        y /= n
        z /= n
        val hyp = sqrt(x * x + y * y)
        val lat = atan2(z, hyp) * 180.0 / PI
        val lon = atan2(y, x) * 180.0 / PI
        return lat to lon
    }

    /**
     * Generates smooth road-corridor intermediate waypoints between origin and destination
     * when a route needs realistic turn geometry on the map.
     */
    fun buildRoadCorridorWaypoints(
        startLat: Double,
        startLng: Double,
        endLat: Double,
        endLng: Double,
        originLabel: String,
        destinationLabel: String
    ): List<RouteWaypoint> {
        val dLat = endLat - startLat
        val dLng = endLng - startLng
        val perpLat = -dLng * 0.075
        val perpLng = dLat * 0.075
        return listOf(
            RouteWaypoint(startLat, startLng, originLabel),
            RouteWaypoint(startLat + dLat * 0.25 + perpLat * 0.6, startLng + dLng * 0.25 + perpLng * 0.6, "Connector"),
            RouteWaypoint(startLat + dLat * 0.52 + perpLat, startLng + dLng * 0.52 + perpLng, "Main corridor"),
            RouteWaypoint(startLat + dLat * 0.78 - perpLat * 0.35, startLng + dLng * 0.78 - perpLng * 0.35, "Approach"),
            RouteWaypoint(endLat, endLng, destinationLabel)
        )
    }

    /**
     * Computes realistic multi-modal travel options (Car, Train, Transit, Bike, Walk)
     * calibrated by road distance so Trip estimates are grounded in physical travel speeds.
     */
    fun buildMultiModalOptions(roadDistKm: Double): List<TransportModeOption> {
        val safeKm = roadDistKm.coerceAtLeast(0.15)
        val carSpeed = when {
            safeKm < 8.0 -> 28.0
            safeKm < 40.0 -> 44.0
            else -> 68.0
        }
        val trainSpeed = if (safeKm < 30.0) 42.0 else 82.0
        val transitSpeed = if (safeKm < 15.0) 24.0 else 48.0
        val bikeSpeed = 17.5
        val walkSpeed = 4.8

        val carMin = (safeKm / carSpeed) * 60.0 + 3.0
        val trainMin = (safeKm / trainSpeed) * 60.0 + if (safeKm < 30.0) 9.0 else 22.0
        val transitMin = (safeKm / transitSpeed) * 60.0 + 10.0
        val bikeMin = (safeKm / bikeSpeed) * 60.0
        val walkMin = (safeKm / walkSpeed) * 60.0

        val recMode = when {
            safeKm <= 1.6 -> "Walk"
            safeKm <= 5.5 -> "Bike"
            safeKm <= 28.0 -> "Car"
            else -> "Train"
        }

        val options = mutableListOf(
            TransportModeOption(
                mode = "Car",
                durationLabel = formatEtaMinutes(carMin),
                distanceKm = safeKm,
                costEstimate = if (safeKm < 20.0) "Fuel · Low" else "Highway toll",
                timingHint = if (safeKm < 15.0) "Light city traffic" else "Best via expressway",
                recommended = recMode == "Car"
            ),
            TransportModeOption(
                mode = "Train",
                durationLabel = formatEtaMinutes(trainMin),
                distanceKm = safeKm * 0.96,
                costEstimate = if (safeKm < 30.0) "Metro / Rail" else "Express ticket",
                timingHint = if (safeKm < 30.0) "Every 8–12 min" else "Check next express",
                recommended = recMode == "Train"
            ),
            TransportModeOption(
                mode = "Transit",
                durationLabel = formatEtaMinutes(transitMin),
                distanceKm = safeKm * 1.04,
                costEstimate = "Standard fare",
                timingHint = "Direct bus / rail",
                recommended = false
            )
        )

        if (safeKm <= 45.0) {
            options.add(
                TransportModeOption(
                    mode = "Bike",
                    durationLabel = formatEtaMinutes(bikeMin),
                    distanceKm = safeKm * 0.98,
                    costEstimate = "Zero fare",
                    timingHint = "Lane friendly",
                    recommended = recMode == "Bike"
                )
            )
        }
        if (safeKm <= 12.0) {
            options.add(
                TransportModeOption(
                    mode = "Walk",
                    durationLabel = formatEtaMinutes(walkMin),
                    distanceKm = safeKm * 0.92,
                    costEstimate = "Free",
                    timingHint = "Sidewalk path",
                    recommended = recMode == "Walk"
                )
            )
        }
        return options
    }

    fun buildDefaultSteps(
        originLabel: String,
        destinationLabel: String,
        mode: String,
        roadDistKm: Double
    ): List<RouteLegStep> {
        val midKm = formatDistance(roadDistKm * 0.7)
        return when (mode) {
            "Train" -> listOf(
                RouteLegStep("Walk to nearest station", "Walk", "6 min", "From $originLabel"),
                RouteLegStep("Board express rail / metro", "Train", formatEtaMinutes((roadDistKm / 65.0) * 60.0), "Direct corridor · $midKm"),
                RouteLegStep("Arrive at $destinationLabel", "Walk", "5 min", "Exit toward main concourse")
            )
            "Transit" -> listOf(
                RouteLegStep("Head to transit stop", "Walk", "5 min", "Near $originLabel"),
                RouteLegStep("Take rapid bus / metro line", "Transit", formatEtaMinutes((roadDistKm / 30.0) * 60.0), "Main arterial corridor"),
                RouteLegStep("Arrive at $destinationLabel", "Walk", "4 min", "Short final walk")
            )
            "Bike" -> listOf(
                RouteLegStep("Depart $originLabel", "Bike", "2 min", "Join local bike corridor"),
                RouteLegStep("Follow main avenue", "Bike", formatEtaMinutes((roadDistKm / 17.5) * 60.0), "$midKm smooth grade"),
                RouteLegStep("Arrive at $destinationLabel", "Bike", "1 min", "Park near destination")
            )
            "Walk" -> listOf(
                RouteLegStep("Start from $originLabel", "Walk", "1 min", "Pedestrian route"),
                RouteLegStep("Continue straight to $destinationLabel", "Walk", formatEtaMinutes((roadDistKm / 4.8) * 60.0), formatDistance(roadDistKm))
            )
            else -> listOf(
                RouteLegStep("Depart $originLabel", "Car", "3 min", "Merge onto main road"),
                RouteLegStep("Stay on primary arterial corridor", "Car", formatEtaMinutes((roadDistKm / 46.0) * 60.0), "$midKm · fastest road"),
                RouteLegStep("Arrive at $destinationLabel", "Car", "2 min", "Destination on approach")
            )
        }
    }

    fun formatDistance(km: Double): String {
        return when {
            km < 0.01 -> "< 10 m"
            km < 1.0 -> "${(km * 1000.0).roundToInt()} m"
            km < 10.0 -> String.format(Locale.US, "%.2f km", km)
            km < 100.0 -> String.format(Locale.US, "%.1f km", km)
            else -> "${km.roundToInt()} km"
        }
    }

    fun formatStopwatch(elapsedMs: Long): String {
        val totalTenths = (elapsedMs / 100L).coerceAtLeast(0L)
        val tenths = totalTenths % 10
        val totalSeconds = totalTenths / 10
        val seconds = totalSeconds % 60
        val minutes = (totalSeconds / 60) % 60
        val hours = totalSeconds / 3600
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d.%d", hours, minutes, seconds, tenths)
        } else {
            String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
        }
    }

    fun formatEtaMinutes(minutes: Double?): String {
        if (minutes == null || minutes.isNaN() || minutes.isInfinite()) return "Calculating…"
        val rounded = minutes.roundToInt().coerceAtLeast(1)
        return when {
            rounded < 60 -> "$rounded min"
            rounded < 24 * 60 -> {
                val hrs = rounded / 60
                val rem = rounded % 60
                if (rem == 0) "${hrs}h" else "${hrs}h ${rem}m"
            }
            else -> {
                val days = rounded / (24 * 60)
                val hrs = (rounded % (24 * 60)) / 60
                "${days}d ${hrs}h"
            }
        }
    }

    fun formatRelativeTime(timestampMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
        if (timestampMs == null || timestampMs <= 0L) return "Unknown"
        val diffSec = ((nowMs - timestampMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 15 -> "Just now"
            diffSec < 60 -> "${diffSec}s ago"
            diffSec < 3600 -> "${diffSec / 60}m ago"
            diffSec < 86400 -> "${diffSec / 3600}h ago"
            else -> "${diffSec / 86400}d ago"
        }
    }

    val PresetIndiaCities: List<MeetupOriginPoint> = listOf(
        MeetupOriginPoint("city_delhi", "New Delhi", 28.6139, 77.2090),
        MeetupOriginPoint("city_patna", "Patna, Bihar", 25.5941, 85.1376),
        MeetupOriginPoint("city_goa", "Panaji, Goa", 15.4909, 73.8278),
        MeetupOriginPoint("city_mumbai", "Mumbai", 19.0760, 72.8777),
        MeetupOriginPoint("city_bengaluru", "Bengaluru", 12.9716, 77.5946),
        MeetupOriginPoint("city_hyderabad", "Hyderabad", 17.3850, 78.4867),
        MeetupOriginPoint("city_kolkata", "Kolkata", 22.5726, 88.3639),
        MeetupOriginPoint("city_jaipur", "Jaipur", 26.9124, 75.7873),
        MeetupOriginPoint("city_nagpur", "Nagpur", 21.1458, 79.0882),
        MeetupOriginPoint("city_pune", "Pune", 18.5204, 73.8567)
    )
}
