package com.example.data.agent

import com.example.data.model.MotionTelemetry
import com.example.data.model.RoadRouteOverlay
import com.example.data.model.RouteLegStep
import com.example.data.model.RouteWaypoint
import com.example.data.model.StayOption
import com.example.data.model.TransportModeOption
import com.example.data.model.WebSourceCitation
import com.example.data.service.GeoMath
import com.example.data.service.ProxyToolCall
import com.example.data.service.VercelAiProxyClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Mutable accumulator collecting structured artifacts emitted by tool calls during a single agent run.
 * Keeps UI/map/stay/memory state cleanly decoupled from LLM prompt logic.
 */
class AgentRunArtifacts {
    var routeOverlay: RoadRouteOverlay? = null
    val transportOptions = mutableListOf<TransportModeOption>()
    val stayOptions = mutableListOf<StayOption>()
    val itineraryStops = mutableListOf<String>()
    val webSources = mutableListOf<WebSourceCitation>()
    val searchQueries = mutableListOf<String>()
    val memoryUpdatedNotes = mutableListOf<String>()

    fun buildFinalRouteOverlay(): RoadRouteOverlay? {
        val base = routeOverlay ?: return null
        val mergedOptions = (transportOptions + base.transportOptions)
            .distinctBy { it.mode }
            .ifEmpty { GeoMath.buildMultiModalOptions(base.distanceKm) }
        return base.copy(transportOptions = mergedOptions)
    }
}

/**
 * Local tool executor for the Quick Map Trip Co-pilot agent.
 * Tool declarations live server-side in /api/ai.js; when Gemini requests a tool call,
 * this registry executes it locally (or invokes /api/ai web_search) and returns the
 * Gemini REST `functionResponse` part JSON to send back on the next turn.
 */
object WaylineAgentTools {

    const val TOOL_UPDATE_MEMORY = "update_companion_memory"
    const val TOOL_SEARCH_WEB = "search_live_web"
    const val TOOL_FIND_STAYS = "find_hotels_and_stays"
    const val TOOL_PLOT_ROUTE = "plot_road_route_on_map"
    const val TOOL_COMPARE_MODES = "compare_transport_modes"
    const val TOOL_ADD_STOPS = "add_trip_plan_stops"

    suspend fun execute(
        call: ProxyToolCall,
        telemetry: MotionTelemetry,
        memoryStore: AgentMemoryStore?,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit
    ): JSONObject {
        val startMs = System.currentTimeMillis()
        val responseObj = when (call.name) {
            TOOL_UPDATE_MEMORY -> executeUpdateMemory(call, memoryStore, artifacts, tracer, onStatusUpdate, startMs)
            TOOL_SEARCH_WEB -> executeSearchLiveWeb(call, artifacts, tracer, onStatusUpdate, startMs)
            TOOL_FIND_STAYS -> executeFindStays(call, artifacts, tracer, onStatusUpdate, startMs)
            TOOL_PLOT_ROUTE -> executePlotRoadRoute(call, telemetry, artifacts, tracer, onStatusUpdate, startMs)
            TOOL_COMPARE_MODES -> executeCompareModes(call, artifacts, tracer, onStatusUpdate, startMs)
            TOOL_ADD_STOPS -> executeAddStops(call, artifacts, tracer, onStatusUpdate, startMs)
            else -> {
                val elapsed = System.currentTimeMillis() - startMs
                tracer.recordSpan(
                    type = AgentSpanType.ERROR,
                    name = call.name,
                    inputSummary = call.args.toString().take(120),
                    outputSummary = "Unknown tool requested",
                    latencyMs = elapsed,
                    success = false
                )
                JSONObject().put("error", "Unknown tool: ${call.name}")
            }
        }

        val fnResponse = JSONObject()
            .put("name", call.name)
            .put("response", responseObj)
        if (!call.id.isNullOrBlank()) {
            fnResponse.put("id", call.id)
        }
        return JSONObject().put("functionResponse", fnResponse)
    }

