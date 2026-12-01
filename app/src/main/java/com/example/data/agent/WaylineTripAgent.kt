package com.example.data.agent

import android.util.Log
import com.example.data.model.CoAssistantMessage
import com.example.data.model.ConnectedFriend
import com.example.data.model.MotionTelemetry
import com.example.data.model.RoadRouteOverlay
import com.example.data.service.VercelAiProxyClient
import com.example.data.service.formatAiProxyError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Multi-Turn Tool-Calling Travel Companion Agent backed by the Vercel AI Proxy
 * (https://android-map.vercel.app/api/ai) so GEMINI_API_KEY remains strictly server-side.
 *
 * - Natural travel companion personality with Long-Term & Short-Term Memory
 * - Server-declared typed tools executed locally (`WaylineAgentTools`)
 * - Preserves raw model turns (including Gemini 3 thoughtSignature) across tool loops
 * - End-to-end span & token tracing (`AgentTracer`)
 */
class WaylineTripAgent {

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
        val tracer = AgentTracer(agentName = "WaylineCompanionAgent", modelName = MODEL_LABEL)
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

            // Build sanitized alternating user -> model history for Gemini REST contents
            val contents = JSONArray()
            val sanitizedItems = mutableListOf<Pair<String, String>>()
            var expectUser = true
            for (msg in history.takeLast(12)) {
                val cleanText = msg.text.trim()
                if (cleanText.isBlank()) continue
                if (!msg.isUser && cleanText.startsWith("AI error:")) continue
                if (msg.isUser != expectUser) continue
                sanitizedItems.add((if (msg.isUser) "user" else "model") to cleanText.take(480))
                expectUser = !expectUser
            }
            if (sanitizedItems.isNotEmpty() && !expectUser) {
                sanitizedItems.removeAt(sanitizedItems.lastIndex)
            }
            for ((role, text) in sanitizedItems) {
                contents.put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", JSONArray().put(JSONObject().put("text", text)))
                )
            }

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

            contents.put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", contextualPrompt)))
            )

            var turnStartMs = System.currentTimeMillis()
            var turnResult = withTimeout(60_000L) {
                VercelAiProxyClient.runTripCopilotTurn(contents)
            }
            var turnCount = 1

            while (turnCount <= MAX_TOOL_TURNS) {
                val calls = turnResult.functionCalls
                tracer.recordSpan(
                    type = AgentSpanType.LLM_TURN,
                    name = "turn_$turnCount",
                    inputSummary = if (turnCount == 1) userQuery else "Tool outputs synthesis",
                    outputSummary = if (calls.isNotEmpty()) {
                        "Tools: ${calls.joinToString(", ") { it.name }}"
                    } else {
                        turnResult.text.take(120).ifBlank { "Final reply" }
                    },
                    latencyMs = System.currentTimeMillis() - turnStartMs,
                    promptTokens = turnResult.promptTokens,
                    outputTokens = turnResult.outputTokens,
                    success = true
                )

                if (calls.isEmpty()) break

                // Echo exact raw model turn (preserving thoughtSignature for Gemini 3 tool calls)
                contents.put(turnResult.modelContent)

                val responseParts = JSONArray()
                for (call in calls) {
                    val partJson = WaylineAgentTools.execute(
                        call = call,
                        telemetry = telemetry,
                        memoryStore = memoryStore,
                        artifacts = artifacts,
                        tracer = tracer,
                        onStatusUpdate = onStatusUpdate
                    )
                    responseParts.put(partJson)
                }

                contents.put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", responseParts)
                )

                onStatusUpdate(0.90f, "Putting it together for you…")
                turnStartMs = System.currentTimeMillis()
                turnResult = withTimeout(60_000L) {
                    VercelAiProxyClient.runTripCopilotTurn(contents)
                }
                turnCount++
            }

            val finalText = turnResult.text
                .replace("**", "")
                .trim()
                .takeIf { it.isNotBlank() }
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
            Result.failure(Exception("AI error: Trip companion timed out after 60s. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = formatAiProxyError(e, "Trip Co-pilot could not complete request.")
            tracer.recordSpan(AgentSpanType.ERROR, "agent_error", userQuery, detail, 0L, success = false)
            tracer.finish(status = "ERROR")
            Log.e(TAG, "Trip companion agent failed: $detail", e)
            Result.failure(Exception("AI error: $detail"))
        }
    }

    private companion object {
        const val TAG = "WaylineTripAgent"
        const val MODEL_LABEL = "vercel-gemini-proxy"
        const val MAX_TOOL_TURNS = 5
    }
}
