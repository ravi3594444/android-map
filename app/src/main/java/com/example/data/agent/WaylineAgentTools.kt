package com.example.data.agent

import com.example.data.model.MotionTelemetry
import com.example.data.model.RoadRouteOverlay
import com.example.data.model.RouteLegStep
import com.example.data.model.RouteWaypoint
import com.example.data.model.StayOption
import com.example.data.model.TransportModeOption
import com.example.data.model.WebSourceCitation
import com.example.data.service.GeoMath
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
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
 * Declarative Firebase AI Logic Tool Registry (6 modular tools):
 * 1. `update_companion_memory`: Persists Long-Term user memory (name, hotel style, budget, facts, past trips)
 *    and Short-Term working session memory (trip mood, dates, group size, destination).
 * 2. `search_live_web`: Live Google Search Grounding for schedules, trains, buses, flights, traffic, and places.
 * 3. `find_hotels_and_stays`: Searches real hotels, rooms, hostels, or resorts via Google Search Grounding and publishes Stay cards.
 * 4. `plot_road_route_on_map`: Plots multi-waypoint road/rail routes directly onto the live Wayline map.
 * 5. `compare_transport_modes`: Publishes Car / Train / Transit / Bike / Walk timing & fare comparisons.
 * 6. `add_trip_plan_stops`: Adds packing/prep/itinerary stops to the Trip checklist.
 */
object WaylineAgentTools {

    const val TOOL_UPDATE_MEMORY = "update_companion_memory"
    const val TOOL_SEARCH_WEB = "search_live_web"
    const val TOOL_FIND_STAYS = "find_hotels_and_stays"
    const val TOOL_PLOT_ROUTE = "plot_road_route_on_map"
    const val TOOL_COMPARE_MODES = "compare_transport_modes"
    const val TOOL_ADD_STOPS = "add_trip_plan_stops"