    private fun executeUpdateMemory(
        call: ProxyToolCall,
        memoryStore: AgentMemoryStore?,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): JSONObject {
        onStatusUpdate(0.28f, "Updating companion memory…")
        val args = call.args
        val ltChanges = memoryStore?.updateLongTerm(
            travelerName = args.optCleanString("traveler_name"),
            homeBase = args.optCleanString("home_base"),
            budgetStyle = args.optCleanString("budget_style"),
            stayPreferences = args.optCleanString("stay_preferences"),
            preferredMode = args.optCleanString("preferred_mode"),
            durableFact = args.optCleanString("durable_fact"),
            pastTrip = args.optCleanString("past_trip")
        ).orEmpty()

        val stChanges = memoryStore?.updateShortTerm(
            tripMood = args.optCleanString("trip_mood"),
            activeDestination = args.optCleanString("active_destination"),
            travelDatesHint = args.optCleanString("travel_dates"),
            travelersHint = args.optCleanString("travelers_hint"),
            budgetHint = args.optCleanString("budget_hint"),
            workingNote = args.optCleanString("session_note")
        ).orEmpty()

        val allChanges = (ltChanges + stChanges).distinct()
        artifacts.memoryUpdatedNotes.addAll(allChanges)

        tracer.recordSpan(
            type = AgentSpanType.MEMORY,
            name = TOOL_UPDATE_MEMORY,
            inputSummary = "LT(${ltChanges.size}) + ST(${stChanges.size})",
            outputSummary = allChanges.joinToString(" · ").ifBlank { "Memory already up to date" },
            latencyMs = System.currentTimeMillis() - startMs,
            success = true
        )

        return JSONObject()
            .put("status", "remembered")
            .put("saved_items", allChanges.joinToString("; ").ifBlank { "no new changes" })
    }

