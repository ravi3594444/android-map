package com.example.data.agent

import android.util.Log
import java.util.UUID

/**
 * Structured observability & execution tracing layer (Genkit / ADK / OpenTelemetry span model)
 * for the Firebase AI Logic Trip Co-Assistant agent. Every LLM turn, live Google Search call,
 * and map/trip tool execution is recorded with exact latency, token counts, and I/O summaries.
 */
enum class AgentSpanType(val label: String) {
    LLM_TURN("Model"),
    MEMORY("Memory"),
    WEB_SEARCH("Web Search"),
    TOOL_CALL("Tool"),
    ERROR("Error")
}

data class AgentTraceSpan(
    val id: String = UUID.randomUUID().toString(),
    val type: AgentSpanType,
    val name: String,
    val inputSummary: String,
    val outputSummary: String,
    val latencyMs: Long,
    val promptTokens: Int = 0,
    val outputTokens: Int = 0,
    val success: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AgentRunTrace(
    val runId: String,
    val agentName: String,
    val modelName: String,
    val totalLatencyMs: Long,
    val totalPromptTokens: Int,
    val totalOutputTokens: Int,
    val spans: List<AgentTraceSpan>,
    val status: String
)

class AgentTracer(
    private val agentName: String,
    private val modelName: String
) {
    private val runId: String = UUID.randomUUID().toString().take(8)
    private val startedAtMs: Long = System.currentTimeMillis()
    private val spans = mutableListOf<AgentTraceSpan>()

    fun recordSpan(
        type: AgentSpanType,
        name: String,
        inputSummary: String,
        outputSummary: String,
        latencyMs: Long,
        promptTokens: Int = 0,
        outputTokens: Int = 0,
        success: Boolean = true
    ) {
        val span = AgentTraceSpan(
            type = type,
            name = name,
            inputSummary = inputSummary.take(180),
            outputSummary = outputSummary.take(220),
            latencyMs = latencyMs.coerceAtLeast(0L),
            promptTokens = promptTokens.coerceAtLeast(0),
            outputTokens = outputTokens.coerceAtLeast(0),
            success = success
        )
        spans.add(span)
        Log.d(
            TAG,
            "[run=$runId][${type.name}] $name (${span.latencyMs}ms, in=${span.promptTokens}t, out=${span.outputTokens}t, ok=$success) -> ${span.outputSummary}"
        )
    }

    fun finish(status: String = "OK"): AgentRunTrace {
        val totalLatency = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
        val totalIn = spans.sumOf { it.promptTokens }
        val totalOut = spans.sumOf { it.outputTokens }
        Log.i(
            TAG,
            "[run=$runId] Finished $agentName ($status) in ${totalLatency}ms · ${spans.size} spans · ${totalIn + totalOut} tokens"
        )
        return AgentRunTrace(
            runId = runId,
            agentName = agentName,
            modelName = modelName,
            totalLatencyMs = totalLatency,
            totalPromptTokens = totalIn,
            totalOutputTokens = totalOut,
            spans = spans.toList(),
            status = status
        )
    }

    private companion object {
        const val TAG = "WaylineAgentTrace"
    }
}
