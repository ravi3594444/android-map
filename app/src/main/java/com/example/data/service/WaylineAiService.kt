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
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

class WaylineAiService {

    private val locationEnhancerModel by lazy {
        val schema = Schema.obj(
            properties = mapOf(
                "smoothedLat" to Schema.double(description = "Refined latitude between -90 and 90"),
                "smoothedLng" to Schema.double(description = "Refined longitude between -180 and 180"),
                "estimatedErrorMeters" to Schema.double(description = "Estimated residual position error in meters"),
                "confidencePercent" to Schema.integer(description = "Confidence score from 0 to 100"),
                "motionState" to Schema.enumeration(
                    values = listOf("Stationary", "Walking", "Cycling", "Driving", "Transit"),
                    description = "Inferred user motion classification"
                ),
                "insightSummary" to Schema.string(description = "Concise 1-sentence technical explanation of the GPS + accelerometer fusion result")
            )
        )
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                temperature = 0.2f
            }
        )
    }

    private val meetupOptimizerModel by lazy {
        val routeItemSchema = Schema.obj(
            properties = mapOf(
                "originLabel" to Schema.string(description = "Origin city or friend name"),
                "distanceKm" to Schema.double(description = "Approximate travel distance in kilometers"),
                "estTravelTime" to Schema.string(description = "Human-readable estimated travel time e.g. '2h 15m flight / 14h train'"),
                "recommendedMode" to Schema.string(description = "Fastest practical mode e.g. 'Flight', 'Express Train', 'Highway Drive'")
            )
        )
        val schema = Schema.obj(
            properties = mapOf(
                "placeName" to Schema.string(description = "Optimal central real-world meeting city or hub name"),
                "latitude" to Schema.double(description = "Meeting place latitude"),
                "longitude" to Schema.double(description = "Meeting place longitude"),
                "rationale" to Schema.string(description = "Clear 2-3 sentence explanation of why this hub minimizes total distance and travel imbalance for all friends"),
                "perOriginRoutes" to Schema.array(items = routeItemSchema, description = "Estimated travel breakdown for each participant origin"),
                "suggestedVenues" to Schema.array(items = Schema.string(), description = "3 memorable meetup landmarks or hangout hubs at the destination")
            )
        )
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                temperature = 0.3f
            }
        )
    }

    suspend fun enhanceLocationAccuracy(
        telemetry: MotionTelemetry,
        breadcrumbs: List<RawGpsBreadcrumb>
    ): Result<AiAccuracyResult> {
        return try {
            val crumbSummary = if (breadcrumbs.isEmpty()) {
                "Single fix: lat=${telemetry.latitude}, lng=${telemetry.longitude}, acc=${telemetry.accuracyMeters}m"
            } else {
                breadcrumbs.joinToString("\n") { b ->
                    String.format(
                        Locale.US,
                        "- lat=%.6f, lng=%.6f, acc=%.1fm, speed=%.1fkm/h, accel=%.2fm/s2",
                        b.latitude, b.longitude, b.accuracyMeters, b.speedKmh, b.accelLinearMs2
                    )
                }
            }

            val prompt = """
                You are a sensor-fusion GPS & IMU Kalman filter assistant for a live location sharing app.
                Analyze the following live GPS coordinates and phone accelerometer telemetry to detect multipath jitter or drift, compute a smoothed high-accuracy coordinate close to the real observations, classify the motion state, and estimate post-fusion accuracy in meters.

                Current live sample:
                - Latitude: ${telemetry.latitude}
                - Longitude: ${telemetry.longitude}
                - Reported GPS accuracy radius: ${telemetry.accuracyMeters} meters
                - GPS speed: ${String.format(Locale.US, "%.2f", telemetry.gpsSpeedKmh)} km/h
                - Accelerometer linear magnitude: ${String.format(Locale.US, "%.2f", telemetry.accelLinearMs2)} m/s² (${String.format(Locale.US, "%.2f", telemetry.accelGForce)} G)
                - Fused speed: ${String.format(Locale.US, "%.2f", telemetry.fusedSpeedKmh)} km/h
                - Heading: ${String.format(Locale.US, "%.1f", telemetry.headingDegrees)}°
                - GPS active: ${telemetry.gpsActive}, Internet active: ${telemetry.internetActive}

                Recent breadcrumbs:
                $crumbSummary

                Keep smoothedLat and smoothedLng realistic and strictly within 0.002 degrees of the observed coordinates.
            """.trimIndent()

            val response = withTimeout(60_000L) {
                locationEnhancerModel.generateContent(prompt)
            }
            val rawJson = response.text
                ?: throw IllegalStateException("AI location optimizer returned an empty response.")
            val json = JSONObject(rawJson)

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
            Log.e(TAG, "AI location enhancement failed", e)
            Result.failure(Exception(e.localizedMessage ?: "AI location enhancement failed."))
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
            val originLines = origins.joinToString("\n") { o ->
                String.format(Locale.US, "- %s (lat=%.4f, lng=%.4f)", o.label, o.latitude, o.longitude)
            }

            val prompt = """
                You are an expert travel & geospatial meetup planner.
                A group of friends located across different places want to meet at ONE real-world city or travel hub that is shortest and fairest for everyone combined (minimizing max travel burden and maximizing real highway/rail/flight connectivity).

                Participant origins:
                $originLines

                Exact geometric spherical midpoint: lat=${String.format(Locale.US, "%.4f", centroidLat)}, lng=${String.format(Locale.US, "%.4f", centroidLng)}

                Pick the best real-world city or accessible destination near the geometric midpoint (for example, for Delhi + Bihar/Patna + Goa, a major central hub like Nagpur, Bhopal, Indore, or Hyderabad depending on fairness and connectivity).
                Return accurate coordinates for that city, realistic distance & travel time estimates from every origin, a concise rationale, and 3 top hangout/meetup venues there.
            """.trimIndent()

            val response = withTimeout(60_000L) {
                meetupOptimizerModel.generateContent(prompt)
            }
            val rawJson = response.text
                ?: throw IllegalStateException("AI meetup optimizer returned an empty response.")
            val json = JSONObject(rawJson)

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
            Log.e(TAG, "AI meetup optimization failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Failed to compute shortest meetup point."))
        }
    }

    private val tripAgent = com.example.data.agent.WaylineTripAgent()

    /**
     * Delegates to the official Firebase AI Logic Multi-Turn Tool-Calling Agent (`WaylineTripAgent`)
     * with declarative FunctionDeclarations, live Google Search Grounding, and end-to-end execution tracing.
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