    private suspend fun executeSearchLiveWeb(
        call: ProxyToolCall,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): JSONObject {
        val query = call.args.optCleanString("query").orEmpty().ifBlank { "local transit routes hotels and timings" }
        onStatusUpdate(0.42f, "Searching live web: ${query.take(34)}…")
        return try {
            val result = withTimeout(45_000L) {
                VercelAiProxyClient.searchLiveWeb(query)
            }
            artifacts.searchQueries.addAll(result.searchQueries)
            artifacts.webSources.addAll(result.sources)

            tracer.recordSpan(
                type = AgentSpanType.WEB_SEARCH,
                name = TOOL_SEARCH_WEB,
                inputSummary = query,
                outputSummary = "${result.sources.size} web sources · ${result.searchQueries.firstOrNull() ?: query}",
                latencyMs = System.currentTimeMillis() - startMs,
                promptTokens = result.promptTokens,
                outputTokens = result.outputTokens,
                success = true
            )

            JSONObject()
                .put("status", "ok")
                .put("findings", result.summary.ifBlank { "No live bulletins found." })
                .put("source_count", result.sources.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            tracer.recordSpan(
                type = AgentSpanType.WEB_SEARCH,
                name = TOOL_SEARCH_WEB,
                inputSummary = query,
                outputSummary = e.localizedMessage ?: "Web search failed",
                latencyMs = System.currentTimeMillis() - startMs,
                success = false
            )
            JSONObject()
                .put("status", "fallback")
                .put("error", e.localizedMessage ?: "Live search unavailable")
        }
    }

    private fun executeFindStays(
        call: ProxyToolCall,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): JSONObject {
        val loc = call.args.optCleanString("location_label").orEmpty().ifBlank { "destination" }
        onStatusUpdate(0.64f, "Organizing hotels & rooms near ${loc.take(26)}…")
        val rawStays = call.args.optJSONArray("stays") ?: JSONArray()
        val parsed = mutableListOf<StayOption>()
        for (i in 0 until rawStays.length()) {
            val obj = rawStays.optJSONObject(i) ?: continue
            val name = obj.optCleanString("name").orEmpty().trim()
            if (name.isBlank()) continue
            val lat = obj.optCleanDouble("lat")?.takeIf { it in -90.0..90.0 }
            val lng = obj.optCleanDouble("lng")?.takeIf { it in -180.0..180.0 }
            parsed.add(
                StayOption(
                    name = name.take(64),
                    area = obj.optCleanString("area").orEmpty().ifBlank { loc }.take(48),
                    pricePerNight = obj.optCleanString("price_per_night").orEmpty().ifBlank { "Check rates" }.take(28),
                    ratingOrVibe = obj.optCleanString("rating_or_vibe").orEmpty().ifBlank { "Well-rated stay" }.take(36),
                    highlight = obj.optCleanString("highlight").orEmpty().ifBlank { "Convenient location" }.take(84),
                    latitude = lat,
                    longitude = lng
                )
            )
        }
        val uniqueStays = parsed.distinctBy { it.name.lowercase(Locale.US) }
        artifacts.stayOptions.addAll(uniqueStays)

        tracer.recordSpan(
            type = AgentSpanType.TOOL_CALL,
            name = TOOL_FIND_STAYS,
            inputSummary = loc,
            outputSummary = "${uniqueStays.size} stays: ${uniqueStays.take(2).joinToString(", ") { it.name }}",
            latencyMs = System.currentTimeMillis() - startMs,
            success = true
        )

        return JSONObject()
            .put("status", "published")
            .put("stays_count", uniqueStays.size)
    }

    private fun executePlotRoadRoute(
        call: ProxyToolCall,
        telemetry: MotionTelemetry,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): JSONObject {
        onStatusUpdate(0.70f, "Plotting road corridor on Quick Map…")
        val args = call.args
        val destLabel = args.optCleanString("destination_label").orEmpty().ifBlank { "Destination" }.take(56)
        val originLabel = args.optCleanString("origin_label").orEmpty().ifBlank { "Current location" }.take(40)
        val destLat = args.optCleanDouble("destination_lat")?.coerceIn(-90.0, 90.0) ?: (telemetry.latitude + 0.03)
        val destLng = args.optCleanDouble("destination_lng")?.coerceIn(-180.0, 180.0) ?: (telemetry.longitude + 0.03)
        val mode = normalizeMode(args.optCleanString("transport_mode").orEmpty())

        val exactRoadKm = GeoMath.estimatedRoadDistanceKm(telemetry.latitude, telemetry.longitude, destLat, destLng)
        val distKm = args.optCleanDouble("distance_km")?.takeIf { it > 0.05 } ?: exactRoadKm

        val rawWaypoints = args.optJSONArray("waypoints") ?: JSONArray()
        val parsedWaypoints = mutableListOf<RouteWaypoint>()
        for (i in 0 until rawWaypoints.length()) {
            val obj = rawWaypoints.optJSONObject(i) ?: continue
            val lat = obj.optCleanDouble("lat") ?: continue
            val lng = obj.optCleanDouble("lng") ?: continue
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) continue
            parsedWaypoints.add(RouteWaypoint(lat, lng, obj.optCleanString("label").orEmpty().take(40)))
        }

        val finalWaypoints = if (parsedWaypoints.size >= 2) {
            parsedWaypoints
        } else {
            GeoMath.buildRoadCorridorWaypoints(
                startLat = telemetry.latitude,
                startLng = telemetry.longitude,
                endLat = destLat,
                endLng = destLng,
                originLabel = originLabel,
                destinationLabel = destLabel
            )
        }

        val rawSteps = args.optJSONArray("steps") ?: JSONArray()
        val parsedSteps = mutableListOf<RouteLegStep>()
        for (i in 0 until rawSteps.length()) {
            val obj = rawSteps.optJSONObject(i) ?: continue
            val instruction = obj.optCleanString("instruction").orEmpty().trim()
            if (instruction.isBlank()) continue
            parsedSteps.add(
                RouteLegStep(
                    instruction = instruction.take(90),
                    mode = normalizeMode(obj.optCleanString("mode").orEmpty().ifBlank { mode }),
                    durationLabel = obj.optCleanString("duration_label").orEmpty().ifBlank { "5 min" }.take(20),
                    detail = obj.optCleanString("detail").orEmpty().take(64)
                )
            )
        }
        val finalSteps = parsedSteps.ifEmpty {
            GeoMath.buildDefaultSteps(originLabel, destLabel, mode, distKm)
        }

        val defaultOptions = GeoMath.buildMultiModalOptions(distKm)
        val matchedDefault = defaultOptions.firstOrNull { it.mode == mode } ?: defaultOptions.first()
        val durationLabel = args.optCleanString("duration_label").orEmpty().ifBlank { matchedDefault.durationLabel }.take(24)
        val estimatedCost = args.optCleanString("estimated_cost").orEmpty().ifBlank { matchedDefault.costEstimate }.take(40)
        val departureAdvice = args.optCleanString("departure_advice").orEmpty().ifBlank { matchedDefault.timingHint }.take(120)
        val title = args.optCleanString("title").orEmpty().ifBlank { "$originLabel to $destLabel" }.take(80)

        artifacts.routeOverlay = RoadRouteOverlay(
            id = UUID.randomUUID().toString(),
            title = title,
            originLabel = originLabel,
            destinationLabel = destLabel,
            destinationLat = destLat,
            destinationLng = destLng,
            transportMode = mode,
            distanceKm = distKm,
            durationLabel = durationLabel,
            estimatedCost = estimatedCost,
            departureAdvice = departureAdvice,
            waypoints = finalWaypoints,
            steps = finalSteps,
            transportOptions = defaultOptions
        )

        tracer.recordSpan(
            type = AgentSpanType.TOOL_CALL,
            name = TOOL_PLOT_ROUTE,
            inputSummary = "$originLabel -> $destLabel ($mode)",
            outputSummary = "${finalWaypoints.size} waypoints · ${GeoMath.formatDistance(distKm)} · $durationLabel",
            latencyMs = System.currentTimeMillis() - startMs,
            success = true
        )

        return JSONObject()
            .put("status", "plotted")
            .put("destination", destLabel)
            .put("waypoints_count", finalWaypoints.size)
            .put("distance_km", String.format(Locale.US, "%.1f", distKm))
    }

