package com.example.data.service

import android.util.Log
import com.example.data.model.AiAccuracyResult
import com.example.data.model.CoAssistantMessage
import com.example.data.model.ConnectedFriend
import com.example.data.model.MeetupCalculationResult
import com.example.data.model.MeetupOriginPoint
import com.example.data.model.MotionTelemetry
import com.example.data.model.OriginRouteEstimate
import com.example.data.model.RoadRouteOverlay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

internal fun formatAiProxyError(e: Exception, fallback: String): String {
    val message = generateSequence<Throwable>(e) { it.cause }
        .mapNotNull { it.localizedMessage?.trim()?.takeIf(String::isNotBlank) }
        .distinct()
        .joinToString(" — ")
    return message.ifBlank { fallback }
}

class WaylineAiService {

    suspend fun enhanceLocationAccuracy(
        telemetry: MotionTelemetry,
        breadcrumbs: List<RawGpsBreadcrumb>
    ): Result<AiAccuracyResult> {
        return try {
            val crumbsJson = JSONArray()
            breadcrumbs.takeLast(15).forEach { b ->
                crumbsJson.put(
                    JSONObject()
                        .put("latitude", b.latitude)
                        .put("longitude", b.longitude)
                        .put("accuracyMeters", b.accuracyMeters)
                        .put("speedKmh", b.speedKmh)
                        .put("accelLinearMs2", b.accelLinearMs2)
                )
            }

            val payload = JSONObject()
                .put("latitude", telemetry.latitude)
                .put("longitude", telemetry.longitude)
                .put("accuracyMeters", telemetry.accuracyMeters)
                .put("gpsSpeedKmh", telemetry.gpsSpeedKmh)
                .put("accelLinearMs2", telemetry.accelLinearMs2)
                .put("accelGForce", telemetry.accelGForce)
                .put("fusedSpeedKmh", telemetry.fusedSpeedKmh)
                .put("headingDegrees", telemetry.headingDegrees)
                .put("gpsActive", telemetry.gpsActive)
                .put("internetActive", telemetry.internetActive)
                .put("breadcrumbs", crumbsJson)

            val json = withTimeout(60_000L) {
                VercelAiProxyClient.enhanceLocation(payload)
            }

            val rawLat = json.getDouble("smoothedLat").coerceIn(-90.0, 90.0)
            val rawLng = json.getDouble("smoothedLng").coerceIn(-180.0, 180.0)
            val clampedLat = rawLat.coerceIn(telemetry.latitude - 0.005, telemetry.latitude + 0.005)
            val clampedLng = rawLng.coerceIn(telemetry.longitude - 0.005, telemetry.longitude + 0.005)

            Result.success(
                AiAccuracyResult(
                    smoothedLat = clampedLat,
                    smoothedLng = clampedLng,
                    estimatedErrorMeters = json.optDouble("estimatedErrorMeters", 4.5).coerceIn(1.0, 500.0),
                    confidencePercent = json.optInt("confidencePercent", 92).coerceIn(1, 100),
                    motionState = json.optString("motionState", "Stationary"),
                    insightSummary = json.optString(
                        "insightSummary",
                        "Filtered GPS drift using linear accelerometer velocity profile."
                    ).take(220)
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI location enhancement timed out", e)
            Result.failure(Exception("AI accuracy calibration timed out after 60s. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = formatAiProxyError(e, "AI location enhancement failed.")
            Log.e(TAG, "AI location enhancement failed: $detail", e)
            Result.failure(Exception(detail))
        }
    }

    suspend fun computeOptimalMeetup(
        origins: List<MeetupOriginPoint>
    ): Result<MeetupCalculationResult> {
        if (origins.size < 2) {
            return Result.failure(IllegalArgumentException("Add at least 2 origins to compute an optimal meetup."))
        }
        return try {
            val (centroidLat, centroidLng) = GeoMath.sphericalCentroid(origins)
            val originsJson = JSONArray()
            origins.take(12).forEach { o ->
                originsJson.put(
                    JSONObject()
                        .put("label", o.label)
                        .put("latitude", o.latitude)
                        .put("longitude", o.longitude)
                )
            }
            val payload = JSONObject()
                .put("origins", originsJson)
                .put("centroidLat", centroidLat)
                .put("centroidLng", centroidLng)

            val json = withTimeout(60_000L) {
                VercelAiProxyClient.computeOptimalMeetup(payload)
            }

            val placeName = json.getString("placeName").take(96)
            val meetupLat = json.getDouble("latitude").coerceIn(-90.0, 90.0)
            val meetupLng = json.getDouble("longitude").coerceIn(-180.0, 180.0)
            val rationale = json.getString("rationale").take(950)

            val routesJson = json.optJSONArray("perOriginRoutes")
            val routes = mutableListOf<OriginRouteEstimate>()
            if (routesJson != null) {
                for (i in 0 until routesJson.length()) {
                    val obj = routesJson.getJSONObject(i)
                    routes.add(
                        OriginRouteEstimate(
                            originLabel = obj.optString("originLabel", "Origin ${i + 1}"),
                            distanceKm = obj.optDouble("distanceKm", 0.0).coerceAtLeast(0.0),
                            estTravelTime = obj.optString("estTravelTime", "N/A"),
                            recommendedMode = obj.optString("recommendedMode", "Drive / Rail")
                        )
                    )
                }
            }

            val exactDistances = origins.map { GeoMath.distanceKm(it.latitude, it.longitude, meetupLat, meetupLng) }
            val avgDist = exactDistances.average()
            val maxDist = exactDistances.maxOrNull() ?: avgDist

            val venuesJson = json.optJSONArray("suggestedVenues")
            val venues = mutableListOf<String>()
            if (venuesJson != null) {
                for (i in 0 until venuesJson.length()) {
                    venues.add(venuesJson.getString(i))
                }
            }

            Result.success(
                MeetupCalculationResult(
                    placeName = placeName,
                    latitude = meetupLat,
                    longitude = meetupLng,
                    avgDistanceKm = avgDist,
                    maxDistanceKm = maxDist,
                    rationale = rationale,
                    perOriginRoutes = routes.ifEmpty {
                        origins.map { o ->
                            val d = GeoMath.distanceKm(o.latitude, o.longitude, meetupLat, meetupLng)
                            OriginRouteEstimate(
                                originLabel = o.label,
                                distanceKm = d,
                                estTravelTime = GeoMath.formatEtaMinutes((d / 65.0) * 60.0),
                                recommendedMode = if (d > 600) "Flight / Rail" else "Drive / Train"
                            )
                        }
                    },
                    suggestedVenues = venues
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI meetup optimization timed out", e)
            Result.failure(Exception("Meetup optimization timed out after 60s. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = formatAiProxyError(e, "Failed to compute shortest meetup point.")
            Log.e(TAG, "AI meetup optimization failed: $detail", e)
            Result.failure(Exception(detail))
        }
    }

    private val tripAgent = com.example.data.agent.WaylineTripAgent()

    /**
     * Delegates to the multi-turn tool-calling Travel Companion Agent (`WaylineTripAgent`)
     * backed by the Vercel server proxy (/api/ai) so GEMINI_API_KEY remains server-side.
     */
    suspend fun askTripCoAssistant(
        userQuery: String,
        telemetry: MotionTelemetry,
        currentDestinationLabel: String,
        friends: List<ConnectedFriend>,
        activeRoute: RoadRouteOverlay?,
        history: List<CoAssistantMessage>,
        memoryStore: com.example.data.agent.AgentMemoryStore? = null,
        onStatusUpdate: (Float, String) -> Unit = { _, _ -> }
    ): Result<CoAssistantMessage> {
        return tripAgent.run(
            userQuery = userQuery,
            telemetry = telemetry,
            currentDestinationLabel = currentDestinationLabel,
            friends = friends,
            activeRoute = activeRoute,
            history = history,
            memoryStore = memoryStore,
            onStatusUpdate = onStatusUpdate
        )
    }

    private companion object {
        const val TAG = "WaylineAiService"
    }
}