    private val webSearchGroundingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            tools = listOf(Tool.googleSearch()),
            generationConfig = generationConfig {
                temperature = 0.25f
            }
        )
    }

    private val updateCompanionMemoryDeclaration = FunctionDeclaration(
        name = TOOL_UPDATE_MEMORY,
        description = "Saves or updates the companion's Long-Term Memory (persisted across sessions: traveler name, home base, budget style, hotel/room preferences, preferred transport, durable facts, past trips) and/or Short-Term Session Memory (current trip mood, destination, dates, companions, working notes). Pass only the fields the user actually mentioned or confirmed; leave unknown fields empty.",
        parameters = mapOf(
            "traveler_name" to Schema.string("User's name or nickname if shared (Long-Term)"),
            "home_base" to Schema.string("User's home city or neighborhood if shared (Long-Term)"),
            "budget_style" to Schema.string("User's usual travel budget style e.g. budget, mid-range, boutique, luxury (Long-Term)"),
            "stay_preferences" to Schema.string("User's hotel/room preferences e.g. quiet room near metro, sea-view resort, hostel (Long-Term)"),
            "preferred_mode" to Schema.string("Favorite transport mode e.g. Train, Car, Bike (Long-Term)"),
            "durable_fact" to Schema.string("Any useful long-term fact to remember about this traveler (Long-Term)"),
            "past_trip" to Schema.string("A trip or destination planned together to remember (Long-Term)"),
            "trip_mood" to Schema.string("Current session trip mood or occasion e.g. relaxing beach vacation, weekend road trip (Short-Term)"),
            "active_destination" to Schema.string("Destination currently being discussed in this session (Short-Term)"),
            "travel_dates" to Schema.string("Dates or timeframe discussed in this session (Short-Term)"),
            "travelers_hint" to Schema.string("Who is traveling e.g. solo, couple, 4 friends, family (Short-Term)"),
            "budget_hint" to Schema.string("Budget for this specific trip (Short-Term)"),
            "session_note" to Schema.string("Short working note for this trip conversation (Short-Term)")
        )
    )

    private val searchLiveWebDeclaration = FunctionDeclaration(
        name = TOOL_SEARCH_WEB,
        description = "Searches the live web via Google Search Grounding for real-time train, metro, bus, or flight timings, road traffic advisories, fares, weather, attractions, or coordinates.",
        parameters = mapOf(
            "query" to Schema.string("Specific live web search query")
        )
    )

    private val findHotelsAndStaysDeclaration = FunctionDeclaration(
        name = TOOL_FIND_STAYS,
        description = "Finds real hotels, rooms, hostels, or stays for a trip destination and publishes interactive Stay cards with nightly rates, area, highlights, and optional coordinates.",
        parameters = mapOf(
            "location_label" to Schema.string("Destination city, neighborhood, or station area"),
            "budget_hint" to Schema.string("Optional budget e.g. 'under ₹3000/night', 'mid-range', 'luxury'"),
            "stays" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string("Real hotel, hostel, or stay name"),
                        "area" to Schema.string("Neighborhood or distance to transit/landmark"),
                        "price_per_night" to Schema.string("Approx nightly price e.g. '₹2,800/night' or '$115/night'"),
                        "rating_or_vibe" to Schema.string("Rating or style e.g. '4.4★ · Boutique' or '4.6★ · Near station'"),
                        "highlight" to Schema.string("Key room/location perk e.g. 'Free breakfast, 5m walk to metro'"),
                        "lat" to Schema.double("Approximate hotel latitude"),
                        "lng" to Schema.double("Approximate hotel longitude")
                    )
                ),
                description = "2 to 4 real stay recommendations grounded in web search"
            )
        )
    )

    private val plotRoadRouteDeclaration = FunctionDeclaration(
        name = TOOL_PLOT_ROUTE,
        description = "Plots a multi-waypoint road or rail route onto the live Wayline map and sets the active Trip destination and turn-by-turn steps.",
        parameters = mapOf(
            "title" to Schema.string("Short route title"),
            "origin_label" to Schema.string("Origin place label"),
            "destination_label" to Schema.string("Real-world destination name"),
            "destination_lat" to Schema.double("Destination WGS84 latitude (-90 to 90)"),
            "destination_lng" to Schema.double("Destination WGS84 longitude (-180 to 180)"),
            "transport_mode" to Schema.enumeration(
                values = listOf("Car", "Train", "Transit", "Bike", "Walk"),
                description = "Recommended primary transport mode"
            ),
            "distance_km" to Schema.double("Estimated road or rail distance in kilometers"),
            "duration_label" to Schema.string("Estimated travel duration, e.g. '28 min' or '1h 45m'"),
            "estimated_cost" to Schema.string("Estimated fare or fuel cost"),
            "departure_advice" to Schema.string("Short departure or traffic timing advice"),
            "waypoints" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "lat" to Schema.double("Waypoint latitude"),
                        "lng" to Schema.double("Waypoint longitude"),
                        "label" to Schema.string("Road, station, or junction name")
                    )
                ),
                description = "4 to 6 ordered coordinates along real roads or rail corridors from start to destination"
            ),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "instruction" to Schema.string("Concise leg or turn instruction"),
                        "mode" to Schema.string("Car, Train, Transit, Bike, or Walk"),
                        "duration_label" to Schema.string("Leg duration e.g. '12 min'"),
                        "detail" to Schema.string("Road name, train line, or distance")
                    )
                ),
                description = "3 to 5 ordered step-by-step route legs"
            )
        )
    )

    private val compareTransportModesDeclaration = FunctionDeclaration(
        name = TOOL_COMPARE_MODES,
        description = "Publishes structured multi-modal travel options (Car, Train, Transit, Bike, Walk) with timings, fares, and frequency hints to the Trip comparison strip.",
        parameters = mapOf(
            "options" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "mode" to Schema.enumeration(
                            values = listOf("Car", "Train", "Transit", "Bike", "Walk"),
                            description = "Transport mode"
                        ),
                        "duration_label" to Schema.string("Estimated duration"),
                        "distance_km" to Schema.double("Mode distance in km"),
                        "cost_estimate" to Schema.string("Estimated cost or fare"),
                        "timing_hint" to Schema.string("Schedule frequency or traffic note"),
                        "recommended" to Schema.boolean("True for the single best option right now")
                    )
                ),
                description = "List of 2 to 5 transport alternatives"
            )
        )
    )

    private val addTripStopsDeclaration = FunctionDeclaration(
        name = TOOL_ADD_STOPS,
        description = "Adds actionable trip checklist stops, hotel check-in reminders, packing prep, or departure notes to the user's Trip plan.",
        parameters = mapOf(
            "stops" to Schema.array(
                items = Schema.string("Short actionable trip stop or prep reminder"),
                description = "2 to 5 concise itinerary items"
            )
        )
    )

    val allDeclarations: List<FunctionDeclaration> = listOf(
        updateCompanionMemoryDeclaration,
        searchLiveWebDeclaration,
        findHotelsAndStaysDeclaration,
        plotRoadRouteDeclaration,
        compareTransportModesDeclaration,
        addTripStopsDeclaration
    )

    val toolBundle: Tool = Tool.functionDeclarations(allDeclarations)

    suspend fun execute(
        call: FunctionCallPart,
        telemetry: MotionTelemetry,
        memoryStore: AgentMemoryStore?,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit
    ): FunctionResponsePart {
        val startMs = System.currentTimeMillis()
        return when (call.name) {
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
                    inputSummary = call.args.toString(),
                    outputSummary = "Unknown tool requested",
                    latencyMs = elapsed,
                    success = false
                )
                FunctionResponsePart(
                    name = call.name,
                    response = buildJsonObject { put("error", "Unknown tool: ${call.name}") },
                    id = call.id
                )
            }
        }
    }

    private fun executeUpdateMemory(
        call: FunctionCallPart,
        memoryStore: AgentMemoryStore?,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): FunctionResponsePart {
        onStatusUpdate(0.28f, "Updating companion memory…")
        val args = call.args
        val ltChanges = memoryStore?.updateLongTerm(
            travelerName = args["traveler_name"]?.asCleanString(),
            homeBase = args["home_base"]?.asCleanString(),
            budgetStyle = args["budget_style"]?.asCleanString(),
            stayPreferences = args["stay_preferences"]?.asCleanString(),
            preferredMode = args["preferred_mode"]?.asCleanString(),
            durableFact = args["durable_fact"]?.asCleanString(),
            pastTrip = args["past_trip"]?.asCleanString()
        ).orEmpty()

        val stChanges = memoryStore?.updateShortTerm(
            tripMood = args["trip_mood"]?.asCleanString(),
            activeDestination = args["active_destination"]?.asCleanString(),
            travelDatesHint = args["travel_dates"]?.asCleanString(),
            travelersHint = args["travelers_hint"]?.asCleanString(),
            budgetHint = args["budget_hint"]?.asCleanString(),
            workingNote = args["session_note"]?.asCleanString()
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

        return FunctionResponsePart(
            name = call.name,
            response = buildJsonObject {
                put("status", "remembered")
                put("saved_items", allChanges.joinToString("; ").ifBlank { "no new changes" })
            },
            id = call.id
        )
    }

    private suspend fun executeSearchLiveWeb(
        call: FunctionCallPart,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): FunctionResponsePart {
        val query = call.args["query"]?.asCleanString().orEmpty().ifBlank { "local transit routes hotels and timings" }
        onStatusUpdate(0.42f, "Searching live web: ${query.take(34)}…")
        return try {
            val response = withTimeout(45_000L) {
                webSearchGroundingModel.generateContent(
                    "Search the live web and return concise, factual travel details (schedules, train/bus/flight timings, road names, real hotel names with approximate nightly rates & neighborhoods, weather, or approximate coordinates) for: $query"
                )
            }
            val summary = response.text?.trim().orEmpty().take(1500)
            val grounding = response.candidates.firstOrNull()?.groundingMetadata
            val queries = grounding?.webSearchQueries.orEmpty().filter { it.isNotBlank() }
            val sources = grounding?.groundingChunks.orEmpty().mapNotNull { chunk ->
                val web = chunk.web
                val uri = web?.uri?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = web.title?.takeIf { it.isNotBlank() } ?: uri.substringAfter("://").substringBefore("/")
                WebSourceCitation(title = title.take(56), url = uri)
            }

            artifacts.searchQueries.addAll(queries)
            artifacts.webSources.addAll(sources)

            val usage = response.usageMetadata
            tracer.recordSpan(
                type = AgentSpanType.WEB_SEARCH,
                name = TOOL_SEARCH_WEB,
                inputSummary = query,
                outputSummary = "${sources.size} web sources · ${queries.firstOrNull() ?: query}",
                latencyMs = System.currentTimeMillis() - startMs,
                promptTokens = usage?.promptTokenCount ?: 0,
                outputTokens = usage?.candidatesTokenCount ?: 0,
                success = true
            )

            FunctionResponsePart(
                name = call.name,
                response = buildJsonObject {
                    put("status", "ok")
                    put("findings", summary.ifBlank { "No live bulletins found." })
                    put("source_count", sources.size)
                },
                id = call.id
            )
        } catch (e: Exception) {
            tracer.recordSpan(
                type = AgentSpanType.WEB_SEARCH,
                name = TOOL_SEARCH_WEB,
                inputSummary = query,
                outputSummary = e.localizedMessage ?: "Web search failed",
                latencyMs = System.currentTimeMillis() - startMs,
                success = false
            )
            FunctionResponsePart(
                name = call.name,
                response = buildJsonObject {
                    put("status", "fallback")
                    put("error", e.localizedMessage ?: "Live search unavailable")
                },
                id = call.id
            )
        }
    }

    private fun executeFindStays(
        call: FunctionCallPart,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): FunctionResponsePart {
        val loc = call.args["location_label"]?.asCleanString().orEmpty().ifBlank { "destination" }
        onStatusUpdate(0.64f, "Organizing hotels & rooms near ${loc.take(26)}…")
        val rawStays = (call.args["stays"] as? JsonArray).orEmpty()
        val parsed = rawStays.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.asCleanString().orEmpty().trim()
            if (name.isBlank()) return@mapNotNull null
            val lat = obj["lat"]?.asDoubleOrNull()?.takeIf { it in -90.0..90.0 }
            val lng = obj["lng"]?.asDoubleOrNull()?.takeIf { it in -180.0..180.0 }
            StayOption(
                name = name.take(64),
                area = obj["area"]?.asCleanString().orEmpty().ifBlank { loc }.take(48),
                pricePerNight = obj["price_per_night"]?.asCleanString().orEmpty().ifBlank { "Check rates" }.take(28),
                ratingOrVibe = obj["rating_or_vibe"]?.asCleanString().orEmpty().ifBlank { "Well-rated stay" }.take(36),
                highlight = obj["highlight"]?.asCleanString().orEmpty().ifBlank { "Convenient location" }.take(84),
                latitude = lat,
                longitude = lng
            )
        }.distinctBy { it.name.lowercase(Locale.US) }

        artifacts.stayOptions.addAll(parsed)

        tracer.recordSpan(
            type = AgentSpanType.TOOL_CALL,
            name = TOOL_FIND_STAYS,
            inputSummary = loc,
            outputSummary = "${parsed.size} stays: ${parsed.take(2).joinToString(", ") { it.name }}",
            latencyMs = System.currentTimeMillis() - startMs,
            success = true
        )

        return FunctionResponsePart(
            name = call.name,
            response = buildJsonObject {
                put("status", "published")
                put("stays_count", parsed.size)
            },
            id = call.id
        )
    }

    private fun executePlotRoadRoute(
        call: FunctionCallPart,
        telemetry: MotionTelemetry,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): FunctionResponsePart {
        onStatusUpdate(0.70f, "Plotting road corridor on Quick Map…")
        val args = call.args
        val destLabel = args["destination_label"]?.asCleanString().orEmpty().ifBlank { "Destination" }.take(56)
        val originLabel = args["origin_label"]?.asCleanString().orEmpty().ifBlank { "Current location" }.take(40)
        val destLat = args["destination_lat"]?.asDoubleOrNull()?.coerceIn(-90.0, 90.0) ?: (telemetry.latitude + 0.03)
        val destLng = args["destination_lng"]?.asDoubleOrNull()?.coerceIn(-180.0, 180.0) ?: (telemetry.longitude + 0.03)
        val mode = normalizeMode(args["transport_mode"]?.asCleanString().orEmpty())

        val exactRoadKm = GeoMath.estimatedRoadDistanceKm(telemetry.latitude, telemetry.longitude, destLat, destLng)
        val distKm = args["distance_km"]?.asDoubleOrNull()?.takeIf { it > 0.05 } ?: exactRoadKm

        val parsedWaypoints = (args["waypoints"] as? JsonArray)?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val lat = obj["lat"]?.asDoubleOrNull() ?: return@mapNotNull null
            val lng = obj["lng"]?.asDoubleOrNull() ?: return@mapNotNull null
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return@mapNotNull null
            RouteWaypoint(lat, lng, obj["label"]?.asCleanString().orEmpty().take(40))
        }.orEmpty()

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

        val parsedSteps = (args["steps"] as? JsonArray)?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val instruction = obj["instruction"]?.asCleanString().orEmpty().trim()
            if (instruction.isBlank()) return@mapNotNull null
            RouteLegStep(
                instruction = instruction.take(90),
                mode = normalizeMode(obj["mode"]?.asCleanString().orEmpty().ifBlank { mode }),
                durationLabel = obj["duration_label"]?.asCleanString().orEmpty().ifBlank { "5 min" }.take(20),
                detail = obj["detail"]?.asCleanString().orEmpty().take(64)
            )
        }.orEmpty().ifEmpty {
            GeoMath.buildDefaultSteps(originLabel, destLabel, mode, distKm)
        }

        val defaultOptions = GeoMath.buildMultiModalOptions(distKm)
        val matchedDefault = defaultOptions.firstOrNull { it.mode == mode } ?: defaultOptions.first()
        val durationLabel = args["duration_label"]?.asCleanString().orEmpty().ifBlank { matchedDefault.durationLabel }.take(24)
        val estimatedCost = args["estimated_cost"]?.asCleanString().orEmpty().ifBlank { matchedDefault.costEstimate }.take(40)
        val departureAdvice = args["departure_advice"]?.asCleanString().orEmpty().ifBlank { matchedDefault.timingHint }.take(120)
        val title = args["title"]?.asCleanString().orEmpty().ifBlank { "$originLabel to $destLabel" }.take(80)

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
            steps = parsedSteps,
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

        return FunctionResponsePart(
            name = call.name,
            response = buildJsonObject {
                put("status", "plotted")
                put("destination", destLabel)
                put("waypoints_count", finalWaypoints.size)
                put("distance_km", String.format(Locale.US, "%.1f", distKm))
            },
            id = call.id
        )
    }

    private fun executeCompareModes(
        call: FunctionCallPart,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): FunctionResponsePart {
        onStatusUpdate(0.78f, "Comparing vehicles, trains & transit…")
        val rawOptions = (call.args["options"] as? JsonArray).orEmpty()
        val parsed = rawOptions.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val mode = normalizeMode(obj["mode"]?.asCleanString().orEmpty())
            val dur = obj["duration_label"]?.asCleanString().orEmpty().ifBlank { "20 min" }.take(24)
            val dist = obj["distance_km"]?.asDoubleOrNull()?.coerceAtLeast(0.1)
                ?: artifacts.routeOverlay?.distanceKm ?: 5.0
            val cost = obj["cost_estimate"]?.asCleanString().orEmpty().ifBlank { "Standard" }.take(28)
            val hint = obj["timing_hint"]?.asCleanString().orEmpty().ifBlank { "Live estimate" }.take(44)
            val rec = obj["recommended"]?.asCleanString()?.equals("true", ignoreCase = true) == true
            TransportModeOption(mode, dur, dist, cost, hint, rec)
        }.distinctBy { it.mode }

        artifacts.transportOptions.clear()
        artifacts.transportOptions.addAll(parsed)

        tracer.recordSpan(
            type = AgentSpanType.TOOL_CALL,
            name = TOOL_COMPARE_MODES,
            inputSummary = "${parsed.size} transport options",
            outputSummary = parsed.joinToString(" · ") { "${it.mode} ${it.durationLabel}" }.ifBlank { "No modes" },
            latencyMs = System.currentTimeMillis() - startMs,
            success = true
        )

        return FunctionResponsePart(
            name = call.name,
            response = buildJsonObject {
                put("status", "saved")
                put("modes_compared", parsed.size)
            },
            id = call.id
        )
    }

    private fun executeAddStops(
        call: FunctionCallPart,
        artifacts: AgentRunArtifacts,
        tracer: AgentTracer,
        onStatusUpdate: (Float, String) -> Unit,
        startMs: Long
    ): FunctionResponsePart {
        onStatusUpdate(0.85f, "Adding stops to trip itinerary…")
        val stops = (call.args["stops"] as? JsonArray)?.mapNotNull { elem ->
            elem.asCleanString().trim().takeIf { it.isNotBlank() }?.take(120)
        }.orEmpty()
        artifacts.itineraryStops.addAll(stops)

        tracer.recordSpan(
            type = AgentSpanType.TOOL_CALL,
            name = TOOL_ADD_STOPS,
            inputSummary = "${stops.size} stops",
            outputSummary = stops.take(2).joinToString("; ").ifBlank { "No stops" },
            latencyMs = System.currentTimeMillis() - startMs,
            success = true
        )

        return FunctionResponsePart(
            name = call.name,
            response = buildJsonObject {
                put("status", "added")
                put("stops_count", stops.size)
            },
            id = call.id
        )
    }

    private fun JsonElement.asCleanString(): String {
        return try {
            (this as? JsonPrimitive)?.content ?: this.jsonPrimitive.content
        } catch (_: Exception) {
            toString().trim('"')
        }
    }

    private fun JsonElement.asDoubleOrNull(): Double? {
        return try {
            this.jsonPrimitive.doubleOrNull ?: this.jsonPrimitive.content.toDoubleOrNull()
        } catch (_: Exception) {
            null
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
