package com.example.data.agent

import android.util.Log
import com.example.data.model.CoAssistantMessage
import com.example.data.model.ConnectedFriend
import com.example.data.model.MotionTelemetry
import com.example.data.model.RoadRouteOverlay
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.util.Locale
import java.util.UUID

/**
 * Official Firebase AI Logic Multi-Turn Tool-Calling Travel Companion Agent.
 * - Flexible, natural travel companion personality (zero hardcoded scripted responses)
 * - Real Long-Term Memory (persisted across restarts) + Short-Term Working Session Memory
 * - Declarative typed tools (`WaylineAgentTools`): Memory, Live Web Search, Hotels/Stays,
 *   Road Map Routing, Multi-Modal Vehicle/Train Comparison, and Trip Checklist Stops
 * - End-to-end span & token tracing (`AgentTracer`)
 */
class WaylineTripAgent {

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            tools = listOf(WaylineAgentTools.toolBundle),
            generationConfig = generationConfig {
                temperature = 0.55f
            },
            systemInstruction = content {
                text(
                    """
                    You are Quick Map Co-pilot — a warm, observant, genuinely helpful travel companion inside the user's live map & trip app.
                    Be natural, flexible, and conversational like a smart travel buddy — NEVER sound like a rigid customer-support bot or repeat robotic scripts like "Where do you want to go?".

                    Companion & Memory Principles:
                    - You receive both LONG-TERM MEMORY (persisted across sessions) and SHORT-TERM MEMORY (this trip chat).
                    - If the user says something casual like "hey" or "what's up":
                      - Respond naturally and warmly in their vibe (e.g. checking in, asking if a trip or vacation is on their mind, or riffing on something they mentioned).
                      - If their name is still UNKNOWN in Long-Term Memory, naturally ask what they'd like to be called while chatting — smoothly and warmly, not like a form!
                      - If you already remember their name or past trips/preferences from Long-Term Memory, use that naturally without being creepy.
                      - Do NOT force routes or map pins during casual small talk. Only call routing/hotel/search tools when the user asks about places, ideas, hotels/rooms, trains/vehicles, timings, or trip planning.
                    - Whenever the user shares their name, home city, travel style, hotel/room preference, budget, companions, dates, or destination, call `update_companion_memory` so you truly remember them both right now (Short-Term) and next time they open the app (Long-Term).

                    Full-Trip Capabilities (use your tools flexibly when helpful):
                    1. `update_companion_memory`: Save Long-Term facts/preferences & Short-Term session details.
                    2. `search_live_web`: Search the live web for real train/metro/bus/flight schedules, road traffic, weather, local tips, vacation ideas, or real hotels/rooms & rates.
                    3. `find_hotels_and_stays`: When the user asks about hotels, rooms, hostels, resorts, or where to stay, search the live web first if needed, then call `find_hotels_and_stays` with 2-4 real options (name, area, approximate nightly rate, vibe, highlight, and approximate coordinates).
                    4. `plot_road_route_on_map` & `compare_transport_modes`: When the user asks for routes, directions, vehicle/train suggestions, or timings to a place, call `search_live_web` for real timings, then call `plot_road_route_on_map` (with 4-6 realistic road/rail corridor waypoints) and `compare_transport_modes`.
                    5. `add_trip_plan_stops`: When building a trip plan, add concise stops, hotel check-in notes, or travel prep reminders.

                    Style:
                    - Keep replies crisp, human, and readable (typically 2-5 short sentences unless they ask for a detailed itinerary). Plain text only — no markdown asterisks or raw JSON.
                    """.trimIndent()
                )
            }
        )
    }

    suspend fun run(
        userQuery: String,
        telemetry: MotionTelemetry,
        currentDestinationLabel: String,
        friends: List<ConnectedFriend>,
        activeRoute: RoadRouteOverlay?,
        history: List<CoAssistantMessage>,
        memoryStore: AgentMemoryStore? = null,
        onStatusUpdate: (Float, String) -> Unit = { _, _ -> }
    ): Result<CoAssistantMessage> {
        val tracer = AgentTracer(agentName = "WaylineCompanionAgent", modelName = MODEL_NAME)
        val artifacts = AgentRunArtifacts()

        return try {
            // Trace Memory Load Span
            val memLoadStart = System.currentTimeMillis()
            val memoryBlock = memoryStore?.formatMemoryBlockForPrompt()
                ?: "LONG-TERM MEMORY: Empty\nSHORT-TERM MEMORY: Fresh session"
            tracer.recordSpan(
                type = AgentSpanType.MEMORY,
                name = "load_memory_context",
                inputSummary = "Read Long-Term & Short-Term memory",
                outputSummary = memoryStore?.traceSummary() ?: "No memory store attached",
                latencyMs = System.currentTimeMillis() - memLoadStart,
                success = true
            )

            onStatusUpdate(0.18f, "Thinking with memory & tools…")

            val friendContext = if (friends.isEmpty()) {
                "None pinned."
            } else {
                friends.take(6).joinToString("; ") { f ->
                    String.format(
                        Locale.US,
                        "%s (%.4f, %.4f, %s)",
                        f.displayName, f.latitude, f.longitude,
                        if (f.isLiveGreen) "live" else "last known"
                    )
                }
            }
            val activeRouteSummary = activeRoute?.let {
                "${it.originLabel} -> ${it.destinationLabel} via ${it.transportMode} (${it.durationLabel}, ${String.format(Locale.US, "%.1f", it.distanceKm)} km)"
            } ?: currentDestinationLabel.ifBlank { "None" }

            // Short-Term Conversation Window (last 10 messages for natural multi-turn flow)
            val chatHistory = history.takeLast(10).map { msg ->
                content(role = if (msg.isUser) "user" else "model") {
                    text(msg.text.take(480))
                }
            }
            val chat = model.startChat(history = chatHistory)

            val contextualPrompt = """
                $memoryBlock

                LIVE APP CONTEXT:
                - User current GPS: lat=${String.format(Locale.US, "%.5f", telemetry.latitude)}, lng=${String.format(Locale.US, "%.5f", telemetry.longitude)}
                - Fused speed: ${String.format(Locale.US, "%.1f", telemetry.fusedSpeedKmh)} km/h
                - Active trip route: $activeRouteSummary
                - Circle friends: $friendContext

                USER MESSAGE:
                $userQuery
            """.trimIndent()

            var turnStartMs = System.currentTimeMillis()
            var response = withTimeout(60_000L) {
                chat.sendMessage(contextualPrompt)
            }
            var turnCount = 1

            while (turnCount <= MAX_TOOL_TURNS) {
                val calls = response.functionCalls
                val usage = response.usageMetadata
                tracer.recordSpan(
                    type = AgentSpanType.LLM_TURN,
                    name = "turn_$turnCount",
                    inputSummary = if (turnCount == 1) userQuery else "Tool outputs synthesis",
                    outputSummary = if (calls.isNotEmpty()) {
                        "Tools: ${calls.joinToString(", ") { it.name }}"
                    } else {
                        response.text?.take(120) ?: "Final reply"
                    },
                    latencyMs = System.currentTimeMillis() - turnStartMs,
                    promptTokens = usage?.promptTokenCount ?: 0,
                    outputTokens = usage?.candidatesTokenCount ?: 0,
                    success = true
                )

                if (calls.isEmpty()) break

                val responseParts = calls.map { call ->
                    WaylineAgentTools.execute(
                        call = call,
                        telemetry = telemetry,
                        memoryStore = memoryStore,
                        artifacts = artifacts,
                        tracer = tracer,
                        onStatusUpdate = onStatusUpdate
                    )
                }

                onStatusUpdate(0.90f, "Putting it together for you…")
                turnStartMs = System.currentTimeMillis()
                response = withTimeout(60_000L) {
                    chat.sendMessage(
                        content(role = "function") {
                            responseParts.forEach { part(it) }
                        }
                    )
                }
                turnCount++
            }

            val finalText = response.text
                ?.replace("**", "")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: "I pulled together the options below — let me know what looks good!"

            val runTrace = tracer.finish(status = "OK")

            Result.success(
                CoAssistantMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = finalText,
                    webSources = artifacts.webSources.distinctBy { it.url }.take(4),
                    searchQueries = artifacts.searchQueries.distinct().take(3),
                    routeOverlay = artifacts.buildFinalRouteOverlay(),
                    stayOptions = artifacts.stayOptions.distinctBy { it.name.lowercase(Locale.US) }.take(4),
                    itineraryStops = artifacts.itineraryStops.distinct().take(6),
                    memoryUpdatedNotes = artifacts.memoryUpdatedNotes.distinct().take(4),
                    trace = runTrace
                )
            )
        } catch (e: TimeoutCancellationException) {
            tracer.recordSpan(AgentSpanType.ERROR, "timeout", userQuery, "Timed out after 60s", 60_000L, success = false)
            tracer.finish(status = "TIMEOUT")
            Log.e(TAG, "Trip companion agent timed out", e)
            Result.failure(Exception("Trip companion timed out after 60s. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            tracer.recordSpan(AgentSpanType.ERROR, "agent_error", userQuery, e.localizedMessage ?: "Error", 0L, success = false)
            tracer.finish(status = "ERROR")
            Log.e(TAG, "Trip companion agent failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Trip Co-pilot could not complete request."))
        }
    }

    private companion object {
        const val TAG = "WaylineTripAgent"
        const val MODEL_NAME = "gemini-3.8-flash"
        const val MAX_TOOL_TURNS = 5
    }
}