    private fun executeCompareModes(
        call: ProxyToolCall,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): JSONObject {
        onStatusUpdate(0.78f, "Comparing vehicles, trains & transit…")
        val rawOptions = call.args.optJSONArray("options") ?: JSONArray()
        val parsed = mutableListOf<TransportModeOption>()
        for (i in 0 until rawOptions.length()) {
            val obj = rawOptions.optJSONObject(i) ?: continue
            val mode = normalizeMode(obj.optCleanString("mode").orEmpty())
            val dur = obj.optCleanString("duration_label").orEmpty().ifBlank { "20 min" }.take(24)
            val dist = obj.optCleanDouble("distance_km")?.coerceAtLeast(0.1)
                ?: artifacts.routeOverlay?.distanceKm ?: 5.0
            val cost = obj.optCleanString("cost_estimate").orEmpty().ifBlank { "Standard" }.take(28)
            val hint = obj.optCleanString("timing_hint").orEmpty().ifBlank { "Live estimate" }.take(44)
            val rec = obj.optBoolean("recommended", false)
            parsed.add(TransportModeOption(mode, dur, dist, cost, hint, rec))
        }
        val unique = parsed.distinctBy { it.mode }

        artifacts.transportOptions.clear()
        artifacts.transportOptions.addAll(unique)

        tracer.recordSpan(
            type = AgentSpanType.TOOL_CALL,
            name = TOOL_COMPARE_MODES,
            inputSummary = "${unique.size} transport options",
            outputSummary = unique.joinToString(" · ") { "${it.mode} ${it.durationLabel}" }.ifBlank { "No modes" },
            latencyMs = System.currentTimeMillis() - startMs,
            success = true
        )

        return JSONObject()
            .put("status", "saved")
            .put("modes_compared", unique.size)
    }

    private fun executeAddStops(
        call: ProxyToolCall,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): JSONObject {
        onStatusUpdate(0.85f, "Adding stops to trip itinerary…")
        val rawStops = call.args.optJSONArray("stops") ?: JSONArray()
        val stops = mutableListOf<String>()
        for (i in 0 until rawStops.length()) {
            val s = rawStops.optString(i, "").trim().takeIf { it.isNotBlank() }?.take(120)
            if (s != null) stops.add(s)
        }
        artifacts.itineraryStops.addAll(stops)

        tracer.recordSpan(
            type = AgentSpanType.TOOL_CALL,
            name = TOOL_ADD_STOPS,
            inputSummary = "${stops.size} stops",
            outputSummary = stops.take(2).joinToString("; ").ifBlank { "No stops" },
            latencyMs = System.currentTimeMillis() - startMs,
            success = true
        )

        return JSONObject()
            .put("status", "added")
            .put("stops_count", stops.size)
    }

    private fun JSONObject.optCleanString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "").trim().takeIf { it.isNotBlank() }
    }

    private fun JSONObject.optCleanDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key) ?: return null
        return when (value) {
            is Number -> value.toDouble().takeIf { it.isFinite() }
            is String -> value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
            else -> null
        }
    }

    private fun normalizeMode(raw: String): String {
        val lower = raw.trim().lowercase(Locale.US)
        return when {
            lower.contains("train") || lower.contains("rail") || lower.contains("metro") -> "Train"
            lower.contains("bus") || lower.contains("transit") || lower.contains("shuttle") -> "Transit"
            lower.contains("bike") || lower.contains("cycle") || lower.contains("scooter") -> "Bike"
            lower.contains("walk") || lower.contains("foot") -> "Walk"
            else -> "Car"
        }
    }
}
